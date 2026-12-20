package app.ciel.haze.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.ciel.haze.R
import app.ciel.haze.data.settings.AppSettings

const val DISCORD_INVITE = "https://discord.gg/S7TketusA3"

/** Asks to join the Ciel Discord; shown on each launch until joined or turned off. */
@Composable
fun CommunityPrompt(onClose: () -> Unit) {
    val uriHandler = LocalUriHandler.current
    GlassSheet(onDismissRequest = onClose, contentPadding = PaddingValues(0.dp)) { dismiss ->
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 19.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                painterResource(R.drawable.ic_discord),
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(32.dp),
            )
            Text(
                text = stringResource(R.string.join_community),
                modifier = Modifier.padding(top = 10.dp),
                style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.W600),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
            Text(
                text = stringResource(R.string.community_prompt_body),
                modifier = Modifier.padding(top = 4.dp),
                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp, lineHeight = 17.sp),
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center,
            )
        }
        AlertRule()
        AlertAction(label = stringResource(R.string.community_join_discord), emphasised = true, onClick = {
            uriHandler.openUri(DISCORD_INVITE)
            AppSettings.setCommunityPromptHidden(true)
            dismiss()
        })
        AlertRule()
        AlertAction(label = stringResource(R.string.dont_show_again), emphasised = false, onClick = {
            AppSettings.setCommunityPromptHidden(true)
            dismiss()
        })
    }
}
