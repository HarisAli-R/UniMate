package com.hx.unimate

import android.os.Bundle
import android.widget.Button
import android.widget.EditText
import android.widget.Toast

class UniversityPortalActivity : BaseActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_university_portal)

        val aridNumber = findViewById<EditText>(R.id.etUniversityEmail)
        val password = findViewById<EditText>(R.id.etUniversityPassword)
        val connect = findViewById<Button>(R.id.btnConnectPortal)

        aridNumber.hint = "Enter your ARID number"

        connect.setOnClickListener {
            val arid = aridNumber.text.toString().trim().uppercase()
            val userPassword = password.text.toString()

            if (arid.isEmpty() || userPassword.isEmpty()) {
                Toast.makeText(
                    this,
                    "Please enter your ARID number and password",
                    Toast.LENGTH_SHORT
                ).show()
            } else {
                SecureStore.saveCredentials(this, arid, userPassword)
                password.text.clear()
                setResult(RESULT_OK)
                finish()
            }
        }
    }
}