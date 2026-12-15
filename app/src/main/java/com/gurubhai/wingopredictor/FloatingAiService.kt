package com.gurubhai.wingopredictor

import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Build
import android.os.IBinder
import android.view.Gravity
import android.view.MotionEvent
import android.view.WindowManager
import android.widget.LinearLayout
import android.widget.TextView

class FloatingAiService : Service() {
    private lateinit var wm: WindowManager
    private var panel: LinearLayout? = null
    private lateinit var periodText: TextView
    private lateinit var sizeText: TextView
    private lateinit var colourText: TextView
    private lateinit var stateText: TextView

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != CaptureService.ACTION_OCR) return
            val period = intent.getStringExtra(CaptureService.EXTRA_PERIOD)
            val digit = intent.getIntExtra(CaptureService.EXTRA_ESTIMATE_DIGIT, -1)
            if (!period.isNullOrBlank()) {
                val next = runCatching { (java.math.BigInteger(period) + java.math.BigInteger.ONE).toString() }.getOrDefault("—")
                periodText.text = "NEXT PERIOD  $next"
                if (digit in 0..9) {
                    sizeText.text = if (digit >= 5) "BIG" else "SMALL"
                    colourText.text = when (digit) {
                        0 -> "RED + VIOLET"
                        5 -> "GREEN + VIOLET"
                        1, 3, 7, 9 -> "GREEN"
                        else -> "RED"
                    }
                    stateText.text = "LIVE OCR  •  ROW LOCKED"
                }
            } else stateText.text = "SCANNING VISIBLE HISTORY…"
        }
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value; textSize = size; setTextColor(color); setTypeface(null, Typeface.BOLD)
        setPadding(9, 5, 9, 5)
    }

    override fun onCreate() {
        super.onCreate()
        wm = getSystemService(WINDOW_SERVICE) as WindowManager
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(10, 8, 10, 8)
            background = GradientDrawable().apply {
                setColor(Color.rgb(5, 12, 29))
                setStroke(2, Color.rgb(0, 220, 190))
                cornerRadius = 20f
            }
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        top.addView(label("◈ GURUJI AI", 13f, Color.rgb(0, 240, 205)), LinearLayout.LayoutParams(0, -2, 1f))
        top.addView(label("×", 22f, Color.WHITE).apply { setOnClickListener { stopSelf() } })
        root.addView(top)
        stateText = label("SCANNING BDG SCREEN…", 9f, Color.rgb(255, 200, 60))
        root.addView(stateText)
        periodText = label("NEXT PERIOD  —", 12f, Color.WHITE)
        root.addView(periodText)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sizeText = label("SIZE  —", 15f, Color.rgb(70, 170, 255))
        colourText = label("COLOUR  —", 13f, Color.rgb(0, 235, 145))
        row.addView(sizeText, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(colourText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 110 }

        var startX = 0; var startY = 0; var touchX = 0f; var touchY = 0f
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> { startX = params.x; startY = params.y; touchX = event.rawX; touchY = event.rawY; true }
                MotionEvent.ACTION_MOVE -> { params.x = startX + (touchX - event.rawX).toInt(); params.y = startY + (event.rawY - touchY).toInt(); wm.updateViewLayout(root, params); true }
                else -> false
            }
        }
        panel = root
        wm.addView(root, params)
        val filter = IntentFilter(CaptureService.ACTION_OCR)
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(receiver, filter, RECEIVER_NOT_EXPORTED)
        else @Suppress("DEPRECATION") registerReceiver(receiver, filter)
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        super.onDestroy()
    }
}
