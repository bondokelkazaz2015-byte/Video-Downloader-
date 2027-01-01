package com.bondok.videodownloader

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import com.yausername.ffmpeg.FFmpeg
import com.yausername.youtubedl_android.YoutubeDL
import com.yausername.youtubedl_android.YoutubeDLRequest
import org.json.JSONObject

fun Context.networkAllowed(): Boolean {
    if (!prefs().getBoolean("wifiOnly", false)) return true
    val manager = getSystemService(ConnectivityManager::class.java)
    return manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
}

/** One downloadable quality. A size of 0 means the site does not tell. */
class Choice(val label: String, val format: String, val size: Long)

class Info(val title: String, val choices: List<Choice>)

object Engine {
    private var updated = false

    @Synchronized
    fun prepare(context: Context) {
        val app = context.applicationContext
        YoutubeDL.getInstance().init(app)
        FFmpeg.getInstance().init(app)
        // A failed update must not prevent metadata extraction with the bundled version.
        if (!updated && app.networkAllowed()) {
            updated = runCatching {
                YoutubeDL.getInstance().updateYoutubeDL(app, YoutubeDL.UpdateChannel.NIGHTLY)
            }.isSuccess
        }
    }

    fun info(context: Context, url: String): Info {
        require(url.startsWith("https://") || url.startsWith("http://")) {
            "الرابط غير صالح"
        }
        prepare(context)
        val request = YoutubeDLRequest(url).apply {
            addOption("--no-playlist")
            addOption("--no-warnings")
            addOption("--no-progress")
            addOption("--dump-single-json")
            addOption("--skip-download")
        }
        val output = YoutubeDL.getInstance().execute(request).out.orEmpty().trim()
        // Some extractors print informational text before the JSON document.
        val start = output.indexOf('{')
        val end = output.lastIndexOf('}')
        check(start >= 0 && end > start) {
            "الموقع لم يرجع بيانات الفيديو. تأكد أن الرابط عام ويعمل في المتصفح، ثم حاول مرة أخرى."
        }
        val json = try {
            JSONObject(output.substring(start, end + 1))
        } catch (e: Exception) {
            throw IllegalStateException("وصلت بيانات غير مكتملة من الموقع. جرّب تحديث الصفحة ونسخ الرابط من جديد.", e)
        }
        val duration = json.optDouble("duration", 0.0)
        val array = json.optJSONArray("formats")
        val formats = (0 until (array?.length() ?: 0)).mapNotNull { index ->
            array?.optJSONObject(index)
        }

        fun size(f: JSONObject): Long {
            val exact = f.optLong("filesize", 0).takeIf { it > 0 }
                ?: f.optLong("filesize_approx", 0)
            return if (exact > 0) exact else (f.optDouble("tbr", 0.0) * 125 * duration).toLong()
        }
        fun none(f: JSONObject, key: String) = f.optString(key) == "none"

        val audio = formats.filter { none(it, "vcodec") && !none(it, "acodec") }
            .maxByOrNull { it.optDouble("abr", it.optDouble("tbr", 0.0)) }

        val choices = formats
            .filter { !none(it, "vcodec") && it.optInt("height", 0) > 0 && it.optString("format_id").isNotBlank() }
            .groupBy { it.optInt("height") }
            .toSortedMap(reverseOrder())
            .mapNotNull { (height, same) ->
                val best = same.maxByOrNull { it.optDouble("tbr", 0.0) } ?: return@mapNotNull null
                val id = best.optString("format_id")
                var total = size(best)
                var format = "$id/b[height<=$height]/b"
                if (none(best, "acodec") && audio != null) {
                    val audioId = audio.optString("format_id")
                    if (audioId.isNotBlank()) {
                        format = "$id+$audioId/bv*[height<=$height]+ba/b"
                        val extra = size(audio)
                        total = if (total > 0 && extra > 0) total + extra else 0
                    }
                }
                Choice("${height}p", format, total)
            }

        check(json.optString("title").isNotBlank()) {
            "الموقع لم يرسل اسم الفيديو أو بياناته. قد يحتاج الرابط إلى تسجيل دخول أو قد تكون عليه قيود."
        }
        val available = choices.ifEmpty {
            listOf(Choice("أفضل جودة متاحة", "bv*+ba/b", size(json)))
        }
        // MP3 is converted at 128 kbit/s, which is 16,000 bytes a second.
        val mp3 = Choice("صوت فقط MP3", "mp3", (duration * 16000).toLong())
        return Info(json.optString("title"), available + mp3)
    }
}
