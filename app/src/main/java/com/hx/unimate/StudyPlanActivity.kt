package com.hx.unimate

import android.Manifest
import android.app.TimePickerDialog
import android.content.pm.PackageManager
import android.graphics.Paint
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.ArrayAdapter
import android.widget.Button
import android.widget.CalendarView
import android.widget.CheckBox
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.Spinner
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

class StudyPlanActivity : BaseActivity() {

    private lateinit var calendarView: CalendarView
    private lateinit var tvDateTitle: TextView
    private lateinit var taskContainer: LinearLayout
    private lateinit var tvEmpty: TextView
    private lateinit var tvDayPercent: TextView
    private lateinit var tvDayTasks: TextView
    private lateinit var tvDayHours: TextView
    private lateinit var tvWeek: TextView
    private lateinit var progressDay: ProgressBar

    private var selectedKey = StudyDates.keyOf(System.currentTimeMillis())

    private val notificationPermission = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* nothing to do: reminders simply stay silent if denied */ }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_study_plan)

        calendarView = findViewById(R.id.calendarView)
        tvDateTitle = findViewById(R.id.tvDateTitle)
        taskContainer = findViewById(R.id.taskContainer)
        tvEmpty = findViewById(R.id.tvEmpty)
        tvDayPercent = findViewById(R.id.tvDayPercent)
        tvDayTasks = findViewById(R.id.tvDayTasks)
        tvDayHours = findViewById(R.id.tvDayHours)
        tvWeek = findViewById(R.id.tvWeek)
        progressDay = findViewById(R.id.progressDay)

        findViewById<TextView>(R.id.tvBack).setOnClickListener { finish() }
        findViewById<Button>(R.id.btnAddTask).setOnClickListener { showAddDialog() }

        calendarView.date = System.currentTimeMillis()
        calendarView.setOnDateChangeListener { _, year, month, day ->
            val c = Calendar.getInstance()
            c.set(year, month, day)
            selectedKey = StudyDates.keyOf(c)
            refresh()
        }

        if (Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(
                this, Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        NotificationHelper.ensureChannels(this)
        ReminderScheduler.rescheduleAll(this)
        refresh()
    }

    // ---------- Screen ----------

    private fun refresh() {
        val all = StudyStore.load(this)

        val dayTasks = all.filter { it.date == selectedKey }
            .sortedWith(
                compareBy<StudyTask>(
                    { if (it.timeMinutes < 0) Int.MAX_VALUE else it.timeMinutes },
                    { it.id }
                )
            )

        tvDateTitle.text = dateTitle(selectedKey)

        taskContainer.removeAllViews()
        tvEmpty.visibility = if (dayTasks.isEmpty()) View.VISIBLE else View.GONE
        dayTasks.forEach { addTaskRow(it) }

        updateStats(all, dayTasks)
    }

    private fun dateTitle(dayKey: String): String {
        val cal = StudyDates.parse(dayKey) ?: return dayKey
        val text = SimpleDateFormat("EEEE, d MMM", Locale.getDefault()).format(cal.time)
        val today = StudyDates.keyOf(System.currentTimeMillis())
        return if (dayKey == today) "$text (Today)" else text
    }

    private fun updateStats(all: List<StudyTask>, dayTasks: List<StudyTask>) {
        // Selected day
        val doneCount = dayTasks.count { it.done }
        val plannedMin = dayTasks.sumOf { it.durationMin }
        val doneMin = dayTasks.filter { it.done }.sumOf { it.durationMin }
        val pct = if (dayTasks.isNotEmpty()) doneCount * 100 / dayTasks.size else 0

        tvDayPercent.text = if (dayTasks.isEmpty()) "--%" else "$pct%"
        tvDayTasks.text =
            if (dayTasks.isEmpty()) "No tasks for this day"
            else "$doneCount of ${dayTasks.size} tasks done"
        tvDayHours.text =
            "${StudyDates.duration(doneMin)} of ${StudyDates.duration(plannedMin)} studied"
        progressDay.progress = pct

        // This week (Monday to Sunday)
        val weekStart = StudyDates.weekStartKey(Calendar.getInstance())
        val weekEnd = StudyDates.addDays(weekStart, 6)
        val week = all.filter { it.date >= weekStart && it.date <= weekEnd }

        if (week.isEmpty()) {
            tvWeek.text = "This week: no tasks planned yet"
        } else {
            val wDone = week.count { it.done }
            val wPct = wDone * 100 / week.size
            val wPlanMin = week.sumOf { it.durationMin }
            val wDoneMin = week.filter { it.done }.sumOf { it.durationMin }
            tvWeek.text = "This week: $wPct% completed  •  $wDone of ${week.size} tasks  •  " +
                    "${StudyDates.duration(wDoneMin)} of ${StudyDates.duration(wPlanMin)} studied"
        }
    }

    private fun addTaskRow(task: StudyTask) {
        val row = layoutInflater.inflate(R.layout.item_task, taskContainer, false)
        val cb = row.findViewById<CheckBox>(R.id.cbDone)
        val tvTitle = row.findViewById<TextView>(R.id.tvTaskTitle)
        val tvMeta = row.findViewById<TextView>(R.id.tvTaskMeta)
        val tvDelete = row.findViewById<TextView>(R.id.tvDelete)

        tvTitle.text = task.title
        tvTitle.paintFlags =
            if (task.done) tvTitle.paintFlags or Paint.STRIKE_THRU_TEXT_FLAG
            else tvTitle.paintFlags and Paint.STRIKE_THRU_TEXT_FLAG.inv()
        tvTitle.alpha = if (task.done) 0.5f else 1f

        tvMeta.text = listOfNotNull(
            task.subject.takeIf { it.isNotEmpty() },
            StudyDates.duration(task.durationMin),
            if (task.timeMinutes >= 0) "⏰ " + StudyDates.clock(task.timeMinutes) else null
        ).joinToString("  •  ")

        cb.isChecked = task.done
        cb.setOnCheckedChangeListener { _, checked -> setDone(task, checked) }

        tvDelete.setOnClickListener { confirmDelete(task) }

        taskContainer.addView(row)
    }

    private fun setDone(task: StudyTask, done: Boolean) {
        val all = StudyStore.load(this)
        val i = all.indexOfFirst { it.id == task.id }
        if (i >= 0) {
            val updated = all[i].copy(done = done)
            all[i] = updated
            StudyStore.save(this, all)
            if (done) ReminderScheduler.cancel(this, updated)
            else ReminderScheduler.schedule(this, updated)
        }
        taskContainer.post { refresh() }
    }

    private fun confirmDelete(task: StudyTask) {
        AlertDialog.Builder(this)
            .setTitle("Delete task?")
            .setMessage(task.title)
            .setPositiveButton("Delete") { _, _ ->
                ReminderScheduler.cancel(this, task)
                val all = StudyStore.load(this)
                all.removeAll { it.id == task.id }
                StudyStore.save(this, all)
                refresh()
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    // ---------- Add task ----------

    private fun subjectNames(): List<String> {
        val json = SecureStore.getAttendance(this) ?: return emptyList()
        return AttendanceParser.parse(json)
            .map { it.name }
            .filter { it.isNotEmpty() }
            .distinct()
    }

    private fun showAddDialog() {
        val view = layoutInflater.inflate(R.layout.dialog_add_task, null)
        val etTitle = view.findViewById<EditText>(R.id.etTaskTitle)
        val spSubject = view.findViewById<Spinner>(R.id.spSubject)
        val etDuration = view.findViewById<EditText>(R.id.etDuration)
        val etRepeat = view.findViewById<EditText>(R.id.etRepeat)
        val cbRemind = view.findViewById<CheckBox>(R.id.cbRemind)
        val btnTime = view.findViewById<Button>(R.id.btnTime)
        val spTone = view.findViewById<Spinner>(R.id.spTone)

        spSubject.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            listOf("General") + subjectNames()
        )
        spTone.adapter = ArrayAdapter(
            this,
            android.R.layout.simple_spinner_dropdown_item,
            NotificationHelper.TONES
        )

        var pickedMinutes = 18 * 60
        btnTime.text = StudyDates.clock(pickedMinutes)

        btnTime.setOnClickListener {
            TimePickerDialog(
                this,
                { _, hour, minute ->
                    pickedMinutes = hour * 60 + minute
                    btnTime.text = StudyDates.clock(pickedMinutes)
                },
                pickedMinutes / 60,
                pickedMinutes % 60,
                false
            ).show()
        }

        cbRemind.setOnCheckedChangeListener { _, checked ->
            btnTime.isEnabled = checked
            spTone.isEnabled = checked
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("New study task")
            .setView(view)
            .setPositiveButton("Add", null)
            .setNegativeButton("Cancel", null)
            .create()

        // Set the button click here so the dialog stays open if the title is empty
        dialog.setOnShowListener {
            dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val title = etTitle.text.toString().trim()
                if (title.isEmpty()) {
                    etTitle.error = "Enter what you will study"
                    return@setOnClickListener
                }

                val duration = etDuration.text.toString().toIntOrNull()?.coerceIn(5, 600) ?: 60
                val repeat = etRepeat.text.toString().toIntOrNull()?.coerceIn(1, 60) ?: 1
                val subject = spSubject.selectedItem.toString().let {
                    if (it == "General") "" else it
                }
                val time = if (cbRemind.isChecked) pickedMinutes else -1

                addTasks(title, subject, time, duration, spTone.selectedItemPosition, repeat)
                dialog.dismiss()
            }
        }
        dialog.show()
    }

    private fun addTasks(
        title: String,
        subject: String,
        time: Int,
        duration: Int,
        tone: Int,
        repeat: Int
    ) {
        val all = StudyStore.load(this)
        val baseId = System.currentTimeMillis()

        for (i in 0 until repeat) {
            val task = StudyTask(
                id = baseId + i,
                title = title,
                subject = subject,
                date = StudyDates.addDays(selectedKey, i),
                timeMinutes = time,
                durationMin = duration,
                tone = tone,
                done = false
            )
            all.add(task)
            ReminderScheduler.schedule(this, task)
        }

        StudyStore.save(this, all)
        refresh()

        Toast.makeText(
            this,
            if (repeat == 1) "Task added" else "Added for $repeat days",
            Toast.LENGTH_SHORT
        ).show()
    }
}