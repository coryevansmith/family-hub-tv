package com.familyhub.tv

import android.annotation.SuppressLint
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.View
import android.view.WindowManager
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.TextView
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat

class MainActivity : AppCompatActivity() {

    private lateinit var webView: WebView
    private lateinit var errorOverlay: LinearLayout
    private lateinit var errorText: TextView

    private val prefs by lazy {
        getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    }

    private val retryHandler = Handler(Looper.getMainLooper())
    private val autoRetryRunnable = Runnable {
        if (errorOverlay.visibility == View.VISIBLE) {
            hideErrorOverlay()
            webView.loadUrl(getKioskUrl())
        }
    }

    private var lastLoadedUrl: String = BuildConfig.DEFAULT_KIOSK_URL
    private var backLongPressHandled = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        applyKeepScreenOn(isKeepScreenOnEnabled())
        setContentView(R.layout.activity_main)
        hideSystemBars()

        webView = findViewById(R.id.kiosk_webview)
        errorOverlay = findViewById(R.id.error_overlay)
        errorText = findViewById(R.id.error_text)

        findViewById<Button>(R.id.btn_retry).setOnClickListener {
            hideErrorOverlay()
            webView.loadUrl(getKioskUrl())
        }
        findViewById<Button>(R.id.btn_change_url).setOnClickListener {
            showUrlDialog()
        }

        configureWebView()
        lastLoadedUrl = getKioskUrl()
        webView.loadUrl(lastLoadedUrl)
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configureWebView() {
        val cookieManager = CookieManager.getInstance()
        cookieManager.setAcceptCookie(true)
        cookieManager.setAcceptThirdPartyCookies(webView, false)

        with(webView.settings) {
            javaScriptEnabled = true
            domStorageEnabled = true // Preserves per-device theme & layout in localStorage
            databaseEnabled = true
            cacheMode = WebSettings.LOAD_DEFAULT
            loadWithOverviewMode = true
            useWideViewPort = true
            builtInZoomControls = false
            displayZoomControls = false
            setSupportZoom(false)
            mediaPlaybackRequiresUserGesture = true
            userAgentString = "$userAgentString FamilyHubTV/1.1"
        }

        webView.isFocusable = true
        webView.isFocusableInTouchMode = true
        webView.webChromeClient = WebChromeClient()
        webView.webViewClient = object : WebViewClient() {
            override fun shouldOverrideUrlLoading(
                view: WebView?,
                request: WebResourceRequest?,
            ): Boolean {
                val targetUri = request?.url ?: return false
                val targetHost = targetUri.host ?: return false
                val configuredHost = Uri.parse(getKioskUrl()).host
                // Keep navigation inside the configured Family Hub host.
                return targetHost != configuredHost
            }

            override fun onPageFinished(view: WebView?, url: String?) {
                super.onPageFinished(view, url)
                if (url != null) {
                    lastLoadedUrl = url
                }
                CookieManager.getInstance().flush()
                hideErrorOverlay()
            }

            override fun onReceivedError(
                view: WebView?,
                request: WebResourceRequest?,
                error: WebResourceError?,
            ) {
                super.onReceivedError(view, request, error)
                if (request?.isForMainFrame == true) {
                    showErrorOverlay(error?.description?.toString() ?: "Connection error")
                }
            }
        }
    }

    private fun hideSystemBars() {
        WindowCompat.setDecorFitsSystemWindows(window, false)
        val controller = WindowInsetsControllerCompat(window, window.decorView)
        controller.systemBarsBehavior =
            WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        controller.hide(WindowInsetsCompat.Type.systemBars())
    }

    private fun isKeepScreenOnEnabled(): Boolean {
        return prefs.getBoolean(KEY_KEEP_SCREEN_ON, true)
    }

    private fun applyKeepScreenOn(enabled: Boolean) {
        if (enabled) {
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        } else {
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        }
    }

    private fun scheduleAutoRetry() {
        retryHandler.removeCallbacks(autoRetryRunnable)
        retryHandler.postDelayed(autoRetryRunnable, AUTO_RETRY_DELAY_MS)
    }

    private fun cancelAutoRetry() {
        retryHandler.removeCallbacks(autoRetryRunnable)
    }

