package com.hx.unimate

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.ProgressBar
import android.widget.TextView
import androidx.activity.OnBackPressedCallback
import org.json.JSONArray
import org.json.JSONObject

class PortalBrowserActivity : BaseActivity() {

    private lateinit var webView: WebView
    private lateinit var progressBar: ProgressBar
    private lateinit var statusText: TextView

    private var aridNumber = ""
    private var portalPassword = ""
    private var loginAttempted = false
    private var attendanceRequested = false
    private var extracting = false
    private var httpErrorCode = 0

    private val portalHost = "umsportal.uaar.edu.pk"
    private val portalUrl = "http://$portalHost/arid/public/student_login"
    private val attendanceUrl = "http://$portalHost/arid/public/student_attendance"

    // Reads the attendance table (also works if DataTables hides rows on other pages)
    private val attendanceJs = """
        (function() {
            var table = document.querySelector('table');
            if (!table) { return JSON.stringify({status: 'NO_TABLE'}); }

            var headers = Array.from(table.querySelectorAll('thead th'))
                .map(function(th) { return th.innerText.replace(/\s+/g, ' ').trim(); });

            var trs = null;
            try {
                if (window.jQuery && jQuery.fn.dataTable &&
                    jQuery.fn.dataTable.isDataTable(table)) {
                    trs = jQuery(table).DataTable().rows().nodes().toArray();
                }
            } catch (e) {}
            if (!trs) { trs = Array.from(table.querySelectorAll('tbody tr')); }

            var rows = [];
            trs.forEach(function(tr) {
                var cells = Array.from(tr.querySelectorAll('td'))
                    .map(function(td) { return td.innerText.replace(/\s+/g, ' ').trim(); });
                if (cells.length > 1) { rows.push(cells); }
            });

            return JSON.stringify({status: 'OK', headers: headers, rows: rows});
        })();
    """.trimIndent()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_portal_browser)

        aridNumber = intent.getStringExtra("ARID_NUMBER") ?: ""
        portalPassword = intent.getStringExtra("PORTAL_PASSWORD") ?: ""

        window.statusBarColor = Color.WHITE

        webView = findViewById(R.id.portalWebView)
        progressBar = findViewById(R.id.portalProgress)
        statusText = findViewById(R.id.tvPortalStatus)

        setupBackNavigation()
        setupWebView()

        webView.loadUrl(portalUrl)
    }

    private fun setupWebView() {

        webView.setBackgroundColor(Color.WHITE)

        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            loadsImagesAutomatically = true
            allowFileAccess = false
            allowContentAccess = false

            // Look like normal mobile Chrome (removes the "; wv" WebView marker)
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webChromeClient = WebChromeClient()

        webView.webViewClient = object : WebViewClient() {

            override fun onPageStarted(
                view: WebView?,
                url: String?,
                favicon: Bitmap?
            ) {
                httpErrorCode = 0
                progressBar.visibility = View.VISIBLE
                statusText.text = "Loading portal..."
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                progressBar.visibility = View.GONE

                if (httpErrorCode != 0) {
                    showPageDetails("Server error $httpErrorCode")
                    return
                }

                val pageUri = Uri.parse(url ?: "")
                val path = pageUri.path ?: ""

                if (pageUri.host != portalHost) {
                    statusText.text = "Portal page loaded"
                    return
                }

                val isLoginPage = path.contains("login", ignoreCase = true)
                val isAttendancePage = path.contains("student_attendance")

                when {
                    isLoginPage -> {
                        if (!loginAttempted) {
                            statusText.text = "Logging in..."
                            automateLogin()
                        } else {
                            statusText.text =
                                "Login page shown again. Check your ARID number and password."
                        }
                    }

                    isAttendancePage -> {
                        if (!extracting) {
                            extracting = true
                            statusText.text = "Reading attendance..."
                            extractAttendance(0)
                        }
                    }

                    !attendanceRequested -> {
                        // Logged in (any non-login page): go to attendance
                        attendanceRequested = true
                        statusText.text = "Opening attendance..."
                        view?.loadUrl(attendanceUrl)
                    }

                    else -> statusText.text = "Portal page loaded"
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    progressBar.visibility = View.GONE
                    statusText.text =
                        "Unable to load portal: ${error?.description}"
                }
            }

            override fun onReceivedHttpError(
                view: WebView?,
                request: WebResourceRequest?,
                errorResponse: WebResourceResponse?
            ) {
                if (request?.isForMainFrame == true) {
                    httpErrorCode = errorResponse?.statusCode ?: -1
                }
            }
        }
    }

    // evaluateJavascript returns a quoted/escaped JS string; turn it back into plain text
    private fun unquote(raw: String?): String =
        try {
            JSONArray("[$raw]").getString(0)
        } catch (e: Exception) {
            ""
        }

    private fun extractAttendance(attempt: Int) {
        if (isFinishing || isDestroyed) return

        webView.evaluateJavascript(attendanceJs) { raw ->
            if (isFinishing || isDestroyed) return@evaluateJavascript

            val json = unquote(raw)
            var status = "ERROR"
            var rowCount = 0

            try {
                val obj = JSONObject(json)
                status = obj.getString("status")
                if (status == "OK") rowCount = obj.getJSONArray("rows").length()
            } catch (e: Exception) {
                // page not ready yet
            }

            if (status == "OK" && rowCount > 0) {
                val intent = Intent(this, AttendanceActivity::class.java)
                intent.putExtra("ATTENDANCE_JSON", json)
                startActivity(intent)
                finish()
            } else if (attempt < 8) {
                // Table may still be loading, try again shortly
                webView.postDelayed({ extractAttendance(attempt + 1) }, 700)
            } else {
                extracting = false
                if (status == "OK") {
                    statusText.text = "No attendance has been published yet"
                } else {
                    showPageDetails("Attendance table not found")
                }
            }
        }
    }

    // Shows the page title and first part of its text, to see what the server sent
    private fun showPageDetails(prefix: String) {
        webView.evaluateJavascript(
            "(document.title + ' | ' + document.body.innerText.substring(0, 120))"
        ) { text ->
            statusText.text = "$prefix: $text"
        }
    }

    private fun automateLogin() {

        if (aridNumber.isEmpty() || portalPassword.isEmpty()) {
            statusText.text = "Login details missing"
            return
        }

        val safeArid = JSONObject.quote(aridNumber)
        val safePassword = JSONObject.quote(portalPassword)

        val javascript = """
            (function() {
                const reg = document.querySelector('#regno');
                const pass = document.querySelector('#password');
                const button = document.querySelector('button.loginbtn');

                if (!reg || !pass || !button) {
                    return 'FIELDS_NOT_FOUND';
                }

                reg.value = $safeArid;
                reg.dispatchEvent(new Event('input', {bubbles: true}));
                reg.dispatchEvent(new Event('change', {bubbles: true}));

                pass.value = $safePassword;
                pass.dispatchEvent(new Event('input', {bubbles: true}));
                pass.dispatchEvent(new Event('change', {bubbles: true}));

                button.click();

                return 'LOGIN_CLICKED';
            })();
        """.trimIndent()

        loginAttempted = true

        webView.evaluateJavascript(javascript) { result ->
            when (result) {
                "\"LOGIN_CLICKED\"" -> {
                    statusText.text = "Login submitted"
                    portalPassword = ""
                }
                "\"FIELDS_NOT_FOUND\"" -> {
                    loginAttempted = false
                    showPageDetails("Login fields not found")
                }
                else -> {
                    loginAttempted = false
                    statusText.text = "Unable to submit login"
                }
            }
        }
    }

    private fun setupBackNavigation() {
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    if (webView.canGoBack()) {
                        webView.goBack()
                    } else {
                        finish()
                    }
                }
            }
        )
    }

    override fun onDestroy() {
        portalPassword = ""
        aridNumber = ""
        // Log out of the portal session so it isn't left on the device
        CookieManager.getInstance().removeAllCookies(null)
        webView.destroy()
        super.onDestroy()
    }
}