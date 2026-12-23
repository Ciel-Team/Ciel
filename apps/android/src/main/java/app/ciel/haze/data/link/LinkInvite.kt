// SPDX-License-Identifier: GPL-3.0-or-later
// Ported from cielsource (app.daze.night.data.link), by haze.
package app.ciel.haze.data.link

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import app.ciel.haze.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** The pairing code as a link, so that a phone's ordinary camera can open Ciel with it. */
object LinkInvite {
    private const val EXTRA_CONSUMED = "ciel.linkInviteConsumed"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)

    /** A code that was scanned, waiting for the person to agree. [host] is null with no network. */
    data class Invite(val host: String?, val port: Int, val code: String, val name: String)

    private val _pending = MutableStateFlow<Invite?>(null)
    val pending: StateFlow<Invite?> = _pending.asStateFlow()

    fun url(pairing: LinkPairing): String = Uri.Builder().scheme("https").authority("ciel.party").path("/pair")
        .apply { pairing.host?.let { appendQueryParameter("h", it) } }
        .appendQueryParameter("p", pairing.port.toString())
        .appendQueryParameter("c", pairing.code)
        .appendQueryParameter("n", pairing.name)
        .build().toString()

    /** Takes a pairing link. Nothing pairs until [accept]: anything can send someone a link. */
    fun consume(intent: Intent?): Boolean {
        if (intent?.action != Intent.ACTION_VIEW || intent.getBooleanExtra(EXTRA_CONSUMED, false)) return false
        val data = intent.data ?: return false
        if (data.host != "ciel.party" || data.path != "/pair") return false
        intent.putExtra(EXTRA_CONSUMED, true)
        val port = data.getQueryParameter("p")?.toIntOrNull()?.takeIf { it in 1..65535 }
        val code = data.getQueryParameter("c")?.takeIf { it.length == 6 && it.all(Char::isDigit) }
        if (port == null || code == null) {
            Toast.makeText(LinkHub.appContext, R.string.link_pair_incomplete, Toast.LENGTH_LONG).show()
            return true
        }
        _pending.value = Invite(
            // Only an address on a home network is ever called.
            host = data.getQueryParameter("h")?.takeIf(LinkFiles::localAddress),
            port = port,
            code = code,
            name = data.getQueryParameter("n")?.take(40)?.ifBlank { null } ?: "Ciel",
        )
        return true
    }

    fun decline() {
        _pending.value = null
    }

    fun accept() {
        val invite = _pending.value ?: return
        _pending.value = null
        val app = LinkHub.appContext
        scope.launch {
            val message = LinkHub.pairWith(invite.host, invite.port, invite.code, invite.name).fold(
                { app.getString(R.string.link_connected_to, it.name) },
                { it.message ?: app.getString(R.string.link_pair_failed) },
            )
            Toast.makeText(app, message, Toast.LENGTH_LONG).show()
        }
    }
}
