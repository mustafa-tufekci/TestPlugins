package com.panates

import android.util.Log
import com.lagradost.cloudstream3.SubtitleFile
import com.lagradost.cloudstream3.app
import com.lagradost.cloudstream3.newSubtitleFile
import com.lagradost.cloudstream3.utils.ExtractorApi
import com.lagradost.cloudstream3.utils.ExtractorLink
import com.lagradost.cloudstream3.utils.ExtractorLinkType
import com.lagradost.cloudstream3.utils.Qualities
import com.lagradost.cloudstream3.utils.newExtractorLink
import org.json.JSONObject
import java.security.MessageDigest

/**
 * DiziPal's "np" player (sn./four.dplayerXX.site/iframe.php?v=…).
 *
 * The page embeds `window.NP_CONFIG` with HLS `master` URLs and a proof-of-work
 * `gate` ({n, b}). The bundled np.js appends `&p=<nonce>` to every master and
 * subtitle URL, where the nonce satisfies
 * `sha256(<template>)[6] & mask == 0` — the template and counter radix are
 * emitted inline in `window.NP_GATE`, and differ per host
 * (`n|c|nonce` base36 on sn.*, `c n . counter` decimal on four.*), so both are
 * parsed from the page instead of being hard-coded.
 *
 * Without the gate (or without a Referer of the player host) the CDN answers 404.
 */
open class DpNpPlayer : ExtractorApi() {
    override val name = "DiziPal Player"
    override val mainUrl = "https://sn.dplayer82.site"
    override val requiresReferer = true

    override suspend fun getUrl(
        url: String,
        referer: String?,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ) {
        val origin = Regex("""^(https?://[^/]+)""").find(url)?.groupValues?.get(1) ?: return
        val pageReferer = referer ?: "$origin/"

        val html = runCatching { app.get(url, referer = pageReferer).text }.getOrNull() ?: return
        val config = extractConfig(html) ?: return

        val nonce = runCatching { solveGate(html, config.optJSONObject("gate")?.optString("n").orEmpty()) }
            .getOrNull()
        Log.d("DiziPal", "NP gate nonce » $nonce")

        val sources = config.optJSONArray("sources") ?: return
        for (i in 0 until sources.length()) {
            val src = sources.optJSONObject(i) ?: continue
            val master = src.optString("master").takeIf { it.isNotBlank() } ?: continue
            val playUrl = if (nonce.isNullOrBlank()) master else gateUrl(master, nonce)
            callback(
                newExtractorLink(
                    source = this.name,
                    name = src.optString("title").ifBlank { this.name },
                    url = playUrl,
                    type = ExtractorLinkType.M3U8
                ) {
                    this.referer = "$origin/"
                    this.quality = Qualities.Unknown.value
                }
            )
        }

        val subs = config.optJSONArray("subtitles") ?: return
        for (i in 0 until subs.length()) {
            val sub = subs.optJSONObject(i) ?: continue
            val subUrl = sub.optString("url").takeIf { it.isNotBlank() } ?: continue
            val label = sub.optString("label").ifBlank { sub.optString("name").ifBlank { "Türkçe" } }
            subtitleCallback(newSubtitleFile(label, if (nonce.isNullOrBlank()) subUrl else gateUrl(subUrl, nonce)))
        }
    }

    private fun gateUrl(base: String, nonce: String): String =
        if (base.contains("?")) "$base&p=$nonce" else "$base?p=$nonce"

    /** `window.NP_CONFIG = {…};` — brace-matched so nested objects survive. */
    private fun extractConfig(html: String): JSONObject? {
        val start = html.indexOf("NP_CONFIG")
        if (start < 0) return null
        val open = html.indexOf('{', start)
        if (open < 0) return null
        var depth = 0
        var inString = false
        var escaped = false
        for (i in open until html.length) {
            val ch = html[i]
            if (inString) {
                when {
                    escaped -> escaped = false
                    ch == '\\' -> escaped = true
                    ch == '"' -> inString = false
                }
                continue
            }
            when (ch) {
                '"' -> inString = true
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) return runCatching { JSONObject(html.substring(open, i + 1)) }.getOrNull()
                }
            }
        }
        return null
    }

    /**
     * Reproduces `window.NP_GATE(gate.n, sha256)`:
     * extracts the char constant, the counter radix and the concatenation
     * template from the inline function, then brute-forces the counter.
     */
    private fun solveGate(html: String, gate: String): String? {
        if (gate.isBlank()) return null
        val fn = Regex("""NP_GATE\s*=\s*function\s*\((\w+)\s*,\s*(\w+)\)\s*\{(.*?)\};""", RegexOption.DOT_MATCHES_ALL)
            .find(html) ?: return null
        val gateParam = fn.groupValues[1]
        val body = fn.groupValues[3]

        val constVar = Regex("""var\s+(\w+)\s*=\s*String\.fromCharCode\(([0-9,\s]+)\)""").find(body)
            ?: return null
        val constName = constVar.groupValues[1]
        val constValue = runCatching {
            constVar.groupValues[2].split(',').map { it.trim().toInt().toChar() }.joinToString("")
        }.getOrNull() ?: return null

        val counter = Regex("""var\s+(\w+)\s*=\s*\w+\.toString\((\d+)\)""").find(body)
            ?: return null
        val counterName = counter.groupValues[1]
        val radix = counter.groupValues[2].toIntOrNull() ?: return null

        val check = Regex("""\(\s*\w+\(([^)]*)\)\s*\[\s*(\d+)\s*\]\s*(?:&\s*(\d+)|>>>\s*(\d+))\s*\)\s*===?\s*0""").find(body)
            ?: return null
        val template = check.groupValues[1]
        val wordIdx = check.groupValues[2].toIntOrNull()?.takeIf { it in 0..7 } ?: 6
        val mask = check.groupValues[3].toLongOrNull()
        val shift = check.groupValues[4].toIntOrNull()

        val parts = template.split('+').map { it.trim() }
        var counterValue = ""
        for (i in 0 until 1_000_000) {
            counterValue = encodeBase(i, radix)
            val candidate = parts.joinToString("") { part ->
                when {
                    part.startsWith("'") || part.startsWith("\"") -> part.trim('\'', '"')
                    part == counterName -> counterValue
                    part == constName -> constValue
                    part == gateParam -> gate
                    else -> ""
                }
            }
            if (gateHolds(candidate, mask, shift, wordIdx)) return counterValue
        }
        return null
    }

    /** sha256 as 8 big-endian words; the player checks word [wordIdx] via & mask or >>> shift. */
    private fun gateHolds(input: String, mask: Long?, shift: Int?, wordIdx: Int): Boolean {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        val o = wordIdx * 4
        var word = 0L
        for (i in o until o + 4) word = (word shl 8) or (digest[i].toLong() and 0xFF)
        return if (shift != null) (word ushr shift) == 0L
               else (word and (mask ?: 4095L)) == 0L
    }

    private fun encodeBase(value: Int, radix: Int): String {
        if (value == 0) return "0"
        val digits = "0123456789abcdefghijklmnopqrstuvwxyz"
        var v = value
        val out = StringBuilder()
        while (v > 0) {
            out.append(digits[v % radix])
            v /= radix
        }
        return out.reverse().toString()
    }
}
