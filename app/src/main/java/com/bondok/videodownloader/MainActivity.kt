package com.bondok.videodownloader

import android.Manifest
import android.webkit.WebStorage
import android.webkit.WebSettings
import android.webkit.CookieManager
import android.view.WindowManager
import android.app.AlertDialog
import android.webkit.WebResourceResponse
import android.graphics.Bitmap
import android.content.res.ColorStateList
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.text.format.Formatter
import android.view.Gravity
import android.view.View
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.view.ViewGroup.LayoutParams.WRAP_CONTENT
import android.view.inputmethod.EditorInfo
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.Toast

private const val BLANK = "about:blank"
private val MEDIA = Regex("\\.(mp4|m3u8|mpd|webm)(\\?|$)")

class MainActivity : BaseActivity() {
    private lateinit var web: WebView
    private lateinit var address: EditText
    private lateinit var bubble: View
    private val handler = Handler(Looper.getMainLooper())
    private var readClipboard = false
    private lateinit var close: View
    private lateinit var home: View
    private lateinit var homeItem: NavItem
    private lateinit var bubbleItem: NavItem
    private lateinit var incognitoButton: android.widget.ImageButton
    private lateinit var forwardAction: View
    private var mediaSeen = false
    private var bubbleHidden = false
    private val prefs by lazy { prefs() }
    private var incognito = false
    private var fullScreen: View? = null
    private var fullScreenCallback: WebChromeClient.CustomViewCallback? = null

    // Polls the page: show the floating icon only while a video is playing.
    private val videoCheck = object : Runnable {
        override fun run() {
            web.evaluateJavascript(
                "Array.from(document.querySelectorAll('video')).some(v => !v.paused)"
            ) {
                val found = (it == "true" || mediaSeen) && !bubbleHidden
                bubble.visibility = if (found) View.VISIBLE else View.GONE
            }
            bubbleItem.active(BubbleService.running)
            handler.postDelayed(this, 1500)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Tasks.load(this)
        // Restore the user's floating-button preference after the app process is recreated.
        if (prefs().getBoolean("bubbleEnabled", false)) {
            if (Settings.canDrawOverlays(this)) {
                startForegroundService(Intent(this, BubbleService::class.java))
            } else {
                prefs().edit().putBoolean("bubbleEnabled", false).apply()
            }
        }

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

                // Catches videos inside frames, which the page script cannot see.
                override fun shouldInterceptRequest(
                    view: WebView, request: WebResourceRequest
                ): WebResourceResponse? {
                    if (MEDIA.containsMatchIn(request.url.toString())) mediaSeen = true
                    return null
                }

                override fun onPageStarted(view: WebView, url: String, favicon: Bitmap?) {
                    mediaSeen = false
                    bubbleHidden = false
                }

                override fun doUpdateVisitedHistory(view: WebView, url: String, isReload: Boolean) {
                    if (address.text.toString() != url) mediaSeen = false
                    val blank = url == BLANK
                    address.setText(if (blank) "" else url)
                    home.visibility = if (blank) View.VISIBLE else View.GONE
                    homeItem.active(blank)
                    forwardAction.isEnabled = view.canGoForward()
                    forwardAction.alpha = if (view.canGoForward()) 1f else 0.35f
                }
            }
        }

        address.apply {
            setTextColor(color(R.color.text))
            setHintTextColor(color(R.color.muted))
            textSize = 15f
            setPadding(dp(16), dp(12), dp(16), dp(12))
            textDirection = View.TEXT_DIRECTION_ANY_RTL
            card(this)
        }
        incognitoButton = iconButton(R.drawable.ic_incognito, "الوضع الخفي") { setIncognito(!incognito) }
        forwardAction = label("›", 28f, bold = true).apply {
            gravity = Gravity.CENTER
            contentDescription = "للأمام"
            setOnClickListener { if (web.canGoForward()) web.goForward() }
        }
        val refreshAction = label("↻", 23f, bold = true).apply {
            gravity = Gravity.CENTER
            contentDescription = "تحديث الصفحة"
            setOnClickListener { web.reload() }
        }
        homeItem = NavItem(this, R.drawable.ic_home, "الرئيسية") { web.loadUrl(BLANK) }
        bubbleItem = NavItem(this, R.drawable.ic_bubble, "الأيقونة") {
            toggleOverlay()
            // The service starts a moment later.
            handler.postDelayed({ bubbleItem.active(BubbleService.running) }, 300)
        }
        val bar = bottomBar(
            listOf(homeItem, NavItem(this, R.drawable.ic_library, "فيديوهاتي") {
                startActivity(Intent(this, LibraryActivity::class.java))
            }),
            listOf(bubbleItem, NavItem(this, R.drawable.ic_settings, "الإعدادات") {
                startActivity(Intent(this, SettingsActivity::class.java))
            })
        ) { askQuality(web.url ?: "") }
        val top = LinearLayout(this).apply {
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            gravity = Gravity.CENTER_VERTICAL
            addView(iconButton(R.drawable.ic_back, "رجوع") { if (web.canGoBack()) web.goBack() }, dp(40), dp(44))
            addView(forwardAction, dp(32), dp(44))
            addView(address, LinearLayout.LayoutParams(0, WRAP_CONTENT, 1f))
            addView(refreshAction, dp(36), dp(44))
            addView(incognitoButton, dp(44), dp(44))
        }

