package com.hx.unimate

import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class AttendanceActivity : BaseActivity() {

    private lateinit var container: LinearLayout

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_attendance)

        container = findViewById(R.id.subjectContainer)
        val tvLastSync = findViewById<TextView>(R.id.tvLastSync)
        val tvEmpty = findViewById<TextView>(R.id.tvEmpty)

        findViewById<TextView>(R.id.tvBack).setOnClickListener { finish() }

        val json = SecureStore.getAttendance(this)
        val subjects = if (json != null) AttendanceParser.parse(json) else emptyList()

        val last = SecureStore.getLastSync(this)
        if (last > 0) {
            tvLastSync.text = "Last synced: " +
                    SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(last))
        }

        if (subjects.isEmpty()) {
            tvEmpty.visibility = View.VISIBLE
            tvEmpty.text = if (json == null) {
                "No attendance yet.\nGo back and tap \"Sync attendance\"."
            } else {
                "No attendance has been published on the portal yet."
            }
        } else {
            subjects.forEach { addSubjectCard(it) }
        }
    }

    private fun colorFor(percent: Double) =
        if (percent >= AttendanceParser.REQUIRED_PERCENT) Color.rgb(46, 125, 50)
        else Color.rgb(198, 40, 40)

    private fun dp(value: Int) = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP, value.toFloat(), resources.displayMetrics
    ).toInt()

    private fun label(text: String, sp: Float, color: Int, bold: Boolean = false) =
        TextView(this).apply {
            this.text = text
            setTextSize(TypedValue.COMPLEX_UNIT_SP, sp)
            setTextColor(color)
            if (bold) setTypeface(null, Typeface.BOLD)
        }

    private fun addSubjectCard(s: SubjectAttendance) {
        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setBackgroundResource(R.drawable.bg_card)
            setPadding(dp(16), dp(14), dp(16), dp(14))
            layoutParams = LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply { bottomMargin = dp(10) }
        }

        val title = if (s.section.isNotEmpty()) "${s.name} (Section ${s.section})" else s.name
        card.addView(label(title, 15f, Color.rgb(30, 41, 59), bold = true))

        val pct = s.percent
        if (pct != null) {
            card.addView(
                label(
                    "%.0f%%  (%d / %d lectures)".format(pct, s.attended, s.total),
                    14f, colorFor(pct)
                )
            )
            card.addView(
                label(
                    AttendanceParser.advice(s.attended!!, s.total!!, pct),
                    12f, Color.rgb(132, 144, 165)
                )
            )
        } else {
            val shown = s.portalPercent.ifEmpty { "Not available yet" }
            card.addView(label("Portal says: $shown", 14f, Color.rgb(230, 120, 0)))
        }

        container.addView(card)
    }
}