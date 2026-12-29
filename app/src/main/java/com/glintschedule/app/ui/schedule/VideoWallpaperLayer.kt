package com.glintschedule.app.ui.schedule

import android.graphics.Matrix
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Muted, center-cropped looping local video background powered by TextureView + MediaPlayer.
 * Automatically pauses on ON_PAUSE/ON_STOP and releases native resources on dispose.
 */
@Composable
fun VideoWallpaperLayer(
    videoPath: String,
    reloadKey: Long,
    modifier: Modifier = Modifier
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val playerHolder = remember(videoPath, reloadKey) { VideoPlayerHolder() }

    DisposableEffect(lifecycleOwner, playerHolder) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> playerHolder.resume()
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> playerHolder.pause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            playerHolder.release()
        }
    }

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            TextureView(ctx).apply {
                isOpaque = false
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(surface: SurfaceTexture, width: Int, height: Int) {
                        playerHolder.attach(this@apply, surface, videoPath, width, height)
                    }

                    override fun onSurfaceTextureSizeChanged(surface: SurfaceTexture, width: Int, height: Int) {
                        playerHolder.applyCenterCrop(this@apply, width, height)
                    }

                    override fun onSurfaceTextureDestroyed(surface: SurfaceTexture): Boolean {
                        playerHolder.release()
                        return true
                    }

                    override fun onSurfaceTextureUpdated(surface: SurfaceTexture) = Unit
                }
            }
        },
        update = { tv ->
            val st = tv.surfaceTexture
            if (st != null && playerHolder.currentPath != videoPath) {
                playerHolder.attach(tv, st, videoPath, tv.width, tv.height)
            }
        }
    )
}

private class VideoPlayerHolder {
    private var mediaPlayer: MediaPlayer? = null
    private var surface: Surface? = null
    private var videoW: Int = 0
    private var videoH: Int = 0
    private var prepared: Boolean = false
    var currentPath: String? = null
        private set

    fun attach(view: TextureView, texture: SurfaceTexture, path: String, viewW: Int, viewH: Int) {
        release()
        currentPath = path
        runCatching {
            val s = Surface(texture)
            surface = s
            val mp = MediaPlayer().apply {
                setSurface(s)
                setDataSource(path)
                isLooping = true
                setVolume(0f, 0f)
                setVideoScalingMode(MediaPlayer.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
                setOnVideoSizeChangedListener { _, w, h ->
                    videoW = w
                    videoH = h
                    applyCenterCrop(view, view.width.takeIf { it > 0 } ?: viewW, view.height.takeIf { it > 0 } ?: viewH)
                }
                setOnPreparedListener { player ->
                    prepared = true
                    videoW = player.videoWidth
                    videoH = player.videoHeight
                    applyCenterCrop(view, view.width.takeIf { it > 0 } ?: viewW, view.height.takeIf { it > 0 } ?: viewH)
                    player.start()
                }
                prepareAsync()
            }
            mediaPlayer = mp
        }
    }

    fun applyCenterCrop(view: TextureView, viewW: Int, viewH: Int) {
        if (viewW <= 0 || viewH <= 0 || videoW <= 0 || videoH <= 0) return
        val scaleX = videoW.toFloat() / viewW.toFloat()
        val scaleY = videoH.toFloat() / viewH.toFloat()
        val maxScale = maxOf(scaleX, scaleY)
        val finalScaleX = if (scaleX < scaleY) scaleY / scaleX else 1f
        val finalScaleY = if (scaleY < scaleX) scaleX / scaleY else 1f
        val matrix = Matrix()
        matrix.setScale(finalScaleX, finalScaleY, viewW / 2f, viewH / 2f)
        if (maxScale > 0f) view.setTransform(matrix)
    }

    fun resume() {
        runCatching {
            if (prepared && mediaPlayer?.isPlaying == false) {
                mediaPlayer?.start()
            }
        }
    }

    fun pause() {
        runCatching {
            if (prepared && mediaPlayer?.isPlaying == true) {
                mediaPlayer?.pause()
            }
        }
    }

    fun release() {
        prepared = false
        currentPath = null
        runCatching { mediaPlayer?.stop() }
        runCatching { mediaPlayer?.release() }
        mediaPlayer = null
        runCatching { surface?.release() }
        surface = null
    }
}
