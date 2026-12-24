package app.ciel.haze.ui.player

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ciel.haze.data.canvas.CanvasSource
import app.ciel.haze.data.lyrics.LyricLine
import app.ciel.haze.data.model.Song
import app.ciel.haze.data.model.artworkAt
import app.ciel.haze.playback.PlaybackPosition
import app.ciel.haze.sharedui.resources.*
import app.ciel.haze.ui.icons.CielIcons
import coil3.compose.AsyncImage
import org.jetbrains.compose.resources.stringResource
import org.jetbrains.compose.resources.vectorResource

/**
 * The player shown over the lock screen: the cover, motion cover or Canvas, a clock, the
 * scrubber, the controls and the lyrics. A swipe up asks to unlock.
 */
@Composable
fun LockScreenPlayer(
    song: Song,
    isPlaying: Boolean,
    position: PlaybackPosition,
    durationMs: Long,
    lyrics: List<LyricLine>?,
    time: String,
    date: String,
    largeClock: Boolean,
    unlockHint: String,
    lyricsLabel: String,
    onPlayPause: () -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onSeek: (Long) -> Unit,
    onUnlock: () -> Unit,
) {
    val canvas = rememberCanvasArtwork(song)
    // A Spotify Canvas is made to fill the screen; a motion cover stays where the cover is.
    val fullScreen = canvas?.takeIf { it.source == CanvasSource.SPOTIFY }
    var showLyrics by rememberSaveable { mutableStateOf(false) }
    val lyricsShown = showLyrics && !lyrics.isNullOrEmpty()
    val unlock by rememberUpdatedState(onUnlock)
    val threshold = with(LocalDensity.current) { 96.dp.toPx() }
    val art = song.artworkAt(ART_PX)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black)
            .pointerInput(threshold) {
                var dragged = 0f
                detectVerticalDragGestures(
                    onDragStart = { dragged = 0f },
                    onDragEnd = { if (dragged < -threshold) unlock() },
                    onVerticalDrag = { change, amount ->
                        change.consume()
                        dragged += amount
                    },
                )
            },
    ) {
        if (fullScreen != null) {
            CanvasArtworkPlayer(fullScreen, isPlaying, Modifier.fillMaxSize())
        } else {
            ArtworkMeshBackdrop(rememberArtworkMesh(art, null, ART_PX), Modifier.fillMaxSize())
        }
        // Keeps the clock and the controls readable over any picture.
        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.35f)))
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 28.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(date, color = Color.White.copy(alpha = 0.8f), fontSize = 16.sp)
            Text(
                time,
                color = Color.White.copy(alpha = 0.86f),
                fontSize = if (largeClock) 88.sp else 34.sp,
                fontWeight = if (largeClock) FontWeight.Light else FontWeight.SemiBold,
            )
            BoxWithConstraints(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (lyricsShown) {
                    LyricsPanel(
                        lines = lyrics.orEmpty(),
                        trackKey = song.videoId,
                        playhead = rememberLyricPlayhead(position),
                        looking = false,
                        isPlaying = isPlaying && position.advancing,
                        onSeekToLine = onSeek,
                        controlsOpen = true,
                        onRevealControls = {},
                        onHideControls = {},
                        centerFocus = true,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else if (fullScreen == null) {
                    Box(
                        Modifier
                            .size(minOf(maxWidth, maxHeight))
                            .clip(RoundedCornerShape(16.dp)),
                    ) {
                        AsyncImage(
                            model = art,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize(),
                        )
                        if (canvas != null) CanvasArtworkPlayer(canvas, isPlaying, Modifier.fillMaxSize())
                    }
                }
            }
            Text(
                song.title,
                color = Color.White,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                song.artist,
                color = Color.White.copy(alpha = 0.7f),
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )

            var scrubbing by remember(song.videoId) { mutableStateOf<Float?>(null) }
            val length = durationMs.coerceAtLeast(1L).toFloat()
            val at = scrubbing ?: position.positionMs.toFloat().coerceIn(0f, length)
            // The slider keeps the first callbacks it is given, so it is rebuilt when these change.
            key(song.videoId, length) {
                ThinSlider(
                    value = at / length,
                    onValueChange = { scrubbing = it * length },
                    onValueChangeFinished = {
                        scrubbing?.let { onSeek(it.toLong()) }
                        scrubbing = null
                    },
                    modifier = Modifier.semantics {
                        progressBarRangeInfo = ProgressBarRangeInfo(at / length, 0f..1f)
                        setProgress {
                            onSeek((it * length).toLong())
                            true
                        }
                    },
                )
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(clockOf(at.toLong()), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
                Text(clockOf(durationMs), color = Color.White.copy(alpha = 0.6f), fontSize = 12.sp)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { showLyrics = !showLyrics }, enabled = !lyrics.isNullOrEmpty()) {
                    Icon(
                        CielIcons.LyricsQuote,
                        contentDescription = lyricsLabel,
                        tint = Color.White.copy(alpha = if (lyricsShown) 1f else 0.55f),
                    )
                }
                IconButton(onClick = onPrevious, modifier = Modifier.size(64.dp)) {
                    Icon(
                        vectorResource(Res.drawable.ic_player_previous),
                        contentDescription = stringResource(Res.string.widget_previous),
                        tint = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }
                IconButton(onClick = onPlayPause, modifier = Modifier.size(76.dp)) {
                    Icon(
                        vectorResource(
                            if (isPlaying) Res.drawable.ic_player_pause else Res.drawable.ic_player_play,
                        ),
                        contentDescription = stringResource(
                            if (isPlaying) Res.string.pause else Res.string.play,
                        ),
                        tint = Color.White,
                        modifier = Modifier.size(52.dp),
                    )
                }
                IconButton(onClick = onNext, modifier = Modifier.size(64.dp)) {
                    Icon(
                        vectorResource(Res.drawable.ic_player_next),
                        contentDescription = stringResource(Res.string.widget_next),
                        tint = Color.White,
                        modifier = Modifier.size(40.dp),
                    )
                }
                // Balances the lyrics button, so play stays centred.
                Box(Modifier.size(48.dp))
            }
            Text(
                unlockHint,
                color = Color.White.copy(alpha = 0.6f),
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
    }
}

private fun clockOf(ms: Long): String {
    val seconds = (ms / 1000).coerceAtLeast(0L)
    return "${seconds / 60}:${(seconds % 60).toString().padStart(2, '0')}"
}
