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
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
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
    private lateinit var timerText: TextView
    private lateinit var params: WindowManager.LayoutParams
    private val handler = Handler(Looper.getMainLooper())
    private var timerDeadline = 0L
    private var lastTimerSeconds = -1
    private var nextPeriod = "—"

    private val timerTick = object : Runnable {
        override fun run() {
            if (timerDeadline <= 0L) return
            val remaining = ((timerDeadline - SystemClock.elapsedRealtime() + 999L) / 1000L)
                .coerceAtLeast(0L).toInt()
            timerText.text = "BDG TIMER  00:" + remaining.toString().padStart(2, '0')
            if (remaining == 0) {
                stateText.text = if (nextPeriod == "—") "ROUND ENDED • WAITING FOR HISTORY" else "ROUND ENDED • NEXT PERIOD READY"
            }
            if (remaining > 0) handler.postDelayed(this, 200L)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action != CaptureService.ACTION_OCR) return

            if (intent.hasExtra(CaptureService.EXTRA_TIMER_SECONDS)) {
                val seconds = intent.getIntExtra(CaptureService.EXTRA_TIMER_SECONDS, -1)
                if (seconds in 0..30 && (seconds != lastTimerSeconds || timerDeadline <= SystemClock.elapsedRealtime())) {
                    lastTimerSeconds = seconds
                    timerDeadline = SystemClock.elapsedRealtime() + seconds * 1000L
                    handler.removeCallbacks(timerTick)
                    handler.post(timerTick)
                }
            }

            val period = intent.getStringExtra(CaptureService.EXTRA_PERIOD)
            val digit = intent.getIntExtra(CaptureService.EXTRA_ESTIMATE_DIGIT, -1)
            if (!period.isNullOrBlank()) {
                nextPeriod = runCatching {
                    (java.math.BigInteger(period) + java.math.BigInteger.ONE).toString()
                }.getOrDefault("—")
                periodText.text = "NEXT PERIOD  $nextPeriod"
                if (digit in 0..9) {
                    sizeText.text = if (digit >= 5) "BIG ESTIMATE" else "SMALL ESTIMATE"
                    colourText.text = when (digit) {
                        0 -> "RED + VIOLET"
                        5 -> "GREEN + VIOLET"
                        1, 3, 7, 9 -> "GREEN"
                        else -> "RED"
                    }
                    stateText.text = "LIVE OCR • NEWEST ROW LOCKED"
                }
            } else {
                stateText.text = "LIVE SCREEN SCAN • CHECKING HISTORY"
            }
        }
    }

    private fun label(value: String, size: Float, color: Int) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(color)
        setTypeface(null, Typeface.BOLD)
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
        stateText = label("SCANNING VISIBLE HISTORY…", 9f, Color.rgb(255, 200, 60))
        root.addView(stateText)
        timerText = label("BDG TIMER  00:--", 15f, Color.rgb(255, 205, 70))
        root.addView(timerText)
        periodText = label("NEXT PERIOD  —", 12f, Color.WHITE)
        root.addView(periodText)
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        sizeText = label("SIZE ESTIMATE  —", 13f, Color.rgb(70, 170, 255))
        colourText = label("COLOUR ESTIMATE  —", 12f, Color.rgb(0, 235, 145))
        row.addView(sizeText, LinearLayout.LayoutParams(0, -2, 1f))
        row.addView(colourText, LinearLayout.LayoutParams(0, -2, 1f))
        root.addView(row)

        params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            if (Build.VERSION.SDK_INT >= 26) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else WindowManager.LayoutParams.TYPE_PHONE,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT
        ).apply { gravity = Gravity.TOP or Gravity.END; x = 12; y = 110 }

        // Drag the floating panel out of the way of BDG's timer/history.
        var downX = 0f
        var downY = 0f
        var startX = 0
        var startY = 0
        var moved = false
        root.setOnTouchListener { _, event ->
            when (event.action) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y; moved = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (kotlin.math.abs(dx) > 8f || kotlin.math.abs(dy) > 8f) moved = true
                    if (moved) {
                        params.x = (startX - dx.toInt()).coerceAtLeast(0)
                        params.y = (startY + dy.toInt()).coerceAtLeast(0)
                        try { wm.updateViewLayout(root, params) } catch (_: Exception) {}
                        true
                    } else false
                }
                MotionEvent.ACTION_UP -> moved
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
        handler.removeCallbacksAndMessages(null)
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        panel?.let { try { wm.removeView(it) } catch (_: Exception) {} }
        panel = null
        super.onDestroy()
    }
}
