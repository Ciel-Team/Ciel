package app.ciel.haze.ui.tv.dialogs

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import app.ciel.haze.data.sources.addon.AddonAuth
import app.ciel.haze.ui.tv.components.TvDialog
import app.ciel.haze.ui.tv.components.TvDialogButton
import app.ciel.haze.ui.tv.components.TvTextField
import app.ciel.haze.ui.tv.components.tvInitialFocus
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@Composable
fun TvAddonPairingDialog(onDismiss: () -> Unit) {
    val scope = rememberCoroutineScope()
    var code by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    TvDialog(title = "Pair Ciel device", message = "Enter the one-time code from your Ciel operator.",
        onDismissRequest = { if (!busy) onDismiss() }) {
        TvTextField(value = code, onValueChange = { code = it; error = null },
            placeholder = "Pairing code", modifier = Modifier.tvInitialFocus(),
            capitalization = KeyboardCapitalization.Characters, visualTransformation = PasswordVisualTransformation())
        error?.let { Text(it) }
        Spacer(Modifier.height(12.dp))
        TvDialogButton(text = if (busy) "Pairing…" else "Pair device",
            enabled = !busy && AddonAuth.normalizeTesterCode(code).length == 25,
            onClick = {
                busy = true
                scope.launch {
                    try {
                        AddonAuth.pairDevice(code)
                        code = ""
                        onDismiss()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        error = e.message ?: "Pairing failed"
                    } finally {
                        busy = false
                    }
                }
            })
        TvDialogButton(text = "Cancel", enabled = !busy, onClick = onDismiss)
    }
}
