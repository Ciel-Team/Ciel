// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (TvDevicesDialog), by haze.
package app.ciel.haze.ui.tv.dialogs

import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.link.LibrarySync
import app.ciel.haze.data.link.LinkDiscovery
import app.ciel.haze.data.link.LinkBluetooth
import app.ciel.haze.data.link.rememberBluetoothAsk
import app.ciel.haze.data.link.LinkFiles
import app.ciel.haze.data.link.LinkRemote
import app.ciel.haze.download.Downloads
import kotlinx.coroutines.launch
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import app.ciel.haze.data.link.LinkHub
import app.ciel.haze.ui.components.QrCode
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvListRow

@Composable
fun TvDevicesDialog(onDismiss: () -> Unit) {
    val pairing by LinkHub.pairing.collectAsState()
    val devices by LinkHub.devices.collectAsState()
    val context = LocalContext.current
    var files by remember { mutableStateOf(LinkFiles.enabled) }
    var note by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    val askForBluetooth = rememberBluetoothAsk(LinkBluetooth::sync)
    val onlySaved = stringResource(R.string.link_only_saved)
    val sent = stringResource(R.string.link_sent)
    DisposableEffect(Unit) {
        askForBluetooth()
        val opened = LinkHub.openPairing()
        if (opened != null) LinkDiscovery.start(context, opened.port, opened.id, opened.name, LinkHub.kind)
        onDispose { LinkDiscovery.stop(); LinkHub.closePairing() }
    }
    TvDialog(
        title = stringResource(R.string.link_devices_title),
        message = stringResource(R.string.link_scan_hint),
        onDismissRequest = onDismiss,
    ) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val current = pairing
            if (current != null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(content = current.link, size = 140.dp) }
                Text(current.code, modifier = Modifier.fillMaxWidth(), color = Color.White)
                Text("${current.host ?: stringResource(R.string.link_no_address)}:${current.port}", color = Color.White.copy(alpha = 0.6f))
            } else {
                Text(stringResource(R.string.link_no_network), color = Color.White)
            }
            var sharing by remember { mutableStateOf(LibrarySync.sharing) }
            TvListRow(
                title = stringResource(R.string.link_share_library),
                value = if (sharing) "On" else "Off",
                onClick = { sharing = !sharing; LibrarySync.sharing = sharing },
            )
            TvListRow(
                title = stringResource(R.string.link_share_files),
                value = if (files) "On" else "Off",
                onClick = { files = !files; LinkFiles.enabled = files; if (files) askForBluetooth() },
            )
            devices.forEach { device ->
                TvListRow(title = device.name, value = stringResource(R.string.remove), onClick = { LinkHub.unpair(device.id) })
                if (files) {
                    TvListRow(
                        title = stringResource(R.string.link_send_playing, device.name),
                        value = null,
                        onClick = {
                            val id = LinkRemote.controller?.currentMediaItem?.mediaId
                            // A local file plays under its own address; a download is looked up.
                            val saved = id?.takeIf { it.startsWith("content://") || it.startsWith("file://") }
                                ?: id?.let(Downloads::verifiedSavedUri)
                            if (saved == null) note = onlySaved
                            else scope.launch {
                                note = LinkFiles.send(context, device, Uri.parse(saved)).fold({ sent }, { it.message })
                            }
                        },
                    )
                }
            }
            note?.let { Text(it, color = Color.White) }
        }
        Spacer(Modifier.height(16.dp))
        TvDialogButton(text = stringResource(R.string.done), onClick = onDismiss, initialFocus = true)
    }
}
