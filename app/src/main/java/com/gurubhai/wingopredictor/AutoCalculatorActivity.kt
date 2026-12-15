package com.gurubhai.wingopredictor

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.text.InputType
import android.view.Gravity
import android.widget.*

class AutoCalculatorActivity : Activity() {
    private lateinit var input: EditText
    private lateinit var output: TextView
    private val bg=Color.rgb(12,17,34)
    private val panel=Color.rgb(19,29,49)
    private val cyan=Color.rgb(35,190,239)
    private val muted=Color.rgb(143,164,193)

    private fun text(s:String,size:Float=14f,color:Int=Color.WHITE,bold:Boolean=false)=TextView(this).apply {
        text=s; textSize=size; setTextColor(color); if(bold) setTypeface(null,Typeface.BOLD); setPadding(0,7,0,7)
    }
    override fun onCreate(savedInstanceState:Bundle?) {
        super.onCreate(savedInstanceState)
        val page=LinearLayout(this).apply { orientation=LinearLayout.VERTICAL; setPadding(18,20,18,24); setBackgroundColor(bg) }
        page.addView(text("GURUJI AI",24f,cyan,true))
        page.addView(text("AUTO CALCULATOR",18f,Color.WHITE,true))
        page.addView(text("Separate analysis tool • Manual verified results",12f,muted))
        val panelView=LinearLayout(this).apply {
            orientation=LinearLayout.VERTICAL; setPadding(16,16,16,16)
            background=GradientDrawable().apply { setColor(panel); cornerRadius=24f; setStroke(1,Color.rgb(48,68,96)) }
        }
        panelView.addView(text("PAST RESULT DIGITS (0–9)",11f,muted,true))
        input=EditText(this).apply {
            hint="Example: 3, 6, 1, 5, 4, 9, 8, 4, 9, 2"
            inputType=InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_FLAG_MULTI_LINE
            minLines=3; setTextColor(Color.WHITE); setHintTextColor(muted)
        }
        panelView.addView(input)
        panelView.addView(Button(this).apply { text="CALCULATE"; setOnClickListener { calculate() } })
        output=text("Enter verified past result digits and tap Calculate.",13f,Color.WHITE)
        panelView.addView(output)
        page.addView(panelView)
        page.addView(text("SIZE: BIG = 5–9 • SMALL = 0–4",12f,cyan,true))
        page.addView(text("Color summary uses the current provisional even/odd grouping only. Confirm the platform's official color rules before relying on it.",11f,Color.rgb(255,183,145)))
        page.addView(Button(this).apply { text="BACK TO DASHBOARD"; setOnClickListener { finish() } })
        setContentView(ScrollView(this).apply { addView(page) })
    }
    private fun calculate() {
        val digits=Regex("[0-9]").findAll(input.text.toString()).map { it.value.toInt() }.toList()
        if(digits.isEmpty()) { output.text="No valid digits found. Enter only verified results from 0 to 9."; return }
        val count=(0..9).associateWith { n -> digits.count { it==n } }
        val max=count.values.maxOrNull() ?: 0
        val top=count.filterValues { it==max }.keys.sorted().joinToString(", ")
        val big=digits.count { it>=5 }; val small=digits.size-big
        val even=digits.count { it%2==0 }; val odd=digits.size-even
        val violet=digits.count { it==0 || it==5 }
        fun pct(n:Int)="%.1f".format(n*100f/digits.size)
        output.text="ROUNDS ANALYZED: ${digits.size}\n"+
            "MOST FREQUENT DIGIT: $top ($max times)\n"+
            "BIG: $big (${pct(big)}%)   SMALL: $small (${pct(small)}%)\n"+
            "EVEN: $even (${pct(even)}%)   ODD: $odd (${pct(odd)}%)\n"+
            "VIOLET CANDIDATES (0/5): $violet (${pct(violet)}%)\n\n"+
            "This is historical calculation, not a reliable next-round prediction."
    }
}