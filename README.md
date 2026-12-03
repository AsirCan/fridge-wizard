<div align="center">

<img src="docs/assets/logo.png" width="120" alt="Buzdolabı Sihirbazı logosu">

# Buzdolabı Sihirbazı

**Buzdolabındakilerle ne pişebileceğini yapay zekâ önersin.**<br>
Fotoğraftan malzeme tanıma, kişiselleştirilmiş tarif, çevrimdışı alışveriş listesi — reklamsız, hesap zorunlu değil.

[![Platform](https://img.shields.io/badge/platform-Android%207.0%2B-3DDC84?logo=android&logoColor=white)](#kurulum)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF?logo=kotlin&logoColor=white)](gradle/libs.versions.toml)
[![Jetpack Compose](https://img.shields.io/badge/Jetpack%20Compose-Material%203-4285F4?logo=jetpackcompose&logoColor=white)](#teknoloji-yığını)
[![Backend](https://img.shields.io/badge/backend-Ktor%20BFF-087CFA?logo=kotlin&logoColor=white)](#üretim-backendi-bff)
[![Testler](https://img.shields.io/badge/testler-525%20app%20%C2%B7%20359%20backend%20%C2%B7%2058%20cihaz-success)](TEST_LOG.md)
[![Lisans](https://img.shields.io/badge/lisans-MIT-blue)](LICENSE)

**[Ekran görüntüleri](#ekran-görüntüleri)** ·
**[Özellikler](#özellikler)** ·
**[Mimari](#mimari)** ·
**[Kurulum](#kurulum)** ·
**[Kalite kapıları](#kalite-kapıları)** ·
**[Yol haritası](ROADMAP.md)**

<br>

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/assets/showcase-dark.png">
  <source media="(prefers-color-scheme: light)" srcset="docs/assets/showcase-light.png">
  <img src="docs/assets/showcase-light.png" alt="Buzdolabı Sihirbazı — malzeme girişi, tarif önerisi ve fotoğraftan malzeme tanıma ekranları">
</picture>

<sub>Yukarıdaki ekranlar GitHub temanıza uyar — koyu temadaysanız uygulamanın koyu temasını görüyorsunuz.</sub>

</div>

---

> [!NOTE]
> **Bu bir portföy projesidir; Google Play'de yayınlanması planlanmıyor.**
> Release hattı, imzalama prosedürü ve mağaza hazırlıkları referans olarak
> depoda duruyor. Aşağıdaki durum tablosu, projenin bugün nerede durduğunu
> abartmadan anlatır — "hazır" ile "kod hazır, ölçülmedi" ayrımı bu depoda
> bilinçli olarak korunur.

| | Durum |
|---|---|
| **Uygulama içi akışlar** | ✅ Uçtan uca çalışıyor ve testli — malzeme girişi, kiler, kamera/galeriden tanıma, tarif üretimi, kaydetme, geçmiş, paylaşma, alışveriş listesi, ayarlar, isteğe bağlı Google girişi |
| **Üretim backend'i (BFF)** | ✅ Yazıldı ve testli — kimlik doğrulama, kota, payload sınırları, guardrail'ler, maliyet raporlama |
| **Gerçek AI (Gemini)** | 🟡 Canlı koştu (3 Eyl 2026) ve **beş üretim kusuru buldu**. Doğruluk oranı hâlâ **ölçülmedi**; p95 gecikme 27,5 sn ölçüldü → [bilinen sınırlar](#bilinen-sınırlar) |
| **Varsayılan istemci davranışı** | Debug → QA mock backend (gerçek HTTP) · Release → deterministik fake (`USE_REMOTE_RECIPES=false`) |
| **Play yayını** | ⛔ Planlanmıyor — portföy projesi; release derlemesi (R8) CI'da doğrulanmaya devam ediyor |

**Son doğrulanan durum:** 4 Eylül 2026 · **Sürüm:** `1.0.0` (`versionCode 1`) · **Paket:** `com.fridgewizard.app`

---

## İçindekiler

- [Ne işe yarar?](#ne-işe-yarar)
- [Ekran görüntüleri](#ekran-görüntüleri)
- [Özellikler](#özellikler)
- [Uygulama akışı](#uygulama-akışı)
- [Mimari](#mimari)
- [Algoritmalar ve iş kuralları](#algoritmalar-ve-iş-kuralları)
- [Teknoloji yığını](#teknoloji-yığını)
- [Proje yapısı](#proje-yapısı)
- [Kurulum](#kurulum)
- [Build ve test](#build-ve-test)
- [Kalite kapıları](#kalite-kapıları)
- [QA mock backend](#qa-mock-backend)
- [Üretim backend'i (BFF)](#üretim-backendi-bff)
- [Güvenlik ve gizlilik](#güvenlik-ve-gizlilik)
- [Bilinen sınırlar](#bilinen-sınırlar)
- [Yol haritası](#yol-haritası)
- [Üretime hazırlık kriterleri](#üretime-hazırlık-kriterleri)
- [Kalite yaklaşımı](#kalite-yaklaşımı)
- [README bakım rehberi](#readme-bakım-rehberi)
- [Katkı ve lisans](#katkı-ve-lisans)

---

## Ne işe yarar?

Buzdolabınızı açıyorsunuz, içi dolu, ama ne pişireceğinizi bilmiyorsunuz.
Buzdolabı Sihirbazı elinizdekileri alır ve **onlarla yapılabilecek** bir tarif
önerir — hayalî bir alışveriş listesi gerektiren bir tarif değil.

### Nasıl çalışır

| | |
|---|---|
| **1 · Malzemeleri söyleyin** | Elle yazın, **kamerayla çekin** veya galeriden bir fotoğraf seçin. Sık kullandıklarınızı bir kez **Kiler**'e ekleyin, her seferinde yeniden yazmayın. |
| **2 · Sonuçları siz onaylayın** | Fotoğraftan tanınan her malzeme güven skoruyla gelir. Emin olmadıklarımız **"düşük güven"** olarak işaretlenir ve varsayılan olarak seçili gelmez. Son söz sizin. |
| **3 · Tarifi alın** | Kaç kişilik, en fazla kaç dakika, hangi diyet ve alerjenler — tercihleriniz her isteğe otomatik yansır. Eksik malzemeler tek dokunuşla alışveriş listesine gider. |

### Neden bu proje?

- **Yapay zekâ karar verici değil, asistan.** Tanıma sonuçları kullanıcı
  onayından geçmeden malzeme listesine girmez. Güven eşiği `0.6`; altında kalan
  her aday kullanıcıya açıkça işaretlenir.
- **İstemcide üretim sırrı yok.** AI anahtarları APK/AAB içine gömülmez; tüm
  model çağrıları kendi güvenli backend'imiz (BFF) üzerinden geçer. Adres
  yapılandırılmışken **pinsiz bir üretim derlemesi üretilemiyor** — build kırılır.
- **Gizlilik varsayılan.** Fotoğraf yalnız o analiz süresince bellekte tutulur,
  saklanmaz. Reklam ve analitik yok. Kayıtlı tarifler, kiler ve alışveriş listesi
  yalnız telefonda. Ayarlar → **Verileri yönet** ile hepsi tek işlemde silinir.
- **Türkçe birinci sınıf vatandaş.** TR birim normalizasyonu (`yemek kaşığı → tbsp`),
  aksan ve İ/ı duyarsız arama (`süt ≈ sut`, `İncir ≈ incir`), TR/EN tarif dili tercihi.
- **Erişilebilirlik sonradan eklenmedi.** 48dp dokunma hedefi, %200 yazı ölçeği,
  TalkBack semantiği ve WCAG AA kontrast **her PR'da otomatik denetleniyor**.

### Ürün ilkeleri

- **AI sonucu kesin bilgi değildir:** Malzeme tanıma sonuçları kullanıcı onayından geçer.
- **Gizlilik varsayılandır:** Görseller yalnız gerekli süre boyunca ve açık bilgilendirmeyle işlenir.
- **İstemcide üretim sırrı tutulmaz:** AI ve veri sağlayıcı anahtarları APK/AAB içine gömülmez.
- **Yapılandırılmış çıktı kullanılır:** Serbest AI metni yerine sürümlenmiş ve doğrulanabilir sözleşmeler tercih edilir.
- **Çevrimdışı dayanıklılık korunur:** Kaydedilmiş tarifler ve alışveriş listesi ağdan bağımsız çalışabilmelidir.
- **Yasal veri kullanılır:** Market fiyatları yalnız resmi, lisanslı veya açıkça izin verilmiş kaynaklardan alınır.
- **Erişilebilirlik temel gereksinimdir:** TR/EN, TalkBack, büyük yazı, kontrast ve dokunma hedefleri sonradan eklenen işler değildir.
- **Ölçülebilir kalite aranır:** Her faz test, kabul kriteri ve açık çıkış kapısıyla tamamlanır.

---

## Ekran görüntüleri

Aşağıdaki görüntüler **elle çekilmedi.** Hepsi `ScreenScreenshotTest` tarafından
üretilen ve sürüm kontrolünde tutulan altın görüntülerdir; her PR'da
`verifyRoborazziDebug` ile karşılaştırılır (issue #14, [ADR-0012](docs/adr/0012-gorsel-regresyon-araci-ve-matris.md)).
Yani buradaki ekranlar tanım gereği güncel: değişirlerse CI kırmızıya döner.

> [!TIP]
> Bu galeri **GitHub temanızı takip eder.** Açık temada uygulamanın açık
> temasını, koyu temada koyusunu görürsünüz — ikisi de aynı test matrisinden
> gelir. Karşılaştırmak için sistem temanızı değiştirip sayfayı yenileyin.

<table>
<tr>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/ingredients_filled_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/ingredients_filled_tr_light_normal.png" alt="Malzemeler ekranı"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/recognition_candidates_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/recognition_candidates_tr_light_normal.png" alt="Fotoğraftan malzeme tanıma"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/recipe_ready_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/recipe_ready_tr_light_normal.png" alt="Üretilen tarif"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/saved_list_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/saved_list_tr_light_normal.png" alt="Kayıtlı tarifler"></picture></td>
</tr>
<tr>
<td align="center"><b>Malzemeler</b><br><sub>Kiler kısayolu, birim normalizasyonu, porsiyon ve süre sınırı</sub></td>
<td align="center"><b>Tanıma</b><br><sub>Güven skoru; düşük güvenli aday seçili gelmez</sub></td>
<td align="center"><b>Tarif</b><br><sub>Eldekiler / eksikler ayrımı, alerjen ve gıda güvenliği uyarısı</sub></td>
<td align="center"><b>Kayıtlılar</b><br><sub>Kayıtlı/Geçmiş segmenti, arama, favori filtresi</sub></td>
</tr>
</table>

<details>
<summary><b>Diğer ekranlar</b> — Kiler, Alışveriş listesi, Ayarlar, Hesap</summary>
<br>
<table>
<tr>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/pantry_list_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/pantry_list_tr_light_normal.png" alt="Kiler"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/shopping_list_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/shopping_list_tr_light_normal.png" alt="Alışveriş listesi"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/settings_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/settings_tr_light_normal.png" alt="Ayarlar"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/account_signed_out_tr_dark_normal.png"><img width="200" src="app/src/test/screenshots/account_signed_out_tr_light_normal.png" alt="Hesap"></picture></td>
</tr>
<tr>
<td align="center"><b>Kiler</b><br><sub>Evde hep bulunanlar, son kullanma tarihi vurgusu</sub></td>
<td align="center"><b>Alışveriş listesi</b><br><sub>Çevrimdışı, tarif kaynağı takipli, güvenli birleştirme</sub></td>
<td align="center"><b>Ayarlar</b><br><sub>Dil, diyet, alerjen, mutfak; verileri yönet</sub></td>
<td align="center"><b>Hesap</b><br><sub>Google ile giriş — isteğe bağlı, hiçbir işlevi kilitlemez</sub></td>
</tr>
</table>
</details>

<details>
<summary><b>Diğer eksenler</b> — İngilizce ve %200 yazı ölçeği</summary>
<br>
<table>
<tr>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/ingredients_filled_en_dark_normal.png"><img width="200" src="app/src/test/screenshots/ingredients_filled_en_light_normal.png" alt="Ingredients screen in English"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/recipe_ready_en_dark_normal.png"><img width="200" src="app/src/test/screenshots/recipe_ready_en_light_normal.png" alt="Recipe screen in English"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/ingredients_filled_tr_dark_xl.png"><img width="200" src="app/src/test/screenshots/ingredients_filled_tr_light_xl.png" alt="Malzemeler, %200 yazı ölçeği"></picture></td>
<td width="25%"><picture><source media="(prefers-color-scheme: dark)" srcset="app/src/test/screenshots/recipe_ready_tr_dark_xl.png"><img width="200" src="app/src/test/screenshots/recipe_ready_tr_light_xl.png" alt="Tarif, %200 yazı ölçeği"></picture></td>
</tr>
<tr>
<td align="center"><b>Ingredients</b><br><sub>İngilizce · aynı ekran</sub></td>
<td align="center"><b>Recipe</b><br><sub>İngilizce · aynı ekran</sub></td>
<td align="center"><b>Malzemeler</b><br><sub>%200 yazı — taşma yok</sub></td>
<td align="center"><b>Tarif</b><br><sub>%200 yazı — taşma yok</sub></td>
</tr>
</table>

Türkçe dizeler İngilizceden uzundur; taşma ve kırpılma önce TR'de çıkar. %200,
Android'in sunduğu en uç yazı ölçeği — arada bir yerde bozulan yerleşim burada da
bozulur. Altın görüntü matrisi **17 ekran × 2 dil × 2 tema × 2 yazı ölçeği =
136 görüntü** (`app/src/test/screenshots/`) ve tamamı her PR'da doğrulanır.
</details>

---

## Özellikler

### Kullanıcının gördüğü

| | Özellik | Not |
|---|---|---|
| 📷 | **Fotoğraftan malzeme tanıma** | Kamera (CameraX) veya Photo Picker; EXIF düzeltmeli, bellek kontrollü ön işleme; sunucuda multimodal model |
| ✅ | **Kullanıcı onayı** | Her aday güven skoruyla gelir; `< 0.6` düşük güven olarak işaretlenir ve seçili gelmez |
| 🧺 | **Kiler** | Evde hep bulunanları bir kez ekleyin; son kullanma tarihi durumu vurgulanır |
| 🍳 | **Tarif üretimi** | Porsiyon, azami süre, diyet, alerjen, mutfak ve dil tercihleriyle |
| 💾 | **Kaydet + geçmiş** | Her başarılı üretim otomatik geçmişe (son 20); beğendiğinizi kalıcı kaydedin |
| 🔍 | **Arama + favori** | Aksan ve İ/ı duyarsız arama SQL'de koşar; liste Paging 3 ile pencerelenir |
| ⚖️ | **Porsiyon ölçekleme** | Miktarlar birim güvenli oransal ölçeklenir; süreler bilinçli sabit kalır |
| 📤 | **Paylaşma** | Üç ekrandan sistem paylaşım sayfasıyla yerelleştirilmiş düz metin |
| 🛒 | **Alışveriş listesi** | Çevrimdışı; birim boyutuna göre güvenli birleştirme, tarif kaynağı takibi |
| ⚙️ | **Tercihler** | Tarif dili, diyet çipleri, alerjen listesi, mutfak seçimi — tarifte rozet/uyarı olarak görünür |
| 👤 | **İsteğe bağlı Google girişi** | Hiçbir işlevi kilitlemez; ad, telefon, konum hiçbir durumda istenmez ([ADR-0021](docs/adr/0021-istege-bagli-google-girisi.md)) |
| 🗑️ | **Verileri yönet** | Tüm yerel veri geri alınamazlık uyarılı onayla tek işlemde silinir |
| 🌓 | **Tema ve dil** | Sistem tercihine uyumlu açık/koyu; TR/EN tam yerelleştirme |
| ♿ | **Erişilebilirlik** | TalkBack semantiği, 48dp hedefler, %200 yazı ölçeği, WCAG AA kontrast |
| 📱 | **Adaptif düzen** | 320dp telefondan 1280dp tablete; yatay, katlanabilir ve büyük yazı profilleri |
| ✨ | **İskelet yükleme** | Spinner yerine gelecek içeriğin biçimi; kısa yüklemelerde hiç görünmez |

### Özellik matrisi

| Alan | Durum | Açıklama |
|---|---|---|
| Kotlin + Compose uygulama kabuğu | ✅ Hazır | Material 3, açık/koyu tema, TR/EN kaynaklar. |
| Clean Architecture + MVI | ✅ Hazır | `:core:model` / `:core:common` ayrı modülde (derleyici sınırı); `:app` içindeki katman yönü `LayerDependencyTest` ile korunuyor. |
| Domain doğrulaması | ✅ Hazır | Malzeme, porsiyon ve süre sınırları repository çağrısından önce doğrulanıyor. |
| Malzeme yönetimi ekranı | ✅ Hazır | Ekle/sil, TR birim normalizasyonu, mükerrer ve sınır kontrolleri. |
| Kiler (pantry) | ✅ Hazır | Kalıcı kalemler, SKT durumu, düzenleme; süreç ölümünde taslak korunur (issue #16, #21). |
| Tam UI ve navigasyon | ✅ Hazır | Navigation Compose type-safe rotalar; 13 rota uçtan uca bağlı. |
| Kamera (CameraX) çekimi | ✅ Hazır | Çalışma zamanı izin akışı, gerekçe ekranı ve cihaz yeteneği kontrolüyle. |
| Galeri seçimi + tanıma akışı | ✅ Hazır | Photo Picker + EXIF/bellek kontrollü ön işleme (1280px, JPEG %85) + kullanıcı doğrulama. |
| Tarif kaydetme + kaydedilenler | ✅ Hazır | Room v6; migration cihazda testli; liste/detay/silme akışları çalışır. |
| Tarif geçmişi | ✅ Hazır | Son 20 üretim; Kayıtlı/Geçmiş segmenti ve geçmişten kalıcı kayda devretme. |
| Kayıtlılarda arama + favori | ✅ Hazır | Arama ve filtre SQL'de koşar, liste Paging 3 ile pencerelenir (issue #34). |
| Porsiyon ölçekleme | ✅ Hazır | Birim güvenli oransal ölçekleme; süreler sabit; kayıt değişmez. |
| Tarif paylaşma | ✅ Hazır | Üç ekrandan yerelleştirilmiş metin dışa aktarımı. |
| Alışveriş listesi | ✅ Hazır | Çevrimdışı, birim boyutuna göre güvenli birleştirme. |
| Diyet / alerjen / mutfak tercihleri | ✅ Hazır | Kalıcı tercihler her isteğe yansır; tarifte rozet ve uyarı olarak görünür. |
| Onboarding + gizlilik özeti | ✅ Hazır | İlk açılışta 3 sayfalık tanıtım, atlanabilir; Ayarlar'dan yeniden açılır. |
| İskelet yükleme ekranları | ✅ Hazır | Shimmer'lı yer tutucular + titreşim politikası (300 ms / 500 ms); animasyon kapalıyken statik. |
| İsteğe bağlı Google ile giriş | ✅ Hazır | Credential Manager; ID token sunucuda kütüphanesiz doğrulanır (ADR-0021). |
| Uzak tarif API istemcisi | ✅ Hazır | Retrofit + tek kontrollü retry katmanı; debug'da gerçek HTTP ile sürekli doğrulanıyor. |
| Üretim backend'i (BFF) | ✅ Hazır | Ktor; kimlik doğrulama, kota, payload sınırı, guardrail, maliyet raporlama — testli (issue #1). |
| Gerçek AI tarif/tanıma motoru | 🟡 Canlı koştu, ölçülmedi | Sürümlenmiş prompt, Structured Outputs, kanonik malzeme kimliği, yanıt doğrulama ve onarım yazıldı. İlk canlı koşu 3 Eyl 2026'da beş üretim kusuru buldu; **doğruluk oranı hâlâ ölçülmedi** (issue #2, #3, #11 — [ADR-0019](docs/adr/0019-gorsel-tanima-stratejisi.md)). |
| Cihaz üstü ön filtre (ML Kit) | ⏳ Planlandı | ADR-0019 Karar 5'te kabul edildi, kodlanmadı. |
| Bulut senkronu | ⏳ Planlandı | Hesap kimliği hazır (#103); senkron #104. |
| Market fiyat karşılaştırma | ⚠️ Koşullu | Yasal ve sürdürülebilir sağlayıcı bulunursa. |
| Release sertleştirme (R8, cleartext) | ✅ Hazır | Kod+kaynak küçültme etkin, cleartext kapalı, sertifika pinleme altyapısı kurulu. |
| Google Play yayını | ⛔ Planlanmıyor | Portföy projesi olarak yayın kapsam dışı; imzalama ve mağaza hazırlıkları referans olarak duruyor. |

**Durum açıklamaları:** ✅ **Hazır** — uygulanmış ve mevcut kapsamda doğrulanmış ·
🟡 **Kısmi** — kod hazır, ölçüm veya sağlama eksik ·
⏳ **Planlandı** — yol haritasında var, uygulanmadı ·
⚠️ **Koşullu** — teknik çalışmadan önce ürün, yasal uygunluk veya sağlayıcı kararı gerekiyor ·
⛔ **Planlanmıyor** — kapsam dışına alındı.

---

## Uygulama akışı

Uygulama ilk kurulumda tanıtımla, sonraki açılışlarda doğrudan malzeme yönetimi
ekranıyla başlar; buradan tüm akışlara ulaşılır.

```mermaid
flowchart TD
    S[İlk açılış: tanıtım + gizlilik özeti] -->|Atla / Başlayalım| A
    A[Malzemeler ekranı] -->|elle ekleme| B[Doğrulama + birim normalizasyonu]
    A -->|Kiler| KL[Kiler: kalıcı malzemeler + SKT]
    KL --> A
    A -->|Fotoğraftan tanı| P[Kamera / Photo Picker + görsel ön işleme]
    P --> Q[Tanıma adayları + güven skoru + kullanıcı onayı]
    Q --> A
    B --> C[Tarif iste]
    C --> D[GenerateRecipeUseCase]
    D --> E{Domain doğrulaması}
    E -->|Geçersiz| F[Yerelleştirilmiş hata]
    E -->|Geçerli| G[RecipeRepository]
    G -->|debug| H[Resilient + Remote → QA mock / BFF]
    G -->|release, adres yoksa| I[Deterministik fake]
    H --> J[Tarif ekranı]
    I --> J
    J -->|otomatik| N[Room: tarif geçmişi, son 20]
    J -->|Kaydet / Paylaş| K[Room: kaydedilen tarifler]
    J -->|Eksikleri ekle| L[Room: alışveriş listesi]
    N -->|Geçmiş segmenti| O[Geçmiş detayı → kaydet / paylaş]
    K -->|arama + favori filtre| R[Detay: porsiyon ölçekleme + paylaş]
    A --> M[Ayarlar: dil, diyet, alerjen, mutfak]
    M -->|Hesap| AC[İsteğe bağlı Google ile giriş]
    M -->|Tanıtımı yeniden göster| S
```

> [!NOTE]
> Debug build QA mock backend'e gerçek HTTP ile bağlanır. Android Studio'da
> ▶ Run (`installDebug`) yeterlidir: mock backend ayakta değilse otomatik
> başlatılır ve `adb reverse tcp:8090 tcp:8090` otomatik kurulur (Node.js
> gerekir; bkz. [QA mock backend](#qa-mock-backend)). Release build, üretim
> adresi yapılandırılmadığı sürece bilinçli olarak deterministik fake
> repository kullanır (`USE_REMOTE_RECIPES=false`).

---

## Mimari

### Modüller

```mermaid
graph TB
    subgraph İstemci
        APP[":app<br>Compose · MVI · Hilt · Room"]
        CM[":core:model<br>alan modeli + saf hesaplar"]
        CC[":core:common<br>AppError · AppResult · dispatcher"]
        MB[":macrobenchmark<br>startup + Baseline Profile"]
    end
    subgraph Ortak
        SH[":shared<br>istemci ↔ sunucu sözleşmesi"]
    end
    subgraph Sunucu
        BE[":backend<br>Ktor BFF"]
        LLM["LLM sağlayıcısı<br>(Gemini)"]
        RD[("Redis<br>paylaşılan kota")]
    end

    APP --> CM
    APP --> CC
    APP --> SH
    BE --> SH
    APP -.HTTPS + SPKI pinleme.-> BE
    BE --> LLM
    BE -.isteğe bağlı.-> RD
    MB -.ölçer.-> APP
```

`:core:*` ve `:shared` saf Kotlin/JVM modülleridir — Android'i **göremezler**.
Bağımlılık yönü derleyici tarafından korunur: model ve ortak yardımcılar hiçbir
zaman UI ya da veri katmanına bağlanamaz ([ADR-0017](docs/adr/0017-kademeli-modulerlesme-ve-convention-pluginleri.md)).

### Katmanlar

```mermaid
flowchart TB
    UI[Compose UI] --> VM[ViewModel + MVI]
    VM --> UC[Domain use-case]
    UC --> RI[Repository sözleşmesi]

    FAKE[Fake repository] --> RI
    REMOTE[Remote repository] --> RI
    ROOM[Room repository] --> SRI[Saved recipe sözleşmesi]
    DATASTORE[DataStore repository] --> PRI[Preferences sözleşmesi]

    REMOTE --> API[Retrofit API]
    API --> MOCK[QA mock backend]
    API --> BFF[Güvenli production BFF]
    BFF --> AI[Gemini multimodal]
```

Bağımlılık yönü `presentation → domain ← data` şeklindedir. Domain katmanı
Android veya DI framework'ü anotasyonlarına bağımlı değildir.

Katman sınırları **iki ayrı mekanizmayla** korunur: `:core:*` modülleri `:app`'i
göremez (derleyici garantisi), `:app` içinde kalan katmanların yönü ise
`LayerDependencyTest` ile denetlenir — `presentation → data` gibi bir import
`build-test-lint`'i kırar.

### Yaklaşım

- **UI:** Jetpack Compose + Material 3
- **Sunum:** MVVM tabanlı MVI / Unidirectional Data Flow
- **Domain:** Android framework'ünden bağımsız modeller, repository sözleşmeleri ve use-case'ler
- **Data:** Fake, Room, DataStore ve Retrofit repository uygulamaları
- **DI:** Hilt + KSP
- **Asenkron akış:** Kotlin Coroutines, `StateFlow`, `Flow`, buffered `Channel`

### MVI sözleşmesi

- `UiState`: Ekranın tek ve immutable durum modeli.
- `UiAction`: Kullanıcı veya sistem tarafından üretilen olay.
- `UiEffect`: Navigasyon, snackbar veya izin isteği gibi tek seferlik etki.
- `MviViewModel`: Action işleme, state azaltma ve effect yayınlama temeli.
- Compose ekranları iş kuralı çalıştırmaz; state gösterir ve action iletir.

### Mimari karar kayıtları

22 ADR, [`docs/adr/`](docs/adr/) altında. Süreç: [`docs/adr/README.md`](docs/adr/README.md).

<details>
<summary><b>Tüm ADR'ler</b></summary>

| # | Karar |
|---|---|
| [0001](docs/adr/0001-faz2-mimari-iskelet.md) | Faz 2 mimari iskeleti |
| [0002](docs/adr/0002-hilt-room-datastore-network.md) | Hilt, Room, DataStore ve ağ katmanı *(0001'deki manuel DI kararının yerini alır)* |
| [0003](docs/adr/0003-navigation-ekranlar-remote-gecis.md) | Navigation, ekranlar ve remote geçişi |
| [0004](docs/adr/0004-localization-sertlestirme.md) | Localization sertleştirmesi |
| [0005](docs/adr/0005-fiyat-karsilastirma-saglayici-ve-feature-flag.md) | Fiyat karşılaştırma sağlayıcısı ve feature flag |
| [0006](docs/adr/0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md) | Üretim backend teknolojisi ve paylaşılan modül |
| [0007](docs/adr/0007-release-signing-play-app-signing.md) | Release signing ve Play App Signing |
| [0008](docs/adr/0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) | Kimlik doğrulama modu ve kısa ömürlü belirteç |
| [0009](docs/adr/0009-backend-dagitim-hedefi.md) | Backend dağıtım hedefi |
| [0010](docs/adr/0010-istemci-ortam-modeli-ve-kimlik-akisi.md) | İstemci ortam modeli ve kimlik akışı |
| [0011](docs/adr/0011-hareket-dili-ve-azaltilmis-hareket.md) | Hareket dili ve azaltılmış hareket |
| [0012](docs/adr/0012-gorsel-regresyon-araci-ve-matris.md) | Görsel regresyon aracı ve matris |
| [0013](docs/adr/0013-erisilebilirlik-kapisi.md) | Erişilebilirlik kapısı |
| [0014](docs/adr/0014-durum-korunumu-ve-geri-davranisi.md) | Durum korunumu ve geri davranışı |
| [0015](docs/adr/0015-adaptif-duzen-ve-buyuk-ekran.md) | Adaptif düzen ve büyük ekran |
| [0016](docs/adr/0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md) | Sertifika pinning ve ağ güvenlik yapılandırması |
| [0017](docs/adr/0017-kademeli-modulerlesme-ve-convention-pluginleri.md) | Kademeli modülerleşme ve convention plugin'leri |
| [0018](docs/adr/0018-paylasilan-kota-sayaci.md) | Paylaşılan kota sayacı |
| [0019](docs/adr/0019-gorsel-tanima-stratejisi.md) | Görsel tanıma stratejisi |
| [0020](docs/adr/0020-cokme-anr-izleme-araci.md) | Çökme/ANR izleme aracı |
| [0021](docs/adr/0021-istege-bagli-google-girisi.md) | İsteğe bağlı Google ile giriş |
| [0022](docs/adr/0022-uzun-pencereli-kota-hesaba-baglanir.md) | Uzun pencereli kota hesaba bağlanır |

</details>

---

## Algoritmalar ve iş kuralları

Bu bölümde **uygulanmış** algoritmalar ile üretim kalitesi için **planlanan**
algoritmalar bilinçli olarak ayrı tutulur.

<details open>
<summary><b>Uygulanmış algoritmalar</b> (11 madde)</summary>

#### 1. Tarif isteği doğrulama

`GenerateRecipeUseCase`, geçersiz veriyi repository veya ağa ulaşmadan reddeder:

| Kural | Sınır |
|---|---:|
| Malzeme sayısı | `1..50` |
| Malzeme adı | `1..80` karakter |
| Miktar | Varsa `> 0` |
| Porsiyon | `1..12` |
| Maksimum süre | Varsa `5..480` dakika |
| Desteklenen tarif dili | `tr`, `en` |

İlk ihlal, backend kontratıyla uyumlu bir `ValidationCode` olarak döndürülür.
Sınırlar `:shared` modülünde tanımlıdır — istemci ve sunucu **aynı sabiti** okur.

#### 2. Ölçü birimi normalizasyonu

Kullanıcı/API girdisi kırpılır, küçük harfe çevrilir ve kanonik birime eşlenir:

| Yerel girdi | Kanonik değer |
|---|---|
| `bardak` | `cup` |
| `yemek kaşığı` | `tbsp` |
| `çay kaşığı` | `tsp` |
| `adet` | `piece` |
| `diş` | `clove` |

Bilinmeyen birimler **tahmin edilmez**; sessiz veri bozulmasını önlemek için
`null` döndürülür ve kullanıcıya bırakılır.

#### 3. Düşük güvenli malzeme işareti

AI kaynaklı bir malzemenin güven skoru `0.6` altında olduğunda `isLowConfidence`
doğru olur. Tanıma ekranı bu adayları ayrı biçimlendirir ve **varsayılan olarak
seçili getirmez** — kullanıcı bilinçli olarak işaretlemek zorundadır.

#### 4. Toplam tarif süresi

Domain modeli, uzaktan gelen toplam süre alanına körü körüne güvenmek yerine
hesabı kendisi yapar:

```text
totalTimeMinutes = prepTimeMinutes + cookTimeMinutes
```

#### 5. Uzak servis hata sınıflandırması

`RemoteRecipeRepository` taşıma ve HTTP hatalarını uygulama hata modeline dönüştürür:

| Kaynak | Uygulama hatası |
|---|---|
| Timeout | `AppError.Timeout` |
| Genel I/O | `AppError.Network` |
| Bozuk JSON / geçersiz DTO | `AppError.InvalidResponse` |
| HTTP 400 | `AppError.Validation(code)` |
| HTTP 401 / 403 | `AppError.Unauthorized` |
| HTTP 429 | `AppError.RateLimited(retryAfter)` |
| Sertifika pin uyuşmazlığı | Ayrı mesaj; istek **yeniden denenmez** |
| Diğer HTTP durumları | `AppError.Unknown` |

#### 6. Deterministik fake tarif üretimi

Fake repository; ilk malzemeyi ana malzeme kabul eder, girdiden kararlı bir tarif
kimliği üretir, sabit gecikmeyle TR/EN tarif döndürür ve testlerin ağ veya AI
maliyeti olmadan tekrarlanabilir kalmasını sağlar.

#### 7. Tarif kalıcılığı

Room katmanı tarifleri `upsert` ile saklar, kayıtları `savedAtEpochMillis` azalan
sırasıyla yayınlar ve liste alanlarını JSON sütunlarında tutar. Şema geçmişi
migration testleri için `app/schemas/` altında sürüm kontrolündedir (v1 → v6).
Yeniden kayıt, kullanıcının favori işaretini korur
(`upsertPreservingFavorite`, tek transaction).

#### 8. Tarif geçmişi sınırı

Her başarılı üretim `recipe_history` tablosuna kimliğe göre upsert edilir ve aynı
transaction'da en yeni **20** giriş dışındakiler silinir:

```sql
DELETE FROM recipe_history WHERE id NOT IN (
  SELECT id FROM recipe_history ORDER BY generatedAtEpochMillis DESC, id DESC LIMIT 20
)
```

Geçmiş bir kolaylıktır: kalıcılık hatası tarif akışını asla bozmaz; bozuk payload
satırları gösterimde sessizce atlanır.

#### 9. Aramada Türkçe katlama

Kayıtlı tarif araması `SearchText.fold` ile normalize edilir: küçük harfe çevir
(ROOT), NFD ayrıştır, birleşik aksan işaretlerini at, `ı → i`. Böylece
`süt ≈ sut`, `İncir ≈ incir`, `Izgara ≈ ızgara` eşleşir. Katlama bilinçli olarak
kayıplıdır; kullanıcılar aksansız yazabilir.

Katlanmış başlık, yazım anında `saved_recipes.searchableText` kolonuna
denormalize edilir (Room v6, issue #34) ve arama `LIKE ... ESCAPE '\'` ile
**SQL'de** koşar — liste hiçbir zaman tümüyle belleğe alınmaz. Katlama NFD
ayrıştırma gerektirdiği için SQLite ifadesiyle üretilemez; v5→v6 migration'ı
mevcut satırları okuyup aynı Kotlin fonksiyonunu uygulayarak doldurur, böylece
davranış paritesi tek kaynaktan korunur. Kullanıcının yazdığı `%` ve `_`
kaçırılır, aksi halde arama sessizce tüm listeyi döndürürdü.

#### 10. Porsiyon ölçekleme

```text
factor = hedefPorsiyon / orijinalPorsiyon   (hedef 1..12'ye sıkıştırılır)
```

Sayılabilir birimler (`adet`, `diş`, `dilim`, `demet`) 0,5 adımına, diğer
miktarlar 2 ondalığa yuvarlanır; hiçbir miktar sıfıra düşmez; `null` miktarlar
dokunulmadan kalır. Süreler ve adımlar ölçeklenmez (pişirme süresi porsiyonla
doğrusal değildir) ve bu kullanıcıya not olarak gösterilir. Ölçekleme yalnız
görünümdedir; Room kaydı değişmez.

#### 11. Paylaşım metni birleştirme

`RecipeShareText.build` başlık + porsiyon/süre satırı + açıklama + bölümleri
(eldekiler, eksikler, adımlar, alerjen, güvenlik) boş olanları atlayarak tek düz
metinde birleştirir; çıktı sondaki boşluklardan arındırılır ve ekrandaki
dil/birim etiketleriyle birebir aynıdır.

</details>

<details>
<summary><b>Üretim kalitesi için planlanan algoritmalar</b> — tasarım hedefi, tamamlanmış özellik değil</summary>

> [!IMPORTANT]
> Aşağıdaki maddeler tasarım hedefidir; tamamlanmış özellik olarak
> değerlendirilmemelidir. Her algoritma uygulandığında bu bölümde durum, ölçüm
> sonucu ve ilgili test bağlantısı güncellenmelidir.

#### Görsel işleme ve tarama

1. EXIF rotasyonunu düzelt. *(uygulandı)*
2. Görseli en-boy oranını koruyarak servis limitine küçült — 1280px. *(uygulandı)*
3. Kontrollü kaliteyle sıkıştır ve bitmap belleğini sınırla — JPEG %85. *(uygulandı)*
4. Bulanıklık/karanlık kalite sinyallerini ölç.
5. İçerik hash'iyle aynı oturumdaki yinelenen çağrıları engelle. *(uygulandı)*
6. ML Kit ön analizi ile backend multimodal sonucunu birleştir.
7. Adayları canonical ingredient kimliğine normalize et. *(sunucuda uygulandı)*
8. Düşük güvenli ve çelişkili sonuçları kullanıcı doğrulamasına yönlendir. *(uygulandı)*
9. İşlem sonrasında geçici görseli saklama politikasına göre güvenli biçimde sil. *(uygulandı — hiç saklanmıyor)*

#### Yapılandırılmış AI tarifi

1. Yalnız kullanıcı tarafından doğrulanmış malzemeleri kabul et.
2. Girdiyi uzunluk, tip, locale, porsiyon ve süre sınırlarıyla doğrula.
3. Sürümlenmiş prompt ve JSON Schema kullan.
4. Yanıtı önce şema, sonra domain kurallarıyla doğrula.
5. Negatif miktar, bilinmeyen birim, eksik adım ve aşırı uzun yanıtı reddet.
6. Güvenli sınırlar içinde en fazla bir kontrollü repair/retry uygula.
7. Alerjen ve gıda güvenliği uyarılarını kullanıcıya görünür tut.
8. Model, prompt/schema sürümü, gecikme ve maliyet metriklerini kişisel veri içermeden kaydet.

*(1–8 arası sunucu tarafında uygulandı; ölçüm ve eşik doğrulaması eksik.)*

#### Alışveriş listesi birleştirme

Planlanan birleştirme anahtarı:

```text
canonicalIngredientId + compatibleMeasurementDimension
```

Aynı boyuttaki birimler önce ortak tabana çevrilir (`kg → g`, `L → ml`),
miktarlar toplanır ve okunabilir birime geri formatlanır. Boyutu uyuşmayan veya
dönüşümü güvenli olmayan kalemler otomatik birleştirilmez; kullanıcı seçimine bırakılır.

#### Market ürünü eşleştirme ve fiyat karşılaştırma

```text
ham malzeme adı
→ canonical ingredient
→ aday market SKU'ları
→ paket/birim normalizasyonu
→ eşleşme güven skoru
→ güncellik filtresi
→ birim fiyat
→ market/sepet sıralaması
```

Birim fiyat temel formülü:

```text
unitPrice = effectivePrice / normalizedPackageQuantity
```

Karşılaştırmada kampanya koşulları, üyelik, teslimat, bölge, stok belirsizliği ve
veri zamanı ayrıca gösterilir. Eski veya lisansı doğrulanmamış veri "güncel
fiyat" olarak sunulmaz.

#### Cache ve dayanıklılık

- Tarifler için son başarılı sonucu yerel saklama.
- Fiyatlar için sağlayıcı koşullarına uygun cache-first veya stale-while-revalidate.
- Sınırlı exponential backoff, jitter ve iptal desteği.
- 429 durumunda `Retry-After` değerine uyma.
- Offline durumda tarif/kayıt/liste akışını koruma.
- Feature flag ile fiyat sağlayıcısını ana ürün akışından izole etme.

</details>

---

## Teknoloji yığını

| Katman | Teknoloji |
|---|---|
| Dil | Kotlin 2.4.10 |
| UI | Jetpack Compose (BOM 2026.08.00), Material 3, Material 3 Window Size Class |
| Mimari | Clean Architecture, MVVM, MVI/UDF |
| Asenkron | Kotlin Coroutines 1.11.0, Flow, StateFlow, Channel |
| Navigasyon | Navigation Compose 2.10.0 (type-safe rotalar) |
| Dependency injection | Hilt 2.60.1, KSP 2.3.11 |
| Yerel veri | Room 2.8.4 (v6), Paging 3.5.1 |
| Tercihler | DataStore Preferences 1.2.1 |
| Ağ | Retrofit 3.0.0, OkHttp 5.5.0, SPKI sertifika pinleme |
| JSON | kotlinx.serialization 1.11.0 |
| Kamera | CameraX 1.6.1, ExifInterface 1.4.2 |
| Kimlik | Credential Manager 1.6.0 + googleid 1.2.0, Play Integrity 1.6.0 |
| Backend | Ktor 3.5.2 (server + client), Logback 1.6.3 |
| Test | JUnit 4, Coroutines Test, MockWebServer, AndroidX Test, Compose UI Test, Robolectric 4.16.1, Roborazzi 1.73.0 |
| Performans | Macrobenchmark 1.5.0-rc02, Baseline Profile, ProfileInstaller 1.4.1 |
| Build | Gradle 9.7.1, AGP 9.3.2, Kotlin DSL, Version Catalog, `build-logic` convention plugin'leri |
| Java | JDK 17 |
| Android | minSdk 24, targetSdk 37, compileSdk 37.1 |

Sabitlenmiş sürümlerin tamamı [`gradle/libs.versions.toml`](gradle/libs.versions.toml)
içinde yönetilir ve `ToolchainVersionConsistencyTest` ile [`TEST_LOG.md`](TEST_LOG.md)
tablosuna karşı denetlenir — tablo bayatlarsa build kırılır.

---

## Proje yapısı

```text
BuzdolabiSihirbazi/
├── build-logic/                 # Convention plugin'leri (ADR-0017)
│   └── convention/              # fridgewizard.android.application / .jvm.library
├── app/
│   ├── schemas/                 # Room şema geçmişi (v1 → v6)
│   └── src/
│       ├── main/
│       │   ├── java/com/fridgewizard/app/
│       │   │   ├── data/               # Room, DataStore, remote, image, session
│       │   │   ├── di/                 # Hilt modülleri
│       │   │   ├── domain/             # Repository sözleşmeleri ve use-case'ler
│       │   │   ├── presentation/       # MVI + ekranlar
│       │   │   │   ├── account/        # İsteğe bağlı Google girişi
│       │   │   │   ├── adaptive/       # Pencere sınıfı yardımcıları
│       │   │   │   ├── camera/         # CameraX çekim + izin akışı
│       │   │   │   ├── ingredients/    # Malzeme yönetimi
│       │   │   │   ├── onboarding/     # İlk açılış tanıtımı
│       │   │   │   ├── pantry/         # Kiler
│       │   │   │   ├── recipes/        # Tarif üretimi
│       │   │   │   ├── recognition/    # Fotoğraftan tanıma
│       │   │   │   ├── saved/          # Kayıtlılar, geçmiş, detay
│       │   │   │   ├── settings/       # Tercihler, OSS lisansları
│       │   │   │   └── shopping/       # Alışveriş listesi
│       │   │   └── ui/theme/           # Material 3 tema + hareket token'ları
│       │   └── res/                    # values (EN) + values-tr + values-night
│       ├── test/                        # JVM unit testleri + altın ekran görüntüleri
│       │   ├── screenshots/             # 136 Roborazzi altın görüntüsü
│       │   ├── accessibility/           # Erişilebilirlik kapısı
│       │   ├── adaptive/                # Adaptif düzen kapısı
│       │   └── screenshot/              # Görsel regresyon matrisi
│       └── androidTest/                 # Cihaz testleri (Compose, migration, localization)
├── core/
│   ├── model/                   # Alan modeli + saf hesaplar (Android'siz, ADR-0017)
│   └── common/                  # AppError, AppResult, dispatcher, SearchText
├── shared/                      # İstemci ↔ backend ortak sözleşmesi (ADR-0006)
├── backend/                     # Üretim BFF'i (Ktor): llm, recipe, recognition,
│                                #   security, redis, validation
├── macrobenchmark/              # Başlangıç ölçümü + Baseline Profile üretimi
├── docs/
│   ├── adr/                     # 22 Architecture Decision Record
│   ├── api/openapi.yaml         # API sözleşmesi
│   └── design/                  # Tasarımcısız tasarım iş akışı (issue #31)
├── qa/mock-backend/             # Ürün kodu olmayan kontrat QA fikstürü
├── testsprite_tests/            # TestSprite plan ve raporları
├── ROADMAP.md                   # Ayrıntılı ürün ve teslimat planı
├── TEST_LOG.md                  # Çalıştırılan testlerin tarihsel kaydı
└── IYILESTIRILMESI_GEREKENLER.md  # AI hattı iyileştirme analizi
```

---

## Kurulum

### Gereksinimler

| | |
|---|---|
| **Android Studio** | Quail 2 (`2026.1.2`) veya üstü — AGP `9.3.2` bunu gerektirir. Quail 1 ve öncesi IDE sync'te *"incompatible version of the Android Gradle plugin"* hatası verir (komut satırı derlemesi etkilenmez) |
| **JDK** | 17 |
| **Android SDK** | Platform 37 + Build Tools + ADB |
| **Cihaz** | Instrumented testler için API 24+ emülatör veya fiziksel cihaz |
| **Node.js** | 26 — QA mock backend için (debug çalıştırmada otomatik kullanılır) |

### Projeyi açma

1. Repository'yi klonlayın.
2. Android Studio'da proje kökünü açın.
3. Gradle JDK olarak **JDK 17** seçin.
4. Android SDK Platform 37'nin kurulu olduğundan emin olun.
5. Gradle senkronizasyonunu tamamlayın.
6. `app` yapılandırmasını API 24+ emülatör veya cihazda **▶ Run** ile çalıştırın.

Debug için QA mock backend ve `adb reverse` **otomatik kurulur** — elle bir şey
başlatmanız gerekmez.

`local.properties`, Android SDK yoluna özel yerel bir dosyadır ve Git'e eklenmez.
**Üretim sırrı veya API anahtarı repository'ye yazılmaz.**

### Komut satırından ilk doğrulama

```bat
gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

```bash
./gradlew testDebugUnitTest assembleDebug lintDebug
```

Debug APK `app/build/outputs/apk/debug/` altında üretilir.

### Build türleri

| Tür | API adresi | Kimlik | Not |
|---|---|---|---|
| `debug` | `http://localhost:8090/` | `shared-key` | QA mock backend'e gerçek HTTP; cleartext yalnız `localhost`/`127.0.0.1` için açık |
| `staging` | `api.url.staging` | Play Integrity | Ayrı `applicationId` son eki (`.staging`) — aynı cihazda yan yana kurulabilir |
| `release` | `api.url.production` | Play Integrity | R8 kod+kaynak küçültme, cleartext kapalı, SPKI pinleme zorunlu |

Adresler ve pinler **kaynak kodda tutulmaz**; `local.properties` ya da ortam
değişkeninden okunur. Adres tanımlı değilken yer tutucu `https://api.invalid/`
kullanılır — geçersiz bir TLD bilinçli seçilmiştir: yanlışlıkla ağa çıkan bir
build çözünürlük aşamasında düşer, gerçek bir adrese sessizce bağlanmaz.

---

## Build ve test

### Hızlı komutlar

| Amaç | Windows | macOS/Linux |
|---|---|---|
| Unit test | `gradlew.bat testDebugUnitTest` | `./gradlew testDebugUnitTest` |
| Backend testleri | `gradlew.bat :backend:test` | `./gradlew :backend:test` |
| Debug APK | `gradlew.bat assembleDebug` | `./gradlew assembleDebug` |
| Release APK | `gradlew.bat assembleRelease` | `./gradlew assembleRelease` |
| Lint | `gradlew.bat lintDebug` | `./gradlew lintDebug` |
| Unit coverage | `gradlew.bat createDebugUnitTestCoverageReport` | `./gradlew createDebugUnitTestCoverageReport` |
| Görsel regresyon | `gradlew.bat :app:verifyRoborazziDebug` | `./gradlew :app:verifyRoborazziDebug` |
| Altın görüntüleri yenile | `gradlew.bat :app:recordRoborazziDebug` | `./gradlew :app:recordRoborazziDebug` |
| Cihaz testleri (GMD) | `gradlew.bat ciPixel8DebugAndroidTest` | `./gradlew ciPixel8DebugAndroidTest` |
| QA önkoşulları | `gradlew.bat devUp` | `./gradlew devUp` |

> [!IMPORTANT]
> **Yeşil CI "doğrulandı" demek değildir.** `build-test-lint` yalnız
> `testDebugUnitTest` + görsel regresyon + `lintDebug` + `assembleDebug` koşar.
> `assembleRelease` (R8/shrinker kırılmaları) ve `Device Tests` nightly'dedir
> ve **required check değildir** — merge'i bloklamaz. Ayrıntı:
> [`CLAUDE.md`](CLAUDE.md) § "Yeşil CI doğrulandı demek değildir".

### Son kayıtlı kalite durumu

**4 Eylül 2026** itibarıyla, [`TEST_LOG.md`](TEST_LOG.md) kayıtlarından:

| Kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ **525 test** — 521 geçti, 4 atlandı, 0 başarısız |
| `:backend:test` | ✅ **359 test** — 347 geçti, 12 atlandı, 0 başarısız |
| `:shared:test` | ✅ **7/7** |
| Cihaz testleri (`ciPixel8` GMD) | ✅ **58/58**, son yeşil 2 Eylül 2026 |
| Görsel regresyon (Roborazzi) | ✅ 136 altın görüntü, her PR'da doğrulanıyor |
| Android Lint | ✅ 0 hata politikası |
| Release derlemesi (R8) | ✅ Nightly `release-build` işinde |
| TestSprite kontrat senaryoları | 16 senaryo (`TC001`–`TC016`) — son koşu sonuçları [`TEST_LOG.md`](TEST_LOG.md)'de |
| QA mock kontrat testleri (Node) | ✅ Her PR'da `build-test-lint` içinde |

**Atlanan 12 backend testi:** `RedisQuotaStoreIntegrationTest` (10 — yerelde
Redis yok, CI'da servis konteyneriyle koşuyor) ve `LiveModelEvalTest` /
`LiveRecognitionEvalTest` (2 — canlı model anahtarı gerektirir, elle tetiklenir).
Bu depoda **çalıştırılmamış test başarılı sayılmaz**; atlanan her test nedeniyle
birlikte `TEST_LOG.md`'ye yazılır.

Coverage raporu: `app/build/reports/coverage/test/debug/index.html`

> [!NOTE]
> Toplam coverage; Hilt/Room tarafından üretilen ve cihaz gerektiren yolları da
> içerir. Tek başına toplam yüzde yerine kritik domain ve repository kurallarının
> kapsanması kalite ölçütü olarak kullanılır.

---

## Kalite kapıları

Bu projede kalite bir kontrol listesi değil, **koda bağlı kapılardır.** Aşağıdaki
kuralların her biri bir testtir: ihlal edildiğinde derleme veya PR doğrulaması
kırmızıya döner. Bu bölüm projenin en ayırt edici tarafıdır.

| Kapı | Neyi engeller | Nerede |
|---|---|---|
| **Erişilebilirlik** ([ADR-0013](docs/adr/0013-erisilebilirlik-kapisi.md)) | Etiketsiz düğme, 48dp altı dokunma hedefi, duyurulmayan durum, sessizce kırpılan metin, kelime ortasından sarma, aynı adın birden çok yerde geçmesi | `ScreenA11yTest` |
| **Adaptif düzen** ([ADR-0015](docs/adr/0015-adaptif-duzen-ve-buyuk-ekran.md)) | Yatay kırpılma, okunmayacak kadar geniş içerik, kaybolan eylem — **7 pencere profilinde**: 320dp mdpi telefondan 1280dp tablete, yatay + %200 yazı ve katlanabilir dahil | `AdaptiveLayoutTest` |
| **Görsel regresyon** ([ADR-0012](docs/adr/0012-gorsel-regresyon-araci-ve-matris.md)) | Tasarım dilinin sessizce bozulması — 17 ekran × dil × tema × yazı ölçeği | `ScreenScreenshotTest` |
| **Kontrast** | Marka paletinin WCAG AA'nın altına düşmesi | `ThemeColorSchemeTest` |
| **Yalnız renkle anlam** | Bilginin tek sinyalinin renk olması | `ColorIsNotTheOnlySignalTest` |
| **Katman sınırı** ([ADR-0017](docs/adr/0017-kademeli-modulerlesme-ve-convention-pluginleri.md)) | `presentation → data` gibi ters bağımlılık | `LayerDependencyTest` |
| **Ağ güvenliği** ([ADR-0016](docs/adr/0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md)) | Cleartext'in açılması, pinsiz üretim derlemesi, süresi geçmiş pin | `NetworkSecurityConfigTest`, `CertificatePinningTest`, `PinExpirationTest` |
| **Manifest güvenliği** | Beklenmeyen izin, dışa açılan bileşen | `ManifestSecurityTest` |
| **Gizlilik politikası ↔ kod** | Politikadaki sayının (geçmiş sınırı, görsel kenarı) koddan sapması, "analitik yok" taahhüdünün bozulması | `PrivacyPolicyClaimsTest` |
| **Data Safety tutarlılığı** | Play beyanının politikayla çelişmesi | `DataSafetyConsistencyTest` |
| **Veri silme kapsaması** | "Tüm verilerimi sil"in yeni bir tabloyu atlaması | `UserDataDeletionCoverageTest` |
| **Süreç ölümü** | Kullanıcının yazdığının süreç ölümünde kaybolması | `ProcessDeathCoverageTest`, `SavedStateCodecTest` |
| **Toolchain tutarlılığı** | `libs.versions.toml`, `gradle-wrapper.properties` ve `TEST_LOG.md` tablosunun ayrışması | `ToolchainVersionConsistencyTest` |
| **Tanıma istemi sürümü** | İstem metninin değişip `PROMPT_VERSION`'ın sabit kalması (kalite düşüşü prompt'a atfedilemez olur), taşıyıcı maddelerin sessizce düşmesi, istemin şemada olmayan bir alanı istemesi | `RecognitionPromptVersionGateTest` |
| **Mağaza metni** | Play karakter sınırlarının aşılması, varlık boyutlarının kurallara uymaması | `StoreListingTest`, `StoreAssetSpecTest` |
| **Lisans denetimi** | İzin verilen lisans listesi dışında bir bağımlılığın APK'ya girmesi | `aboutlibraries` strict mode |
| **Kontrat paritesi** | QA mock ile üretim BFF'inin farklı hata kodu üretmesi | `ContractParityTest`, `OpenApiContractTest` |
| **Kapıların kendi kapıları** | Kapının kendisinin sessizce hiçbir şey ölçmemesi | `A11yAuditSelfTest`, `AdaptiveAuditSelfTest`, `ScreenGateCoverageTest`, `CiTestCoverageTest` |

Son satır bilinçlidir: bu depoda **bir kapının bozulduğunu fark eden ikinci bir
kapı** vardır. 2 Eylül 2026'da erişilebilirlik kapısının sıfır genişlikte metin
ölçtüğü böyle bulundu.

### CI/CD

GitHub Actions altı workflow koşar (tek kaynak: [`docs/ci-cd.md`](docs/ci-cd.md)):

| Workflow | Tetikleyici | Ne yapar |
|---|---|---|
| **PR Validation** | Her PR + `develop`/`main` push | `testDebugUnitTest` · coverage · **görsel regresyon** · `lintDebug` · `assembleDebug` · QA mock kontrat testleri |
| **Security Scan** | PR + push + haftalık | gitleaks sır taraması; zafiyetler Dependabot ile |
| **Device Tests** | Nightly + `workflow_dispatch` | GMD emülatöründe instrumented koşu (`ciPixel8`) + **`assembleRelease`** (R8) |
| **Screenshot Record** | Elle | Altın görüntüleri yeniden kaydeder ve commit'ler |
| **Backend Deploy** | Elle / etiket | BFF dağıtımı |
| **Release** | Elle / etiket | Sürüm çıktıları |

`main` ve `develop` korumalıdır: doğrudan push kapalı, PR + yeşil CI
(`build-test-lint`, `gitleaks`) zorunludur.

---

## QA mock backend

`qa/mock-backend/server.mjs`, gerçek backend gelmeden API sözleşmesini test etmek
için kullanılan **bağımlılıksız** bir Node.js fikstürüdür. Ürün backend'i
**değildir**, gerçek AI çağrısı yapmaz ve gerçek secret içermez.

Normalde elle çalıştırmaya gerek yoktur: `installDebug` (Android Studio ▶ Run) ve
`connectedDebugAndroidTest`, backend ayakta değilse **otomatik başlatır**
(`startQaMockBackend`, log: `build/qa-mock-backend.log`) ve bağlı cihazlarda
**`adb reverse`'ü otomatik kurar** (`adbReverseQaMock`).

```bash
gradlew.bat devUp          # önkoşulları elle kur
node qa/mock-backend/server.mjs   # elle başlat (isteğe bağlı)
```

Servis `8090` portunu dinler:

| Metot | Endpoint | Amaç |
|---|---|---|
| `GET` | `/health` | Sağlık kontrolü |
| `POST` | `/api/v1/recipes/generate` | Yapılandırılmış fake tarif kontratı |
| `POST` | `/api/v1/ingredients/recognize` | Güven skorlu fake malzeme adayları |

`/api/v1/*` istekleri yalnız QA amacıyla `X-API-Key: dev-mock-key` başlığını
bekler. Bu değer **kasıtlı olarak açık bir mock anahtardır** ve üretimde
kullanılamaz.

Android istemcisi debug'da `http://localhost:8090/` adresine bağlanır;
`adb reverse` ile bu port host makineye yönlenir — `10.0.2.2` bazı emülatör ağ
yığınlarında güvenilmez olduğu için bilinçli tercihtir.

Mock **silinmez**: TestSprite kontrat koşusu ve deterministik hata simülasyonları
(`X-Debug-Simulate`) ona bağlıdır. Üretim BFF'i onunla birebir aynı hata
kodlarını üretmek zorundadır; parite `ContractParityTest` ile korunur.

---

## Üretim backend'i (BFF)

Kotlin/Ktor servisi ([`backend/`](backend/), [ADR-0006](docs/adr/0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md)).
İstemci hiçbir zaman doğrudan model sağlayıcısına konuşmaz.

**Yapar:** kimlik doğrulama (Play Integrity attestation + isteğe bağlı Google ID
token), çağıran başına kısa ve uzun pencereli kota, istek doğrulama, prompt
injection guardrail'leri, içerik güvenliği reddi, kişisel veri sızdırmayan
loglama, maliyet raporlama, gerçek LLM çağrısı (varsayılan model
`gemini-3.8-flash`), yanıt şema doğrulaması ve kontrollü onarım.

### Endpoint'ler

| Metot | Yol | Not |
|---|---|---|
| `GET` | `/health` | Kimlik doğrulaması istemez; `quotaMode` alanı paylaşılan sayaç durumunu bildirir |
| `POST` | `/api/v1/auth/nonce` | Bütünlük belirteci için nonce |
| `POST` | `/api/v1/auth/token` | Kısa ömürlü erişim belirteci takası ([ADR-0008](docs/adr/0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md)) |
| `POST` | `/api/v1/recipes/generate` | Yapılandırılmış tarif üretimi |
| `POST` | `/api/v1/ingredients/recognize` | Multimodal malzeme tanıma |

Hata biçimi: `{ "error": { "code", "message" } }`. 400 doğrulama kodları
[`ValidationCode`](shared/src/main/kotlin/com/fridgewizard/shared/contract/ValidationCode.kt)
içinde istemciyle **ortak** tanımlıdır — sapma sessiz kırılma üretir, bu yüzden
`:shared` modülünde tek kaynaktan gelir.

### Yapılandırma

`FRIDGE_WIZARD_API_KEY` zorunludur; yoksa servis **bilerek açılmaz** (sır kaynak
kodda tutulmaz).

```bash
FRIDGE_WIZARD_API_KEY=local-dev-key ./gradlew :backend:run
```

| Ortam değişkeni | Varsayılan | Açıklama |
|---|---:|---|
| `FRIDGE_WIZARD_API_KEY` | — | **Zorunlu.** İstemci paylaşılan anahtarı |
| `PORT` | `8080` | Dinlenen port |
| `RATE_LIMIT_REQUESTS` | `30` | Kısa pencere başına istek üst sınırı |
| `RATE_LIMIT_WINDOW_SECONDS` | `60` | Kısa kota penceresi |
| `ACCOUNT_QUOTA_REQUESTS` | *(kapalı)* | Hesaba bağlı uzun pencereli kota ([ADR-0022](docs/adr/0022-uzun-pencereli-kota-hesaba-baglanir.md)) |
| `AUTH_TOKEN_TTL_SECONDS` | `900` | Erişim belirteci ömrü |

Modül **hosting'e özgü hiçbir SDK içermez** (ADR-0006 Karar 5).

Belgeler: [dağıtım hedefi](docs/adr/0009-backend-dagitim-hedefi.md) ·
[paylaşılan kota sayacı](docs/adr/0018-paylasilan-kota-sayaci.md) ·
[API sözleşmesi](docs/api/openapi.yaml) ·
[sırlar ve rotasyon](docs/backend-secrets.md) ·
[kota işletimi](docs/backend-quota.md) ·
[izleme ve bütçe](docs/backend-monitoring.md)

> [!WARNING]
> Kota bir **maliyet kontrolüdür.** Paylaşılan bir sayaç (Redis) sağlanmadığı
> sürece dağıtım tek örnekle çıkmalıdır (`max-instances=1`): yatay ölçekleme,
> etkin kotayı örnek sayısıyla çarpar ve bu doğrudan faturaya yazılır
> (issue #82, ADR-0018).

---

## Güvenlik ve gizlilik

- **İstemcide üretim anahtarı yok.** AI anahtarları Android istemcisine eklenmez;
  güvenli backend proxy kullanılır. `local.properties` ve yerel secret dosyaları
  Git dışında tutulur. QA anahtarı `dev-mock-key` yalnız yerel, deterministik
  kontrat fikstürüne aittir.
- **Cleartext her ortamda kapalı.** Ağ güvenliği politikası tek dosyada toplanır:
  `network_security_config.xml` varyant başına build zamanında üretilir
  (ADR-0016). Debug'da yalnız `localhost` ve `127.0.0.1` muaftır — QA mock
  backend içindir, tüm konaklara değil.
- **Sertifika pinleme.** Üretim/staging trafiği sunucunun açık anahtarına (SPKI)
  pinlenir. Pinler kaynak kodda tutulmaz; **en az bir çevrimdışı yedek pin** ve
  `expiration` tarihi zorunludur. Pin doğrulaması başarısız olursa istek
  **yeniden denenmez** ve kullanıcıya ham SSL istisnası değil, ayrı bir "güvenli
  bağlantı doğrulanamadı" mesajı gösterilir. Rotasyon prosedürü:
  [`docs/pin-rotasyon-runbook.md`](docs/pin-rotasyon-runbook.md).
- **Fotoğraf saklanmaz.** Yalnız o analiz süresince bellekte tutulur; politika ile
  kod arasındaki tutarlılık `PrivacyPolicyClaimsTest` ile denetlenir.
- **Analitik ve reklam yok.** Çökme/ANR izleme SDK'sızdır — Play Console vitals
  ([ADR-0020](docs/adr/0020-cokme-anr-izleme-araci.md)). Loglarda token, görsel,
  prompt veya kişisel veri bulunmaz.
- **Hesap zorunlu değil.** Google ile giriş isteğe bağlıdır ve hiçbir işlevi
  kilitlemez; ad, telefon ya da konum hiçbir durumda istenmez (ADR-0021).
- **Tek dokunuşla silme.** Ayarlar → **Verileri yönet** ile tüm yerel kullanıcı
  verisi (kayıtlı tarifler, geçmiş, kiler, alışveriş listesi, tercihler) geri
  alınamazlık uyarılı onayla tek işlemde silinir.
- **Yasal veri.** Market verisi scraping varsayımıyla alınmaz; kullanım hakkı
  belgelenmemiş fiyat üretimde gösterilmez.
- **Tıbbi tavsiye değildir.** Bu uygulama tıbbi veya diyetetik tavsiye vermez;
  AI sonucu alerjen güvenliği garantisi değildir.

Gizlilik politikası: [TR](docs/gizlilik-politikasi.md) · [EN](docs/privacy-policy.md)

### Güvenlik açığı bildirimi

> [!IMPORTANT]
> Bir güvenlik açığı bulduysanız **herkese açık issue açmayın.**

Bildirim [GitHub Private Vulnerability Reporting](https://github.com/AsirCan/fridge-wizard/security/advisories/new)
üzerinden yapılır; rapor yalnız depo sahiplerine görünür. (Depo şu an `private`;
bu özellik yalnız public depolarda etkinleştirilebildiği için anahtar depo
herkese açıldığında açılır.)

Kapsam, desteklenen sürümler, yanıt SLA'i (**72 saat içinde ilk yanıt**) ve
sorumlu ifşa politikası: **[`SECURITY.md`](SECURITY.md)**. Operasyonel müdahale
adımları: [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md).

---

## Bilinen sınırlar

Bu bölüm **ölçülmüş** kusurları listeler; tahmin değildir. Ayrıntılı analiz ve
çözüm yaklaşımları: [`IYILESTIRILMESI_GEREKENLER.md`](IYILESTIRILMESI_GEREKENLER.md).

| Sınır | Ölçüm | Durum |
|---|---|---|
| **Tanıma gecikmesi** | p95 **27,5 saniye** (3 Eyl 2026 canlı koşu) | Streaming yanıt ve düşünme bütçesi ayarı planlanıyor |
| **Sağlayıcı kararsızlığı** | 5 çağrının **4'ü HTTP 503** aldı | Yeniden deneme eklendi; çoklu sağlayıcı fallback planlanıyor |
| **Ücretsiz katman kotası** | HTTP 429 — günlük 20 istek sınırı | Ücretli katman + Redis sayacı ürün sahibi kararında |
| **Tanıma doğruluğu** | **Hiç ölçülmedi** — altın veri seti ve precision/recall yöntemi yok | Faz 3 çıkış kapısı |
| **Cihaz üstü ön filtre** | Yok — boş duvar fotoğrafı da buluta gidiyor | ADR-0019 Karar 5'te kabul edildi, kodlanmadı |
| **Konumsal eşleme** | Model "neresi domates" demiyor; bounding box yok | Halüsinasyon doğrulaması için planlanıyor |
| **Miktar tahmini** | 2D fotoğraftan hacim/ağırlık güvenilmez | Kategorik doluluk + kullanıcı seçimine devretme planlanıyor |
| **Market fiyat karşılaştırma** | Yasal veri sağlayıcı yok | Sağlayıcı bulunmazsa kapsam dışı |
| **TalkBack uçtan uca yürüyüş** | Kapı ölçemez — **elle**, gerçek cihazda gerekir | issue #15 |
| **Kenar boşlukları (çentik, yan ray)** | Robolectric'te sıfırdır; kapı ölçemez | issue #26 |

---

## Yol haritası

Ayrıntılı iş paketleri, kabul ölçütleri, riskler ve çıkış kapıları için
[`ROADMAP.md`](ROADMAP.md) esas alınır.

| Faz | Kapsam | Durum |
|---:|---|---|
| 1 | Kotlin, Compose, Material 3, TR/EN, build temeli | ✅ Tamamlandı |
| 2 | Clean Architecture, MVI, Hilt, Room, DataStore, network | ✅ Tamamlandı |
| 3 | Kamera, galeri, ön işleme, malzeme tanıma | 🟡 Akış hazır; **doğruluk ölçümü** çıkış kapısını bekliyor |
| 4 | Güvenli backend ve AI tarif motoru | 🟡 BFF ve LLM entegrasyonu yazıldı ve canlı koştu; kalite eşikleri ölçülmedi |
| 5 | Design system, ekranlar ve navigasyon | ✅ 13 rota, erişilebilirlik/adaptif/görsel kapılar aktif |
| 6 | Alışveriş listesi ve koşullu fiyat pilotu | 🟡 Liste hazır; fiyat pilotu sağlayıcıya bağlı |
| 7 | Test, performans, güvenlik ve Play yayını | 🟡 Kalite temeli kurulu; Play yayını ⛔ planlanmıyor |

### Yakın dönem öncelikleri

- [ ] Tanıma doğruluğu için altın veri seti ve precision/recall ölçüm yöntemi.
- [ ] Cihaz üstü ML Kit ön filtresi (ADR-0019 Karar 5).
- [ ] Tanıma uç noktası için ayrı gecikme alarm eşiği.
- [ ] Ücretli LLM katmanı ve Redis kota sayacının sağlanması.
- [ ] Üretim API adresi, pin değerleri ve release signing anahtarları.
- [ ] Gizlilik politikasının yayına alınması ve uygulama içinden bağlanması.

### MVP dışında veya koşullu kapsam

- iOS ve web istemcileri.
- Sosyal ağ ve kullanıcılar arası tarif paylaşımı.
- Otomatik market siparişi veya ödeme.
- Geniş ülke/market kapsamı.
- Tıbbi beslenme tavsiyesi veya kalori doğruluğu garantisi.
- Görselden yüzde yüz doğru gramaj ya da son kullanma tarihi tespiti.
- Yasal veri sağlayıcı bulunamazsa fiyat karşılaştırma.

---

## Üretime hazırlık kriterleri

Aşağıdaki kontrol listesi tamamlanmadan proje "production-ready" olarak
işaretlenmemelidir.

> [!NOTE]
> Mağaza yayını planlanmadığı için Play'e özgü maddeler (imzalı AAB, store
> listing, internal testing, go/no-go) açık kalacaktır; liste referans olarak
> korunuyor.

<details>
<summary><b>Ürün</b></summary>

- [x] Tarama → doğrulama → tarif → kaydetme/liste akışı uçtan uca çalışıyor.
- [x] Tüm kritik loading, empty, error, offline ve permission durumları tasarlandı.
- [ ] TR/EN içerik ve kullanıcı güvenliği metinleri ürün sahibi tarafından onaylandı.
- [ ] Fiyat özelliği varsa sağlayıcı, ülke/market kapsamı ve veri güncellik politikası onaylandı.

</details>

<details>
<summary><b>Backend ve AI</b></summary>

- [x] Üretim BFF'i kimlik doğrulama, rate limit, quota ve secret yönetimi sağlıyor.
- [ ] Kota sayacı paylaşılan bir depoda (`/health` → `quotaMode: shared`); yoksa `max-instances=1` (ADR-0018).
- [x] APK/AAB içinde üretim API anahtarı bulunmadığı doğrulandı.
- [x] Prompt ve JSON Schema sürümleniyor.
- [x] Bozuk AI yanıtı, timeout, quota ve prompt-injection senaryoları test edildi.
- [ ] TR/EN altın veri setinde kalite, maliyet ve p95 gecikme eşikleri karşılandı — **p95 27,5 sn ölçüldü, eşik karşılanmadı**.
- [x] Alerjen ve gıda güvenliği riskleri için ürün metni ve guardrail'ler doğrulandı.

</details>

<details>
<summary><b>Android kalite</b></summary>

- [x] Unit, repository, Room migration, Compose UI ve navigation testleri geçiyor.
- [x] Kamera/Photo Picker instrumented testleri cihazda çalışıyor (GMD `ciPixel8`).
- [x] Kritik uçtan uca senaryolar blocker/critical hata olmadan geçiyor.
- [x] Macrobenchmark ve Baseline Profile eklendi (issue #13).
- [ ] Başlangıç, frame time, bellek, ağ ve batarya profillendi.
- [ ] Düşük/orta segment cihazlarda OOM, ANR ve rotasyon testleri tamamlandı.
- [x] 48dp hedefler, etiketler ve büyük font: her PR'da otomatik denetleniyor (ADR-0013).
- [x] Kontrast: marka paleti WCAG AA'ya karşı testle kilitlendi.
- [ ] TalkBack ile uçtan uca yürüyüş ve focus sırası doğrulandı — **elle**, gerçek cihazda; kapı bunu ölçemez (issue #15).
- [x] Büyük ekran ve landscape: 320dp'den 1280dp'ye 7 pencere profilinde her PR'da denetleniyor (ADR-0015).
- [ ] Kenar boşlukları (çentik, yan gezinme çubuğu) gerçek cihazda doğrulandı (issue #26).

</details>

<details>
<summary><b>Güvenlik ve gizlilik</b></summary>

- [x] Secret taraması CI'da her PR/push'ta ve haftalık koşuyor (gitleaks).
- [x] Bağımlılık zafiyet taraması sürekli (Dependabot alerts + haftalık sürüm güncellemeleri).
- [x] Production cleartext trafiği kapalı; politika `network_security_config.xml`'de ve testle sabit (ADR-0016).
- [x] Sertifika pinning altyapısı kurulu: SPKI pin-set + zorunlu yedek pin + rotasyon runbook'u. Pin **değerleri** servis dağıtıldığında girilir.
- [x] Güvenlik açığı bildirim politikası tanımlı: kapsam, kanal, 72 saatlik SLA, sorumlu ifşa (`SECURITY.md`).
- [ ] GitHub Private Vulnerability Reporting anahtarı açık — **depo herkese açılana kadar açılamaz**.
- [x] Görsel saklama/silme politikası uygulama davranışıyla aynı (issue #9).
- [x] Loglarda token, görsel, prompt veya kişisel veri bulunmuyor.
- [x] Yedekleme ve yerel hassas veri politikası gözden geçirildi (açık allowlist).
- [x] Gizlilik politikası TR/EN yazıldı ve **koda bağlandı** (`PrivacyPolicyClaimsTest`).
- [ ] Gizlilik politikası **yayında**: künye alanları dolduruldu, kalıcı URL alındı, Play Console'a girildi (issue #9, #8).
- [ ] Uygulama içinden politikaya tek dokunuşla erişim — URL alınana kadar bağlanamaz.
- [x] Play Data Safety formu politikayla çapraz kontrol edildi (`DataSafetyConsistencyTest`).

</details>

<details>
<summary><b>Release ve operasyon</b></summary>

- [ ] Production API URL'si ve ortam yönetimi tamamlandı.
- [x] Release signing ve Play App Signing prosedürü hazır (`docs/release-signing.md`).
- [x] R8, minification ve resource shrinking etkin ve testli; CI'da `assembleRelease` koşuyor (issue #132).
- [ ] İmzalı release AAB smoke testten geçti.
- [ ] Store listing tamam: metinler ve ekran görüntüleri hazır (`docs/store-listing.md`, `StoreScreenshotGenerator`). Kalan: 512×512 ikon, 1024×500 öne çıkan görsel, uygulama adı çakışma taraması.
- [x] Crash/ANR ve backend gözlemlenebilirliği gizlilik değerlendirmesiyle karara bağlandı (ADR-0020). Kalan: internal testing kanalında vitals doğrulama koşusu.
- [x] Rollout durdurma, feature flag ve incident sorumluluğu yazılı (`docs/yayin-kanallari.md`, `docs/rollout-izleme.md`).
- [ ] Internal/closed testing ve Play pre-launch kritik bulguları tamamlandı.
- [ ] Yazılı go/no-go onayı alındı (şablon: `docs/yayin-kanallari.md`).

</details>

---

## Kalite yaklaşımı

### Definition of Ready

Bir iş geliştirmeye alınmadan önce:

- Kullanıcı değeri, kapsam ve kabul ölçütleri açık olmalıdır.
- UI işi için davranış/wireframe onayı bulunmalıdır.
- API, veri ve hata durumları tanımlanmalıdır.
- Localization ve erişilebilirlik gereksinimleri belirlenmelidir.
- Gizlilik, maliyet ve yasal riskler kaydedilmelidir.

### Definition of Done

Bir iş tamamlandığında:

- Kabul ölçütlerini karşılayan kod hazırlanmıştır.
- İlgili unit/UI/integration testleri eklenmiş ve **gerçekten çalıştırılmıştır**.
- TR/EN kaynakları tamamdır; kullanıcıya görünen hard-coded metin yoktur.
- Loading, error, empty, offline ve erişilebilirlik davranışları ele alınmıştır.
- Veri akışı ve loglar gizlilik ilkelerine uygundur.
- ADR, `ROADMAP.md`, `TEST_LOG.md` ve bu README gerekiyorsa güncellenmiştir.
- Review bulguları kapanmış ve ürün davranışı onaylanmıştır.

### Temel ürün metrikleri

Alfa/beta verisiyle hedef değerleri kesinleştirilecek metrikler:

- Kamera başlatma ve başarılı görsel yakalama oranı.
- Tarama teknik başarı oranı ile p50/p95 süresi.
- Malzeme başına kullanıcı düzeltme, silme ve ekleme oranı.
- Tarif şema doğrulama ve üretim başarı oranı.
- Tarif üretim p50/p95 gecikmesi ve başarılı istek başı maliyet.
- Tarif kaydetme ve alışveriş listesine ekleme oranı.
- Fiyat eşleştirme kapsamı ve veri güncelliği.
- Crash-free users, ANR oranı ve başlangıç süresi.

Crash/ANR izleme aracı karara bağlandı: SDK yok, Play Console vitals (ADR-0020) —
rıza adımı gerekmiyor, Data Safety beyanına yeni veri türü eklenmiyor.
**Analitik** aracı hâlâ ayrı ürün/gizlilik onayı gerektirir.

---

## README bakım rehberi

> [!IMPORTANT]
> Bu README yaşayan bir proje belgesidir. Bir özellik tamamlandığında yalnız
> kodu değil, aşağıdaki ilgili alanları da **aynı değişiklik içinde** güncelleyin.

### Her özellik değişikliğinde

- [ ] Üstteki **durum tablosu** ve "son doğrulanan durum" tarihini güncelle.
- [ ] **Özellik matrisi** içindeki durum etiketini değiştir.
- [ ] Kullanıcı/veri akışı değiştiyse Mermaid diyagramını güncelle.
- [ ] Yeni veya değişen iş kuralını **Algoritmalar** bölümüne ekle.
- [ ] Yeni bağımlılık veya SDK sürümünü **Teknoloji yığını** bölümüne yansıt (kapı: `ToolchainVersionConsistencyTest`).
- [ ] Yeni paket/modül varsa **Proje yapısı** bölümünü güncelle.
- [ ] Yeni bir kapı eklediyse **Kalite kapıları** tablosuna yaz.
- [ ] Çalıştırılan testleri ve gerçek sonuçları `TEST_LOG.md` ile birlikte güncelle; **Son kayıtlı kalite durumu** tablosunu eşitle.
- [ ] Yol haritası fazını ve yakın dönem checklist'ini güncelle.
- [ ] Ölçülmüş yeni bir sınır çıktıysa **Bilinen sınırlar** tablosuna ekle.
- [ ] Yeni bir ekran geldiyse altın görüntüyü kaydet ve gerekiyorsa galeriye ekle.

### Özellikle güncellenecek yer tutucular

- **Tanıma doğruluğu ölçüldüğünde:** precision/recall sonuçları, eşik doğrulaması ve Faz 3 çıkış kapısı.
- **Üretim BFF'i dağıtıldığında:** API kurulumu, pin değerleri, OpenAPI bağlantısı ve `quotaMode: shared` durumu.
- **Fiyat sağlayıcısı bulunursa:** birleştirme kuralları, güncellik politikası ve fiyat formülü testleri.

Belge güncellenirken planlanan bir özellik "hazır" gibi yazılmamalı;
`✅ Hazır`, `🟡 Kısmi`, `⏳ Planlandı`, `⚠️ Koşullu` ve `⛔ Planlanmıyor` ayrımı korunmalıdır.

---

## Katkı ve lisans

Branch politikası, commit biçimi, PR süreci ve code review sahipliği tanımlıdır —
tek kaynak: **[`CONTRIBUTING.md`](CONTRIBUTING.md)**.

| Süreç | Kaynak |
|---|---|
| Branch modeli ve günlük akış | [`CONTRIBUTING.md`](CONTRIBUTING.md) |
| CI pipeline'ları ve branch protection | [`docs/ci-cd.md`](docs/ci-cd.md) |
| Issue şablonları (hata / özellik / teknik borç) | [`.github/ISSUE_TEMPLATE/`](.github/ISSUE_TEMPLATE/) |
| PR şablonu ve kontrol listesi | [`.github/pull_request_template.md`](.github/pull_request_template.md) |
| Review sahipliği | [`.github/CODEOWNERS`](.github/CODEOWNERS) |
| Mimari karar süreci (ADR) | [`docs/adr/README.md`](docs/adr/README.md) |
| Tasarım iş akışı | [`docs/design/workflow.md`](docs/design/workflow.md) |
| Güvenlik açığı bildirimi ve müdahale | [`SECURITY.md`](SECURITY.md) · [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md) |

> [!NOTE]
> Proje geliştirme aşamasındadır; **harici katkı henüz alınmamaktadır.** Güvenlik
> açığı bildirim süreci tanımlıdır ([`SECURITY.md`](SECURITY.md)); davranış
> kuralları (Code of Conduct) depo herkese açılmadan önce eklenecektir.

### Lisans

Proje kodları **MIT Lisansı** ile sunulmaktadır — [`LICENSE`](LICENSE).

Kullanılan üçüncü parti açık kaynak kütüphanelere uygulama içindeki
**Ayarlar → Açık kaynak lisanslarını göster** menüsünden ulaşabilirsiniz.
Bağımlılık ve varlık lisanslarının denetimi [`docs/licenses.md`](docs/licenses.md)
belgesindedir: son tam denetimde (8 Ağustos 2026) APK'ya giren **170 kütüphanenin
tamamı izin verici lisanslıydı** (Apache-2.0 / MIT / BSD-3-Clause), copyleft
bağımlılık yoktu. Denetim tek seferlik değildir — izin verilen lisans listesi
dışında bir bağımlılık eklenirse **derleme kırılır**.

---

<div align="center">

**Buzdolabı Sihirbazı** / *Fridge Wizard*

`com.fridgewizard.app` · `1.0.0` · Android 7.0+ (API 24) · MIT

[Yol haritası](ROADMAP.md) ·
[Test günlüğü](TEST_LOG.md) ·
[Mimari kararlar](docs/adr/) ·
[Güvenlik](SECURITY.md) ·
[Katkı](CONTRIBUTING.md)

</div>
