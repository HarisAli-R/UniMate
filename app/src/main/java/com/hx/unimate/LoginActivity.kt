package com.hx.unimate

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.EditText
import android.widget.ProgressBar
import android.widget.TextView

class LoginActivity : BaseActivity() {

    private lateinit var etArid: EditText
    private lateinit var etPassword: EditText
    private lateinit var btnLogin: Button
    private lateinit var progress: ProgressBar
    private lateinit var tvStatus: TextView
    private lateinit var tvError: TextView

    private var syncer: PortalSyncer? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (SecureStore.isLoggedIn(this)) {
            openHome()
            return
        }

        setContentView(R.layout.activity_login)

        etArid = findViewById(R.id.etArid)
        etPassword = findViewById(R.id.etPassword)
        btnLogin = findViewById(R.id.btnLogin)
        progress = findViewById(R.id.progressLogin)
        tvStatus = findViewById(R.id.tvLoginStatus)
        tvError = findViewById(R.id.tvLoginError)

        btnLogin.setOnClickListener { attemptLogin() }

        etPassword.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                attemptLogin()
                true
            } else {
                false
            }
        }
    }

    private fun attemptLogin() {
        val arid = etArid.text.toString().trim().uppercase()
        val password = etPassword.text.toString()

        if (arid.isEmpty() || password.isEmpty()) {
            showError("Please enter your ARID number and password")
            return
        }

        setLoading(true)

        syncer?.cancel()
        syncer = PortalSyncer(
            context = this,
            arid = arid,
            password = password,
            fetchProfile = true,
            onSuccess = { result ->
                // Save only after the portal accepted the login
                SecureStore.saveLogin(this, arid, password)
                SecureStore.saveProfile(this, result.profile ?: Profile("", "", null, ""))
                SecureStore.saveAttendance(this, result.attendanceJson)
                openHome()
            },
            onError = { message, _ ->
                setLoading(false)
                showError(message)
            },
            onProgress = { text -> tvStatus.text = text }
        ).also { it.start() }
    }

    private fun setLoading(loading: Boolean) {
        btnLogin.isEnabled = !loading
        etArid.isEnabled = !loading
        etPassword.isEnabled = !loading
        progress.visibility = if (loading) View.VISIBLE else View.GONE
        tvStatus.visibility = if (loading) View.VISIBLE else View.GONE
        if (loading) {
            tvError.visibility = View.GONE
            tvStatus.text = "Signing in..."
        }
    }

    private fun showError(message: String) {
        tvError.text = message
        tvError.visibility = View.VISIBLE
    }

    private fun openHome() {
        startActivity(Intent(this, MainActivity::class.java))
        finish()
    }

    override fun onDestroy() {
        syncer?.cancel()
        super.onDestroy()
    }
}