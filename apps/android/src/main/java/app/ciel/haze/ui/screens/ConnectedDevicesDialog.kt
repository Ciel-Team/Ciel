// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (ConnectedDevicesDialog), by haze; on Ciel's glass dialog.
package app.ciel.haze.ui.screens

import android.content.Intent
import android.app.Activity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import app.ciel.haze.ui.components.IosTextField
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ciel.haze.R
import app.ciel.haze.data.link.LibrarySync
import app.ciel.haze.data.link.LinkDiscovery
import app.ciel.haze.data.link.LinkHub
import app.ciel.haze.data.link.LinkDevice
import app.ciel.haze.data.link.LinkFiles
import app.ciel.haze.data.link.LinkRelay
import app.ciel.haze.data.link.LinkRemote
import app.ciel.haze.ui.components.GlassAlertDialog
import app.ciel.haze.ui.components.IosSwitch
import app.ciel.haze.ui.components.QrCode
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun localAudioPicker() = Intent(Intent.ACTION_OPEN_DOCUMENT)
    .addCategory(Intent.CATEGORY_OPENABLE)
    .setType("audio/*")
    .putExtra(Intent.EXTRA_LOCAL_ONLY, true)

@Composable
fun ConnectedDevicesDialog(onDismiss: () -> Unit) {
    val devices by LinkHub.devices.collectAsState()
    val pairing by LinkHub.pairing.collectAsState()
    val nearby by LinkDiscovery.nearby.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val resources = LocalResources.current
    var address by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var note by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var relay by remember { mutableStateOf(LinkRelay.enabled) }
    var sharing by remember { mutableStateOf(LibrarySync.sharing) }
    var fileSharing by remember { mutableStateOf(LinkFiles.enabled) }
    var sendTo by remember { mutableStateOf<LinkDevice?>(null) }
    val lanFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        val device = sendTo
        sendTo = null
        if (uri != null && device != null) scope.launch {
            busy = true
            note = LinkFiles.send(context, device, uri).fold({ "Audio file sent." }, { it.message ?: "Transfer failed." })
            busy = false
        }
    }
    val bluetoothFile = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        val uri = result.data?.data?.takeIf { result.resultCode == Activity.RESULT_OK }
        if (uri != null) {
            val intent = Intent(Intent.ACTION_SEND).setType(context.contentResolver.getType(uri) ?: "audio/*")
                .putExtra(Intent.EXTRA_STREAM, uri).setPackage("com.android.bluetooth")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            note = runCatching { context.startActivity(intent); null }.getOrElse { "Bluetooth file sharing is unavailable." }
        }
    }

    DisposableEffect(Unit) {
        val opened = LinkHub.openPairing()
        if (opened != null) LinkDiscovery.start(context, opened.port, opened.id, opened.name, LinkHub.kind)
        onDispose {
            LinkDiscovery.stop()
            LinkHub.closePairing()
        }
    }

    GlassAlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.done)) } },
        title = { Text(stringResource(R.string.link_devices_title)) },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(stringResource(R.string.link_scan_hint), style = MaterialTheme.typography.bodyMedium)
                val current = pairing
                if (current != null) {
                    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { QrCode(content = current.link, size = 190.dp) }
                    Text(current.code, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.fillMaxWidth())
                    Text(
                        "${current.host ?: stringResource(R.string.link_no_address)}:${current.port}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                } else {
                    Text(stringResource(R.string.link_no_network), style = MaterialTheme.typography.bodyMedium)
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.link_relay), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IosSwitch(checked = relay, onCheckedChange = { relay = it; LinkRelay.enabled = it })
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.link_share_library), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    IosSwitch(checked = sharing, onCheckedChange = { sharing = it; LibrarySync.sharing = it })
                }
                if (LinkHub.kind == "phone") {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.link_share_files), style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                        IosSwitch(checked = fileSharing, onCheckedChange = { fileSharing = it; LinkFiles.enabled = it })
                    }
                    if (fileSharing) {
                        Text(stringResource(R.string.link_share_files_hint), style = MaterialTheme.typography.bodySmall)
                        TextButton(onClick = { bluetoothFile.launch(localAudioPicker()) }) { Text(stringResource(R.string.link_send_bluetooth)) }
                    }
                }
                if (devices.isNotEmpty()) {
                    Text(stringResource(R.string.link_paired), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                }
                devices.forEach { device ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.bodyLarge)
                            Text(device.kind.replaceFirstChar { it.uppercase() }, style = MaterialTheme.typography.bodySmall)
                        }
                        TextButton(onClick = { LinkHub.unpair(device.id) }) { Text(stringResource(R.string.remove)) }
                    }
                    if (device.host != null || relay) {
                        if (device.kind == "desktop") {
                            TextButton(enabled = !busy, onClick = {
                                val payload = LinkRemote.currentPlayback()
                                if (payload == null) note = "Nothing is playing on this device."
                                else scope.launch {
                                    busy = true
                                    note = LinkRemote.call(device, "POST", "/play", payload).fold({
                                        if (LinkRemote.currentPlayback()?.optJSONArray("songs")?.toString() ==
                                            payload.optJSONArray("songs")?.toString()) LinkRemote.controller?.pause()
                                        "Playing on the desktop."
                                    }, { it.message ?: "Could not play on the desktop." })
                                    busy = false
                                }
                            }) { Text(stringResource(R.string.link_play_on_desktop)) }
                        }
                        if (fileSharing && device.kind == "desktop" && device.host != null) {
                            TextButton(enabled = !busy, onClick = { sendTo = device; lanFile.launch(localAudioPicker()) }) {
                                Text(stringResource(R.string.link_send_lan))
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            listOf(
                                "previous" to R.string.link_previous,
                                "toggle" to R.string.link_play_pause,
                                "next" to R.string.link_next,
                            ).forEach { (action, label) ->
                                TextButton(onClick = {
                                    scope.launch {
                                        LinkRemote.call(device, "POST", "/control", JSONObject().put("action", action))
                                            .onFailure { note = it.message }
                                    }
                                }) { Text(stringResource(label)) }
                            }
                        }
                        TextButton(onClick = {
                            scope.launch {
                                note = LibrarySync.sync(device).fold(
                                    { resources.getString(R.string.link_synced, it.songs, it.cards, it.downloads) },
                                    { it.message },
                                )
                            }
                        }) { Text(stringResource(R.string.link_sync)) }
                    }
                }
                val unpaired = nearby.filter { n -> devices.none { it.id == n.id } }
                if (unpaired.isNotEmpty()) {
                    Text(stringResource(R.string.link_nearby), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                }
                unpaired.forEach { device ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(device.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.link_nearby_hint, device.kind.replaceFirstChar { it.uppercase() }),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                        TextButton(onClick = { address = "${device.host}:${device.port}" }) { Text(stringResource(R.string.link_use)) }
                    }
                }
                Text(stringResource(R.string.link_pair_by_address), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                IosTextField(address, { address = it.trim() }, label = { Text(stringResource(R.string.link_address_label)) }, singleLine = true)
                IosTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text(stringResource(R.string.link_code_label)) }, singleLine = true)
                note?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
                val failed = stringResource(R.string.link_pair_failed)
                TextButton(
                    enabled = !busy && address.isNotEmpty() && code.length == 6,
                    onClick = {
                        busy = true
                        note = null
                        scope.launch {
                            val host = address.substringBefore(':')
                            val port = address.substringAfter(':', "").toIntOrNull() ?: LinkHub.PAIR_PORT
                            note = LinkHub.pairWith(host, port, code).fold(
                                { resources.getString(R.string.link_connected_to, it.name) },
                                { it.message ?: failed },
                            )
                            busy = false
                        }
                    },
                ) { Text(stringResource(if (busy) R.string.link_pairing else R.string.link_pair)) }
            }
        },
    )
}
