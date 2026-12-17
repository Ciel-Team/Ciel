package app.ciel.haze.ui.background

import android.content.Context
import android.graphics.Matrix
import android.view.TextureView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.exoplayer.ExoPlayer
import app.ciel.haze.R

/** Decorative video. Playback is limited to the visible activity lifecycle. */
@Composable
fun CielLiveBackground(dark: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxSize().background(if (dark) Color.Black else Color.White)) {
        CielBackgroundVideo(
            modifier = Modifier.fillMaxSize(),
            fallbackColor = if (dark) Color.Black else Color.White,
        )
        val scrim = if (dark) Color(0xFF02040C) else Color.White
        Box(
            Modifier.fillMaxSize().background(
                Brush.radialGradient(
                    listOf(scrim.copy(alpha = 0.28f), scrim.copy(alpha = 0.55f)),
                ),
            ),
        )
    }
}

/** Shared by onboarding and the app so both use the same surface and lifecycle handling. */
@Composable
internal fun CielBackgroundVideo(
    modifier: Modifier = Modifier,
    fallbackColor: Color,
    onFailure: () -> Unit = {},
) {
    val context = LocalContext.current
    val owner = LocalLifecycleOwner.current
    val currentOnFailure by rememberUpdatedState(onFailure)
    val view = remember(context, owner) { BackgroundTextureView(context) }
    val player = remember(context, owner) { ExoPlayer.Builder(context.applicationContext).build() }
    var firstFrame by remember(player) { mutableStateOf(false) }

    DisposableEffect(owner, view, player) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() { firstFrame = true }
            override fun onVideoSizeChanged(videoSize: VideoSize) = view.updateVideoSize(videoSize)
            override fun onPlayerError(error: PlaybackException) {
                firstFrame = false
                currentOnFailure()
            }
        }
        val observer = object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { player.play() }
            override fun onStop(owner: LifecycleOwner) { player.pause() }
        }
        player.addListener(listener)
        player.setVideoTextureView(view)
        player.volume = 0f
        player.repeatMode = Player.REPEAT_MODE_ONE
        player.setMediaItem(MediaItem.fromUri("android.resource://${context.packageName}/${R.raw.onboarding_background}"))
        player.prepare()
        owner.lifecycle.addObserver(observer)
        if (owner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) player.play()
        onDispose {
            owner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.clearVideoTextureView(view)
            player.release()
        }
    }

    Box(modifier) {
        // Keep the surface visible while the decoder renders its first frame.
        AndroidView(factory = { view }, modifier = Modifier.fillMaxSize())
        if (!firstFrame) Box(Modifier.fillMaxSize().background(fallbackColor))
    }
}

private class BackgroundTextureView(context: Context) : TextureView(context) {
    private var videoSize = VideoSize.UNKNOWN

    init {
        isOpaque = true
        isClickable = false
        isFocusable = false
        importantForAccessibility = IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    fun updateVideoSize(size: VideoSize) {
        videoSize = size
        updateTransform()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        updateTransform()
    }

    private fun updateTransform() {
        val videoWidth = videoSize.width * videoSize.pixelWidthHeightRatio
        val videoHeight = videoSize.height.toFloat()
        if (width <= 0 || height <= 0 || videoWidth <= 0 || videoHeight <= 0) return
        val scale = maxOf(width / videoWidth, height / videoHeight)
        setTransform(Matrix().apply {
            setScale(videoWidth * scale / width, videoHeight * scale / height, width / 2f, height / 2f)
        })
    }
}
