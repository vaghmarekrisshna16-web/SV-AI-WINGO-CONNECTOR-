package com.gurubhai.wingopredictor

import android.app.Activity
import android.content.*
import android.graphics.Typeface
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.text.InputType
import android.view.ViewGroup
import android.widget.*
import android.graphics.Color
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    private lateinit var ocrText: TextView
    private lateinit var manualInput: EditText
    private lateinit var periodInput: EditText
    private lateinit var nextPeriod: TextView
    private lateinit var nextNumber: TextView
    private lateinit var bigSmall: TextView
    private lateinit var colour: TextView
    private lateinit var numberBreakdown: TextView
    private lateinit var note: TextView

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val recognized = intent?.getStringExtra(CaptureService.EXTRA_TEXT).orEmpty()
            if (recognized.isNotBlank()) {
                ocrText.text = recognized
                status.text = "SCREEN OCR: ACTIVE • Text detected"
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 24, 20, 28)
            setBackgroundColor(Color.rgb(12, 19, 34))
        }
        fun text(value: String, size: Float = 14f, color: Int = Color.WHITE, bold: Boolean = false): TextView =
            TextView(this).apply {
                text = value
                textSize = size
                setTextColor(color)
                if (bold) setTypeface(null, Typeface.BOLD)
                setPadding(0, 5, 0, 7)
            }
        fun heading(value: String) { page.addView(text(value, 17f, Color.rgb(189, 207, 235), true)) }
        fun card(title: String, value: TextView) {
            val panel = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                setPadding(16, 13, 16, 13)
                setBackgroundColor(Color.rgb(27, 39, 60))
            }
            panel.addView(text(title, 12f, Color.rgb(153, 184, 225), true))
            panel.addView(value)
            val lp = LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT)
            lp.bottomMargin = 10
            page.addView(panel, lp)
        }
        page.addView(text("GURUJI AI", 27f, Color.WHITE, true))
        page.addView(text("WINGO 30S • RESULT ANALYSIS DASHBOARD", 12f, Color.rgb(119, 190, 255), true))
        status = text("SCREEN OCR: NOT STARTED", 13f, Color.rgb(255, 210, 100), true)
        page.addView(status)
        val actions = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        val start = Button(this).apply {
            text = "START SCREEN OCR"
            setOnClickListener {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
            }
        }
        val stop = Button(this).apply {
            text = "STOP"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                status.text = "SCREEN OCR: STOPPED"
            }
        }
        actions.addView(start, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 2f))
        actions.addView(stop, LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f))
        page.addView(actions)

        heading("1. PERIOD & RESULT HISTORY")
        periodInput = EditText(this).apply {
            hint = "Current period ID (optional)"
            inputType = InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        page.addView(periodInput)
        manualInput = EditText(this).apply {
            hint = "Enter past result digits: 2, 7, 1, 9, 0"
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines = 2
            setTextColor(Color.WHITE)
            setHintTextColor(Color.LTGRAY)
        }
        page.addView(manualInput)
        page.addView(Button(this).apply {
            text = "ANALYZE RESULTS"
            setOnClickListener { calculate(manualInput.text.toString()) }
        })

        heading("2. NEXT PERIOD ANALYSIS")
        nextPeriod = text("NEXT PERIOD: —", 20f, Color.WHITE, true)
        card("PERIOD ID", nextPeriod)
        nextNumber = text("—", 27f, Color.rgb(255, 210, 100), true)
        card("MOST FREQUENT HISTORICAL NUMBER (0–9)", nextNumber)
        bigSmall = text("BIG: —     SMALL: —", 18f, Color.WHITE, true)
        card("BIG / SMALL • HISTORY SHARE", bigSmall)
        colour = text("RED: —   GREEN: —   VIOLET: —", 16f, Color.WHITE, true)
        card("COLOUR • HISTORY SHARE", colour)
        numberBreakdown = text("Add past result digits to see counts.", 14f, Color.WHITE)
        card("NUMBER FREQUENCY • 0 TO 9", numberBreakdown)

        heading("3. LIVE SCREEN OCR TEXT")
        ocrText = text("Waiting for screen capture permission…", 13f, Color.rgb(222, 230, 242))
        card("VISIBLE TEXT ONLY — CHECK IT BEFORE ADDING RESULTS", ocrText)
        note = text(
            "IMPORTANT: The number/Big-Small/colour shown above are historical frequency estimates, not a reliable forecast. WinGo outcomes may be random. OCR can read unrelated digits (periods, clock, balance); copy only actual result digits into history. No guaranteed next result.",
            12f, Color.rgb(255, 190, 150)
        )
        page.addView(note)
        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun calculate(source: String) {
        val digits = Regex("[0-9]").findAll(source).map { it.value.toInt() }.toList()
        if (digits.isEmpty()) {
            nextPeriod.text = "No history entered"
            nextNumber.text = "—"
            bigSmall.text = "BIG: —     SMALL: —"
            colour.text = "RED: —   GREEN: —   VIOLET: —"
            numberBreakdown.text = "Enter result digits only, for example: 2, 7, 1, 9, 0"
            return
        }
        val counts = (0..9).associateWith { n -> digits.count { it == n } }
        val sorted = counts.entries.sortedWith(compareByDescending<Map.Entry<Int, Int>> { it.value }.thenBy { it.key })
        val top = sorted.first()
        val tied = sorted.count { it.value == top.value } > 1
        val big = digits.count { it >= 5 }
        val small = digits.size - big
        val red = digits.count { it in listOf(0, 2, 4, 6, 8) }
        val green = digits.count { it in listOf(1, 3, 5, 7, 9) }
        val violet = digits.count { it == 0 || it == 5 }
        fun pct(v: Int) = String.format("%.1f", v * 100.0 / digits.size)
        val current = periodInput.text.toString().trim().toLongOrNull()
        nextPeriod.text = if (current != null) "NEXT PERIOD: ${current + 1}" else "NEXT PERIOD: Enter current ID"
        nextNumber.text = if (tied) "${top.key} (tie in history)" else "${top.key} • ${top.value} times"
        bigSmall.text = "BIG (5–9): $big / ${digits.size} (${pct(big)}%)\nSMALL (0–4): $small / ${digits.size} (${pct(small)}%)"
        colour.text = "RED: $red (${pct(red)}%)\nGREEN: $green (${pct(green)}%)\nVIOLET: $violet (${pct(violet)}%)"
        numberBreakdown.text = (0..9).joinToString("     ") { "$it: ${counts[it]}" } +
            "\n\nTotal results analyzed: ${digits.size}"
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            ContextCompat.startForegroundService(this, service)
            status.text = "SCREEN OCR: STARTING • Permission granted"
        } else if (requestCode == requestCapture) {
            status.text = "SCREEN OCR: PERMISSION NOT GRANTED"
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, updates, IntentFilter(CaptureService.ACTION_OCR), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        try { unregisterReceiver(updates) } catch (_: Exception) {}
        super.onStop()
    }
}
