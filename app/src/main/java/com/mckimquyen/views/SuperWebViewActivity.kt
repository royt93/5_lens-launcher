package com.mckimquyen.views

import android.annotation.SuppressLint
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Bundle
import android.util.TypedValue
import android.view.View
import android.view.ViewGroup
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import androidx.activity.addCallback
import androidx.appcompat.widget.Toolbar
import androidx.constraintlayout.widget.ConstraintLayout
import androidx.webkit.WebSettingsCompat
import androidx.webkit.WebViewFeature
import com.google.android.material.progressindicator.LinearProgressIndicator
import com.mckimquyen.R
import com.mckimquyen.util.UIUtils
import com.mckimquyen.util.isAllowedWebViewUrl
import com.mckimquyen.ui.ActBase

/** Subresource failures (an image, script or font) must not hide a page that did load. */
internal fun shouldShowErrorLayout(request: WebResourceRequest?): Boolean = request?.isForMainFrame != false

class SuperWebViewActivity : ActBase() {
    companion object {
        const val KEY_TITLE = "KEY_TITLE"
        const val KEY_URL = "KEY_URL"
    }

    private var currentTitle: String = ""
    private var currentWebsite: String = "https://www.facebook.com/loitp93/"
    // lateinit is safe here: setupViews() assigns all five together only after the URL allowlist check; an invalid URL finishes
    // before that point, and onDestroy guards webView with ::webView.isInitialized before touching it.
    private lateinit var webView: WebView
    private lateinit var progressIndicator: LinearProgressIndicator
    private lateinit var errorLayout: ConstraintLayout
    private lateinit var retryButton: Button
    private lateinit var toolbar: Toolbar

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        UIUtils.setupEdgeToEdge1(window)
        setContentView(R.layout.act_super_wv)
        UIUtils.setupEdgeToEdge2(findViewById(R.id.rootLayout))

        // Set status bar icons dynamically based on night mode
        val isNightMode = (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES
        androidx.core.view.WindowCompat.getInsetsController(window, window.decorView).apply {
            isAppearanceLightStatusBars = !isNightMode
            val surface = com.google.android.material.color.MaterialColors.getColor(this@SuperWebViewActivity,
                com.google.android.material.R.attr.colorSurface, javaClass.simpleName)
            isAppearanceLightNavigationBars = com.google.android.material.color.MaterialColors.isColorLight(surface)
        }

        currentTitle = intent?.getStringExtra(KEY_TITLE) ?: ""
        currentWebsite = intent?.getStringExtra(KEY_URL) ?: ""

        // Reject anything outside the exact HTTPS host allowlist before touching the WebView.
        if (!isAllowedWebViewUrl(currentWebsite)) {
            finish()
            return
        }

        setupViews()
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun setupViews() {
        webView = findViewById(R.id.webView)
        progressIndicator = findViewById(R.id.progressIndicator)
        errorLayout = findViewById(R.id.errorLayout)
        retryButton = findViewById(R.id.retryButton)

        toolbar = findViewById(R.id.toolbar)
        setSupportActionBar(toolbar)

        supportActionBar?.setDisplayHomeAsUpEnabled(true)
        supportActionBar?.setDisplayShowHomeEnabled(true)

        toolbar.setNavigationOnClickListener {
            onBack()
        }
        supportActionBar?.title = currentTitle

        webView.webViewClient = MyWebViewClient()
        webView.webChromeClient = MyWebChromeClient()
        with(webView.settings) {
            // loitp.notion.site is client-rendered; JS is required for the allowlisted domain only.
            javaScriptEnabled = true
            // Enable DOM storage API
            domStorageEnabled = false
            // Disable support for zooming using webView's on-screen zoom controls and gestures
            setSupportZoom(false)
            // Set text zoom to increase font size
            textZoom = 120
            // No local file or content:// access is ever needed for remote allowlisted pages.
            allowFileAccess = false
            allowContentAccess = false
            mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
        }
        if (WebViewFeature.isFeatureSupported(WebViewFeature.SAFE_BROWSING_ENABLE)) {
            WebSettingsCompat.setSafeBrowsingEnabled(webView.settings, true)
        }
        // If dark theme is turned on, automatically render all web contents using a dark theme
        if (WebViewFeature.isFeatureSupported(WebViewFeature.ALGORITHMIC_DARKENING)) {
            when (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) {
                Configuration.UI_MODE_NIGHT_YES -> {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, true)
                }

                Configuration.UI_MODE_NIGHT_NO, Configuration.UI_MODE_NIGHT_UNDEFINED -> {
                    WebSettingsCompat.setAlgorithmicDarkeningAllowed(webView.settings, false)
                }
            }
        }

        webView.loadUrl(currentWebsite)

        /**
         * Theme Swipe-to-refresh layout
         */
        val spinnerTypedValue = TypedValue()
        theme.resolveAttribute(
            androidx.appcompat.R.attr.colorPrimary, spinnerTypedValue, true
        )

        val backgroundTypedValue = TypedValue()
        theme.resolveAttribute(
            androidx.appcompat.R.attr.colorPrimary, backgroundTypedValue, true
        )
//        val backgroundColor = backgroundTypedValue.resourceId
//        binding.srl.setProgressBackgroundColorSchemeResource(backgroundColor)

//        webView.viewTreeObserver.addOnScrollChangedListener {
//            root.isEnabled = webView.scrollY == 0
//        }

        /**
         * If there's no web page history, close the application
         */
        val mCallback = onBackPressedDispatcher.addCallback(this) {
            onBack()
        }
        mCallback.isEnabled = true
    }

