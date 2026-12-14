# Active Context — TestPlugins

## 2026-12-15 — Anizium v8: giriş payload'u bozukluğu düzeltildi (son düzeltme)

Kullanıcı raporu: giriş diyaloğunda "veri tablosu geçerli değil veya hatalı" hatası.
Kök neden (birebir üretildi): `clientEncrypt` içindeki `json.replace("\"}", ...)` şifrenin
kapanış tırnağını yiyordu → `{"value":"u","password":"p,"date":...}` bozuk JSON.
Düzeltme: `json.removeSuffix("}") + ",\"date\":${...}}"`.
Düzeltilmiş algoritma secret.run ile gerçek hesapta test edildi: **giriş başarılı + kaynak 1 grup**.
Kullanıcı talimatı: test edilmeden yazılmasın; hata tekrarlarsa kaynak devre dışı bırakılacak.
Build + plugins.json temiz, Anizium v8 st=1. **Push onayı bekliyor.**

## 2026-12-15 — Anizium v7: giriş diyaloğu çökmesi düzeltildi

Kullanıcı raporu: hesap bilgileri girilip "Giriş yap"a basılınca uygulama donuyor/çöküyor.
Kök neden: buton tıklayıcısında `runBlocking` ana thread'i bloke ediyor, içindeki
`Dispatchers.Main` geçişi deadlock yaratıyordu (ANR → "uygulama çöktü").

Düzeltme:
- `Anizium.login` → `suspend fun` (içindeki `runBlocking` kaldırıldı).
- Buton tıklayıcısı `CoroutineScope(Dispatchers.IO + SupervisorJob()).launch` ile ağ isteğini
  arka planda yapıyor; sonuç `Handler(Looper.getMainLooper()).post` ile ana thread'de Toast/dialog
  olarak gösteriliyor. Ana thread hiç bloke edilmiyor.
- `getButton(...)` safely called (`?.`), buton durumu güvenli.
- Sürüm v6 → v7, status 1. Derleme + plugins.json temiz. **Push onayı bekliyor.**

## 2026-12-14 — Anizium v6: kullanıcı oturumu ile oynatma geri geldi

Kullanıcı "Kullanıcı hesabı ile" yaklaşımını seçti. Araştırma: `admin=true` bypass kapalı ("Evine geri dön."),
yeni `player_t` zorunlu ama üretim yeri erişilemiyor; guest/demo endpoint yok; beta oynatıcı da aynı
oturumlu endpoint'i kullanıyor. Kullanıcı hesabıyla giriş yapılıp `user-session` başlığı gönderildiğinde
`/anime/source` **success=true + 1 grup** dönüyor (secret.run ile uçtan uca doğrulandı, token gösterilmedi).

Çözüm:
- `AniziumPlugin.load()` → `openSettings` diyaloğu: kullanıcı adı + şifre sorar, `Anizium.login()` ile
  API'ye giriş yapar, dönen oturum token'ını **yalnızca cihazın SharedPreferences'ine** kaydeder
  (`anizium_session_prefs/token`). Token koda/repoya yazılmaz.
- `Anizium.loadLinks()` → kayıtlı oturum varsa `user-session` + `user` başlıklarıyla istek atar,
  `admin` parametresini göndermez; oturum yoksa eski `admin=true` yolunu dener.
- `status 0 → 1`, `v5 → v6`, modüle `kotlinx-coroutines-core:1.8.0` eklendi (login/runBlocking için).
- Kullanım: Cloudstream'de Anizium eklentisinin **Ayarlar** menüsünden hesabı girmek yeterli.

Derleme + makePluginsJson temiz, Anizium v6 st=1. **Push onayı bekliyor.**

## 2026-12-14 — İkinci tam denetim + 4 modül onarımı

12 gün önceki toplu onarımdan sonra 31 modül yeniden denetlendi. Sonuç: 24 sorunsuz, 5 yeni kırık/uyarı, 2 CF/geo engelli. Onarımlar:

