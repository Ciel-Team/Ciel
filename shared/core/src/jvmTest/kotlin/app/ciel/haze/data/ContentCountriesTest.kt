package app.ciel.haze.data

import kotlin.test.Test
import kotlin.test.assertEquals

class ContentCountriesTest {
    @Test
    fun selectedCountriesOverrideDeviceAndKeepTheirOrder() {
        ContentCountries.setDeviceCountry("CH")
        ContentCountries.select(listOf("us", "GB", "US", "invalid"))
        assertEquals(listOf("US", "GB"), ContentCountries.effective)
        assertEquals("US", ContentCountries.primary)
        ContentCountries.select(emptyList())
        assertEquals(listOf("CH"), ContentCountries.effective)
    }

    @Test
    fun missingDeviceCountryFallsBackToUs() {
        ContentCountries.setDeviceCountry("")
        ContentCountries.select(emptyList())
        assertEquals("US", ContentCountries.primary)
    }
}
