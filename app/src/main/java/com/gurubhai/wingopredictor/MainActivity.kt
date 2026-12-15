package com.gurubhai.wingopredictor

import android.app.Activity
import android.content.*
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.*
import androidx.core.content.ContextCompat

class MainActivity : Activity() {
    private val requestCapture = 4102
    private lateinit var status: TextView
    private lateinit var ocrText: TextView
    private lateinit var manualInput: EditText
    private lateinit var periodInput: EditText
    private lateinit var currentPeriod: TextView
    private lateinit var lastNumber: TextView
    private lateinit var lastColor: TextView
    private lateinit var predictor: TextView
    private lateinit var historyTable: LinearLayout
    private lateinit var strip: LinearLayout
    private var selectedDuration = "1 Min"
    private var resultDigits: List<Int> = emptyList()
    private val updates = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == CaptureService.ACTION_OCR) {
                val recognized = intent.getStringExtra(CaptureService.EXTRA_TEXT).orEmpty()
                if (::ocrText.isInitialized) {
                    ocrText.text = if (recognized.isBlank()) "No readable text detected yet." else recognized
                }
                if (::status.isInitialized) status.text = "● SCREEN OCR ACTIVE • text received"
            }
        }
    }
    private val bg = Color.rgb(12,17,34)
    private val panel = Color.rgb(19,29,49)
    private val border = Color.rgb(48,68,96)
    private val cyan = Color.rgb(35,190,239)
    private val muted = Color.rgb(143,164,193)
    private val green = Color.rgb(35,213,128)
    private val red = Color.rgb(244,78,91)

    private fun label(s:String, size:Float=14f, c:Int=Color.WHITE, bold:Boolean=false) =
        TextView(this).apply { text=s; textSize=size; setTextColor(c); if(bold) setTypeface(null,Typeface.BOLD); setPadding(0,4,0,5) }
    private fun card() = LinearLayout(this).apply {
        orientation=LinearLayout.VERTICAL; setPadding(15,13,15,13)
        background=GradientDrawable().apply { setColor(panel); setStroke(1,border); cornerRadius=22f }
    }
    private fun addCard(parent:LinearLayout, child:View) {
        val lp=LinearLayout.LayoutParams(-1,-2); lp.bottomMargin=10; parent.addView(child,lp)
    }
    private fun resultColor(n:Int)=if(n%2==0) red else green
    private fun resultColorName(n:Int)=if(n%2==0) "red" else "green"

    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val page=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(16,16,16,24); setBackgroundColor(bg) }

        val brand=card()
        val brandRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        brandRow.addView(label("GURUJI AI",22f,cyan,true),LinearLayout.LayoutParams(0,-2,1f))
        brandRow.addView(label("●",20f,green,true))
        brandRow.addView(label(" SCREEN OCR",10f,muted,true))
        brand.addView(brandRow)
        brand.addView(label("WINGO RESULT DASHBOARD",10f,muted,true))
        addCard(page,brand)

        status=label("● SCREEN OCR NOT STARTED",12f,Color.rgb(255,198,95),true)
        page.addView(status)

        val durationRow=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        val durationViews=mutableListOf<TextView>()
        listOf("30 Sec","1 Min","3 Min","5 Min").forEach { duration ->
            val b=TextView(this).apply {
                text=duration; gravity=Gravity.CENTER; textSize=13f; setTypeface(null,Typeface.BOLD); setPadding(5,12,5,12)
                val active=duration==selectedDuration
                setTextColor(if(active) Color.WHITE else muted)
                background=GradientDrawable().apply { setColor(if(active) Color.rgb(22,145,207) else panel); cornerRadius=30f; setStroke(1,border) }
                setOnClickListener {
                    selectedDuration=duration
                    durationViews.forEach { v ->
                        val on=v.text.toString()==selectedDuration
                        v.setTextColor(if(on) Color.WHITE else muted)
                        v.background=GradientDrawable().apply { setColor(if(on) Color.rgb(22,145,207) else panel); cornerRadius=30f; setStroke(1,border) }
                    }
                }
            }
            durationViews.add(b)
            val lp=LinearLayout.LayoutParams(0,-2,1f); lp.setMargins(2,2,2,10); durationRow.addView(b,lp)
        }
        page.addView(durationRow)
        page.addView(label("Wingo " + selectedDuration + " Results",17f,cyan,true).apply { gravity=Gravity.CENTER })

        val live=card()
        live.addView(label("CURRENT PERIOD",10f,muted,true))
        periodInput=EditText(this).apply {
            hint="Enter current period ID"; inputType=InputType.TYPE_CLASS_NUMBER; setSingleLine(true)
            textSize=18f; setTextColor(Color.WHITE); setHintTextColor(muted); setBackgroundColor(Color.TRANSPARENT)
        }
        live.addView(periodInput)
        currentPeriod=label("Period ID entered manually",11f,muted)
        live.addView(currentPeriod)
        live.addView(label("LAST RESULT",10f,muted,true))
        lastNumber=label("—",30f,Color.WHITE,true).apply { gravity=Gravity.CENTER }
        live.addView(lastNumber)
        lastColor=label("WAITING FOR RESULT",11f,green,true).apply { gravity=Gravity.CENTER }
        live.addView(lastColor)
        addCard(page,live)

        val capture=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        capture.addView(Button(this).apply {
            text="START SCREEN OCR"
            setOnClickListener {
                val mgr=getSystemService(MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
                startActivityForResult(mgr.createScreenCaptureIntent(),requestCapture)
            }
        },LinearLayout.LayoutParams(0,-2,2f))
        capture.addView(Button(this).apply {
            text="STOP"; setOnClickListener { stopService(Intent(this@MainActivity,CaptureService::class.java)); status.text="● SCREEN OCR STOPPED" }
        },LinearLayout.LayoutParams(0,-2,1f))
        page.addView(capture)

        page.addView(Button(this).apply {
            text="OPEN AUTO CALCULATOR • NEW FEATURE"
            setOnClickListener { startActivity(Intent(this@MainActivity, AutoCalculatorActivity::class.java)) }
        })
        
        val ai=TextView(this).apply {
            text="🔮  AI PREDICTOR MODE"; gravity=Gravity.CENTER; textSize=15f; setTypeface(null,Typeface.BOLD)
            setTextColor(Color.WHITE); setPadding(12,15,12,15)
            background=GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT,intArrayOf(cyan,Color.rgb(89,45,231))).apply { cornerRadius=50f }
            setOnClickListener { analyze() }
        }
        val aiLp=LinearLayout.LayoutParams(-1,-2); aiLp.setMargins(28,12,28,16); page.addView(ai,aiLp)

        strip=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; gravity=Gravity.CENTER_VERTICAL }
        page.addView(strip)

        val analysis=card()
        analysis.addView(label("HISTORICAL FREQUENCY ANALYSIS",10f,cyan,true))
        predictor=label("Add verified past result digits below, then tap AI Predictor Mode.",12f,muted)
        analysis.addView(predictor)
        addCard(page,analysis)

        val input=card()
        input.addView(label("MANUAL RESULT HISTORY",11f,muted,true))
        manualInput=EditText(this).apply {
            hint="Example: 3, 6, 1, 5, 4, 9, 8, 4, 9, 2"
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines=2; setTextColor(Color.WHITE); setHintTextColor(muted)
        }
        input.addView(manualInput)
        input.addView(Button(this).apply { text="ANALYZE RESULTS"; setOnClickListener { analyze() } })
        addCard(page,input)

        val history=card()
        val historyHead=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL }
        historyHead.addView(label("HISTORY • LATEST ON TOP",11f,muted,true),LinearLayout.LayoutParams(0,-2,1f))
        historyHead.addView(label("10 ROUNDS",10f,cyan,true))
        history.addView(historyHead)
        val horizontal=HorizontalScrollView(this)
        historyTable=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL }
        horizontal.addView(historyTable); history.addView(horizontal)
        addCard(page,history)

        val ocr=card()
        ocr.addView(label("LIVE SCREEN OCR TEXT",10f,muted,true))
        ocrText=label("Waiting for screen capture permission…",12f,Color.WHITE)
        ocr.addView(ocrText); addCard(page,ocr)
        page.addView(label("Note: OCR shows visible text only. Enter verified result digits; period, clock and balance digits are not results. Historical frequency is not a guaranteed prediction. Outcomes may be random.",10f,Color.rgb(255,183,145)))
        setContentView(ScrollView(this).apply { addView(page) })
        renderHistory(emptyList())
    }

    private fun analyze() {
        resultDigits=Regex("[0-9]").findAll(manualInput.text.toString()).map { it.value.toInt() }.toList()
        if(resultDigits.isEmpty()) {
            predictor.text="No results entered. Add only verified result digits (0–9)."
            strip.removeAllViews(); renderHistory(emptyList()); lastNumber.text="—"; lastColor.text="WAITING FOR RESULT"; return
        }
        val counts=(0..9).associateWith { n -> resultDigits.count { it==n } }
        val max=counts.values.maxOrNull() ?: 0
        val frequent=counts.filterValues { it==max }.keys.sorted()
        val big=resultDigits.count { it>=5 }; val small=resultDigits.size-big
        val reds=resultDigits.count { it%2==0 }; val greens=resultDigits.size-reds
        val violets=resultDigits.count { it==0 || it==5 }
        fun pct(n:Int)="%.1f".format(n*100f/resultDigits.size)
        predictor.text="Most frequent historical number: "+frequent.joinToString(", ")+" ("+max+" times)\n"+
            "BIG 5–9: "+big+" ("+pct(big)+"%)  •  SMALL 0–4: "+small+" ("+pct(small)+"%)\n"+
            "RED: "+reds+" ("+pct(reds)+"%)  •  GREEN: "+greens+" ("+pct(greens)+"%)\n"+
            "VIOLET overlay (0/5): "+violets+" ("+pct(violets)+"%)\n"+
            "Total digits: "+resultDigits.size+". History only — not a certain next result."
        strip.removeAllViews()
        resultDigits.take(10).forEach { n ->
            val chip=TextView(this).apply {
                text=n.toString(); gravity=Gravity.CENTER; textSize=12f; setTextColor(Color.WHITE); setPadding(8,5,8,5)
                background=GradientDrawable().apply { setColor(Color.argb(65,Color.red(resultColor(n)),Color.green(resultColor(n)),Color.blue(resultColor(n)))); setStroke(1,resultColor(n)); cornerRadius=30f }
            }
            val lp=LinearLayout.LayoutParams(0,-2,1f); lp.setMargins(2,2,2,2); strip.addView(chip,lp)
        }
        currentPeriod.text=if(periodInput.text.isNotBlank()) "Period ID entered by user" else "Enter current period ID above"
        lastNumber.text=resultDigits.first().toString()
        lastColor.text=resultColorName(resultDigits.first()).uppercase()+if(resultDigits.first()==0 || resultDigits.first()==5) " • VIOLET" else ""
        lastColor.setTextColor(resultColor(resultDigits.first()))
        renderHistory(resultDigits.take(10))
    }

    private fun renderHistory(digits:List<Int>) {
        historyTable.removeAllViews()
        val heads=listOf("PERIOD","NUMBER","COLOR","PREMIUM","BIG_SMALL")
        val header=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setBackgroundColor(Color.rgb(25,42,68)) }
        heads.forEach { h -> header.addView(TextView(this).apply {
            text=h; textSize=9f; setTypeface(null,Typeface.BOLD); setTextColor(cyan); gravity=Gravity.CENTER; setPadding(8,10,8,10)
        },LinearLayout.LayoutParams(100,-2)) }
        historyTable.addView(header)
        val base=periodInput.text.toString().toLongOrNull()
        digits.forEachIndexed { i,n ->
            val row=LinearLayout(this).apply { orientation=LinearLayout.HORIZONTAL; setBackgroundColor(if(i%2==0) panel else bg) }
            val period=if(base!=null && base>=i) (base-i).toString() else "Manual "+(i+1)
            listOf(period,n.toString(),resultColorName(n).uppercase(),n.toString(),if(n>=5) "BIG" else "SMALL").forEachIndexed { col,v ->
                row.addView(TextView(this).apply {
                    text=if(col==2) "● "+v else v; textSize=10f
                    setTextColor(if(col==2) resultColor(n) else Color.rgb(222,230,242))
                    gravity=Gravity.CENTER; setPadding(5,10,5,10)
                },LinearLayout.LayoutParams(100,-2))
            }
            historyTable.addView(row)
        }
        if(digits.isEmpty()) historyTable.addView(label("Enter results to populate the latest 10 rounds table.",11f,muted))
    }

    override fun onActivityResult(requestCode:Int,resultCode:Int,data:Intent?) {
        super.onActivityResult(requestCode,resultCode,data)
        if(requestCode==requestCapture && resultCode==RESULT_OK && data!=null) {
            val service=Intent(this,CaptureService::class.java).apply {
                putExtra(CaptureService.EXTRA_RESULT_CODE,resultCode); putExtra(CaptureService.EXTRA_DATA,data)
            }
            ContextCompat.startForegroundService(this,service)
            status.text="● SCREEN OCR STARTING • permission granted"
        } else if(requestCode==requestCapture) status.text="● SCREEN OCR PERMISSION NOT GRANTED"
    }
    override fun onStart() {
        super.onStart()
        ContextCompat.registerReceiver(this,updates,IntentFilter(CaptureService.ACTION_OCR),ContextCompat.RECEIVER_NOT_EXPORTED)
    }
    override fun onStop() {
        try { unregisterReceiver(updates) } catch (_:Exception) {}
        super.onStop()
    }
}
