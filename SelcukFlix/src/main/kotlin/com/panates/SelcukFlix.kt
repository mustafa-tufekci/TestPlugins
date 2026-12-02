package com.panates

import android.util.Log
import com.fasterxml.jackson.databind.JsonNode
import com.fasterxml.jackson.databind.ObjectMapper
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.LoadResponse.Companion.addActors
import com.lagradost.cloudstream3.LoadResponse.Companion.addTrailer
import com.lagradost.cloudstream3.fixUrl
import com.lagradost.cloudstream3.fixUrlNull
import com.lagradost.cloudstream3.network.CloudflareKiller
import com.lagradost.cloudstream3.utils.*
import okhttp3.Interceptor
import okhttp3.Response
import org.jsoup.Jsoup
import org.jsoup.nodes.Element
import java.util.Calendar
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * selcukflix.app (Aralık 2026 — Next.js App Router / Turbopack yeniden yazımı):
 *  - Liste/arama: SSR sayfaları (a.tc/a.sr kartları, DiziPal ile aynı tema ailesi)
 *  - /arama-yap?s=<q> (eski /ara?q= ve /api/bg/ uçları 404 oluyor)
 *  - Detay: RSC flight payload'ında mj* meta alanları + "player":{enc,k} AES-256-CBC
 *  - Oynatma: enc/k PBKDF2(999)+AES-CBC çözümü -> iframe -> ContentX/NP_CONFIG + gate
 */
class SelcukFlix : MainAPI() {
    override var mainUrl              = "https://selcukflix.app"
    override var name                 = "SelcukFlix"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val hasChromecastSupport = true
    override val hasDownloadSupport   = true
    override val supportedTypes       = setOf(TvType.Movie, TvType.TvSeries)

    override val mainPage = mainPageOf(
        "${mainUrl}/" to "Yeni Eklenen Filmler",
        "${mainUrl}/dizi" to "Yeni Eklenen Diziler",
        "${mainUrl}/film-izle" to "Filmler",
        "${mainUrl}/dizi-izle" to "Diziler",
        "${mainUrl}/kesfet" to "Keşfet",
    )

    private fun Element.cardFromAnchor(): SearchResponse? {
        val href = attr("href").trim()
        val isMovie = href.startsWith("/movies/") || href.startsWith("/film/")
        if (!isMovie && !href.startsWith("/series/") && !href.startsWith("/dizi/")) return null
        val fullUrl = fixUrl(href)
        val aria = attr("aria-label")
        val label = selectFirst("span.tt")?.text()?.trim()
        val title = label?.takeIf { it.isNotBlank() }
            ?: aria.substringBefore(",").trim().takeIf { it.isNotBlank() }
            ?: text().trim().takeIf { it.isNotBlank() }
            ?: return null
        val poster = SlcResim.kart(this)
        val year = Regex("\\b(19|20)\\d{2}\\b").find(aria)?.groupValues?.get(0)?.toIntOrNull()
            ?: Regex("\\b(19|20)\\d{2}\\b").find(text())?.groupValues?.get(0)?.toIntOrNull()

        return if (isMovie) {
            newMovieSearchResponse(title, fullUrl, TvType.Movie) {
                this.posterUrl = poster
                this.year = year
            }
        } else {
            newTvSeriesSearchResponse(title, fullUrl, TvType.TvSeries) {
                this.posterUrl = poster
                this.year = year
            }
        }
    }

