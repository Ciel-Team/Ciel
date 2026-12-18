package app.ciel.haze

import app.ciel.haze.data.sources.SourceConfig
import app.ciel.haze.data.sources.SourceKind
import app.ciel.haze.data.sources.SourceRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class ArchiveSourceMigrationTest {
    @Test fun removesOnlyTheRetiredArchiveAddons() {
        assertFalse(SourceRegistry.DEFAULT_ADDONS.any { it.contains("archive.ciel.party") })
        val urls = listOf(
            "http://archives.ciel.party/path",
            "https://archive.ciel.party",
            "https://ARCHIVE.ciel.party:443/manifest.json",
            "https://archive.ciel.party.example",
            "https://other.ciel.party",
        )
        val configs = urls.map { SourceConfig(kind = SourceKind.ADDON, baseUrl = it) }
        assertEquals(
            urls.takeLast(2),
            SourceRegistry.sourcesForInit(configs, false).filter { it.kind == SourceKind.ADDON }.map { it.baseUrl },
        )
        assertEquals(
            SourceRegistry.DEFAULT_ADDONS,
            SourceRegistry.sourcesForInit(configs, false, seedDefaultAddons = true)
                .filter { it.kind == SourceKind.ADDON }.map { it.baseUrl }.filter { it in SourceRegistry.DEFAULT_ADDONS },
        )
    }
}