    private fun onBack() {
        if (webView.canGoBack()) {
            webView.goBack()
        } else {
            finish()
        }
    }

    private inner class MyWebViewClient : WebViewClient() {

        override fun shouldOverrideUrlLoading(
            view: WebView?, request: WebResourceRequest?,
        ): Boolean {
            val url = request?.url ?: return true
            if (isAllowedWebViewUrl(url.toString())) {
                // Stay in-app for the allowlisted host.
                return false
            }
            val scheme = url.scheme?.lowercase()
            if (scheme != "http" && scheme != "https") {
                // Reject javascript:, file:, content:, data:, intent: and other dangerous schemes.
                return true
            }
            val viewIntent = Intent(Intent.ACTION_VIEW, url)
            if (viewIntent.resolveActivity(packageManager) != null) {
                startActivity(viewIntent)
            }
            return true
        }

        override fun onPageStarted(view: WebView?, url: String?, favicon: Bitmap?) {
            super.onPageStarted(view, url, favicon)
            webView.visibility = View.VISIBLE
            errorLayout.visibility = View.GONE
            progressIndicator.visibility = View.VISIBLE
        }

        override fun onPageFinished(view: WebView?, url: String?) {
            super.onPageFinished(view, url)
            progressIndicator.visibility = View.INVISIBLE
//            toolbar.title = view?.title

            // Add horizontal padding to web content
            view?.evaluateJavascript(
                """
                (function() {
                    var style = document.createElement('style');
                    style.innerHTML = 'body { padding-left: 16px !important; padding-right: 16px !important; }';
                    document.head.appendChild(style);
                })();
                """.trimIndent(),
                null
            )
        }

        override fun onReceivedError(
            view: WebView?, request: WebResourceRequest?, error: WebResourceError?,
        ) {
            super.onReceivedError(view, request, error)
            if (!shouldShowErrorLayout(request)) return
            webView.visibility = View.GONE
            errorLayout.visibility = View.VISIBLE
            retryButton.setOnClickListener {
                if (view?.url.isNullOrEmpty()) {
                    view?.loadUrl(currentWebsite)
                } else {
                    view.reload()
                }
            }
        }

    }

    /**
     * Update the progress bar when loading a webpage
     */
    private inner class MyWebChromeClient : WebChromeClient() {
        override fun onProgressChanged(view: WebView?, newProgress: Int) {
            super.onProgressChanged(view, newProgress)
            progressIndicator.progress = newProgress
        }
    }
    /**
     * Fix BUG-11: WebView phải được destroy đúng cách trong onDestroy().
     * WebView là nguồn memory leak nổi tiếng trên Android nếu không cleanup.
     */
    override fun onDestroy() {
        if (::webView.isInitialized) {
            webView.stopLoading()
            webView.clearHistory()
            webView.loadUrl("about:blank")  // Clear content để giải phóng bộ nhớ renderer
            (webView.parent as? ViewGroup)?.removeView(webView)
            webView.destroy()
        }
        super.onDestroy()
    }
}
