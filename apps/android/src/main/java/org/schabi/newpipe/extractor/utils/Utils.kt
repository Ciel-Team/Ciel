/*
 * Ported to Kotlin from NewPipeExtractor v0.26.3 (GPL-3.0-or-later), changed only in
 * encodeUrlUtf8 and decodeUrlUtf8 so they work on Android API 26.
 * apps/android/build.gradle.kts strips the library's own Utils.class so this one replaces it.
 *
 * Upstream:
 * https://github.com/TeamNewPipe/NewPipeExtractor/blob/v0.26.3/extractor/src/main/java/org/schabi/newpipe/extractor/utils/Utils.java
 */
package org.schabi.newpipe.extractor.utils

import org.schabi.newpipe.extractor.exceptions.ParsingException
import java.net.MalformedURLException
import java.net.URL
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale
import java.util.regex.Pattern

object Utils {
    const val HTTP = "http://"
    const val HTTPS = "https://"
    private val M_PATTERN = Pattern.compile("(https?)?://m\\.")
    private val WWW_PATTERN = Pattern.compile("(https?)?://www\\.")

    @JvmStatic
    fun encodeUrlUtf8(string: String?): String = URLEncoder.encode(string, Charsets.UTF_8.name())

    @JvmStatic
    fun decodeUrlUtf8(url: String?): String = URLDecoder.decode(url, Charsets.UTF_8.name())

    @JvmStatic
    fun removeNonDigitCharacters(toRemove: String): String = toRemove.replace(Regex("\\D+"), "")

    @JvmStatic
    @Throws(NumberFormatException::class, ParsingException::class)
    fun mixedNumberWordToLong(numberWord: String?): Long {
        val multiplier = try {
            Parser.matchGroup("[\\d]+([\\.,][\\d]+)?([KMBkmb])+", numberWord, 2)
        } catch (ignored: ParsingException) {
            ""
        }
        val count = Parser.matchGroup1("([\\d]+([\\.,][\\d]+)?)", numberWord).replace(",", ".").toDouble()
        return when (multiplier.uppercase(Locale.getDefault())) {
            "K" -> (count * 1e3).toLong()
            "M" -> (count * 1e6).toLong()
            "B" -> (count * 1e9).toLong()
            else -> count.toLong()
        }
    }

    @JvmStatic
    @Throws(ParsingException::class)
    fun checkUrl(pattern: String, url: String?) = checkUrl(Pattern.compile(pattern), url)

    @JvmStatic
    @Throws(ParsingException::class)
    fun checkUrl(pattern: Pattern, url: String?) {
        if (url.isNullOrEmpty()) throw IllegalArgumentException("Url can't be null or empty")
        if (!Parser.isMatch(pattern, url.lowercase(Locale.getDefault()))) throw ParsingException("Url doesn't match the pattern")
    }

    @JvmStatic
    fun replaceHttpWithHttps(url: String?): String? {
        if (url == null) return null
        return if (url.startsWith(HTTP)) HTTPS + url.substring(HTTP.length) else url
    }

    @JvmStatic
    fun getQueryValue(url: URL, parameterName: String?): String? {
        val urlQuery = url.query ?: return null
        for (param in urlQuery.split("&")) {
            val params = param.split("=", limit = 2)
            if (decodeUrlUtf8(params[0]) == parameterName) return decodeUrlUtf8(params[1])
        }
        return null
    }

    @JvmStatic
    @Throws(MalformedURLException::class)
    fun stringToURL(url: String?): URL = try {
        URL(url)
    } catch (e: MalformedURLException) {
        if (e.message == "no protocol: $url") URL(HTTPS + url) else throw e
    }

    @JvmStatic
    fun isHTTP(url: URL): Boolean {
        val protocol = url.protocol
        if (protocol != "http" && protocol != "https") return false
        return url.port == -1 || url.port == url.defaultPort
    }

    @JvmStatic
    fun removeMAndWWWFromUrl(url: String): String = when {
        M_PATTERN.matcher(url).find() -> url.replace("m.", "")
        WWW_PATTERN.matcher(url).find() -> url.replace("www.", "")
        else -> url
    }

    @JvmStatic
    fun removeUTF8BOM(s: String): String = s.removePrefix("\uFEFF").removeSuffix("\uFEFF")

    @JvmStatic
    @Throws(ParsingException::class)
    fun getBaseUrl(url: String?): String = try {
        val uri = stringToURL(url)
        uri.protocol + "://" + uri.authority
    } catch (e: MalformedURLException) {
        val message = e.message.orEmpty()
        if (message.startsWith("unknown protocol: ")) message.substring("unknown protocol: ".length)
        else throw ParsingException("Malformed url: $url", e)
    }

    @JvmStatic
    fun followGoogleRedirectIfNeeded(url: String?): String? {
        try {
            val decoded = stringToURL(url)
            if (decoded.host.contains("google") && decoded.path == "/url") {
                return decodeUrlUtf8(Parser.matchGroup1("&url=([^&]+)(?:&|$)", url))
            }
        } catch (ignored: Exception) {
        }
        return url
    }

    @JvmStatic
    fun isNullOrEmpty(str: String?): Boolean = str.isNullOrEmpty()

    @JvmStatic
    fun isNullOrEmpty(collection: Collection<*>?): Boolean = collection.isNullOrEmpty()

    @JvmStatic
    fun <K, V> isNullOrEmpty(map: Map<K, V>?): Boolean = map.isNullOrEmpty()

    @JvmStatic
    fun isBlank(string: String?): Boolean = string == null || string.codePoints().allMatch(Character::isWhitespace)

    @JvmStatic
    fun join(delimiter: String?, mapJoin: String?, elements: Map<out CharSequence, CharSequence>): String =
        elements.entries.joinToString(delimiter.toString()) { it.key.toString() + mapJoin + it.value }

    @JvmStatic
    fun nonEmptyAndNullJoin(delimiter: CharSequence, vararg elements: String?): String =
        elements.filter { !it.isNullOrEmpty() && it != "null" }.joinToString(delimiter)

    @JvmStatic
    @Throws(Parser.RegexException::class)
    fun getStringResultFromRegexArray(input: String, regexes: Array<String?>): String =
        getStringResultFromRegexArray(input, regexes, 0)

    @JvmStatic
    @Throws(Parser.RegexException::class)
    fun getStringResultFromRegexArray(input: String, regexes: Array<Pattern>): String =
        getStringResultFromRegexArray(input, regexes, 0)

    @JvmStatic
    @Throws(Parser.RegexException::class)
    fun getStringResultFromRegexArray(input: String, regexes: Array<String?>, group: Int): String =
        getStringResultFromRegexArray(input, regexes.filterNotNull().map(Pattern::compile).toTypedArray(), group)

    @JvmStatic
    @Throws(Parser.RegexException::class)
    fun getStringResultFromRegexArray(input: String, regexes: Array<Pattern>, group: Int): String {
        for (regex in regexes) {
            try {
                Parser.matchGroup(regex, input, group)?.let { return it }
            } catch (ignored: Parser.RegexException) {
            }
        }
        throw Parser.RegexException("No regex matched the input on group $group")
    }
}
