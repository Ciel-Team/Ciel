package app.ciel.haze.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.BuildConfig
import app.ciel.haze.R
import app.ciel.haze.data.VersionRollback
import app.ciel.haze.data.VersionRollback.Step

private val RELEASES_MAX_HEIGHT = 280.dp

/** Lists older releases; picking one downloads, checks and saves it, then walks through backing up and uninstalling. */
@Composable
fun VersionRollbackSheet(onDismiss: () -> Unit, onBackUp: () -> Unit) {
    val context = LocalContext.current
    val releases by VersionRollback.releases.collectAsStateWithLifecycle()
    val step by VersionRollback.step.collectAsStateWithLifecycle()
    var confirming by remember { mutableStateOf<VersionRollback.Release?>(null) }
    var confirmUninstall by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        VersionRollback.reset()
        VersionRollback.load()
    }

    GlassSheet(onDismissRequest = onDismiss, contentPadding = PaddingValues(0.dp)) { _ ->
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.rollback_title),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
            )
            Body(
                when (val s = step) {
                    is Step.Downloading -> stringResource(R.string.update_downloading_body, s.version)
                    is Step.Saved -> stringResource(R.string.rollback_saved, s.version, s.fileName)
                    is Step.Failed -> stringResource(R.string.update_failed_body, s.version)
                    Step.Idle -> stringResource(R.string.rollback_installed, BuildConfig.VERSION_NAME) + "\n\n" +
                        stringResource(R.string.rollback_explainer)
                },
            )
            (step as? Step.Downloading)?.let { Progress(it.fraction) }
            (step as? Step.Failed)?.let {
                Text(
                    it.message,
                    Modifier.padding(top = 6.dp),
                    style = MaterialTheme.typography.bodySmall.copy(fontSize = 11.sp),
                    color = MaterialTheme.colorScheme.error,
                    textAlign = TextAlign.Center,
                )
            }
        }

        AlertRule()
        when (step) {
            is Step.Downloading -> AlertAction(stringResource(R.string.cancel), emphasised = false, onClick = VersionRollback::cancel)
            is Step.Saved -> {
                AlertAction(stringResource(R.string.rollback_back_up), emphasised = true, onClick = onBackUp)
                AlertRule()
                AlertAction(stringResource(R.string.rollback_uninstall), emphasised = false, destructive = true, onClick = { confirmUninstall = true })
            }
            is Step.Failed -> {
                AlertAction(stringResource(R.string.try_again), emphasised = true, onClick = VersionRollback::reset)
                AlertRule()
                AlertAction(stringResource(R.string.cancel), emphasised = false, onClick = onDismiss)
            }
            Step.Idle -> when (val r = releases) {
                VersionRollback.Releases.Loading -> Body(stringResource(R.string.rollback_loading), Modifier.padding(16.dp))
                is VersionRollback.Releases.Failed -> {
                    Body(stringResource(if (r.rateLimited) R.string.rollback_rate_limited else R.string.rollback_load_failed), Modifier.padding(16.dp))
                    AlertRule()
                    AlertAction(stringResource(R.string.retry), emphasised = true, onClick = VersionRollback::load)
                }
                is VersionRollback.Releases.Loaded -> if (r.releases.isEmpty()) {
                    Body(stringResource(R.string.rollback_empty), Modifier.padding(16.dp))
                } else {
                    Column(Modifier.heightIn(max = RELEASES_MAX_HEIGHT).verticalScroll(rememberScrollState())) {
                        r.releases.forEachIndexed { i, release ->
                            if (i > 0) AlertRule()
                            Text(
                                "Ciel ${release.version}",
                                Modifier
                                    .fillMaxWidth()
                                    .clickable(role = Role.Button) { confirming = release }
                                    .padding(horizontal = 16.dp, vertical = 12.dp),
                                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 16.sp),
                                color = MaterialTheme.colorScheme.primary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                }
            }
        }
    }

    confirming?.let { release ->
        GlassAlertDialog(
            onDismissRequest = { confirming = null },
            title = { Text(stringResource(R.string.rollback_confirm_title, release.version)) },
            text = { Text(stringResource(R.string.rollback_confirm_body)) },
            confirmButton = {
                TextButton(onClick = {
                    confirming = null
                    if (VersionRollback.savesToDownloads) {
                        VersionRollback.start(context, release)
                    } else {
                        // Android 9 and older can't save to Downloads without a storage permission; the browser can.
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(release.pageUrl))) }
                    }
                }) { Text(stringResource(R.string.download)) }
            },
            dismissButton = { TextButton(onClick = { confirming = null }) { Text(stringResource(R.string.cancel)) } },
        )
    }
    if (confirmUninstall) {
        GlassAlertDialog(
            onDismissRequest = { confirmUninstall = false },
            title = { Text(stringResource(R.string.rollback_uninstall)) },
            text = { Text(stringResource(R.string.rollback_uninstall_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmUninstall = false
                    VersionRollback.openAppSettings(context)
                }) { Text(stringResource(R.string.rollback_uninstall), color = Color(0xFFFF453A)) }
            },
            dismissButton = { TextButton(onClick = { confirmUninstall = false }) { Text(stringResource(R.string.cancel)) } },
        )
    }
}

@Composable
private fun Body(text: String, modifier: Modifier = Modifier.padding(top = 4.dp)) {
    Text(
        text,
        modifier,
        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
        color = MaterialTheme.colorScheme.onSurface,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun Progress(fraction: Float) {
    Box(
        Modifier
            .padding(top = 12.dp)
            .fillMaxWidth()
            .height(4.dp)
            .clip(RoundedCornerShape(2.dp))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.14f)),
    ) {
        if (fraction > 0f) {
            Box(
                Modifier
                    .fillMaxWidth(fraction)
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