    private fun Element.episodeCard(): SearchResponse? {
        val href = attr("href").trim()
        val m = Regex("^/bolum/(.+?)-(\\d+)x(\\d+)$").find(href) ?: return null
        val slug = m.groupValues[1]
        val aria = attr("aria-label").trim()
        val parcalar = aria.split(",").map { it.trim() }.filter { it.isNotBlank() }
        val seriesName = parcalar.firstOrNull { !it.startsWith("Son:") && !it.contains("Sezon") }
            ?: slug.replace('-', ' ')
        val bolumEtiketi = Regex("\\d+\\.\\s*Sezon\\s*\\d+\\.\\s*Bölüm").find(aria)?.value
            ?: "${m.groupValues[2]}. Sezon ${m.groupValues[3]}. Bölüm"
        val poster = SlcResim.kart(this)
        return newTvSeriesSearchResponse("$seriesName - $bolumEtiketi", "$mainUrl/series/$slug", TvType.TvSeries) {
            this.posterUrl = poster
        }
    }

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        if (page > 1) return newHomePageResponse(request.name, emptyList())
        val doc = app.get(request.data).document
        val items = LinkedHashMap<String, SearchResponse>()
        doc.select("a.tc[href], a[href^=/series/], a[href^=/movies/], a[href^=/dizi/], a[href^=/film/]").forEach { card ->
            card.cardFromAnchor()?.let { items.putIfAbsent(it.url, it) }
        }
        doc.select("a.sr[href^=/bolum/], a.ecl[href^=/bolum/], a.mwr[href^=/bolum/]").forEach { card ->
            card.episodeCard()?.let { items.putIfAbsent(it.url, it) }
        }
        return newHomePageResponse(request.name, items.values.toList())
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    override suspend fun search(query: String): List<SearchResponse> {
        val doc = app.get("$mainUrl/arama-yap", params = mapOf("s" to query)).document
        val out = LinkedHashMap<String, SearchResponse>()
        doc.select("a.tc[href], a[href^=/series/], a[href^=/movies/], a[href^=/dizi/], a[href^=/film/]").forEach { card ->
            card.cardFromAnchor()?.let { out.putIfAbsent(it.url, it) }
        }
        return out.values.toList()
    }

    private fun unescape(html: String): String =
        html.replace("\\\"", "\"").replace("\\\\/", "/")

    private fun firstGroup(text: String, pattern: String): String? =
        Regex(pattern, RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)?.trim()

    private fun groupBlock(text: String, pattern: String): List<String> {
        val block = Regex(pattern, RegexOption.DOT_MATCHES_ALL).find(text)?.groupValues?.get(1)
            ?: return emptyList()
        return listOf(block)
    }

    private fun jsonBlock(s: String, from: Int): String? {
        var i = from
        while (i < s.length && s[i] != '{' && s[i] != '[') {
            if (!s[i].isWhitespace()) return null
            i++
        }
        if (i >= s.length) return null
        val opener = s[i]
        val closer = if (opener == '{') '}' else ']'
        var depth = 0
        while (i < s.length) {
            when (val c = s[i]) {
                '"' -> { i = skipString(s, i + 1); continue }
                opener -> depth++
                closer -> {
                    depth--
                    if (depth == 0) return s.substring(from, i + 1)
                }
            }
            i++
        }
        return null
    }

    private fun skipString(s: String, from: Int): Int {
        var i = from
        while (i < s.length) {
            when (s[i]) {
                '\\' -> i++
                '"' -> return i + 1
            }
            i++
        }
        return i
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    private fun pbkdf2Sha512(password: ByteArray, salt: ByteArray, iterations: Int, dkLen: Int): ByteArray {
        val mac = javax.crypto.Mac.getInstance("HmacSHA512")
        mac.init(javax.crypto.spec.SecretKeySpec(password, "HmacSHA512"))
        val out = ByteArray(dkLen)
        var offset = 0
        var blockIndex = 1
        while (offset < dkLen) {
            mac.update(salt)
            mac.update(
                byteArrayOf(
                    (blockIndex ushr 24).toByte(),
                    (blockIndex ushr 16).toByte(),
                    (blockIndex ushr 8).toByte(),
                    blockIndex.toByte()
                )
            )
            var u = mac.doFinal()
            val t = u.copyOf()
            repeat(iterations - 1) {
                u = mac.doFinal(u)
                for (i in t.indices) t[i] = (t[i].toInt() xor u[i].toInt()).toByte()
            }
            val len = minOf(t.size, dkLen - offset)
            System.arraycopy(t, 0, out, offset, len)
            offset += len
            blockIndex++
        }
        return out
    }

    /** "player":{ içindeki "enc" {ciphertext,iv,salt} + "k" parolasıyla oynatıcı adresini çözer. */
    private fun decryptPlayer(raw: String): String? {
        val playerPos = raw.indexOf("\"player\":{").takeIf { it >= 0 } ?: return null
        val encPos = raw.indexOf("\"enc\":", playerPos).takeIf { it >= 0 } ?: return null
        val encObj = jsonBlock(raw, encPos + "\"enc\":".length) ?: return null

        Regex("\"k\":\"([^\"]+)\"").find(raw, encPos)?.groupValues?.get(1)?.let { parola ->
            runCatching {
                val ciphertext = Regex("\"ciphertext\":\"([^\"]+)\"").find(encObj)?.groupValues?.get(1) ?: return@runCatching null
                val iv = Regex("\"iv\":\"([^\"]+)\"").find(encObj)?.groupValues?.get(1) ?: return@runCatching null
                val salt = Regex("\"salt\":\"([^\"]+)\"").find(encObj)?.groupValues?.get(1) ?: return@runCatching null
                val key = pbkdf2Sha512(parola.toByteArray(Charsets.UTF_8), hexToBytes(salt), 999, 32)
                val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(hexToBytes(iv)))
                String(cipher.doFinal(android.util.Base64.decode(ciphertext, android.util.Base64.NO_WRAP)), Charsets.UTF_8).trim()
            }.getOrNull()?.let { return it }
        }
        return null
    }

