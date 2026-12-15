package com.gurubhai.wingopredictor

import android.app.*
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.*
import androidx.core.app.NotificationCompat
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions

class CaptureService : Service() {
    companion object {
        const val EXTRA_RESULT_CODE = "result_code"
        const val EXTRA_DATA = "capture_data"
        const val EXTRA_TEXT = "ocr_text"
        const val EXTRA_PERIOD = "detected_period"
        const val EXTRA_DIGIT = "detected_digit"
        const val EXTRA_ESTIMATE_DIGIT = "estimated_digit"
        const val EXTRA_TIMER_SECONDS = "timer_seconds"
        const val ACTION_OCR = "com.gurubhai.wingopredictor.OCR"
        private const val CHANNEL = "screen_capture"
    }

    private var projection: MediaProjection? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var reader: ImageReader? = null
    private val recognizer by lazy { TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS) }
    private var busy = false
    private var lastOcrAt = 0L
    // Keep a persisted high-water mark so scrolling back through history cannot
    // move the displayed period to an older row.
    private var lockedPeriod = ""
    private var lockedDigit = -1
    private var candidatePeriod = ""
    private var candidateDigit = -1
    private var candidateEstimate = -1
    private var candidateFrames = 0
    private val projectionCallback = object : MediaProjection.Callback() {
        override fun onStop() { stopSelf() }
    }

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createNotification()
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setContentTitle("Guruji AI Connector")
            .setContentText("Screen OCR is active. Open WinGo to read visible results.")
            .setSmallIcon(android.R.drawable.ic_menu_view)
            .build()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(7, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION)
        } else {
            startForeground(7, notification)
        }

        val code = intent?.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            ?: return START_NOT_STICKY
        val data = intent.getParcelableExtra<Intent>(EXTRA_DATA) ?: return START_NOT_STICKY
        val saved = getSharedPreferences("wingo_scan_state", MODE_PRIVATE)
        lockedPeriod = saved.getString("locked_period", "").orEmpty()
        lockedDigit = saved.getInt("locked_digit", -1)
        val manager = getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projection = manager.getMediaProjection(code, data)
        projection?.registerCallback(projectionCallback, Handler(Looper.getMainLooper()))
        startReader()
        return START_NOT_STICKY
    }

    private fun createNotification() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(CHANNEL, "Screen capture", NotificationManager.IMPORTANCE_LOW)
            getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        }
    }

    private fun startReader() {
        val metrics = resources.displayMetrics
        val width = metrics.widthPixels
        val height = metrics.heightPixels
        reader = ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, 2)
        reader?.setOnImageAvailableListener({ source ->
            val image = try { source.acquireLatestImage() } catch (_: Exception) { null }
            if (image != null) process(image)
        }, Handler(Looper.getMainLooper()))
        virtualDisplay = projection?.createVirtualDisplay(
            "GurujiWinGoOCR", width, height, metrics.densityDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader?.surface, null, null
        )
    }

    private fun process(image: Image) {
        val now = SystemClock.elapsedRealtime()
        if (busy || now - lastOcrAt < 350L) { image.close(); return }
        busy = true
        lastOcrAt = now
        try {
            val fullBitmap = image.toBitmap()
            image.close()
            val targetWidth = 900
            val bitmap = if (fullBitmap.width > targetWidth) {
                val targetHeight = (fullBitmap.height * (targetWidth.toFloat() / fullBitmap.width)).toInt()
                android.graphics.Bitmap.createScaledBitmap(fullBitmap, targetWidth, targetHeight, true).also { fullBitmap.recycle() }
            } else fullBitmap
            recognizer.process(InputImage.fromBitmap(bitmap, 0))
                .addOnSuccessListener { result ->
                    if (result.text.isNotBlank()) {
                        // Read the BDG Game history table by visual row geometry.
                        // The floating connector overlay and countdown can contain unrelated
                        // period-like numbers, so do not choose the largest number on screen.
                        val visualLines = result.textBlocks.flatMap { it.lines }.mapNotNull { line ->
                            val box = line.boundingBox ?: return@mapNotNull null
                            Triple(line, box, line.text.trim())
                        }
                        val periodHeader = visualLines
                            .filter { it.third.contains("period", ignoreCase = true) }
                            .minByOrNull { it.second.centerY() }
                        val numberHeader = visualLines
                            .filter { it.third.contains("number", ignoreCase = true) }
                            .minByOrNull { it.second.centerY() }

                        // ML Kit may put the period, result digit and size into ONE text
                        // line, or split them into separate lines. Read individual OCR
                        // elements so the result digit is found by its screen position.
                        val numberColumnX = numberHeader?.second?.centerX()?.toFloat()
                            ?: (bitmap.width * 0.52f)
                        val headerBottom = maxOf(
                            periodHeader?.second?.bottom ?: 0,
                            numberHeader?.second?.bottom ?: 0
                        )
                        val periodRows = visualLines.mapNotNull { entry ->
                            val (line, box, lineText) = entry
                            if (box.top <= headerBottom) return@mapNotNull null
                            val match = Regex("(?<!\\d)(\\d{15,20})(?!\\d)").find(lineText)
                                ?: return@mapNotNull null
                            val period = match.groupValues[1]
                            val rowCenterY = box.centerY().toFloat()
                            val rowTolerance = maxOf(45f, box.height() * 1.6f)
                            val digit = visualLines.asSequence()
                                .flatMap { it.first.elements.asSequence() }
                                .mapNotNull { element ->
                                    val elementBox = element.boundingBox ?: return@mapNotNull null
                                    val value = element.text.trim().toIntOrNull()
                                    val sameRow = kotlin.math.abs(elementBox.centerY().toFloat() - rowCenterY) <= rowTolerance
                                    val inNumberColumn = kotlin.math.abs(elementBox.centerX() - numberColumnX) <=
                                        (bitmap.width * 0.16f)
                                    if (value in 0..9 && sameRow && inNumberColumn) value else null
                                }.firstOrNull()
                                ?: line.elements.asSequence().mapNotNull { element ->
                                    val elementBox = element.boundingBox ?: return@mapNotNull null
                                    val value = element.text.trim().toIntOrNull()
                                    val sameRow = kotlin.math.abs(elementBox.centerY() - rowCenterY) <= rowTolerance
                                    val inNumberColumn = kotlin.math.abs(elementBox.centerX() - numberColumnX) <=
                                        (bitmap.width * 0.16f)
                                    if (value in 0..9 && sameRow && inNumberColumn) value else null
                                }.firstOrNull()
                                ?: return@mapNotNull null
                            Triple(period, digit, box.top)
                        }.distinctBy { it.first }.sortedBy { it.third }

                        // Only rows below the Period/Number header are considered.
                        // The first valid row in visual top-to-bottom order is the newest.
                        // Select the greatest Period ID, independent of scroll position.
                        val newestRow = periodRows.maxByOrNull {
                            runCatching { java.math.BigInteger(it.first) }.getOrDefault(java.math.BigInteger.ZERO)
                        }
                        val latest = newestRow?.let { it.first to it.second }
                        val recentDigits = periodRows.sortedByDescending {
                            runCatching { java.math.BigInteger(it.first) }.getOrDefault(java.math.BigInteger.ZERO)
                        }.take(10).map { it.second }
                        val estimate = if (recentDigits.isEmpty()) -1 else {
                            val counts = recentDigits.groupingBy { it }.eachCount()
                            val highest = counts.values.maxOrNull() ?: 0
                            recentDigits.lastOrNull { counts[it] == highest } ?: recentDigits.last()
                        }

                        val message = Intent(ACTION_OCR).setPackage(packageName)
                            .putExtra(EXTRA_TEXT, result.text)

                        // BDG round clock: accept only 00:00 through 00:30, not phone time.
                        val timerMatch = Regex("(?<!\\d)(\\d{1,2}):([0-5]\\d)(?!\\d)").find(result.text)
                        val timerSeconds = timerMatch?.let {
                            val minutes = it.groupValues[1].toIntOrNull() ?: 99
                            val seconds = it.groupValues[2].toIntOrNull() ?: 99
                            if (minutes == 0 && seconds in 0..30) seconds else null
                        }
                        if (timerSeconds != null) message.putExtra(EXTRA_TIMER_SECONDS, timerSeconds)

                        // BDG also shows the active round ID beside its countdown.
                        // Prefer that live ID over the last completed history row.
                        val clockLine = visualLines.filter {
                            Regex("(?<!\\d)0{1,2}:[0-5]\\d(?!\\d)").containsMatchIn(it.third)
                        }.minByOrNull { it.second.centerY() }
                        val livePeriod = clockLine?.let { clock ->
                            visualLines.mapNotNull { entry ->
                                val match = Regex("(?<!\\d)(\\d{15,20})(?!\\d)").find(entry.third) ?: return@mapNotNull null
                                val distance = kotlin.math.abs(entry.second.centerY() - clock.second.centerY())
                                if (distance <= maxOf(120, bitmap.height / 8)) match.groupValues[1] to distance else null
                            }.minByOrNull { it.second }?.first
                        }

                        if (latest != null) {
                            // Require the same period + digit in three consecutive OCR
                            // frames before accepting it. This filters transient OCR errors.
                            if (candidatePeriod == latest.first && candidateDigit == latest.second) {
                                candidateFrames++
                                candidateEstimate = estimate
                            } else {
                                candidatePeriod = latest.first
                                candidateDigit = latest.second
                                candidateEstimate = estimate
                                candidateFrames = 1
                            }

                            if (candidateFrames >= 3) {
                                val incoming = runCatching { java.math.BigInteger(candidatePeriod) }.getOrNull()
                                val locked = runCatching { java.math.BigInteger(lockedPeriod) }.getOrNull()
                                val isSameLockedResult = incoming != null &&
                                    incoming == locked && candidateDigit == lockedDigit
                                val isNewerResult = incoming != null && (locked == null || incoming > locked)

                                // Never roll back to a past period when the user scrolls.
                                // A period already accepted is immutable; only a larger
                                // period ID with a stable OCR reading can replace it.
                                if (isSameLockedResult || isNewerResult) {
                                    if (isNewerResult) {
                                        lockedPeriod = candidatePeriod
                                        lockedDigit = candidateDigit
                                        getSharedPreferences("wingo_scan_state", MODE_PRIVATE)
                                            .edit()
                                            .putString("locked_period", lockedPeriod)
                                            .putInt("locked_digit", lockedDigit)
                                            .apply()
                                    }
                                    val periodForNextRound = livePeriod ?: lockedPeriod
                                    message.putExtra(EXTRA_PERIOD, periodForNextRound)
                                        .putExtra(EXTRA_DIGIT, lockedDigit)
                                        .putExtra(EXTRA_ESTIMATE_DIGIT, candidateEstimate)
                                }
                            }
                        }
                        sendBroadcast(message)
                    }
                }
                .addOnCompleteListener {
                    bitmap.recycle()
                    busy = false
                }
        } catch (_: Exception) {
            image.close()
            busy = false
        }
    }

    private fun Image.toBitmap(): android.graphics.Bitmap {
        val plane = planes[0]
        val buffer = plane.buffer
        val pixelStride = plane.pixelStride
        val rowPadding = plane.rowStride - pixelStride * width
        val padded = android.graphics.Bitmap.createBitmap(
            width + rowPadding / pixelStride, height, android.graphics.Bitmap.Config.ARGB_8888
        )
        padded.copyPixelsFromBuffer(buffer)
        return android.graphics.Bitmap.createBitmap(padded, 0, 0, width, height).also { padded.recycle() }
    }

    override fun onDestroy() {
        virtualDisplay?.release()
        reader?.close()
        projection?.stop()
        recognizer.close()
        super.onDestroy()
    }
}
