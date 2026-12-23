package app.ciel.haze.ui.replay

import app.ciel.haze.ui.icons.Glyphs
import app.ciel.haze.ui.components.PillSegmentedControl
import app.ciel.haze.R

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import app.ciel.haze.ui.icons.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import app.ciel.haze.data.stats.ReplaySummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.Locale

@Composable
fun ReplayShareSheet(
    summary: ReplaySummary,
    holder: String,
    memberSince: String?,
    page: ReplayStoryPage?,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    var poster by remember { mutableStateOf<Bitmap?>(null) }
    var failed by remember { mutableStateOf(false) }
    var saved by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    // How many of the GIF's pages are drawn, while it is being made.
    var drawn by remember { mutableStateOf<Int?>(null) }
    var gif by remember { mutableStateOf<File?>(null) }
    var gifFailed by remember { mutableStateOf(false) }
    val pages = remember(summary) { summary.storyPages() }

    suspend fun makeGif(): File? {
        gif?.let { return it }
        drawn = 0
        gifFailed = false
        val made = withContext(Dispatchers.Default) {
            runCatching {
                val file = shareFile(context, "wrapped.gif")
                file.outputStream().buffered().use { out ->
                    val loop = LoopingGif(out)
                    pages.forEachIndexed { at, each ->
                        loop.add(renderReplayPoster(context, summary, holder, memberSince, each))
                        drawn = at + 1
                    }
                    loop.finish()
                }
                file
            }.getOrNull()
        }
        drawn = null
        gif = made
        gifFailed = made == null
        return made
    }

    LaunchedEffect(summary, page) {
        poster = runCatching { renderReplayPoster(context, summary, holder, memberSince, page) }
            .onFailure { failed = true }
            .getOrNull()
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
            text = if (page == null) {
                stringResource(R.string.replay_share_summary_description)
            } else {
                stringResource(R.string.replay_share_card_description)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(16.dp))

        FormatChoice(moving, enabled = drawn == null) {
            moving = it
            saved = false
        }

        Box(
            Modifier
                .fillMaxWidth(0.42f)
                .align(Alignment.CenterHorizontally)
                .aspectRatio(9f / 16f)
                .clip(RoundedCornerShape(18.dp))
                .background(MaterialTheme.colorScheme.surfaceVariant),
            contentAlignment = Alignment.Center,
        ) {
            val image = poster
            when {
                image != null -> Image(
                    bitmap = image.asImageBitmap(),
                    contentDescription = stringResource(R.string.your_replay),
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxWidth(),
                )
                failed -> Text(
                    text = stringResource(R.string.couldnt_draw_picture),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                else -> CircularProgressIndicator()
            }
        }

        Spacer(Modifier.height(22.dp))

        val ready = poster != null && drawn == null
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShareAction(
                label = if (saved) stringResource(R.string.saved) else stringResource(R.string.save),
                icon = Glyphs.Download,
                accent = false,
                enabled = ready && !saved,
                modifier = Modifier.weight(1f),
            ) {
                val image = poster ?: return@ShareAction
                scope.launch {
                    saved = if (moving) {
                        makeGif()?.let { saveGifToGallery(context, it, summary.label) } == true
                    } else {
                        saveToGallery(context, image, summary.label)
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
                val image = poster ?: return@ShareAction
                scope.launch {
                    val intent = if (moving) {
                        makeGif()?.let { sendIntent(shareUri(context, it), GIF_MIME) }
                    } else {
                        cacheForSharing(context, image)?.let { sendIntent(it) }
                    } ?: return@launch
                    context.startActivity(
                        Intent.createChooser(intent, resources.getString(R.string.share_your_replay)),
                    )
                    onDismiss()
                }
            }
        }
        GifProgress(drawn, pages.size, gifFailed)
    }
}

/** One image, or every page as a GIF. */
@Composable
internal fun FormatChoice(moving: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    PillSegmentedControl(
        options = listOf(
            stringResource(R.string.replay_format_image),
            stringResource(R.string.replay_format_gif),
        ),
        selectedIndex = if (moving) 1 else 0,
        onSelect = { onChange(it == 1) },
        modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp),
        enabled = enabled,
    )
}

@Composable
internal fun GifProgress(drawn: Int?, pages: Int, failed: Boolean) {
    val text = when {
        drawn != null -> stringResource(R.string.replay_making_gif, drawn, pages)
        failed -> stringResource(R.string.couldnt_draw_picture)
        else -> return
    }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
    )
}

