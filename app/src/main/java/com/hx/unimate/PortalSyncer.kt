package com.hx.unimate

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.CookieManager
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebView
import android.webkit.WebViewClient
import org.json.JSONArray
import org.json.JSONObject

data class SyncResult(val profile: Profile?, val attendanceJson: String)

/**
 * Logs in to the portal inside an invisible WebView and reads data from it.
 *  - fetchProfile = true : name, degree, semester, section + attendance (used at login)
 *  - fetchProfile = false: attendance only (used by "Sync attendance")
 * Must be created and started on the main thread.
 */
class PortalSyncer(
    context: Context,
    private val arid: String,
    private var password: String,
    private val fetchProfile: Boolean,
    private val onSuccess: (SyncResult) -> Unit,
    private val onError: (message: String, loginFailed: Boolean) -> Unit,
    private val onProgress: (String) -> Unit = {}
) {

    private enum class Step(val page: String) {
        INFO("student_information"),
        ENROLLMENT("student_enrollment"),
        ATTENDANCE("student_attendance")
    }

    private companion object {
        const val PORTAL_HOST = "umsportal.uaar.edu.pk"
        const val BASE_URL = "http://$PORTAL_HOST/arid/public"
        const val LOGIN_URL = "$BASE_URL/student_login"
        const val MAX_ATTEMPTS = 8

        // Reads the first table on the page (also works with DataTables paging)
        val TABLE_JS = """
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

        // Finds the "Name" and "Degree" labels and reads the value box next to them
        val INFO_JS = """
            (function() {
                function clean(s) { return (s || '').replace(/\s+/g, ' ').trim(); }

                var inputs = Array.from(document.querySelectorAll('input, textarea, select'))
                    .filter(function(i) { return i.type !== 'hidden'; });
                var labels = Array.from(document.querySelectorAll(
                    'label, div, span, p, td, th, dt, h5, h6'));

                function valueOf(inp) {
                    return clean(inp.value || inp.getAttribute('value') || inp.textContent);
                }

                function fieldValue(name) {
                    for (var i = 0; i < labels.length; i++) {
                        var el = labels[i];
                        if (el.children.length > 0) { continue; }
                        if (clean(el.textContent).toLowerCase() !== name) { continue; }

                        var sib = el.nextElementSibling;
                        if (sib) {
                            var inp0 = sib.matches('input, textarea, select')
                                ? sib : sib.querySelector('input, textarea, select');
                            if (inp0) { return valueOf(inp0); }
                            var t = clean(sib.textContent);
                            if (t) { return t; }
                        }

                        for (var j = 0; j < inputs.length; j++) {
                            if (el.compareDocumentPosition(inputs[j]) &
                                Node.DOCUMENT_POSITION_FOLLOWING) {
                                return valueOf(inputs[j]);
                            }
                        }
                    }
                    return '';
                }

                return JSON.stringify({name: fieldValue('name'), degree: fieldValue('degree')});
            })();
        """.trimIndent()
    }

    private val handler = Handler(Looper.getMainLooper())
    private val webView = WebView(context.applicationContext)

    private val steps = ArrayDeque<Step>()
    private var current: Step? = null

    private var finished = false
    private var loginAttempted = false
    private var extracting = false
    private var httpErrorCode = 0

    private var name = ""
    private var degree = ""
    private var semester: Int? = null
    private var section = ""
    private var attendanceJson = ""

    fun start() {
        if (fetchProfile) {
            steps.add(Step.INFO)
            steps.add(Step.ENROLLMENT)
        }
        steps.add(Step.ATTENDANCE)

        val timeout = if (fetchProfile) 90_000L else 45_000L
        handler.postDelayed(
            { fail("Timed out. Check your internet connection and try again.") },
            timeout
        )

        onProgress("Signing in...")

        // Start from a clean session so the login always runs the same way
        CookieManager.getInstance().removeAllCookies {
            handler.post {
                if (!finished) {
                    setupWebView()
                    webView.loadUrl(LOGIN_URL)
                }
            }
        }
    }

    fun cancel() {
        if (!finished) {
            finished = true
            cleanup()
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupWebView() {
        webView.settings.apply {
            javaScriptEnabled = true
            domStorageEnabled = true
            allowFileAccess = false
            allowContentAccess = false
            // Look like normal mobile Chrome (the portal rejects the "; wv" marker)
            userAgentString = userAgentString.replace("; wv", "")
        }

        webView.webViewClient = object : WebViewClient() {

            override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
                httpErrorCode = 0
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                if (finished) return

                if (httpErrorCode != 0) {
                    fail("Portal error $httpErrorCode. Please try again later.")
                    return
                }

                val uri = Uri.parse(url ?: "")
                if (uri.host != PORTAL_HOST) return
                val path = uri.path ?: ""
                val step = current

                when {
                    path.contains("login", ignoreCase = true) -> {
                        if (!loginAttempted) {
                            submitLogin()
                        } else {
                            fail("Login failed. Check your ARID number and password.", true)
                        }
                    }

                    // First page after a successful login
                    step == null -> goNext()

                    path.contains(step.page) && !extracting -> {
                        extracting = true
                        extract(0)
                    }
                }
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?
            ) {
                if (request?.isForMainFrame == true) {
                    fail("Unable to reach the portal. Check your internet connection.")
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

    private fun submitLogin() {
        loginAttempted = true

        val safeArid = JSONObject.quote(arid)
        val safePassword = JSONObject.quote(password)

        val js = """
            (function() {
                const reg = document.querySelector('#regno');
                const pass = document.querySelector('#password');
                const button = document.querySelector('button.loginbtn');
                if (!reg || !pass || !button) { return 'FIELDS_NOT_FOUND'; }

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

        webView.evaluateJavascript(js) { result ->
            if (finished) return@evaluateJavascript
            if (result == "\"LOGIN_CLICKED\"") {
                password = ""
            } else {
                fail("Login form not found. The portal page may have changed.")
            }
        }
    }

    private fun goNext() {
        val next = steps.removeFirstOrNull()
        if (next == null) {
            finishAll()
            return
        }

        current = next
        extracting = false

        onProgress(
            when (next) {
                Step.INFO -> "Reading your profile..."
                Step.ENROLLMENT -> "Detecting your semester..."
                Step.ATTENDANCE -> "Reading attendance..."
            }
        )
        webView.loadUrl("$BASE_URL/${next.page}")
    }

    // evaluateJavascript returns a quoted/escaped JS string; turn it back into plain text
    private fun unquote(raw: String?): String =
        try {
            JSONArray("[$raw]").getString(0)
        } catch (e: Exception) {
            ""
        }

    private fun extract(attempt: Int) {
        if (finished) return
        val step = current ?: return
        val js = if (step == Step.INFO) INFO_JS else TABLE_JS

        webView.evaluateJavascript(js) { raw ->
            if (finished) return@evaluateJavascript

            val json = unquote(raw)
            val done = handleResult(step, json, attempt >= MAX_ATTEMPTS)

            if (finished) return@evaluateJavascript
            if (done) {
                goNext()
            } else {
                // The page may still be loading, try again shortly
                handler.postDelayed({ extract(attempt + 1) }, 700)
            }
        }
    }

    // Returns true when this step is complete
    private fun handleResult(step: Step, json: String, lastAttempt: Boolean): Boolean {
        var obj: JSONObject? = null
        try {
            obj = JSONObject(json)
        } catch (e: Exception) {
            // not ready yet
        }

        val status = obj?.optString("status", "") ?: ""
        val rowCount = obj?.optJSONArray("rows")?.length() ?: 0

        return when (step) {
            Step.INFO -> {
                val n = obj?.optString("name", "")?.trim().orEmpty()
                val d = obj?.optString("degree", "")?.trim().orEmpty()
                if (n.isNotEmpty()) name = n
                if (d.isNotEmpty()) degree = d
                (name.isNotEmpty() && degree.isNotEmpty()) || lastAttempt
            }

            Step.ENROLLMENT -> {
                if (rowCount > 0) {
                    val (sem, sec) = ClassInfoParser.fromTable(json)
                    semester = sem
                    section = sec
                    true
                } else {
                    lastAttempt
                }
            }

            Step.ATTENDANCE -> {
                when {
                    rowCount > 0 -> {
                        attendanceJson = json
                        true
                    }
                    !lastAttempt -> false
                    // Table exists but has no rows: nothing published yet
                    status == "OK" -> {
                        attendanceJson = json
                        true
                    }
                    else -> {
                        fail("Attendance table not found on the portal.")
                        true
                    }
                }
            }
        }
    }

    private fun finishAll() {
        val profile = if (fetchProfile) {
            var sem = semester
            var sec = section

            // Fallback: the attendance table also has Semester No and Section columns
            if (sem == null || sec.isEmpty()) {
                val (s2, c2) = ClassInfoParser.fromTable(attendanceJson)
                if (sem == null) sem = s2
                if (sec.isEmpty()) sec = c2
            }
            Profile(name, degree, sem, sec)
        } else {
            null
        }

        succeed(SyncResult(profile, attendanceJson))
    }

    private fun succeed(result: SyncResult) {
        if (finished) return
        finished = true
        cleanup()
        onSuccess(result)
    }

    private fun fail(message: String, loginFailed: Boolean = false) {
        if (finished) return
        finished = true
        cleanup()
        onError(message, loginFailed)
    }

    private fun cleanup() {
        handler.removeCallbacksAndMessages(null)
        password = ""
        CookieManager.getInstance().removeAllCookies(null)
        webView.stopLoading()
        handler.post { webView.destroy() }
    }
}