    private fun normalizePlayer(url: String): String {
        val out = url.trim()
        return when {
            out.startsWith("http://") || out.startsWith("https://") -> out
            out.startsWith("//") -> "https:$out"
            out.isBlank() -> out
            else -> "https://$out"
        }
    }

    override suspend fun load(url: String): LoadResponse? {
        val html = unescape(app.get(url).text)
        val isMovie = url.contains("/movies/") || url.contains("/film/")

        val title = firstGroup(html, "\"mjTitle\":\"([^\"]+)\"")
            ?: app.get(url).document.selectFirst("h1")?.text()?.trim() ?: return null
        val poster = firstGroup(html, "\"mjPoster\":\"([^\"]+)\"")?.let { fixUrlNull(it) }
        val year = firstGroup(html, "\"mjYear\":\"((?:19|20)\\d{2})")?.toIntOrNull()
        val plot = firstGroup(html, "\"mjOverview\":\"(.*?)\",\"")
        val imdb = firstGroup(html, "\"mjImdb\":\"([0-9.]+)")
        val trailerId = firstGroup(html, "\"trailerRaw\":\"([^\"]+)\"")
        val tags = groupBlock(html, "\"mjGenres\":\\[(.*?)\\]")
            .mapNotNull { Regex("\"label\":\"([^\"]+)\"").find(it)?.groupValues?.get(1) }
        val cast = groupBlock(html, "\"mjCast\":\\[(.*?)\\]")
            .mapNotNull { Regex("\"label\":\"([^\"]+)\"").find(it)?.groupValues?.get(1) }

        if (isMovie) {
            val response = newMovieLoadResponse(title, url, TvType.Movie, url) {
                this.posterUrl = poster
                this.plot = plot
                this.year = year
                this.tags = tags
                this.score = Score.from10(imdb)
            }
            if (cast.isNotEmpty()) response.addActors(cast)
            if (!trailerId.isNullOrBlank()) {
                runCatching { response.addTrailer("https://www.youtube.com/watch?v=$trailerId") }
            }
            return response
        }

        val episodes = ArrayList<Episode>()
        Regex(
            "\"no\":(\\d+),\"label\":\"[^\"]*\",\"href\":\"[^\"]*\",\"episodes\":\\[([^\\]]*)\\]"
        ).findAll(html).forEach { season ->
            val seasonNo = season.groupValues[1].toIntOrNull() ?: return@forEach
            Regex("\"n\":(\\d+),\"title\":\"([^\"]*)\",\"date\":\"[^\"]*\",\"href\":\"([^\"]*)\"")
                .findAll(season.groupValues[2]).forEach { ep ->
                    val epNo = ep.groupValues[1].toIntOrNull() ?: return@forEach
                    val epName = ep.groupValues[2].ifBlank { null }
                    val epHref = ep.groupValues[3].ifBlank { return@forEach }
                    episodes.add(newEpisode("$mainUrl$epHref") {
                        this.name = epName
                        this.season = seasonNo
                        this.episode = epNo
                        this.posterUrl = poster
                    })
                }
        }

        // Yedek: sezon/bolum linklerini doğrudan sayfadan topla
        if (episodes.isEmpty()) {
            val govde = html.replace("\\\"", "\"")
            Regex("""href=["'](/[^"']*(?:-sezon-|sezon-\d+/bolum-|/bolum/)[^"']*)["']""")
                .findAll(govde).map { it.groupValues[1] }.distinct().forEach { h ->
                    val s = Regex("""(?:-sezon-|sezon-)(\d+)""").find(h)?.groupValues?.get(1)?.toIntOrNull() ?: 1
                    val e = Regex("""(?:-bolum-|bolum-)(\d+)""").find(h)?.groupValues?.get(1)?.toIntOrNull() ?: return@forEach
                    episodes.add(newEpisode("$mainUrl$h") {
                        this.name = "$e. Bölüm"
                        this.season = s
                        this.episode = e
                        this.posterUrl = poster
                    })
                }
        }
        if (episodes.isEmpty()) return null

        val response = newTvSeriesLoadResponse(title, url, TvType.TvSeries, episodes.distinctBy { it.data }) {
            this.posterUrl = poster
            this.plot = plot
            this.year = year
            this.tags = tags
            this.score = Score.from10(imdb)
        }
        if (cast.isNotEmpty()) response.addActors(cast)
        if (!trailerId.isNullOrBlank()) {
            runCatching { response.addTrailer("https://www.youtube.com/watch?v=$trailerId") }
        }
        return response
    }

