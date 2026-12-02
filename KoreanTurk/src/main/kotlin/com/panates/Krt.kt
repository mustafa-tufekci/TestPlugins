package com.panates

import android.util.Log
import org.json.JSONObject
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import com.lagradost.cloudstream3.*
import com.lagradost.cloudstream3.utils.*
import com.lagradost.cloudstream3.extractors.Vidmoly

/**
 * koreanturk.tv (2026 Kasım sonu tema yenilendi):
 * - Liste: a.card (poster + başlık + puan), bölüm kartları a[href*=/bolum/]
 * - Dizi: /dizi/<ad>/, bölüm: /bolum/<ad>-<n>-bolum/, film: /<ad>/ (veya /film/ ile)
 * - Oynatma: bölüm sayfasındaki [data-src] JSON dizisi:
 *   [{"u":"https://player.hintdizi.com/player/player.html?video=%2Fstorage%2F...m3u8","t":"embed"}]
 *   m3u8 doğrudan player.hintdizi.com kökünden; Referer = player.hintdizi.com/ (yoksa 403).
 */
class Krt : MainAPI() {
    override var mainUrl              = "https://koreanturk.tv"
    override var name                 = "KoreanTurk"
    override val hasMainPage          = true
    override var lang                 = "tr"
    override val hasQuickSearch       = false
    override val supportedTypes       = setOf(TvType.AsianDrama, TvType.Movie)

    private val tarayici = mapOf(
        "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Safari/537.36"
    )

    override val mainPage = mainPageOf(
        "${mainUrl}/"                                          to "Son Eklenen Bölümler",
        "${mainUrl}/dizi-arsivi/"                              to "Diziler",
        "${mainUrl}/film-arsivi/"                              to "Filmler",
        "${mainUrl}/dizi-kategori/aile-dizileri-izle/"         to "Aile",
        "${mainUrl}/dizi-kategori/aksiyon-dizileri-izle/"      to "Aksiyon",
        "${mainUrl}/dizi-kategori/bilim-kurgu-dizileri-izle/"  to "Bilim Kurgu",
        "${mainUrl}/dizi-kategori/bl-dizileri-izle/"           to "BL",
        "${mainUrl}/dizi-kategori/dram-dizileri-izle/"         to "Dram",
        "${mainUrl}/dizi-kategori/fantastik-dizileri-izle/"    to "Fantastik",
        "${mainUrl}/dizi-kategori/genclik-dizileri-izle/"      to "Gençlik",
        "${mainUrl}/dizi-kategori/gerilim-dizileri-izle/"      to "Gerilim",
        "${mainUrl}/dizi-kategori/gizem-dizileri-izle/"        to "Gizem",
        "${mainUrl}/dizi-kategori/hukuk-dizileri-izle/"        to "Hukuk",
        "${mainUrl}/dizi-kategori/is-dizileri-izle/"           to "İş",
        "${mainUrl}/dizi-kategori/komedi-dizileri-izle/"       to "Komedi",
        "${mainUrl}/dizi-kategori/korku-dizileri-izle/"        to "Korku",
        "${mainUrl}/dizi-kategori/macera-dizileri-izle/"       to "Macera",
        "${mainUrl}/dizi-kategori/muzikal-dizileri-izle/"      to "Müzikal",
        "${mainUrl}/dizi-kategori/okul-dizileri-izle/"         to "Okul",
        "${mainUrl}/dizi-kategori/psikolojik-dizileri-izle/"   to "Psikolojik",
        "${mainUrl}/dizi-kategori/romantik-dizileri-izle/"     to "Romantik",
        "${mainUrl}/dizi-kategori/savas-dizileri-izle/"        to "Savaş",
        "${mainUrl}/dizi-kategori/suc-dizileri-izle/"          to "Suç",
        "${mainUrl}/dizi-kategori/tarih-dizileri-izle/"        to "Tarih",
        "${mainUrl}/dizi-kategori/tip-dizileri-izle/"          to "Tıp",
    )

    private fun sayfaAdresi(data: String, page: Int): String =
        if (page <= 1) data else "${data.trimEnd('/')}/page/$page/"