    private fun showErrorOverlay(reason: String) {
        errorText.text = getString(
            R.string.error_loading,
            "$reason (retrying automatically in 15s)",
            getKioskUrl(),
        )
        errorOverlay.visibility = View.VISIBLE
        findViewById<Button>(R.id.btn_retry).requestFocus()
        scheduleAutoRetry()
    }

    private fun hideErrorOverlay() {
        cancelAutoRetry()
        errorOverlay.visibility = View.GONE
    }

    private fun getKioskUrl(): String {
        return prefs.getString(KEY_KIOSK_URL, BuildConfig.DEFAULT_KIOSK_URL)
            ?.takeIf { it.startsWith("https://") }
            ?: BuildConfig.DEFAULT_KIOSK_URL
    }

    private fun saveKioskUrl(raw: String) {
        val trimmed = raw.trim()
        if (!trimmed.startsWith("https://")) return
        prefs.edit().putString(KEY_KIOSK_URL, trimmed).apply()
        hideErrorOverlay()
        webView.loadUrl(trimmed)
    }

    private fun showSettingsMenu() {
        val keepAwake = isKeepScreenOnEnabled()
        val options = arrayOf(
            "Reload Dashboard",
            "Open Kiosk PIN Unlock",
            "Keep Screen On: ${if (keepAwake) "ON" else "OFF"}",
            "Change Kiosk URL",
            "Clear Cache & Reload",
        )
        AlertDialog.Builder(this)
            .setTitle("Family Hub TV")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        hideErrorOverlay()
                        webView.reload()
                    }
                    1 -> {
                        hideErrorOverlay()
                        val base = Uri.parse(getKioskUrl())
                        val unlockUrl = "${base.scheme}://${base.authority}/kiosk/unlock"
                        webView.loadUrl(unlockUrl)
                    }
                    2 -> {
                        val next = !keepAwake
                        prefs.edit().putBoolean(KEY_KEEP_SCREEN_ON, next).apply()
                        applyKeepScreenOn(next)
                    }
                    3 -> showUrlDialog()
                    4 -> {
                        hideErrorOverlay()
                        webView.clearCache(true)
                        webView.loadUrl(getKioskUrl())
                    }
                }
            }
            .setNegativeButton("Close", null)
            .show()
    }

    private fun showUrlDialog() {
        val input = EditText(this).apply {
            setText(getKioskUrl())
            hint = "https://your-family-hub.com/kiosk"
            setSingleLine(true)
        }
        AlertDialog.Builder(this)
            .setTitle("Kiosk URL")
            .setMessage("Enter the HTTPS URL of your Family Hub /kiosk page.")
            .setView(input)
            .setPositiveButton("Save") { _, _ ->
                saveKioskUrl(input.text.toString())
            }
            .setNegativeButton("Cancel", null)
            .show()
    }

    override fun onKeyLongPress(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            backLongPressHandled = true
            showSettingsMenu()
            return true
        }
        return super.onKeyLongPress(keyCode, event)
    }

    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_MENU) {
            showSettingsMenu()
            return true
        }
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            event?.startTracking()
            return true
        }
        return super.onKeyDown(keyCode, event)
    }

    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        if (keyCode == KeyEvent.KEYCODE_BACK) {
            if (backLongPressHandled) {
                backLongPressHandled = false
                return true
            }
            if (webView.canGoBack()) {
                webView.goBack()
            } else {
                finish()
            }
            return true
        }
        return super.onKeyUp(keyCode, event)
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) hideSystemBars()
    }

    override fun onResume() {
        super.onResume()
        if (errorOverlay.visibility == View.VISIBLE) {
            scheduleAutoRetry()
        }
    }

    override fun onPause() {
        super.onPause()
        cancelAutoRetry()
        CookieManager.getInstance().flush()
    }

    override fun onDestroy() {
        cancelAutoRetry()
        webView.destroy()
        super.onDestroy()
    }

    companion object {
        private const val PREFS_NAME = "family_hub_tv_prefs"
        private const val KEY_KIOSK_URL = "kiosk_url"
        private const val KEY_KEEP_SCREEN_ON = "keep_screen_on"
        private const val AUTO_RETRY_DELAY_MS = 15_000L
    }
}
