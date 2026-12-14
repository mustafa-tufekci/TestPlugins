# TestPlugins — Cloudstream Türkçe Eklenti Deposu

[Cloudstream](https://github.com/recloudstream/cloudstream) için Türkçe film/dizi/anime/canlı yayın sağlayıcıları üreten eklenti monoreposu. Her modül ayrı bir `.cs3` eklentisi olarak derlenir ve [`builds`](https://github.com/mustafa-tufekci/TestPlugins/tree/builds) dalında `plugins.json` + `*.cs3` olarak yayınlanır.

> **Uyarı:** Depo aktif geliştirme altındadır. Kaynak siteler sık sık tasarım, alan adı ve oynatıcı değiştirdiği için eklentiler de sık güncellenir. Son kapsamlı canlı denetim: **14 Aralık 2026**.

## Kurulum

1. Cloudstream'i açın: **Ayarlar → Eklentiler → Depo ekle**
2. Repo adresi olarak şunu girin:

   ```
   https://raw.githubusercontent.com/mustafa-tufekci/TestPlugins/builds/plugins.json
   ```

3. Listeden istediğiniz sağlayıcıları kurun. Yeni sürümler `builds` dalına otomatik düşer, uygulama güncellemeyi kendisi algılar.

### Anizium için ek adım

Anizium'un kaynak API'si artık oturum zorunlu kılmaktadır. Eklentiyi kurduktan sonra:

**Eklentiler → Anizium → Ayarlar → "Anizium oturumu"** diyaloğundan kendi hesabınızla giriş yapın.

Oturum token'ı yalnızca cihazınızda saklanır; koda veya depoya yazılmaz. Oturum süresi dolarsa aynı diyalogdan tekrar giriş yapın.

## Sağlayıcılar (31)

Durum göstergeleri eklenti manifest'indeki `status` alanını yansıtır:
✅ = tam akış doğrulandı · 🧪 = beta, oynatma kısmen doğrulandı · ⛔ = geçici olarak devre dışı

| Sağlayıcı | Kaynak | v | Durum |
|---|---|---|---|
| Animecix | animecix.tv + mangacix.net | 8 | ✅ |
| Anizium | anizium.co *(hesap girişi gerekli — bkz. üstte)* | 8 | ✅ |
| BelgeselX | belgeselx.com | 4 | 🧪 |
| CanliTV | iptv-org `tr.m3u` listesi | 8 | ✅ |
| CizgiMax | cizgimax.online | 5 | 🧪 |
| DiziBal | dizibal.org + Pilavyer | 6 | ✅ |
| DiziBox | dizibox.live | 2 | 🧪 |
| DiziFilm | dizifilmizle.to + Vidmixi | 5 | ✅ |
| DiziKorea | dizikorea3.com + Vidmoly/Byse | 1 | 🧪 |
| Dizilla | dizilla.la *(yedek TLD'ler otomatik)* | 37 | ✅ |
| DiziPal | dizipal160x.com *(alan adı otomatik döner)* | 48 | ✅ |
| DiziYou | diziyou.net | 3 | ✅ |
| FilmMakinesi | filmmakinesi.to | 3 | 🧪 |
| FilmModu | filmmodu.cafe | 4 | 🧪 |
| FullHDFilm | fullhdfilmizlesene.now | 5 | ✅ |
| HDFilmCehennemi | hdfilmcehennemi.nl | 41 | ✅ |
| HDFilmCehennemi2 | hdfilmcehennemi2.biz + Vidload | 14 | ✅ |
| InatBox | diziboxen.top / sprbox.top | 19 | ✅ |
| JetFilmizle | jetfilmizle.eu + videopark.top | 5 | 🧪 |
| KoreanTurk | koreanturk.tv + hintdizi | 2 | 🧪 |
| KultFilmler | kultfilmler.net + Vidpapi | 3 | 🧪 |
| RareFilmm | rarefilmm.com + OK.ru | 1 | 🧪 |
| RecTV | a.psrectv80.xyz *(HMAC imzalı API)* | 5 | ✅ |
| SelcukFlix | selcukflix.app | 14 | 🧪 |
| SetFilmIzle | setfilmizle.ltd + setplay.sbs | 2 | 🧪 |
| SezonlukDizi | sezonlukdizi.cc + Byse | 15 | ✅ |
| SuperFilmGeldi | superfilmizle2.icu | 4 | 🧪 |
| TurkAnime | turkanime.live + StreamCore | 5 | ✅ |
| Watch2Movies | movies2watch.watch *(WebView tabanlı)* | 3 | 🧪 |
| WebDramaTurkey | webdramaturkey2.com + dtpasn.asia | 2 | 🧪 |
| Youtube | youtube.com (NewPipe, TR yerelleştirmeli) | 2 | ✅ |

> **Not:** Site tarafından bölgesel/bot engeli uygulanan kaynaklar (ör. FilmMakinesi, HDFilmCehennemi) veri merkezi IP'lerden doğrulanamayabilir; cihazda çalışabilirler.

## Geliştiriciler için

Her modül bir Gradle alt projesidir (ayar kaydı gerekmez; kök dizinde `build.gradle.kts` olan her klasör otomatik dahil olur). Tüm sınıflar paylaşımlı `com.panates` paketindedir; bu yüzden modüller arası top-level sınıf adları benzersiz olmalıdır.

```sh
# Linux / Mac
export JAVA_HOME=/usr/lib/jvm/java-17-openjdk       # JDK 17 gerekli
export ANDROID_HOME=$HOME/Android/Sdk

./gradlew :Anizium:assembleDebug                    # tek modül derleme kontrolü
./gradlew make makePluginsJson                      # tüm .cs3'ler + build/plugins.json

# Windows
.\gradlew.bat :Anizium:assembleDebug
.\gradlew.bat make makePluginsJson
```

- Çıktılar `<Modül>/build/<Modül>.cs3` ve `build/plugins.json` — ikisi de `.gitignore`'ladır, commit edilmez.
- `master`'a push CI'ı tetikler; CI tüm eklentileri derleyip `builds` dalına `.cs3` + `plugins.json` olarak zorla iter.
- Kullanıcıya yönelik her değişiklikte modülün `build.gradle.kts` içindeki `version` sayısı artırılır; sürüm artırılmadan güncelleme yayınlanmaz.
- `status` alanı: `1` = doğrulanmış, `3` = beta, `0` = kapalı, `2` = yavaş.
- **Push kuralı:** push yalnızca kullanıcı onayıyla yapılır; commit'ler yerel biriktirilir.
- Mimari, derleme tuzakları ve kaynak akışları için bkz. [`AGENTS.md`](AGENTS.md) ve [`memory-bank/`](memory-bank/).

## Sorumluluk reddi

Bu eklentiler hiçbir içeriği barındırmaz; halka açık web sitelerindeki bağlantıları ayrıştırıp oynatıcıya iletir. İlgili sitelerin içerik politikalarından bu depo sorumlu değildir.
