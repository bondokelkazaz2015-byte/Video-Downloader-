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

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        running = true
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel("bubble", "الأيقونة الطايرة", NotificationManager.IMPORTANCE_MIN)
        )
        startForeground(
            1,
            Notification.Builder(this, "bubble")
                .setSmallIcon(android.R.drawable.stat_sys_download_done)
                .setContentTitle("الأيقونة الطايرة شغالة")
                .build()
        )

        val windows = getSystemService(WindowManager::class.java)
        val params = WindowManager.LayoutParams(
            dp(56), dp(56),
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            y = dp(200)
        }
        bubble = floatingIcon(this).apply {
            setOnClickListener {
                startActivity(
                    Intent(this@BubbleService, MainActivity::class.java)
                        .setAction(ACTION_PASTE)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                )
            }
            makeDraggable { dx, dy ->
                params.x += dx
                params.y += dy
                windows.updateViewLayout(this, params)
            }
            windows.addView(this, params)
        }
    }

    override fun onDestroy() {
        bubble?.let { getSystemService(WindowManager::class.java).removeView(it) }
        running = false
        super.onDestroy()
    }

    companion object {
        const val ACTION_PASTE = "com.bondok.videodownloader.PASTE"
        var running = false
    }
}