@Composable
internal fun ShareAction(
    label: String,
    icon: ImageVector,
    accent: Boolean,
    enabled: Boolean,
    saved: Boolean = false,
    savedLabel: String? = null,
    plainFill: Color? = null,
    busy: Boolean = false,
    busyLabel: String? = null,
    progress: Int? = null,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val background = when {
        accent -> MaterialTheme.colorScheme.primary
        plainFill != null -> plainFill
        else -> MaterialTheme.colorScheme.surfaceVariant
    }
    val foreground = when {
        accent -> MaterialTheme.colorScheme.onPrimary
        plainFill != null -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(
                if (plainFill != null && !accent) {
                    background.copy(alpha = background.alpha * if (enabled) 1f else 0.4f)
                } else {
                    background.copy(alpha = if (enabled) 1f else 0.4f)
                },
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 15.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val state = when {
            busy -> ActionState.BUSY
            saved -> ActionState.SAVED
            else -> ActionState.IDLE
        }
        Crossfade(targetState = state, label = "shareAction") { now ->
            Row(
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (now == ActionState.BUSY) {
                    if (progress != null && progress > 0) {
                        CircularProgressIndicator(
                            progress = { progress / 100f },
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = foreground,
                        )
                    } else {
                        CircularProgressIndicator(
                            modifier = Modifier.size(17.dp),
                            strokeWidth = 2.dp,
                            color = foreground,
                        )
                    }
                } else {
                    Icon(
                        imageVector = if (now == ActionState.SAVED) Glyphs.Check else icon,
                        contentDescription = null,
                        tint = foreground,
                        modifier = Modifier.size(19.dp),
                    )
                }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = when (now) {
                        ActionState.BUSY -> busyLabel ?: label
                        ActionState.SAVED -> savedLabel ?: label
                        ActionState.IDLE -> label
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.W700,
                    color = foreground,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (now == ActionState.BUSY && progress != null && progress > 0) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "$progress%",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = foreground,
                    )
                }
            }
        }
    }
}

private enum class ActionState { IDLE, BUSY, SAVED }

internal fun sendIntent(uri: Uri, type: String = MIME) = Intent(Intent.ACTION_SEND)
    .setType(type)
    .putExtra(Intent.EXTRA_STREAM, uri)
    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

internal suspend fun cacheForSharing(
    context: Context,
    bitmap: Bitmap,
    fileName: String = "wrapped.png",
): Uri? = withContext(Dispatchers.IO) {
    runCatching {
        val file = shareFile(context, fileName)
        FileOutputStream(file).use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        shareUri(context, file)
    }.getOrNull()
}

/** A file in the folder other apps may be handed. */
internal fun shareFile(context: Context, name: String) =
    File(File(context.cacheDir, SHARE_FOLDER).apply { mkdirs() }, name)

internal fun shareUri(context: Context, file: File): Uri =
    FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)

internal suspend fun saveToGallery(
    context: Context,
    bitmap: Bitmap,
    label: String,
    prefix: String = "ciel-wrapped",
): Boolean = addToGallery(context, "$prefix-${slug(label)}.png", MIME) {
    check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, it))
}

internal suspend fun saveGifToGallery(context: Context, gif: File, label: String): Boolean =
    addToGallery(context, "ciel-wrapped-${slug(label)}.gif", GIF_MIME) { out ->
        gif.inputStream().use { it.copyTo(out) }
    }

private fun slug(label: String) = label.replace(' ', '-').lowercase(Locale.ROOT)

private suspend fun addToGallery(
    context: Context,
    name: String,
    type: String,
    write: (OutputStream) -> Unit,
): Boolean = withContext(Dispatchers.IO) {
    runCatching {
        val values = ContentValues().apply {
            put(MediaStore.Images.Media.DISPLAY_NAME, name)
            put(MediaStore.Images.Media.MIME_TYPE, type)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                put(
                    MediaStore.Images.Media.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/Ciel",
                )
            }
        }
        val uri = context.contentResolver
            .insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
            ?: error("no row")
        context.contentResolver.openOutputStream(uri)?.use(write) ?: error("no stream")
        true
    }.getOrDefault(false)
}

private const val MIME = "image/png"
internal const val GIF_MIME = "image/gif"
private const val SHARE_FOLDER = "shared"