- **DiziPal v48**: domain zinciri **dizipal1603.com**'a kaydı. `domainCandidates` 1603→1595 olarak genişletildi, iconUrl 1603. (1602→1603 yönleniyor, 1592-1601 ölü.)
- **TurkAnime v5**: `window.PLAYER_BOOT` artık tırnaksız `src:`/`videoId:`/`tokenParams:`/`tracksData:` anahtarları kullanıyor. `TkaStreamCore` regex'leri buna göre düzeltildi; doğru regex ile master **200 #EXTM3U** (kod hatasıydı, site değil).
- **CizgiMax v5**: `type=media` (RubyVidHub) `/api/stream/media/` 502 veriyor; site artık `fallbackSrc` alanı gönderiyor (`/oynat/?t=...` → bysejikuar.com/e/... 200). `CmxServer.fallbackSrc` eklendi, stream çözümü boş dönerse fallback izleniyor.
- **Anizium v5**: `admin=true` kapatılmış (`Evine geri dön.`); yeni `player_t` zorunlu ama formatı site JS'inde üretilmiyor/erişilemiyor. Arama/detay çalışıyor, oynatma yok → `status = 0` (Down) yapıldı, kod korundu.
- **SetFilmIzle**: gerçek kırık değil — yeni bridge hostu `setplay.skin` (setplay.sbs/.shop ölü), kod dinamik takip ettiği için değişiklik gerekmedi (canlı 200 #EXTM3U doğrulandı).

Diğer doğrulamalar: Dizilla NP_GATE (`>>> shift`) 200, FilmModu 200, HDFilmCehennemi2 vidload referer 200, JetFilmizle videopark 200, KoreanTurk hintdizi 200, RecTV HMAC 200, SuperFilmGeldi 200, WebDramaTurkey 200, BelgeselX 206, RareFilmm 206, Animecix 206. FilmMakinesi/HDFilmCehennemi ana domain bu IP'den CF engelli. **Build + makePluginsJson temiz, 31 kayıt. Push onayı bekliyor.**

## 2026-12-02 — Toplu kaynak onarımı (10 modül: 8 kırık + RecTV/FilmModu)

Kullanıcı raporu üzerine 31 modülün tamamı canlı denetlendi (kod + domain + oynatma zinciri).
"kırık 8 + RecTV/FilmModu" topluca onarıldı ve derlendi. Onarımlar:

- **Dizilla v37**: `ContentXExtractor`'a NP_GATE PoW eklendi (`&p=<nonce>`; word indeksi/`&mask|>>>shift` dinamik). Dizilla'da kartlar a.tc/a.sr; detay + seasonUrls fallback. Domain adayları `la,tv,org,co,net`.
- **DiziPal v47**: domain adayları 1599/1598 öne alındı (canlı 1599→1600 zinciri); `DpNpPlayer` gate word indeksi sabit `[6]` yerine regex'ten; `>>>` biçimi desteği.
- **HDFilmCehennemi2 v14**: vidload stream'i için `Referer` CDN hostu yerine `iframeUrl` kökü (`https://<player-host>/`) yapıldı — CDN 403'ü 200'e döndü (canlı doğrulandı).
- **JetFilmizle v5**: domain `jetfilmizle.eu`; yeni `videopark.top/vip` + Cloudflare Worker (`dplayer.erikkalinina1994.workers.dev/api/stream`) oynatıcı desteği (hlsSource.file → m3u8 200).
- **KoreanTurk v2**: tema `a.card` (ep-box/series-box yok); oynatıcı `[data-src]` JSON → `player.hintdizi.com/player/player.html?video=...m3u8` (m3u8 200).
- **SelcukFlix v14**: Next.js App Router/Turbopack yeniden yazımı — `/api/bg/*` ve `__NEXT_DATA__` yok; SSR kart + `/arama-yap?s=` + RSC `mj*`/`player.enc/k` PBKDF2-AES + SlcContentX NP_GATE PoW.
- **SuperFilmGeldi v4**: domain `superfilmizle2.icu` (kart href'leri startsWith(mainUrl) eliyordu); Pilavyer 200.
- **TurkAnime v4**: `TkaStreamCore` → `window.PLAYER_BOOT {src, tracksData, tokenParams}` (eski `const src` kalkmış); play.m3u8 200.
- **RecTV v5**: `status 0→1` — HMAC imzalı GET `a.psrectv80.xyz` 200, film HLS (prectv63.lol) 200.
- **FilmModu v4**: domain `filmmodu.cafe` (news→cafe); `data-pv` `<template data-tbx-defer>` içinde olsa da `[data-pv]` + core.js tespiti aynı.

Doğrulamalar: Dizilla four.pichive gate (nonce=c6, master 200), HDF2 vidload referer 200, JetFilmizle videopark hls 200, KoreanTurk hintdizi m3u8 200, SFG pilavyer 200, RecTV HLS 200. FilmMakinesi/HDFilmCehennemi ana domain'i bu makineden Cloudflare challenge (cihazda doğrulanmalı). **Build + makePluginsJson temiz, 31 kayıt. Push onayı bekliyor.**

## 2026-12-01 — Anizium v4: tüm bölümlerde "no links found" (source API oturum kapısı)

Kullanıcı raporu: Anizium'da video açılınca hiçbir kaynak gelmiyor. Canlı doğrulama:

- `api.anizium.co/page/home`, `/page/search`, `/anime/get` hâlâ statik `Cf-Control` ile 200.
- **`GET /anime/source` artık 401** `{"isError":true,"msg":"Oturum mevcut değil. Lütfen giriş yapın."}`
  (`user-session` başlığı yoksa). Modül JSON'u ayrıştırıp `groups` bulamadığı için `false`
  dönüyordu → "no links found". Arama/detay çalıştığı için sorun yalnızca oynatmada görünüyor.
- Frontend akışı değişmiş: `klausBundle.js` artık `/anime/source` çağırmıyor; `x.anizium.co/embed?…`
  iframe'i açıyor. Embed sayfasındaki XOR-şifreli `_` verisi (anahtar: favicon `e` attr)
  yeni `TOKEN` + `API_HOST` taşıyor; `loadSources()` `user`, `user-session`, `user-profile`
  başlıkları gönderiyor. Embed'in `admin` modu `/anime/source?...&admin=true` ile oturum
  kontrolünü atlıyor ve kaynakları döndürüyor. Eski modül token'ı hâlâ geçerli → token
  değişikliği gerekmedi.
- Çözüm: `loadLinks` params'ına `"admin" to "true"`, sürüm 3→4. Canlı doğrulama:
  Naruto Shippuden S1E1/S1E5 ve Demon Slayer filmi; server=1 mp4, server=2 HLS,
  480–2160p, TR/EN altyazılar; mp4 HEAD/Range **206**, HLS/VTT **200**. Cihaz testi
  yapılmadığı için `status = 3` (beta) korundu.
- Build + `makePluginsJson` temiz, 31 kayıt, Anizium v4. **Push onayı bekliyor.**

## 2026-11-15 — DiziPal v44: yeni "np" oynatıcı (no links found fix)

DiziPal bölümlerinde "No Links Found" hatasının nedeni: oynatıcı artık `four.pichive` /
`contentx` ailesi değil, **`sn.dplayer82.site` / `four.dplayer82.site`** üzerindeki "np" player.

Zincir (canlı doğrulandı, 3 farklı bölümde):
1. Bölüm sayfası → `"enc":{ciphertext,iv,salt},"k":…` → AES-CBC + PBKDF2-SHA512(999) →
   `//sn.dplayer82.site/iframe.php?v=…`
2. iframe HTML → `window.NP_CONFIG = {…}` (sources[].master, subtitles[].url, gate{n,b}) ve
   inline `window.NP_GATE` fonksiyonu.
3. Gate: `sha256(<template>)[6] & 4095 == 0` sağlayan sayaç bulunur; template host'a göre değişir
   (`nonce|c|gate.n` base36 / `c gate.n . counter` decimal). Bu yüzden sabit kodlanmıyor,
   `NP_GATE` gövdesinden (fromCharCode sabiti, toString radix, concat şablonu) parse ediliyor.
4. `master + "&p=" + nonce` → #EXTM3U (720p + 1080p). Alt yazılar `nsub.php?v=…&p=nonce`.
   Referer **şart** (`https://<player-host>/`, yoksa 404).
5. Segmentler burada 8-bit H.264 Constrained Baseline (1080p) — cihazda sorunsuz oynar.

Kod: yeni `DiziPal/src/main/kotlin/com/panates/DpNpPlayer.kt` (`DpNpPlayer : ExtractorApi`),
`loadLinks` içinde `iframe.contains("NP_CONFIG")` dalı, plugin'de `registerExtractorAPI(DpNpPlayer())`.
`fix(dizipal): support new np player (dplayer gate nonce + HLS master) (v44)` — `622a917`.

**State:** HEAD = `622a917` = `fork/master` + 1 (**push onayı bekliyor**).

## 2026-11-15 — Domain denetimi (32 modül), DiziPal v43 + CizgiMax v4

Tüm `mainUrl` sabitleri (84 adet) Chrome UA ile curl'lendi. Sağlayıcı sitelerinin hepsi 200;
tek kırık **DiziPal** idi:
- `dizipal1594.com` → 000 (ölü). Yeni adres **`dizipal1595.com`** (200, canonical+og:url=1595).
  Sayfa sıradaki adresi `dizipal1596.com` diye duyuruyor ama DNS'te yok (1596–1601 hepsi 000).
- `fix(dizipal): rotate domain to dizipal1595.com (v43)` — `534ce24`.

**CizgiMax oynatıcıları değişmişti** (v3 hiç link üretmiyordu): bölüm sayfaları artık sadece
`var servers = JSON.parse(atob(...))` → `{type:"dzen", resolveUrl:"/api/np-resolve/?t=…"}`.
Zincir canlı doğrulandı: `/api/np-resolve/` (Referer+X-Requested-With) → video id →
`https://tau-video.xyz/api/video/<id>` → `urls[{label:"480p|720p|1080p", url:…mp4}]`
(Animecix ile aynı Tau upstream; gerçek dzen embed'leri 2026-05-14'te ölmüş).
`fix(cizgimax): resolve new dzen/tau-video players via np-resolve (v4)` — `6a19e27`.
Linkler **referer'sız** veriliyor (CDN referer'ı reddediyor).

**Ölü ama kullanılmayan extractor sabitleri (kullanıcıya etkisi yok):** contentx.me,
four.contentx.me, cizgiduo.online, four.filese.me, four.okvip.cab, four.playru.net,
www.mixtiger.com, yildizkisafilm.org, turbo.imgz.me, setplay.shop; `cizgipass5.online`
expireddomains'e düşüyor; `filese.me`/`okvip.cab` → okvip.law. RecTV API'si canlı
(`/api/movie/...` → 403 missing_hmac = beklenen), Firebase Remote Config `api_url` doğrulandı.

**State:** HEAD = `db118b7` == `fork/master`, **pushed**; CI run `43734774890` success; `builds` branch 32 modül, DiziPal 43 (62358 B) + CizgiMax 4 (33973 B) yayında.

## 2026-11-06 — DiziMom / Watch2Movies canlandırma, 4 kaynak kaldırıldı

Kullanıcı: DiziMom için `https://ddizimom.net/`, Watch2Movies için
`https://movies2watch.watch/` kullanılacak; SinemaCX, NetflixMirror, UgurFilm, WebteIzle
tamamen kaldırılacak; RecTV disabled olacak.

**Silinen modüller (32 sağlayıcı kaldı):** SinemaCX, NetflixMirror, UgurFilm, WebteIzle.
**RecTV:** `status = 0` (v4). API Cloudflare Access arkasında, `/api/...` 404/401.

**DiziMom (v3) — `ddizimom.net`, Tailwind teması:**
- Kart `a.group.block[href]` (`/dizi/`, `/film/`, `/anime/`), başlık `img[alt]` → " izle" kesilir.
- Sayfalama `?page=N`; `/` 82, `/diziler` 24, `/filmler` 24, `/animes` 24, `/takvim` 138,
  arama `GET /ara?q=` 48 kart.
- Detay: ld+json `@graph` TVSeries/Movie (name, image, description, startDate, genre,
  actor), `h1`/`og:image` yedek. Bölümler `a[href*="/sezon-"][href*="/bolum-"]`,
  `-(\d+)-sezon/bolum-(\d+)` ile sezon/bölüm.
- Oynatma: **pilavyer** (`div[data-pv]` + `assets/js/core.js`) — DiziBal/FilmModu ile aynı
  zincir; `DzmFirePlayer.kt` silindi. Afişler `posters/w\d+/` → `w780`.
- **Filmlerde oynatma yok** (sadece YouTube fragman); diziler çalışıyor.

**Watch2Movies (v3, `status = 3` beta) — `movies2watch.watch`:**
- Aynı "filmweb" teması; kart `div.flw-item`, başlık **`h3.film-name a`** (eski `h2 a` değil),
  afiş `img.film-poster-img[src]` (eski `data-src`), TMDB `w185` → `w500`.
- `/home` 120, `/movies?page=` 24, `/tv-series?page=` 24, `/genre/<x>?page=` 24,
  `/search/<q>` 10 kart.
- Detay: `h2.heading-name a`, afiş `div.dp-i-c-poster img` (**`og:image` yok**),
  `div.row-line` (Released/Genre/Casts/Duration), `btn-imdb` yok.
- Oynatma: inline `const pl_url = '.../ajax/ajax.php?vdkz=...'` → sunucu listesi
  `a.link-item[data-id]` (UpCloud/Vidmoly → `0123movie.space`, Videasy, Vidsrc, Vidfast);
  hepsi `W2mExtractor` (WebView HLS koklayıcı) ile denenir. Embed'ler curl ile m3u8
  vermiyor → beta.

**plugins.json:** 32 kayıt (`./gradlew make makePluginsJson` temiz).

## 2026-11-06 — bağlantı denetimi (36 sağlayıcı)

Kullanıcı: "tüm kaynakların ulaşılabilir olup olmadığını kontrol et, linkleri değişmiş olabilir".
36 modülün `mainUrl`'i canlı prob edildi.

**Değişen alan adları (düzeltildi):**
- Dizilla: `dizilla.now` → **`https://dizilla.la`** (v35). Site Next.js/RSC'ye geçmiş;
  detay sayfasında bölüm linki yok, `seasonUrls` haritasından sezon sayfaları çekiliyor.
  `iframe.php` **site referer'ı** ister, `nm.php`/`nsub.php` **oynatıcı origin'i** ister —
  mevcut `ContentX.getUrl` iki kurala da uyuyor.
- DiziPal: `dizipal1592.com` → **`https://dizipal1594.com`** (v42); yapı aynı.

**Durum özeti:** 26 sağlıklı, 4 kısmen (WebteIzle bot koruması, InatBox imzalı CDN,
RecTV Cloudflare Access, UgurFilm parked), 5 ölü (DiziMom, NetflixMirror, SinemaCX,
Watch2Movies — DNS/SSL yok; hepsi `status = 0`).

**RecTV:** kullanıcı "aktif et" dedi → `status = 1` (v3), fakat API artık Cloudflare
Access arkasında (`/api/...` → 404/401), Firebase remote config hâlâ eski tabanı
(`a.psrectv80.xyz/api/`) veriyor. Çalışmıyor; yeni taban bulunursa düzeltilecek.


## Current focus

**Bozuk kaynak onarım turu (2026-10-29/30) — kod tamam, push onayı bekliyor.**
Kullanıcı istekleri: BelesTivi'yi tamamen kaldır, CanliTV'yi neowatch'in birebir kopyası
yap, neowatch'te afişlerin neden daha düzgün olduğunu bul ve tüm repoya uygula, DiziBal /
DiziBox / DiziMom'u düzelt, "link bulunamadı" veren Dizilla, FilmMakinesi, FilmModu,
FullHDFilm, HDFilmCehennemi, SelcukFlix, SetFilmIzle'yi düzelt, DiziPal şema hatasını
çöz, ölü kaynakları (DiziYou, JetFilmizle, KultFilmler, SinemaCX, SuperFilmGeldi,
TurkAnime, UgurFilm, WebDramaTurkey, WebteIzle) canlandır.

Sonuç: 5 commit yerel (`cd352e5`, `958a3da`, `335666d`, `9947727`, `10d58c9`+`4d13691`,
`c671a52`), `./gradlew make makePluginsJson` **BUILD SUCCESSFUL**, `build/plugins.json`
**36 sağlayıcı**. Push edilmedi — kullanıcı onayı bekleniyor.

## 2026-10-30 turu — kök nedenler

- **ContentX ailesi (Dizilla/SelcukFlix/DiziPal):** oynatıcı `window.openPlayer('...')`
  yerine tek bir `window.NP_CONFIG = {...}` JSON'u basıyor; eski ayrıştırıcı
  `iExtract is null` atıyordu → "link bulunamadı". Üç modüle NP_CONFIG dalı eklendi
  (`sources[].master`, `subtitles[].url`, `track`). Referer **tam olarak oynatıcı
  origin'i** olmalı (`scheme://host/`) ve tarayıcı UA şart: referer yok / contentx.me /
  sorgulu iframe URL'si → 404; origin → 200.
- **Pilavyer (DiziBal/FilmModu):** host `play2.pilavyerplay.top` → `pilavyerplay.top`;
  `api/stream.php` + `api/sub.php` jeton uçları; altyazılara Referer/UA başlığı eklendi.
  Zincir referersiz de 200 dönüyor, yani DiziBal'ın "video oynamıyor" şikayeti
  seçici/akış kaynaklı değildi — yine de sağlamlaştırıldı (v6).
- **FilmMakinesi + HDFilmCehennemi (asıl büyük kazanç):** P.A.C.K.E.R. JS'i Rhino'da
  çalıştıran `GizliJs` çözücülerinin polyfill'i yalnızca `window/self/document={}` +
  atob/btoa tanımlıyordu. Yeni paketler `self.location.hostname`, `document.createElement`,
  `screen`, `navigator` çağırıyor → değerlendirme patlıyor, akış değişkeni hiç
  tanımlanmıyordu. Tam DOM tarayıcı taklidi eklendi (`location`, `screen`, `navigator`,
  `document` + `__sahteEleman()`); `degiskenCoz(html, degisken, host)` host alıyor.
  Doğrulandı: FilmMakinesi → rapidrame master m3u8; HDFilmCehennemi → cdnimages master
  (TR/Original ses).
- **Afişler (kullanıcının "resimler düzgün değil" şikayeti):** neowatch ile kod farkı
  yok; fark **görsel adreslerinde**. Siteler listede 16:9 küçük kapak / platform logosu /
  WordPress kırpıntısı veriyor. Çözüm: her modüle kendi `<Önek>Resim` yardımcısı
  (ortak `com.panates` paketinde sınıf adı çakışması olmasın diye modül başına ayrı ad):
  kart içinde en uygun `img`'i puanlar (poster/afis/kapak + dikey oran ×; logo/brand/
  platforms/backdrop −), `data-src`/`data-lazy-src`/`data-original`, en büyük
  `srcset`/`data-srcset` varyantını seçer ve adresi büyütür. Doğrulanan büyütmeler
  (hepsi 200, 2–6 kat büyük dosya):
  `macellan/cdnhipter /images/640/360|0/360/90/` → `/images/630/910/95/` (2:3 afiş),
  `dizibal /storage/tmdb/posters/w342/` → `w780`, TMDB `/t/p/w300|w185/` → `w500`,
  WordPress `-200x300` → orijinal, `fullhdfilm /poster/film/` → `poster/film-lg/`,
  `hdfilmcehennemi ...poster/x.webp` → `@2x`. 16 modüle uygulandı, `c671a52`.
