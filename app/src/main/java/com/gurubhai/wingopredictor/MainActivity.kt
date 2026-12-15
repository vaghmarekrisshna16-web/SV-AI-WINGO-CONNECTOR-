package com.gurubhai.wingopredictor

import android.app.Activity
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.provider.Settings
import android.net.Uri
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private val requestCapture = 4102
    private var waitingForOverlayPermission = false
    private lateinit var status: TextView
    private lateinit var period: EditText
    private lateinit var nextPeriodValue: TextView
    private lateinit var latestResultValue: TextView
    private lateinit var resultDigit: EditText
    private lateinit var sizeValue: TextView
    private lateinit var colourValue: TextView
    private lateinit var ocrText: TextView

    private val navy = Color.rgb(5, 12, 32)
    private val panel = Color.rgb(12, 25, 55)
    private val muted = Color.rgb(160, 183, 216)
    private val cyan = Color.rgb(30, 190, 255)
    private val green = Color.rgb(0, 224, 105)
    private val gold = Color.rgb(255, 193, 36)

    private fun rounded(color: Int, stroke: Int, radius: Float = 24f) =
        GradientDrawable().apply { setColor(color); setStroke(2, stroke); cornerRadius = radius }

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            text = value; textSize = size; setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
            gravity = Gravity.CENTER
            setPadding(8, 8, 8, 8)
        }

    private fun field(hintText: String): EditText = EditText(this).apply {
        hint = hintText; inputType = InputType.TYPE_CLASS_NUMBER; setSingleLine(true)
        textSize = 16f; setTextColor(Color.WHITE); setHintTextColor(muted)
        setPadding(12, 8, 12, 8)
        background = rounded(Color.rgb(18, 35, 68), cyan, 12f)
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == CaptureService.ACTION_OCR) {
                val raw = intent.getStringExtra(CaptureService.EXTRA_TEXT).orEmpty()
                ocrText.text = if (raw.isBlank()) "Waiting for visible text…" else raw
                val detectedPeriod = intent.getStringExtra(CaptureService.EXTRA_PERIOD)
                val detectedDigit = intent.getIntExtra(CaptureService.EXTRA_DIGIT, -1)
                val estimatedDigit = intent.getIntExtra(CaptureService.EXTRA_ESTIMATE_DIGIT, -1)
                if (!detectedPeriod.isNullOrBlank() && detectedDigit in 0..9) {
                    period.setText(detectedPeriod)
                    nextPeriodValue.text = try {
                        "NEXT PERIOD: " + (java.math.BigInteger(detectedPeriod) + java.math.BigInteger.ONE).toString()
                    } catch (_: Exception) { "NEXT PERIOD: —" }
                    latestResultValue.text = "LATEST RESULT DIGIT: $detectedDigit"
                    if (estimatedDigit in 0..9) showEstimatedResult(estimatedDigit)
                }
                status.text = "● SCREEN READING ACTIVE"
                status.setTextColor(green)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val page = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(16, 14, 16, 22)
            setBackgroundColor(navy)
        }

        val banner = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(12, 20, 12, 20)
            background = rounded(Color.rgb(10, 16, 52), Color.rgb(65, 55, 210), 28f)
        }
        banner.addView(text("◈ GURUJI // NEURAL CORE", 25f, cyan, true))
        banner.addView(text("WINGO 30S  •  LIVE SCREEN INTELLIGENCE", 12f, green, true))
        banner.addView(text("SYSTEM ONLINE  |  OCR ENGINE READY", 10f, gold, true))
        page.addView(banner)

        status = text("● SCREEN READING NOT STARTED", 12f, gold, true)
        page.addView(status)

        val periodCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
            setPadding(12, 12, 12, 12)
            background = rounded(panel, cyan)
        }
        periodCard.addView(text("LATEST PERIOD", 16f, cyan, true))
        period = field("Enter latest period ID")
        periodCard.addView(period)
        nextPeriodValue = text("NEXT PERIOD: —", 20f, Color.WHITE, true)
        periodCard.addView(nextPeriodValue)
        latestResultValue = text("LATEST RESULT DIGIT: —", 13f, muted, true)
        periodCard.addView(latestResultValue)
        page.addView(periodCard)

        val resultRow = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(0, 16, 0, 12)
        }
        val sizeCard = resultCard("👑  NEXT SIZE ESTIMATE", "WAITING", Color.rgb(12, 65, 190), Color.rgb(30, 130, 255))
        val colourCard = resultCard("🎨  NEXT COLOUR ESTIMATE", "WAITING", Color.rgb(0, 80, 45), green)
        resultRow.addView(sizeCard, LinearLayout.LayoutParams(0, 220, 1f).apply { marginEnd = 6 })
        resultRow.addView(colourCard, LinearLayout.LayoutParams(0, 220, 1f).apply { marginStart = 6 })
        page.addView(resultRow)

        val entry = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(14, 12, 14, 12)
            background = rounded(panel, Color.rgb(45, 72, 120))
        }
        entry.addView(text("MANUAL FALLBACK • LATEST RESULT DIGIT", 12f, muted, true))
        resultDigit = field("Enter result digit 0–9")
        entry.addView(resultDigit)
        entry.addView(Button(this).apply {
            text = "SHOW SIZE + COLOUR"
            setOnClickListener { showResult() }
        })
        page.addView(entry)

        page.addView(Button(this).apply {
            text = "⟡ ACTIVATE LIVE SCAN + FLOATING AI"
            setOnClickListener { beginScreenReading() }
        })
        page.addView(Button(this).apply {
            text = "■ STOP SCAN + HIDE AI PANEL"
            setOnClickListener {
                stopService(Intent(this@MainActivity, CaptureService::class.java))
                stopService(Intent(this@MainActivity, FloatingAiService::class.java))
                status.text = "● SCREEN READING STOPPED"
                status.setTextColor(gold)
            }
        })

        val info = text("LIVE SCAN reads visible BDG history rows. A compact floating AI panel stays above BDG while you use it. Android requires permission for display-over-other-apps and screen capture. OCR reads the visible screen only; it cannot force BDG to scroll or reveal hidden history. Estimates are heuristic, never guaranteed.", 11f, muted)
        page.addView(info)

        ocrText = TextView(this).apply {
            text = "OCR text received from the shared screen will appear here."
            textSize = 10f; setTextColor(muted); setPadding(8, 8, 8, 8)
        }
        page.addView(ocrText)
        page.addView(text("GURUJI AI BOOT  •  PLAY SMART • CHECK SMART", 13f, gold, true))

        setContentView(ScrollView(this).apply { addView(page) })
    }

    private fun resultCard(title: String, initial: String, fill: Int, edge: Int): LinearLayout {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(8, 14, 8, 14)
            background = rounded(fill, edge, 26f)
        }
        card.addView(text(title, 17f, Color.WHITE, true))
        val value = text(initial, 28f, Color.WHITE, true)
        card.addView(value)
        if (title.startsWith("👑")) sizeValue = value else colourValue = value
        return card
    }

    private fun showEstimatedResult(digit: Int) {
        sizeValue.text = if (digit >= 5) "BIG" else "SMALL"
        val colour = when (digit) {
            0 -> "RED + VIOLET"
            5 -> "GREEN + VIOLET"
            1, 3, 7, 9 -> "GREEN"
            else -> "RED"
        }
        colourValue.text = colour
        colourValue.setTextColor(when (digit) {
            0, 2, 4, 6, 8 -> Color.rgb(255, 90, 100)
            else -> green
        })
    }

    private fun showResult() {
        val digit = resultDigit.text.toString().toIntOrNull()
        if (digit == null || digit !in 0..9) {
            Toast.makeText(this, "Enter a result digit from 0 to 9", Toast.LENGTH_SHORT).show()
            return
        }
        showEstimatedResult(digit)
    }

    private fun beginScreenReading() {
        if (!Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = true
            Toast.makeText(this, "Allow display over other apps for the floating AI panel", Toast.LENGTH_LONG).show()
            startActivityForResult(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName")), 4103)
            return
        }
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
    }

    override fun onResume() {
        super.onResume()
        if (waitingForOverlayPermission && Settings.canDrawOverlays(this)) {
            waitingForOverlayPermission = false
            val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            startActivityForResult(manager.createScreenCaptureIntent(), requestCapture)
        }
    }

    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == requestCapture && resultCode == RESULT_OK && data != null) {
            val service = Intent(this, CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE, resultCode)
                putExtra(CaptureService.EXTRA_DATA, data)
            }
            ContextCompat.startForegroundService(this, service)
            ContextCompat.startForegroundService(this, Intent(this, FloatingAiService::class.java))
            status.text = "● LIVE SCAN + FLOATING AI ACTIVE"
            status.setTextColor(gold)
        } else if (requestCode == requestCapture) {
            status.text = "● SCREEN READING PERMISSION NOT GRANTED"
            status.setTextColor(gold)
        }
    }

    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this, receiver, IntentFilter(CaptureService.ACTION_OCR), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    override fun onStop() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        super.onStop()
    }
}
