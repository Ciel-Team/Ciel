package app.ciel.haze.data

import java.util.Locale
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

/** An empty selection follows the device. The first selected country is used for single-region requests. */
object ContentCountries {
    private val valid = Locale.getISOCountries().toSet()
    private val _selected = MutableStateFlow<List<String>>(emptyList())
    val selected = _selected.asStateFlow()
    private var device = Locale.getDefault().country

    fun setDeviceCountry(country: String) {
        device = country.uppercase(Locale.ROOT)
    }

    fun select(countries: List<String>) {
        _selected.value = countries.map { it.trim().uppercase(Locale.ROOT) }.filter { it in valid }.distinct()
    }

    val deviceCountry: String get() = device.takeIf { it in valid } ?: "US"
    val effective: List<String> get() = selected.value.ifEmpty { listOf(deviceCountry) }
    val primary: String get() = effective.first()
    fun available(): Set<String> = valid
    fun name(code: String): String = Locale("", code).getDisplayCountry(Locale.getDefault()).ifBlank { code }
}
