package app.ciel.haze

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class NativeKeepRulesTest {

    // Native code finds these classes by name. The release shrinker cannot see that, and deletes
    // what looks unused: a missing constructor then ends the app from inside the native library.
    @Test
    fun everyClassNativeCodeLooksUpHasAKeepRule() {
        val lookups = listOf(File("src/main/cpp"), File("../../shared/native"))
            .flatMap { dir -> dir.walk().filter { it.extension in setOf("c", "cc", "cpp") }.toList() }
            .flatMap { file -> FIND_CLASS.findAll(file.readText()).map { it.groupValues[1].replace('/', '.') }.toList() }
            .filterNot { it.startsWith("java.") }
            .toSet()
        val rules = File("proguard-rules.pro").readText()

        assertTrue("found no lookups, so this checks nothing", lookups.isNotEmpty())
        val unkept = lookups.filterNot { Regex("""(?m)^-keep[\w,]* class ${Regex.escape(it)} \{""").containsMatchIn(rules) }
        assertTrue("no keep rule for $unkept", unkept.isEmpty())
    }

    private companion object {
        val FIND_CLASS = Regex("""FindClass\(\s*"([^"]+)"""")
    }
}
