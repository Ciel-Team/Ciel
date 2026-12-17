package app.ciel.haze.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ciel.haze.R
import app.ciel.haze.data.settings.AppSettings
import java.util.Locale

@Composable
fun ContentCountriesDialog(onDismiss: () -> Unit) {
    val saved by app.ciel.haze.data.ContentCountries.selected.collectAsStateWithLifecycle()
    var selected by remember { mutableStateOf(saved) }
    var query by remember { mutableStateOf("") }
    val locale = LocalLocale.current.platformLocale
    val countries = remember(locale) {
        Locale.getISOCountries().map { code -> code to Locale("", code).getDisplayCountry(locale) }
            .sortedBy { it.second.lowercase(locale) }
    }
    val shown = remember(countries, query) {
        val search = query.trim()
        countries.filter { (code, name) ->
            search.isEmpty() || name.contains(search, ignoreCase = true) || code.contains(search, ignoreCase = true)
        }
    }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.widthIn(max = 400.dp).fillMaxWidth().padding(20.dp)) {
                Text(stringResource(R.string.content_countries), style = MaterialTheme.typography.titleLarge)
                Text(
                    stringResource(R.string.content_countries_description),
                    Modifier.padding(top = 6.dp, bottom = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CountryChoice(
                    label = stringResource(R.string.content_countries_auto),
                    selected = selected.isEmpty(),
                    onClick = { selected = emptyList() },
                )
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    label = { Text(stringResource(R.string.content_countries_search)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp),
                )
                LazyColumn(Modifier.heightIn(max = 320.dp)) {
                    items(shown, key = { it.first }) { (code, name) ->
                        CountryChoice(name, code in selected) {
                            selected = if (code in selected) selected - code else selected + code
                        }
                    }
                }
                Row(Modifier.fillMaxWidth().padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text(stringResource(R.string.content_countries_cancel)) }
                    TextButton(onClick = {
                        AppSettings.setContentCountries(selected)
                        onDismiss()
                    }) { Text(stringResource(R.string.content_countries_apply)) }
                }
            }
        }
    }
}

@Composable
private fun CountryChoice(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 48.dp).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = selected, onCheckedChange = null)
        Text(label, Modifier.padding(start = 12.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
