package com.hx.unimate

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : BaseActivity() {

    private lateinit var tvGreeting: TextView
    private lateinit var tvClassLine: TextView
    private lateinit var tvAvatar: TextView
    private lateinit var tvLogout: TextView
    private lateinit var tvHeadline: TextView
    private lateinit var tvNote: TextView
    private lateinit var tvLastSync: TextView
    private lateinit var btnSync: Button
    private lateinit var tvViewAll: TextView

    private var syncer: PortalSyncer? = null
    private var syncing = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Not logged in: go to the login screen first
        if (!SecureStore.isLoggedIn(this)) {
            openLogin()
            return
        }

        setContentView(R.layout.activity_main)

        tvGreeting = findViewById(R.id.tvGreeting)
        tvClassLine = findViewById(R.id.tvClassLine)
        tvAvatar = findViewById(R.id.tvAvatar)
        tvLogout = findViewById(R.id.tvLogout)
        tvHeadline = findViewById(R.id.tvHeadline)
        tvNote = findViewById(R.id.tvHeadlineNote)
        tvLastSync = findViewById(R.id.tvLastSync)
        btnSync = findViewById(R.id.btnSyncAttendance)
        tvViewAll = findViewById(R.id.tvViewAll)

        btnSync.setOnClickListener { startSync() }

        tvViewAll.setOnClickListener {
            startActivity(Intent(this, AttendanceActivity::class.java))
        }

        tvLogout.setOnClickListener {
            AlertDialog.Builder(this)
                .setTitle("Log out?")
                .setMessage("Your saved login and attendance data will be removed from this phone.")
                .setPositiveButton("Log out") { _, _ ->
                    syncer?.cancel()
                    ReminderScheduler.cancelAll(this)
                    SecureStore.clearAll(this)
                    openLogin()
                }
                .setNegativeButton("Cancel", null)
                .show()
        }

        findViewById<LinearLayout>(R.id.cardTimetable).setOnClickListener {
            showMessage("Timetable")
        }
        findViewById<LinearLayout>(R.id.cardAssignments).setOnClickListener {
            showMessage("Assignments")
        }
        findViewById<LinearLayout>(R.id.cardGpa).setOnClickListener {
            showMessage("GPA Calculator")
        }
        findViewById<LinearLayout>(R.id.cardStudyPlan).setOnClickListener {
            startActivity(Intent(this, StudyPlanActivity::class.java))
        }

        showProfile()
        showSavedData()
    }

    private fun openLogin() {
        val intent = Intent(this, LoginActivity::class.java)
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)
        startActivity(intent)
        finish()
    }

    // "Hi, Muhammad Haris Ali"  /  "BSCS 5A Evening"
    private fun showProfile() {
        val profile = SecureStore.getProfile(this)
        val name = profile?.displayName().orEmpty()
        val classLine = profile?.classLine().orEmpty()

        tvGreeting.text = if (name.isNotEmpty()) "Hi, $name" else "Hi"
        tvClassLine.text = classLine
        tvClassLine.visibility = if (classLine.isEmpty()) View.GONE else View.VISIBLE
        tvAvatar.text = name.firstOrNull()?.uppercase() ?: "U"
    }

    private fun startSync() {
        val arid = SecureStore.getArid(this)
        val password = SecureStore.getPassword(this)

        if (arid.isNullOrEmpty() || password.isNullOrEmpty()) {
            openLogin()
            return
        }

        syncer?.cancel()
        setSyncing(true)

        syncer = PortalSyncer(
            context = this,
            arid = arid,
            password = password,
            fetchProfile = false,
            onSuccess = { result ->
                SecureStore.saveAttendance(this, result.attendanceJson)
                setSyncing(false)
                Toast.makeText(this, "Attendance updated", Toast.LENGTH_SHORT).show()
            },
            onError = { message, loginFailed ->
                if (loginFailed) {
                    // Password was changed on the portal: log in again
                    ReminderScheduler.cancelAll(this)
                    SecureStore.clearAll(this)
                    Toast.makeText(
                        this,
                        "Your password seems to have changed. Please log in again.",
                        Toast.LENGTH_LONG
                    ).show()
                    openLogin()
                } else {
                    setSyncing(false)
                    Toast.makeText(this, message, Toast.LENGTH_LONG).show()
                }
            }
        ).also { it.start() }
    }

    private fun setSyncing(value: Boolean) {
        syncing = value
        btnSync.isEnabled = !value
        if (value) {
            btnSync.text = "Syncing..."
            tvLastSync.text = "Checking the portal..."
        } else {
            showSavedData()
        }
    }

    private fun showSavedData() {
        btnSync.text = if (syncing) "Syncing..." else "Sync attendance"

        val json = SecureStore.getAttendance(this)
        if (json == null) {
            tvHeadline.text = "Not synced"
            tvNote.text = "Tap Sync attendance to load your attendance"
            if (!syncing) tvLastSync.text = ""
            return
        }

        val subjects = AttendanceParser.parse(json)
        val available = subjects.count { it.isValid }

        if (subjects.isEmpty()) {
            tvHeadline.text = "No data yet"
            tvNote.text = "No attendance has been published on the portal yet."
        } else {
            tvHeadline.text =
                if (subjects.size == 1) "1 subject" else "${subjects.size} subjects"
            tvNote.text = if (available == subjects.size) {
                "Attendance is available for all subjects."
            } else {
                "Available for $available of ${subjects.size} subjects. " +
                        "The rest are not uploaded yet."
            }
        }

        if (!syncing) {
            val last = SecureStore.getLastSync(this)
            tvLastSync.text = if (last > 0) {
                "Last synced: " +
                        SimpleDateFormat("d MMM, h:mm a", Locale.getDefault()).format(Date(last))
            } else ""
        }
    }

    private fun showMessage(feature: String) {
        Toast.makeText(this, "$feature will be available soon!", Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        syncer?.cancel()
        super.onDestroy()
    }
}