    override suspend fun getMainPage(page: Int, request: MainPageRequest): HomePageResponse {
        val document = app.get(sayfaAdresi(request.data, page), headers = tarayici).document
        val sonBolumler = request.data.trimEnd('/') == mainUrl

        val home = if (sonBolumler) {
            document.select("a[href*='/bolum/']").mapNotNull { it.bolumSonucu() }
        } else {
            document.select("a.card[href*='/dizi/'], a.card[href*='/film/'], div.card a[href*='/dizi/'], div.card a[href*='/film/']")
                .mapNotNull { it.toSearchResult() }
        }.distinctBy { it.url }

        val sonraki = document.select("a[href*=/page/${page + 1}/]").isNotEmpty()
        return newHomePageResponse(request.name, home, hasNext = sonraki && home.isNotEmpty())
    }

    private fun Element.toSearchResult(): SearchResponse? {
        val a = if (this.tagName() == "a") this else this.selectFirst("a[href]") ?: return null
        val href = a.absUrl("href").ifBlank { return null }
        if (!href.contains("/dizi/") && !href.contains("/film/")) return null

        val title = a.selectFirst("h2,h3")?.text()?.trim()?.substringBefore(" izle")?.trim()?.ifBlank { null }
            ?: a.selectFirst("img")?.attr("alt")?.trim()?.replace(Regex("""\s*izle\s*-\s*KoreanTürk"""), "")?.trim()?.ifBlank { null }
            ?: return null
        val posterUrl = fixUrlNull(a.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } })
        val puan = a.selectFirst(".sp-b, .rating")?.text()?.let { Regex("""\d+(?:[.,]\d+)?""").find(it)?.value?.replace(',', '.') }

        return if (href.contains("/dizi/")) {
            newTvSeriesSearchResponse(title, href, TvType.AsianDrama) {
                this.posterUrl = posterUrl
                this.score     = Score.from10(puan)
            }
        } else {
            newMovieSearchResponse(title, href, TvType.Movie) {
                this.posterUrl = posterUrl
                this.score     = Score.from10(puan)
            }
        }
    }

    private fun Element.bolumSonucu(): SearchResponse? {
        val href = this.attr("abs:href").ifBlank { return null }
        val dizi = this.selectFirst(".serietitle, span.serie-title")?.text()?.trim()?.ifBlank { null }
            ?: this.attr("title").substringBefore("-").trim().ifBlank { null } ?: return null
        val bolum = Regex("""-(\d+)-bolum""").find(href)?.groupValues?.get(1)
        val ek = bolum?.let { "$it. Bölüm" } ?: ""
        return newTvSeriesSearchResponse(if (ek.isBlank()) dizi else "$dizi - $ek", href, TvType.AsianDrama) {
            this.posterUrl = fixUrlNull(this@bolumSonucu.selectFirst("img")?.let { it.attr("data-src").ifBlank { it.attr("src") } })
        }
    }

    override suspend fun search(query: String): List<SearchResponse> {
        val document = app.get("${mainUrl}/", params = mapOf("s" to query), headers = tarayici).document
        return document.select("a.card[href*='/dizi/'], a.card[href*='/film/'], div.card a[href*='/dizi/'], div.card a[href*='/film/']")
            .mapNotNull { it.toSearchResult() }.distinctBy { it.url }
    }

    override suspend fun quickSearch(query: String): List<SearchResponse> = search(query)

    private fun Document.ortakBilgi(): Triple<String?, Int?, String?> {
        val puan   = this.selectFirst(".sp-b, .imdb-count")?.text()?.let { Regex("""\d+(?:[.,]\d+)?""").find(it)?.value?.replace(',', '.') }
        val yil    = this.select("a[href*=/yapim/]").map { it.text().trim() }.firstOrNull { it.matches(Regex("""\d{4}""")) }?.toIntOrNull()
        val poster = fixUrlNull(this.selectFirst("meta[property=og:image]")?.attr("content"))
            ?: fixUrlNull(this.selectFirst("img.attachment-am-poster")?.attr("src"))
        return Triple(puan, yil, poster)
    }

    override suspend fun load(url: String): LoadResponse? {
        var document = app.get(url, headers = tarayici).document
        var adres    = url

        // Bölüm sayfasından gelindiyse diziye geç
        if (url.contains("/bolum/")) {
            val dizi = document.select("a[href*=/dizi/]").map { it.attr("abs:href") }.firstOrNull { Regex("""/dizi/[^/]+/?$""").containsMatchIn(it) }
                ?: return null
            adres    = dizi
            document = app.get(dizi, headers = tarayici).document
        }

        val title       = document.selectFirst("h1")?.text()?.trim()?.ifBlank { null } ?: return null
        val description = document.selectFirst("div.description")?.text()?.trim()?.ifBlank { null }
            ?: document.selectFirst("meta[property=og:description]")?.attr("content")?.trim()
        val (puan, yil, poster) = document.ortakBilgi()

        if (!adres.contains("/dizi/")) {
            val tags = document.select("a[href*=/category/]").map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
            return newMovieLoadResponse(title, adres, TvType.Movie, adres) {
                this.posterUrl = poster
                this.year      = yil
                this.plot      = description
                this.tags      = tags
                this.score     = Score.from10(puan)
            }
        }

        val tags = document.select("a[href*=/dizi-kategori/]").map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
        val episodes = document.select("div.sp-ep-list a[href*='/bolum/'], a[href*='/bolum/']").mapNotNull { kutu ->
            val href = kutu.attr("abs:href").ifBlank { return@mapNotNull null }
            val no    = Regex("""-(\d+)-bolum""").find(href)?.groupValues?.get(1)?.toIntOrNull()
            val sezon = kutu.selectFirst(".sp-se, .episodetitle")?.text()?.let { Regex("""(\d+)\.?\s*Sezon""").find(it)?.groupValues?.get(1)?.toIntOrNull() } ?: 1
            newEpisode(href) {
                this.name      = no?.let { "$it. Bölüm" }
                this.season    = sezon
                this.episode   = no
                this.posterUrl = fixUrlNull(kutu.selectFirst("img")?.attr("src"))
            }
        }.distinctBy { it.data }.sortedWith(compareBy({ it.season }, { it.episode }))

        return newTvSeriesLoadResponse(title, adres, TvType.AsianDrama, episodes) {
            this.posterUrl = poster
            this.year      = yil
            this.plot      = description
            this.tags      = tags
            this.score     = Score.from10(puan)
        }
    }

    override suspend fun loadLinks(data: String, isCasting: Boolean, subtitleCallback: (SubtitleFile) -> Unit, callback: (ExtractorLink) -> Unit): Boolean {
        Log.d("KRT", "data » $data")
        val document = app.get(data, headers = tarayici).document

        // Yeni tema: [data-src] JSON dizisi -> [{"u":"https://player.hintdizi.com/player/player.html?video=%2Fstorage%2F...m3u8","t":"embed"}]
        val hamlar = mutableSetOf<String>()
        document.select("[data-src]").forEach { el ->
            val raw = el.attr("data-src").trim()
            if (raw.isBlank() || !raw.startsWith("[")) return@forEach
            try {
                val dizi = org.json.JSONArray(raw)
                for (i in 0 until dizi.length()) {
                    dizi.optJSONObject(i)?.optString("u")?.takeIf { it.isNotBlank() }?.let { hamlar.add(it) }
                }
            } catch (_: Exception) {}
        }

        // Yedek: klasik iframe'ler
        if (hamlar.isEmpty()) {
            document.select("iframe").forEach { f ->
                fixUrlNull(f.attr("src").ifBlank { f.attr("data-src") })?.let { hamlar.add(it) }
            }
        }
        if (hamlar.isEmpty()) return false

        var bulundu = false
        for (ham in hamlar) {
            runCatching {
                // player.hintdizi.com/player/player.html?video=%2Fstorage%2F...m3u8 -> doğrudan m3u8
                val video = Regex("""[?&]video=([^&]+)""").find(ham)?.groupValues?.get(1)?.let { java.net.URLDecoder.decode(it, "UTF-8") }
                if (ham.contains("/player/player.html") && video != null) {
                    val kok = Regex("""^(https?://[^/]+)""").find(ham)?.groupValues?.get(1) ?: return@runCatching
                    val akis = if (video.startsWith("http")) video else kok + "/" + video.trimStart('/')
                    callback.invoke(
                        newExtractorLink(
                            source = this.name,
                            name   = this.name,
                            url    = akis,
                            type   = if (akis.contains(".m3u8")) ExtractorLinkType.M3U8 else ExtractorLinkType.VIDEO
                        ) {
                            this.referer = "$kok/"
                            this.quality = Qualities.Unknown.value
                            this.headers = mapOf("Origin" to kok, "Referer" to "$kok/")
                        }
                    )
                    bulundu = true
                } else if (ham.contains("vidmoly")) {
                    Vidmoly().getUrl(ham, "${mainUrl}/", subtitleCallback, callback)
                    bulundu = true
                } else if (ham.startsWith("http")) {
                    if (loadExtractor(ham, "${mainUrl}/", subtitleCallback, callback)) bulundu = true
                }
            }
        }

        return bulundu
    }
}