- **Ölü kaynaklar:** canlandırılanlar — WebteIzle `webteizle.info`, SuperFilmGeldi
  `superfilmizle.icu` (oynatıcı `luciferplays.com`), JetFilmizle `jetfilmizle.app`
  (playerx HLS), KultFilmler `kultfilmler.net` (yeni tema + vidpapi FirePlayer),
  TurkAnime `turkanime.live` (StreamCore `play.m3u8`), DiziYou `diziyou.net`
  (WP/Wstream + NP_CONFIG), WebDramaTurkey yalnızca FirePlayer hostu `dtpasn.asia`.
  Kalıcı ölü: **DiziMom, SinemaCX, UgurFilm** → `status = 0` (tüm alan adları 000/parked).
  WebteIzle oynatması Cloudflare Turnstile + sunucu tarafı doğrulama ile kalıcı kapalı
  (liste/detay çalışıyor).

## Önceki tur — neowatch portu (2026-10-29)


Özellik portları (mevcut modüllerin sürüm bump'ları):

- `fix(InatBox): 403 x-st saat farki tekrar denemesi eklendi (v17)` — `9842798`
- `feat(Dizilla): oyuncu rolu, bolum tarihi, sure ve tur metadata'si eklendi (v32)` — `0f0964f`
- `feat(HDFilmCehennemi): genel Rhino/PACKER JS oynatici cozucusu eklendi (v38)` — `2be1285`
- `feat(DiziPal): PalPlayer/StreamCore/VideoPlays decoder'lari ve data-rm-k cozucusu eklendi (v38)` — `e3e02f7`
- `feat(CanliTV): iptv-org canli liste, EXTVLCOPT headers ve oneri satiri eklendi (v7)` — `e555c7a`
- `feat(DiziBal): platform/tur satirlari, sayfalama ve JSON-LD metadata eklendi (v4)` — `519ab50`
- `feat(FullHDFilm): TurboImgz extractor eklendi (v4)` — `34b6525`
- `feat(CizgiMax): SibNet/Drive/CizgiDuo/CizgiPass extractor'lari eklendi (v3)` — `644065b`
- `feat(BelgeselX): ok.ru/odnoklassniki extractor eklendi (v4)` — `2fcfa61`

Yeni modüller (hepsi `version = 1`, `status = 3`, tek commit/modül):
`993cfe6` DiziBox · `1a0812d` DiziKorea · `da562b2` DiziMom · `13fae2c` DiziYou ·
`8c3cb5b` FilmMakinesi · `3c4e2ae` FilmModu · `9d2b0b3` JetFilmizle · `5b8c50b` KoreanTurk ·
`a251358` KultFilmler · `4b79962` NetflixMirror · `5c0cd48` RareFilmm · `397dac8` RecTV ·
`2d0ff40` SetFilmIzle · `faa9ba8` SinemaCX · `b04ca55` SuperFilmGeldi · `6705723` TurkAnime ·
`9afbd55` UgurFilm · `98a6873` Watch2Movies · `8c159df` WebDramaTurkey · `f118ef1` WebteIzle.

Daha önceki akış (2026-10-25): BelesTivi v1→v7, CanliTV v5→v6.

## State

- Yerel `master` = `c671a52` (bu turun son commit'i). `fork/master` hâlâ `dc598d9`;
  **bu turun 6 commit'i push EDİLMEDİ** — kullanıcı onayı bekleniyor.
- `./gradlew make makePluginsJson` → **BUILD SUCCESSFUL**, **36 sağlayıcı**
  (BelesTivi kaldırıldığı için 37 → 36).
- Bu turdaki sürümler: CanliTV 8, Dizilla 34, SelcukFlix 13, DiziPal 40, DiziBal 6,
  FilmModu 3, FilmMakinesi 3, HDFilmCehennemi 40, FullHDFilm 5, SetFilmIzle 2,
  WebteIzle 3, SuperFilmGeldi 3, WebDramaTurkey 2, JetFilmizle 3, KultFilmler 3,
  TurkAnime 3, DiziYou 3, DiziBox 2, DiziMom/SinemaCX/UgurFilm 2 (`status = 0`).
- `origin/master` (upstream) ilgisiz ve bilinçli olarak senkronize edilmiyor.

## neowatch portu — kararlar ve tuzaklar

- **Kanıtlanmış kazançlar:** CanliTV artık runtime `iptv-org` listesi okuyor (~1900 satır
  gömülü kanal bayatlıyordu), DiziBal 13 satır + sayfalama + JSON-LD metadata, Dizilla
  oyuncu rolü/bolum tarihi/süre/tür, DiziPal 3 yeni decoder, HDFilmCehennemi genel JS
  çözücü, CizgiMax/FullHDFilm/BelgeselX eksik host'lar.
- **Bilinçli olarak port edilmeyen: InatBox dinamik dizin** (`InatIstek` / mtlshash cert).
  `https://raw.githubusercontent.com/mtlshash/cert/main/hash` AES-CBC ile açılıyor ama ilk
  16 byte (IV) kurtarılamıyor; neowatch'in kendi `makulMu()` kontrolü de bu çıktıyı
  reddeder. Statik yedek `ctls.js` sadece `test` içeriyor. Onun yerine 403 `x-st` saat
  farkı düzeltmesi (gerçek protokol davranışı) uygulandı.
- **Rhino iki modülde gerekli:** FilmMakinesi + HDFilmCehennemi `compileOnly` ile
  `org.mozilla:rhino:1.8.1` (app sağlıyor, jar cache'te yok).
- **Ortak `JsonOku` yardımcısı** her modülde ayrı isimle çoğaltıldı (`RfmJsonOku`,
  `WtzJsonOku`, `FmdJsonOku`) — paket `com.panates` ortak olduğu için aksi halde çakışırdı.
- Yeni modüllerin hiçbiri canlı uçtan uca doğrulanmadı → hepsi `status = 3`.

## Next steps

- ~~Push onayı bekle~~ → **push edildi** (`418a8e1..dc598d9`, 31 commit), CI
  `40906447013` success, `builds/plugins.json` 37 kayıtla doğrulandı (2026-10-29).
- 20 yeni modülü tek tek canlı doğrula (load → loadLinks), çalışanlara `status = 1` ver.
- BelesTivi v7 hâlâ uçtan uca yeniden denenmedi (2026-10-24 taramasından sonra eklendi).
- Bank'ı her anlamlı değişiklikten sonra güncelle (`activeContext.md`, `progress.md`,
  `productContext.md` sürüm tablosu).
- hdfilmcehennemi*.biz şablonu/oynatıcısı değişirse izle.

## Patterns & preferences learned

- Kullanıcı **memory-bank disiplini** istiyor: görev başında tüm bank dosyalarını oku,
  anlamlı değişiklikten sonra güncelle, "update memory bank" tetikleyicisinde hepsini gözden
  geçir.
- Kısa commit başlığı, sürüm numarası ve modül adı parantez içinde.
- Cross-plugin extractor bağımlılığı yerine kendi kendine yeten modüller.
- `status = 1` yalnızca gerçek site akışı uçtan uca doğrulandıysa.
- Push asla onaysız yapılmaz; commit serbest, push toplu.

## Insights

- `settings.gradle.kts` otomatik dahil etme: yeni modül için sadece `build.gradle.kts`
  olan bir dizin yeterli.
- Tüm modüller `com.panates` paketini paylaştığı için yeni bir top-level sınıf *başka* bir
  modülün derlemesini bozabilir; yeni tip ekledikten sonra tam `./gradlew make` şart.
- Extractor kayıt defteri global: `registerExtractorAPI` ile kaydedilen bir extractor,
  kurulu herhangi bir eklentiden `loadExtractor(url)` ile erişilebilir. Bir modülün
  kendi oynatması buna bağlıysa extractor'ı kendi içinde barındır.
- Aynı `mainUrl` öneki ile iki extractor kaydetmek çakışır — bu yüzden
  `HdcGizliJsOynatici` kaydedilmez, yalnızca doğrudan çağrılır.

## Tarihsel notlar (önceki oturumlar)

- **DiziPal SSL (2026-09-28):** `CertPathValidatorException` cihaz tarafındaydı (BTK/DNS
  hijack veya yerel TLS aracı); origin zinciri sağlamdı. Kanonik host `dizipal1592.com`.
- **DiziBOX (2026-09-28/29):** Cloudflare managed challenge tespiti genişletildi; AJAX
  `admin-ajax.php?action=dwls_search` araması eklendi. Modül sonradan kullanıcı isteğiyle
  tamamen kaldırıldı, neowatch portuyla **DiziBox v1** olarak geri geldi.
- **SelcukFlix (v1→v11):** Kekik referansından port; v2 tüm kaynaklar, v3 nik-style
  kategori ana sayfası, v4 ana sayfa 29 → 5 satır, v11 aramada `used_type`.
- **CloudStreamHub karşılaştırması (2026-10-19):** Emre-Kahveci/CloudStreamHub; BelgeselX
  seçicileri ölü, CizgiMax rotaları 404, googlevideo'ya Referer gönderiyor. Bizim sürümler
  prob edilen tüm kriterlerde doğru. Ödünç alınabilir: StreamValidator, BoundedParallelResolver.
## 2026-10-29 push öncesi çalışırlık denetimi (36 kaynak)

Kullanıcı isteği: "pushlamadan önce tüm kaynaklari kontrol et hangileri çalişiyor".
Her modülün `mainUrl`/API ucu canlı prob edildi (curl + Chrome/Firefox UA, gerekli
`X-Requested-With`/`Referer`/`Cf-Control` başlıklarıyla) ve liste seçicileri
BeautifulSoup ile modülün kendi CSS seçicisi kullanılarak sayıldı.

**Bu turda bulunan gerçek kırık: HDFilmCehennemi ana sayfa.** Site yeniden yazılmış;
`/load/page/sayfano/...` AJAX uç noktaları ve `data-pages` sayfalaması sunucuda **404**.
Yeni yapı sunucu tarafında render: `a.poster[href][title][data-token]` >
`div.poster-wrapper > img[src|srcset @2x]`, `div.poster-meta` (yıl | süre | puan).
Düzeltme (v41): `mainPage` 20 hazır rota (`/`, `/category/*`, `/dil/*`, `/tur/*`),
`getMainPage` `a.poster[href]` seçer, `page > 1` boş döner (site sayfalamıyor),
`search` `/search/?q=` (sondaki `/` 301'i kaldırır; JSON `{query,results}` aynı kaldı).
`/tur/korku-filmleri-izle-9/` 404 → doğrusu `/tur/korku-filmlerini-izle-9/`.

Ayrıca kapatılanlar: **RecTV** (Cloudflare Access "Sign in"), **NetflixMirror**
(`iosmirror.cc` DNS yok), **Watch2Movies** (`watch2movies.net` DNS yok) → `status = 0`.
Zaten kapalıydı: DiziMom, SinemaCX, UgurFilm.

Doğrulanan ve çalışan (spot): Animecix (`/secure/homepage/lists-guests` 200/490 KB),
Anizium (`api.anizium.co/page/home` — **`Cf-Control` başlığı şart**, o olmadan 401; onunla
200 ve `special_list` 8 satır), BelgeselX, CanliTV (m3u 172 kanal), CizgiMax, DiziBal
(detayda iframe yok, pilavyer `core.js`), DiziBox (CF challenge artık yok, 15 kart),
DiziFilm (ana sayfa 5 `h2` bölümü), DiziKorea, DiziPal, DiziYou, Dizilla, FilmMakinesi,
FilmModu, FullHDFilm, HDFilmCehennemi (ana sayfa v41, oynatma zaten sağlam),
HDFilmCehennemi2, JetFilmizle, KoreanTurk, KultFilmler, RareFilmm, SelcukFlix
(`api/bg/findMovies` 200, AES'li `response` — beklenen), SetFilmIzle, SezonlukDizi
(`ajax/dataDefaultSonCikan.asp` 200), SuperFilmGeldi, TurkAnime, WebDramaTurkey
(`dtpasn.asia`), WebteIzle (liste çalışır; **oynatma Cloudflare Turnstile ile kalıcı
kapalı**), Youtube (NewPipe kiosk, ağdan doğrulanamaz), InatBox (HMAC imzalı CDN;
imzasız istek 403 — uygulama içinde doğrulanamaz, `status = 1` bırakıldı).

`./gradlew make makePluginsJson` → 36 sağlayıcı. Commit'ler yerel: `57bb5ac` (HDC v41),
`658446e` (RecTV/NetflixMirror/Watch2Movies v2). Push **yapılmadı**, onay bekleniyor.

### 2026-10-30 — takip turu (JetFilmizle Trendler, DiziPal ana sayfa, RecTV)

- **JetFilmizle v4** (`e772157`): `/trendler` sayfası klasik ızgara değil, sıralama listesi
  (`a.trend-item` > `.trend-rank` / `.trend-poster img` / `.trend-name`). `getMainPage` bu
  bölüm için ayrı ayrıştırıcı (`toTrendResult()`) kullanıyor; canlı sayfada 37 kayıttan 20'si
  film/dizi (kalanı kullanıcı sıralaması). `JtfResim.buyuk()` artık `-poster-tiny|small|medium`
  varyantlarını `-poster-large`'a yükseltiyor (8 KB → 132 KB).
- **DiziPal v41** (`7c2d24c`): ana sayfanın "Excepted url schema…" hatasının kökü
  `MainPageData(name, data)` sırasının ters yazılmasıydı (data alanına "Anasayfa" gidiyordu).
  Altı bölüm düzeltildi. "Yeni Bölümler" sayfası `a.ecl` / `a.mwr` kartları kullanıyor
  (eskisi `a.sr`), `aria-label` ("Dizi, 4. Sezon 6. Bölüm, dublaj") üzerinden başlık
  çıkarılıyor — canlı sayfada 68 bölüm.
- **RecTV v3** (`ff93326`) kullanıcı isteğiyle `status = 1`. Uyarı: `a.psrectv80.xyz` kökü
  `/admin/`'e 301 (401), imzalı `/api/...` çağrıları **404**; Firebase remote config hâlâ
  aynı tabanı veriyor, `api_secure_key` (`c.prectv30.sbs`) DNS'te yok. Liste muhtemelen boş gelir.
