# Lisans Denetimi

> Denetim tarihi: 8 Ağustos 2026 (issue #19).
> Proje lisansı: **MIT** ([`LICENSE`](../LICENSE)).

Bu belge issue #19'un iki denetim maddesini karşılar: bağımlılıklarda copyleft
(GPL/LGPL/AGPL) taraması ve ikon/görsel/font varlıklarının lisans uygunluğu.

## 1. Bağımlılık lisansları — `:app` (kullanıcıya dağıtılan APK/AAB)

Envanter derleme sırasında AboutLibraries plugin'i tarafından bağımlılık
grafiğinden üretilir; elle tutulan bir liste değildir. Yeniden üretmek için:

```bash
./gradlew :app:exportLibrariesRelease
```

**8 Ağustos 2026 sonucu — 170 kütüphane:**

| Lisans | Kütüphane | Tür |
|---|---:|---|
| Apache-2.0 | 167 | İzin verici |
| Apache-2.0 + BSD-3-Clause (çift) | 1 | İzin verici |
| BSD-3-Clause | 1 | İzin verici |
| MIT | 1 | İzin verici |

- **Copyleft bağımlılık yok.** GPL / LGPL / AGPL / MPL / EPL / CDDL / SSPL / CC-BY-SA
  taramasında eşleşme çıkmadı.
- **Lisansı belirlenemeyen bağımlılık yok** (`ARTIFACTS WITHOUT LICENSE` ve
  `UNKNOWN LICENSES` bölümleri boş).
- Çift lisanslı tek kayıt `androidx.camera:camera-core` (Apache-2.0 + BSD-3-Clause);
  ikisi de izin verici, MIT ile uyumlu.
- Uygulama içindeki ikonlar `androidx.compose.material.icons` (Material Symbols,
  Apache-2.0) üzerinden gelir; istisnalar `ic_auto_awesome.xml`,
  `ic_photo_camera.xml` (Apache-2.0, aşağıya bakın) ve proje için çizilen
  tabak illüstrasyonlarıdır (`ic_plate_*.xml`, projenin MIT lisansı).

### Google tescilli SDK lisansları (8 Ağu 2026 eklendi — issue #7)

Play Integrity entegrasyonu (issue #7) izin verici olmayan üç lisans getirdi.
Denetim guard'ı bunları **yakaladı ve build'i kırdı**; aşağıdaki değerlendirme
sonrası bilinçli olarak kabul edildiler.

| Bağımlılık | Lisans | Değerlendirme |
|---|---|---|
| `com.google.android.play:integrity` | Play Integrity API Terms of Service | Tescilli, copyleft değil |
| `com.google.android.gms:play-services-basement`, `:play-services-tasks` | Android SDK License (ASDKL) | Tescilli, copyleft değil |
| `com.google.android.play:core-common` | Play Core SDK Terms of Service (PCSDKToS) | Tescilli, copyleft değil |

**Neden kabul edildi:**

- Üçü de **copyleft değil**; kendi kodumuza bulaşmaz ve projenin MIT
  lisansını etkilemez. Kısıtladıkları şey kullanımın Play ekosistemine bağlı
  kalması — zaten Play Store'a yayımlanan bir uygulamada bu bir kayıp değil.
- **Alternatifi yok.** Cihaz bütünlüğü sinyali (ADR-0006 Karar 4'ün dayandığı
  şey) yalnız Google tarafından üretilebiliyor. Reddetmek, kimlik doğrulama
  modelini terk etmek anlamına gelirdi.
- Yalnız `:app`'te; `:backend` etkilenmiyor.

**Nasıl izin verildi:** `allowedLicenses` ile lisans bazında **değil**,
`allowedLicensesMap` ile **kütüphane bazında**. Aynı lisansla gelen başka bir
bağımlılık yine build'i kırar ve ayrıca değerlendirilir — izin, açılan bir
kapı değil, adı konmuş bir istisna.

### Credential Manager — Google ile giriş (4 Eyl 2026 eklendi — issue #103)

Yukarıdaki istisnanın kendi kuralı işledi: `androidx.credentials` eklendiğinde
`prepareLibraryDefinitionsDebug` **sekiz yeni ASDKL artefaktıyla build'i kırdı**.
Liste tahminle değil, o çıktıdan birebir alındı:

| Bağımlılık | Lisans | Neden geliyor |
|---|---|---|
| `com.google.android.libraries.identity.googleid:googleid` | ASDKL | `GetSignInWithGoogleOption`, `GoogleIdTokenCredential` |
| `com.google.android.gms:play-services-auth`, `:play-services-auth-base` | ASDKL | Credential Manager'ın Play Services sağlayıcısı |
| `com.google.android.gms:play-services-base` | ASDKL | Play Services ortak çekirdeği |
| `com.google.android.gms:play-services-fido` | ASDKL | Passkey sağlayıcısı (Credential Manager'ın ayrılmaz parçası) |
| `com.google.android.gms:play-services-identity-credentials` | ASDKL | Kimlik bilgisi sağlayıcı köprüsü |
| `com.google.android.gms:play-services-auth-api-phone` | ASDKL | **Kullanmıyoruz** — SMS Retriever; köprü geçişli getiriyor |
| `com.google.android.gms:play-services-auth-blockstore` | ASDKL | **Kullanmıyoruz** — Block Store; köprü geçişli getiriyor |

**Neden kabul edildi:**

- Hepsi ASDKL, yani yukarıdaki değerlendirmenin aynısı: copyleft değil, MIT
  lisansımıza bulaşmaz, kısıtladığı şey Play ekosistemine bağlı kalmak.
- **Alternatifi yok.** Google ID token'ını yalnız Google'ın sağlayıcısı üretebilir.
  Eski `com.google.android.gms.auth.api.signin` paketi tamamen deprecated ve
  kaldırılacak; ona dönmek çözüm değil.
- Yalnız `:app`'te; `:backend` etkilenmiyor — ID token doğrulaması kütüphanesiz,
  JVM kriptosuyla yapılıyor (ADR-0021 Karar 2).

**Dürüst kayıt:** son iki satır (`auth-api-phone`, `auth-blockstore`) bizim
çağırmadığımız yeteneklerdir. Ayrı ayrı dışlanamıyorlar; sağlayıcı köprüsü tek
bir bağımlılık ağacı olarak geliyor. Bu, APK boyutuna ve bağımlılık yüzeyine
ödediğimiz gerçek bir bedeldir ve burada yazılı olması, ileride birinin
"bunlar niye var?" sorusunu sorup boşuna araştırmasını önler.

### Bu denetim tek seferlik değil

`app/build.gradle.kts` içindeki `aboutLibraries { license { … } }` bloğu
denetimi kalıcı bir build guard'ına çevirir:

```kotlin
allowedLicenses.addAll("Apache-2.0", "MIT", "BSD-3-Clause")
strictMode = StrictMode.FAIL
```

Listede olmayan bir lisans (ör. yeni bir bağımlılığın getirdiği LGPL) görülürse
**derleme kırılır**. `library { requireLicense = true }` ile lisans bilgisi
olmayan bağımlılık da sessizce geçemez. Yeni bir lisans bilinçli olarak kabul
edilecekse listeye eklenir ve bu belgeye gerekçesi yazılır.

## 2. Bağımlılık lisansları — `:backend` (sunucu tarafı, dağıtılmıyor)

`:backend` Ktor tabanlı BFF'tir (ADR-0006) ve **APK'ya girmez**; yukarıdaki
envanterde görünmemesinin sebebi budur. Kendi bağımlılıklarında bir copyleft
kalemi vardır:

| Bağımlılık | Lisans | Değerlendirme |
|---|---|---|
| `io.ktor:*` 3.5.1 | Apache-2.0 | İzin verici |
| `com.typesafe:config` 1.4.9 | Apache-2.0 | İzin verici |
| `org.jetbrains.kotlin*`, `org.jetbrains.kotlinx:*` | Apache-2.0 | İzin verici |
| `org.slf4j:slf4j-api` | MIT | İzin verici |
| **`ch.qos.logback:logback-classic` / `-core` 1.6.1** | **EPL-2.0 VEYA LGPL-2.1-only** | Zayıf copyleft — aşağıya bakınız |

**Logback değerlendirmesi.** Çift lisanslıdır; iki lisanstan istediğimizi
seçebiliriz ve **EPL-2.0** seçilmiştir.

- İki lisansta da yükümlülük **ikilinin dağıtımıyla** doğar. Backend kendi
  altyapımızda servis olarak koşar, kullanıcıya ikili dağıtılmaz — bu haliyle
  kaynak açma yükümlülüğü doğmaz. (Logback **AGPL değildir**; ağ üzerinden
  kullanım tetikleyici değildir.)
- Logback değiştirilmeden, kütüphane olarak kullanılır. EPL-2.0 dosya düzeyinde
  copyleft olduğundan, logback dosyalarına dokunmadığımız sürece kendi
  kodumuza bulaşmaz.
- Uygulamanın MIT lisansı etkilenmez: logback APK'da yoktur.

**Koşul değişirse ne yapılır:** backend ikili olarak (Docker imajı, on-prem
kurulum, müşteriye teslim) dağıtılmaya başlanırsa iki seçenek vardır —
(a) logback'i değiştirmeden kullanmayı sürdürüp EPL-2.0 bildirimini dağıtıma
eklemek, ya da (b) `slf4j-simple` (MIT) gibi izin verici bir uygulamaya geçmek.
Karar o gün ADR olarak kaydedilir.

> [!NOTE]
> `:backend` için otomatik guard yoktur; AboutLibraries plugin'i yalnız `:app`'e
> uygulanmıştır (ekranı besleyen odur). Backend bağımlılığı eklenirken lisans
> elle kontrol edilir ve bu tablo güncellenir.

## 3. Varlık lisansları (ikon, görsel, font)

| Varlık | Kaynak | Lisans |
|---|---|---|
| `ic_launcher_background.xml`, `ic_launcher_monochrome.xml` | Proje için özel çizildi (vektör) | Projenin MIT lisansı |
| `res/drawable/ic_plate_*.xml` (8 tabak illüstrasyonu: `stew`, `soup`, `egg`, `vegetable`, `salad`, `pasta`, `rice`, `dessert`) | Proje için çizildi (issue #241, vektör) | Projenin MIT lisansı |
| `docs/images/fridge_wizard_*.png` ve bunlardan üretilen `mipmap-*/ic_launcher*.webp` — launcher ikonu **ve** sistem splash'i aynı varlığı kullanır | **AI görsel üreticisiyle** proje için üretildi (3 Eyl 2026) | Üçüncü taraf telifi taşımıyor; alttaki nota bakın |
| Uygulama içi ikonlar | `androidx.compose.material.icons` (Material Symbols); ayrıca `res/drawable/ic_auto_awesome.xml` ve `res/drawable/ic_photo_camera.xml` — Google Material Icons'ın (Apache-2.0) "auto_awesome" ve "photo_camera" (filled, 24dp) resmî path verilerinden kopyalandı | Apache-2.0 |
| Fontlar — **Plus Jakarta Sans** (`app/src/main/res/font/plus_jakarta_sans_{regular,medium,semibold,bold,extrabold}.ttf`) | [github.com/tokotype/PlusJakartaSans](https://github.com/tokotype/PlusJakartaSans) — Telif sahibi: *Copyright (c) 2020 The Plus Jakarta Sans Project Authors* | **SIL Open Font License 1.1 (OFL-1.1)** |
| Fotoğraf / stok görsel | Yok | — |

- Depoda üçüncü taraf kaynaklı görsel veya ses varlığı yoktur; tek üçüncü taraf
  statik varlık **Plus Jakarta Sans** font ailesidir (issue #241, 5 statik TTF).
  Font dosyaları Maven bağımlılığı olmadığı için `app/build.gradle.kts` içindeki
  AboutLibraries derleme denetimine girmez; lisans takibi bu tablo üzerinden
  yapılır.
- **Uygulama içi bildirim açığı (Plus Jakarta Sans / OFL-1.1):** Ayarlar →
  *Açık kaynak lisanslarını göster* (`OssLicensesScreen`) yalnızca derleme
  sırasında bağımlılık grafiğinden üretilen `res/raw/aboutlibraries.json`
  dosyasını okur; yerel/elle eklenen varlık girişi desteği yoktur. Bu nedenle
  Plus Jakarta Sans telif bildirimi (*Copyright (c) 2020 The Plus Jakarta Sans
  Project Authors*) ve OFL-1.1 lisans bilgisi bugün yalnızca bu belgede kayıt
  altındadır, uygulama içi lisans ekranında henüz listelenmemektedir.
- Launcher ikonu Android Studio şablon ikonu **değildir**; şablon ikonuyla
  yayımlamak hem Play listeleme kalitesi hem de Android robot markası açısından
  sorun olurdu.
- İleride başka stok görsel veya font eklenirse bu tabloya kaynak ve lisans satırı
  eklenir; atıf gerektiren lisanslar (ör. CC-BY, OFL) uygulama içi bildirim
  ekranına da yansıtılır.

### AI ile üretilen görseller — açık kalan iki nokta

Marka ikonu bir AI görsel üreticisinin çıktısından türetildi. Bu, üçüncü taraf
telif riski getirmez ama iki şeyi **kapatmaz**; ikisi de Play yayınından
(issue #8) önce karara bağlanmalı:

1. **Üreticinin kullanım koşulları.** Ticari kullanım ve marka olarak tescil
   hakkı, çıktının değil aracın sözleşmesinin konusudur. Kullanılan aracın adı
   ve o günkü ToS bağlantısı buraya yazılmalı — şu an kayıt altında değil.
2. **Telif korumasının kapsamı.** Bazı yargı bölgelerinde yalnız istemle
   üretilmiş görseller telif korumasına girmez; bu, üçüncü bir tarafın aynı
   ikonu kullanmasını engelleyememek anlamına gelebilir. Marka artık tek bir
   raster çizimden geliyor: ikonun da splash'in de kaynağı doğrudan araç
   çıktısıdır, arada elle yazılmış bir türev yok.

> Bu iki madde bir uyarıdır, bir engel değil: ikon bugün dağıtılabilir.

## 4. Uygulama içi bildirim ekranı

Ayarlar → **Açık kaynak lisanslarını göster** ekranı listeyi
`res/raw/aboutlibraries.json`'dan okur; dosya derleme sırasında bağımlılık
grafiğinden üretilir, elle güncellenmez.

> [!IMPORTANT]
> Ekranın veri ürettiğini **cihaz testi** doğrular (`OssLicensesScreenTest`).
> İlk kurulumda (PR #74) Android'e özgü plugin marker'ı yerine base plugin
> uygulandığı için üretim hiç çalışmamış ve ekran boş açılıyordu; unit test,
> lint ve `assembleRelease` üçü de yeşil kaldığından fark edilmemişti. Ekran
> ayrıca boş listeyi sessizce geçmez, görünür bir hata durumu çizer.
