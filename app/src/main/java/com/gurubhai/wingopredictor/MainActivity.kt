package com.gurubhai.wingopredictor

import android.app.Activity
import android.content.*
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.view.Gravity
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    private lateinit var ocrText: TextView
    private lateinit var manualInput: EditText
    private lateinit var periodInput: EditText
    private lateinit var analysis: TextView
    private lateinit var nextPeriod: TextView
    private lateinit var bigSmall: TextView
    private lateinit var colour: TextView

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val text = intent?.getStringExtra(CaptureService.EXTRA_TEXT).orEmpty()
            if (text.isNotBlank()) {
                ocrText.text = "OCR TEXT:\n$text"
                status.text = "Screen reader: Active"
                // OCR can include clocks, balances and unrelated digits. Treat this as
                // visible text only; users can enter clean result digits below.
                analysis.text = analyze(text)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(28, 32, 28, 24)
            setBackgroundColor(0xFFF4F6FA.toInt())
        }
        fun heading(s: String, size: Float = 20f) = TextView(this).apply {
            text = s
            textSize = size
            setTextColor(0xFF14243A.toInt())
            setPadding(0, 8, 0, 12)
        }
        fun section(s: String) = TextView(this).apply {
            text = s
            textSize = 15f
            setTextColor(0xFF14243A.toInt())
            setPadding(16, 14, 16, 14)
            setBackgroundColor(0xFFFFFFFF.toInt())
        }
        root.addView(heading("GURUJI AI CONNECTOR", 24f))
        root.addView(heading("WinGo 30 Seconds • Screen OCR", 16f))
        status = heading("Screen reader: Not started", 14f)
        root.addView(status)
        root.addView(Button(this).apply {
            text = "Start Screen Capture"
            setOnClickListener {
                val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
            }
        })
        root.addView(Button(this).apply {
            text = "Stop Screen Capture"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                status.text = "Screen reader: Stopped"
            }
        })
        ocrText = heading("OCR TEXT:\nWaiting for screen data...", 14f)
        root.addView(ocrText)
        root.addView(heading("Manual result history (enter digits)", 16f))
        manualInput = EditText(this).apply {
            hint = "Example: 2, 7, 1, 9, 0"
            setSingleLine(false)
        }
        root.addView(manualInput)
        root.addView(heading("Current period number (optional)", 14f))
        periodInput = EditText(this).apply {
            hint = "Enter current period ID"
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            setSingleLine(true)
        }
        root.addView(periodInput)
        root.addView(Button(this).apply {
            text = "Analyze History"
            setOnClickListener { showAnalysis(manualInput.text.toString()) }
        })

        root.addView(heading("NEXT PERIOD • HISTORICAL ESTIMATE", 18f))
        nextPeriod = section("Next period: Add result history to analyze")
        root.addView(nextPeriod)
        root.addView(heading("BIG / SMALL TREND", 16f))
        bigSmall = section("BIG: —     SMALL: —")
        root.addView(bigSmall)
        root.addView(heading("COLOUR TREND", 16f))
        colour = section("RED: —     GREEN: —     VIOLET: —")
        root.addView(colour)
        analysis = heading("Analysis: Add result history.", 14f)
        root.addView(analysis)
        root.addView(heading(
            "Important: These are past-result frequencies only. WinGo outcomes may be random; no next result or colour can be known or guaranteed. OCR may also read unrelated screen digits.",
            12f
        ))
        setContentView(ScrollView(this).apply { addView(root) })
    }

    private fun showAnalysis(source: String) {
        val digits = Regex("[0-9]").findAll(source).map { it.value.toInt() }.toList()
        if (digits.isEmpty()) {
            nextPeriod.text = "Next period: Add result history to analyze"
            bigSmall.text = "BIG: —     SMALL: —"
            colour.text = "RED: —     GREEN: —     VIOLET: —"
            analysis.text = "No result digits found. Enter a clean history such as 2, 7, 1, 9, 0."
            return
        }
        val big = digits.count { it >= 5 }
        val small = digits.size - big
        val red = digits.count { it in listOf(2, 4, 6, 8) }
        val green = digits.count { it in listOf(1, 3, 7, 9) }
        val violet = digits.count { it == 0 || it == 5 }
        val currentPeriod = periodInput.text.toString().trim()
        val next = currentPeriod.toLongOrNull()?.plus(1)?.toString()
            ?: if (currentPeriod.isNotBlank()) "Check period ID" else "Not entered"
        val bigPct = big * 100 / digits.size
        val smallPct = small * 100 / digits.size
        val redPct = red * 100 / digits.size
        val greenPct = green * 100 / digits.size
        val violetPct = violet * 100 / digits.size
        val bigTrend = if (big > small) "BIG trend higher" else if (small > big) "SMALL trend higher" else "BIG / SMALL equal"
        val colourTrend = listOf("RED" to red, "GREEN" to green, "VIOLET" to violet).maxBy { it.second }.first
        nextPeriod.text = "Next period ID: $next\nRecent history size: ${digits.size}\nHistorical trend only — not a prediction guarantee."
        bigSmall.text = "BIG (5–9): $big ($bigPct%)\nSMALL (0–4): $small ($smallPct%)\n$bigTrend"
        colour.text = "RED: $red ($redPct%)\nGREEN: $green ($greenPct%)\nVIOLET: $violet ($violetPct%)\nMost frequent in entered history: $colourTrend"
        analysis.text = "Digits analyzed: ${digits.joinToString(", ")}\nThis summarizes entered digits only. For accurate counts, enter only past WinGo result digits, not the whole screen OCR."
    }

    private fun analyze(source: String): String {
        val digits = Regex("[0-9]").findAll(source).map { it.value.toInt() }.toList()
        if (digits.isEmpty()) return "OCR has not found digits yet."
        return "OCR detected digits: ${digits.joinToString(", ")}\nFor reliable history counts, copy only the WinGo result digits into the manual history field and tap Analyze History."
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            ContextCompat.startForegroundService(this, service)
            status.text = "Screen reader: Starting (permission granted)"
        } else if (requestCode == requestCapture) {
            status.text = "Screen capture permission was not granted."
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(
            this, updates, IntentFilter(CaptureService.ACTION_OCR), ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    override fun onStop() {
        try { unregisterReceiver(updates) } catch (_: Exception) {}
        super.onStop()
    }
}
