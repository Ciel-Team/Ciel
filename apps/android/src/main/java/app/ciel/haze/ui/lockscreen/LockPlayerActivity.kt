package app.ciel.haze.ui.lockscreen

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.lyrics.LyricLine
import app.ciel.haze.data.lyrics.LyricsRepository
import app.ciel.haze.data.settings.AppSettings
import app.ciel.haze.playback.rememberMediaController
import app.ciel.haze.playback.rememberPlayerState
import app.ciel.haze.ui.components.Snowfall
import app.ciel.haze.ui.player.LockScreenPlayer
import app.ciel.haze.ui.theme.CielTheme
import java.util.Date
import kotlinx.coroutines.delay
import androidx.compose.ui.graphics.Color as ComposeColor

/**
 * The player over the lock screen. It sits on top of the keyguard without replacing it: leaving it,
 * by swiping up or back, still goes through the PIN, pattern or fingerprint.
 */
class LockPlayerActivity : ComponentActivity() {
    private var playing = true

    private val screen = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            // Unlocked, with a fingerprint say, or the screen left off with the music paused:
            // either way there is no more lock screen to fill.
            if (intent?.action == Intent.ACTION_USER_PRESENT || !playing) finish()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        ContextCompat.registerReceiver(
            this,
            screen,
            IntentFilter(Intent.ACTION_USER_PRESENT).apply { addAction(Intent.ACTION_SCREEN_OFF) },
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        setContent { LockPlayer(onPlaying = { playing = it }, onUnlock = ::unlock) }
    }

    override fun onDestroy() {
        unregisterReceiver(screen)
        super.onDestroy()
    }

    private fun unlock() {
        val keyguard = getSystemService(KeyguardManager::class.java)
        if (!keyguard.isKeyguardLocked) return finish()
        keyguard.requestDismissKeyguard(
            this,
            object : KeyguardManager.KeyguardDismissCallback() {
                override fun onDismissSucceeded() = finish()
            },
        )
    }
}

@Composable
private fun LockPlayer(onPlaying: (Boolean) -> Unit, onUnlock: () -> Unit) {
    val appFont by AppSettings.appFont.collectAsStateWithLifecycle()
    val largeClock by AppSettings.lockScreenLargeClock.collectAsStateWithLifecycle()
    CielTheme(darkTheme = true, font = appFont) {
        val controller = rememberMediaController()
        val state = rememberPlayerState(controller)
        val context = LocalContext.current
        val now by produceState(Date()) {
            while (true) {
                delay(60_000L - System.currentTimeMillis() % 60_000L)
                value = Date()
            }
        }
        val song = state.song
        SideEffect { onPlaying(state.isPlaying) }
        Box(Modifier.fillMaxSize().background(ComposeColor.Black)) {
            if (song == null) return@Box
            var lyrics by remember(song.videoId) { mutableStateOf<List<LyricLine>?>(null) }
            LaunchedEffect(song.videoId, state.durationMs) {
                if (!AppSettings.syncedLyrics.value || state.durationMs <= 0L) return@LaunchedEffect
                lyrics = LyricsRepository.lyrics(
                    song.videoId,
                    song.title,
                    song.artist,
                    state.durationMs,
                    song.albumName,
                    AppSettings.lyricsSources.value,
                    AppSettings.lyricsSourceOrder.value,
                    AppSettings.prioritizeSyllableSync.value,
                )?.lines
            }
            LockScreenPlayer(
                song = song,
                isPlaying = state.isPlaying,
                position = state.position,
                durationMs = state.durationMs,
                lyrics = lyrics,
                time = android.text.format.DateFormat.getTimeFormat(context).format(now),
                date = android.text.format.DateFormat.format("EEEE, d MMMM", now).toString(),
                largeClock = largeClock,
                unlockHint = stringResource(R.string.lock_screen_swipe_up),
                lyricsLabel = stringResource(R.string.lock_screen_lyrics),
                onPlayPause = { controller?.let { if (state.isPlaying) it.pause() else it.play() } },
                onPrevious = { controller?.seekToPrevious() },
                onNext = { controller?.seekToNext() },
                onSeek = { controller?.seekTo(it) },
                onUnlock = onUnlock,
            )
            Snowfall(Modifier.matchParentSize())
        }
    }
}
