package com.bondok.videodownloader

import android.Manifest
import android.app.Activity
import android.widget.PopupMenu
import android.webkit.WebStorage
import android.webkit.WebSettings
import android.webkit.CookieManager
import android.view.WindowManager
import android.app.AlertDialog
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

class MainActivity : Activity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var bubble: View
    private val handler = Handler(Looper.getMainLooper())
    private var readClipboard = false
    private val prefs by lazy { getSharedPreferences("settings", MODE_PRIVATE) }
    private var incognito = false
    private var fullScreen: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null

    // Polls the page: show the floating icon only while a video is playing.
    private val videoCheck = object : Runnable {
        override fun run() {
            web.evaluateJavascript(
                "Array.from(document.querySelectorAll('video')).some(v => !v.paused)"
            ) { bubble.visibility = if (it == "true") View.VISIBLE else View.GONE }
            handler.postDelayed(this, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        address = EditText(this).apply {
            hint = "اكتب أو الصق رابط"
            setSingleLine()
            imeOptions = EditorInfo.IME_ACTION_GO
            setOnEditorActionListener { _, _, _ -> open(text.toString()); true }
        }
        web = WebView(this).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            webChromeClient = object : WebChromeClient() {
                override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                    fullScreen = view
                    fullScreenCallback = callback
                    (window.decorView as FrameLayout).addView(view, MATCH_PARENT, MATCH_PARENT)
                }

                override fun onHideCustomView() {
                    fullScreen?.let { (window.decorView as FrameLayout).removeView(it) }
                    fullScreen = null
                    fullScreenCallback = null
                }
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView, request: WebResourceRequest) =
                    request.url.scheme !in listOf("http", "https")

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    address.setText(url)
                }
            }
        }

        val toolbar = LinearLayout(this).apply {
            addView(button("تنزيل") { askQuality(web.url ?: address.text.toString()) })
            addView(button("فيديوهاتي") {
                startActivity(Intent(this@MainActivity, LibraryActivity::class.java))
            })
            val more = button("☰ المزيد") {}
            more.setOnClickListener { showMenu(it) }
            addView(more)
        }

        bubble = floatingIcon(this).apply {
            visibility = View.GONE
            setOnClickListener { askQuality(web.url ?: "") }
            makeDraggable { dx, dy -> translationX += dx; translationY += dy }
        }
        val page = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(bubble, FrameLayout.LayoutParams(dp(60), dp(60), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(dp(16), dp(16), dp(16), dp(32)) })
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            addView(address, MATCH_PARENT, WRAP_CONTENT)
            addView(toolbar, MATCH_PARENT, WRAP_CONTENT)
            addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
        })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        // Clear leftovers if the app was killed while in incognito mode.
        if (prefs.getBoolean("incognitoUsed", false)) {
            clearBrowsingData()
            prefs.edit().putBoolean("incognitoUsed", false).apply()
        }
        web.loadUrl("https://www.google.com")
        handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    private fun handle(intent: Intent) {
        when (intent.action) {
            Intent.ACTION_SEND -> findUrl(intent.getStringExtra(Intent.EXTRA_TEXT))?.let { askQuality(it) }
            BubbleService.ACTION_PASTE -> readClipboard = true
        }
    }

    // Android only allows reading the clipboard once the window has focus.
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (!hasFocus || !readClipboard) return
        readClipboard = false
        val clip = getSystemService(ClipboardManager::class.java).primaryClip
        val url = findUrl(clip?.getItemAt(0)?.coerceToText(this)?.toString())
        if (url != null) askQuality(url) else toast("انسخ رابط الفيديو الأول")
    }

    override fun onResume() {
        super.onResume()
        web.onResume()
        handler.post(videoCheck)
    }

    override fun onPause() {
        handler.removeCallbacks(videoCheck)
        web.onPause()
        super.onPause()
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (fullScreen != null) fullScreenCallback?.onCustomViewHidden()
        else if (web.canGoBack()) web.goBack() else @Suppress("DEPRECATION") super.onBackPressed()
    }

    override fun onDestroy() {
        if (incognito) clearBrowsingData()
        super.onDestroy()
    }

    private fun showMenu(anchor: View) {
        val wifiOnly = prefs.getBoolean("wifiOnly", false)
        PopupMenu(this, anchor).apply {
            menu.add(0, 1, 0, "الأيقونة الطايرة")
            menu.add(0, 2, 1, if (wifiOnly) "الشبكة: واي فاي فقط" else "الشبكة: واي فاي وبيانات الهاتف")
            menu.add(0, 3, 2, if (incognito) "إيقاف الوضع الخفي" else "تشغيل الوضع الخفي")
            setOnMenuItemClickListener {
                when (it.itemId) {
                    1 -> toggleOverlay()
                    2 -> {
                        prefs.edit().putBoolean("wifiOnly", !wifiOnly).apply()
                        toast(if (wifiOnly) "التنزيل على الواي فاي والبيانات" else "التنزيل على الواي فاي فقط")
                    }
                    3 -> setIncognito(!incognito)
                }
                true
            }
            show()
        }
    }

    // WebView has one shared profile, so data is wiped on both entering and leaving.
    private fun setIncognito(on: Boolean) {
        incognito = on
        prefs.edit().putBoolean("incognitoUsed", on).apply()
        clearBrowsingData()
        web.settings.cacheMode = if (on) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        address.imeOptions = EditorInfo.IME_ACTION_GO or
            if (on) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0
        address.hint = if (on) "وضع خفي: اكتب أو الصق رابط" else "اكتب أو الصق رابط"
        address.setText("")
        web.loadUrl("https://www.google.com")
        // Drop the pages visited before the switch from the back stack.
        handler.postDelayed({ web.clearHistory() }, 1000)
        toast(if (on) "الوضع الخفي شغال" else "تم مسح بيانات التصفح")
    }

    private fun clearBrowsingData() {
        CookieManager.getInstance().removeAllCookies(null)
        WebStorage.getInstance().deleteAllData()
        web.clearCache(true)
        web.clearHistory()
        web.clearFormData()
    }

    private fun findUrl(text: String?) = text?.let { Regex("https?://\\S+").find(it)?.value }

    private fun open(input: String) {
        val text = input.trim()
        web.loadUrl(
            when {
                text.startsWith("http://") || text.startsWith("https://") -> text
                "." in text && " " !in text -> "https://$text"
                else -> "https://www.google.com/search?q=" + Uri.encode(text)
            }
        )
    }

    private fun askQuality(url: String) {
        if (findUrl(url) == null) return toast("مفيش رابط صالح")
        val labels = arrayOf("أعلى جودة", "720p", "480p", "صوت فقط MP3")
        val values = arrayOf("best", "720", "480", "mp3")
        AlertDialog.Builder(this)
            .setTitle("اختار الجودة")
            .setItems(labels) { _, i ->
                startForegroundService(
                    Intent(this, DownloadService::class.java)
                        .putExtra("url", url)
                        .putExtra("quality", values[i])
                )
                toast("بدأ التنزيل، تابعه من الإشعارات")
            }
            .show()
    }

    private fun toggleOverlay() {
        if (!Settings.canDrawOverlays(this)) {
            toast("فعّل الظهور فوق التطبيقات وارجع دوس تاني")
            startActivity(
                Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:$packageName"))
            )
            return
        }
        val service = Intent(this, BubbleService::class.java)
        if (BubbleService.running) stopService(service) else startForegroundService(service)
    }

    private fun button(label: String, action: () -> Unit) = Button(this).apply {
        text = label
        textSize = 12f
        setOnClickListener { action() }
        layoutParams = LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f)
    }

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