    override suspend fun loadLinks(
        data: String,
        isCasting: Boolean,
        subtitleCallback: (SubtitleFile) -> Unit,
        callback: (ExtractorLink) -> Unit
    ): Boolean {
        val firstRaw = unescape(app.get(data).text)
        val sources = parseSources(firstRaw)
        val pages = LinkedHashMap<String, String>()
        pages[data] = firstRaw
        sources.forEach { source ->
            val full = if (source.href.startsWith("http")) source.href else "$mainUrl${source.href}"
            if (!pages.containsKey(full)) {
                pages[full] = runCatching { unescape(app.get(full).text) }.getOrNull() ?: return@forEach
            }
        }

        var found = false
        val seen = HashSet<String>()
        pages.forEach { (pageUrl, raw) ->
            val label = sources.firstOrNull {
                val full = if (it.href.startsWith("http")) it.href else "$mainUrl${it.href}"
                full == pageUrl
            }?.label ?: "SelcukFlix"
            val playerUrl = decryptPlayer(raw) ?: return@forEach
            val normalized = normalizePlayer(playerUrl)
            if (!seen.add(normalized)) return@forEach

            // sn.dplayerXX.site iframe'leri sn.hotlinger.com'a yazılır (aynı ContentX player)
            val rewritten = normalized
                .replace("sn.dplayer74.site", "sn.hotlinger.com")
                .replace("sn.dplayer82.site", "sn.hotlinger.com")
                .replace("sn.dplayer.site", "sn.hotlinger.com")

            val iframe = runCatching { app.get(rewritten, referer = "$mainUrl/").text }.getOrNull()
                ?: return@forEach
            if (iframe.contains("NP_CONFIG")) {
                runCatching {
                    SlcContentX().getUrl(rewritten, "$mainUrl/", subtitleCallback) { link ->
                        callback(renameLink(link, label))
                    }
                }.onSuccess { found = true }
                return@forEach
            }
            val token = Regex("openPlayer\\('([^']+)'").find(iframe)?.groupValues?.get(1)
            if (token == null) {
                runCatching { loadExtractor(rewritten, "$mainUrl/", subtitleCallback, callback) }
                    .onSuccess { if (it) found = true }
                return@forEach
            }
            val host = rewritten.substringAfter("://").substringBefore("/")
            val source2 = "https://$host/source2.php?v=$token"
            runCatching {
                var emitted = false
                SlcContentX().getUrl(source2, "$mainUrl/", subtitleCallback) { link ->
                    emitted = true
                    callback(renameLink(link, label))
                }
                if (emitted) found = true
            }
        }
        return found
    }

    private fun renameLink(link: ExtractorLink, newName: String): ExtractorLink = ExtractorLink(
        source = newName,
        name = newName,
        url = link.url,
        referer = link.referer,
        quality = link.quality,
        headers = link.headers,
        extractorData = link.extractorData,
        type = link.type
    )

    private data class Source(val label: String, val href: String)

    private fun parseSources(raw: String): List<Source> {
        val playerPos = raw.indexOf("\"player\":{").takeIf { it >= 0 } ?: return emptyList()
        val arrPos = raw.indexOf("\"sources\":", playerPos)
        if (arrPos < 0) return emptyList()
        val arr = jsonBlock(raw, arrPos + "\"sources\":".length) ?: return emptyList()
        return Regex("\\{[^{}]*\\}").findAll(arr).mapNotNull { m ->
            val href = Regex("\"href\":\"([^\"]+)\"").find(m.value)?.groupValues?.get(1) ?: return@mapNotNull null
            val label = Regex("\"label\":\"([^\"]+)\"").find(m.value)?.groupValues?.get(1) ?: return@mapNotNull null
            Source(label, href)
        }.toList()
    }
}