        home = homeView(this, ::open, ::askQuality)
        close = closeTarget(this).apply { visibility = View.GONE }
        bubble = floatingIcon(this).apply {
            visibility = View.GONE
            setOnClickListener { askQuality(web.url ?: "") }
            makeDraggable(
                onStart = { close.visibility = View.VISIBLE },
                onMove = { dx, dy -> translationX += dx; translationY += dy },
                onDrop = { x, y ->
                    if (close.isUnder(x, y)) {
                        bubbleHidden = true
                        visibility = View.GONE
                        translationX = 0f
                        translationY = 0f
                        toast("الأيقونة هترجع مع الصفحة الجاية")
                    }
                    close.visibility = View.GONE
                }
            )
        }
        val page = FrameLayout(this).apply {
            addView(web, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(home, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT))
            addView(close, FrameLayout.LayoutParams(dp(64), dp(64), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL)
                .apply { bottomMargin = dp(24) })
            addView(bubble, FrameLayout.LayoutParams(bubbleSize(), bubbleSize(), Gravity.BOTTOM or Gravity.END)
                .apply { setMargins(dp(16), dp(16), dp(16), dp(32)) })
        }

        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            fitsSystemWindows = true
            setBackgroundColor(color(R.color.bg))
            addView(top, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                .apply { setMargins(dp(6), dp(8), dp(6), dp(8)) })
            addView(page, LinearLayout.LayoutParams(MATCH_PARENT, 0, 1f))
            addView(bar, LinearLayout.LayoutParams(MATCH_PARENT, WRAP_CONTENT)
                .apply { setMargins(dp(10), dp(6), dp(10), dp(8)) })
        })

        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)

        if (savedInstanceState == null) {
            // Clear leftovers if the app was killed while in incognito mode.
            if (prefs.getBoolean("incognitoUsed", false)) {
                clearBrowsingData()
                prefs.edit().putBoolean("incognitoUsed", false).apply()
            }
            web.loadUrl(BLANK)
        } else {
            // Recreated after a theme change.
            if (savedInstanceState.getBoolean("incognito")) applyIncognito(true)
            web.restoreState(savedInstanceState)
        }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        web.saveState(outState)
        outState.putBoolean("incognito", incognito)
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
        bubble.layoutParams = bubble.layoutParams.apply {
            width = bubbleSize()
            height = bubbleSize()
        }
        bubble.alpha = bubbleAlpha()
        homeItem.active(home.visibility == View.VISIBLE)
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
        if (incognito && isFinishing) clearBrowsingData()
        super.onDestroy()
    }

    // WebView has one shared profile, so data is wiped on both entering and leaving.
    private fun setIncognito(on: Boolean) {
        prefs.edit().putBoolean("incognitoUsed", on).apply()
        clearBrowsingData()
        applyIncognito(on)
        address.setText("")
        web.loadUrl(BLANK)
        // Drop the pages visited before the switch from the back stack.
        handler.postDelayed({ web.clearHistory() }, 1000)
        toast(if (on) "الوضع الخفي شغال" else "تم مسح بيانات التصفح")
    }

    private fun applyIncognito(on: Boolean) {
        incognito = on
        incognitoButton.imageTintList =
            ColorStateList.valueOf(color(if (on) R.color.accent else R.color.text))
        web.settings.cacheMode = if (on) WebSettings.LOAD_NO_CACHE else WebSettings.LOAD_DEFAULT
        if (on) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        address.imeOptions = EditorInfo.IME_ACTION_GO or
            if (on) EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING else 0
        address.hint = if (on) "وضع خفي: اكتب أو الصق رابط" else "اكتب أو الصق رابط"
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

    // Reads the name and sizes first, then asks for a quality and a confirmation.
    private fun askQuality(url: String) {
        val link = findUrl(url) ?: return toast("مفيش رابط صالح")
        var cancelled = false
        val waiting = AlertDialog.Builder(this)
            .setMessage("جاري قراءة معلومات الفيديو…")
            .setNegativeButton("إلغاء") { _, _ -> cancelled = true }
            .setOnCancelListener { cancelled = true }
            .show()
        Thread {
            val result = runCatching { Engine.info(applicationContext, link) }
            runOnUiThread {
                if (cancelled || isFinishing || isDestroyed) return@runOnUiThread
                waiting.dismiss()
                result.fold({ showChoices(link, it) }, {
                    AlertDialog.Builder(this)
                        .setTitle("معرفتش أقرأ الفيديو")
                        .setMessage(it.message?.takeLast(300))
                        .setPositiveButton("حاول تاني") { _, _ -> askQuality(link) }
                        .setNegativeButton("إغلاق", null)
                        .show()
                })
            }
        }.start()
    }

    private fun sizeText(size: Long) =
        if (size > 0) "حوالي " + Formatter.formatFileSize(this, size) else "الحجم غير معروف"

    private fun showChoices(url: String, info: Info) {
        val labels = info.choices.map { "${it.label}  •  ${sizeText(it.size)}" }.toTypedArray()
        AlertDialog.Builder(this)
            .setTitle(info.title)
            .setItems(labels) { _, i -> confirm(url, info, info.choices[i]) }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun confirm(url: String, info: Info, choice: Choice) {
        AlertDialog.Builder(this)
            .setIcon(R.drawable.ic_download)
            .setTitle("تأكيد التنزيل")
            .setMessage("الاسم: ${info.title}\n\nالجودة: ${choice.label}\n\nالمساحة: ${sizeText(choice.size)}")
            .setPositiveButton("تنزيل") { _, _ ->
                val task = Task(url, choice.format)
                task.title = info.title
                Tasks.all.add(task)
                Tasks.save(this)
                DownloadService.send(this, DownloadService.ADD, task.id)
                toast("بدأ التنزيل، تابعه من فيديوهاتي")
            }
            .setNegativeButton("رجوع") { _, _ -> showChoices(url, info) }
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

    private fun toast(message: String) = Toast.makeText(this, message, Toast.LENGTH_LONG).show()
}
