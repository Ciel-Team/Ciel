// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.ui.screens

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.link.LinkInvite
import app.ciel.haze.data.link.rememberBluetoothAsk

/** Asks before pairing with a scanned code. [ready] holds it back until the app is on screen. */
@Composable
fun LinkInvitePrompt(ready: Boolean) {
    val pending by LinkInvite.pending.collectAsStateWithLifecycle()
    // With no network the two pair over Bluetooth, which may need allowing first.
    val accept = rememberBluetoothAsk(LinkInvite::accept)
    val invite = pending?.takeIf { ready } ?: return
    AlertDialog(
        onDismissRequest = LinkInvite::decline,
        title = { Text(stringResource(R.string.link_invite_title, invite.name)) },
        text = { Text(stringResource(R.string.link_invite_body)) },
        confirmButton = { TextButton(onClick = accept) { Text(stringResource(R.string.link_pair)) } },
        dismissButton = { TextButton(onClick = LinkInvite::decline) { Text(stringResource(android.R.string.cancel)) } },
    )
}
