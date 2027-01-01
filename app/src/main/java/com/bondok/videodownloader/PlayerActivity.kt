package com.bondok.videodownloader

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.view.ViewGroup.LayoutParams.MATCH_PARENT
import android.widget.FrameLayout
import android.widget.MediaController
import android.widget.Toast
import android.widget.VideoView

class PlayerActivity : Activity() {
    private lateinit var video: VideoView
    private var position = 0

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        video = VideoView(this)
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            keepScreenOn = true
            addView(video, FrameLayout.LayoutParams(MATCH_PARENT, MATCH_PARENT, Gravity.CENTER))
        })
        video.setMediaController(MediaController(this).apply { setAnchorView(video) })
        video.setOnErrorListener { _, _, _ ->
            Toast.makeText(this, "الملف ده مش بيشتغل", Toast.LENGTH_LONG).show()
            finish()
            true
        }
        video.setVideoURI(intent.data)
    }

    override fun onResume() {
        super.onResume()
        video.seekTo(position)
        video.start()
    }

    override fun onPause() {
        position = video.currentPosition
        video.pause()
        super.onPause()
    }
}
