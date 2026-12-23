// SPDX-License-Identifier: GPL-3.0-or-later
package app.ciel.haze.ui.player

/** About what fits the player's title before it would have to scroll. */
private const val LONG_NAME = 22

/**
 * Splits the bracketed ending off a long name, so it can sit small under the name instead
 * of the whole line scrolling past: "Lean (Theme Song)" gives "Lean" and "Theme Song".
 */
internal fun shortName(name: String): Pair<String, String?> {
    val full = name.trim()
    if (full.length <= LONG_NAME || full.last() !in ")]") return full to null
    var depth = 0
    for (at in full.indices.reversed()) {
        when (full[at]) {
            ')', ']' -> depth++
            '(', '[' -> if (--depth == 0) {
                val head = full.substring(0, at).trim()
                if (head.isEmpty()) break
                return head to full.substring(at + 1, full.length - 1).trim()
            }
        }
    }
    return full to null
}
