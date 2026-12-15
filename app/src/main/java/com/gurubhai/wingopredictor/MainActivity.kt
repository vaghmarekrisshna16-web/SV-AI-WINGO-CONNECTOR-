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
    private lateinit var analysis: TextView

    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val text = intent?.getStringExtra(CaptureService.EXTRA_TEXT).orEmpty()
            if (text.isNotBlank()) {
                ocrText.text = "OCR TEXT:\n$text"
                status.text = "Screen reader: Active"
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
        root.addView(Button(this).apply {
            text = "Analyze History"
            setOnClickListener { analysis.text = analyze(manualInput.text.toString()) }
        })
        analysis = heading("Analysis: Add or capture result history.", 14f)
        root.addView(analysis)
        root.addView(heading(
            "Note: OCR only reads visible text. WinGo outcomes may be random; this app cannot know or guarantee the next result.",
            12f
        ))
        setContentView(ScrollView(this).apply { addView(root) })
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

    private fun analyze(source: String): String {
        val digits = Regex("[0-9]").findAll(source).map { it.value.toInt() }.toList()
        if (digits.isEmpty()) return "No digits found. Enter or capture visible result history."
        val counts = (0..9).associateWith { n -> digits.count { it == n } }
        val big = digits.count { it >= 5 }
        val small = digits.count { it < 5 }
        val colours = digits.map { n ->
            when (n) { 0, 5 -> "Violet"; 2, 4, 6, 8 -> "Red"; else -> "Green" }
        }
        val colourSummary = colours.groupingBy { it }.eachCount().entries.joinToString { "${it.key}: ${it.value}" }
        return "Digits detected: ${digits.joinToString(", ")}\n" +
            "Observed frequency: " + counts.filterValues { it > 0 }.entries.joinToString { "${it.key}=${it.value}" } +
            "\nObserved Big (5-9): $big | Small (0-4): $small\nColour counts: $colourSummary\n" +
            "This is historical counting, not a reliable next-round prediction."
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
