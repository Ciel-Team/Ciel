package app.ciel.haze.ui.screens

import app.ciel.haze.ui.components.AppleButton
import android.content.Intent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Tv
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.connect.LanConnect
import app.ciel.haze.connect.PairedDevice
import app.ciel.haze.data.link.LibrarySync
import app.ciel.haze.data.link.LinkBluetooth
import app.ciel.haze.data.link.LinkFiles
import app.ciel.haze.data.link.LinkHub
import app.ciel.haze.data.link.LinkRelay
import app.ciel.haze.data.link.rememberBluetoothAsk
import app.ciel.haze.ui.components.IosSwitch
import app.ciel.haze.ui.components.PillTextField
import app.ciel.haze.ui.icons.SfIcons

/**
 * Settings' one way in to other devices: the computers and TVs this phone is paired
 * with, and how many are here right now.
 */
@Composable
internal fun ConnectSettingsRow(onClick: () -> Unit) {
    val enabled by LanConnect.enabled.collectAsStateWithLifecycle()
    val peers by LanConnect.peers.collectAsStateWithLifecycle()
    val paired by LanConnect.paired.collectAsStateWithLifecycle()
    val linked by LinkHub.devices.collectAsState()
    val count = paired.size + linked.count { device -> paired.none { it.link == device.id } }
    SettingsRow(
        icon = SfIcons.Link,
        title = stringResource(R.string.devices_title),
        subtitle = when {
            peers.isNotEmpty() -> stringResource(R.string.connect_connected_to, peers.joinToString { it.name })
            count > 0 -> stringResource(R.string.connect_paired_count, count)
            !enabled -> stringResource(R.string.connect_off)
            else -> stringResource(R.string.devices_subtitle)
        },
        onClick = onClick,
    )
}

/**
 * Settings → Connected devices: the one place to pair with a computer or TV, and what
 * can be done with each.
 *
 * A computer is paired once, for playback and add-ons (Ciel Connect) and for files and
 * libraries (Ciel Link) together: by pointing the camera at its code, or by pressing
 * Pair there and accepting the code that comes up here.
 */
@Composable
fun ConnectScreen(contentPadding: PaddingValues, modifier: Modifier = Modifier) {
    val enabled by LanConnect.enabled.collectAsStateWithLifecycle()
    val name by LanConnect.name.collectAsStateWithLifecycle()
    val peers by LanConnect.peers.collectAsStateWithLifecycle()
    val paired by LanConnect.paired.collectAsStateWithLifecycle()
    val speakerPeer by LanConnect.speakerPeer.collectAsStateWithLifecycle()
    // Read so an addon added from a PC's list shows as Added straight away.
    @Suppress("UNUSED_VARIABLE")
    val sources by app.ciel.haze.data.sources.SourceRegistry.configs.collectAsStateWithLifecycle()
    var editingName by remember { mutableStateOf<String?>(null) }
    val links = LocalUriHandler.current
    val linked by LinkHub.devices.collectAsState()
    val others = linked.filter { device -> paired.none { it.link == device.id } }
    var adding by remember { mutableStateOf(false) }
    var relay by remember { mutableStateOf(LinkRelay.enabled) }
    var sendFiles by remember { mutableStateOf(LinkFiles.enabled) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(contentPadding),
    ) {
        SettingsPageTitle(stringResource(R.string.devices_title))

        SettingsGroup {
            SettingsRow(
                icon = SfIcons.Wifi,
                title = stringResource(R.string.connect_visible),
                subtitle = stringResource(R.string.connect_visible_subtitle),
                trailing = { IosSwitch(checked = enabled, onCheckedChange = LanConnect::setEnabled) },
                onClick = { LanConnect.setEnabled(!enabled) },
            )
            RowDivider()
            val editing = editingName
            if (editing == null) {
                SettingsRow(
                    icon = SfIcons.Phone,
                    title = stringResource(R.string.connect_this_phone),
                    value = name,
                    onClick = { editingName = name },
                )
            } else {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 10.dp)) {
                    PillTextField(
                        value = editing,
                        onValueChange = { editingName = it.take(60) },
                        placeholder = stringResource(R.string.connect_this_phone),
                    )
                    AppleButton(stringResource(R.string.save), onClick = {
                        LanConnect.rename(editing.takeIf { it.isNotBlank() })
                        editingName = null
                    })
                }
            }
        }

        SettingsGroup(header = stringResource(R.string.devices_yours)) {
            if (paired.isEmpty() && others.isEmpty()) {
                SettingsRow(
                    icon = Icons.Rounded.Computer,
                    title = stringResource(R.string.devices_none),
                    subtitle = stringResource(R.string.devices_how_to_pair),
                )
                RowDivider()
            }
            paired.forEach { device ->
                key(device.id) {
                    val peer = peers.firstOrNull { it.id == device.id }
                    PairedRow(
                        device = device,
                        addons = peer?.addons.orEmpty(),
                        subtitle = when {
                            speakerPeer == device.id -> stringResource(R.string.connect_playing_on, peer?.name ?: device.name)
                            peer != null -> peer.state?.track?.takeIf { peer.state?.active == true }
                                ?.let { stringResource(R.string.connect_peer_playing, it.title) }
                                ?: stringResource(R.string.connect_peer_connected)
                            else -> stringResource(R.string.connect_peer_away)
                        },
                    )
                    linked.firstOrNull { it.id == device.link }?.let { LinkDeviceActions(it, sendFiles, relay) }
                    RowDivider()
                }
            }
            others.forEach { device ->
                key(device.id) {
                    SettingsRow(
                        icon = when (device.kind) {
                            "tv" -> Icons.Rounded.Tv
                            "desktop" -> Icons.Rounded.Computer
                            else -> SfIcons.Phone
                        },
                        title = device.name,
                        subtitle = device.kind.replaceFirstChar { it.uppercase() },
                        trailing = {
                            AppleButton(stringResource(R.string.remove), { LinkHub.unpair(device.id) }, prominent = false, destructive = true)
                        },
                    )
                    LinkDeviceActions(device, sendFiles, relay)
                    RowDivider()
                }
            }
            SettingsRow(
                icon = SfIcons.Link,
                title = stringResource(R.string.devices_add),
                subtitle = stringResource(R.string.devices_add_subtitle),
                onClick = { adding = true },
            )
            RowDivider()
            SettingsRow(
                icon = Icons.Rounded.Computer,
                title = stringResource(R.string.connect_get_pc),
                subtitle = stringResource(R.string.connect_get_pc_subtitle),
                onClick = { links.openUri(PC_DOWNLOAD_URL) },
            )
        }

        SharingSettings(
            relay = relay,
            onRelay = { relay = it; LinkRelay.enabled = it },
            sendFiles = sendFiles,
            onSendFiles = { sendFiles = it; LinkFiles.enabled = it },
        )

        Text(
            text = stringResource(R.string.connect_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 32.dp, vertical = 8.dp),
        )
    }
    if (adding) ConnectedDevicesDialog(onDismiss = { adding = false })
}

