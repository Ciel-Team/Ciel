// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (ConnectedDevicesDialog), by haze; on Ciel's glass dialog.
// Only the pairing is here: the devices and their controls are on Settings › Connected devices.
package app.ciel.haze.ui.screens

import app.ciel.haze.ui.components.AppleButton
import app.ciel.haze.ui.components.IosTextField
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Arrangement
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
import app.ciel.haze.data.link.LinkBluetooth
import app.ciel.haze.data.link.rememberBluetoothAsk
import app.ciel.haze.data.link.LinkDiscovery
import app.ciel.haze.data.link.LinkHub
import app.ciel.haze.ui.components.GlassAlertDialog
import app.ciel.haze.ui.components.QrCode
import kotlinx.coroutines.launch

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
    val askForBluetooth = rememberBluetoothAsk(LinkBluetooth::sync)

    DisposableEffect(Unit) {
        askForBluetooth()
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
        title = { Text(stringResource(R.string.devices_add)) },
        text = {
            Column(
                Modifier.heightIn(max = 520.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.link_scan_hint), style = MaterialTheme.typography.bodyMedium)
                val current = pairing
                if (current != null) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        QrCode(content = current.link, size = 190.dp)
                        Text(
                            current.code,
                            style = MaterialTheme.typography.headlineMedium.copy(letterSpacing = 6.sp),
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.padding(top = 12.dp),
                        )
                        Text(
                            "${current.host ?: stringResource(R.string.link_no_address)}:${current.port}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    Text(stringResource(R.string.link_no_network), style = MaterialTheme.typography.bodyMedium)
                }
                val unpaired = nearby.filter { n -> devices.none { it.id == n.id } }
                if (unpaired.isNotEmpty()) {
                    Text(stringResource(R.string.link_nearby), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                }
                unpaired.forEach { device ->
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(device.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(R.string.link_nearby_hint, device.kind.replaceFirstChar { it.uppercase() }),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        AppleButton(stringResource(R.string.link_use), { address = "${device.host}:${device.port}" }, prominent = false)
                    }
                }
                Text(stringResource(R.string.link_pair_by_address), style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 6.dp))
                IosTextField(address, { address = it.trim() }, label = { Text(stringResource(R.string.link_address_label)) }, singleLine = true)
                IosTextField(code, { code = it.filter(Char::isDigit).take(6) }, label = { Text(stringResource(R.string.link_code_label)) }, singleLine = true)
                AnimatedVisibility(note != null, enter = Reveal, exit = Conceal) {
                    Text(note.orEmpty(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val failed = stringResource(R.string.link_pair_failed)
                AppleButton(
                    stringResource(if (busy) R.string.link_pairing else R.string.link_pair),
                    modifier = Modifier.fillMaxWidth(),
                    // No address means over Bluetooth.
                    enabled = !busy && code.length == 6,
                    onClick = {
                        busy = true
                        note = null
                        scope.launch {
                            val host = address.substringBefore(':').ifEmpty { null }
                            val port = address.substringAfter(':', "").toIntOrNull() ?: LinkHub.PAIR_PORT
                            note = LinkHub.pairWith(host, port, code).fold(
                                { resources.getString(R.string.link_connected_to, it.name) },
                                { it.message ?: failed },
                            )
                            busy = false
                        }
                    },
                )
            }
        },
    )
}

/** The status line eases in and out instead of popping. */
private val Reveal = fadeIn(tween(220, easing = FastOutSlowInEasing)) + expandVertically(tween(220, easing = FastOutSlowInEasing))
private val Conceal = fadeOut(tween(180, easing = FastOutSlowInEasing)) + shrinkVertically(tween(180, easing = FastOutSlowInEasing))
