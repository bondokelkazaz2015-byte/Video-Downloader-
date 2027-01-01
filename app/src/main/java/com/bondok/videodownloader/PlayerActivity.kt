package com.bondok.videodownloader

import android.app.Activity
import android.app.PictureInPictureParams
import android.content.pm.ActivityInfo
import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView

/** Media3 player with seek controls, speed selection and playback-position restoration. */
class PlayerActivity : Activity() {
    private var player: ExoPlayer? = null
    private var savedPosition = 0L
    private var savedWhenReady = true
    private lateinit var playerView: PlayerView
    private lateinit var root: FrameLayout
    private var mediaUri: Uri? = null
    private var actionsBar: View? = null
    private var gestures: PlayerGestures? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        savedPosition = savedInstanceState?.getLong("position") ?: 0L
        savedWhenReady = savedInstanceState?.getBoolean("playWhenReady") ?: true

        root = FrameLayout(this).apply { setBackgroundColor(android.graphics.Color.BLACK) }
        playerView = PlayerView(this).apply {
            useController = true
            controllerAutoShow = true
            setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
        }
        root.addView(playerView, FrameLayout.LayoutParams(-1, -1))
        val speed = TextView(this).apply {
            text = "1.0×"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            setBackgroundColor(0x99000000.toInt())
            setOnClickListener { chooseSpeed() }
            contentDescription = "سرعة التشغيل"
        }
        val rotate = TextView(this).apply {
            text = "⟳ تدوير"
            textSize = 14f
            setTextColor(android.graphics.Color.WHITE)
            setPadding(dp(14), dp(9), dp(14), dp(9))
            setBackgroundColor(0x99000000.toInt())
            contentDescription = "تدوير الفيديو"
            setOnClickListener { rotateVideo() }
        }
        // Both buttons sit just above the playback controls and hide with them.
        val actions = LinearLayout(this).apply {
            gravity = Gravity.CENTER
            addView(speed, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(8), 0, dp(8), 0) })
            addView(rotate, LinearLayout.LayoutParams(-2, -2).apply { setMargins(dp(8), 0, dp(8), 0) })
        }
        actionsBar = actions
        root.addView(actions, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply {
            bottomMargin = dp(104)
        })
        playerView.setControllerVisibilityListener(
            PlayerView.ControllerVisibilityListener { actions.visibility = it }
        )
        setContentView(root)
        hideSystemBars()

        val uri = intent.data ?: intent.getStringExtra("uri")?.let(Uri::parse)
        mediaUri = uri
        if (uri != null && savedInstanceState == null) {
            savedPosition = getSharedPreferences("player_positions", MODE_PRIVATE)
                .getLong("position:$uri", 0L)
        }
        if (uri == null) {
            Toast.makeText(this, "ملف الفيديو غير محدد", Toast.LENGTH_LONG).show()
            finish()
            return
        }
        player = ExoPlayer.Builder(this).build().also { exo ->
            playerView.player = exo
            exo.setMediaItem(MediaItem.fromUri(uri))
            exo.seekTo(savedPosition)
            exo.playWhenReady = savedWhenReady
            exo.addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    Toast.makeText(this@PlayerActivity, "تعذر تشغيل الفيديو: ${error.errorCodeName}", Toast.LENGTH_LONG).show()
                }
            })
            exo.prepare()
        }
        speed.setOnClickListener { chooseSpeed(speed) }
        gestures = PlayerGestures(this, playerView, root, uri) { player }
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus && !isInPictureInPictureMode) hideSystemBars()
    }

    @Suppress("DEPRECATION")
    private fun hideSystemBars() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            window.insetsController?.let { controller ->
                controller.hide(android.view.WindowInsets.Type.statusBars() or android.view.WindowInsets.Type.navigationBars())
                controller.systemBarsBehavior =
                    android.view.WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            }
        } else {
            window.decorView.systemUiVisibility = (
                View.SYSTEM_UI_FLAG_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_HIDE_NAVIGATION or
                    View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY or
                    View.SYSTEM_UI_FLAG_LAYOUT_STABLE or
                    View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN or
                    View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                )
        }
    }

    // The manifest handles orientation changes, so playback continues without a restart.
    private fun rotateVideo() {
        val landscape = resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
        requestedOrientation =
            if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
            else ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
    }

    private fun chooseSpeed(label: TextView? = null) {
        val speeds = floatArrayOf(0.25f, 0.5f, 0.75f, 1f, 1.25f, 1.5f, 1.75f, 2f, 2.5f)
        val current = player?.playbackParameters?.speed ?: 1f
        val names = speeds.map { "${it}×" }.toTypedArray()
        android.app.AlertDialog.Builder(this)
            .setTitle("سرعة التشغيل")
            .setSingleChoiceItems(names, speeds.indexOfFirst { it == current }.coerceAtLeast(0)) { dialog, which ->
                player?.setPlaybackSpeed(speeds[which])
                label?.text = names[which]
                dialog.dismiss()
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putLong("position", player?.currentPosition ?: savedPosition)
        outState.putBoolean("playWhenReady", player?.playWhenReady ?: savedWhenReady)
        super.onSaveInstanceState(outState)
    }

    override fun onPause() {
        val current = player
        savedPosition = if (current?.playbackState == Player.STATE_ENDED) 0L
            else current?.currentPosition ?: savedPosition
        savedWhenReady = current?.playWhenReady ?: savedWhenReady
        mediaUri?.let { uri ->
            getSharedPreferences("player_positions", MODE_PRIVATE).edit()
                .putLong("position:$uri", savedPosition).apply()
        }
        super.onPause()
    }

    override fun onStop() {
        player?.release()
        player = null
        playerView.player = null
        super.onStop()
    }

    override fun onDestroy() {
        gestures?.release()
        super.onDestroy()
    }

    override fun onStart() {
        super.onStart()
        // Recreate after returning from background while retaining the last position.
        if (player == null && ::playerView.isInitialized && mediaUri != null) {
            player = ExoPlayer.Builder(this).build().also {
                playerView.player = it
                it.setMediaItem(MediaItem.fromUri(mediaUri!!))
                it.seekTo(savedPosition)
                it.playWhenReady = savedWhenReady
                it.prepare()
            }
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !isInPictureInPictureMode && player?.isPlaying == true) {
            runCatching {
                enterPictureInPictureMode(
                    PictureInPictureParams.Builder().setAspectRatio(Rational(16, 9)).build()
                )
            }
        }
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        actionsBar?.visibility = if (isInPictureInPictureMode) View.GONE else View.VISIBLE
        playerView.useController = !isInPictureInPictureMode
    }

    private fun dp(value: Int) = (value * resources.displayMetrics.density).toInt()
}
