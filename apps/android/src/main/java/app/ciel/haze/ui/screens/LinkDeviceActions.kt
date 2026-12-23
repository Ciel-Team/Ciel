// SPDX-License-Identifier: GPL-3.0-or-later
// The controls from cielsource's ConnectedDevicesDialog, by haze, under each device's row.
package app.ciel.haze.ui.screens

import app.ciel.haze.ui.icons.SfIcons
import app.ciel.haze.ui.components.IosButton
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.Alignment
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.Icons
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Arrangement
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.connect.LanConnect
import app.ciel.haze.data.link.LibrarySync
import app.ciel.haze.data.link.LinkDevice
import app.ciel.haze.data.link.LinkFiles
import app.ciel.haze.data.link.LinkRemote
import kotlinx.coroutines.launch
import org.json.JSONObject

/** Opens the system's picker for one audio file on this device; [then] gets the choice. */
@Composable
internal fun rememberAudioPicker(then: (Uri) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK }?.let(then)
    }
    return {
        launcher.launch(
            Intent(Intent.ACTION_OPEN_DOCUMENT)
                .addCategory(Intent.CATEGORY_OPENABLE)
                .setType("audio/*")
                .putExtra(Intent.EXTRA_LOCAL_ONLY, true),
        )
    }
}

/** What a paired device can be asked: take a file, play here or there, trade libraries. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LinkDeviceActions(device: LinkDevice, sendFiles: Boolean, relay: Boolean) {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var busy by remember { mutableStateOf(false) }
    val pickAndSend = rememberAudioPicker { uri ->
        scope.launch {
            busy = true
            LanConnect.toast(LinkFiles.send(context, device, uri).fold({ resources.getString(R.string.link_file_sent) }, { it.message ?: resources.getString(R.string.link_file_failed) }))
            busy = false
        }
    }
    // Over this network, else over Bluetooth.
    val reachable = device.host != null || relay
    if (!sendFiles && !reachable) return
    fun control(action: String) {
        scope.launch {
            LinkRemote.call(device, "POST", "/control", JSONObject().put("action", action))
                .onFailure { LanConnect.toast(it.message ?: resources.getString(R.string.link_unreachable)) }
        }
    }
    Column(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Transport keys keep previous-left, next-right in right-to-left languages too.
        if (reachable) CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                RoundKey(44.dp, { control("previous") }) {
                    Icon(Icons.Rounded.SkipPrevious, stringResource(R.string.link_previous), Modifier.size(28.dp))
                }
                RoundKey(56.dp, { control("toggle") }) {
                    // What the other device is doing isn't known here, so the key shows both.
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.PlayArrow, stringResource(R.string.link_play_pause), Modifier.size(24.dp))
                        Icon(Icons.Rounded.Pause, null, Modifier.size(20.dp))
                    }
                }
                RoundKey(44.dp, { control("next") }) {
                    Icon(Icons.Rounded.SkipNext, stringResource(R.string.link_next), Modifier.size(28.dp))
                }
            }
        }
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (sendFiles) {
                ActionPill(SfIcons.Upload, R.string.link_send_lan, !busy, pickAndSend)
            }
            if (reachable && device.kind == "desktop") {
                ActionPill(Icons.Rounded.Computer, R.string.link_play_on_desktop, !busy) {
                    val payload = LinkRemote.currentPlayback()
                    if (payload == null) LanConnect.toast(resources.getString(R.string.link_nothing_playing))
                    else scope.launch {
                        busy = true
                        LinkRemote.call(device, "POST", "/play", payload).fold({
                            if (LinkRemote.currentPlayback()?.optJSONArray("songs")?.toString() ==
                                payload.optJSONArray("songs")?.toString()) LinkRemote.controller?.pause()
                            LanConnect.toast(resources.getString(R.string.link_playing_on_desktop))
                        }, { LanConnect.toast(it.message ?: resources.getString(R.string.link_play_on_desktop_failed)) })
                        busy = false
                    }
                }
            }
            if (reachable) {
                ActionPill(SfIcons.Cached, R.string.link_sync) {
                    scope.launch {
                        LanConnect.toast(
                            LibrarySync.sync(device).fold(
                                { resources.getString(R.string.link_synced, it.songs, it.cards, it.downloads) },
                                { it.message.orEmpty() },
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoundKey(size: Dp, onClick: () -> Unit, icon: @Composable () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        modifier = Modifier.size(size),
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f),
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
        content = icon,
    )
}

/** A tinted pill with its symbol in front of the words. */
@Composable
private fun ActionPill(icon: ImageVector, label: Int, enabled: Boolean = true, onClick: () -> Unit) {
    IosButton(onClick, enabled = enabled, prominent = false) {
        Icon(icon, null, Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(label))
    }
}
