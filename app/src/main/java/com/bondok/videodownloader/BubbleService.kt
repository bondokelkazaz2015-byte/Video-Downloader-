package com.bondok.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.WindowManager

/** Floating icon shown above other apps: copy a video link, then tap it. */
class BubbleService : Service() {
    private var bubble: View? = null
    private var close: View? = null
    private val windows by lazy { getSystemService(WindowManager::class.java) }
    private val params by lazy {
        window(bubbleSize(), Gravity.TOP or Gravity.START).apply {
            x = prefs().getInt("bubbleX", 0)
            y = prefs().getInt("bubbleY", dp(200))
        }
    }

    override fun onBind(intent: Intent?) = null

    private fun window(size: Int, place: Int) = WindowManager.LayoutParams(
        size, size,
        WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
        WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
        PixelFormat.TRANSLUCENT
    ).apply { gravity = place }

    override fun onCreate() {
        super.onCreate()
        running = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("bubble", "الأيقونة الطايرة", NotificationManager.IMPORTANCE_MIN)
        )
        startForeground(
            1,
            Notification.Builder(this, "bubble")
                .setSmallIcon(R.drawable.ic_bubble)
                .setContentTitle("الأيقونة الطايرة شغالة")
                .build()
        )

        bubble = floatingIcon(this).apply {
            setOnClickListener {
                startActivity(
                    Intent(this@BubbleService, MainActivity::class.java)
                        .setAction(ACTION_PASTE)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            makeDraggable(
                onStart = { showClose() },
                onMove = { dx, dy ->
                    params.x += dx
                    params.y += dy
                    windows.updateViewLayout(this, params)
                },
                onDrop = { x, y ->
                    val hide = close?.isUnder(x, y) == true
                    hideClose()
                    if (hide) {
                        prefs().edit().putBoolean("bubbleEnabled", false).apply()
                        stopSelf()
                    } else {
                        prefs().edit().putInt("bubbleX", params.x)
                            .putInt("bubbleY", params.y).apply()
                    }
                }
            )
            alpha = bubbleAlpha()
            windows.addView(this, params)
        }
    }

    // Called again after the size or transparency changes in settings.
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        bubble?.let {
            params.width = bubbleSize()
            params.height = bubbleSize()
            it.alpha = bubbleAlpha()
            windows.updateViewLayout(it, params)
        }
        return START_NOT_STICKY
    }

    private fun showClose() {
        val place = window(dp(64), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { y = dp(48) }
        close = closeTarget(this).also { windows.addView(it, place) }
    }

    private fun hideClose() {
        close?.let { windows.removeView(it) }
        close = null
    }

    override fun onDestroy() {
        hideClose()
        bubble?.let { windows.removeView(it) }
        running = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_PASTE = "com.bondok.videodownloader.PASTE"
        var running = false
    }
}
