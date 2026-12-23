package app.ciel.haze.ui.replay.year

import app.ciel.haze.ui.replay.FormatChoice
import app.ciel.haze.ui.replay.GIF_MIME
import app.ciel.haze.ui.replay.GifProgress
import app.ciel.haze.ui.replay.LoopingGif
import app.ciel.haze.ui.replay.saveGifToGallery
import app.ciel.haze.ui.replay.shareFile
import app.ciel.haze.ui.replay.shareUri
import androidx.compose.runtime.key
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import app.ciel.haze.ui.icons.Glyphs
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.ui.replay.ShareAction
import app.ciel.haze.ui.replay.cacheForSharing
import app.ciel.haze.ui.replay.saveToGallery
import app.ciel.haze.ui.replay.sendIntent
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ReplayYearShareSheet(year: ReplayYear, slide: YearSlide, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val layer = rememberGraphicsLayer()
    var picture by remember { mutableStateOf<Bitmap?>(null) }
    var saved by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    // The slide on show while each is captured for the GIF, and how many are done.
    var turning by remember { mutableStateOf<YearSlide?>(null) }
    var drawn by remember { mutableStateOf<Int?>(null) }
    var gif by remember { mutableStateOf<File?>(null) }
    var gifFailed by remember { mutableStateOf(false) }

    suspend fun makeGif(): File? {
        gif?.let { return it }
        gifFailed = false
        val made = runCatching {
            val file = shareFile(context, "wrapped-year.gif")
            file.outputStream().buffered().use { out ->
                val loop = LoopingGif(out, GIF_WIDTH, GIF_HEIGHT)
                year.slides.forEachIndexed { at, next ->
                    drawn = at
                    turning = next
                    delay(SETTLE_MS)
                    val page = layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
                    withContext(Dispatchers.Default) { loop.add(page) }
                }
                loop.finish()
            }
            file
        }.getOrNull()
        turning = null
        drawn = null
        gif = made
        gifFailed = made == null
        return made
    }

    LaunchedEffect(year, slide) {
        delay(SETTLE_MS)
        picture = runCatching {
            layer.toImageBitmap().asAndroidBitmap().copy(Bitmap.Config.ARGB_8888, false)
        }.getOrNull()
    }

    Column(
        Modifier
            .fillMaxWidth()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(bottom = 20.dp),
    ) {
        Text(
            text = stringResource(R.string.share_my_replay),
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.W800,
            color = MaterialTheme.colorScheme.onBackground,
            modifier = Modifier.padding(bottom = 4.dp),
        )
        Text(
            text = stringResource(R.string.replay_share_card_description),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        FormatChoice(moving, enabled = drawn == null) {
            moving = it
            saved = false
        }

        BoxWithConstraints(
            Modifier
                .fillMaxWidth(0.42f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(CARD_WIDTH / CARD_HEIGHT)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val captured = picture
            if (captured != null && turning == null) {
                Image(
                    bitmap = captured.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_replay),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                val scale = maxWidth / CARD_WIDTH.dp
                val shown = turning ?: slide
                key(shown) {
                    YearCardStill(
                        year = year,
                        slide = shown,
                        modifier = Modifier
                            .requiredSize(CARD_WIDTH.dp, CARD_HEIGHT.dp)
                            .graphicsLayer {
                                scaleX = scale
                                scaleY = scale
                            }
                            .drawWithContent {
                                layer.record { this@drawWithContent.drawContent() }
                                drawLayer(layer)
                            }
                            .clipToBounds(),
                    )
                }
                if (turning == null) CircularProgressIndicator(Modifier.align(Alignment.Center))
            }
        }

        Spacer(Modifier.height(22.dp))

        val ready = picture != null && drawn == null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Glyphs.Download,
                accent = false,
                enabled = ready && !saved,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                scope.launch {
                    saved = if (moving) {
                        makeGif()?.let { saveGifToGallery(context, it, "${year.year}") } == true
                    } else {
                        saveToGallery(context, image, "${year.year}-${slide.name.lowercase()}")
                    }
                }
            }
            ShareAction(
                label = stringResource(R.string.share),
                icon = Glyphs.IosShare,
                accent = true,
                enabled = ready,
                modifier = Modifier.weight(1f),
            ) {
                val image = picture ?: return@ShareAction
                scope.launch {
                    val intent = if (moving) {
                        makeGif()?.let { sendIntent(shareUri(context, it), GIF_MIME) }
                    } else {
                        cacheForSharing(context, image, fileName = "wrapped-year.png")?.let { sendIntent(it) }
                    } ?: return@launch
                    context.startActivity(
                        Intent.createChooser(intent, resources.getString(R.string.share_your_replay)),
                    )
                    onDismiss()
                }
            }
        }
        GifProgress(drawn, year.slides.size, gifFailed)
    }
}

private const val CARD_WIDTH = 405f
private const val CARD_HEIGHT = 720f
private const val GIF_WIDTH = 405
private const val GIF_HEIGHT = 720

private const val SETTLE_MS = 1_200L
