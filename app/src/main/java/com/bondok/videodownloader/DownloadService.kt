package com.bondok.videodownloader

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.ContentValues
import android.content.Intent
import android.net.NetworkCapabilities
import android.net.ConnectivityManager
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import android.webkit.MimeTypeMap
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import java.io.File
import java.util.UUID
import java.util.concurrent.Executors

private const val NO_WIFI = "مفيش واي فاي، والتنزيل متظبط على الواي فاي فقط"

class DownloadService : Service() {
    private val queue = Executors.newSingleThreadExecutor()
    private var pending = 0
    private var latestStartId = 0
    private var updated = false
    private val notifications by lazy { getSystemService(NotificationManager::class.java) }

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        notifications.createNotificationChannel(
            NotificationChannel("downloads", "التنزيلات", NotificationManager.IMPORTANCE_LOW)
        )
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        startForeground(2, notification("جاري التجهيز", 0))
        latestStartId = startId
        val url = intent?.getStringExtra("url")
        val quality = intent?.getStringExtra("quality") ?: "best"
        if (url == null) {
            if (pending == 0) stopSelf()
            return START_NOT_STICKY
        }
        pending++
        queue.execute {
            val result = runCatching { download(url, quality) }
            result.exceptionOrNull()?.let { Log.e("Downloader", "download failed", it) }
            notifications.notify(
                UUID.randomUUID().hashCode(),
                notification(
                    result.fold({ "تم التنزيل: $it" }, { "فشل التنزيل: ${it.message?.takeLast(300)}" }),
                    null
                )
            )
            mainExecutor.execute { if (--pending == 0) stopSelf(latestStartId) }
        }
        return START_NOT_STICKY
    }

    private fun download(url: String, quality: String): String {
        check(networkAllowed()) { NO_WIFI }
        YoutubeDL.getInstance().init(applicationContext)
        FFmpeg.getInstance().init(applicationContext)
        // Sites change often, so refresh yt-dlp. A failed update is not fatal.
        if (!updated) updated = runCatching {
            YoutubeDL.getInstance().updateYoutubeDL(applicationContext, YoutubeDL.UpdateChannel.STABLE)
        }.isSuccess

        val work = File(cacheDir, UUID.randomUUID().toString()).apply { mkdirs() }
        try {
            val request = YoutubeDLRequest(url)
            request.addOption("--no-playlist")
            request.addOption("-o", "${work.absolutePath}/%(title).80B.%(ext)s")
            if (quality == "mp3") {
                request.addOption("-x")
                request.addOption("--audio-format", "mp3")
            } else {
                val limit = if (quality == "best") "" else "[height<=$quality]"
                request.addOption("-f", "bv*$limit+ba/b$limit/b")
                request.addOption("--merge-output-format", "mp4")
            }
            val processId = UUID.randomUUID().toString()
            var lostWifi = false
            val run = runCatching {
                YoutubeDL.getInstance().execute(request, processId) { progress, _, _ ->
                    if (!networkAllowed()) {
                        lostWifi = true
                        YoutubeDL.getInstance().destroyProcessById(processId)
                    }
                    notifications.notify(2, notification("جاري التنزيل", progress.toInt().coerceIn(0, 100)))
                }
            }
            check(!lostWifi) { NO_WIFI }
            run.getOrThrow()
            val files = work.listFiles().orEmpty().filter { it.isFile }
            check(files.isNotEmpty()) { "مفيش ملف اتنزل" }
            files.forEach(::saveToDownloads)
            return files.first().name
        } finally {
            work.deleteRecursively()
        }
    }

    private fun networkAllowed(): Boolean {
        if (!getSharedPreferences("settings", MODE_PRIVATE).getBoolean("wifiOnly", false)) return true
        val manager = getSystemService(ConnectivityManager::class.java)
        return manager.getNetworkCapabilities(manager.activeNetwork)
            ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    private fun saveToDownloads(file: File) {
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, file.name)
            put(
                MediaStore.Downloads.MIME_TYPE,
                MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                    ?: "application/octet-stream"
            )
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS)
        }
        val uri = checkNotNull(contentResolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values))
        try {
            checkNotNull(contentResolver.openOutputStream(uri)).use { out ->
                file.inputStream().use { it.copyTo(out) }
            }
        } catch (e: Exception) {
            contentResolver.delete(uri, null, null)
            throw e
        }
    }

    private fun notification(text: String, progress: Int?): Notification {
        val builder = Notification.Builder(this, "downloads")
            .setSmallIcon(android.R.drawable.stat_sys_download)
            .setContentTitle("منزل الفيديو")
            .setContentText(text)
            .setStyle(Notification.BigTextStyle().bigText(text))
            .setOnlyAlertOnce(true)
        if (progress != null) builder.setProgress(100, progress, progress == 0)
        return builder.build()
    }

    override fun onDestroy() {
        queue.shutdown()
        super.onDestroy()
    }
}