private const val PC_DOWNLOAD_URL = "https://github.com/diimhaze/ciel-pc/releases/latest"

/** What this device shares with the others: the relay, the library and audio files. */
@Composable
private fun SharingSettings(relay: Boolean, onRelay: (Boolean) -> Unit, sendFiles: Boolean, onSendFiles: (Boolean) -> Unit) {
    var sharing by remember { mutableStateOf(LibrarySync.sharing) }
    val context = LocalContext.current
    val askForBluetooth = rememberBluetoothAsk(LinkBluetooth::sync)
    // Android's own Bluetooth sending, to a device that doesn't run Ciel.
    val sendOverBluetooth = rememberAudioPicker { uri ->
        val intent = Intent(Intent.ACTION_SEND).setType(context.contentResolver.getType(uri) ?: "audio/*")
            .putExtra(Intent.EXTRA_STREAM, uri).setPackage("com.android.bluetooth")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        runCatching { context.startActivity(intent) }.onFailure { LanConnect.toast("Bluetooth file sharing is unavailable.") }
    }

    SettingsGroup(header = stringResource(R.string.devices_sharing)) {
        SettingsRow(
            icon = SfIcons.Wifi,
            title = stringResource(R.string.link_relay),
            subtitle = stringResource(R.string.link_relay_hint),
            trailing = { IosSwitch(checked = relay, onCheckedChange = onRelay) },
        )
        RowDivider()
        SettingsRow(
            icon = SfIcons.Link,
            title = stringResource(R.string.link_share_library),
            subtitle = stringResource(R.string.link_share_library_hint),
            trailing = { IosSwitch(checked = sharing, onCheckedChange = { sharing = it; LibrarySync.sharing = it }) },
        )
        RowDivider()
        SettingsRow(
            icon = SfIcons.Link,
            title = stringResource(R.string.link_share_files),
            subtitle = stringResource(R.string.link_share_files_hint),
            trailing = {
                IosSwitch(checked = sendFiles, onCheckedChange = { onSendFiles(it); if (it) askForBluetooth() })
            },
        )
        if (sendFiles) {
            RowDivider()
            SettingsRow(
                icon = SfIcons.Link,
                title = stringResource(R.string.link_send_bluetooth),
                onClick = sendOverBluetooth,
            )
        }
    }
}

@Composable
private fun PairedRow(device: PairedDevice, addons: List<app.ciel.haze.connect.ConnectAddon>, subtitle: String) {
    Column {
    SettingsRow(
        icon = if (device.form == "desktop") Icons.Rounded.Computer else Icons.Rounded.Laptop,
        title = device.name,
        subtitle = subtitle,
        trailing = {
            AppleButton(stringResource(R.string.connect_forget), { LanConnect.forget(device.id) }, prominent = false, destructive = true)
        },
    )
    // The PC's addons, to add here: the same URLs work on both, and each
    // device gets its own token from the addon auth service.
    if (addons.isNotEmpty()) {
        Text(
            text = stringResource(R.string.connect_addons_on, device.name),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 56.dp, top = 2.dp),
        )
        addons.forEach { addon ->
            androidx.compose.foundation.layout.Row(
                modifier = Modifier.fillMaxWidth().padding(start = 56.dp, end = 8.dp),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
            ) {
                Text(
                    text = addon.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                )
                if (LanConnect.hasAddon(addon.url)) {
                    Text(
                        stringResource(R.string.connect_addon_added_short),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp),
                    )
                } else {
                    AppleButton(stringResource(R.string.connect_addon_add), { LanConnect.installAddon(addon) }, prominent = false)
                }
            }
        }
    }
    }
}
