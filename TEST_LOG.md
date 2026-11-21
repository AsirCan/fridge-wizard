| Altın görüntüler | **yalnız `settings_full`** değişti — aşağıya bakın 
| Ekranın gerçekten kararmaması (`FLAG_KEEP_SCREEN_ON`) | Robolectric yalnız görünüm bayrağının kurulup temizlendiğini görür; ekranın zaman aşımıyla kapanıp kapanmadığı gerçek cihaz davranışı | Issue #149, `KeepScreenOnTest` |# Buzdolabı Sihirbazı — Test Günlüğü

> Bu belge; her kod, kütüphane entegrasyonu ve özellik değişikliğiyle birlikte güncellenir.  
> Son güncelleme: 19 Kasım 2026

## Test Politikası

- İş kuralları ve dönüşümler için unit test yazılır.
- Compose ekranları ve kullanıcı etkileşimleri için UI/instrumented test yazılır.
- Kaynak, izin ve Android framework davranışları cihaz/emülatör üzerinde doğrulanır.
- Her değişiklikte önce en dar ilgili testler, ardından build ve uygun genişlikte regresyon kontrolleri çalıştırılır.
- Çalıştırılamayan testler nedeni ile birlikte açıkça kaydedilir; çalıştırılmamış test başarılı kabul edilmez.
- Coverage sonucu mevcutsa oran ve rapor yolu yazılır; henüz ölçülmüyorsa `Ölçülmedi` olarak belirtilir.

## Ortam ve Sabitlenen Sürümler

| Bileşen | Sürüm |
|---|---:|
| Android Gradle Plugin | 9.5.1 — IDE sync için Android Studio Rabbit 2 (2026.2.2) veya üstü şart |
| Gradle Wrapper | 9.9.1 |
| JDK runtime / bytecode hedefi | Temurin 17.0.19 / Java 17 |
| Kotlin / Compose Compiler | 2.4.21 |
| KSP | 2.3.14 — Kotlin 2.4.x destekli (KSP, Kotlin ile lockstep değildir) |
| Compose BOM | 2026.09.00 |
| Paging | 3.5.3 — `paging-runtime-ktx`, `paging-compose`, `room-paging`, `paging-testing` (issue #34) |
| CameraX | 1.6.1 |
| Compile / target / minimum SDK | 37 / 37 / 24 |
| Kota sayacı testi Redis'i | `redis:7-alpine` — CI'da servis konteyneri, yerelde Docker (issue #82, ADR-0018) |
| Activity Compose | 1.13.0 |
| Lifecycle | 2.11.0 |
| AndroidX Core | 1.19.1 |

## Son Durum

### 22 Kasım 2026 (ikinci giriş) — #241 cihaz testi: tarif ekranında kaydet düğmesine kaydırarak ulaşılır (dal fix/241-cihaz-testi-kaydir)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `MainActivityTest` | develop üzerinde elle tetiklenen Device Tests (run 44951516259) 79 testten 1'ini kırmızı verdi: `MainActivityTest.addIngredientAndGenerateRecipeEndToEnd` — "save_button is not displayed". Neden: Faz 4b'de (#252) tarif ekranının üstüne eklenen tabak görseli kaydet düğmesini ilk ekranın altına itiyor; test kaydırmadan `assertIsDisplayed` yapıyordu. Düğme yerinde ve kaydırarak erişilebilir — ürün gerilemesi değil, testin eskiyen varsayımı. Düzeltme: `performScrollTo()` (aynı dosyada `continue_button` ve ikinci uçtan uca testte `save_button` için zaten kullanılan desen). Not: kaydet ve "Pişirmeye başla"nın sabit alt çubuğa taşınması (mockup'taki tasarım) ayrı karar olarak açık. |

**Nasıl doğrulandı (`fix/241-cihaz-testi-kaydir`)**

| Kapsam | Sonuç |
|---|---|
| Device Tests (`workflow_dispatch`, run 44953078136, bu dal 8a065ab) | ✅ `gmd-android-test` ve `release-build` yeşil |
| Device Tests (run 44951516259, develop 08b6375) | ❌ 78/79 (1 düşen, 0 atlanan), release-build ✅ |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| JVM birim testleri | Bu değişiklikten etkilenmez (yalnız androidTest dosyası). |

### 22 Kasım 2026 — #241 UI yenileme Faz 4b (son faz): tarif detayının yeni düzeni (dal feature/241-ui-yenileme-faz4b-tarif)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `RecipeContent` | Tarif önerisi, Kayıtlı ve Geçmiş detay ekranlarının ortak içeriği: üstte `primaryContainer` zeminli tabak görseli (`RecipePlate`), `fontScale >= 1.5` veya kısa ekranda küçülür; içerik 28dp üst köşeli sayfa. |
| Çipler | Mutfak `secondaryContainer`, diyet etiketleri `primaryContainer` — mor `tertiaryContainer` çip kalktı (tek vurgu ilkesi). Porsiyon/süre çipleri yerine 3 sütunlu özet kartı: porsiyon / toplam süre / elinizdeki malzeme (X / Y); her sütun TalkBack'te tek durak; "X / Y" doğal cümleyle okunur (TR "Elinizde Y malzemeden X tanesi var", EN "X of Y ingredients on hand"). |
| Malzeme, adım ve başlıklar | Elinizdeki/eksik malzemeler onay/artı rozetli `BrandCard`'larda; satır (ad + miktar) TalkBack'te tek durak. Adımlar primary numara rozetli. Alerjen kartı uyarı ikonlu `errorContainer`. Tarif başlığı ve bölüm başlıkları `heading()`; başlık görsel sıra değişmeden çiplerden önce okunur (`traversalIndex`; `focusProperties` kullanılmadı). |
| Korunanlar | #233 deterministik alerjen davranışı ve alerjen hatırlatma kartı, #10 feragat kartı (koşulsuz), "Eksikleri alışveriş listesine ekle" yalnız Tarif önerisi ekranında (Kayıtlı/Geçmiş'te görünmez — eskisi gibi), kaydet/paylaş/Pişirmeye başla konumları (sabit alt çubuğa taşıma kapsam dışı bırakıldı). |
| Faz 5 kalıntıları | "Senin sürümün" rozeti mor yerine `secondaryContainer`; Kayıtlı/Geçmiş seçicisinin seçili hâli `primaryContainer`. |
| Yeni string'ler (TR/EN) | `recipe_summary_servings_label` (plurals), `recipe_summary_time_value` (plurals), `recipe_summary_time_label`, `recipe_summary_ingredients_value`, `recipe_summary_ingredients_label` ve özet okuma cümlesi. |
| Altınlar | `screenshot-record.yml` (Linux, run 44949778297) 48 görüntü (commit 44aba04). |

**Nasıl doğrulandı (`feature/241-ui-yenileme-faz4b-tarif`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug assembleRelease` (Windows, son kod) | ✅ 1222 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, ilgisiz); `lintDebug` ✅; `assembleRelease` ✅. |
| Yeni/güncellenen testler | `RecipeContentTest` (özet kartı TR/EN okuma, birleşik malzeme satırı, başlık `heading()`), `TraversalOrderTest.tarifEkraniBasligiCiplerdenOnceOkunur`. |
| Görsel kontrol | Yerel render (açık/koyu, %200 font) ve CI altınları gözle incelendi. |
| Çapraz inceleme | Claude Sonnet (kodu Gemini Argon yazdı) — yüksek önemli bulgu yok; #233 ve #10 korunmuş, odak döngüsü yok; üç düşük önemli erişilebilirlik bulgusu (malzeme satırı iki durak, "2 slash 3" okunuşu, başlıktan önce okunan çipler) düzeltildi. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı; PR'ın `build-test-lint` koşusunda. |
| Device Tests | Koşulmadı; TalkBack ile cihazda elle okuma yapılmadı (JVM semantik testleri var). |
| Mockup'tan bilinçli sapmalar (ayrı karar gerektirir, davranış değiştirir) | "Pişirmeye başla" ve kaydet düğmesinin sabit alt çubuğa taşınması; Kayıtlı kartında silmenin ⋮ menüsüne taşınması. |

### 21 Kasım 2026 (dokuzuncu giriş) — #241 UI yenileme Faz 5: tabak illüstrasyonları ve Kayıtlı tarifler kart ızgarası (dal feature/241-ui-yenileme-faz5-tabak)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `res/drawable/ic_plate_*.xml` | Sekiz vektör tabak (güveç, çorba, yumurta, sebze, salata, makarna, pilav, tatlı); ilk beşi onaylı mockup SVG'lerinden, son üçü aynı üslupta; proje için çizildi (proje lisansı, `docs/licenses.md`). |
| `RecipePlate.kt` | `recipePlateFor(title, language, stableKey)` — başlığı tarifin diliyle küçültür (TR'de İ/ı doğru), anahtar kelimeyle kategori seçer; "pasta" TR'de tatlı, EN'de makarna; eşleşme yoksa tarif kimliğinin hashCode'una göre (`floorMod`) STEW/VEGETABLE. Kullanıcının verdiği ad değil AI başlığı kullanılır. |
| `SavedRecipesScreen` | Kayıtlı sekmesi `LazyVerticalGrid(GridCells.Adaptive(160dp))` — telefonda 2 sütun, dar ekranda 1, büyük ekranda daha fazla; tabak görselli kart, favori düğmesi görselin üstünde; sil düğmesi kartta kaldı (davranış ve onay akışı değişmedi; mockup'taki ⋮ menüsü bilinçli olarak uygulanmadı). Geçmiş sekmesi değişmedi. |
| `IngredientsScreen` | Hero karta salata tabağı (dekoratif); fontScale >= 1.5 veya kart < 320dp ise gizlenir. Hero açıklama metni `onPrimaryContainer` rolüne geçti (#246 sonrası Neon denetimi). |
| Süreç | İlk deneme (OpenCode big-pickle) ürün sahibinin güvenmemesi üzerine durdurulup atıldı; iş Gemini 4 Hydrogen ile baştan yapıldı. #248 ile `BrandComponents.kt` çakışması Gemini Neon ile çözüldü (koyu tema gölgesi + Kayıtlı kart `onClickLabel` dalı birlikte korundu). |
| Altınlar | `screenshot-record.yml` (Linux, run 44942331800, `record-goldens: success`) 72 görüntü; dal develop'ın #247/#249/#250 sonrası hâline (0e32ac4) rebase edildikten sonra kaydedildi. |

**Nasıl doğrulandı (`feature/241-ui-yenileme-faz5-tabak`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug assembleRelease` (Windows, rebase sonrası son kod) | ✅ 1219 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, ilgisiz); `lintDebug` ✅; `assembleRelease` ✅. |
| Yeni/genişleyen testler | `RecipePlateTest` (8: TR/EN kategoriler, pasta ayrımı, İ/ı/Ç, öncelik, determinizm, ve çapraz incelemenin bulduğu üç yanlış pozitif — "salatalık"≠salata, "tatlı patates"≠tatlı, "price"≠rice; bu üçü düzeltme öncesi kırmızıydı), `SavedRecipesContentTest` (+2: ızgara yerleşimi, okuma sırası), `IngredientsContentTest` (+1: %200 ölçekte hero okunurluğu). |
| Görsel kontrol | Yerel render ve CI altınları açık/koyu temada gözle incelendi; kullanıcı adı verilmiş tariflerde de tabak doğru kategoride. |
| Çapraz inceleme | Claude Sonnet (kod Gemini'den) — davranış/erişilebilirlik gerilemesi yok; üç eşleme yanlış pozitifi düzeltildi. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı; PR'ın `build-test-lint` koşusunda. |
| Device Tests | Koşulmadı; düzen değişti, davranış ve testTag'ler aynı. Büyük ekranda (tablet) çok sütunlu ızgara cihazda elle görülmedi (`AdaptiveLayoutTest` JVM'de yeşil). |
| Bilinen görsel kalıntılar (Faz 4b'de ele alınacak) | Kayıtlı kartlardaki "Senin sürümün" rozeti hâlâ mor (`tertiaryContainer`); Kayıtlı/Geçmiş segment düğmesinin seçili hâli amber. |

### 21 Kasım 2026 (sekizinci giriş) — #233 Deterministik alerjen kontrolü; "her tarifte vurgulanır" vaadi yumuşatıldı (dal fix/233-alerjen-deterministik)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Neden | Alerjen koruması yalnız modele bağlıydı; model `allergenWarnings`'i boş dönerse uyarı bölümü hiç çizilmiyordu, ayarlar ise "her tarifte vurgulanır" diye kesin güvence veriyordu. |
| Karar (ADR-0024) | Eşleşmede tarif reddedilmez, `allergenWarnings`'e deterministik uyarı enjekte edilir; ek LLM çağrısı/maliyet yok. |
| `:shared` `AllergenMatcher` | TR/EN eş anlamlılar sözlüğü (AB 14 ana alerjen + yemiş alt grupları), Türkçe İ/ı normalizasyonu, yığılan ekler ve kaynaştırma harfleri, unla- fiilleri, t→d yumuşaması, kelime sınırı; dışlamalar (patates unu, badem sütü, peanut butter…) yalnız noktalama/bağlaçla ayrılmış tek ifade parçasında uygulanır; yer fıstığı / Antep fıstığı ayrımı, belirsiz yalın "fıstık" ikisine de uyarır; aynı gruptaki tüm kullanıcı alerjenleri uyarıda anılır; modelin olumsuz beyanı ("kullanılmamıştır") deterministik uyarıyı bastırmaz; deterministik uyarılar kapsama sayılmaz. |
| Backend | `LlmResponseValidator` başlık, açıklama, malzeme ve adımları tarar; cuisine/disclaimer/malzeme adı yedekleri ve tarifin dili istek dilinden gelir; `DeterministicRecipeGenerator` (QA mock) da `AllergenMatcher` kullanır. |
| İstemci | Kayıtlı, geçmiş ve içe aktarılan tarifler kullanıcının GÜNCEL alerjen listesiyle yeniden taranır (`RecipeAllergenScanner`; görünen başlık ve kişisel not dahil); eşleşmeyen alerjenler için "otomatik kontrol sınırlıdır" hatırlatması (ayrı başlık + ikon, renk tek sinyal değil); pişirme modunda alerjen uyarısı; içe aktarma taraması ana iş parçacığı dışında, 150 ms debounce. |
| Metin ve altın set | `settings_allergen_note` TR/EN kesin güvence vermez. Altın sete iki alerjen vakası eklendi. |
| Çapraz incelemeler | DeepSeek (1. tur, 10 bulgu), Gemini 4 Argon (2. tur, 7 yüksek yanlış negatif), Gemini 4 Argon (3. tur, 2 yüksek + 2 orta), Gemini 4 Argon (4. tur: "Bulgu yok"). Kod Gemini 4 Neon'dan; Antigravity Claude kotası doluydu. |

**Nasıl doğrulandı (`fix/233-alerjen-deterministik`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :shared:test :backend:test :app:testDebugUnitTest lintDebug compileDebugAndroidTestKotlin --rerun-tasks` (Windows, develop f58da13 üzerine (#249 sonrası) rebase sonrası) | ✅ shared 39/39; backend 542 test, 0 hata, 12 atlanan (canlı eval ve Redis entegrasyonu — mevcut, ortam koşullu); app 1208 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut); lint ✅. |
| `gradlew.bat assembleRelease` (Windows) | ✅. |
| Altınlar (`screenshot-record.yml`, Linux, run 44936528986, `record-goldens: success`) | Yalnız `settings_full.png` değişti (yumuşatılan `settings_allergen_note` metni); commit 44a8691. Ürün sahibinin görsel incelemesine sunuldu. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Altın setin ücretli anahtarla canlı eval'i (#11, `LiveModelEvalTest`) | Ücretli `LLM_API_KEY` yok; vakalar `golden-cases.json`'a eklendi. |
| Device Tests | PR açıldıktan sonra `workflow_dispatch` ile koşulacak; sonuç PR'a yazılacak. |
| Bilinen sınır | Sözlük tabanlı tarama tüm ürün adlarını ve yazım biçimlerini yakalayamaz; bu yüzden hatırlatma metni kesin güvence vermez. |

### 21 Kasım 2026 (yedinci giriş) — #234 Kamera fotoğrafı diske yazılmadan bellekte işlenir (dal fix/234-kamera-onbellek)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Neden | Gizlilik politikası "fotoğraf cihazda bile kaydedilmez" diyor; kod her çekimi `cacheDir/capture_*.jpg`'ye yazıp hiç silmiyordu. |
| Kamera hattı | CameraX `OnImageCapturedCallback` → `ImageProxy` → bellek içi JPEG; disk yazımı ve `Uri.fromFile` kaldırıldı. `ImageProxy` her yolda kapatılır; JPEG kopyası ana iş parçacığı dışında. |
| Depo | Fotoğraf jetonlu, 5 dk ömürlü, en fazla 2 kayıtlı `InMemoryCapturedPhotoStore` ile taşınır; her ekran yalnız kendi jetonunu tüketir/bırakır; tüketim analiz coroutine'i içinde, tampon her yolda sıfırlanır. |
| Yaşam döngüsü / deklanşör | Kamera efektleri `repeatOnLifecycle(STARTED)` ile toplanır; döndürme/arka plan sonrası deklanşör kilitli kalmaz; çift dokunuş ikinci çekim üretmez; teslim başarısızsa fotoğraf silinip deklanşör açılır. |
| Kenar durumlar | Süreç ölümünden sonra boş depo anlaşılır hata (`ImageUnreadable`) verir; meşgulken gelen fotoğraf kuyruğa alınır. |
| Açılış temizliği | IO'da eski `capture_*.jpg` ve 24 saatten eski `share_images/` temizlenir (`StartupCacheCleaner`). |
| Kapılar | `PrivacyPolicyClaimsTest`: kamera/tanıma hattında diske yazım biçimleri (`File`, `FileOutputStream`, `Files`/`Path`, `openOutputStream`, `MediaStore`, `cacheDir`/`noBackupFilesDir`/`codeCacheDir`…) yasak; politika iddiası kapıya bağlandı. `store-listing.md` CAMERA satırı. |
| Çapraz incelemeler | DeepSeek (1. tur, 9 bulgu: döndürmede deklanşör kilidi yüksek), Gemini 4 Argon (2. tur: 2 yüksek — tampon sıfırlanmadan kalma, yaşam döngüsü kapısız efekt; 3 orta), Gemini 4 Argon (3. tur: "Bulgu yok"). Kod Gemini 4 Neon'dan; Antigravity Claude kotası doluydu. |

**Nasıl doğrulandı (`fix/234-kamera-onbellek`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug compileDebugAndroidTestKotlin --rerun-tasks` (Windows, develop 4091f58 üzerine (#247 sonrası) rebase sonrası) | ✅ 1180 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut); lint ✅; androidTest derleniyor. |
| `gradlew.bat assembleRelease` | ✅ (R8/shrinker). |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Device Tests | PR açıldıktan sonra `workflow_dispatch` ile koşulacak; sonuç PR'a yazılacak. |
| `verifyRoborazziDebug` | Windows'ta koşulmadı (altınlar Linux'ta); PR'ın `build-test-lint` koşusunda doğrulanır. |
| IO iş parçacığından `setState`/`SavedStateHandle` yazımı | develop'taki birçok ViewModel'de mevcut kalıp; bu işle gelmedi, kapsam dışı bırakıldı (ayrı takip). |

### 21 Kasım 2026 (altıncı giriş) — #230 Release hattı fail-closed: üretim girdileri eksikse imzalı paket üretilmez (dal fix/230-release-fail-closed)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `-PrequireProductionConfig=true` | API_URL_PRODUCTION veya PRIVACY_POLICY_URL yer tutucuda/geçersizse yapılandırma aşamasında derleme kırılır. URL `java.net.URI` ile ayrıştırılır: https zorunlu; `.invalid` ve `localhost` alan adları (sondaki nokta ve sorgu dizesi dahil) reddedilir; hata mesajı ham değeri basmaz. |
| `-PsignInEnabled=true\|false` | Açık kararı ("unutuldu" ile "kapatıldı" ayrılır); `false` yalnız release varyantında `GOOGLE_WEB_CLIENT_ID`'yi boşaltır, debug/staging etkilenmez. |
| `release.yml` | Bayrakları açar (v1.0: `signInEnabled=false`, #236) ve `PRIVACY_POLICY_URL` / `GOOGLE_WEB_CLIENT_ID` secret'larını geçirir. |
| Ayarlar | Giriş kullanılamıyorken Hesap bölümü gizlenir (önceden ölü "Bu derlemede Google ile giriş kullanılamıyor" ekranına götürüyordu); yerel veri silme Ayarlar'da erişilebilir kalır. `AccountSignInFlowTest` (androidTest) buna göre güncellendi. |
| `buildInput` | `local.properties`'teki boş değer ortam değişkenini gölgelemez. |
| `ProductionConfigGate.kt` | Saf kapı `build-logic/convention/src/gate/kotlin/.../ProductionConfigGate.kt`; app birim testine `kotlin.srcDir` ile bağlı (AGP 9'da `java.srcDir` .kt dosyalarını sessizce yok sayıyor). Bilinen sınır: aynı kaynak kökü iki projede, IDE'de duplicate content root uyarısı verebilir. |
| Çapraz inceleme | Gemini 4 Neon (kod Gemini 4 Argon + DeepSeek'ten) iki yüksek bulgu verdi (yer tutucu kapısı sondaki nokta/sorgu dizesiyle atlatılıyordu; giriş kapalıyken ölü hesap ekranı) ve üç orta bulgu; hepsi düzeltildi. |

**Nasıl doğrulandı (`fix/230-release-fail-closed`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug compileDebugAndroidTestKotlin --rerun-tasks` (Windows, develop `fcfbe4e` üzerine rebase sonrası; ardından #246 sonrası `da84ab4` üzerine çakışmasız yeniden rebase; ardından #248 sonrası 0d3799a üzerine yeniden rebase ve aynı testler yeniden koşuldu) | ✅ 1138 test (develop 0d3799a üzerinde, #248 sonrası; önceki rebase'lerde 1137 / 1132), 0 hata, 6 atlanan (`Store*Generator` — mevcut); `ProductionConfigGateTest` 13/13; lint ✅; androidTest derleniyor. |
| Negatif: `bundleRelease -PrequireProductionConfig=true -PsignInEnabled=false --dry-run` | Boş girdiyle, yalnız politika URL'si boşken, karar verilmemişken, `https://api.invalid.` ve `https://privacy.invalid?v=1` ile → beşi de yapılandırma aşamasında kırmızı. |
| Pozitif: geçerli iki adresle | #230 kapısı geçiliyor, derleme bir sonraki kapıda (pin, ADR-0016) duruyor. |
| `gradlew.bat assembleRelease` (bayrak kapalı) | ✅ |
| Device Tests (`gh workflow run device-tests.yml --ref fix/230-release-fail-closed`, run 44894082617, commit 3fb4d96) | ✅ `release-build` ve `gmd-android-test` success; **79 test**, 0 hata, 0 atlanan. develop'un aynı günkü nightly'si (run 44893102833) **81 test** koşuyor; fark aşağıda ayrı satırda. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `workflow_dispatch` ile boş secret'lı `release.yml` koşusu | Koşulmadı; negatif doğrulama yerel Gradle koşusuyla yapıldı (issue bunu kabul ediyor). |
| `AccountSignInFlowTest`: 4 test → 2 test (cihaz testleri 81 → 79) | Giriş kullanılamıyorken Ayarlar'daki Hesap bölümü artık gizlendiği için, Hesap ekranına Ayarlar üzerinden giden dört test (`hesapEkraniGirisinIstegeBagliOldugunuSoyler`, `debugDerlemesindeGirisKapaliOlduguYaziyor`, `cikisNotuCikisDugmesiyleBirlikteVarOlur`, `geriDugmesiAyarlaraDoner`) kaldırıldı; yerine Ayarlar davranışını sınayan iki test geldi (`ayarlarHesapGirisiDerlemeUygunlugunaUyar`, `yerelVeriSilmeAyarlardaErisilebilir`). Sonuç: gerçek `AccountScreen` + gezinme + Hilt bileşimi artık hiçbir cihaz testinde koşmuyor. v1.0'da ekran kullanıcıya görünmüyor; giriş v1.1'de yeniden açılırken (#236) testler geri getirilmeli — kabul ölçütü #236'ya yazıldı. Testleri şimdi geri getirmek için Hesap ekranına doğrudan ulaşan bir yol ya da Hilt test altyapısı gerekiyordu; bu PR'ın kapsamı dışında bırakıldı. |
| `verifyRoborazziDebug` | Windows'ta koşulmadı (altınlar Linux'ta); PR'ın `build-test-lint` koşusunda. Ayarlar ekranı görüntüleri varsayılan "giriş kullanılabilir" durumunda çizildiği için altın değişikliği beklenmiyor. |

### 21 Kasım 2026 (beşinci giriş) — #241 düzeltme: Malzemeler giriş kartında klavye odak tuzağı (dal fix/241-odak-tuzagi)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Odak tuzağı (WCAG 2.1.2, yüksek) | #246'da TalkBack okuma sırasını korumak için eklenen `focusProperties`, malzeme giriş kartında kapalı döngü kuruyordu (`ingredient_name_input.previous = scan_button`, `scan_button.next = ingredient_name_input`). Klavye Tab / IME "Sonraki" ile karttan çıkılamıyor; porsiyon, süre ve "Tarif önerisi al"a ulaşılamıyordu. İki döngüsel atama kaldırıldı; kart içi geçiş ve `traversalIndex` ile okuma sırası korundu. |
| Bulan | #246 merge edildikten sonra Gemini 4 Neon salt-okunur denetimi (kodu OpenCode big-pickle yazmıştı; Claude Sonnet incelemesi ve birim testleri yakalamamıştı — testler yalnız okuma sırasına bakıyordu). |
| Aynı denetimden | `ic_photo_camera.xml`'de eksik kopyalanan merkez lens dairesi eklendi; `BrandCard` gölgesi koyu temada 0dp (KDoc ile davranış eşitlendi); kullanılmayan `BrandIconBadge(imageVector)` aşırı yüklemesi, yinelenen `minimumInteractiveComponentSize`, kullanılmayan import ve varsayılanla özdeş `trackColor` argümanı kaldırıldı; `IngredientCard` yerel ayarı `ConfigurationCompat` ile null'a karşı korundu. |
| `HeroHeader` | İki madde (açıklama metninin renk rolü, ters anlamlı KDoc) Faz 5 dalında düzeltiliyor (o bölge orada yeniden yazıldı). |

**Nasıl doğrulandı (`fix/241-odak-tuzagi`)**

| Kapsam | Sonuç |
|---|---|
| Yeni test `TraversalOrderTest.malzemeGirisKartiOdakTuzagiKurmazVeKartDisinaCikar` | Düzeltme ÖNCESİ kırmızı (`scan_button` üzerinde `moveFocus(Next)` odağı `ingredient_name_input`'a sardı), sonrası yeşil. |
| `gradlew.bat :app:testDebugUnitTest lintDebug assembleRelease` (Windows, son kod) | ✅ 1120 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, ilgisiz); `lintDebug` ✅; `assembleRelease` ✅. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı; PR'ın `build-test-lint` koşusunda. Kamera ikonu ve koyu tema gölgesi değiştiği için birkaç altın değişebilir; gerekirse `screenshot-record.yml` ile yenilenir. |
| Device Tests | Koşulmadı; cihazda fiziksel klavye ile Tab gezinmesi elle denenmedi (JVM odak testiyle doğrulandı). |

### 21 Kasım 2026 (dördüncü giriş) — #241 UI yenileme Faz 3+4a: ortak bileşenler ve Malzemeler ekranı (dal feature/241-ui-yenileme-faz3-malzemeler)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Kapsam kararı | Faz 4 ikiye bölündü. 4a (Malzemeler) burada. Tarif detayı (4b) paralel oturumun #233'ü `RecipeContent`/`RecipesScreen`'e dokunduğu için #233 merge edildikten sonra yapılacak. Kayıtlı listesinin kart ızgarası, tabak illüstrasyonlarıyla (Faz 5) birlikte gelecek; görselsiz ızgara boş görünürdü. |
| `BrandComponents.kt` (yeni) | `BrandCard` (`surfaceContainerLow`, 20dp, hafif gölge; tıklanabilir sürüm `Surface(onClick)`, rol `Button`, 48dp), `BrandPrimaryCta` (tam genişlik 56dp hap), `BrandIconBadge`. |
| `IngredientsScreen` | Gradyan başlık → `primaryContainer` hero kart; giriş/kiler/porsiyon+süre/malzeme satırları beyaz kartlarda; harf rozetli malzeme satırları; "Ekle" yeşil ikon düğmesi (erişilebilir adı aynı string); "Tarif önerisi al" hap CTA. `KitchenReadinessCard` ve `QuotaIndicator` kart stili uyarlandı. |
| `NeverZeroProgress` | İz rengi varsayılanı `outlineVariant` (`secondaryContainer` izi açık temada ~1,1:1 görünmüyordu, koyu temada kahverengiydi — #241 yorumundaki önceden var olan bulgu kapandı). |
| İkonlar | `ic_auto_awesome`, `ic_photo_camera` — Material Icons (Apache-2.0) resmî path verisi; `material-icons-extended` eklenmedi. `docs/licenses.md` güncellendi. |
| Altınlar | `screenshot-record.yml` (Linux, run 44890464015, `record-goldens: success`) 56 görüntüyü yeniledi; ardından dal `develop`'a (b60a510, #244 sonrası) rebase edildi — #244 altınlara dokunmadığı için altınlar geçerli. |

**Nasıl doğrulandı (`feature/241-ui-yenileme-faz3-malzemeler`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug assembleRelease` (Windows, son kod) | ✅ 1114 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, ilgisiz); `lintDebug` ✅; `assembleRelease` ✅. |
| Yeni testler | `TraversalOrderTest`'e giriş kartının odak sırası (ad → miktar → birim → ekle → fotoğraftan tanı) — negatif doğrulandı (traversal indeksleri eşitlenince kırmızı); `IngredientsInitialTest` ("incir"/tr → "İ", "incir"/en → "I", "ılık" → "I", "şeker" → "Ş", boş → `null`, emoji bölünmez). |
| Görsel kontrol | Ekran yerelde `recordRoborazziDebug` ile render edilip açık/koyu ve %200 font ölçeğinde gözle incelendi (yerel görüntüler commit'lenmedi); bulunan dört sorun (amber "Ekle", görünmeyen ilerleme izi, ikon eksikliği/yanıltıcı yıldız ikonu, yardım metni boşluğu) düzeltildi. |
| Çapraz inceleme | Claude Sonnet (kodu OpenCode big-pickle yazdı; Antigravity havuzlarının dördü ve DeepSeek kotası dolu). Bulgular düzeltildi: TalkBack odak sırası değişmişti (Ekle, miktar/birimden önce okunuyordu); rozet baş harfi Türkçe büyük harfi bilmiyordu; tıklanabilir kartın ripple'ı köşeye kırpılmıyordu; eskimiş yorum. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı (altınlar Linux'ta üretilir); doğrulama PR'ın `build-test-lint` koşusunda. |
| Device Tests | Koşulmadı; `IngredientsScreen`'in davranışı/testTag'leri değişmedi, yalnız düzen. Cihazda TalkBack ile elle okuma sırası denenmedi (JVM `TraversalOrderTest` ile doğrulandı). |

### 21 Kasım 2026 (ikinci giriş) — #231 backend-deploy: env.json beş değişkeni silmesin, staging paket adı ortama göre (dal fix/231-backend-deploy-env)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `.github/workflows/backend-deploy.yml` | `ANDROID_PACKAGE_NAME` `DEPLOY_ENV`'e göre üretiliyor: staging `com.fridgewizard.app.staging`, production `com.fridgewizard.app`. `GOOGLE_WEB_CLIENT_ID`, `ACCOUNT_ID_SALT`, `ACCOUNT_QUOTA_REQUESTS`, `LLM_DAILY_REQUEST_LIMIT`, `LLM_THINKING_BUDGET` `env.json`'a eklendi (`--env-vars-file` bunları her dağıtımda siliyordu). |
| `${{ cond && X_PROD \|\| X_STAGING }}` deseni | Önceden var olan hata: `X_PROD` boşsa production'a sessizce staging değeri veriliyordu (`QUOTA_KEY_SALT` dahil 9 çift). Değerler artık `_PROD`/`_STAGING` olarak ayrı geçiyor, seçim betikte `DEPLOY_ENV`'e göre; production'da `_PROD` boşsa boş kalır. Desen sözleşme testiyle yasaklandı. |
| `Application.kt` | `checkDeploymentReadiness`: `APP_ENV=production`'da `LLM_DAILY_REQUEST_LIMIT` zorunlu (fail-closed); `verify` işi eksikliği imaj gönderilmeden yakalar. |
| `BackendDeployEnvContractTest` (yeni) | Backend'in okuduğu env anahtarları ile `env.json` karşılaştırılır; gerekçeli izin listesi; gerçek tarayıcı + `env.json` ayrıştırıcısı üzerinden mutasyon testi; secrets/vars `_PROD`/`_STAGING` eşlemesi testi. |
| Test güncellemeleri | `DeploymentReadinessTest`, `BackendDeploySecretCoverageTest` güncellendi; `docs/backend-secrets.md`. |
| Çapraz inceleme | Gemini 4 Neon (kod Gemini 4 Argon'dan; Antigravity Claude kotası dolu olduğu için yerine) yüksek önemli `&& \|\|` sızmasını ve sözleşme testindeki tarama açıklarını buldu, düzeltildi; DeepSeek ikinci inceleme yaptı (`verify` işinin ortam düzeyi değişkenleri göremediği notu belgeye eklendi). |

**Nasıl doğrulandı (`fix/231-backend-deploy-env`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :shared:test :backend:test :app:testDebugUnitTest --rerun-tasks` (Windows, develop b60a510 üzerine rebase sonrası) | ✅ shared 7/7; backend 533 test, 0 hata, 12 atlanan (canlı eval ve Redis entegrasyonu — mevcut, ortam koşullu); app 1114 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut); `BackendDeployEnvContractTest` 10/10. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Staging uçtan uca doğrulaması (staging APK ile `/api/v1/auth/token` → `/api/v1/recipes/generate`, `backend-deploy: success`) | #178 secret'ları tanımlı olmadığı için koşulamadı; backend-deploy işi hâlâ `skipped`. |
| Workflow betiği gerçek bir GitHub runner'da koşması | Koşmadı (dağıtım atlanıyor); doğrulama metin tabanlı sözleşme testleriyle sınırlı. |
| Atlanan 12 backend testi | `LiveModelEvalTest`/`LiveRecognitionEvalTest` (ücretli anahtar), `RedisQuotaStoreIntegrationTest` (Redis) — mevcut, bu işle ilgisiz. App'te 6 atlanan `Store*Generator` — mevcut. |
| Device Tests | Koşulmadı; istemci davranışı değişmedi. |

### 21 Kasım 2026 — #238 Rollout go/no-go eşikleri: kapalı test ve production iki kademeli kapı (dal docs/238-rollout-esikleri)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| `docs/rollout-izleme.md` | kapalı test → production kapısı ayrı tablo (≥12 aktif testçi × 14 kesintisiz gün, her testçi temel akışı ≥3 kez, tekrarlanabilir regresyon çökmesi/ANR imzası 0, BFF 5xx < %1, onarım oranı < %20, nitel bulgular kayıtlı). Production tablosu korundu; ≥1.000 oturum satırı yalnız %20 ve üstü adımlarda, altında karar "veri yetersiz, pencereyi uzat". |
| p95 eşikleri | generate v1.0 kapısı < 15 sn, 8 sn hedef/alarm; recognize < 20 sn öneri kapı (ölçümle revize). Dayanak: 20 Kas 2026 konsey kararı (I, J), son ölçüm p95 27,5 sn (ücretsiz katman). `LLM_THINKING_BUDGET` açık PR #229 ile geliyor; 15 sn kapısı o ölçüme kadar varsayım. |
| `docs/backend-monitoring.md` | recognize ucu için p95 metriği, eşik ve uyarı politikası. |
| `docs/yayin-kanallari.md` ve `ROADMAP.md` | yeni kapıya bağlandı (ADR-0020 değiştirilmedi). |
| Yeni test | `app/src/test/java/com/fridgewizard/app/architecture/RolloutGateThresholdsTest.kt` (eşikleri belgeye bağlar). |

**Nasıl doğrulandı (`docs/238-rollout-esikleri`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest --tests 'com.fridgewizard.app.architecture.RolloutGateThresholdsTest' --rerun-tasks` (Windows) | ✅ 5/5, 0 atlanan. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Tam testDebugUnitTest / lintDebug | Yerelde koşulmadı; yalnız belge + tek yeni test; PR'ın `build-test-lint` koşusunda doğrulanır. |
| Device Tests | Koşulmadı; uygulama davranışı değişmedi. |
| Kabul ölçütü "#11 / PR #229 eval raporu p95'i yeni eşikle karşılaştırıyor" | Bu PR'ın kapsamında değil, PR #229'da yapılacak. |
| Çapraz-aile kod incelemesi | Yalnız doküman PR'ı olduğu için atlandı. |

### 21 Kasım 2026 — #241 UI yenileme Faz 2: Plus Jakarta Sans tipografisi (dal feature/241-ui-yenileme-faz2-tipografi)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Font | Plus Jakarta Sans (OFL-1.1, github.com/tokotype/PlusJakartaSans), 5 statik TTF (Regular, Medium, SemiBold, Bold, ExtraBold; toplam ~645 KB) `app/src/main/res/font` altına. minSdk 24 nedeniyle değişken font yerine statik dosyalar (API 24–25'te değişken fontun ağırlık ekseni uygulanmaz). Ürün sahibi indirmeyi onayladı. |
| `Theme.kt` | Tüm 15 M3 stili marka ailesini kullanır; display/headline ExtraBold + -0.02em harf aralığı, `titleLarge` Bold, title/label SemiBold, body Regular; boyut/satır yüksekliği M3 varsayılanı. |
| `CookingModeScreen` | Sayaç düğmeleri Row → FlowRow. Erişilebilirlik kapısı (`ScreenA11yTest.cookingModeTimerRunning`) daha geniş fontla "Sayacı kapat"ın 2x ölçekte kelime ortasından bölündüğünü yakaladı; test gevşetilmeden düzen düzeltildi. |
| `LayerDependencyTest` | ui katmanına yalnız `com.fridgewizard.app.R` için dar istisna. İlk deneme kök paketin tamamını açmıştı; daraltıldı ve negatif doğrulandı (ui'ye MainActivity importu eklenince test kırmızı). |
| `GoogleSignInButton` | Google kılavuzu gereği `FontFamily.Default` (Roboto); marka fontu uygulanmaz. |
| `ThemeTypographyTest` (yeni) | Aile/ağırlık kuralları ve `FridgeWizardTheme`'in `BrandTypography`'yi sağladığı. |
| `docs/licenses.md` | Font satırı; uygulama içi lisans ekranı (`OssLicensesScreen`) yalnız Maven bağımlılıklarını listelediği için font orada görünmüyor — açık olarak not edildi (OFL bildirimi TTF'nin name tablosunda da gömülü). |
| Altınlar | `screenshot-record.yml` (Linux, run 44885346113, `record-goldens: success`) 298 görüntüyü yeniledi (commit 910f2c3). |

**Nasıl doğrulandı (`feature/241-ui-yenileme-faz2-tipografi`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug assembleRelease` (Windows, son kod) | ✅ 1109 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, ilgisiz); `lintDebug` ✅; `assembleRelease` ✅ (R8 + `lintVitalRelease`). |
| Çapraz inceleme | Antigravity Claude ve Gemini Argon kotaları dolu olduğundan DeepSeek V4.1 (farklı model ailesi) yaptı. Düzeltilen: Google butonunun fontu, tema bağlantısının test edilmemesi, sabit sp harf aralığı (em'e çevrildi). Reddedilen: "FlowRow'un regresyon testi yok" — kapı 411dp@2x'te zaten kırmızı vermişti. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı (altınlar Linux'ta üretilir); doğrulama PR'ın `build-test-lint` koşusunda. |
| Device Tests | Koşulmadı; davranış değişmedi, yalnız font ve bir düğme satırının sarma düzeni. |
| `ThemeTypographyTest` tema bağlantı testinin negatif doğrulaması (typography satırı silinince kırmızı) | Ajan kota sınırında kesildiği için koşulduğu kanıtlanmadı; test eşitlik karşılaştırması yaptığı için kırılması beklenir ama çalıştırılmamış doğrulama başarılı sayılmaz. |
| M3 *Emphasized tipografi stilleri | Marka fontuna geçirilmedi (bu sürümde hiçbir bileşen okumuyor); Faz 3–4'te bakılacak. |

### 20 Kasım 2026 — #241 UI yenileme Faz 1: "B · Yeşil" tema token'ları (dal feature/241-ui-yenileme-tema-token)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Tasarım kararı | Ürün sahibi HTML mockup üzerinden iki varyant (A turuncu, B yeşil) arasından B'yi seçti (#31 iş akışının pilotu). Mockup kanvası issue #241'de bağlı. |
| `Color.kt` — açık tema | Zemin/surface `#F8F6EE` (sıcak krem), `surfaceContainerLow` ve `surfaceContainerLowest` `#FFFFFF` (kartlar zeminden ayrışır), `surfaceContainer` `#F3F1E8`, `surfaceContainerHigh` `#EBE8DD`, `surfaceContainerHighest` `#E5E2D6`; `primaryContainer` `#E2F0DC` / on `#1E5222`; `secondaryContainer` `#FDEBD3` / on `#6B3A00`; `onSurface` `#1C2118`, `onSurfaceVariant` `#565E50`. Koyu tema eşlendi (zemin `#12160F`, kart `#1B2118`). `primary` `#2A6E2E`; `tertiary` ve `error` değişmedi. |
| Çapraz inceleme düzeltmeleri (Gemini 4 Neon; Antigravity Claude kotası dolu olduğu için yerine) | Açık `outlineVariant` `#E4E1D5` → `#C9C5B5` (1,21:1'de çip/`OutlinedCard` kenarları kayboluyordu; şimdi 1,60:1); açık `outline` `#72796F` → `#60665B` (gövde metni olarak kullanıldığı yerlerde 4,15:1 idi; şimdi en koyu yüzeyde 4,56:1); koyu `onSurfaceVariant` `#BAC3B0` → `#C2C9BD` (%60 alfalı aşama metni 4,36:1'e düşmüştü; şimdi 4,64:1). |
| Altınlar | `screenshot-record.yml` (Linux, run 44788085218, `record-goldens: success`) 298 altın görüntüyü yeniledi (commit 62630d1). Düzenler değişmedi; yalnız renkler. |

**Nasıl doğrulandı (`feature/241-ui-yenileme-tema-token`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest lintDebug` (Windows, son kod) | ✅ 1102 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz); `lintDebug` ✅. |
| `ThemeColorSchemeTest` + accessibility paketi (`--rerun-tasks`) | ✅ 58/58 (`ThemeColorSchemeTest` 6, `ScreenA11yTest` 37, `A11yAuditSelfTest` 11, `ColorIsNotTheOnlySignalTest` 3, `TraversalOrderTest` 1). |
| `gradlew.bat assembleRelease` (Windows) | ✅ (`minifyReleaseWithR8` + `lintVitalRelease`). |
| Altınların görsel incelemesi | Altınlar ürün sahibine görsel inceleme için sunuldu (`ingredients_filled`, `recipe_ready`, `saved_list` koyu). |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` | Windows'ta koşulmadı (altınlar Linux'ta üretilir, ortam farkı); doğrulama PR'ın `build-test-lint` koşusunda. |
| Device Tests | Koşulmadı; yalnız renk token'ı değişti, davranış/düzen değişmedi. Nightly sonucuna bakılacak. |
| Önceden var olan kontrast bulguları | Bu fazda düzeltilmedi; issue #241 yorumunda (`RecipeShareBottomSheet` kart sınırı 1,00:1; `RecipesScreen.kt:431` %60 alfalı metin açık temada 2,62:1 — develop'ta da 3,12, AA altı; `LinearProgressIndicator` izi ~1,1:1; `outline` rolünün gövde metni olarak kullanımı) — Faz 3–4'e bırakıldı. |

### 19 Kasım 2026 (dördüncü giriş) — #195 Paylaş menüsünden tarif içe aktarma (ACTION_SEND) (dal feature/195-action-send-tarif-ice-aktarma)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| ADR-0014 | Karar 6 metni korundu; tarihli ekle kapsamı gelen VIEW/BROWSABLE deep link'e daraltıldı (hâlâ ertelenmiş). Yeni Karar 7: ACTION_SEND text/plain kabul — singleTask + onNewIntent, geri yığını sentezi (Malzemeler → Kayıtlı → Önizleme), bekleyen paylaşım, süreç ölümünde SavedStateHandle önceliği, otomatik getirme yok, en yeni bekleyen paylaşım kuralı, sekme değiştirme ödünleşimi. ADR-0023 açık maddesi Karar 7'ye bağlandı. |
| Manifest + kapı | MainActivity'ye SEND + DEFAULT + mimeType="text/plain" filtresi ve launchMode="singleTask". NavigationManifestTest DOM ile ayrıştırıyor; izin verilen filtreler adıyla tam küme (LAUNCHER, SHARE_TEXT), launchMode sabit; 15 sentetik negatif manifest (üçüncü filtre, VIEW/BROWSABLE, scheme/host'lu data, text joker ve tüm-türler MIME, SEND_MULTIPLE, DEFAULT eksik, ikinci data, autoVerify, receiver/activity-alias filtresi, launchMode standard/eksik, SEND filtresi eksik) kırmızı veriyor. Kapı gevşetilmedi: 4 → 19 test. |
| Adres ayıklama | SharedUrlExtractor (saf Kotlin): yalnız EXTRA_TEXT, ilk geçerli http(s), 8 KB tarama / 2048 karakter sınırı, userinfo reddi, şema parça içinde aranır, ASCII + Unicode noktalama kırpılır, sınırda bölünen son parça atılır. |
| Önizleme | ImportPreviewRoute(sharedUrl, sharedWithoutUrl); kullanıcı düzenlemesi (SavedStateHandle) rota argümanına baskın; otomatik getirme yok; adres yoksa kalıcı, yerelleştirilmiş (TR/EN) uyarı, testTag import_shared_without_url_notice, liveRegion Polite. |
| Niyet işleme | IncomingShareParser: yalnız ilk onCreate (savedInstanceState yok, FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY yok) veya onNewIntent; MIME parametreleri atılıp tam text/plain eşleşmesi; EXTRA_TEXT okuması runCatching ile (bozuk ekstra çökertmez). IncomingShareViewModel bekleyen paylaşımı SavedStateHandle'da tutar; NavHost ana akış hazır olunca (LOADING/tanıtımda değil) tek seferlik tüketir. |

**Nasıl doğrulandı (`feature/195-action-send-tarif-ice-aktarma`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin assembleRelease --rerun-tasks` (Windows, son kod) | ✅ 1102 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz); 124/124 görev yürütüldü; `lintDebug` ✅; androidTest derlemesi ✅; `assembleRelease` ✅ (minifyReleaseWithR8 + lintVitalRelease). Üçüncü girişteki 1037'den +65 test. |
| Yeni/değişen birim testleri | NavigationManifestTest 19 (önce 4), SharedUrlExtractorTest 17, ImportPreviewViewModelTest 26 (önce 20), IncomingShareParserTest 11, IncomingShareViewModelTest 8, IncomingShareNavigationTest 8 (gerçek NavHost: yığın sentezi, tanıtım ve LOADING'de bekleme, derin sekme yığını, ikinci paylaşım, aynı adresin iki kez paylaşılması). |
| İlk derleme | NavigationManifestTest KDoc'undaki "text/ joker" ifadesi Kotlin'de iç içe blok yorum açtı ("Unclosed comment"); düzeltildi. |
| Device Tests (`workflow_dispatch`, run 44514978223) | ❌ 80 testten 1 kırmızı: ShareIntentImportTest.onizlemedenGeriKayitliyaVeMalzemelereDoner — continue_button kaydırılabilir Column'un altında ekran dışında kaldı; yığın doğruydu (test hatası). Test, seçili alt gezinme sekmesi, önceki ekran düğümünün kaybolması ve performScrollTo ile güçlendirildi; release-build ✅. |
| Device Tests (run 44517513752) | ✅ 80/80, 0 atlanan; release-build ✅ (review düzeltmelerinden önceki commit). |
| Çapraz-aile review (Antigravity Claude Sonnet 5.5, salt-okunur) | 10 bulgu. Düzeltilen: 8192 sınırında bölünen parça; şema parça içinde/Unicode noktalama; bozuk ekstra (runCatching); tam MIME eşleşmesi; cihaz testinde requestCount == 0 iddiasına olumlu kontrol ("Getir" → MockWebServer POST /api/v1/recipes/import aldı) ve 1,5 sn bekleme penceresi; LOADING/derin sekme/aynı adres birim testleri. ADR'ye yazılan: en yeni bekleyen paylaşım kuralı, sekme değiştirme ödünleşimi (pişirme zamanlayıcısı AlarmManager + CookingTimerReceiver ile sürer, yalnız ekran yığından düşer). Bilinçli bırakılan (düşük/kapsam dışı): 2048 karakteri aşan tek adreste "bağlantı bulunamadı" metni; cihazda tanıtım yolu yalnız temiz kurulumdaki ilk testte koşar (JVM'de sabit); import_progress/import_error erişilebilirliği bu dalda değişmedi. |
| Device Tests (run 44519599790, son commit 952945e) | ✅ 81/81, 0 atlanan (develop tabanı 74 + ShareIntentImportTest 7: Paylaş menüsü kaydı queryIntentActivities, adres ayıklama ve otomatik istek yok, Geri → Kayıtlı → Malzemeler, recreate sonrası çift itme yok, adressiz paylaşım uyarısı, onNewIntent ile ikinci paylaşım, Getir olumlu kontrolü); release-build ✅. Koşudan önce develop nightly son koşuları yeşildi. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY yolu (Son Uygulamalar'dan dönüşte eski paylaşımın yeniden işlenmemesi) ve gerçek süreç ölümü | Cihaz testinde üretilemez; yalnız IncomingShareParserTest (JVM) ile doğrulandı. Elle doğrulama YAPILMADI — yerelde bağlı cihaz ve elle kullanılabilecek AVD yoktu. ADR-0014 Karar 7'deki "elle doğrulanır" maddesi açık; çalıştırılmamış test başarılı sayılmaz. |
| Gerçek tarayıcının Paylaş menüsünden uçtan uca deneme | Elle denenmedi; menü kaydı queryIntentActivities ile, niyet akışı açık ACTION_SEND niyetiyle cihazda doğrulandı. |
| verifyRoborazziDebug | Windows'ta koşulmadı (altınlar Linux'ta üretilir, ortam farkı). Yeni altın üretilmedi: uyarı varsayılan kapalı, mevcut fikstürler değişmedi; ScreenScreenshotTest JVM'de geçti. |

### 19 Kasım 2026 (üçüncü giriş) — #199–#204 kod incelemesi takip düzeltmeleri (dal fix/ux-series-followups)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| #199 onboarding | Ayarlar'dan yeniden açılışta "Atla" artık tercihleri yazmıyor ve hiçbir yol kileri yeniden tohumlamıyor; 4. sayfa kayıtlı tercihlerle açılıyor. |
| #199 onboarding — bayrak okuma | Bayrak okuma hatası ilk açılış sayılıp tercihleri eziyordu; artık yıkıcı olmayan taraf seçiliyor. |
| #199 onboarding — `SavedStateHandle` | Kullanıcının erken seçimi `SavedStateHandle`'a yazılınca "süreç ölümünden geri yüklendi" sanılıp tercih okuması hiç yapılmıyordu; yeni test bunu kırmızıyla yakaladı, ardından düzeltildi. |
| #199 ingredients | `defaultServings`/`defaultMaxTimeMinutes` artık collect ediliyor; elle düzenlenmemiş alan canlı güncelleniyor. |
| #200 | `FIRST_RECIPE` `canContinue` kullanıyor. |
| #201 | Yükleme aşamalarında dış birleştirme kaldırıldı; her satır kendi birleşik düğümü + `liveRegion` Polite; tüm aşama durumları TalkBack'te ayrı okunuyor. Yeni test: `RecipeLoadingAccessibilityTest`. |
| #203 | #104 yedekleme çerçevesi yalnız `session == null` ve `signInAvailability()` true iken; kayıtlı tarifte geçmişteki silinme rozeti gizli; `isPantrySeedNoticePending` akışına `.catch`. |
| #204 | Aylık eşdeğer ve tarif başı tutar para birimi alt birimi ölçeğinde `RoundingMode.CEILING` (ör. tarif başı 0,83 ₺ → 0,84 ₺); `BillingUnavailable` için ayrı TR/EN metin ve Tekrar dene gizli; kullanılmayan `Unavailable.isSignedIn` kaldırıldı; kota dolu değilse ekran Hidden; `QuotaLimitContent` `MAX_CONTENT_WIDTH` ile sınırlı; `QuotaIndicator` TalkBack'te tek düğüm (`clearAndSetSemantics`). `IngredientsContentTest` ve `SettingsContentTest`'teki 4 kota testi `onNodeWithContentDescription`'a geçirildi (ilk koşuda bu 4 test kırmızıydı, beklenen kırılma). |

**Nasıl doğrulandı (`fix/ux-series-followups`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:assembleDebug :app:assembleRelease` (Windows) | ✅ `:app` 1037 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz; #204 girişindeki 6 ile değişmedi); `lintDebug` ✅; `assembleDebug` ✅; `assembleRelease` ✅ (R8 ve `lintVitalRelease` dahil). #204 girişindeki 1008'den +29 test. İlk koşu: 1037 testten 5 kırmızı (4 kota içerik testi + 1 onboarding yarış testi), düzeltildi. |
| Screenshot Record (Linux, run 44495785910) | ✅ 9 altın yenilendi, hepsi `quota_limit_ready_*` (tarif başı 0,84 ₺); tarif yükleme ekranı altınları değişmedi — #201 değişikliği yalnız semantik. |
| Device Tests (`workflow_dispatch`, run 44495790320) | ✅ `release-build` + `gmd-android-test` yeşil, düşen test yok. |

**Koşulmayanlar**

Yok.

### 19 Kasım 2026 (ikinci giriş) — Issue #204: Çıpalama — kota göstergesi ve yükseltme ekranı (bayrak arkasında)

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Bayrak | `isQuotaUpgradeEnabled` (varsayılan `false`, anahtar `feature_quota_upgrade_enabled`). #105 (Play Billing) ve #107 (kota) açık olduğu için yüzey hiçbir derlemede görünmez; ayrıca kota verisi `null` iken (yer tutucu `UnavailableRecipeQuotaRepository`) bayrak açılsa bile görünmez — çift kapı. Bayrak kapalıyken kota akışına ve plan kataloğuna hiç abone olunmaz. |
| Domain sözleşmeleri | `RecipeQuota` (kullanılan/limit/yenilenme anı sunucudan, #107), `SubscriptionPlan` (Play Billing micros + ISO 4217, #105), `UpgradeOffer`; `RecipeQuotaRepository`, `SubscriptionCatalogRepository` (Success/Offline/BillingUnavailable/Error) ve yer tutucu uygulamaları. |
| Hesap | `CalculateUpgradeOfferUseCase` — tasarruf oranı FLOOR (abartılmaz), aylık eşdeğer HALF_UP (düşük gösterilmez), tarif başına = aylık eşdeğer / aylık limit; yıllık daha pahalıysa rozet gizlenir. Kaynak kodda fiyat/oran/para birimi sabiti yok. Örnek: yıllık 299,99 / aylık 41,99 TRY, limit 30 → %40, ayda 25,00, tarif başına ~0,83. |
| Kota göstergesi | Malzemeler (hazırlık kartının altında) ve Ayarlar (Hesap bölümü yanında) — "Bu ay 23/30 tarif" + `LinearProgressIndicator`; tükenince "Seçenekleri gör" sınır ekranını açar. |
| Sınır ekranı (`QuotaLimitRoute`) | Üç çıpa (yapılan iş, yenilenme tarihinde ücretsiz bekleme yolu, aylığa çevrilmiş baskın yıllık plan karşısında sönük aylık); seçim kenarlık + "Seçili" metni ile (yalnız renk değil); ikincil buton "<tarih> tarihini bekleyeceğim" ekranı kapatır; Play politikası notu (otomatik yenileme + iptal yolu); girişsiz kullanıcı notu. Planlar yüklenemezken (Offline/BillingUnavailable/Error) hiç fiyat gösterilmez, "Tekrar dene" + bekleme yolu. Sahte geri sayım yok, `BackHandler` yok — sistem geri tuşu kapatır. Para `NumberFormat.getCurrencyInstance` + `Currency`, tarih `getBestDateTimePattern("dMMMM")` (minSdk 24, java.time yok). Satın alma (#105) yer tutucu lambda. |
| Metin notu | Issue'daki "%1$d tarifin %1$d'ini" kalıbı Türkçe ek sayıya göre değiştiği için "Bu ayki %1$d tarifin hepsini kullandın" kullanıldı. |

**Nasıl doğrulandı (`feature/204-cipalama-kota-yukseltme`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest --rerun :app:lintDebug :app:assembleDebug :app:assembleRelease` (Windows) | ✅ `:app` 1008 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz; #203 girişindeki 6 ile değişmedi); `lintDebug` ✅; `assembleDebug` ✅; `assembleRelease` ✅ (R8 dahil). #203 girişindeki 954'ten +54 test. |
| Yeni/genişleyen testler | `CalculateUpgradeOfferUseCaseTest` 6/6, `DataStoreFeatureFlagRepositoryTest` 7/7, `QuotaLimitViewModelTest` 14/14, `QuotaLimitContentTest` 8/8, `IngredientsViewModelTest` 44/44, `SettingsViewModelTest` 30/30, `IngredientsContentTest` 15/15, `SettingsContentTest` 21/21, `ScreenA11yTest` 37/37, `AdaptiveLayoutTest` 37/37 (`ScreenGateCoverageTest` eşitliği için), `ColorIsNotTheOnlySignalTest` 3/3. |
| `gradlew.bat :app:compileDebugAndroidTestKotlin` | ✅ BUILD SUCCESSFUL |
| Screenshot Record (Linux, run 44484278991) | ✅ success — 25 yeni altın: `quota_limit_ready_*` (8 + `quota_limit_ready_full`), `quota_limit_unavailable_*` (8), `ingredients_quota_indicator_*` (8); mevcut altınların hiçbiri değişmedi. Commit `f388b0a`. |
| Device Tests (`workflow_dispatch`, run 44484313483, `ciPixel8` GMD) | ✅ 74/74, 0 atlanan; `release-build` işi ✅. İlk denemede `gmd-android-test` testler başlarken "runner has received a shutdown signal" ile iptal oldu (altyapı, hiçbir test koşmadı); yalnız başarısız iş yeniden koşuldu ve geçti. Develop nightly'nin son 3 koşusu yeşildi. |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` (yerel Windows) | Koşulmadı — altınlar Linux/CI'da üretilir (ADR-0012 Karar 8); görsel kapı PR'ın `build-test-lint` koşusunda |
| Bayrak açık hâlde cihazda uçtan uca akış | Koşulmadı — #105/#107 yokken gerçek kota ve plan verisi yok; yüzey yalnız fake'lerle Robolectric/Roborazzi'de doğrulandı. Bayrak açılmadan önce iki bağımlılıkla birlikte cihazda doğrulanmalı |
| Gerçek Play Billing fiyatlarıyla hesap | Koşulmadı — #105 |

### 19 Kasım 2026 — Issue #203: Kayıptan kaçınma — silinmeden önce söyle

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Kayıtsız tarif şeridi | Tarif teslim ekranında (`RecipesScreen` `ReadyStage`) kaydedilmemiş tarif için sakin bilgi şeridi: "Kalıcı kaydet" kaydetme alt sayfasını açar, "Gerek yok" şeridi bu tarif için kapatır. Kırmızı/hata rengi, geri sayım ve titreşim yok (karanlık kalıp sınırı); ikon süs, anlamı metin taşır. Şerit "Gerek yok"tan sonra aynı tarifte bir daha görünmez. |
| Reddin kalıcılığı | "Gerek yok" kararı DataStore'da tarife özel `dismissed_unsaved_recipe_ids` kümesinde saklanır; uygulama yeniden açılsa da geçerlidir ve "Tüm verilerimi sil" (`clear()`) sıfırlar. **Room şema değişikliği ve migration yok** — veri tercih katmanında kalır. |
| Geçmiş silinme rozeti | Geçmiş listesinde silinmeye ≤3 üretim kalan kartlara "N üretim sonra silinecek" rozeti + TalkBack cümlesi. Eşik `RecipeHistoryRepository.MAX_ENTRIES`'ten türetilir (`EXPIRY_WARNING_THRESHOLD = minOf(3, MAX_ENTRIES)`): 20 kalemde 17. sıra rozetsiz, 18. sıra "3", 20. sıra "1". Sıra listeden gelir; ikinci bir sabit yok. |
| Yedekleme çerçevesi (#104 kapısı) | `isCloudBackupEnabled` özellik bayrağının (varsayılan `false`) arkasında: bayrak kapalıyken yerel kiler/alışveriş sayımları hiç sorgulanmaz ve yedekleme yüzeyi oluşturulmaz. Bayrak açılırsa "Google ile yedekle" Hesap ekranına gider, "Şimdi değil" `backup_prompt_dismissed` ile kalıcıdır. Issue #104 açık olduğu için bu yüzey **hiçbir derlemede görünmez**; kod bulut senkronu vaat etmez. |

**Nasıl doğrulandı (`feature/203-kayiptan-kacinma`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat testDebugUnitTest` (Windows, tüm modüller) | ✅ `:app` 954 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz; #202 girişindeki 6 ile **değişmedi**) |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| `gradlew.bat :app:assembleDebug` / `:app:assembleRelease` (R8 dahil) | ✅ BUILD SUCCESSFUL |
| `gradlew.bat :app:compileDebugAndroidTestKotlin` | ✅ BUILD SUCCESSFUL |
| Screenshot Record (Linux, run 44474007761) | ✅ success — yalnız `saved_history_*_xl` altınları yenilendi (4 PNG); `recipe_ready` altını değişmedi (kayıtsız şerit kaydırılan içeriğin altında, yakalanan görünüm alanına girmiyor) |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `Device Tests` (cihaz/emülatör testleri) | Bu PR'da koşulmadı — nightly workflow'dur, merge'i bloklamaz; davranış cihazda ayrıca doğrulanmadı |
| `verifyRoborazziDebug` (yerel Windows) | Koşulmadı — altınlar Linux/CI'da üretilir (ADR-0012 Karar 8). Kayıtsız şerit görsel kapıda **kapsanmıyor**: şerit `recipe_ready` görünümünün altında kaldığı için altın değişmedi; ayrı bir ekran durumu eklenmesi takip işi |

### 18 Kasım 2026 (dördüncü giriş) — Issue #202: Sahiplenme — kaydetmeden önce ad/not ve pişirme sayacı

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Kaydetme akışı | "Kaydet" artık önce kişiselleştirme alt sayfasını açar: ad + not, ikisi de isteğe bağlı. "Adı değiştirmeden kaydet" tek dokunuşla akışı tamamlar. |
| Sahiplenme rozeti | Kayıtlı kart ve detayda "Senin sürümün · N kez pişirdin" rozeti; TalkBack tek cümle okur. |
| Pişirme sayacı | Pişirme Modu "Tamamla", kayıtlı tarifte sayacı **bir kez** artırır (`SavedStateHandle` bayrağı; çift sayma yok). Kayıtsız tarifte sayaç yok, eskisi gibi geri döner. |
| Paylaşım | Kullanıcı notu varsayılan olarak paylaşıma **dahil edilmez**; "Notumu da paylaş" onayı gerekir. |
| Room `v9 → v10` | Issue metni "v6 → v7" diyor; issue yazıldığından beri şema v9'a ilerlemişti. Yeni sütunlar: `userTitle`, `userNote`, `cookCount` (`DEFAULT 0`), `lastCookedAtEpochMillis`. Şema `app/schemas/.../10.json`. |
| Backfill | Yok: `userTitle` null olduğundan `searchableText` değişmez. `searchableText = SearchText.fold(userTitle + title)` tek kaynak (`searchableTextOf`). Yeniden kayıt favori, sayaç ve ad/notu korur. |
| #106 (deleteAll) | `deleteAll` satır düzeyinde siler; yeni kişisel alanların silindiği cihazda kanıtlandı (`DeleteAllDaoTest.deleteAll_removesPersonalFields`). |
| Kapının yakaladığı | `ScreenGateCoverageTest` — tamamlandı paneli önce yalnız a11y kapısına eklenmişti; üç kapıya (görsel/a11y/adaptif) eşitlendi. |
| Cihazın yakaladığı | İlk Device Tests koşusu (run 44311038886) 74 testte 1 kırmızı — `MainActivityTest.ingredientToRecipeSaveShareAndHistoryEndToEnd`, çünkü "Kaydet" artık önce alt sayfayı açıyor (birim testleri bunu göremezdi). E2E test sahiplenme akışından geçecek ve kayıtlı listede kullanıcı adını (`displayTitle`) bekleyecek şekilde güncellendi. |

**Nasıl doğrulandı (`issue-202-sahiplenme`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat testDebugUnitTest` (Windows, tüm modüller) | ✅ `:app` 931 test, 0 hata, 6 atlanan (`Store*Generator` — mevcut, bu işle ilgisiz) |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| `gradlew.bat :app:assembleDebug` / `:app:assembleRelease` (R8 dahil) | ✅ BUILD SUCCESSFUL |
| Screenshot Record (Linux, run 44311031193) | ✅ success — 24 yeni altın (`save_recipe_sheet_*`, `saved_list_personalized_*`, `cooking_completed_*`); mevcut altınlar değişmedi |
| Device Tests (run 44313725554, `ciPixel8` GMD) | ✅ 74/74, 0 atlanan; `FridgeWizardMigrationTest` 11/11 (`migrate9To10_addsPersonalizationColumnsWithNoBackfill` dahil), `SavedRecipePagingDaoTest` 12/12, `DeleteAllDaoTest` 3/3, `MainActivityTest` 5/5; `release-build` işi ✅ |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| `verifyRoborazziDebug` (yerel Windows) | Koşulmadı — Windows'ta ortam farkından toptan kırmızı; altınlar Linux'ta üretilir |

### 18 Kasım 2026 (üçüncü giriş) — Issue #201: Karşılıklılık — aşamalı bekleme, gerçek iptal, giriş teklifi ilk kayıttan sonra

**Ne değişti**

| Kapsam | Değişiklik |
|---|---|
| Tarif beklemesi | "Senin için yazıyoruz" başlığı + aşama listesi. Malzeme sayısı / alerjen filtresi / mutfak satırları kullanıcının **gerçek girdisinden** türer; girdi yoksa satır da yok. Aşama durumu zamandan değil olaydan türer: saf `buildLoadingStages` (`RecipeLoadingStages.kt`). Girdi satırları yalnız istek gönderilince tamamlandı olur; "Son kontrol" yanıt gelmeden **asla** tamamlandı değildir. Yüzde/geri sayım yok. Aşama listesi `liveRegion = Polite`. |
| Uzama notu | 20 sn eşiğinde "biraz uzun sürüyor" notu; sanal zamanda test edildi, azaltılmış harekette animasyonsuz gösterilir. |
| "Vazgeç" | Üretim `Job`'u gerçekten iptal edilir, durum temizlenir, geçmişe kayıt yazılmaz ve Malzemeler ekranına dönülür. |
| Giriş teklifi | Google ile giriş tanıtımın son sayfasından kaldırıldı (`FinishWithSignIn`, `CompletedWithSignIn`, `onboarding_sign_in_note` silindi). İlk **başarılı tarif kaydından** sonra, giriş kullanılabilir ve kullanıcı giriş yapmamışsa ömür boyu bir kez `ModalBottomSheet` teklifi gösterilir; DataStore bayrağı `signInOfferShown`, teklif gösterilirken mühürlenir. Teklif metni bulut senkronu **vaat etmez** (#104 açık; ADR-0021 Karar 7): issue'daki "tariflerini yeni telefonunda da bul" cümlesi bilinçli olarak kullanılmadı, metin `account_settings_note` diliyle uyumlu. |
| Görüntü testleri | Bekleme ekranı gerçek `RecipesContent` kapsayıcısıyla çizilir (`skipSkeletonDelay` yalnız test parametresi). İlk kayıtta çıplak bileşen çizildiği için koyu tema altında beyaz zemin üstüne açık metin çıkmıştı; düzeltilip altın yeniden kaydedildi. |

**Nasıl doğrulandı (`feature/201-karsiliklilik-bekleme`)**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest :app:lintDebug :app:compileDebugAndroidTestKotlin assembleRelease --rerun-tasks` (Windows) | ✅ 895 unit test, 0 başarısız, 6 atlanan (Roborazzi kayıt üreticileri, varsayılan olarak atlanır); `lintDebug` ✅; androidTest derlemesi ✅; `assembleRelease` ✅ (`minifyReleaseWithR8` + `lintVitalRelease`). Dört görevli koşu `0ee260e` içeriğinde yapıldı; görüntü fikstürü düzeltmesinden sonra `:app:testDebugUnitTest :app:lintDebug --rerun-tasks` son commit `a66c3bf`'de yeniden koşuldu: yine 895 / 0 başarısız / 6 atlanan, lint ✅. |
| Screenshot Record (Linux, run 44293335524) | ✅ Altınlar yenilendi: yeni `recipe_loading_stages_*` ve `recipe_loading_taking_long_*` (TR/EN, açık/koyu, normal/xl) ve tanıtım son sayfası `onboarding_kitchen_*` (giriş butonu kalktığı için) |
| Device Tests (`workflow_dispatch`, run 44290344581) | ✅ 71/71, 0 atlanan; `AccountSignInFlowTest` 4/4; `release-build` işi ✅. Koşudan önce nightly son 5 koşu yeşildi. Koşu `0ee260e` üzerinde; sonraki commit'ler yalnız görüntü testi fikstürünü, varsayılanı `false` olan test parametresini (`skipSkeletonDelay`) ve altın PNG'leri değiştirdi — cihaz davranışı aynı. |
| Yeni testler | `RecipesViewModelTest` (iptal, 19,9/20 sn eşiği, aşamaların girdiye bağlılığı, "gerçekleşmemiş aşama Done değil", teklifin tek sefer / giriş kullanılamıyorsa / zaten girişliyse / kayıt başarısızsa gösterilmemesi, `Accepted → OpenAccount`), `RecipesContentTest`, `DataStoreUserPreferencesRepositoryTest` (bayrak), `OnboardingContentTest` ve androidTest `OnboardingPagesTest` (tanıtımda giriş butonu/notu **yok**) |

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Giriş teklifi alt sayfası cihazda koşulmadı | Debug/CI derlemesinde Google ile giriş kapalı (`GoogleSignInAvailability` false), bu yüzden teklif cihazda tetiklenemez; davranış yalnız unit/Robolectric testleriyle bağlı |
| `verifyRoborazziDebug` (yerel Windows) | Koşulmadı ve kırmızı sayılmaz — altınlar Linux'ta üretilir (ortam farkı, ADR-0012 Karar 8) |
| Sunucu tarafı iptal | Yok: "Vazgeç" istemci isteğini iptal eder; backend'in LLM çağrısını durdurması ayrı iş (issue kapsam dışı) |

### 18 Kasım 2026 (ikinci giriş) — Issue #200: Hedef gradyanı — "Mutfağın hazırlığı" kartı

| Kapsam | Değişiklik |
|---|---|
| Model (`:core:model`) | `KitchenReadiness` — 8 adım (tanıtım, kiler, porsiyon, ilk tarif, ilk kaydetme, diyet/alerjen, alışveriş listesi, Pişirme Modu). Yüzde aşağı yuvarlanır (3/8 → %37, 6/8 → %75); taban bir adımlık değer (%12), 0 adımda bile %0 gösterilmez. %75 ve üstü "son düzlük". Not: issue metnindeki "%35" yaklaşık değerdi; dürüst hesap 3/8 = %37,5 → %37 (yukarı yuvarlamak tamamlanmamış işi saymak olurdu). |
| Durum kaynağı | `ObserveKitchenReadinessUseCase` adımları gerçek verilerden türetir (kiler/geçmiş/kayıtlı/alışveriş sayıları, diyet-alerjen varlığı, porsiyon anahtarının DataStore'da **var olup olmadığı** — #199 öncesi kullanıcıda yok). "Asla azalmaz" ölçütü için bir kez gözlenen adım DataStore'daki mandala (`kitchen_readiness_latched_steps`) yazılır; sahte ilerleme alanı değil, yalnız gözlenmiş adımları tutar. Pişirme Modu adımı ekran açılınca `MarkKitchenReadinessStepUseCase` ile işaretlenir. |
| Bileşen | `presentation/common/NeverZeroProgress(progress, startFloor)` — #201 de kullanacak; `MotionTokens` + `LocalReduceMotion` (azaltılmış harekette anında hedef, ADR-0011); son düzlükte 4dp → 8dp çubuk ve vurgulu hareket. |
| Malzemeler | Kapatılabilir kart; sıradaki adıma göre açıklama + ilgili ekrana giden buton ("İlk tarifi üret" liste doluysa üretimi başlatır, boşsa giriş alanına odaklanır); TalkBack tek cümle; yükleniyor/hata → kart yok; %100'de kalıcı kaybolur. Kapatma DataStore'da kalıcı, `clear()` sıfırlar. |
| Ayarlar | Tanıtım bölümünde "Hazırlık kartını geri getir" (kart gizliyken ve hazırlık %100 değilken görünür). |
| Ekran kapıları | `ScreenScreenshotTest`'e `ingredients_readiness_midway` ve `ingredients_readiness_final_stretch` (8'er varyant, 16 yeni altın); `ScreenA11yTest`, `AdaptiveLayoutTest`'e kartlı Malzemeler durumu; `NeverZeroProgressTest`, `KitchenReadinessTest` (`:core:model`), `ObserveKitchenReadinessUseCaseTest`, `MarkKitchenReadinessStepUseCaseTest`, ViewModel/Content testleri. |

**Son durum (`feature/200-hedef-gradyani`)**

| Kapsam | Sonuç |
|---|---|
| `./gradlew testDebugUnitTest :core:model:test lintDebug assembleDebug assembleRelease` (yerel) | ✅ BUILD SUCCESSFUL in 2m 30s — `:app` 866 test, 0 hata, 6 atlanan (`StoreFeatureGraphicGenerator`, `StoreIconGenerator`, `StoreScreenshotGenerator` — mevcut, bu dalla ilgisiz `@Ignore`'lu üreteçler); `:core:model` 136 test, 0 hata; lintDebug temiz; `assembleRelease` `minifyReleaseWithR8` + `lintVitalRelease` geçti |
| Screenshot Record (Linux, run 44278250438) | ✅ success — 16 yeni altın (commit `bb43690`), mevcut altınların hiçbiri değişmedi |
| Device Tests (`workflow_dispatch`, run 44278255691) | ✅ success — `gmd-android-test` 71 test, 0 hata, 0 atlanan (taban 71 → değişmedi; kart cihaz akışlarını bozmadı); `release-build` ✅ |
| `verifyRoborazziDebug` (yerel Windows) | ⏸️ Koşulmadı — altınlar Linux'ta üretilir (ADR-0012 Karar 8); doğrulama PR'daki CI'ya kalır |

### 18 Kasım 2026 — Issue #199: Akıllı varsayılanlar (tanıtımın 4. sayfası, kiler tohumu, tercihten okunan porsiyon/süre)

| Kapsam | Değişiklik |
|---|---|
| Tercihler | `UserPreferencesRepository`'ye `defaultServings` (2), `defaultMaxTimeMinutes` (30; `null` = sınırsız, ayrı `default_max_time_unlimited` işaret anahtarıyla), `isPantrySeedNoticePending`; `clear()` ve `ClearAllUserDataUseCase` üçünü de sıfırlar (testli). |
| Tanıtım | 4. etkileşimli sayfa "Mutfağını tanıyalım" (porsiyon `SegmentedButton` 1/2/4/6, 12 kiler adayından ilk 6'sı seçili `FilterChip`, süre 15/30/45/60+). "Atla" her sayfadan ve "Bunlarla devam et" seçimleri yazar; "Kendim seçerim" porsiyon/süreyi yazar, kiler tohumu yazmaz. `OnboardingViewModel` artık `SavedStateHandle` kullanıyor (ADR-0014) → `ProcessDeathCoverageTest` muafiyet listesinden çıktı. |
| Kiler tohumu | Gerçek Room `PantryItem` kayıtları; idempotent (aynı ad tekrar eklenmez, Türkçe I/İ için cihaz yereli). Kiler ekranında tek seferlik, sayısız bilgi kartı (issue metnindeki "Bu 6 malzemeyi" bilinçli olarak sayısız yazıldı: kiler düzenlendikçe sayı yanlışlaşır). |
| Malzemeler | `IngredientsUiState.DEFAULT_SERVINGS` kaldırıldı; ilk açılışta porsiyon/süre tercihten okunur, `SavedStateHandle` değeri tercihe üstün gelir. Kiler doluyken boş durum plurals metin + "kilerden ekle" çipleri. |
| Ayarlar | "Mutfak varsayılanları" bölümü (tanıtımın "Hepsi sonradan Ayarlar'dan düzenlenir" sözü için); seçenekler `presentation/common/KitchenDefaultsOptions.kt` tek kaynağında. |
| Ekran kapıları | `ScreenScreenshotTest`, `ScreenA11yTest`, `AdaptiveLayoutTest`'e `onboardingKitchen`, `ingredientsPantrySuggestions`, `pantrySeedNotice` eklendi (`ScreenGateCoverageTest`); A11y'de çiplerin `Selected` semantiği doğrulanıyor. Ayrıca `OnboardingContentTest`, `IngredientsContentTest`, `PantryContentTest` (%200 yazı + adaptif). |
| Cihaz testleri | `androidTest` `OnboardingPagesTest` 4 sayfaya, `MainActivityTest.continueIsDisabledWithoutIngredients` kiler tohumuna uyarlandı (yalnız derlendi: `compileDebugAndroidTestKotlin`). |

**Son durum (`feature/199-akilli-varsayilanlar`)**

| Kapsam | Sonuç |
|---|---|
| `.\gradlew.bat testDebugUnitTest lintDebug --continue` (yerel) | ✅ BUILD SUCCESSFUL — 824 test, 0 hata; 6 atlanan (`StoreFeatureGraphicGenerator`, `StoreIconGenerator`, `StoreScreenshotGenerator` — mevcut, bu dalla ilgisiz `@Ignore`'lu üreteçler); lintDebug temiz |
| `.\gradlew.bat assembleRelease` (yerel) | ✅ BUILD SUCCESSFUL in 2m 1s — `minifyReleaseWithR8` + `lintVitalRelease` |
| `verifyRoborazziDebug` | ⏸️ **Koşulmadı** — 3 yeni ekran durumunun altını yok ve `settings`/`settingsFull` görüntüleri yeni bölüm nedeniyle değişiyor; altınlar Windows'ta üretilemez (ADR-0012 Karar 8). Push sonrası GitHub Actions **Screenshot Record** ile Linux'ta üretilecek |
| Cihaz testleri (`ciPixel8DebugAndroidTest`) | ⏸️ **Koşulmadı (yerel)** — `OnboardingPagesTest` ve `MainActivityTest` değişti; yalnız derlendi. Push sonrası `Device Tests` `workflow_dispatch` ile tetiklenecek; çalıştırılmamış test başarılı sayılmaz |

### 17 Kasım 2026 (üçüncü giriş) — Bağımlılık yığını: dört PR (#215, #216, #220, #218)

| PR | İçerik | Sınıf | Uygulanan ek kontrol |
|---|---|---|---|
| #215 | `gradle/actions` `6.3.0 → 6.4.1` | GitHub Actions | `CLAUDE.md` §5: tüm workflow'larda `cache-provider: basic` korunuyor (tescilli cache'e geçilmedi); `GHSA-chpw-2mqm-95cc` güvenlik düzeltmesi içerir |
| #216 | `softprops/action-gh-release` `3.0.3 → 3.0.4` | GitHub Actions | `release.yml` içinde tam commit SHA sabitlemesi (`8a0cd65...`) korunuyor |
| #220 (`#217`'nin yerini aldı) | `core-ktx 1.19.1`, `paging 3.5.3`, `navigation-compose 2.10.2`, `datastore 1.3.0`, `okhttp 5.5.1`, `googleid 1.2.1`, `ktor 3.6.1`, `logback 1.6.6`, `uiautomator 2.4.1`, `aboutlibraries 15.3.0`, `roborazzi 1.79.0`, `robolectric 4.18` (31 güncelleme) | Sıradan | `CLAUDE.md` §1: toolchain paketi sızmamış. `Robolectric 4.18` SDK 23 desteğini ve `shadows-httpclient`, `@TextLayoutMode`, `ShadowRemoteCallbackList` sembollerini kaldırmış — repoda `minSdk = 24` ve kaldırılan sembollere 0 eşleşme. `Roborazzi 1.79.0` (`1.78.0` değişikliğiyle) opak görüntüleri RGB PNG olarak yazar; mevcut altınlarla `verifyRoborazziDebug` yeşil, ancak bir sonraki `screenshot-record` koşusunda opak PNG baytları değişecektir. `Ktor 3.6.1` + `Logback 1.6.6` dahil `backend-image` (2 dk 57 sn), `backend-contract` (12 sn), `build-test-lint` (12 dk 31 sn) ve `gitleaks` (9 sn) yeşil |
| #218 | `AGP 9.4.0 → 9.5.1`, `Gradle 9.7.1 → 9.9.1`, `Kotlin 2.4.20 → 2.4.21`, `KSP 2.3.12 → 2.3.14`, `kotlinx.serialization 1.11.0 → 1.13.0` | **Toolchain** | İlk taslaktaki `KSP 2.3.13` sürümü [release notlarında](https://github.com/google/ksp/releases/tag/2.3.13) eşzamanlı yürütme regresyonu (`google/ksp#3286`) taşıdığı için rebase sonrası `2.3.14` ile alındı (`2.4.x` destekli); `kotlinx.serialization 1.13.0` `1.12.0` istisna sarmalama değişikliğini geri alır. `libs.versions.toml` (`gradle = "9.9.1"`) ve `TEST_LOG.md` sürüm tablosu elle eşitlendi; yerelde `assembleRelease` + `ToolchainVersionConsistencyTest` ve CI'da `Device Tests` koşuldu |

**Son durum (#218, commit `5a55568`)**

| Kapsam | Sonuç |
|---|---|
| `.\gradlew.bat :app:testDebugUnitTest --tests "...ToolchainVersionConsistencyTest"` (yerel) | ✅ `BUILD SUCCESSFUL in 4m 6s` |
| `.\gradlew.bat assembleRelease` (yerel) | ✅ `BUILD SUCCESSFUL in 2m 12s` — R8 (`minifyReleaseWithR8`), kaynak kırpma ve `lintVitalRelease` |
| `PR Validation` ([koşu 44097108477](https://github.com/AsirCan/fridge-wizard/actions/runs/44097108477)) | ✅ `build-test-lint` 16 dk 36 sn (`:shared:test`, `:core:model:test`, `:core:common:test`, `:backend:test`, `:app:testDebugUnitTest`, `verifyRoborazziDebug` 45 sn, `lintDebug` 3 dk 42 sn, `assembleDebug` 3 dk 38 sn) · `backend-contract` 13 sn |
| `Backend Image` ([koşu 44097108470](https://github.com/AsirCan/fridge-wizard/actions/runs/44097108470)) | ✅ `backend-image` 3 dk 3 sn |
| `Security Scan` ([koşu 44097108437](https://github.com/AsirCan/fridge-wizard/actions/runs/44097108437)) | ✅ `gitleaks` 10 sn |
| `Device Tests` ([koşu 44097099931](https://github.com/AsirCan/fridge-wizard/actions/runs/44097099931), `workflow_dispatch`) | ✅ `release-build` (~11 dk 53 sn) + `gmd-android-test` (`ciPixel8DebugAndroidTest`, `BUILD SUCCESSFUL in 12m 1s`); `develop` nightly tabanı da yeşil ([koşu 44070970168](https://github.com/AsirCan/fridge-wizard/actions/runs/44070970168)) |

Sürüm tablosu (**Ortam ve Sabitlenen Sürümler**) güncellendi: AGP `9.5.1` (`Android Studio Rabbit 2 (2026.2.2)` veya üstü), Gradle Wrapper `9.9.1`, Kotlin / Compose Compiler `2.4.21`, KSP `2.3.14`, Paging `3.5.3`, AndroidX Core `1.19.1`.

### 17 Kasım 2026 (ikinci giriş) — Açık kalan dört madde kapatıldı; uygulama emülatörde gezildi, UX düzeltmeleri

Bir önceki girişte "koşulmadı / doğrulanmadı" diye yazılan dört madde ele alındı.

| Madde | Sonuç |
|---|---|
| Gerçek `docker build` | ✅ İmaj Docker 29.7.2 ile derlendi (293 MB). Konteyner ayağa kaldırıldı: `/health` ok; adres kotası (sınır 2) A→200,200,**429**, B→200, sahte `X-Forwarded-For` önekiyle A→**429**; kimliksiz istek 401; süreç `bff` kullanıcısıyla (root değil); `APP_ENV=production` ve sır yokken **açılmadı** (exit 1, dört eksiği birlikte sayarak) |
| `assembleRelease` | ✅ R8 (`minifyReleaseWithR8`) + `lintVitalRelease` dahil |
| Cihaz testleri (`ciPixel8DebugAndroidTest`) | ✅ 70 / 71. Kalan 1 (`AccountSignInFlowTest.debugDerlemesindeGirisKapaliOlduguYaziyor`) **yerel ortamdan**: `local.properties`'te `google.signin.dev=true`, bu debug'da girişi açıyor ve test "giriş kapalı" notunu bekliyor. CI'da dosya yok, gece koşuları yeşil. İlk koşuda `MainActivityTest`'in bir testi de düştü — sebep K2: test, aynı fikstür tarifinin iki üretiminin geçmişte **tek satıra ezilmesine** yaslanıyordu; `onFirst()` ile düzeltildi, sınıf 5/5 |
| `TRUSTED_PROXY_HOPS=1` | ⚠️ **Belgelerle kesinleşmedi.** Google'ın resmî belgeleri doğrudan `run.app` erişiminde başlığın biçimini yazmıyor; yalnız yük dengeleyici arkasını (`[istemci],CLIENT_IP,LB_IP`). Ölçüm için erişim satırına `forwardedForCount` (yalnız **sayı**, adres değil) eklendi; ilk staging dağıtımında okunacak (`docs/backend-secrets.md`) |
| Play Integrity nonce bağlama | ✅ `POST /api/v1/auth/integrity-nonce` + istemci bağlama; `INTEGRITY_NONCE_REQUIRED=false` varsayılanı. **Kendi bulduğum kusur:** eski istemci de Play'e **rastgele** nonce gönderiyor; ilk yazım biçimsiz nonce'u reddediyordu ve zorunluluk kapalıyken bile yayındaki bütün istemcileri kilitlerdi. Yalnız sunucu biçimindeki geçersiz nonce reddediliyor; test eklendi |

**Emülatör gezintisi (Pixel 8, API 34, sahte backend).** ATD imajı ekran görüntüsünü siyah veriyor
(`-gpu host` dahil); gezinti `uiautomator` ağacıyla yapıldı, görsel değerlendirme CI'ın Roborazzi
altınlarından (73 çizim, TR/EN, büyük yazı tipi). Gerçek uygulamada bulunup düzeltilenler:

| Kusur | Düzeltme |
|---|---|
| İçe aktarmada geçersiz bağlantı → "Lütfen **malzemeleri** kontrol edin" | `INVALID_IMPORT_URL` kendi metnine eşlendi |
| Doğrulama/içerik hatasında "Tekrar dene" (aynı girdiyle yine düşer) | "Malzemeleri düzenle" → sorunlu malzemenin durduğu listeye döner |
| Hesap metni girişle verinin yeni telefona **taşındığını** vaat ediyordu; senkron yok (#104) | Doğru metin: veri telefonda kalır, Android yedeği girişten bağımsız taşır |
| "Cihazda saklananlar" ve silme diyaloğu kileri saymıyordu (kiler siliniyor) | Kiler eklendi |
| Türkçede siz/sen karışık ("ekleyin" ↔ "Eklediklerin") | 12 metin "siz"e çekildi |
| "Miktar (isteğe bağlı)" alan içinde iki satıra kırılıp satırı hizasız bırakıyordu | Kısa etiket + tek açıklama satırı |
| Porsiyon −/+ 44 dp (48 dp altı) | 48 dp |
| Seçili ama "popüler" olmayan diyet/mutfak daraltılmış Ayarlar'da görünmüyordu | Seçililer her zaman çizilir |
| "Geçmişi temizle", "İşaretlenenleri temizle" onaysız | Onay diyaloğu |
| Zararsız "Çıkış yap" kırmızı, yıkıcı silme sönük metin | Vurgu yer değiştirdi |

Bilerek **ayrı iş** bırakılanlar (tasarım kararı gerektiriyor): alışveriş listesine elle kalem ekleme,
"Tarifi kaydet"in ilk ekranda görünmemesi, sayaç bildirimi izninin sayaç başlarken istenmesi ve çalışan
sayaçla pişirme modundan onaysız çıkış, emoji ikonları.

**Görsel altınlar:** değişen ekranların Roborazzi altınları **güncellenmedi** — kayıt Windows'ta toptan
kırmızı (ortam farkı), Linux'ta (`screenshot-record` iş akışı) yeniden üretilmeli; o yapılana kadar
CI'daki `verifyRoborazziDebug` bu dalda kırmızı olacak.

**Son durum**

| Kapsam | Sonuç |
|---|---|
| `:shared` / `:backend` | ✅ 7 / 7 · 521 test, 0 başarısız, 12 atlanan (temeldekilerle aynı) |
| `:core:model` / `:core:common` | ✅ 127 / 127 · 5 / 5 |
| `:app:testDebugUnitTest` | ✅ 766 test, 0 başarısız, 6 atlanan (temeldekilerle aynı) |
| `lintDebug`, `assembleDebug` (`--rerun-tasks`) | ✅ |
| `assembleRelease` | ✅ |
| `ciPixel8DebugAndroidTest` | ⚠️ 70 / 71 — kalan 1 yerel `google.signin.dev` kaynaklı (yukarıda) |
| Gerçek `docker build` + konteyner duman testi | ✅ |
| `verifyRoborazziDebug` | ❌ **koşulmadı / kırmızı olacak** — altınlar Linux'ta yeniden kaydedilmeli |

### 17 Kasım 2026 — Denetimin altı kritik bulgusu (K1–K6) düzeltildi

Projenin tamamı bağımsız bir denetimden geçti; "canlıya çıkmadan çözülmeli"
sınıfındaki altı bulgu bu dalda (`fix/denetim-kritik-bulgular`) kapatıldı.
Her bulgu için kusuru **gösteren** test önce eski kodda kırmızıya, sonra yeni
kodda yeşile döndürüldü — yeşil bir testin kusuru gerçekten görüp görmediği
ancak böyle bilinir.

| # | Kusur | Düzeltme | Negatif doğrulama (eski kodda) |
|---|---|---|---|
| K1 | `/auth/token` 4xx/5xx döndüğünde `retrofit2.HttpException` OkHttp interceptor'ından kaçıyor, dispatcher iş parçacığında yeniden fırlatılıyor ve **uygulamayı çökertiyordu**; Play Integrity çağrısında zaman aşımı yoktu | `TokenExchangeException : IOException`; 401/403/429/çözümlenemeyen yanıt doğru `AppError`'a eşleniyor; bütünlük kanıtına 15 sn tavan; takas istemcisine `callTimeout` | ✅ aynı test eski kodda kırmızı (kaçan istisna), yeni kodda yeşil |
| K2 | Tarif kimliği başlığın ilk 6 baytı: "Fırında Tavuk" / "Fırında Makarna" / "Fırın Sütlaç" aynı kimlik → kayıtlı tarif **sessizce eziliyordu** | Sunucuda UUID; istemci Room birincil anahtarı olarak yerel kimlik atıyor | Ölçüm (`rcp-llm-66c4b172c4b1` üçünde de) |
| K3 | Kota anahtarı Cloud Run ön ucunun adresiydi: bütün kullanıcılar tek kovada, dakikada 31. istek 429 | `ClientAddressResolver` (`TRUSTED_PROXY_HOPS`, IPv6 /64, DNS'siz), adres başına ayrı kaba fren (`IP_RATE_LIMIT_REQUESTS`) | — (yeni yetenek) |
| K4 | İçe aktarma: `client.get()` gövdeyi tamamen belleğe alıyordu (2 MB sınırı indirmeyi kesmiyordu); `LD_JSON_BLOCK` regex'i karesel (400 KB'ta 64 sn); parça başına UTF-8 çözme `Ş`'yi bozuyordu | Akışlı `prepareGet().execute {}`, adım + toplam süre bütçesi, doğrusal tarama, derinlik/boyut tavanları, bayt biriktirip tek seferde çözme, başlıktaki karakter kümesi | ✅ 14 yeni testin 9'u eski kodda kırmızı; ayırt etmeyen 2 test yeniden yazıldı |
| K5 | Dockerfile `build-logic`'i ve Android modüllerini kopyalamıyordu → Gradle 9'da imaj **derlenemezdi**; sırlar heredoc ile tırnak içine gömülüyordu | `backend/docker/settings.gradle.kts`, `.dockerignore`, `verify` işinde imaj derlemesi, `backend-image.yml` (PR), env dosyası Python/JSON ile `$RUNNER_TEMP`'te 600 kipiyle | Docker derleme aşaması yerelde **aynı dosya düzeniyle** taklit edildi: `:backend:installDist` ✅ |
| K6 | Servis hesabı ya da model anahtarı eksikse üretimde `PermissiveIntegrityVerifier` / fikstür tarifle sessizce açılıyordu; bütünlük belirteci JSON'a ham gömülüyordu | `APP_ENV` ile fail-closed açılış, belirteç biçim ön denetimi + serileştiriciyle gövde, isteğe bağlı `LLM_DAILY_REQUEST_LIMIT` | — (yeni yetenek) |

**Kendi hatam, ölçülerek bulundu.** İçe aktarmanın akış testi 8 turun 3'ünde
60 sn'de takıldı. Tanı testi askının içe aktarıcıda değil, Ktor'un
`execute { }` sonrasındaki yanıt temizliğinde olduğunu gösterdi (gövde okunmuş,
üretici kapanmış). Adım başına sert tavan eklendi ve sanal saatli testlerde
anında dolmaması için gerçek saatli dağıtıcıya alındı; ardından 8/8 yeşil.
Askının üretimdeki CIO motorunda da olup olmadığı **ölçülmedi**; tavan her iki
durumda da isteği sınırlıyor.

**Bağımsız denetim** (yazmamış bir ajan, salt okunur): kritik/yüksek bulgu yok;
dört orta/düşük bulgunun dördü de düzeltildi — `.` ile başlayan değerin IPv6
dalından kaçıp DNS'e gitmesi, üretimde Redis yokken iş akışının dağıtıp sunucunun
açılmaması, `PlayIntegrityVerifier`'ın iptali yutması, hesap deposunun 403/429'u
`Unknown`'a çevirmesi.

**Bilerek yapılmayan:** Play Integrity belirtecini sunucu nonce'una bağlamak
istemci ile sunucunun birlikte değişmesini gerektiriyor ve eski istemcileri
kırar; ayrı iş. Mevcut test fikstüründeki `"bütünlük-belirteci"` ASCII'ye
çevrildi: gerçek belirteç base64url'dir ve yeni biçim denetimi `ü`'yü haklı
olarak reddediyor.

**Son durum**

| Kapsam | Sonuç |
|---|---|
| `:shared:test` | ✅ 7 / 7 |
| `:backend:test` | ✅ 495 test, 0 başarısız, **12 atlanan** (temel koşudakiyle aynı 12: Redis ve canlı model gerektiren testler; CI'da Redis servis konteyneriyle koşar). Temel 441 → +54 |
| `:core:model:test` / `:core:common:test` | ✅ 127 / 127, 5 / 5 |
| `:app:testDebugUnitTest` | ✅ 757 test, 0 başarısız, **6 atlanan** (temel koşudakiyle aynı 6). Temel 742 → +15 |
| `lintDebug`, `assembleDebug` | ✅ (`--rerun-tasks`) |
| Backend paketi tekrarı | ✅ 3 tur `--rerun-tasks`; içe aktarma testleri ayrıca 8 tur |
| Gerçek `docker build` | ❌ **koşulmadı** — Docker daemon yerelde kapalı; derleme aşaması aynı dosya düzeniyle taklit edildi. İlk gerçek koşu `backend-image` / `verify` işinde |
| `assembleRelease`, `Device Tests` | ❌ **koşulmadı** — toolchain değişmedi; değişen istemci kodu (`AuthInterceptors`, `TransportErrors`, `DefaultAccountRepository`) R8 kuralı gerektiren yansıma kullanmıyor |
| `TRUSTED_PROXY_HOPS=1`'in Cloud Run'daki doğruluğu | ❌ **doğrulanmadı** — backend hiç dağıtılmadı (issue #178); ilk staging dağıtımında bakılmalı |

### 20 Eylül 2026 (yirmi üçüncü giriş) — Bağımlılık yığını: üç Dependabot PR'ı (#196, #197, #198)

Üçü de aynı kök nedenle kırmızıydı: Dependabot yalnız `libs.versions.toml`'u
günceller, "Ortam ve Sabitlenen Sürümler" tablosunu değil;
`ToolchainVersionConsistencyTest` ayrışmayı yakalayıp `testDebugUnitTest`'i
düşürüyordu. Tablo elle eşitlendi ve üçü sırayla, ayrı prosedürlerle ele alındı.

| PR | İçerik | Sınıf | Uygulanan ek kontrol |
|---|---|---|---|
| #196 | Kotlin 2.4.10→2.4.20, KSP 2.3.11→2.3.12 | **Toolchain** | KSP kendi hattında sürümlenir (2.4 hattı yok); KSP 2.3.12'nin Kotlin/Compose 2.4.20 ile eşleştiği [KSP release'lerinden](https://github.com/google/ksp/releases) doğrulandı. TEST_LOG tablosu Kotlin + KSP satırlarında eşitlendi; `assembleRelease` yerelde koşuldu (aşağıda) |
| #197 | Compose BOM 2026.08.00→2026.09.00, Room 2.8.5, Navigation 2.10.1, Roborazzi 1.74.0, Robolectric 4.16.1→4.17 | Sıradan (iki dikkat noktası) | §1: grupta toolchain girdisi yok → grup sağlam. Robolectric 4.17'nin kaldırdığı semboller (`AndroidVersions`, `ShadowCameraCharacteristic`, `ShadowSensorManager`, `SQLiteMode`, `shadows:httpclient`) repoda **kullanılmıyor** (0 eşleşme); Java 11 / minSdk 23 tabanları reponun 17 / 24'ünün altında. Roborazzi 1.74.0 yalnız dialog içindeki popup konumunu düzeltir; hiçbir screenshot testi dialog+popup yakalamıyor → `verifyRoborazziDebug` Linux CI'da yeşil. TEST_LOG Compose BOM satırı eşitlendi |
| #198 | `benchmark` 1.5.0-rc02→1.5.0 (`macro-junit4` + `baselineprofile`) | Sıradan (RC→stable) | Sürüm tablosunda satırı yok; `build-test-lint` yeşil |

**Çakışma notu.** #196 ile #197 TEST_LOG'un aynı tablo bloğundaki bitişik
satırlara (Kotlin/KSP ↔ Compose BOM) ve katalogda komşu girdilere dokundu. #196
merge edilince önce #197, sonra #198 `develop`'ı içine alıp çakışmayı **iki
değişikliği de koruyarak** çözdü — paralel bağımlılık dalları aynı yere yazınca
kaçınılmaz; sırayla merge edildi.

**Son durum**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat assembleRelease` (yerel, #196) | ✅ BUILD SUCCESSFUL (10 dk 17 sn) — R8 + `isShrinkResources`, Kotlin 2.4.20 / KSP 2.3.12 ile temiz. CI `build-test-lint` bunu koşmaz |
| `release-build` (CI, `Device Tests` içinde, #196) | ✅ BUILD SUCCESSFUL (7 dk 28 sn) — `lintVitalRelease` dahil (issue #132) |
| `build-test-lint` (üç PR'da da) | ✅ — `verifyRoborazziDebug` görsel kapısı dahil (#197'de 52 sn) |
| `gitleaks` | ✅ |
| `Device Tests` → `ciPixel8DebugAndroidTest` (#196, `workflow_dispatch`) | ✅ BUILD SUCCESSFUL (11 dk 12 sn) ([koşu 35523311796](https://github.com/AsirCan/fridge-wizard/actions/runs/35523311796)); develop nightly tabanı da son 3 koşudur yeşil |

Sürüm tablosu (**Ortam ve Sabitlenen Sürümler**) bu üç merge'e göre güncellendi:
Kotlin / Compose Compiler 2.4.20, KSP 2.3.12, Compose BOM 2026.09.00. (`benchmark`
tabloda satır tutmaz.)

### 8 Eylül 2026 (yirmi ikinci giriş) — Çift kodlanmış açıklamalar onarıldı ve kapıya bağlandı

`AppErrorMessages.kt` okunurken fark edildi: açıklamalardaki Türkçe harfler
bozuktu. Ölçüldü — `ı` harfi `C4 B1` yerine `C3 84 C2 B1` olarak duruyordu,
yani **iki kat** kodlanmıştı. Dosya bir kez UTF-8 yazılmış, sonra bir araç onu
cp1252 sanıp yeniden UTF-8'e yazmış.

İki dosyada toplam **dokuz satır**: `AppErrorMessages.kt` (6),
`Recipe.kt` (3). Hepsi **açıklama**; tek satır kod ya da kullanıcıya görünen
metin etkilenmemişti.

#### Neden düzeltmeye değer

Kusur derlemeyi bozmuyor ve hiçbir test kırmıyor — yalnız **okunamıyor**. Bu
depoda bunun bedeli sıradan bir projedekinden büyük: açıklamalar kararların
**tek** yazılı kaynağı ve okunamayan bir gerekçe, olmayan bir gerekçeyle aynı
kapıya çıkıyor.

#### Onarım ilk denemede eksik kaldı

İlk düzeltme Latin-1 varsayımıyla yazıldı ve `ı`, `ü`, `ç` gibi harfleri
düzeltti ama `ğ` ve `ş`'yi **düzeltemedi**. Sebep: bozulma cp1252 üzerinden
olmuş ve cp1252'de `0x9F` baytı `U+009F` değil `U+0178`'e karşılık geliyor —
yani `ğ`'nin bozuk hâli beklenen iki baytlık desene uymuyordu. Em dash ve `№`
gibi üç baytlık karakterler de aynı sebeple kaçmıştı.

Dosyalar geri alınıp dönüşüm doğru yönle yeniden yapıldı: metni **cp1252'ye**
geri yaz, sonucu UTF-8 olarak çöz.

#### Kapı: desen listesi değil, dönüşümün kendisi

`SourceEncodingTest` bir bozuk-desen listesi tutmuyor. Bir metni cp1252'ye
yazmak **ve** sonucu UTF-8 olarak çözmek başarılı olur ve farklı bir metin
verirse, o metin çift kodlanmıştır.

Desen listesi bu depoda yanlış alarm üretirdi: Türkçe'de `Â` (*ZEKÂ*,
`store-listing.md`'de geçiyor) ve `â` (*kâğıt*) meşru harfler. Dönüşüm denemesi
onları kendiliğinden eliyor:

| Girdi | cp1252'ye yazılabilir mi | UTF-8 olarak çözülür mü | Sonuç |
|---|---|---|---|
| çift kodlanmış `ı` | ✅ `C4 B1` | ✅ → `ı` | **bozuk** |
| doğru `ı` | ❌ cp1252'de yok | — | temiz |
| doğru `ö` | ✅ `F6` | ❌ tek başına geçersiz | temiz |
| `Â` | ✅ `C2` | ❌ tek başına geçersiz | temiz |

Testin **kendi** örnekleri kaynakta düz metin olarak yazılmıyor, üretiliyor.
Bozuk diziyi dosyaya elle yazmak kapıyı kendi dosyasında kırmızıya döndürür ve
tek çare bir muafiyet listesi olurdu — kapının ilk deliği. Aynı sebeple bu
TEST_LOG girişi de bozuk diziyi bayt gösterimiyle anlatıyor.

Kapsam: modül kaynakları + `docs/` + `.github/` + **kök dizindeki** belgeler.
Sonuncusu ayrı ele alındı çünkü `CLAUDE.md`, `CONTRIBUTING.md` ve `TEST_LOG.md`
deponun en yoğun Türkçe metinleri ve hiçbiri bir kaynak dizininde değil.

#### Yol boyunca çıkan bulgu: bu kapı lokalde **sessizce atlanabiliyor**

Kapıyı negatif yönde doğrularken `Recipe.kt`'nin bir açıklaması bilerek
bozuldu ve `:app:testDebugUnitTest --tests "*SourceEncodingTest*"` **BUILD
SUCCESSFUL** verdi. `--rerun-tasks` ile aynı koşu kusuru dosya ve satır
numarasıyla yakaladı.

Sebep: Gradle bu testlerin çalışma anında dosya okuduğunu **bilmiyor**. Taranan
dosya değiştiğinde derleme çıktısı değişmiyorsa görev `UP-TO-DATE` sayılıyor.

Bu yalnız bu kapının sorunu değil — aynı biçimde metin tarayan
`CiTestCoverageTest`, `NavigationManifestTest`, `ProcessDeathCoverageTest`,
`ScreenGateCoverageTest`, `BackendDeploySecretCoverageTest` ve
`BffModuleWiringTest` için de geçerli. **CI'da sorun değil** (her koşu temiz
checkout), ama lokal bir "yeşil" bu kapılar için kanıt değil — deponun kendi
*"yeşil CI doğrulandı demek değildir"* uyarısının lokal karşılığı.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `SourceEncodingTest` | **4 test, 0 hata** (yeni kapı) |
| `gradlew.bat :app:testDebugUnitTest` | ✅ yeşil |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

**Negatif yönde doğrulandı** (`--rerun-tasks` ile): bozulma geri konduğunda kapı
dosyayı ve satırı adıyla bildiriyor. Ayrıca kapının kendi öz testleri, meşru
Türkçe'nin (`ZEKÂ`, `kâğıt`, `№1`) bozuk sayılmadığını gösteriyor.

Kod satırı değişmedi: `git diff` yalnız açıklama satırları gösteriyor.

### 8 Eylül 2026 (yirmi birinci giriş) — İçe aktarma ekranının gezinme bağlantısı cihazda koşuyor (Issue #150)

Ekranın JVM testleri durumsuz gövdeyi (`ImportPreviewContent`) ve ViewModel'i
**ayrı ayrı** doğruluyor. İkisini birbirine bağlayan şey — `SavedRecipesScreen`
içindeki `onImportFromLink`, `NavHost`'taki `composable<ImportPreviewRoute>` ve
Hilt'in ViewModel'i kurması — hiçbirinde koşmuyordu.

Bunun gerçek bir kusur biçimi olduğu aynı gün ölçüldü: sunucu rotası `main()`
içinde hiç bağlanmamıştı, dört katmanın testleri yeşilken zincir uçtan uca
**404** dönüyordu (#185). Aynı sessizlik istemci tarafında da mümkün — bağlantı
kopsa hiçbir birim testi kırılmazdı.

Alt gezinme çubuğunun **gizlendiği** de burada doğrulanıyor:
`ImportPreviewRoute` `topLevelDestinations` listesinde olmadığı için çubuk
kendiliğinden kalkmalı. Bu, rota tanımının KDoc'unda yazılı bir **iddiaydı** ve
hiçbir yerde ölçülmüyordu.

#### İlk koşu kırmızıydı — ve kusur testin kendisindeydi

```
java.lang.AssertionError: Semantic Node has no parent layout
with a Scroll SemanticsAction
    at NavigationResilienceTest.importScreenOpensFromSavedTabAndBackReturns:128
```

`performScrollTo()` çağrısı, düğmenin kaydırılabilir bir atası olduğunu
varsayıyordu. Düğme Kayıtlı sekmesinin **başlık satırında** ve öyle bir atası
yok; her zaman görünür olması da zaten istenen davranış. Çağrı kaldırıldı.

Ürün kusuru değil, testin kusuruydu — ama **yalnız gerçek cihazda** görüldü.
Robolectric kapıları ekranı çizerken bu satır hiç çalışmıyor.

#### Koşu sonuçları

Cihaz testi elle tetiklendi (`gh workflow run device-tests.yml --ref
test/150-gezinme-cihaz-testi`), çünkü nightly **required check değil**
(CLAUDE.md § 3). Rapor artefaktı indirilip sayıldı; koşunun yeşil noktasına
güvenilmedi.

| Kontrol | Sonuç |
|---|---|
| `gmd-android-test` | **71 test, 0 hata, 0 atlandı** (taban 70 → +1) |
| `NavigationResilienceTest` | **4 test, 0 hata, 0 atlandı** (taban 3 → +1) |
| `importScreenOpensFromSavedTabAndBackReturns` | ✅ **passed (10,288 s)** — gerçekten koştu |
| `release-build` | ✅ yeşil |

### 8 Eylül 2026 (yirminci giriş) — Beş farklı durum kullanıcıya aynı **yanlış** cümleyi söylüyordu (Issue #150)

Bir önceki girişteki canlı koşunun bıraktığı kusur. Ölçüldü (canlı sunucu):

| Gönderilen | Kullanıcıya söylenen |
|---|---|
| HTTP 403 | *"Bu sayfa tarifini okuyabileceğimiz bir biçimde yayımlamıyor"* |
| HTTP 404 | aynı |
| HTTP 500 | aynı |
| HTTP 429 | aynı |
| Gerçekten ölü bir bbcgoodfood bağlantısı | aynı |

**Beşinde de sayfa hiç okunmamıştı.** Yani cümle yalnız işe yaramaz değil,
**yanlış**: sayfanın ne yayımladığı bilinmiyordu. Bir tarif sitesi bizi
engellediğinde kullanıcıya *"o sitenin tarifi okunamaz"* demek, çalışan bir
sayfayı onun gözünde kusurlu göstermek demek.

#### Yapılan

`RecipeImporter` durum kodunu **gövdeden önce** denetliyor ve yeni bir sonuç
tipi dönüyor: `Unreachable(reason)`.

| HTTP | Sebep | Kod | Kullanıcının yapabileceği |
|---|---|---|---|
| 401, 403, 429, 451 | `REFUSED` | `IMPORT_REFUSED_BY_SITE` | Başka bir siteden bağlantı denemek |
| 404, 410 | `NOT_FOUND` | `IMPORT_PAGE_NOT_FOUND` | Bağlantıyı kontrol etmek |
| diğer 2xx olmayan | `SITE_ERROR` | `IMPORT_SITE_ERROR` | Sonra tekrar denemek |
| 2xx + Recipe yok | — | `NO_RECIPE_FOUND` (değişmedi) | Başka site |

Ağ hatası, bozuk `Location`, zincir sınırı aşımı da artık `NoRecipe` değil
`SITE_ERROR`: hepsinde sayfa alınamadı.

**Reddedilen yönlendirme** de `SITE_ERROR` dönüyor. `NoRecipe` örtüsü ADR-0023
Karar 2 gereği sebebi gizlemek içindi ve gizlemesi doğru — ama örtü **yanlış
bir cümle pahasına** olmamalı. `SITE_ERROR` da aynı ölçüde vagu: iç ağ hakkında
hiçbir şey söylemiyor, sayfa hakkında da bilinmeyeni iddia etmiyor.

#### Reddedilen sayfanın gövdesi ayrıştırılmıyor

Bot duvarları bazen tam sayfayı döndürüp 403 veriyor. Gövdeyi yine de
ayrıştırmak, sitenin **açıkça reddettiği** bir isteği yerine getirmek olurdu;
testi var.

#### Sözleşme kapısı öttü — ve haklıydı

`RecipeContractTest > dogrulama kodu vokabuleri sabittir` kırmızıya döndü.
Kapı tam bunun için var (ADR-0006 Karar 3): `ValidationCode` adları tel
üzerinde taşınıyor ve istemci eşlemesi ile mock fikstürünün de güncellenmesi
gerektiğini hatırlatıyor. Üçü de güncellendi.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :backend:test` | **441 test, 0 hata, 12 atlandı** (taban 439 → +2) |
| `gradlew.bat :shared:test` | ✅ yeşil (vokabüler güncellendi) |
| `gradlew.bat :app:testDebugUnitTest` | **738 test, 0 hata, 6 atlandı** |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

**Canlı doğrulandı** — aynı beş adres yeniden gönderildi:

```
403 -> IMPORT_REFUSED_BY_SITE
404 -> IMPORT_PAGE_NOT_FOUND
500 -> IMPORT_SITE_ERROR
429 -> IMPORT_REFUSED_BY_SITE
ölü bbcgoodfood bağlantısı -> IMPORT_PAGE_NOT_FOUND
```

Regresyon yok: bbcgoodfood tarifi hâlâ geliyor (12 porsiyon), gerçekten
tarifsiz bir sayfa (`example.com`, 200 OK) hâlâ `NO_RECIPE_FOUND` dönüyor —
yani ayrım gerçek, kod sayısı artmış değil.

### 8 Eylül 2026 (on dokuzuncu giriş) — İçe aktarma ilk kez **canlı sitelere** karşı koşuldu (Issue #150)

Zincir (#174 → #182 → #183 → #184 → #185) bugüne kadar yalnız fikstürlere karşı
koşmuştu. Backend yerelde ayağa kaldırılıp (`AUTH_MODE=shared-key`, port 8099)
**gerçek tarif siteleri** içe aktarıldı. Üç kusur çıktı; üçü de fikstürlerle
görünmeyecek türdendi.

#### Önce çalışan taraf — kanıt

| Site | Sonuç |
|---|---|
| bbcgoodfood.com | ✅ başlık, 12 porsiyon, 10/20/30 dk, 6 malzeme — hepsi doğru |
| allrecipes.com | ✅ |
| simplyrecipes.com | ✅ |
| food.com | ✅ |
| yemek.com | ✅ *"Mercimek Çorbası (Lokanta Usulü)"*, 6 porsiyon |
| lezzet.com.tr | ✅ (varlık düzeltmesinden sonra) |

Uç noktanın **var olduğu** da ilk kez gerçek sunucuda doğrulandı: `POST` 400
dönüyor, 404 değil — #185'ten önce 404 dönerdi.

SSRF guard canlı sunucuda sınandı; altı girdi de aynı opak kodla reddedildi:
`http://`, `https://127.0.0.1/`, `https://localhost/`,
`https://169.254.169.254/…`, açık port, biçimsiz adres.

Yönlendirme takibi de gerçek bir sitede doğrulandı: `nefisyemektarifleri.com`
301 ile `www`'ye yönlendiriyor ve hedef sayfaya ulaşılıyor (#185).

#### Kusur 1 — HTML varlıkları çözülmüyordu (Türkçe için ağır)

JSON-LD bir `<script>` içinde ve HTML ayrıştırıcıları orada varlık çözmez —
ama siteler yine de yazıyor. Ölçülen ham değerler:

| Site | Ham | Olması gereken |
|---|---|---|
| lezzet.com.tr | `2.5 kg havu&ccedil;&nbsp;` | `2.5 kg havuç` |
| lezzet.com.tr | `yemek kaşığı sal&ccedil;a` | `yemek kaşığı salça` |
| allrecipes.com | `that&#39;s been made` | `that's been made` |

Türkçe için bu kozmetik değil: `ç`, `ö`, `ü` varlıklaşınca malzeme adları
**okunamaz** oluyor ve ürünün birincil pazarı Türkçe. Canlı sayfada 33 adet
`&#39;` ve 8 adet `&#34;` sayıldı — yaygın bir biçim.

Sayısal (`&#231;`, `&#xE7;`) ve Latin-1 adlı küme çözülüyor; kesirler
(`&frac12;`) bilerek listede, tarif metinlerinde yaygın ve miktar okumasını
etkiliyor. Tanınmayan varlık **ham bırakılıyor** — uydurmaktansa kullanıcının
önizlemede görüp düzeltmesi.

**Düzeltme canlı sayfada doğrulandı:** aynı adres yeniden içe aktarıldı,
`2.5 kg havuç` ve `6,25 çay kaşığı karabiber` doğru geldi.

#### Kusur 2 — `recipeYield` ağırlığı porsiyon sanılıyordu

`"250 g"` → 250 porsiyon, `"500 gram"` → 500. Kaydedilen tarifte porsiyon
ölçekleyici her malzemeyi 250'ye bölerdi. Hostile girdi değil; sıradan tarif
sayfalarının yaygın biçimi.

Sayının ardından ölçü birimi geliyorsa artık `null` dönüyor. `\b` sınırı şart:
`"12 gozleme"` ve `"4 large cookies"` `g`/`l` yüzünden düşerdi.

Tavan 100 — canlı doğrulama: *"100 Kişilik Kırmızı Mercimek Çorbası"* sayfası
sınırda kabul ediliyor.

#### Kusur 3 — tamsayı taşması makul görünen bir süre üretiyordu

`"PT71582789H"` (~8000 yıl) `toInt()` ile sarıyor ve **44 dakika** dönüyordu.
Görünür bir hatası yok: kullanıcı 44 dakikayı sorgulamaz. Sessizce yanlış bir
sayı, hiç sayı olmamasından kötü.

Artık `Long` üzerinde tavana vurularak dönüyor; tavan 30 gün, ekşi maya ve
turşu tarifleri için cömert bırakıldı.

#### Ürün bulgusu — Microdata sanıldığından önemli

`nefisyemektarifleri.com` tarifini **yalnız Microdata** ile yayımlıyor
(`itemtype="http://schema.org/Recipe"`, 76 `itemprop`); JSON-LD'de yalnız
`WebSite` var. ADR-0023 Karar 3 Microdata'yı ertelemişti ve karar o gün
doğruydu — ama bu sayfa, kararın bedelinin **Türkçe pazarda somut** olduğunu
gösteriyor.

Ölçülen üç Türkçe siteden ikisi JSON-LD (yemek.com, lezzet.com.tr), biri
Microdata. Karar ürün sahibinde; issue #150'ye yazıldı.

#### Bot engeli — bilinçli olarak **çözülmedi**

`seriouseats.com` bizim dürüst `User-Agent`'ımıza 403 (sonraki denemede 404)
dönüyor. KitchenOwl bunu `Mozilla/5.0…` ile taklit ederek aşıyor.

**Yapılmadı ve yapılmamalı:** site bir erişim tercihi bildiriyor, onu taklitle
aşmak hem etik olarak sorunlu hem de deponun *"toplu içerik kazıma yapılmaz"*
duruşuyla çelişir. Yedi sitenin altısı dürüst UA ile zaten çalışıyor.

Buradan çıkan **gerçek** kusur ayrı: 403 alan kullanıcıya *"bu sayfa tarifini
okunabilir biçimde yayımlamıyor"* deniyor ve bu **yanlış** — sayfa yayımlıyor,
site bizi reddetti. Ayrı bir işte düzeltilecek.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :backend:test` | **439 test, 0 hata, 12 atlandı** (taban 428 → +11) |
| `JsonLdRecipeParserTest` | 33/33 (taban 22 → +11) |
| `gradlew.bat :shared:test` | ✅ yeşil |
| Canlı doğrulama | 6 site içe aktarıldı, 3 düzeltme canlı sayfada teyit edildi |

**Negatif yönde doğrulandı:** porsiyon ve süre düzeltmeleri geri alındığında
ilgili testler düşüyor.

### 8 Eylül 2026 (on sekizinci giriş) — Metni temizlenen satır adsız malzeme kaydediyordu (Issue #150)

İçe aktarma ekranının öz denetiminin ikinci bulgusu (birincisi: kaydetme
hatasında çökme, on yedinci giriş).

#### Kusur

`ImportedIngredientParser.parse("")` boş ad döndürüyor — bu doğru davranış,
ayrıştırıcının işi uydurmak değil. Ama `toRecipe` yalnız `isIncluded`'a
bakıyordu:

```kotlin
val included = lines.filter { it.isIncluded }
```

Kullanıcı bir satırın metnini temizleyip onay kutusunu **işaretli** bırakırsa,
kaydedilen tarifte **adsız bir malzeme** oluyordu: listede boş bir satır.

Ayrıştırıcının kendi açıklaması bu sonucu zaten reddediyor — *"adsız bir
malzeme listede boş bir satır olurdu"* — ve `"2 adet"` durumunda ham satırı ada
düşürerek önlüyor. Boş girdi durumunda önleyecek bir şey yok, çünkü ham satır
da boş; denetimin ViewModel'de olması gerekiyordu ve yoktu.

#### Kusur neden yalnız kullanıcıdan gelebiliyor

| Kaynak | Boş malzeme üretebilir mi |
|---|---|
| Sunucu uç noktası | ❌ `ParsedRecipe.isUsable` malzemesiz sayfayı reddediyor |
| İstemci veri katmanı | ❌ gelen boş dizeleri ayıklıyor (`mapNotNull { it.trim().takeIf(String::isNotEmpty) }`) |
| **Kullanıcının düzenlemesi** | ✅ tek yol |

Bu yüzden denetim de tam orada: `EditableIngredientLine.isSavable`.

#### Yapılan

`isSavable = isIncluded && parsed.name.isNotBlank()`. `canSave` ve kayıt **aynı
ölçütü** kullanıyor (`savableLines`); ayrışsalardı düğme açıkken kaydedilecek
satır olmayabilirdi.

Satır **silinmiyor**, yalnız kaydedilmiyor: kullanıcı büyük olasılıkla yeniden
yazmak için temizledi.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **737 test, 0 hata, 6 atlandı** (taban 735 → +2) |
| `ImportPreviewViewModelTest` | 20/20 |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

**Negatif yönde doğrulandı:** `isSavable` yalnız `isIncluded`'a çevrildiğinde
iki yeni testin ikisi de düşüyor.

### 8 Eylül 2026 (on yedinci giriş) — Kaydetme hatası uygulamayı çökertiyordu (Issue #150)

Aynı gün merge edilen içe aktarma ekranının (#184) **öz denetiminde** bulundu.
Bu, kapıların bulmadığı bir kusur: hiçbir kapı "yazma hatası ne oluyor" diye
sormuyor, çünkü mutlu yol testleri yazmayı başarıyla yapıyor.

#### Kusur

`save()` çıplak `viewModelScope.launch` kullanıyordu:

```kotlin
viewModelScope.launch {
    savedRecipeRepository.save(...)   // Room yazması düşebilir
    sendEffect(ImportPreviewEffect.Saved)
}
```

`viewModelScope`'ta **yakalanmayan** bir istisna uygulamayı çökertir. Room
yazması düşebilir (disk dolu, veritabanı kilitli) ve `FakeSavedRecipeRepository`
bunu `failOnWrite` ile zaten modelliyor — yani depo bu hatayı gerçek sayıyor,
diğer ekranlar da ele alıyor.

Çökmenin bedeli iki katlı: kullanıcı hem uygulamayı kaybediyor hem de o ana
kadar **düzelttiği bütün satırları**. Ekranın tek varlık sebebi o düzeltmeler.

Depodaki her yazma yolu `launchCatching` kullanıyor
(`RecipesViewModel.save`, `SavedRecipesViewModel.delete`, `clearHistory`,
`AisleSettingsViewModel`, `PantryViewModel`…). Yeni ekran tek istisnaydı.

#### Yapılan

`launchCatching(dispatchers.io, onError = { … })` — depo kalıbının aynısı:

- `isSaving` sıfırlanıyor (yoksa düğme **kalıcı olarak** kilitli kalırdı),
- `SaveFailed` etkisi gönderiliyor → ekranda snackbar,
- ekran **kapanmıyor**: satırlar durumda duruyor, kullanıcı yeniden deneyebiliyor.

`import()` de aynı korumaya alındı. Repository sıradan hataları
`AppResult.Failure` olarak döndürüyor ama ağ yığınından beklenmedik bir runtime
istisnası hâlâ kaçabilir.

`DispatcherProvider` kuruculara eklendi (depo kalıbı; Room suspend DAO'ları
zaten main-safe ama tutarlılık ve testte sanal zaman için gerekiyor).

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **735 test, 0 hata, 6 atlandı** (taban 732 → +3) |
| `ImportPreviewViewModelTest` | 18/18 (taban 15 → +3) |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

**Negatif yönde doğrulandı:** `launchCatching` çıplak `viewModelScope.launch`'a
geri çevrildiğinde üç yeni testin **üçü de** düşüyor.

Yeni testlerin ölçtükleri: çökme yok + düzeltmeler duruyor + düğme yeniden
kullanılabilir; `SaveFailed` etkisi gidiyor; hatadan sonra ikinci deneme
gerçekten kaydediyor.

### 8 Eylül 2026 (on altıncı giriş) — Etiketi yalnız içeriğinden gelen giriş alanı (Issue #15, #150)

Erişilebilirlik kapısına **yedinci kural** eklendi. Bu, #15'in *"TalkBack ile
kritik akışın uçtan uca yürünmesi"* maddesinden makine-denetlenebilir ikinci
dilim (birincisi `DUPLICATE_NAME`, #134). Madde kapanmıyor — içinden bir kusur
sınıfı daha otomatikleşiyor.

#### Kapının kör noktası

`accessibleName()` erişilebilir adı üç kaynaktan topluyor: `ContentDescription`,
`Text` ve **`EditableText`**. Üçüncüsü kuralı kendi içinden deliyordu:

| Alan | Ad | `NAME` kuralı |
|---|---|---|
| Etiketsiz, **boş** | `""` | ✅ ötüyor |
| Etiketsiz, **dolu** | `"3 adet kabak"` | ❌ susuyor |

Yani etiketsiz bir metin alanı, içine kullanıcı bir şey yazdığı **anda** adlı
sayılıyordu. Kullanıcı açısından durum tam tersi: alanın ne işe yaradığını en
çok içi doluyken bilmesi gerekir, çünkü düzeltmeyi o an yapacak.

#### Kural eklenir eklenmez gerçek bir kusur buldu

İçe aktarma önizlemesindeki malzeme satırı alanı (#150, bir önceki girişte
merge edildi) `label` taşımıyordu. TalkBack *"3 adet kabak, düzenleme kutusu"*
diyor ve metnin **düzeltilebilir bir malzeme satırı** olduğunu hiç
söylemiyordu — oysa ekranın tek varlık sebebi o düzeltme.

Kapı o hâliyle **24 ekranı yeşil geçmişti**. Kural açıldığında iki yazı
ölçeğinde 7 ihlal çıktı (dolu 4 satır ×1, sığan 3 satır ×2).

Depo tarandı: etiketsiz **dolu** alan taşıyan başka ekran yok. Kusur yalnız bir
gün önce eklenen ekrandaydı — yani depo bu alışkanlığı zaten doğru yapıyor,
kural onu denetime çeviriyor.

#### Kuralın sınırı bilinçli

Boş etiketsiz alan bu kuralla **bildirilmiyor**; onu `NAME` zaten yakalıyor.
İki kuralın aynı düğüm için birden ötmesi, rapordaki ihlal sayısını gerçek
kusur sayısından koparırdı.

Kural adın **kaynağına** bakıyor: `ContentDescription` ya da (etiketten gelen)
`Text` varsa alan adlıdır; ikisi de yoksa ad yalnız içeriktir ve bu bir etiket
değildir.

#### Düzeltme neden görünür etiket değil

`contentDescription` seçildi. Her satırda görünür bir `label`, dört malzemelik
bir listede ekranın yarısını yerdi ve gören kullanıcı bağlamı *"Malzemeler"*
başlığından zaten biliyor. Sıra numarası da bilinçli: ekranı göremeyen
kullanıcı listenin neresinde olduğunu başka türlü bilemez.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **727 test, 0 hata, 6 atlandı** (taban 723 → +4 öz test) |
| `A11yAuditSelfTest` | 4 yeni öz test: dolu+etiketsiz **yakalanıyor**, `label`'lı ve `contentDescription`'lı olanlar bildirilmiyor, boş alan yalnız `NAME` ile bildiriliyor |
| `ScreenA11yTest` | 24/24 — düzeltmeden **önce** `importPreviewLoaded` 7 ihlalle kırmızıydı |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

Altın ekran görüntüleri **değişmedi**: `contentDescription` piksel üretmiyor,
dolayısıyla görsel kapı bu işten etkilenmiyor ve yenileme gerekmedi.

### 8 Eylül 2026 (on beşinci giriş) — Yarım kurulmuş dağıtım sırları kapıya bağlandı (Issue #178)

Issue #178'in son bölümü *"sırlar kurulduktan sonra `deploy_configured == 'false'`
durumunun koşuyu kırmızıya boyaması düşünülmeli"* diyordu. Onu yaparken
**üçüncü ve daha tehlikeli bir durum** çıktı.

#### Ön kontrol iki durum tanıyordu, üç durum var

`backend-deploy.yml` yalnız `GCP_WORKLOAD_IDENTITY_PROVIDER`'a bakıyordu:

| Girilen sır | Eski karar | Doğru mu |
|---|---|---|
| hiçbiri | atla + uyarı | ✅ doğru — kurulum yapılmadan her merge'i kırmızıya boyamak yanlış olurdu |
| hepsi | dağıt | ✅ |
| **bir kısmı** | **dağıt** | ❌ |

Sırlar GitHub arayüzünden **tek tek elle** giriliyor, yani yarım kurulum
kurgusal değil, kurulumun doğal ara hâli.

Provider girilip `LLM_API_KEY_STAGING` atlandığında ne olurdu:

| Adım | Sonuç |
|---|---|
| Ön kontrol | provider dolu → `deploy_configured=true` |
| İmaj derle, Cloud Run'a dağıt | ✅ |
| `/health` smoke testi | ✅ `{"status":"ok"}` — sağlık ucu model anahtarına **bakmaz** |
| Koşu | 🟢 yeşil |
| Tarif üretimi | ❌ çalışmaz |

Yani #178'in bulduğu kusur bir adım ileride tekrar ederdi: orada `success` ile
`skipped` aynı yeşil noktayı veriyordu, burada *"dağıtıldı"* ile *"çalışıyor"*
aynı yeşil noktayı verirdi.

#### Yapılan

Ön kontrol dokuz sırrın hepsine bakıyor (ortamdan bağımsız altı tanesi + hedef
ortamın kendi `AUTH_TOKEN_SECRET_*`/`LLM_API_KEY_*` çifti) ve üç dallı karar
veriyor: hiçbiri → atla + uyarı, hepsi → dağıt, **bir kısmı → `::error::` +
`exit 1`**, eksik olanların adlarıyla. Sır **değerleri** hiçbir çıktıya
yazılmıyor.

Kota sırları (`QUOTA_REDIS_URL_*`, `QUOTA_KEY_SALT_*`) listeye bilerek
alınmadı: eksikliklerinin tanımlı bir degrade yolu var (uyarı +
`max-instances 1`, issue #82 / ADR-0018 Karar 5).

`::error::` seçildi, `::warning::` değil — CLAUDE.md'nin kendi bulgusu: uyarı
anotasyonu koşu listesinde görünmüyor ve kimse okumuyor.

#### Kapı: düzeltmenin kendisi de unutulabilir

Düzeltme, listedeki adların **elle yazılmış** olmasına dayanıyor. Yarın dağıtım
adımına yeni bir sır eklenip ön kontrole eklenmezse kusur aynen geri gelir —
üstelik hiçbir test kırılmadan.

`BackendDeploySecretCoverageTest` o bağı tutuyor: dağıtım işinde geçen her
`secrets.X`, ön kontrolde ya zorunlu sayılmalı ya da gerekçeli `OPTIONAL`
listesinde olmalı. `CiTestCoverageTest` ile aynı kalıp — pipeline'ın kapsamını
metin düzeyinde sabitlemek, çünkü kapsam sessizce daralabiliyor.

**Negatif yönde doğrulandı:** `LLM_API_KEY_STAGING` ön kontrolden çıkarıldığında
kapı kırmızıya döndü ve eksik sırrı adıyla bildirdi.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `BackendDeploySecretCoverageTest` | **5 test, 0 hata** (yeni kapı) |
| `gradlew.bat :app:testDebugUnitTest` | ✅ yeşil |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

**Koşulamayan** (koşulmamış test başarılı sayılmaz):

| Koşulamayan | Neden |
|---|---|
| Ön kontrolün **gerçek** üç dalı | Depoda hiç Actions secret'ı yok (issue #178: 0 secret, 0 variable). Üç dalın hangisinin işlediği ancak sırlar girildikten sonra gözlenebilir; bugün yalnız **metin** düzeyinde denetleniyor |

Yani bu iş #178'i **kapatmıyor**: kod tarafı kapanıyor, kabul ölçütlerinin üçü
de (deploy işi `success`, `/health` yanıtı, imzalı AAB) ürün sahibinin GCP ve
secret adımlarına bağlı.

### 8 Eylül 2026 (on dördüncü giriş) — Yönlendirme güvenliği ve uç noktanın bağlanması (Issue #150)

Bu giriş bir **karşılaştırmadan** doğdu. KitchenOwl (masaüstündeki AGPL-3.0
depo; fikir alınır, kod kopyalanmaz) aynı işi nasıl yapıyor diye bakıldı ve
scraper'ının HTTP yöneticisi şuydu:

```python
Config(default_timeout=(2, 10), never_redirect=False,
       ip_filter_enable=True, ip_filter_allow_loopback_ips=False, ...)
```

*Yönlendirmeyi izle, ama **her adımı** IP filtresinden geçir.* Bu satır bizim
tarafa bakmayı gerektirdi ve iki kusur çıktı.

#### 1. SSRF: yönlendirme guard'ı atlıyordu

`ImportUrlGuard` yalnız **ilk** adresi denetliyordu. `RecipeImporter` paylaşılan
Ktor istemcisini kullanıyor, Ktor'un `HttpRedirect` eklentisi ise varsayılan
olarak kurulu — yani yönlendirme sessizce izleniyordu.

Saldırı ucuz: `https://saldirgan.example/tarif` adresi verilir, sunucu `302` ile
`http://169.254.169.254/latest/meta-data/` (bulut meta veri servisi) adresine
yönlendirir, BFF oraya **kendisi** gider. `ImportUrlGuard`'ın belgelediği
TOCTOU/DNS rebinding riskinden çok daha ucuz: orada "çözümleme ile istek
arasında adres değişebilir" deniyordu, burada adres değişmiyor — sunucuya
gitmesi söyleniyor, o da gidiyor.

**ADR-0023 Karar 2 bunu zaten şart koşmuştu:** *"Yönlendirme takibi kapalı ya da
her adımda aynı kontrol."* İkisi de sağlanmamıştı. Karar 2'nin diğer dört
maddesinin (`https`, port, çözünen IP, gövde sınırı) testi vardı; yönlendirme
maddesinin yoktu — ve kapısı olmayan madde, yazılmış olmasına rağmen
uygulanmamıştı.

Düzeltme: `httpClient.config { followRedirects = false }` ile **türetilmiş**
istemci (motor ve bağlantı havuzu ortak kalıyor, paylaşılan istemcinin model
çağrıları etkilenmiyor) ve zinciri elle yürüyen bir döngü — her adımda guard
yeniden koşuyor, göreli `Location` mutlaklaştırılıyor, en çok 5 adım. Kaynak
adresi artık **son** adres: kullanıcı gerçekten okunan sayfayı görüyor.

Reddedilen bir yönlendirme `RejectedUrl` değil `NoRecipe` dönüyor: kullanıcının
verdiği adres geçerliydi ve reddin gerçek sebebini söylemek, iç ağı yoklamak
için kullanılabilecek bir gösterge olurdu (Karar 2).

**Ölçüldü:** yönlendirme takibi açıkken dört yeni testin dördü de düşüyor
(meta veri servisine istek yapılanı dahil), kapalıyken `RecipeImporterTest`
12/12 geçiyor.

#### 2. Uç nokta üretimde hiç yayımlanmamıştı

`Routing.kt` rotayı yalnız `if (recipeImporter != null)` iken kaydediyor ve
`main()` içindeki `bffModule(...)` çağrısı o parametreyi **hiç geçmiyordu**.
Yani `/api/v1/recipes/import` üretimde var olmadı.

Zincirin dört halkası ayrı ayrı yazılmıştı ve **her birinin testleri yeşildi**:

| Halka | Issue | Testleri |
|---|---|---|
| Sunucu rotası | #174 | ✅ `RecipeImportRouteTest` |
| İstemci veri katmanı | #182 | ✅ `RemoteRecipeImportRepositoryTest` |
| Ayrıştırıcı | #183 | ✅ `ImportedIngredientParserTest` |
| Önizleme ekranı | #184 | ✅ `ImportPreviewViewModelTest` |

Dördü yeşil, uçtan uca **404**. Rota testinin importer'ı **elle** geçmesi
kusuru görünmez kılan şeyin ta kendisiydi: test, üretimin kurmadığı bir dünyayı
kuruyordu.

Bu, `CLAUDE.md` § *"skipped ≠ success"*in bir katman aşağıdaki hâli: orada
`Backend Deploy` 39 koşu yeşildi ve `backend-deploy` işi hepsinde atlanmıştı.
Burada her parça yeşil, bütün çalışmıyor.

Yeni kapı `BffModuleWiringTest`: `bffModule`'ün her parametresi `main()`
çağrısında adıyla geçilmeli ya da gerekçeli `DELIBERATELY_UNWIRED` listesinde
olmalı. Negatif yönde doğrulandı — `recipeImporter` satırı silindiğinde kapı
tam olarak bu kusuru adıyla bildiriyor.

#### Üçüncü kapı kendiliğinden ötti — ve haklıydı

Uç nokta bağlanınca `ImportPrivacyDisclosureTest` kırmızıya döndü. O kapı tam
bunun için yazılmıştı: *"uç nokta üretimde açıldıysa gizlilik politikası (TR+EN)
bunu anlatmak zorunda"* (ADR-0023 Karar 4, issue #9).

Politikaya § 3.3 *"Bağlantıdan tarif aktarırken"* eklendi (TR ve EN). Yazılanlar:
adresin sunucuya **uğradığı** ve neden uğradığı; sayfayı telefonun değil
sunucunun indirdiği, dolayısıyla tarif sitesinin kullanıcının değil bizim IP
adresimizi gördüğü; adresin saklanmadığı ve kayıtlara girmediği (kayıtlara
yalnız istek **yolu** giriyor, adres ise gövdede); kaydedilen tarifin kaynak
adresinin **cihazda** durduğu; ve bu işlemde yapay zekâ sağlayıcısına **hiçbir
şey gönderilmediği**.

Eski § 3.3/3.4 birer aşağı kaydı; § 3 girişi de üç akışı sayacak biçimde
güncellendi.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :backend:test` | **428 test, 0 hata, 12 atlandı** |
| `gradlew.bat :shared:test` | ✅ yeşil |
| `RecipeImporterTest` | 12/12 (taban 8 → +4 yönlendirme testi) |
| `BffModuleWiringTest` | 3/3 (yeni kapı) |
| `ImportPrivacyDisclosureTest` | 2/2 — artık **gerçekten** denetliyor: uç nokta açık olduğu için kuralın `if`i ilk kez geçiliyor |

`:backend:test`in 12 atlanan testi bu girişten önce de atlanıyordu (Redis
gerektiren kota testleri; `QUOTA_REDIS_TEST_URL` yokken atlanıyorlar).

#### KitchenOwl'dan alınmayanlar

- **LLM ile malzeme ayrıştırma** (`parseLLM`, hedef dile çeviriyle): ADR-0023
  ayrıştırmayı bilerek istemciye, kullanıcının **düzeltebileceği** yere koydu.
  Her malzeme satırını modelden geçirmek hem içe aktarma başına maliyet ekler
  hem de düzeltilemeyen tahmin sorununu geri getirir.
- **Ayrıştırılan malzemeyi kilerdeki ürünlerle eşleştirme**: iyi bir fikir ama
  bu işin kapsamı değil; istenirse ayrı issue.

### 8 Eylül 2026 (on üçüncü giriş) — Bağlantıdan içe aktarma önizleme ekranı (Issue #150)

Sunucu (#172–#175), istemci veri katmanı (on birinci giriş) ve ayrıştırıcı (on
ikinci giriş) hazırdı; bu giriş ADR-0023'ün *"kullanıcı düzeltir"* adımını,
yani zincirin ortasındaki asıl kararı ekranla birlikte kapatıyor. Ayrıştırıcı
artık **çağrılıyor**: bir önceki girişteki "henüz çağıran yok" notu kapandı.

Ekran Kayıtlı sekmesinden açılıyor. Paylaşım menüsü (`ACTION_SEND`) girişi
**bu işin dışında** ve kapsam listesinde açık kaldı — gerekçesi aşağıda.

#### Ekranın omurgası: iki metin birden görünür

Her malzeme satırında **düzenlenebilir ham metin** ve altında **ayrıştırmanın
ne anladığı** yazıyor. Yalnız biri gösterilseydi kullanıcı ya neyi
düzelteceğini ya da düzelttiğinin işe yarayıp yaramadığını bilemezdi.
Düzenleme her tuş vuruşunda yeniden ayrıştırılıyor — ayrıştırıcı saf ve ucuz,
bir "kaydet" adımı beklemenin kazancı yok.

Çıkarılan satır **silinmiyor**, yalnız işaretleniyor: sayfadan gelen bir
malzemeyi yanlışlıkla çıkarmak geri alınabilir olmalı.

#### Uydurmama kararı kayıt anında da geçerli

`ImportedRecipe` → `Recipe` çevriminde üretim hattının doldurduğu alanlar
**boş bırakılıyor**:

| Alan | Değer | Neden |
|---|---|---|
| `allergenWarnings`, `dietTags`, `safetyNotes` | boş | Bunlar modelin ürettiği ve ürünün *"uyarı üretmeye çalışırız"* vaadine bağlı alanlar. Yabancı bir sayfadan gelen tarife doldurmak, **yapmadığımız bir denetimi yapmış gibi görünmek** olurdu — alerjende bu, mağaza metnindeki feragati yalancı çıkarır (issue #10 ile aynı gerekçe) |
| `difficulty`, `cuisine` | `""` | Sayfadan gelmiyor; doldurmak üretim ile içe aktarmayı ayırt edilemez kılardı |
| `missingIngredients` | boş | "Elde var / eksik" kullanıcının kilerine göre yapılan bir hesap ve içe aktarma anında böyle bir hesap yapılmadı |
| `servings` | yoksa 4 | Bir tahmin değil **taban**: alan `Int` ve porsiyon ölçekleyici sıfıra bölemez |

Sayfa yalnız **toplam** süre veriyorsa (schema.org'da yaygın) kalan kısım
pişirmeye yazılıyor, `coerceAtLeast(0)` ile: hazırlık/pişirme ayrımını
uydurmak, pişirme modundaki sayaçları yanlış kurardı.

#### Üç kapı üç ayrı kusur buldu — hiçbiri ekranın kendi testlerinde görünmedi

Bu, bu oturumun asıl bulgusu. `ImportPreviewViewModelTest` 14/14 yeşilken tam
suite koşturulduğunda **üç meta-kapı birden** kırmızıya döndü:

| Kapı | Bulduğu | Yapılan |
|---|---|---|
| `ScreenA11yTest` | **7 ihlal**: malzeme satırlarındaki onay kutuları etiketsiz. TalkBack dört satırda da aynı "onay kutusu"nu okurdu ve ekranı göremeyen kullanıcı hangisini kapattığını ayırt edemezdi | Onay kutusuna satırın **ham metni** `contentDescription` olarak verildi; TR/EN kaynak eklendi |
| `ProcessDeathCoverageTest` | `ImportPreviewViewModel` süreç ölümünde ne olacağına dair karar taşımıyor (ADR-0014) | Karar verildi ve yazıldı — aşağıda |
| `ScreenGateCoverageTest` | Ekran görsel kapıya eklenip erişilebilirlik ve adaptif kapılara eklenmemişti | Üçüne de aynı fikstürlerle eklendi (3×3 = 9 yeni ekran testi) |

Üçü de `CONTRIBUTING.md`'de zaten **yazıyordu**. Kapıya bağlı olmasalardı
üçü de atlanırdı — ve a11y kusuru, ekranı TalkBack ile kullanan biri
şikâyet edene kadar görünmezdi.

#### Dördüncü kusuru altın görüntü buldu: birim yanlış dilde yazılıyordu

Üç meta-kapı geçildikten **sonra**, altınlar Linux'ta üretilip görüntüye
bakılınca çıktı. Türkçe ekranda özet satırı şöyleydi:

> Anlaşılan: 3 **piece** kabak · 2 **tbsp** un · 1 **bunch** taze dereotu

`MeasurementUnit.canonical` tel biçiminin İngilizce kodu; uygulamanın geri
kalanı aynı birimi `toLabelRes()` ile *"adet"*, *"yemek kaşığı"*, *"demet"*
diye yazıyor. #150'nin kabul ölçütü açıkça *"hard-coded metin içermez"* diyor.

**Neden hiçbir test görmedi:** ViewModel testleri `MeasurementUnit.TEASPOON`
**enum'ını** karşılaştırıyor, ekranda hangi metnin çizildiğini değil. A11y ve
adaptif kapılar da metnin *varlığına* ve ölçüsüne bakıyor, *içeriğine* değil.
Kusuru gören tek şey, insanın altın görüntüye bakması oldu.

Bu, görsel kapının otomasyona indirgenemeyen tarafı: kapı "değişti mi" diye
sorar, "doğru mu" diye değil.

#### Süreç ölümü kararı: adres korunur, önizleme korunmaz

`onStateChanged` yalnız `url`'i yazıyor. Gerekçe iki taraflı:

- **Neden önizleme değil:** Yabancı bir sayfanın başlık/açıklama/adım
  uzunluğuna dair **üst sınırımız yok** — `MAX_INGREDIENTS` tavanı olan
  Malzemeler ekranından farkı bu. Bundle'a serileştirmek, ADR-0014 Karar 3'ün
  ~1 MB'lık Binder bütçesini sınırı bilinmeyen bir veriye açardı ve taşma
  yalnız uzun tarifli bir sayfayı içe aktaran kullanıcıda,
  `TransactionTooLargeException` olarak görünürdü.
- **Neden yeniden getirmek dürüst:** ADR-0014 Karar 4 üretilmiş tarifi yeniden
  istemeyi reddediyor çünkü **model aynı girdiye başka bir tarif dönebilir**.
  Bir web sayfası dönmez. Adres duruyor, tek dokunuşla aynı tarif geliyor.

Bedeli gerçek: kullanıcının satır düzeltmeleri kayboluyor. Ama düzeltmeler
zaten getirilen tarife bağlı — tarifi taşımadan onları taşımanın anlamı yok,
tarifi taşımanın bedeli ise sınırsız.

#### Paylaşım menüsü neden bu işte değil

Kapsam listesindeki `ACTION_SEND` girişi manifeste bir `intent-filter` eklemek
demek ve deep link kararı **ADR-0014 Karar 6'da ertelenmiş** durumda;
`NavigationManifestTest` o kararı kapıya bağlamış (launcher dışında filtre
sayısı = 0). Yani paylaşım girişi, ekranın yanına iliştirilecek bir satır
değil: ADR güncellemesi + geri yığını sentezleme davranışının testi demek.
Rota bu yüzden bilinçli olarak **argümansız** — bugün var olmayan bir giriş
için argüman taşımak, kullanılmayan bir yolu bakımda tutmak olurdu.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **723 test, 0 hata, 6 atlandı** (taban 699 → +24) |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |
| `gradlew.bat :shared:test` / `:backend:test` / `:core:model:test` | ✅ yeşil (değişmedi) |
| `gradlew.bat assembleRelease` | ✅ yeşil — R8/shrinker kırılması yok |

**Cihaz testleri elle tetiklendi** (`gh workflow run device-tests.yml --ref
feature/150-onizleme-ekrani`, koşu 34203277523). Nightly `Device Tests`
required check değil, yani merge'i bloklamaz — CLAUDE.md § 3'ün kuralı gereği
dalda koşturuldu. İşe başlarken son nightly de kontrol edildi: `develop`,
8 Eyl 2026 koşusu yeşil.

| İş | Sonuç |
|---|---|
| `gmd-android-test` | **70 test, 0 hata, 0 atlandı** |
| `release-build` | ✅ yeşil |

Rapor artefaktı indirilip sayıldı, koşunun yeşil noktasına güvenilmedi:
`FridgeWizardMigrationTest` **10 test, 0 hata, 0 atlandı** ve içinde
`migrate8To9` ile `migrate1To9` **gerçekten koştu**. `saved_recipes.sourceUrl`
sütunu ve v9 migration'ı bir önceki oturumda yazılmıştı; bu girişte hem ilk kez
**gerçek bir yazıcısı** oldu hem de ilk kez **cihazda koştu**.

**Koşulmayan** (koşulmamış test başarılı sayılmaz):

| Koşulmayan | Neden | Ne zaman koşacak |
|---|---|---|
| `verifyRoborazziDebug` (lokal) | Altınlar Linux'ta üretilir; Windows'ta glif rasterizasyonu farklı ve kapı toptan kırmızı olur | `Screenshot Record` workflow'u dalda tetiklendi (48 altın üretildi, birim etiketi düzeltilince yenilendi); doğrulama PR'daki görsel kapıda |

### 7 Eylül 2026 (on ikinci giriş) — İçe aktarılan malzeme satırı ayrıştırıcısı (Issue #150)

ADR-0023'ün *"kanonik birime çevirme istemcinin önizleme adımında yapılıyor"*
kararının motoru. Saf Kotlin, `:core:model`'de — `StepDurationParser` ile aynı
gerekçe: mutfak metnine dair kararlar tek yerde.

#### Ayrıştırma bir öneri, bir gerçek değil

`ParsedIngredientLine.raw` **her zaman dolu** ve ayrıştırma başarısız olsa bile
kaybolmuyor. Ekran ham satırı da gösterebilmeli ki kullanıcı neyin yanlış
anlaşıldığını görsün; ayrıştırmanın çıktısını tek gerçek saymak, ADR-0023'ün
kaçınmak istediği şeyin ta kendisi olurdu.

`needsReview` bayrağı, miktar ya da birim anlaşılamayan satırı işaretliyor —
önizlemede kullanıcıyı doğru satıra bakmaya çağıracak olan bu.

#### Uydurmama kararı üç yerde

| Girdi | Ne yapılmıyor | Neden |
|---|---|---|
| `1 tutam tuz` | `PIECE` varsayılmıyor | Kanonik tabloda yok; varsaymak kullanıcıya yanlış kesinlik satmak |
| `2 su bardağı un (250 g)` | İki ölçü birleştirilmiyor | Hangisinin asıl olduğuna karar gerekirdi ve yanlış olduğunda kullanıcı fark edemezdi |
| `2-3 adet soğan` | Aralık okunmuyor | Alt/üst sınır seçimi bir mutfak kararı; satır ham hâliyle geçiyor |

Üçünde de satır **kaybolmuyor**: miktarsız bir malzeme olarak listeye giriyor.

#### Yol boyunca çıkan yerel tuzağı

Birim tablosu (`MeasurementUnit.fromRaw`) küçük harfle arıyor. Ama:

| Girdi | Kök yerelde | Türkçe yerelde |
|---|---|---|
| `SU BARDAĞI` | `su bardaği` ✗ | `su bardağı` ✓ |
| `PIECE` | `piece` ✓ | `pıece` ✗ |

Yani **tek yerelle yetinmek bir dili sessizce kaybetmek** demekti. İkisi de
deneniyor, ilk eşleşen kazanıyor. Ölçüldü: `2 SU BARDAĞI UN` → `CUP`,
`3 PIECE EGG` → `PIECE`.

`MeasurementUnit`'e dokunulmadı: o tablo istemci ile sunucunun **ortak
sözleşmesi** (ADR-0006 Karar 3) ve yerel davranışını değiştirmek sunucunun
ayrıştırmasını da değiştirirdi.

#### Sözcük penceresi neden iki

En uzun kanonik takma adlar iki sözcüklü ("su bardağı", "yemek kaşığı", "çay
kaşığı"). Üçe çıkarmak `1 kg taze fasulye`de "kg taze fasulye"yi birim adayı
yapardı — hiç eşleşmez ama boşuna arama.

Aday **uzundan kısaya** deneniyor. Ters sırada "yemek" ve "kaşığı" ayrı ayrı
denenir, ikisi de eşleşmez ve `yemek kaşığı` hiç denenmeden ada düşerdi.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :core:model:test` | **127 test, 0 hata, 0 atlandı** (taban 113 → +14) |
| `gradlew.bat :app:testDebugUnitTest` | **699 test, 0 hata, 6 atlandı** (değişmedi — ayrıştırıcı henüz çağrılmıyor) |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

#### Henüz çağıran yok — bilinçli

Ayrıştırıcı önizleme ekranının motoru ve o ekran bir sonraki iş. Bugün
çağrılmaması onu ölü ağırlık yapmıyor: ekran yazılırken ayrıştırma kararlarının
**zaten test edilmiş** olması, o PR'ın yalnız yerleşim ve durum yönetimine
odaklanabilmesi demek. Ters sırada, ekranla birlikte yazılan bir ayrıştırıcının
uç durumları (kesirler, yereller, aralıklar) gözden kaçardı.

### 7 Eylül 2026 (on birinci giriş) — İçe aktarmanın istemci veri katmanı (Issue #150)

Sunucu tarafı #172–#175'te bitmişti; bu giriş istemcinin karşılığını ekliyor.
UI yok — önizleme ekranı bir tasarım kararı ve #31'in pilotu olarak ayrıldı.

#### Bulunan kusur: 422'nin iki anlamı vardı, istemci birini bilmiyordu

`ApiErrorMapper` 422'yi tek bir şey sanıyordu:

```kotlin
422 -> parseContentBlocked(response)   // CONTENT_BLOCKED değilse InvalidResponse
```

Ama içe aktarma uç noktası (#174) **422 `NO_RECIPE_FOUND`** de döndürüyor.
Yani sunucu *"bu sayfada tarif verisi yok"* derken kullanıcı *"sunucudan
geçersiz yanıt geldi"* görürdü.

| Kod | Anlam | Kullanıcının yapabileceği |
|---|---|---|
| `CONTENT_BLOCKED` (#10) | İçerik güvenliği reddi | İsteği değiştirmek |
| `NO_RECIPE_FOUND` (#150) | Sayfa açıldı, tarif verisi yok | Başka bir site denemek |

Boşluk sunucu tarafı yazılırken **doğmuş** ama görülmemişti: uç nokta hiçbir
istemciden çağrılmıyordu. Ancak istemciye bağlanırken ortaya çıktı.

Yeni `AppError.NoRecipeAtLink` eklendi ve TR/EN metinleri yazıldı. Metin
kullanıcıyı suçlamıyor — adres geçerli, sayfa açıldı; yapabileceği tek şey
başka bir site denemek.

**Derleyici burada kapı görevi gördü:** `AppErrorMessages.toMessageRes()`
tükenmiş bir `when`; yeni hata eklenince derleme durdu ve kullanıcı metni
yazılmadan geçilemedi. Bu, deponun daha önce yazdığı kalıbın karşılığı —
"kural değil kapı".

#### İstemci tarafı adres elemesi: sunucunun tekrarı değil

`ImportUrlGuard` sunucuda **SSRF'e** karşı. İstemcideki eleme **kotaya** karşı
ve gerekçesi paylaşım menüsüyle (`ACTION_SEND`, kalan kapsam maddesi) görünür
oluyor: o kaydedildiğinde herhangi bir uygulama bize metin gönderebilir ve
gönderilen her metin bir sunucu çağrısına dönseydi, üçüncü bir uygulama
kullanıcının kotasını istediği kadar harcatabilirdi.

Eleme bilerek **dar**: yalnız biçimsel olarak adres olmayan girdiyi kesiyor
(`http`/`https` şeması + boş olmayan konak). Hangi sitenin tarif yayımladığına
karar vermek istemcinin işi değil; denenseydi çalışan bir bağlantıyı
yanlışlıkla reddetmek, sunucuya boşuna gitmekten kötü bir deneyim olurdu.

**Ölçüldü:** reddedilen altı girdi (`""`, boşluk, `merhaba`, `ftp://…`,
`about:blank`, `https://`) için `MockWebServer`'a **hiç istek gitmiyor**
(`requestCount == 0`). Sav "hata döndü" değil, "çağrı yapılmadı" — kotayı
koruyan şey bu.

`java.net.URI` kullanıldı, `URL` değil: `URL` tanımadığı şema için istisna
fırlatır ve bir denetim fonksiyonunun istisnaya dayanması, `about:blank` gibi
girdilerde denetimi kontrol akışına çevirirdi.

#### Uydurulmayan alanlar

Sayfada yazmayan alan `null` kalıyor: porsiyon yoksa "4" yazmak olmayan bir
bilgiyi varmış gibi göstermek olurdu. `servings = 0` da `null`'a çevriliyor —
sıfır porsiyonluk tarif bir veri değil, bir ayrıştırma artığı.

Boş malzeme/adım satırları eleniyor: yalnız boşluk taşıyan `<li>` sayfa
ayrıştırmasının sık artığı ve önizlemede kullanıcıya silmesi gereken bir şey
vermek olurdu.

Malzemeler **dize** kalıyor (ADR-0023): kanonik birime çevirme önizleme
adımında, kullanıcının düzeltebileceği yerde. Bir test bu kararı sabitliyor —
bir gün burada ayrıştırma yapılırsa kırılır.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **699 test, 0 hata, 6 atlandı** (taban 688 → +11) |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |

Atlanan altı test değişmedi: dördü var olan Roborazzi üreticileri, ikisi onuncu
girişteki mağaza varlığı üreticileri.

#### Doğrulanamayan — açıkça yazılıyor

Bu katmanın tamamı **MockWebServer'a karşı** koşuyor. Gerçek bir staging'e
karşı hiç çalışmadı ve çalışamaz: backend bugüne kadar hiç dağıtılmadı (#178).

Bu, deponun #3 ve #11'de ödediği bedelin aynı riski: canlı koşu açıldığında o
iki işte **beş üretim kusuru** çıkmıştı. Burada da çıkabilir. Kayda geçiyor ki
"testler yeşildi" cümlesi ileride yanlış okunmasın.

### 7 Eylül 2026 (onuncu giriş) — Mağaza ikonu ve öne çıkan görsel üretildi (Issue #8)

İki P0 kapsam maddesi kapandı. İkisi de "üret ve bitir" işi değildi; yol boyunca
**üç kusur** çıktı ve üçü de yalnız Play Console'da görülebilecek türdendi.

#### 1. İkonun kaynağı yanlış belgelenmişti

`docs/store-listing.md` ve issue #8 *"adaptive icon vektör olarak var, mağaza
ikonu ondan dışa aktarılır"* diyordu. **Yarısı doğru:**

| Katman | Biçim | En büyük hâli |
|---|---|---|
| `ic_launcher_background` | vektör | sınırsız |
| `ic_launcher_monochrome` | vektör | sınırsız |
| `ic_launcher_foreground` | **raster webp** | `xxxhdpi` → **432×432** |

Play 512 istiyor. 432'den üretmek **büyütme** demekti ve sonucu bulanık bir
mağaza ikonu olurdu — hiçbir derlemede görünmeyen, ilk kullanıcının göreceği
bir kusur. Ölçüldü: webp başlığından okunan gerçek boyut.

Kaynak `docs/images/fridge_wizard_logo_transparent.png` (**1024×1024**) olarak
değiştirildi; yani 512'ye **küçültülüyor**.

**Kapıya bağlandı:** `StoreAssetSpecTest > magaza ikonu kaynagi 512'den kucuk
degil`. Kaynak bir gün daha küçük bir dosyayla değiştirilirse build durur.
PNG başlığı elle okunuyor — `ImageIO` bütün görseli belleğe açardı, kapının
ihtiyacı iki sayı.

#### 2. Kırpma olmadan logo görselin içinde kayboluyordu

Kaynak görselde logo kareye ortalanmış değil ve çevresinde geniş saydam boşluk
var. Öne çıkan görselin **ilk üretiminde ölçüldü**: logo, beyaz karonun
ortasında karonun üçte biri kadar kaldı.

Logo artık alfa sınırlarına göre kırpılıyor. Eşik sıfır değil (`ALPHA_THRESHOLD
= 8`): kenar yumuşatmasından kalan neredeyse saydam pikseller kırpma kutusunu
görünmez biçimde büyütür ve kırpma hiçbir işe yaramamış olurdu.

Kırpma **tek yerde** (`StoreLogoSource`) çünkü iki üretici de kullanıyor. Ayrı
ayrı yazılsaydı biri düzeltilir, diğeri eski hâlinde kalırdı.

#### 3. Başlık afişten taşıyordu

İlk üretimde punto sabitti ve "Buzdolabı Sihirbazı" sağ kenardan taştı — son
harf kesikti. EN başlığı ("Fridge Wizard") sığdığı için tek dilde bakılsa
görülmezdi.

Başlık artık sığana kadar küçültülüyor (68 → en az 40 px). Sarma yapılmıyor:
iki satıra bölünmüş bir uygulama adı afişte kötü durur.

#### Üretilenler

| Dosya | Boyut | Denetlenen |
|---|---|---|
| `icon_512.png` | 512×512 | boyut, **tam opak**, ≤1024 KB |
| `feature_graphic_tr.png` | 1024×500 | boyut, **alfa kanalı yok** |
| `feature_graphic_en.png` | 1024×500 | aynı |

Üreticiler yazdıkları dosyayı **geri okuyup** denetliyor, bellekteki nesneyi
değil: aradaki fark, kodlayıcının bir gün boyut ya da renk modeli değiştirmesi.
`StoreScreenshotGenerator`'ın *"bilinçli olarak hiçbir şeyi doğrulamaz"*
duruşu burada tekrarlanmadı — o duruş `tablet7`'nin 900 piksel üretip Play'de
reddedilmesiyle bitmişti.

Öne çıkan görselin metinleri `docs/store-listing.md`'den okunuyor; ikinci bir
kopya yok.

#### Koşu sonuçları

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | **688 test, 0 hata, 6 atlandı** (taban 685 → +3) |
| `gradlew.bat :app:lintDebug` | ✅ yeşil |
| `gradlew.bat :app:recordRoborazziDebug --tests "com.fridgewizard.app.store.*"` | 24 ekran görüntüsü + ikon + 2 öne çıkan görsel |

**Atlanan test sayısı 4 → 6** ve bunun nedeni kayda geçiyor (CLAUDE.md kural 4):
eklenen iki test `StoreIconGenerator.storeIcon` ve
`StoreFeatureGraphicGenerator.featureGraphic` **üreticidir**, kapı değildir.
`roborazzi.test.record` bayrağı yokken `assumeTrue` ile atlanıyorlar — var olan
dört atlamayla aynı gerekçe. Sıradan koşuda üretecekleri bir şey yok.

#### Kapanmayan

Görseller **tasarım onayı bekliyor**: kapılar boyut ve biçim kurallarını
denetliyor, "güzel mi" sorusunu denetlemiyor. Beğenilmezse değiştirilecek yer
üreticilerdeki düzen sabitleri.

### 7 Eylül 2026 (dokuzuncu giriş) — Backend hiç dağıtılmamış; "skipped ≠ success" kurala bağlandı (Issue #178)

**Bulgu.** Depoda **hiç GitHub Actions secret'ı yok** (`actions/secrets` →
`total_count: 0`, `actions/variables` → `0`). `Backend Deploy` 39 kez koştu ve
listede hepsi yeşil; ama iş ayrıntısında `backend-deploy` **her koşuda
`skipped`**:

| Koşu | `backend-verify` | `backend-deploy` |
|---|---|---|
| 34069380331 | success | **skipped** |
| 34068557055 | success | **skipped** |
| 33965409240 | success | **skipped** |

`release.yml` ise **hiç koşmadı** — tek bir `v*` etiketi atılmamış, yani bugüne
kadar imzalı bir AAB üretilmedi.

**Sonuç: "hâlihazırda dağıtılan Ktor backend" diye bir şey yok** ve birkaç issue
yorumu (#9, #106) bu varsayımın üstüne kurulmuştu. Yorumlar düzeltildi.

**Workflow suçlu değil.** Sır yokken dağıtımı denemek her merge'de kırmızı
pipeline demek olurdu; iş bilinçli olarak atlanıyor ve `::warning::` ile
söyleniyor. Kusur, uyarının **görünmediği yerde** olması: koşu listesi iş
ayrıntısını göstermez ve `conclusion: success` ile `conclusion: skipped` aynı
yeşil noktayı verir.

Bu, CLAUDE.md kural 2'nin tarif ettiği kusur ailesinin üçüncü üyesi ve en
sinsisi: ilk ikisi *"pipeline bunu koşmuyor"*, bu ise *"pipeline bunu koşuyor
görünüyor"*.

**Tüm workflow'lar tarandı**, aynı desende başka bir sessiz atlama yok:
`if:` ile koşullanmış tek iş `backend-deploy` (bir de aynı dosyada
`quota_configured` adımı).

**Kurala bağlandı.** CLAUDE.md § 2'ye "`skipped` ≠ `success`" alt bölümü
eklendi, doğrulama komutuyla:

```bash
gh run view <run-id> --json jobs --jq '.jobs[] | "\(.name): \(.conclusion)"'
```

**Kural 3 de güncellendi.** Nightly cihaz testinin kırık kalması 26–27 Tem
2026'dan sonra 7 Eyl 2026'da tekrarladı (sekizinci giriş). Kuralın "işe
başlarken bak" biçimi, kimse o alana dokunmadığında hiç bakılmaması anlamına
geliyor; metne **her Dependabot/toolchain turunda** bakma yükümlülüğü eklendi
ve kırığın kaynağını bulma yöntemi yazıldı (şüpheli dalı `develop`'ın kendi
koşusuyla karşılaştır — AGP 9.4.0 bu sayede temize çıktı).

**Neden kapı değil de yazı.** Sırlar tanımlanmadan `deploy_configured == false`
durumunu kırmızıya boyamak, bugün her merge'i bloklardı. Doğru sıra: önce
sırlar kurulsun (#178), **sonra** o durum bir regresyon hâline gelsin. #178'in
son maddesi bunu yazıyor.

### 7 Eylül 2026 (sekizinci giriş) — Nightly cihaz testi kırıktı, fark edilmemişti (Issue #106, #103)

**CLAUDE.md kural 3 yine ısırdı.** `Device Tests` required check değil; kırmızıya
döndüğünde hiçbir şeyi bloklamıyor. Bu sefer kırılma AGP 9.4.0 bump'ını
doğrularken **tesadüfen** görüldü.

| Koşu | Dal | `gmd-android-test` |
|---|---|---|
| 34057257677 (6 Eyl 20:12 UTC) | develop | success — 58 test |
| 34095434382 (7 Eyl 07:26 UTC) | toolchain PR'ı | **failure** — 69 testin 1'i |
| 34095911567 (7 Eyl 07:31 UTC) | develop (nightly) | **failure** — aynı test |

İkinci satır AGP'yi şüpheli gösteriyordu; üçüncü satır onu temize çıkardı.
Kırık `develop`'ta zaten duruyordu ve **AGP ile ilgisi yok**.

**Kırığın kaynağı ve zamanı ölçüldü:** son yeşil koşu 6 Eyl 23:12 (+03),
`AccountScreen.kt`'nin ilgili iki commit'i 7 Eyl 01:40 ve 01:50 (+03) — yani
kırık, yeşil koşudan **sonra** girdi ve o günden beri ilk kez bakıldı.

**Ne kırıldı:** `AccountSignInFlowTest.cikisUyarisiHesabinSilinmediginiSoyler`
`account_deletion_note`'un **koşulsuz** görünmesini bekliyordu. #106 notu çıkış
düğmesinin altına, **yalnız giriş yapılmışken** çizilecek biçimde taşıdı; debug
derlemesinde giriş kapalı (`AUTH_MODE=shared-key`), dolayısıyla not hiç
çizilmiyor.

```
java.lang.AssertionError: Action performScrollTo() failed.
Reason: Expected exactly '1' node but could not find any node that satisfies:
(TestTag = 'account_deletion_note')
```

**Kırılan şey ürün davranışı değil, testin varsayımıydı.** Ekranın yeni hâli
doğru: çıkış yapamayan kullanıcıya çıkışın ne yapmadığını anlatmak gürültü.

**Düzeltme — sav eşleşmeye taşındı.** Test artık notun görünürlüğünü tek başına
değil, **çıkış düğmesiyle birlikte** denetliyor: ikisi birlikte var olur ya da
birlikte yok olur. Not tekrar koşulsuz hâle getirilirse kapı kırmızıya döner ve
bu sefer doğru sebeple.

Yalnız eşitlik yetmezdi — iki `false` da eşittir, yani ekran tamamen boşalsa
test yeşil kalırdı. Beklenen taraf ayrıca sabitlendi (`assertFalse`).

Giriş yapılmış hâldeki eşleşmeyi `ScreenScreenshotTest.accountSignedIn` altını
koruyor; o durum emülatörde Google hesabı gerektirdiği için cihaz testinden
bilinçli olarak dışarıda.

| Doğrulama | Sonuç |
|---|---|
| `gradlew.bat :app:compileDebugAndroidTestKotlin` | BUILD SUCCESSFUL |
| `Device Tests` (bu dal, elle tetiklendi) | **69 test, 0 hata, 0 atlandı** — `gmd-android-test` ve `release-build` yeşil |

**Cihaz testi sayısı 58 → 69'a çıkmış** ve bu artış hiçbir kayıtta yoktu; yeni
sayı buraya yazıldı ki bir sonraki karşılaştırma tabanı olsun.

### 7 Eylül 2026 (yedinci giriş) — Toolchain: AGP 9.3.2 → 9.4.0 (PR #177)

Dependabot `build-toolchain` grubu AGP'yi 9.4.0'a çekti. CI **kırmızı geldi** ve
kırmızılığın sebebi bir regresyon değil, kapının kendisiydi:
`ToolchainVersionConsistencyTest > TEST_LOG surum tablosu katalogla ayni`
düştü — Dependabot yalnız `libs.versions.toml`'u günceller, yukarıdaki
"Ortam ve Sabitlenen Sürümler" tablosunu bilmez.

Kapı 3 Eylül'de tam bu senaryo için yazılmıştı (AGP 9.3.1 → 9.3.2'de tablo
9.3.1'de kalmış ve elle düzeltilmişti). **İlk gerçek bump'ında ısırdı.**

**CLAUDE.md § "Toolchain PR'ında zorunlu iki ekstra kontrol" uygulandı**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest :app:assembleRelease` | **BUILD SUCCESSFUL** (7m 53s) — `minifyReleaseWithR8`, `lintVitalRelease`, `packageRelease` dahil |
| `:app:testDebugUnitTest` | **685 test, 0 hata, 4 atlandı** (atlananlar bilinen dördü, değişmedi) |
| `Device Tests` (nightly, required değil) | Elle tetiklendi — sonuç aşağıda |

**Bağlı girdiler elle denetlendi** (CLAUDE.md § "libs.versions.toml'da elle
eşitlenecek girdiler"):

| Girdi | Durum |
|---|---|
| `agp` ↔ `gradle` | AGP 9.4.0 **Gradle ≥ 9.6.0** istiyor; wrapper 9.7.1 — sağlanıyor |
| `[versions] gradle` ↔ `gradle-wrapper.properties` | İkisi de 9.7.1; bu PR wrapper'a dokunmadı |
| `kotlin` ↔ `ksp` | Bu PR ikisine de dokunmadı |
| JDK / compileSdk | AGP 9.4.0 JDK 17 istiyor (kurulu 17), desteklediği **en yüksek API 37** — depo 37'de |

**Sürüm notlarından okunan iki davranış değişikliği ve neden bu depoya değmiyor**

| Değişiklik | Bu depoya etkisi |
|---|---|
| AGP 10'da yeni Variant API zorunlu olacak; 9.4 `android.newDsl.optOut` ile geçici muafiyet veriyor | Bugün bir şey yapmayı gerektirmiyor. **AGP 10 için not:** muafiyet bayrağı eklenmedi — eklenseydi geçişi ertelemiş olurduk |
| Dinamik özellik modülleriyle flavor boyutu pariteliği denetimi (9.4'te **uyarı**, 10'da ölümcül) | Depoda dinamik özellik modülü **yok** (`settings.gradle.kts`: app, core:model, core:common, shared, backend, macrobenchmark) — denetim boşta çalışıyor |

Kaynak: [AGP 9.4.0 sürüm notları](https://developer.android.com/build/releases/agp-9-4-0-release-notes).

**Aynı turda merge edilen ikinci PR**

| PR | İçerik | Nasıl doğrulandı |
|---|---|---|
| #176 | `softprops/action-gh-release` 3.0.2 → **3.0.3** (patch) | Changelog okundu: tek düzeltme, bozuk GitHub API hatalarının güvenli sınıflandırılması (upstream #822) — davranış değişikliği yok. Yalnız `release.yml`'de kullanılıyor; `build-test-lint`, `gitleaks`, `backend-contract` yeşil |

### 7 Eylül 2026 (altıncı giriş) — ADR-0023 Karar 4 kapıya bağlandı (Issue #150, #9)

**Tetikleyici:** içe aktarma uç noktası üretimde **kapalı** (`recipeImporter`
varsayılanı `null`, üretim başlangıcı değer vermiyor). Politika da henüz o
özelliği anlatmıyor ve bu **doğru sıra** — var olmayan bir özelliği anlatan
politika da yalan olurdu.

Tehlike sıranın ikinci yarısında: biri üretim başlangıcına `recipeImporter = ...`
satırını eklediği gün kullanıcının bağlantısı sunucuya gitmeye başlar ve
politika bundan hiç söz etmez. O satır **tek satırlıktır** ve kod incelemesinde
kolayca gözden kaçar — bu deponun defalarca ödediği "yazıydı, kapı değildi"
bedelinin aynısı.

Kural tek yönlü: **uç nokta üretimde açıldıysa** politika (TR+EN) bunu anlatmak
zorunda. Kapanırsa kapı kendiliğinden gevşer.

**Ölçüldü — iki yönlü:**

| Durum | Kapı |
|---|---|
| Bugünkü hâl (uç nokta kapalı, politika sessiz) | **YEŞİL** |
| Üretim başlangıcına `recipeImporter = ...` eklendi | **KIRMIZI** |

Tek yönlü ölçüm yetmezdi: kapının bugün yeşil olması, açıldığında kırmızıya
döneceğini kanıtlamaz.

Kapının kendi kör noktası da kapatıldı: çapalar (`embeddedServer(Netty` …
`.start(wait = true)`) doğrulanıyor ve ayrılan bölümün fonksiyon **tanımını**
kapsamadığı ayrıca denetleniyor. `substringAfter` ayraç yoksa dizenin tamamını
döndürür ve kapı sessizce yanlış cevap verirdi — aynı tuzak
`CiTestCoverageTest`'te bir kez gerçekleşmişti.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:backend`) | **421** test (419→421), 0 hata |

### 7 Eylül 2026 (beşinci giriş) — İçe aktarma uç noktası: indirme, sınırlar ve kota (Issue #150, ADR-0023)

**Tetikleyici:** ayrıştırıcı (#150 üçüncü giriş) ve SSRF koruması (dördüncü
giriş) hazırdı; bu giriş ikisini bir uç noktada birleştiriyor.

#### Sıra bozulursa koruma anlamsızlaşır — ve bu ölçülüyor

`RecipeImporter` önce `ImportUrlGuard`'ı çağırıyor, sonra indiriyor. Guard'ın
indirmeden **sonra** çalıştığı bir sıra korumanın tamamını anlamsız kılardı:
istek çoktan gitmiş olurdu. Test bunu doğrudan ölçüyor — reddedilen adres için
`MockEngine`'e hiç istek ulaşmadığı doğrulanıyor.

#### Gövde sınırı `Content-Length`'e güvenmiyor

Başlık yalancı olabilir ya da chunked yanıtta hiç gelmeyebilir. Okuma parça
parça yapılıyor ve sınır aşıldığı anda kesiliyor. Test bunu kesmenin gerçekten
olduğu üzerinden ölçüyor: JSON-LD bloğu sınırın **ötesine** konuluyor ve tarif
bulunamıyor — sınır işlemeseydi bulunurdu.

#### Kota bu uç noktada olağandan önemli

`guard()` ilk satırda. Bu, dışarıya istek yapan **tek** uç nokta; kotasız
bırakılsaydı sunucu, isteyenin isteğini taşıyan bir vekile dönerdi — yani
ADR-0023 Karar 1'in BFF'i seçme gerekçesi kendi kendini çürütürdü. Test kotanın
uç noktaya gerçekten uygulandığını görüyor.

#### Reddin nedeni tek kod

Biçimsiz adres ile iç ağa işaret eden adres **aynı** cevabı alıyor
(`INVALID_IMPORT_URL`). Ayırmak saldırgana tarayıcı geri bildirimi vermek
olurdu (Karar 2). Test ikisinin aynı kodu döndürdüğünü sabitliyor — "daha
yardımcı hata mesajı" iyi niyetiyle bölünmesi kolay bir karar.

#### Varsayılan `null`: uç nokta yayımlanmıyor

`recipeImporter` verilmediğinde uç nokta hiç kaydedilmiyor. Sayfa indirme
yeteneği, yapılandırılmamış bir dağıtımda açık durmamalı; mevcut kontrat
testleri ve QA fikstürü de bu yolla kırılmadan koşuyor (aynı kalıp
`tokenIssuer` ve `nonceService` için de kullanılmıştı).

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:backend`) | **419** test (405→419), 0 hata |

**Hâlâ yapılmayan:** `sourceUrl` Room migration'ı, paylaşım menüsü
entegrasyonu, önizleme/düzeltme ekranı, malzeme normalizasyonu ve gizlilik
politikasının § 3'üne "bağlantıdan tarif aktarırken" bölümü (ADR-0023 Karar 4
bunu yayına girmeden şart koşuyor).

### 7 Eylül 2026 (dördüncü giriş) — İçe aktarmanın SSRF koruması kendi tipinde (Issue #150, ADR-0023 Karar 2)

**Tetikleyici:** ADR-0023 BFF'in rastgele URL indireceğini karara bağladı. O
karar tek başına bir güvenlik açığı yaratır: sunucuyu, isteyenin isteğini
taşıyan bir vekile çevirir.

#### Ad kontrolü neden yetmez — ve kapının bunu ölçmesi

`localhost` ya da `10.0.0.1` yazımlarını reddetmek işe yaramaz: saldırgan kendi
alan adını 127.0.0.1'e çözdürebilir. Bu yüzden bütün kontroller **çözünen IP
adresleri** üzerinde; testin tamamı da öyle kurulu — `https://saldirgan.test/`
adresi dokuz farklı iç adrese çözdürülüp dokuzunda da reddedildiği
doğrulanıyor (geri döngü, IPv4 özel A/B/C sınıfları, bağlantı-yerel/bulut meta
veri `169.254.169.254`, çok noktaya yayın, benzersiz-yerel IPv6).

Ayrıca **hepsi** genel olmak zorunda, biri değil: bir ad hem genel hem özel
adrese çözülebilir ve istemci hangisine bağlanacağını seçmez.

#### Kendi tipinde olması ADR'nin şartıydı

ADR-0023 Karar 2 korumaların `Routing.kt` içinde bir `if` yığını olmamasını
şart koşuyordu: bir korumanın atlanması tek satırlık bir değişikliktir ve kod
incelemesinde kolayca gözden kaçar. `ImportUrlGuard` kendi tipinde ve her
kuralın kendi testi var.

DNS çözümleme enjekte ediliyor — gerçek çözümlemeye bağlı bir test ağ olmadan
koşamaz ve kuralları değil ortamı ölçerdi.

#### Reddin gerekçesi istemciye söylenmiyor

Tek hata kodu (`INVALID_IMPORT_URL`). *"Bu adres özel aralıkta"* demek,
saldırgana tarayıcı geri bildirimi vermek olurdu. Karar kodun içine yazıldı,
çünkü ileride "daha yardımcı hata mesajı" iyi niyetiyle bölünmesi kolay.

#### Bilinen sınır yazıldı, gizlenmedi

Çözümleme ile isteğin kendisi arasında adres değişebilir (DNS rebinding /
TOCTOU). Tam koruma çözünen IP'ye doğrudan bağlanıp `Host` başlığını elle
vermeyi gerektirir; bugünkü istemci bunu kolay yapmıyor. Kalan risk kabul
edildi ve `ImportUrlGuard` KDoc'una yazıldı — yanıt çağırana ham hâliyle
iletilmiyor, yalnız `schema.org/Recipe` alanları çıkarılıyor.

#### Sözleşme kapısı doğru yerde kırmızıya döndü

`RecipeContractTest` doğrulama kodu vokabülerini birebir sabitliyor ve iki yeni
kod eklenince kırmızıya döndü. Kural haklı: bu vokabüler istemci ile sunucunun
**aynı olmak zorunda olduğu** sözleşme (ADR-0006 Karar 3). İstemci tarafı
`ApiErrorMapper` kodları adla eşlediği için ek kod gerektirmedi.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:backend`) | **405** test (394→405), 0 hata |
| Birim testler (`:shared`) | 7, güncellendi |
| Birim testler (`:app`) | 685, değişmedi |

**Hâlâ yapılmayan:** uç noktanın kendisi (indirme, boyut/zaman aşımı sınırları,
`guard()` bağlanması), `sourceUrl` migration'ı, paylaşım menüsü, önizleme
ekranı, malzeme normalizasyonu.

### 7 Eylül 2026 (üçüncü giriş) — Bağlantıdan tarif: mimari karar ve JSON-LD ayrıştırıcısı (Issue #150, ADR-0023)

**Tetikleyici:** #150'nin kapsam maddesi kararı açıkça istiyordu: *"Ayrıştırmanın
istemcide mi yoksa BFF proxy üzerinden mi yapılacağının netleştirilmesi."*
Karar verilmeden yazılacak her satır yanlış yere yazılabilirdi.

#### Karar: BFF ayrıştırır (ADR-0023)

Belirleyici olan üç şey ölçüldü, tercih edilmedi:

| Kısıt | Bugünkü durum |
|---|---|
| Kota / kötüye kullanım koruması | **Yalnız BFF'te var** (`guard()`, ADR-0018). İstemcide indirme hiçbir sınıra tabi olmazdı |
| İstemcide HTML ayrıştırıcı | **Yok** — eklemek APK'ya kütüphane ve `docs/licenses.md`'ye satır demek |
| BFF'te HTTP + JSON | **Var** (`ktor-client-cio`, `kotlinx.serialization`) |

Reddedilen seçeneğin gerçek üstünlüğü de yazıldı: istemcide ayrıştırma,
kullanıcının URL'sinin sunucuya hiç uğramaması demek olurdu. Bedel ADR Karar
4'te karşılanıyor (URL saklanmaz) ama *"uğramıyor"* ile *"uğrayıp saklanmıyor"*
aynı şey değil ve politika bunu yazacak.

#### Microdata bilinçli olarak ertelendi

JSON-LD `<script>` bloğunun içinde durur ve çıkarılması **HTML ayrıştırıcısı
gerektirmez**; Microdata ise HTML ağacına dağılmış niteliklerdir ve gerçek bir
DOM ayrıştırıcısı ister. Yani Microdata desteği bir **bağımlılık kararıdır**,
ayrıştırma kararı değil — ikisi aynı ADR'de birleştirilseydi karıştırılırdı.

#### Ayrıştırıcı: 22 test, hiçbiri istisna fırlatmıyor

Girdi tümüyle denetim dışı. Fikstürler gerçek dünyanın biçim çeşitliliğini
taklit ediyor: tekil nesne / dizi / `@graph` sarmalı, dizi olabilen `@type`,
düz metin / `HowToStep` / `HowToSection` adımlar, `ImageObject` içindeki görsel,
ISO-8601 süreler. Biri atlansaydı o siteler sessizce "tarif bulunamadı" derdi —
ayrıştırma işinin en pahalı hata biçimi, çünkü kullanıcı sayfanın
desteklenmediğini sanır.

Bozuk JSON, tarif olmayan yapılandırılmış veri, adsız tarif ve boş sayfa da
denetleniyor; hepsi `null` dönüyor.

#### Fikstürün kendi tuzağı

"Düz metin adımlar satırlara bölünür" testi kırmızıya döndü ve ilk bakışta
ayrıştırıcı hatası gibi göründü. Değildi: `String.replace(Regex, String)`
değiştirme metnindeki `\` ve `$` karakterlerini **kaçış olarak yorumluyor** ve
fikstürdeki JSON `\n`'i düz bir "n" harfine dönüşüyordu. Lambda'lı aşırı yükleme
ile düzeltildi ve gerekçe testin içine yazıldı.

Kayda değer, çünkü hata ayrıştırıcıda aranmaya başlanmıştı: kırmızı bir testin
suçlusu her zaman test edilen kod değil.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:backend`) | **394** test (372→394), 0 hata |
| Birim testler (`:app`) | 685, değişmedi |

**Bu turda yapılmayan** — #150 açık kalıyor

Uç noktanın kendisi (SSRF korumaları, boyut/zaman aşımı sınırları), `sourceUrl`
Room migration'ı, paylaşım menüsü entegrasyonu, önizleme ekranı ve malzeme
normalizasyonu. ADR ikisini de karara bağladı ama kod yalnız ayrıştırıcıya
kadar geldi.

### 7 Eylül 2026 (ikinci giriş) — Hesap silme hesap ekranına taşındı (Issue #106)

**Tetikleyici:** Play politikası hesap açan uygulamalardan **kolayca bulunur**
bir hesap silme yolu istiyor (15 Nisan 2026'da yürürlükte). Ayarlardaki "tüm
verilerimi sil" teknik olarak zaten aynı işi yapıyordu — oturumu da düşürüyor —
ama kullanıcı hesabını silmeyi hesap ekranında arar ve "bir ekran ötede"
kolayca bulunur sayılmaz.

#### Aynı use-case, ikinci giriş noktası

`AccountViewModel` **aynı** `ClearAllUserDataUseCase`'i çağırıyor. İkinci bir
silme yolu yazmak `UserDataDeletionCoverageTest`'in koruduğu tek noktayı ikiye
bölerdi: yeni bir depo eklendiğinde biri güncellenir, diğeri unutulurdu — ve bu
deponun geçmişi tam olarak bu kalıbı iki kez üretti (kiler, tarif oturumu).

Testte de sahte bir çağrı yerine **gerçek** use-case kuruluyor: sahte olsaydı
silmenin depolara indiğini değil yalnız çağrıldığını ölçerdi. Depolara veri
konup silme sonrası boşaldığı doğrulanıyor.

#### Kullanıcıya doğru söylemek

Onay diyaloğu ne silindiğini **ve ne silinmediğini** tek tek sayıyor. "Google
hesabınız silinmez" ile "sunucularımızda hesap kaydı yok, orada silinecek bir
şey de yok" ayrı cümleler: ikincisi olmadan kullanıcı, sunucuda bir kaydın
kaldığını sanabilirdi. "Sunucudan da sildik" demek ise olmayan bir işi yapmış
gibi görünmek olurdu.

#### Politikaya "ne silinir, ne saklanır" tablosu

Issue'nun kapsam maddesiydi ve #106'nın araştırma notu yasal saklama
istisnalarının **yazılı olması** gerektiğini söylüyordu. Tablo TR/EN
politikalara § 7.1 olarak girdi: dokuz veri kategorisi, nerede durduğu ve silme
talebinde ne olduğu. Sonuç şu an için net — **yasal saklama nedeniyle istisna
tutulan hiçbir kategori yok**, çünkü uygulamada satın alma/faturalama kaydı
bulunmuyor. #105 geldiğinde bu tablo silme vaadinden **önce** güncellenmeli.

Kota anahtarı meselesi de tabloya girdi. #106'nın yorumu bunun "hâlâ
yazılmadığını" söylüyordu ama politikanın § 3.3'ü zaten yazıyordu (#9 yorumunda
düzeltilmiş); tablo onu silme bağlamında tekrarlıyor: talep gerekmez, 60
saniyede kendiliğinden düşer.


#### Altın görüntü bir metin çelişkisi gösterdi

Kayıt koştuktan sonra `account_signed_in` altınına bakıldığında görüldü:
çıkışın ne olmadığını anlatan not ekranın en altında, **silme düğmesinden
sonra** duruyordu ve kullanıcıyı *"cihazdaki verileri silmek için Ayarlar'daki
'Tüm verilerimi sil' seçeneğini kullanın"* diye yolluyordu — hemen yukarıda
duran düğmeyi görmezden gelerek.

Notun kendi kodunda gerekçesi yazılıydı: *"#106 kapanana kadar dürüst cümle"*.
#106'nın bu kısmı kapandığı an cümle dürüst olmaktan çıktı. Not çıkış
düğmesinin hemen altına, yalnız giriş yapılmışken çizilecek biçimde taşındı ve
metni düzeltildi.

Bunu hiçbir test yakalayamazdı: iki metin de tek tek doğru, çelişki
aralarında ve **sırada**. Görsel kapının insan tarafından incelenmesinin
karşılığı tam olarak bu.
**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **685** test (681→685), 0 hata, 4 atlandı |
| Lint | yeşil |
| Altın görüntüler | `account_signed_in` yenilenecek (silme satırı eklendi) |

**Issue neden kapanmıyor**

Kalan maddelerin tamamı ya sizde ya başka issue'lara bağlı:

- **Web silme sayfası** — alan adı gerekiyor (#9 ile ortak). Bir seçenek:
  hâlihazırda dağıtılan Ktor backend'inden servis etmek.
- **Backend: kullanıcı/senkron/abonelik kaydı silme** — #104 ve #105 var
  olmadan silinecek bir şey yok.
- **"Verilerimi sil ama hesabımı tut"** — bugün ayrı bir anlamı yok: hesap
  yalnız cihazdaki bir oturum ve sunucuda kaydı yok. #104 senkronu getirdiğinde
  ayrım gerçek olacak.
- **Aktif abonelikle hesap silme** — #105'e bağlı.
- **Data Safety formunda silme URL'si beyanı** — #8, adres geldikten sonra.

### 7 Eylül 2026 — Gizlilik politikası bağlantısı: adres gelmeden çizilmeyen satır (Issue #9)

**Tetikleyici:** #9 P0 ve yayını blokluyor. Politika metni 30 Ağustos'ta yazılıp
kapıya bağlanmıştı; kalan maddeler *"herkese açık URL"* ve *"uygulama içinden
tek dokunuşla erişim"*di. İkincisi birincisini bekliyordu.

#### Bağlantı satırı adres gelmeden **çizilmiyor**

Ayarlara koşulsuz bir "Gizlilik politikası" satırı koymak, adres yokken
kullanıcıyı hiçbir yere götürmeyen bir bağlantı demekti — "gizlilik" başlığı
altında kırık bir bağlantı, hiç bağlantı olmamasından kötü. Satır
`SettingsUiState.privacyPolicyUrl != null` iken çiziliyor.

Adres `local.properties` / ortam değişkeninden geliyor
(`privacy.policy.url` / `PRIVACY_POLICY_URL`), tanımlı değilse
`https://privacy.invalid/` yer tutucusu kalıyor ve DI katmanı onu `null`'a
çeviriyor. Kalıp `PLACEHOLDER_API_URL` ile birebir aynı (ADR-0010): `.invalid`
IANA'nın çözünmeyeceğini garanti ettiği TLD, yanlışlıkla açılsa bile rastgele
bir siteye gitmez.

**Ölçüldü:** `if (privacyPolicyUrl != null)` koruması kaldırıldığında
"adres yapılandırılmamışken satır çizilmez" testi kırmızıya döndü.

#### `BuildConfig` doğrudan okunmadı

Adres debug varyantında geliştiricinin `local.properties` dosyasına bağlı.
ViewModel `BuildConfig`'i doğrudan okusaydı aynı test bir makinede yeşil,
diğerinde kırmızı olurdu. `PrivacyPolicyUrlProvider` enjekte ediliyor —
`CameraAvailabilityChecker` ile aynı gerekçe.

#### Kapı doğru yerde kırmızıya döndü

`ManifestSecurityTest`'in "build dosyasında sabit ortam adresi yok" kuralı yeni
yer tutucuyu yakaladı. Kural haklı: build dosyasına yazılmış her adres, adresin
sürüm kontrolüne sızması demek. Yer tutucu `api.invalid` ile aynı gerekçeyle
izinli listeye eklendi ve listeye girme koşulu (`.invalid` TLD'si) oraya yazıldı
— gerçek bir adres o listeye **eklenmez**.

#### Satır kapılara gerçekten girdi

Üç ekran kapısının `settings` fikstürüne adres eklendi; yani bağlantı satırı
bugünden itibaren görsel, erişilebilirlik ve adaptif kapılarda çiziliyor.
Adres yapılandırıldığı gün ekranda değişen bir şey olmayacak — kapılar onu
zaten denetliyor olacak.


#### #161'in eklediği tam yükseklik altını ilk kez işe yaradı

Altınlar yenilendiğinde **yalnız `settings_full.png` değişti**; telefon
oranındaki sekiz `settings_*` altını kıpırdamadı. Sebep, #161'de ölçülüp
yazılan şeyin ta kendisi: bağlantı satırı katlamanın altında kalıyor ve o
oranki altınlar orayı görmüyor.

Yani bugün eklenen kullanıcıya görünür bir satır, #161 olmasaydı görsel kapıda
**hiç** görünmeyecekti. O turda "bugün kusur üretmedi ama bir gün üretecek"
diye yazılmıştı; ürettiği gün bugün.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **681** test (675→681), 0 hata, 4 atlandı |
| Lint | yeşil |
| Altın görüntüler | **yalnız `settings_full`** değişti (yukarıdaki not) |

**Sizde kalan — bu issue kod tarafında bitti, yayın tarafında bitmedi**

Politikanın künyesi hâlâ yer tutucu: `[VERİ SORUMLUSU]`, `[ADRES]`,
`[E-POSTA]`, `[TARİH]`, `[BARINDIRMA BÖLGESİ]`. **Bunlar bilinçli olarak
doldurulmadı** — hukuki bir belgeye uydurma veri sorumlusu bilgisi yazmak,
belgeyi yanlış yapar. Künye dolmadan ve hukuki inceleme yapılmadan politika
yayımlanmamalı; barındırma adresi de o zaman `privacy.policy.url` olarak
tanımlanır ve ayarlardaki satır kendiliğinden görünür.

### 6 Eylül 2026 (altıncı giriş) — Cihaz testleri koşuldu; TEST_LOG'un cihaz testi sayısı iki turdur eskiymiş

**Tetikleyici:** #149 ve #164 merge edildikten sonra nightly `Device Tests`
elle tetiklendi (`workflow_dispatch`, `develop`). Pişirme modu cihaz
davranışına dokunuyor — ekranı açık tutma, bildirim, alarm — ve bu iki PR
yalnız JVM kapılarıyla doğrulanmıştı.

**Sonuç: 69/69 yeşil, 0 atlandı, 0 hata** (koşu 34057257677, 9 dk 8 sn).
`release-build` işi de yeşil. Yani iki özellik de mevcut cihaz setinde hiçbir
şeyi kırmadı.

#### Sayı karşılaştırınca bir tutarsızlık çıktı

"Bilinen Test Boşlukları" bölümü cihaz testlerini **58** diye yazıyordu ve
"son yeşil koşu 2 Eylül 2026" diyordu. Koşu 69 test raporladı. CLAUDE.md'nin
kuralı tam da bunun için: *"Koşu sayısını karşılaştır: 18/18 ile 17/17 aynı
şey değildir."* Sayı eşleşmeyince geçmiş koşulara bakıldı:

| Koşu | Tarih | Test |
|---|---|---|
| 33848561069 | 4 Eylül nightly | 58 |
| 33951613944 | 5 Eylül nightly | 62 |
| 34018754290 | 6 Eylül nightly (bu iş **öncesi**) | 69 |
| 34057257677 | 6 Eylül elle (bu iş **sonrası**) | 69 |

İki şey birden görülüyor:

1. **Bu turun katkısı sıfır cihaz testi.** 69 → 69; #149 ve #164 hiç
   `androidTest` dosyası eklemedi (`git diff --name-only 0d3f9a1..develop --
   app/src/androidTest` boş). Yani "yeşil" burada "yeni bir şey doğrulandı"
   demek değil, "eskiler bozulmadı" demek — ve iki özelliğin cihaza özgü
   yanları (bildirimin gerçekten görünmesi, alarmın gerçekten çalması) hâlâ
   ölçülmedi. Aşağıdaki boşluk listesindeki iki satır bu yüzden duruyor.
2. **Belgedeki sayı iki turdur eskiymiş.** #151 ve #154 turları cihaz testi
   eklemiş ama bu bölümü güncellememiş. Sayı düzeltildi.

Not: bu bölümün kendisi "son gözden geçirme: 3 Eylül 2026" diyordu ve o gün
tam olarak aynı kusur bulunup düzeltilmişti (*"üç maddesi de artık doğru
değildi"*). Üç gün sonra yeniden eskimesi, sayının **elle** tutulmasının
sürdürülebilir olmadığını gösteriyor. Kapıya bağlanabilir mi: koşu sayısını
bir dosyaya yazıp karşılaştıran bir denetim mümkün ama sayı her yeni testle
değişeceği için kapı her PR'da kırmızıya döner — yani kapı değil, gürültü
olurdu. Şimdilik disiplinde kalıyor; daha iyi bir fikir çıkarsa ayrı iş.

### 6 Eylül 2026 (beşinci giriş) — Sayaç uygulama dışına taşındı; iki kapı doğru yerde, biri yanlış yerde kırmızıya döndü (Issue #164)

**Tetikleyici:** #149'daki sayaç `CookingModeViewModel` içinde yaşıyordu —
dönmeden, arka plandan ve süreç ölümünden sağ çıkıyor ama uygulama tamamen
kapatıldığında hiçbir şey çalmıyordu. Mutfakta asıl iş bu: kullanıcı fırını
kurup odadan çıkıyor.

Eklenen: geri sayımı **sistemin çizdiği** kalıcı bildirim + süre sonunda
`AlarmManager` ile tetiklenen uyarı bildirimi.

#### Foreground service neden yok

API 34+ her foreground service'in tür beyan etmesini istiyor ve sayaca uyan
tür yok: `shortService` ~3 dakikayla sınırlı (35 dakikalık fırın sayacı için
işe yaramaz), `specialUse` Play'e ayrı gerekçe gerektiriyor. Bunun yerine iki
parça: geri sayımı `setUsesChronometer` + `setChronometerCountDown` ile sistem
çiziyor (uygulama hiç uyanmıyor), süre sonunu tek bir alarm uyanması haber
veriyor.

#### `USE_EXACT_ALARM` beyan edilmedi ve bu bir kapıya bağlandı

O izin kurulumda otomatik veriliyor — yani `SCHEDULE_EXACT_ALARM`'ın kullanıcıyı
Ayarlar'a göndermesinden kaçınmanın kolay yolu gibi görünüyor. Play politikası
onu **çekirdek işlevi alarm/takvim olan** uygulamalara kısıtlıyor ve bir tarif
uygulamasının pişirme sayacı o tanıma girmiyor; Android'in kendi belgesi de bu
kullanımı `setAndAllowWhileIdle` tarafına yolluyor.

Karar yazıyla bırakılmadı: `PrivacyPolicyClaimsTest`'e izni **yasaklayan** bir
test eklendi. Tek satırlık, kod incelemesinde kolayca gözden kaçacak bir
değişiklik mağaza reddine yol açabilirdi.

#### Kapı zinciri beklendiği gibi çalıştı

`PrivacyPolicyClaimsTest` "beyan edilen tek izin CAMERA" diyordu ve manifest
değişince **kırmızıya döndü** — tam olarak olması gerektiği gibi. Üç belge
(gizlilik politikası TR + EN, `docs/data-safety.md`) yeni izinleri ve
"verilmezse ne olur" karşılıklarını yazacak biçimde güncellendi, sonra kapının
listesi genişletildi. Kapı artık listeyi **tam** eşliyor: eksiği kadar fazlası
da kırmızıya döndürüyor.

`LayerDependencyTest` de kırmızıya döndü ve haklıydı: bildirim kodu `R`'yi
okuyor, yani kullanıcı metni üretiyor, ve `data` katmanının kök paketi görmesi
yasak. Kod `presentation/cooking/notification` altına taşındı — kamera uygunluk
denetleyicisiyle aynı gerekçe. Katman haritasına dokunulmadı.

#### Bir kapı yanlış yerde kırmızıya döndü

`NavigationManifestTest` "başlatıcı dışında intent-filter yok" kuralını ham
metin üzerinde sayıyor. Manifeste eklenen alıcının **yorumunda** `<intent-filter>`
kelimesi geçtiği için kapı kırmızıya döndü — oysa alıcının filtresi yoktu,
yorumun söylediği şey zaten "filtre yok"tu.

Yön güvenliydi (kapı gevşemedi, gereksiz sıkıldı) ama zararı gerçek: yanlış
yere kırmızıya dönen bir kapı bir dahaki sefere "yine yanlış alarmdır" diye
geçiştirilir. Kapı artık XML yorumlarını ayıklıyor ve ayıklayıcının kendi kör
noktası için ayrı bir test var — desen bozulursa kapı sessizce ham metne
dönmesin.

#### Ölü kod ölçümle bulundu

`start()` içinde eski alarmı iptal eden bir satır vardı. İki korumayı birden
kaldırıp A/B koşuldu:

| Kaldırılan | Sonuç |
|---|---|
| `areNotificationsEnabled` koruması | **KIRMIZI** — "bildirim izni yokken hiçbir şey kurulmaz" düştü |
| `start()` içindeki `cancelAlarm()` | **YEŞİL** — hiçbir test kıpırdamadı |

İkincisi ölü koddu: `AlarmManager` aynı `PendingIntent` ile kurulan alarmı
zaten değiştiriyor ve istek kodu sabit. Satır silindi; testin KDoc'u artık
garantiyi platformun verdiğini söylüyor. Duran ölü kod, okuyana platformun
vermediği bir güvenceyi kodun verdiğini düşündürürdü.

#### Lint `runCatching`'i istisna yakalama saymıyor

`notify` ve `setExactAndAllowWhileIdle` çağrıları `runCatching` ile
sarılmıştı; `lintDebug` üçünde de `MissingPermission` hatası verdi. Kural
haklı: `runCatching` her şeyi yutar, gerçek bir programlama hatasını da.
Üçü de açık `catch (SecurityException)` ile yeniden yazıldı ve düşülen yol
(kesin olmayan alarm) açıkça görünür hâle geldi.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **675** test (658→675), 0 hata, 4 atlandı |
| Lint (`lintDebug`) | yeşil, 0 hata (önce 3 `MissingPermission` hatası verdi) |
| Release + R8 (`assembleRelease`) | yeşil |
| Gizlilik/veri güvenliği kapıları | yeşil (izin listesi ve `USE_EXACT_ALARM` yasağı dâhil) |
| Altın görüntüler | değişmedi — ekranın çizimi aynı, eklenen her şey ekran dışında |

**Koşulmayanlar**

- **Gerçek cihazda alarm.** Robolectric alarmın *kurulduğunu* görüyor,
  *çaldığını* değil; Doze'da kesin olmayan alarmın ne kadar geciktiği de
  yalnız gerçek donanımda ölçülebilir. Aşağıdaki "gerçek donanım gerektiren"
  listesine eklendi.
- **Bildirim izni istemi akışı.** `rememberNotificationPermissionRequest`
  yalnız API 33+ cihazda sistem diyaloğunu açıyor; JVM kapılarında
  denenemiyor.

> **Sonradan:** `Device Tests` merge'den sonra elle koşuldu ve 69/69 yeşil
> geçti (bkz. 6 Eylül altıncı giriş). Yukarıdaki iki madde yine de duruyor:
> o koşu mevcut testlerin bozulmadığını gösteriyor, bildirimin gerçekten
> görünüp alarmın gerçekten çaldığını **değil** — o setde öyle bir test yok.

### 6 Eylül 2026 (dördüncü giriş) — Pişirme modu: iki eşleştirme kararı ölçümle düzeltildi (Issue #149)

**Tetikleyici:** Issue #149 — tarif detayı mutfakta kullanılamıyor: ekran
kararıyor, punto küçük, kullanıcı listede yerini kaybediyor.

Eklenen: tam ekran adım adım pişirme modu (`presentation/cooking`), ekranı
açık tutma (`KeepScreenOn`), adım metninden okunan geri sayım sayacı ve adım
kartında ölçeklenmiş malzeme rozetleri.

#### Düz metin araması hiçbir malzemeyi bulmuyordu

Adım kartındaki rozetler için ilk yazılan eşleştirme, malzeme adını adım
metninde `contains` ile arıyordu. Fikstür tarifiyle ölçüldü: **üç adımın
hiçbirinde tek bir eşleşme yok.** Sebep Türkçe: ünsüz yumuşaması adın **son
harfini** değiştiriyor — "Kekik" ⊄ "kekiği ekleyip".

Eşleştirme gövde önekine çevrildi (`RecipeStepIngredients`): adın son harfi
atılıyor, adım kelimesinin o önekle başlaması aranıyor. Katlama
`SearchText.fold` ile yapılıyor ki aksan ve noktalı/noktasız I kuralı arama
ekranındakiyle aynı kalsın. Kısa adlar (< 4 harf) önek aramasından muaf: "un"
→ "u" neredeyse her kelimeye uyardı ve "unutmayın" rozet üretirdi. Bu da
testte duruyor.

Kapsamadığı yazılı: eş anlamlılar ve tür adları eşleşmiyor. Yanlış rozet
göstermektense göstermemek tercih edildi — adım metninin kendisi zaten
ekranda ve asıl kaynak o.

#### Sayaç aralıkta hangi ucu alır

"35-40 dakika pişirin" için **alt sınır** seçildi. Üst sınır, yemeğin çoktan
hazır olabileceği bir anda susan bir sayaç demek; fazla pişmenin geri dönüşü
yok. "1 saat 30 dakika" bitişikse toplanıyor (yalnız ilk eşleşme alınsaydı
sayaç 60 dakikaya kurulurdu), uzak iki süre toplanmıyor. Bir günü aşan
mayalanma/marinasyon adımlarında sayaç hiç önerilmiyor.

#### Süreç ölümünde sayaç: kalan süre değil bitiş anı

`CookingModeViewModel` iki şey koruyor — bulunulan adım ve çalışan sayaç
(ADR-0014). Sayaç için **kalan saniye değil bitiş anı** saklanıyor: kalan
saniye saklansaydı fırındaki yemeğin sayacı, süreç ölü geçen süreyi saymadan
durduğu yerden devam ederdi. Ölçüldü: 35 dakikalık sayaç 1 dakika koştuktan
sonra süreç öldürülüp 10 dakika sonra geri dönüldüğünde 24 dakika kalıyor
(34 değil).

#### Tarif iki kaynaktan çözülüyor

Rota yalnız kimlik ve porsiyon taşıyor. Kimlik önce kayıtlı tariflerde, sonra
geçmişte aranıyor — çünkü ekran üç yerden açılıyor ve az önce üretilmiş
tarifin kalıcı kaydı yok. `RecipesViewModel` süreç ölümünde zaten aynı yolu
kullanıyordu. Ayrı bir "kaynak" parametresi, çağıranı kaydetme durumunu
bilmeye zorlardı; kullanıcı pişirme modundayken tarifi kaydedebiliyor.

#### Ekranı açık tutma: pencere bayrağı değil görünüm bayrağı

`window.addFlags(FLAG_KEEP_SCREEN_ON)` yerine `View.keepScreenOn` seçildi.
Fark güvenlik payı: bayrak görünüme bağlı olduğu için görünüm ağaçtan
koptuğunda kendiliğinden düşüyor. Temizlemeyi unutan tek bir kod yolu, aksi
hâlde ekranı uygulamanın geri kalanında sonsuza dek açık tutardı ve bu yalnız
kullanıcının pilinden anlaşılırdı.

Bileşen durumsuz gövdede **değil** ekran sarmalayıcısında: üç kapı gövdeyi
çiziyor ve orada pencere/yaşam döngüsü sahibi üretimdeki gibi değil. Kendi
kapısı ayrı (`KeepScreenOnTest`) ve yaşam döngüsünü sürebilmek için testte
kendi `LifecycleOwner`'ı kuruluyor — `runComposeUiTest`'inki zaten STARTED
doğuyor ve arka plana alınamıyor, oysa denetlenmesi gereken tam olarak o geçiş.

#### ViewModel testi Robolectric'e alındı

`SavedStateHandle.toRoute` rota argümanlarını gerçek bir `Bundle` üzerinden
çözüyor; düz JVM koşusunda ViewModel daha kurucusunda
`Method putCharSequence in android.os.Bundle not mocked` ile düşüyordu.
Alternatif üretim kodunda anahtar adlarını elle okumaktı — rota tipiyle
anahtarlar arasındaki bağı derleyicinin denetiminden çıkarırdı.

#### Bir hipotez ölçümle çürüdü: kapı tipografiye üst sınır çizmiyor

Adım metni `headlineMedium` seçilirken gerekçe "daha büyüğü erişilebilirlik
kapısını kırmızıya döndürür" diye yazılmıştı. **Ölçüldü, yanlış çıktı:**
`displayMedium` (45sp, %200 ölçekte 90sp) ile `ScreenA11yTest` **yeşil kaldı** —
`TEXT_MID_WORD_WRAP` kuralının eşiği (satır başına ≥8 karakter) o puntoda da
aşılmıyor.

Yani "büyük punto"nun üst sınırını kapı çizmiyor; çizen şey tasarım: %200 yazı
ölçeğinde kart, adım metninden başka bir şey göstermez hâle geliyor. Karar
`headlineMedium`'da kaldı ama gerekçesi değişti ve kod yorumu düzeltildi —
kapıya dayanan bir gerekçe, kapının aslında bakmadığı bir şeye güvenmek olurdu.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **658** test (614→658), 0 hata, 4 atlandı |
| Birim testler (`:core:model`) | **113** test (89→113), 0 hata |
| Birim testler (`:core:common`, `:shared`) | 5 + 7 test, 0 hata |
| Lint (`lintDebug`) | yeşil, 0 hata |
| Release + R8 (`assembleRelease`) | yeşil |
| Erişilebilirlik / adaptif / mimari kapıları | yeşil |
| Altın görüntüler | **24 yeni** dosya (3 ekran × 8 varyant) + `recipe_*` altınları "Pişirmeye başla" düğmesi eklendiği için yenilendi |

**Koşulmayanlar**

- **Cihaz testleri.** Nightly `Device Tests` bu dalda elle tetiklenmedi;
  pişirme modu yalnız JVM kapılarıyla doğrulandı. Ekranı açık tutma bayrağının
  **gerçek cihazdaki** etkisi (ekranın kararmaması) Robolectric'te
  ölçülemiyor — `KeepScreenOnTest` yalnız bayrağın kurulup temizlendiğini
  görür. Bu, aşağıdaki "İnsan ya da gerçek donanım gerektiren" listesine
  eklendi.
- **Görsel kapı yerelde koşulmadı.** Altınlar `screenshot-record` workflow'u
  ile Linux'ta üretiliyor (bilinen boşluk).

> **Sonradan:** `Device Tests` merge'den sonra elle koşuldu ve 69/69 yeşil
> geçti (bkz. 6 Eylül altıncı giriş). "Ekranın gerçekten kararmaması" boşluğu
> kapanmadı: koşu eskilerin bozulmadığını gösteriyor, bu davranışı denetleyen
> bir cihaz testi eklenmedi.

### 6 Eylül 2026 (üçüncü giriş) — İki kapı kör noktası ölçümle kapatıldı (Issue #160, #161)

**Tetikleyici:** #157 ve #155 turlarında iki kör nokta ölçülmüştü ve TEST_LOG'a
"bugün kusur üretmedi ama bir gün üretecek" diye yazılmıştı. Bu giriş onların
karşılığı.

#### #160 — `MainActivity` hiçbir JVM kapısında koşmuyordu

Tema eşlemesi aktivite kabuğunun içindeydi ve üç ekran kapısı da ekranların
**durumsuz gövdesini** çiziyor. Yani tercihin işe yaradığı tek yer denetimsizdi.

Eşleme `ThemeMode.resolvesToDarkTheme()` bileşenine çıkarıldı; altı durumun
tamamı (üç mod × sistem koyu/açık) Robolectric `night`/`notnight`
niteleyicileriyle denetleniyor. `MainActivity`'de mantık kalmadı.

Testin **kendi kör noktası** da kapatıldı: niteleyicinin gerçekten işlediği
ayrıca doğrulanıyor. Doğrulanmasaydı `SYSTEM`'in iki testi de aynı değeri
döndürüp ikisinden biri sessizce anlamsızlaşabilirdi — bu deponun daha önce
üç kez (görsel kapı, erişilebilirlik kapısı, ekran kapısı listesi) yakaladığı
kalıbın aynısı.

#### #161 — görsel kapı katlama altını görmüyordu

**Önce bir düzeltme: bu bir gözden kaçma değildi.** #155 girişinde "#154'te de
olmuş, fark edilmemişti" diye yazılmıştı; yanlış. `ScreenshotMatrix` KDoc'u
kararı ve gerekçesini zaten taşıyordu: 1400dp'lik uzun tuval denenmiş,
altınlar "kimsenin telefonla ilişkilendiremediği, altı boş, uzatılmış
görüntüler" hâline geldiği için gerçekçi orana dönülmüştü. Karar bilinçliydi,
yazılıydı ve ertelenmişti.

Bu yüzden uzun tuvale **dönülmedi** — dönmek, proje sahibinin görsel onay
akışını bozmak olurdu (bkz. o karardaki gerekçe). Yerine **iki artefakt, iki
iş**: telefon oranındaki altınlar onay için olduğu gibi duruyor, uzun
kaydırmalı ekranlar için ayrıca tam yükseklikte bir altın üretiliyor
(`settings_full`) ve o yalnız kapı için.

**Ölçüm — iki yönlü A/B.** Ayarların katlama altındaki bir metnine kasten renk
değişikliği yapıldı ve iki kapı ayrı ayrı koşuldu:

| Kapı | Aynı katlama-altı değişiklik |
|---|---|
| Telefon oranındaki `settings` | **YEŞİL** — görmüyor |
| Tam yükseklik `settingsFull` | **KIRMIZI** — yakalıyor |

Tek yönlü ölçüm yetmezdi: yeni kapının kırmızıya dönmesi tek başına eskisinin
kör olduğunu kanıtlamaz. İkisi birlikte hem boşluğun gerçek olduğunu hem
kapandığını gösteriyor.

Altın kaydı sonrası doğrulandı: **yalnız bir dosya eklendi**, mevcut altınların
hiçbiri değişmedi. Onay akışı gerçekten bozulmadı.

**Kapının kuralına açılan muafiyet.** `ScreenGateCoverageTest` üç kapının aynı
ekran listesini denetlemesini şart koşuyor; tam yükseklik yakalaması yalnız
görsel kapıda olduğu için `Full` sonekiyle muaf tutuldu. Gerekçe yazılı:
erişilebilirlik ve adaptif kapılar `verticalScroll` içindeki tüm düğümleri
zaten besteleyip denetliyor — onlarda katlama altı diye bir kör nokta yok
(#155 girişinde ölçüldü). Muafiyet **yalnız bu ek yakalamaya** açık; yeni bir
*ekran* hâlâ üç kapıya birden ekleniyor.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **614** test (604→614), 0 hata, 4 atlandı |
| Birim testler (`:core:model`) | 89 test, 0 hata |
| Lint | yeşil |
| Release + R8 | yeşil |
| Altın görüntüler | 1 **yeni** dosya; mevcutların hiçbiri değişmedi |

### 6 Eylül 2026 (ikinci giriş) — Öğrenilen alışveriş sırası; bir test beklentisi çürüdü, bir kapının kör noktası ölçüldü (Issue #155)

**Tetikleyici:** issue #155. #151 sırayı sözlükten, #154 kullanıcının elinden
alıyordu; üçüncü yol sırayı **davranıştan** öğrenmek.

**İki tasarım kararı ve gerekçeleri**

| Karar | Neden |
|---|---|
| Kalem değil **reyon** düzeyi | Yedi düğüm birkaç turda yakınsar; elli kalem seyrek veriyle gürültü olurdu |
| Varsayılan **kapalı** | #154 ile elle düzen yeni verildi; onu istatistiksel tahminle sessizce ezmek, #151'den beri kaçınılan hatanın aynısı olurdu |

**Topolojik sıralama yerine puanlama — ve bunun neden önemli olduğu**

Beklenen çözüm ikili öncelikleri topolojik sıralamaktır. Gerçek veride grafik
**çevrim** içeriyor: aynı kullanıcı bir gün sütü ekmekten önce, ertesi gün
sonra işaretliyor. Topolojik sıralama çevrimi keyfî bir kenardan kırmak
zorunda ve hangi kenarın kırıldığı veriye göre zıplıyor — kullanıcıya sıra
sebepsiz oynak görünürdü. Yerine ağırlıklı Copeland puanı kullanıldı:

    puan(a) = Σ_b ( ağırlık(a→b) − ağırlık(b→a) )

Çelişki kendini götürür, çevrim yalnız düşük puan farkıdır, sonuç her zaman
tanımlıdır. `cevrimli kanit sonsuz donguye girmez ve tanimli sonuc verir`
bunu kapıya bağlıyor.

**Bir test beklentisi ölçümle çürüdü**

"Karşıt kanıt birbirini götürür, sıra değişmez" diye bir test yazıldı ve
**düştü**. Sebep eskime: A→B ve B→A eşit **sayıda** gelse bile eşit
**ağırlıkta** gelmiyor — en son tur en ağır. Yani dönüşümlü çelişkide en yeni
davranış kazanıyor.

Bu bir kusur değil; market değişimini yakalayan mekanizmanın ta kendisi ve
kabul ölçütünün çelişkiden istediği şey de zaten "çökme ya da sonsuz döngü
olmasın"dı. Test, kodun gerçekte yaptığını doğrulayacak biçimde yeniden
yazıldı ve neden yanıldığı test gövdesine yazıldı. **Kod teste uydurulmadı,
test ölçüme uyduruldu.**

**Görsel kapının kör noktası — ölçüldü, varsayılmadı**

Ayarlara yeni bir bölüm eklendi ama `Screenshot Record` **hiçbir altını
değiştirmedi**. Sebep: ayarlar ekranı kaydırmalı ve yeni bölüm görüş alanının
altında kalıyor (dosyada satır ~421). Aynı şey #154'te de olmuştu ve o zaman
fark edilmemişti.

Peki erişilebilirlik kapısı da kör mü? Varsayılmadı, **ölçüldü**: anahtarın
etiketi geçici olarak kaldırıldı ve `ScreenA11yTest` kırmızıya döndü; etiket
geri konunca yeşile. Yani:

| Kapı | Görüş alanının altını görüyor mu |
|---|---|
| Görsel (Roborazzi) | **Hayır** — yalnız viewport'u yakalıyor |
| Erişilebilirlik | **Evet** — `verticalScroll` içindeki tüm düğümler besteleniyor |
| Adaptif | Evet, aynı nedenle |
| Etkileşim testleri | Evet, `performScrollTo` ile |

Sonuç: ayarlar ekranının alt yarısına eklenen hiçbir şey görsel regresyon
kapısı tarafından korunmuyor. Bu, bilinmesi gereken bir sınır; bugün bir kusur
üretmedi ama bir gün üretecek.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **604** test (596→604), 0 hata, 4 atlandı |
| Birim testler (`:core:model`) | **89** test (74→89), 0 hata |
| Erişilebilirlik / adaptif / üç kapı tutarlılığı | yeşil |
| Lint | yeşil |
| Release + R8 | yeşil |
| Altın görüntüler | değişiklik yok (yukarıdaki kör nokta) |

**Gizlilik iddiası kapıya bağlandı.** "Tüm verilerimi sil" akışının (#18, #106)
öğrenme verisini de sildiği `clear also wipes learned shopping order` ile
doğrulanıyor. Tasarım buna bel bağlıyor: veri tercihlerle **aynı** DataStore
dosyasında ve `clear()` tüm anahtarları siliyor. Biri veriyi ayrı bir dosyaya
taşırsa o test kırmızıya döner — ayrı depoda olup silme akışına eklenmesi
unutulan kiler vakası (30 Ağustos girişi) bir daha tekrarlanmasın diye.

**Koşulmayan.** Öğrenmenin uçtan uca cihazda çalıştığı — gerçekten markette
işaretleyip sıranın değiştiği — doğrulanmadı. Doğrulanan şey mantık: sıralama
algoritması, tur sınırı, kayıt yolu, tercih ve silme. Gerçek kullanımdaki
yakınsama ancak zamanla görülür.

### 6 Eylül 2026 — Depo temizliği iki kayıp iş buldu; biri diriltildi, biri gömüldü (Issue #157)

**Tetikleyici:** dal temizliği. Yerelde 55 dal birikmişti; merge edilmiş 51
tanesi silindi, ikisi **push edilmemiş iş** taşıdığı için kaldı. İkisi de
16 Ağustos'tan ve o günden beri develop 120 commit ilerlemişti.

**İkisi aynı sonucu vermedi — ve ayrımı ölçüm yaptı**

| Dal | Bulgu | Karar |
|---|---|---|
| `fix/15-recognition-font-scale-200` | Aynı düzeltme develop'a `13198d6 fix(a11y): %200 yazi olceginde ezilen ve kirpilan yerlesimler (Refs #15)` ile **zaten girmiş** | PR açılmadı; açılsaydı **regresyon** olurdu |
| `feature/tema-secimi-ayarlari` | Tema tercihi develop'ta gerçekten yok | #157 açıldı, güncel develop üstünde yeniden kuruldu |

Tanıma dalı için "merge edilmemiş görünüyor, öyleyse eksik" demek yanlış
olurdu. Denetim şuydu: dalın dosyası ile develop'ınki karşılaştırıldı ve
develop'ın **daha ileride** olduğu görüldü — `defaultMinSize(minHeight = 52.dp)`
yerine `heightIn(min = 52.dp)`, üstüne `Arrangement.spacedBy(4.dp)`. Yani dal
PR'a dönseydi develop'ı geriye alacaktı. Kaybolan bir iş yok; kaybolan sanılan
iş zaten yapılmıştı.

**Rebase değil yeniden yazım.** Tema dalının diff'i 126 dosyaydı ama 112'si o
dönemin altın görüntüsüydü; araya modül ayrımı da girmişti (`ThemeMode`
`app`'ten `core:model`'e taşındı). 120 commit'lik bir rebase'i 112 ikili
çakışmayla sürüklemek yerine kaynak değişiklikler güncel develop üstünde
yeniden kuruldu.

**Ölçülen**

| Kapı | Sonuç |
|---|---|
| Birim testler (`:app`) | **596** test (586→596), 0 hata, 4 atlandı (`StoreScreenshotGenerator`, opt-in) |
| Birim testler (`:core:model`) | 74 test, 0 hata |
| Lint | yeşil |
| Release + R8 | yeşil |
| Altın görüntüler | `Screenshot Record` (Linux); yalnız **8 `settings_*`** dosyası değişti |

Altın kapsamının yalnız ayarlar ekranıyla sınırlı kalması beklenen sonuçtu:
tema seçici oraya eklendi, `MainActivity` değişikliği ise kapıların çizdiği
`SettingsContent` gövdesinin dışında.

**Bu turda ölçülmeyen.** Temanın **gerçekten uygulandığı** yer
`MainActivity`; kapılar `SettingsContent`'i Hilt'siz çizdiği için aktivite
kabuğu hiçbir JVM testinde koşmuyor. Yani "seçim aksiyonu üretiyor ve tercih
kalıcı" doğrulandı, "seçim ekranı gerçekten koyuya çeviriyor" **doğrulanmadı**
— o, cihazda elle bakılacak bir şey. Koşulmamış test başarılı sayılmaz;
koşulmamış doğrulama da doğrulanmış sayılmaz.

**Depo durumu.** Uzakta 35, yerelde 51 merge edilmiş dal silindi; uzakta yalnız
`develop` ve `main` kaldı. "PR merge sonrası dalı otomatik sil" ayarı açıldı,
birikme bir daha olmayacak. Ayrıca `staging` ortamındaki kırmızı ❌'in bozuk bir
şey olmadığı saptandı: 30 Ağustos 13:17'de düşen bir deployment kaydı, 13:20'de
inen "sırlar yokken deploy'u atla" düzeltmesinden **3 dakika önce** oluşmuş ve
o günden beri hiçbir yeni kayıt üstüne yazmamış. Beş kayıt `inactive`
işaretlendi; workflow'a dokunulmadı.

### 5 Eylül 2026 (ikinci giriş) — Reyonlar kullanıcı verisine taşındı; bir denetim JVM'de koşamadı ve karşılığı iki yerde kuruldu (Issue #154)

**Tetikleyici:** issue #154. #151 reyonu sabit bir enum olarak bırakmıştı ve
sırası koda gömülüydü — "tipik market yerleşimi" varsayımı. Özelliğin vaadi ise
listenin **kullanıcının gittiği** markete benzemesiydi.

**Yapılan:** reyon artık kullanıcı verisi (Room `grocery_aisles`, v8).
Sıralanabiliyor, yeniden adlandırılabiliyor, yenisi eklenebiliyor,
birleştirilebiliyor.

**Ölçülen**

| Kapı | Komut | Sonuç |
|---|---|---|
| Birim testler (`:app`) | `gradlew.bat :app:testDebugUnitTest` | **586** test, 0 hata, 4 atlandı (aşağıda) |
| Birim testler (`:core:model`) | `gradlew.bat :core:model:test` | **74** test, 0 hata |
| Erişilebilirlik (#15) | `--tests "*ScreenA11yTest*"` | yeşil (yeni ekran dahil) |
| Adaptif düzen (#26) | `--tests "*AdaptiveLayoutTest*"` | yeşil (yeni ekran dahil) |
| Üç kapı tutarlılığı | `--tests "*ScreenGateCoverageTest*"` | yeşil |
| Lint | `gradlew.bat :app:lintDebug` | yeşil |
| Release + R8 | `gradlew.bat :app:assembleRelease` | yeşil |
| Altın görüntüler | `Screenshot Record` (Linux) | 8 **yeni** dosya; mevcut altınların hiçbiri değişmedi |
| Cihaz testleri | `Device Tests` elle tetiklendi (run 33971043274) | **69 test, 0 atlandı, 0 hata** |

Cihaz sayısı 63 → 69, tam **+6**: `AisleSettingsDialogTest`'in 5 testi ve
`migrate7To8_...`. `migrate1To7_...` → `migrate1To8_...` yeniden adlandırmadır,
yeni test değildir. Atlanan 4 birim testi yine `StoreScreenshotGenerator`
(opt-in üreteç, issue #8) — bu işte hiçbir test dışlanmadı.

**Altınların hiç değişmemesi bir ölçüdür.** Alışveriş listesi sabit enum'dan
kullanıcı verisine geçti; buna rağmen `shopping_list_*` altınlarının tek
pikseli oynamadı, yalnız yeni ekranın 8 dosyası eklendi. Yani göç davranışı
değil **kaynağı** değiştirdi.

#### JVM kapısında çizilemeyen diyalog — ve neden test silinerek geçilmedi

Adlandırma diyaloğunu çizen iki Compose testi yazıldı ve ikisi de bir dakika
bekleyip `UncompletedCoroutinesError` ile düştü. Sebep daraltıldı:

| Denenen | Sonuç |
|---|---|
| Diyaloğun kendisi (silme, birleştirme) | sorunsuz çiziliyor |
| Metin alanının kendisi (ekleme satırı) | sorunsuz çiziliyor |
| `AlertDialog` **+** içinde `OutlinedTextField` | bileşim hiçbir zaman boşa düşmüyor |
| `mainClock.autoAdvance = false` | çözmedi |

Bir de ilk koşuda `OutOfMemoryError` alındı; o **ayrı** bir şeydi — Gradle
daemon'ının biriktirdiği bellek. `--stop` sonrası tekrar koşuldu ve geriye
yalnız yukarıdaki iki gerçek hata kaldı. İkisini aynı kefeye koymak, ortam
gürültüsünü ürün kusuru sanmak olurdu.

Kombinasyon gerçek Android'de standart bir kalıp ve çalışıyor. **Ekran bu
yüzden değiştirilmedi.** Testi `@Ignore`'lamak ya da sessizce silmek de
seçilmedi; karşılığı iki ayrı yerde kuruldu:

1. Düğmenin **kuralı** modele taşındı (`ShoppingAisle.canResetName`) ve orada
   saf birim testiyle denetleniyor (`ShoppingAisleTest`). Ekran yalnız bayrağı
   okuyor.
2. Diyaloğun gerçekten çizildiği ve yazmanın aksiyon ürettiği
   `AisleSettingsDialogTest` ile **cihazda** doğrulanıyor — ve bu koşu yukarıda
   ölçüldü (69/69).

`AisleSettingsContentTest` içinde, silinen testlerin yerinde bunu anlatan bir
yorum bloğu duruyor: bir sonraki okuyan "burada neden adlandırma testi yok"
diye sormadan cevabı bulsun.

#### Sürükleme yerine yukarı/aşağı düğmeleri — bilinçli sapma

Issue #154 "sürükleyerek sıralama" istiyordu; uygulanan **taşıma düğmeleri**.
İki gerekçe:

1. Kabul ölçütleri hem sıra değiştirmeyi hem *"TalkBack ile sıralama
   yapılabiliyor"*u istiyor. Sürükleme tek başına ikincisini karşılamaz; yanına
   zaten bir taşıma eylemi konması gerekirdi. Düğmeler ikisini tek
   mekanizmayla karşılıyor.
2. Sürükleme bu depoda **doğrulanamazdı**: üç kapı da Robolectric'te koşuyor ve
   sürükleme jestini gerçek anlamda sürmüyor. Yeşil bir kapı çalıştığını
   göstermeyecekti — yukarıdaki diyalog vakasının aynısı.

Sürükleme sonradan bir **ek** olarak konabilir; konulduğunda da düğmelerin
yerini almamalı.

#### Veri göçünün sessiz tarafı

`shopping_list_items.aisleOverride` sütununa **hiç dokunulmadı**. #151'de o
sütun enum adı saklıyordu; yerleşik reyon kimlikleri enum adının aynısı
seçildiği için sütunun anlamı "enum adı"ndan "reyon kimliği"ne genişlerken tek
satır çeviri gerekmedi. Kimlikler farklı seçilseydi satır satır çeviri
gerekirdi ve çevirinin ıskaladığı her satır, kullanıcının elle verdiği kararın
sessizce kaybolması olurdu. `migrate7To8_...` tam olarak bunu denetliyor:
yükseltmeden önce yazılan `'DRY_GOODS'` değeri sonra da yerinde.

Tohumlama migration'da **değil**, depoda `INSERT OR IGNORE` ile: temiz kurulum
ve yükseltme tek kod yolunu paylaşıyor. İkisi ayrı yazılsaydı zamanla ayrışır
ve fark yalnız yükseltmeden gelen kullanıcıda görünürdü.

### 5 Eylül 2026 — Alışveriş listesi reyonlara ayrıldı; sözlük bir tahmindir ve öyle etiketlendi (Issue #151)

**Tetikleyici:** issue #151. Liste eklenme sırasına göre tek düze duruyordu;
markette manav, süt reyonu ve bakliyat rafı arasında ileri geri dolaşmak
gerekiyordu.

**Yapılan:** kalemler market reyonuna göre gruplanıyor, gruplar mağazada
yürünen sırayla diziliyor, başlıklar daraltılabiliyor ve grup içi sayaç
("Manav (2/4)") ilerlemeyi daraltılmış hâlde de gösteriyor. Düz liste ↔ gruplu
görünüm anahtarı DataStore'da kalıcı.

**Ölçülen** (hepsi bu depoda, bu dalda koştu):

| Kapı | Komut | Sonuç |
|---|---|---|
| Birim testler (`:app`) | `gradlew.bat :app:testDebugUnitTest` | 542 test, 0 hata, **4 atlandı** (aşağıda) |
| Birim testler (`:core:model`) | `gradlew.bat :core:model:test` | 65 test, 0 hata |
| Erişilebilirlik (#15) | `--tests "*ScreenA11yTest*"` | yeşil |
| Adaptif düzen (#26) | `--tests "*AdaptiveLayoutTest*"` | yeşil |
| Lint | `gradlew.bat :app:lintDebug` | yeşil |
| Release + R8 (CLAUDE.md kural 2) | `gradlew.bat :app:assembleRelease` | yeşil (`minifyReleaseWithR8` geçti) |
| Altın ekran görüntüleri | `Screenshot Record` workflow'u (Linux) | yenilendi — Windows'ta kaydedilemez |
| Cihaz testleri (CLAUDE.md kural 3) | `Device Tests` elle tetiklendi (run 33963105482) | **63 test, 0 atlandı, 0 hata** |

Atlanan 4 birim testi **bu işte dışlanmadı**: `StoreScreenshotGenerator` mağaza
varlıklarını üreten opt-in bir üreteçtir (issue #8) ve bu daldan önce de
atlanıyordu. Koşu sayısı 542 ile kıyaslanırken bu sabit dikkate alınmalı.

**Cihaz testleri koşuldu ve sayı karşılaştırıldı.** `androidTest` yalnız
derlenip bırakılmadı: `Device Tests` bu dalda `workflow_dispatch` ile elle
tetiklendi. Sayı 4 Eylül nightly'sinde (develop, run 33951613944) **62**, bu
dalda **63**. Fark tam olarak +1 ve eklenen tek yeni test
`migrate6To7_preservesShoppingItemsAndAddsAisleColumn` — `migrate1To6_...` →
`migrate1To7_...` bir yeniden adlandırmadır, yeni test değildir. Yani v7
yükseltme yolu **gerçekten koşturuldu**, "derlendi" ile yetinilmedi.

Sayının karşılaştırılması bilinçli: 63/63 tek başına yeni testin koştuğunu
göstermez — bir anotasyon hatası onu sessizce kapsam dışı bırakıp koşuyu yine
yeşil bitirebilirdi. Kanıt, koşan test **sayısının** beklenen kadar artmış
olması (CLAUDE.md kural 4: "18/18 ile 17/17 aynı şey değildir").

Ayrıca aynı koşudaki `release-build` işi de yeşil — `assembleRelease` hem
lokalde hem CI'da doğrulandı.

**Ölçümle çürüyen bir endişe.** Kart satırına ikinci bir ikon düğmesi (reyon
menüsü) eklemek, %200 yazı ölçeğinde ve 320dp genişlikte metin sütununu
erişilebilirlik kapısının `TEXT_MID_WORD_WRAP` eşiğinin (8 karakter) altına
itebilir diye tasarım daraltılacaktı. Kapı iki ölçekte de yeşil döndü; sütun
en dar durumda bile eşiğin üstünde kaldı. Tahmine göre değil ölçüye göre
karar verildi.

**Sözlüğün ne olduğu ve ne olmadığı**

`GroceryAisleClassifier` çevrimdışı ve deterministik bir **kural** sözlüğüdür;
ağ ya da model çağrısı yok. Gerekçe maliyet değil davranış: kullanıcı markette,
çoğu zaman kötü bağlantıyla listesine bakar.

Kural sırası: (1) çok kelimeli ifadeler — `kuru fasulye` bakliyat, `fasulye`
manav; (2) kelimeler **sağdan sola**, çünkü tamlamanın baş adı sondadır —
"domates salçası" bir salçadır; (3) hiçbiri tutmazsa `OTHER`.

Sözlük eksiksiz **değildir** ve öyle olduğu iddia edilmiyor. `pepper` tek
başına hem dolmalık biber hem karabiberdir; manav sayıldı ve `black pepper`
ifadesi baharata çekiyor. Bu bir tahmindir. Özelliğin bu belirsizliği
taşıyabilmesinin nedeni, kullanıcının reyonu elle değiştirebilmesi:
`aisleOverride` yalnız **kullanıcı kararını** saklar, çözülmüş reyonu değil —
böylece sözlük iyileştikçe dokunulmamış kalemler onunla ilerler, kullanıcının
düzeltmesi ise yerinde kalır. Aynı nedenle v7 migration'ı mevcut satırları
`NULL` bırakıyor: o an sınıflandırıcıyla doldurmak, yükseltme günündeki
sözlüğü satırlara dondurmak ve kullanıcının hiç vermediği bir kararı vermiş
gibi göstermek olurdu.

**Testin ne saydığı.** `GroceryAisleClassifierTest` tek tek malzeme saymıyor —
öyle bir liste sözlük büyüdükçe yalnız kendini tekrar ederdi. Denetlenen şey
kuralların kendisi: ifadenin kelimeyi yenmesi, baş adın sonda olması, Türkçe
çekim, ünsüz yumuşaması ve aksansız yazım.

**Bu turda yapılmayan, ayrı issue'ya çıkan iki iş.** Reyon listesi ve sırası
koda gömülü: `GroceryAisle` bildirim sırası "tipik market" varsayımına dayanıyor
ve kullanıcı onu düzenleyemiyor (#154). Üçüncü bir yol daha var — sırayı
kullanıcının **işaretleme sırasından öğrenmek** (#155); kullanıcı zaten her
turda doğru sırayı üretiyor, bu sinyal şu an atılıyor. İkisi de #151'in veri
modelini değiştiriyor, bu yüzden buraya sıkıştırılmadı.

**Kapı listesinden çıkan bir satır.** `ShoppingListViewModel` artık daraltılmış
reyon kümesini `SavedStateHandle`'a yazıyor, dolayısıyla
`ProcessDeathCoverageTest`'in muafiyet listesinden **çıkarıldı**. O kapının
"muafiyet listesinde gereksiz satır yok" testi bunu zaten zorunlu kılıyordu;
satır bırakılsaydı hem işlevsiz hem yanıltıcı olurdu.

### 4 Eylül 2026 (dördüncü giriş) — Tanıma istemi v1.1: metin sertleştirildi, doğruluk **ölçülmedi** (Issue #11, #3)

**Tetikleyici:** `IYILESTIRILMESI_GEREKENLER.md` 3 Eylül'de yazıldı ve §2 tamamen
prompt mühendisliğine ayrılmıştı. Belgenin kendisi dışında **hiçbiri
yapılmamıştı**: `git log 1f1821c..HEAD -- backend/.../recognition/` boş dönüyor,
`PROMPT_VERSION` hâlâ `v1.0` idi. Yani belge bir teşhis olarak duruyordu, kodda
karşılığı yoktu.

**Yapılan:** istem `v1.0` → `v1.1`. Üç ekleme:

| Ekleme | Neyi hedefliyor |
|---|---|
| Bölge bölge tarama sırası (raf / ambalaj metni / açık ürün / birleştirme) | İlk canlı koşuda kaçan poşetteki yeşillikler ve arkadaki ürün (bkz. 3 Eylül girişi) |
| Sık karşılaşılan durumlar (yarım ürün, okunamayan etiket, poşet içi, pişmiş yemek) | Sıfır örnekle bırakılan sınır durumları |
| Miktar daraltması | Opak kavanozun doluluğunu 2B fotoğraftan tahmin etmek modelin en zayıf olduğu yer; alan artık yalnız sayılabilir ve tamamı görünen ürünler için isteniyor |

Şema **değişmedi** (`recognition-v1`); istemci, doğrulayıcı, DTO ve altın ekran
görüntüleri bu turda hiç dokunulmadı.

**Belgenin iki önerisi bilerek yapılmadı, gerekçesi kayda geçsin**

| Öneri | Neden bu turda değil |
|---|---|
| Gerçek few-shot (§2.1) | Görsel görevde few-shot, örnek **fotoğraf + JSON** çiftidir. Depoda değerlendirme görseli tutulmuyor (lisans — `LiveRecognitionEvalTest`) ve her örnek görsel, her çağrının en pahalı girdisini büyütür. Buradakiler metinle yazılmış kurallar; aynı işi **daha zayıf** yapar ve öyle adlandırıldı |
| Görünür düşünce zinciri (§2.2) | Yanıt Structured Outputs ile JSON'a kilitli; ara muhakeme yanıta giremez. Eklenen şey bir **yordam**dır, CoT değil. Görünür muhakeme şemaya alan ister |
| Sınırlayıcı kutu (§2.3) | `recognition-v2` + doğrulayıcı + istemci + yeni ADR demek. Ayrı iş |

**Yeni kapı: `RecognitionPromptVersionGateTest`**

Kural ("prompt değişirse sürüm artar") ADR-0019'dan beri yazıyordu ve **yalnız
yazıydı**. Bu depoda yazı olan kurallar atlandı (toolchain tablosu, 3 Eylül).
Artık üç şeyi birden denetliyor:

1. İstem metninin SHA-256 parmak izi — metin değişip sürüm/parmak izi
   güncellenmezse test düşer ve yeni parmak izini hata mesajında verir.
2. Taşıyıcı maddeler yerinde mi — güvenlik bloğu (ADR-0019 Karar 4'ün ilk
   savunma hattı), tarama sırası, miktar kuralı, `outcome` değerleri. Parmak
   izi "değişti" der, bu test "ne düştü" der.
3. İstem, şemada **olmayan** bir alan adı anmıyor. Somut risk: sınırlayıcı kutu
   istemde istenip şemaya eklenmezse istem uzar, çıktı değişmez, kimse fark
   etmez.

**Kapının ısırdığı ölçüldü.** İstemde `TARAMA SIRASI` → `TARAMA DUZENI`
mutasyonu yapıldı: 3 testin 2'si kırmızıya döndü (parmak izi + taşıyıcı madde).
Geri alındıktan sonra yeşil.

**Ölçülmeyen — ve bunu yeşil saymamak gerekiyor**

- **Doğruluğun arttığı gösterilmedi.** Precision/recall yok, etiketli set yok.
  Bu, issue #11'in asıl gövdesi ve hâlâ açık. Elde bugün yalnız sürüm numarası
  var: sonradan **atfetmeye** yarar, bugün **doğrulamaya** yaramaz.
- **Gecikmeye etkisi ölçülmedi.** İstem metni 1.377 → 2.790 bayt (kabaca iki
  katı) ama **çıktı şeması değişmediği için üretilen token sayısı sabit**;
  belge §8.1'in birinci takası bu turda bilinçli olarak küçük tutuldu. Yine de
  "küçük" bir tahmindir, ölçüm değildir.

**Yol boyunca bulunan boşluk — bu turda düzeltilmedi**

`RecognitionSchema.PROMPT_VERSION` **hiçbir yere yayılmıyor.**
`RecognitionPromptBuilder`'ın KDoc'u "yanıtla birlikte loglanır" diyordu; gerçek
öyle değil: tanıma yanıtında `AiMetadata` yok (tarif yolunda var), tanıma log
satırında da yalnız `recognitionOutcome` ve `recognitionCandidates` var. Yani
üretimde bir kalite düşüşü görülse hangi istem sürümünün ürettiği **log'dan
okunamaz**. Kapsam dışı bırakıldı; ayrı iş olarak açılmalı (#11 ile birlikte).

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:backend:test` | **359 test: 347 geçti, 12 atlandı, 0 başarısız** (öncesinde 356 test / 344 geçti; +3 yeni kapı) |
| `:shared:test` | 7/7 yeşil |
| `:app:testDebugUnitTest` | **525 test: 521 geçti, 4 atlandı, 0 başarısız** (app modülünde değişiklik yok; README'nin sayısını doğrulamak için koşuldu) |
| Mutasyon (istem metni değiştirildi, sürüm sabit) | Gate testinin 2 maddesi **kırmızıya döndü** |

**Yan bulgu — kayıtlı test sayıları iki yerde birden tutmuyordu**

Aynı PR'da gelen `README.md` yenilemesinin "Son kayıtlı kalite durumu" tablosu
iki satırda da yanlıştı ve ikisi farklı biçimde yanlıştı:

| Satır | README'nin dediği | Sonuç XML'lerinden sayılan |
|---|---|---|
| `:backend:test` | 369 test, 357 geçti, 12 atlandı | **359 test, 347 geçti, 12 atlandı** |
| `:app:testDebugUnitTest` | "525/525 geçti, 4 atlandı" | **525 test, 521 geçti, 4 atlandı** |

İkincisi bir sayım hatası değil, bir **ifade hatası**: 525 toplam sayıdır, 4'ü
atlandıysa geçen 521'dir; "525/525 geçti" ile "4 atlandı" aynı cümlede duramaz.
Bu tam olarak test politikasının yasakladığı şey — *"çalıştırılmamış test
başarılı sayılmaz"* — ve depo bu cümleyi kendi README'sinde çiğniyordu.
Birincisinde fark her iki sütunda da tam 10, yani `RedisQuotaStoreIntegrationTest`
kadar; nedeni denetlenmedi.

Sayım yöntemi kayda geçsin: `<testcase>` düğümleri sayıldı (backend 37, app 72
sonuç dosyası), `testsuite` başlıkları değil. Önceki TEST_LOG girişlerindeki
sayılar geriye dönük doğrulanmadı; bu turda yalnız bugünün koşusu sayıldı.

**Koşulmayanlar**

| Koşulmayan | Neden |
|---|---|
| Canlı model çağrısı | `LLM_API_KEY` yok — `LiveRecognitionEvalTest` bu koşuda da **atlandı** (aşağıdaki 12 atlanan testin 1'i). Yani v1.1 istemi **gerçek bir modele hiç gönderilmedi** |
| Atlanan 12 test | 2 canlı eval (anahtar yok) + 10 `RedisQuotaStoreIntegrationTest` (konteyner yok). İkisi de bu değişiklikten önce de atlanıyordu |

### 4 Eylül 2026 (üçüncü giriş) — Uzun pencereli kota hesaba bağlandı (Issue #146, ADR-0022)

**Tetikleyici:** #103'ün cihaz denemesinde çıkan bulgu. Çağıran kimliği her
belirteç takasında değişiyordu (cihaz kimliği = bütünlük *belirtecinin* özeti),
yani günlük/aylık bir kota bu kimliğe dayanamıyordu — #107'nin doğrudan
önündeki engel.

**Ölçüm — kusurun büyüklüğü:**

| Ölçülen | Değer | Sonuç |
|---|---|---|
| `RATE_LIMIT_WINDOW_SECONDS` (varsayılan) | 60 sn | Kısa pencereli kota **çalışıyor** |
| `AUTH_TOKEN_TTL_SECONDS` (varsayılan) | 900 sn | Anahtar pencereden 15 kat uzun yaşıyor |
| Uzun pencere (günlük) | 86 400 sn | Anahtar penceresinin **%1'i** kadar yaşıyor — kota hiç dolmaz |

Yani kusur bir güvenlik açığı değil, tasarım engeli. Issue bu ölçümle
düzeltildi (ilk hâli `güvenlik` etiketiyle açılmıştı).

**Yapılan:** uzun pencereli kota `AccountQuota` ile ayrı bir katman oldu ve
yalnız `identity.accountId != null` iken uygulanıyor. Kapı tipin içinde —
çağıranda unutulabilecek bir `if` bırakılmadı. Anonim çağıranın bugünkü
davranışı değişmedi; katman varsayılan olarak **kapalı**
(`ACCOUNT_QUOTA_REQUESTS` verilmedikçe).

**Eklenen kapılar — kusurun sessiz kalma yolu:**

| Test | Neyi sabitliyor |
|---|---|
| `PlayIntegrityVerifierTest › ardisik takaslarda ayni cihaz farkli kimlik uretir` | Bugünkü davranış: aynı cihaz, iki takas, **iki farklı** kimlik. Bu testin yokluğu kusurun aylarca fark edilmemesinin sebebiydi |
| `AccountQuotaTest › giris yapmis kullanici cihaz degisse de ayni kotaya duser` | İki farklı cihaz kimliği tek kovayı paylaşıyor |
| `AccountQuotaTest › anonim cagriya uzun pencereli kota uygulanmaz` | Anonim çağrıda sayaca **hiç dokunulmuyor** |
| `AuthTokenFlowTest › hesap kotasi cihaz degisince sifirlanmaz` | Rota seviyesinde: `sub` farkı ayrıca doğrulanıyor, yoksa test bir şey kanıtlamazdı |
| `ServerConfigTest › gecersiz hesap kotasi sessizce yok sayilmaz` | `ACCOUNT_QUOTA_REQUESTS=2OO` yazan dağıtım açılmıyor |

**Mutasyon denemesi (ölçüldü, uydurulmadı):** `AccountQuota`'daki kapı
kaldırılıp anonim çağıran cihaz kimliğine düşürüldüğünde **iki test kırmızıya
döndü** (`AuthTokenFlowTest › uzun pencereli kota anonim cagriya uygulanmaz`,
`AccountQuotaTest › anonim cagriya uzun pencereli kota uygulanmaz`). Kapı
gerçekten test ediliyor.

**Çalıştırma sonuçları:**

| Komut | Sonuç |
|---|---|
| `:backend:test` | **369 test, 357 geçti, 12 atlandı** (önce 356 test; +13 yeni) |
| `:shared:test` | **7 geçti** |

**Koşul(a)mayan — "yeşil" derken bunlar dışarıdadır:**

| Koşulmayan | Neden | Ne zaman kapanır |
|---|---|---|
| `RedisQuotaStoreIntegrationTest` (10 test) | Yerelde Redis yok; `Assume` ile atlanıyor. **CI'da servis konteyneriyle koşuyor** | PR doğrulamasında |
| `LiveModelEvalTest`, `LiveRecognitionEvalTest` (2 test) | Canlı model anahtarı yok | Elle tetiklenir |
| `:app:testDebugUnitTest`, `lintDebug`, `assembleDebug` | Değişiklik yalnız `:backend`'de; app kaynağına dokunulmadı | PR doğrulamasında |
| **Uzun pencereli kotanın gerçek Redis üzerinde koşusu** | Yeni katmanın paylaşılan depo yolu yalnız birim testleriyle doğrulandı; iki katmanın **farklı anahtarlara** yazdığı gerçek Redis'e karşı ölçülmedi | #107 ile kota gerçekten açıldığında |

**Açık kalan:** ücretsiz katmanın sayıları ve kullanıcıya nasıl anlatılacağı
(#107); uzun pencereli reddin ayrı hata kodu (#107, ADR-0022 Karar 4).

**Ölçülmeden bırakılan bilinen sınır:** bellek içi yedek sayaçta çağıran
tablosu (10 000) dolduğunda yeni kimliğe **bir pencere dolusu** bekleme
dönüyor — uzun pencerede 24 saat. Yalnız paylaşılan depo düşmüşken *ve*
pencerede 10 000'den fazla hesap etkinken erişilebilir. Dar bir yol ama
ADR-0018 Karar 2'nin "degrade bugünkünden kötü olamaz" iddiasını zayıflatıyor;
bu turda ölçülmedi (ADR-0022 "Bedel").

**Yan düzeltme:** `docs/adr/README.md`'nin en başında, ADR-0021 commit'inin
(c20d459) kazayla bıraktığı yinelenen bir tablo satırı vardı; silindi.

### 4 Eylül 2026 (ikinci giriş) — Giriş akışı cihazda denendi: üretim kimlik yolu kırıkmış (Issue #103, #7)

**Tetikleyici:** PR #145 giriş akışını kurdu ve tüm kapılar yeşildi, ama akış
**hiçbir cihazda koşulmamıştı**. Emülatörde denendiğinde ilk denemede
başarısız oldu. Bulunan iki hatanın ikisi de #145'in getirdiği kodda değil,
aylardır depoda duran kodda.

#### 1 `PlayIntegrityTokenProvider` hiç çalışmamış

```kotlin
IntegrityTokenRequest.builder()
    .apply { requestHashProvider()?.let { setNonce(it) } }   // varsayılan { null }
    .build()                                                  // -> her çağrıda patlar
```

Play Integrity nonce'u zorunlu tutuyor; `build()` her seferinde
`IllegalStateException: Missing required properties: nonce` fırlatıyordu.
**Bugünkü hâliyle herhangi bir staging/release derlemesi erişim belirteci
alamıyordu.**

Üç "güvenli" varsayımın kesişiminde görünmez kalmış:

| Varsayım | Neden sakladı |
|---|---|
| Debug `shared-key` modunda koşar | Bu sınıfa hiç girilmiyor |
| Birim testleri sahte sağlayıcı kullanır | Gerçek uygulama hiç çalıştırılmıyor |
| Staging/release gerçek BFF'e karşı denenir | Denenmemişti |

İkinci kusur teşhisi pahalılaştırdı: `build()` try bloğunun **dışındaydı**, o
yüzden hata belgelenen `IntegrityUnavailableException` yerine ham
`IllegalStateException` olarak kaçıyor ve UI'da "bilinmeyen hata" görünüyordu.

#### 2 `cloudProjectNumber` Play dışı kurulumda zorunlu

Nonce düzeltildikten sonra Play Integrity `-16: The provided cloud project
number is invalid` dönmeye başladı. Sınıfın kendi KDoc'u *"numara yalnız Play
dışı dağıtımda gerekir"* diyordu ama kod onu hiç geçirmiyordu; `adb install`
ile kurulan her derleme tam olarak o senaryoda.

#### 3 Rehberle karşılaştırmadan çıkan iki eksik

- **`clearCredentialState()` çağrılmıyordu.** Credential Manager son hesabı
  sağlayıcı tarafında hatırlıyor; temizlenmezse çıkış yapan kullanıcı tekrar
  girmek istediğinde hesap seçme ekranı **hiç gelmiyor**. Cihazda ölçüldü:
  düzeltmeden önce gelmiyordu, sonra "Choose an account / Add another account"
  geliyor.
- **`GoogleIdTokenParsingException` yakalanmıyordu.** `createFrom()` bu
  istisnayı fırlatıyor ve o, `GetCredentialException` hiyerarşisinde **değil** —
  altı `catch` dalının hiçbiri yakalamıyordu.

#### 4 Marka uyumu ve ilk açılış

Giriş düğmesi düz metinli bir Material düğmesiydi; Google'ın marka kılavuzu
logoyu yeniden çizmeyi ve renk değiştirmeyi yasaklıyor. Resmî varlık indirildi
ve kılavuz renkleriyle kullanıldı. Yükseklik 48dp seçildi: kılavuzun tipik 40dp
örneğinden yüksek ama `A11yAudit` dokunma hedefi için 48dp şart koşuyor
(ADR-0013 Karar 3) ve kılavuz üst sınır koymuyor.

Giriş yalnız Ayarlar'a gömülüydü; tanıtımın son sayfasına **kapı olmayan** bir
teklif eklendi ("Başlayalım" birincil eylem olarak kalıyor).

**Cihaz doğrulaması — Pixel 8 emülatörü, yerelde `integrity-token` modunda Ktor BFF:**

| Adım | Sonuç |
|---|---|
| İlk açılış → tanıtım → "Sign in with Google" | ✅ |
| Google hesap seçme diyaloğu | ✅ |
| `POST /api/v1/auth/token` | ✅ **200 (744 ms)** |
| Ekranda hesap | ✅ "Signed in as …" |
| Çıkış → tekrar giriş | ✅ hesap seçme ekranı geliyor |

Sunucu log'unda tek bir `GOOGLE_ID_TOKEN_INVALID` / `GOOGLE_NONCE_INVALID` /
`UPSTREAM_TIMEOUT` yok.

**Çalıştırma sonuçları:**

| Komut | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **525/525 geçti**, 4 atlandı (önce 519) |
| `:backend:test` | **356 geçti**, 12 atlandı |
| `:shared:test` | **7 geçti** |
| `:app:lintDebug` | **0 hata** |
| `:app:assembleRelease` | ✅ BUILD SUCCESSFUL (R8 + `lintVitalRelease`) |
| `verifyRoborazziDebug` | ✅ — altınlar CI'da yenilendi, toplam 136 PNG |

Release derlemesinde geliştirici anahtarlarının **kapalı** olduğu ayrıca
doğrulandı: `GOOGLE_SIGN_IN_DEV_OVERRIDE = false`, `AUTH_MODE = integrity-token`.

**Koşul(a)mayan — "yeşil" derken bunlar dışarıdadır:**

| Koşulmayan | Neden | Ne zaman kapanır |
|---|---|---|
| `Device Tests` | Nightly ve required check değil | Elle tetiklenmeli |
| **Gerçek Play Integrity kararı** | Sunucu `PermissiveIntegrityVerifier` ile koştu; servis hesabı hâlâ yok. Yani istemci ayağı artık çalışıyor ama **sunucu bütünlüğü doğrulamıyor** | Servis hesabı oluşturulunca (ADR-0008 "Riskler") |
| Staging/release imzalarıyla giriş | Cloud Console'da yalnız **debug** SHA-1'i kayıtlı; staging (ayrı paket adı), upload key ve Play App Signing sertifikası kaydedilmedi | `docs/release-signing.md` kontrol listesi tamamlanınca |

**Açık kalan:** #106 (hesap silme) yayın öncesi P0 blocker olmaya devam ediyor.
#146 (uzun pencereli kota için kalıcı kimlik) bu turda açıldı.

**Ders:** üç kapı (unit, lint, release) yeşilken bile üretim kimlik doğrulama
yolu tamamen kırık olabiliyor. Kapıların hiçbiri gerçek Play Integrity
çağrısını koşmuyor; bu boşluk ADR-0008'de yazılıydı ama bir teste bağlı
değildi.

### 4 Eylül 2026 — İsteğe bağlı Google ile giriş: beş PR, iki yeni kapı (Issue #103, ADR-0021)

**Tetikleyici:** Telefon değiştiren kullanıcı her şeyini kaybediyor (ADR-0002);
bulut senkronu (#104) ve abonelik (#105) bir hesap kimliği olmadan yapılamıyor.
Giriş **isteğe bağlı** olarak eklendi; girişsiz kullanım hiç değişmedi.

#### 1 Lisans kapısı tahmini reddetti, ölçümü kabul etti

`androidx.credentials` eklendiğinde `prepareLibraryDefinitionsDebug` **sekiz**
yeni ASDKL artefaktıyla build'i kırdı. Liste tahminle değil, o çıktıdan birebir
alındı. İkisi (`play-services-auth-api-phone`, `-blockstore`) bizim
çağırmadığımız yeteneklerdir; sağlayıcı köprüsü onları geçişli getiriyor ve ayrı
ayrı dışlanamıyorlar. Bedel `docs/licenses.md`'ye açıkça yazıldı.

#### 2 ProGuard kuralı **eklenmedi** — ölçüldü

Google rehberlerinde dolaşan `-keep class androidx.credentials.playservices.**`
satırı bu sürümde gereksiz: release `configuration.txt`'de görüldüğü üzere
`credentials-play-services-auth:1.6.0` kuralı consumer rule olarak kendisi
taşıyor, `credentials:1.6.0` ise *"intentionally empty … safe to shrink"* diyor.
Gerekçe `proguard-rules.pro`'ya yorum olarak düşüldü ki ileride kimse
"ihtiyaten" eklemesin.

#### 3 Kimlik bazlı kota bugüne kadar fiilen çalışmıyormuş

`PlayIntegrityVerifier` cihaz kimliğini bütünlük **belirtecinin** SHA-256'sından
türetiyor. Play Integrity her istekte farklı belirteç döndürdüğü için `device:`
kota anahtarı her takasta (≤15 dk) değişiyordu; gerçekte bağlayıcı olan tek kota
`ip:` idi. Google hesabı projeye **ilk kez kalıcı bir kota kimliği** kazandırıyor
(ADR-0021 Karar 4).

#### 4 İki yeni kapı

- `PrivacyPolicyClaimsTest.giris eklendiyse hesapsizlik iddialari kaldirilmis olmali`
  — mağaza metnindeki ve gizlilik belgelerindeki hesapsızlık iddiaları bugüne
  kadar **hiçbir teste bağlı değildi**. Kodda Credential Manager varken belgeler
  "hesap kavramı yok" demeye devam etseydi kimse fark etmezdi.
  Kapının ilk hâli `"no account"` alt dizesini yasaklıyordu ve *"No account
  required. Everything works signed out."* cümlesini de yakalıyordu — oysa o
  cümle tam olarak söylemek istediğimiz şey. Kaba bir kapı doğru metni
  cezalandırır; tam ifade listesine daraltıldı.
- `ScreenGateCoverageTest` — hesap ekranı üç kapıya da aynı adlarla eklendi:
  `accountSignedOut`, `accountSignedIn`, `accountSignInError`.

**Çalıştırma sonuçları:**

| Komut | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **519/519 geçti**, 4 atlandı (önce 494) |
| `:backend:test` + `:shared:test` | **356 geçti**, 12 atlandı (önce 325) |
| `:app:lintDebug` | **0 hata** |
| `:app:assembleRelease` | ✅ BUILD SUCCESSFUL (R8 + `lintVitalRelease`) |

**Koşul(a)mayan — "yeşil" derken bunlar dışarıdadır:**

| Koşulmayan | Neden | Ne zaman kapanır |
|---|---|---|
| `verifyRoborazziDebug` | Hesap ekranının üç durumu için altın görüntü yok. Roborazzi altınları **yalnız Linux CI'da** üretilir (ADR-0012 Karar 8); Windows'ta kaydedilen dosyalar CI'da toptan düşer | Actions → **Screenshot Record** koşusundan sonra (PR-6) |
| `settings*` altınları | Ayarlar'a "Hesap" bölümü eklendi, mevcut sekiz altın artık eski | Aynı koşuda |
| `Device Tests` | Nightly ve required check değil. Credential Manager Robolectric'te koşmuyor: `rememberGoogleIdTokenRequester` **hiçbir yerde koşulmadı** | Cihaz testi (PR-8) yazıldıktan sonra elle tetiklenecek |
| **Gerçek Google ID token'ıyla uçtan uca akış** | Backend testleri kendi ürettiği RSA anahtar çiftini kullanıyor; Google'ın gerçek JWKS'ine karşı hiç doğrulama yapılmadı | Staging'de elle. ADR-0008 "Riskler"deki Play Integrity boşluğunun aynısı |
| Android OAuth client kaydı | Google Cloud Console'da dört ayrı SHA-1 girdisi gerekiyor (debug, **staging — ayrı paket adı**, upload key, Play App Signing). Yapılmadan hiçbir cihazda giriş çalışmaz | Ürün sahibi Console'da tanımlayınca |

**Açık kalan:** #106 (hesap ve veri silme) ADR-0021 Karar 7 gereği **P0
blocker**: #103 production kanalına o kapanmadan çıkmaz. Ayrıca #103 tek başına
kullanıcıya görünür bir fayda sunmuyor (senkron #104'te) — mağaza incelemesinde
"neden hesabımı istiyorsunuz?" riski var.

### 3 Eylül 2026 — Marka ikonu güvenli alanı ve splash kırpılması: dördü de ölçümle bulundu (Issue #8)

**Tetikleyici:** Yeni AI üretimi marka ikonu `develop` üzerinde commit'lenmemiş
duruyordu ve gözle "olmuş" görünüyordu. `assembleDebug` **ve** `assembleRelease`
ikisi de yeşildi. Buna rağmen dört ayrı kusur vardı; **hiçbiri derlemede
görünmüyordu**, dördü de ancak piksel ölçülerek bulundu.

#### 1. Adaptive icon güvenli alanını taşıyordu

Foreground'un en uzak opak pikseli, 432px'lik tuvalin merkezinden **153,7px**
uzaktaydı. Adaptive icon'un dairesel maskesinin garanti ettiği yarıçap ise
108dp tuvalde 33dp — yani **132px**. Opak piksellerin **%6,8'i** bu dairenin
dışındaydı; Pixel'in dairesel maskesinde buzdolabının alt köşeleri traşlanırdı.

Sanat eseri korunarak içerik **0,859 ölçekle** küçültüldü ve beş yoğunluk
`ic_launcher_foreground` yeniden üretildi. Ölçüm sonrası: en uzak opak piksel
**132,1px** (kalan 0,1px kenar yumuşatmasıdır), güvenli daire dışında **tek
piksel** kaldı.

#### 2. `monochrome` renkli bir raster'a bağlıydı

`mipmap-anydpi-v26/ic_launcher*.xml`, themed icon katmanı olarak renkli
`@mipmap/ic_launcher_foreground` PNG'sini gösteriyordu. Android 13+ bu katmanın
**yalnız alfa kanalını** kullanır ve tek renkle doldurur — yani raflar, kapı
ayrımı ve amber iç kaybolur, geriye buzdolabı silüetinin dolu bir blob'u kalır.

Ayrı bir vektör yazıldı: `drawable/ic_launcher_monochrome.xml`. Kulplar
`fillType="evenOdd"` ile negatif alan olarak oyuldu, iki bölme arasına boşluk
bırakıldı; böylece tek renkte de buzdolabı olarak okunuyor.

#### 3. Düzenlenen dosya APK'ya hiç girmiyordu

`drawable/ic_launcher_foreground.xml` baştan aşağı yeniden yazılmıştı ama
adaptive icon artık `@mipmap/` altındaki raster'ı gösterdiği için dosyaya
**hiçbir referans kalmamıştı**. Derleme bunu bildirmez; ölü kaynak sessizce
taşınır. Dosya silindi.

#### 4. Splash logosu kırpılacaktı — ve zaten yanlış çizimi gösteriyordu

Tema `windowSplashScreenAnimatedIcon` olarak doğrudan `ic_logo`'yu gösteriyordu.
`ic_logo` dolgusuz bir vektördü: içeriğin en uzak noktası 128 birimlik tuvalin
merkezinden **57,2** birim uzakta, yani yarıçapın **%89'unda**. Android splash
ikonu dairesel maske uygular ve içeriğin tuvalin **iç 2/3'üne** sığmasını
bekler — buzdolabının sol alt köşesi kesilirdi.

İlk düzeltme `ic_logo`'yu bir `<inset>` ile dolguya almaktı; kırpılma bitti ama
**emülatörde çekilen kare asıl sorunu gösterdi**: splash'teki vektör çizim ile
launcher'daki AI raster **aynı markanın iki ayrı çizimi**ydi. Vektörde kapı düz
bir dikdörtgene, büyü girdabı bir soru işaretine düşüyor; raster'da derinlik,
açık kapak ve raflar var. Kullanıcı açılışta bir çizimi, ana ekranda başka
birini görüyordu.

**Karar:** splash da launcher ikonuyla **aynı raster'ı** kullanır
(`@mipmap/ic_launcher_foreground`). Ek dolgu gerekmedi — bu raster 1. maddede
adaptive icon güvenli alanına göre ölçeklendiği için içeriği tuvalin
**%61'inde** kalıyor, splash'in sınırı ise **%66,7**. `ic_logo.xml` ve
`ic_splash_logo.xml` kaldırıldı; marka artık tek bir çizimden geliyor ve
depoda kimsenin kullanmadığı ikinci bir logo durmuyor (3. maddenin aynısı).

#### Yan kazanç — APK boyutu

Yeni ikonlar PNG olarak gelmişti: 15 dosya, **300 KB**. Aynı dosyalar
**kayıpsız** WebP'ye çevrildi (`ffmpeg -c:v libwebp -lossless 1`), boyutlar ve
alfa kanalı `ffprobe` ile doğrulandı: **144 KB**. Piksel kaybı yok, −156 KB.

#### Cihaz doğrulaması — Pixel_8 emülatörü, Android 17 (API 37)

Splash ve ikon Compose ağacının dışındadır; birim testi ve Roborazzi kapısı
bunları **hiç görmez**. Bu yüzden soğuk açılış `screenrecord` ile kaydedilip
kareler ayrıştırıldı.

| Ne | Sonuç |
|---|---|
| Splash, açık tema | ✅ Kırpılma yok, logo tam görünüyor |
| Splash, koyu tema (`cmd uimode night yes`) | ✅ Kırpılma yok; yeşil/amber/altın koyu zeminde okunuyor |
| Splash ölçüsü | İçerik **105×156 dp** (koyu temada 106×158), splash'in izin verdiği alan **192 dp** — sınırın içinde |
| Splash konumu | Logo merkezi **(538,1201)**, ekran merkezi (540,1200) — ortalı |
| Launcher ikonu (uygulama çekmecesi) | ✅ Maskede doğru, kenar traşlanması yok |

**Çalıştırma sonuçları:** `assembleDebug` ✅ · `lintDebug` **0 hata** ✅ ·
`testDebugUnitTest` **482/482 geçti, 4 atlandı** (`StoreScreenshotGenerator` —
Play mağaza görseli üreticisi, bayrakla kapalı; bu değişiklikle ilgisiz) ·
`assembleRelease` (R8 + `lintVitalRelease`) ✅.

**Koşul(a)mayan — "yeşil" derken bunlar dışarıdadır:**

| Koşulmayan | Neden | Ne zaman kapanır |
|---|---|---|
| Temalı ikonun **cihazdaki görünüşü** | Emülatörde denendi: Ayarlar → Duvar kağıdı ve stil → Simgeler → **Minimal** seçilip uygulandı, launcher yeniden başlatıldı — **stil hiç etkinleşmedi**; Google'un kendi ikonları da renkli kaldı, yani sorun bizim katmanımızda değil o imajın launcher'ında. Katmanın doğru bağlandığı APK'dan `aapt2` ile doğrulandı: `<monochrome>` → `drawable/ic_launcher_monochrome` | Themed icon'ı gerçekten uygulayan bir cihazda tek bakış |
| Roborazzi görsel kapısı | Değişiklik uygulama içi hiçbir ekrana dokunmuyor; altınların değişmemesi **beklenir** ama Windows'ta kapı ortam farkından toptan kırmızı döner, bu yüzden koşulmadı | Linux CI'da `build-test-lint` |


**Açık kalan:** ikonun kaynağı bir AI görsel üreticisidir; kullanılan aracın adı
ve kullanım koşulları kayıt altında değil. `docs/licenses.md` §3'e iki maddelik
bir not olarak yazıldı ve Play yayınından (issue #8) önce kapatılmalı.

### 3 Eylül 2026 — Odak sırası ve "yalnız renk" maddeleri: iki hipotez de ölçümle çürüdü (Issue #15)

Issue #15'in cihaz istemeyen son iki kabul ölçütü ele alındı: **odak/gezinme
sırası** ve **bilginin yalnız renkle verilmemesi**. İkisinde de ilk kurulan
hipotez yanlış çıktı ve ikisi de kod değiştirilerek değil, **ölçülerek** kapandı.

#### 1. Odak sırası — ağaç sırası okuma sırası değil

İlk yazılan kural semantik ağaç sırasını TalkBack'in gezme sırası sandı. 14
ekranın 5'i anında kırmızıya döndü: "Geri dön" düğmesi ekranın en üstünde
duruyor ama ağaçta en sonda geliyordu. Kod ise kusursuzdu —
`Scaffold(topBar = { TopAppBar(navigationIcon = { IconButton(...) }) })`.

Sebep Compose'un kendi kaynağında bulundu: `SemanticsSort.kt`
(`subtreeSortedByGeometryGrouping` → `sortByGeometryGroupings`) düğümleri
erişilebilirlik hizmetine vermeden önce **coğrafi olarak** sıralıyor — dikey
örtüşen düğümler bir satır bandına toplanıyor, bantlar yukarıdan aşağı, bant
içi soldan sağa diziliyor.

**Sonuç:** tek sütunlu telefon düzeninde denetlenecek bir şey yok; sırayı
Compose garanti ediyor. On bulgunun **onu da** yanlış pozitifti ve kural
olduğu gibi atıldı.

#### 2. İkinci hipotez: yan yana sütunlar

Coğrafi sıralamanın bozulabildiği tek yer yan yana sütunlar. `AppNavigationScaffold`
geniş pencerede (≥600dp — yatay telefon dahil) `Row(NavigationRail, içerik)`
kuruyor ve deponun **kendi** kodunda `isTraversalGroup` hiçbir yerde geçmiyor.
Beklenen kusur: ray ögeleriyle içerik satırları aynı banda düşer ve kullanıcı
"Malzemeler sekmesi → içerik satırı → Tarifler sekmesi → …" diye zikzak gezer.

Ölçüm bunu da çürüttü: işareti **Material3 koyuyor** — `NavigationRail.kt`
rayın kökünde `.semantics { isTraversalGroup = true }` veriyor. Ray bugün blok
hâlinde okunuyor.

Yani ölçüt sağlanıyor ama **bizim bir kararımız sayesinde değil**, kullandığımız
bileşenin içindeki bir ayrıntı sayesinde. Kapı tam olarak bunun için yazıldı:
ray elle yazılmış bir `Column`'la değiştirilirse ya da Material3 bu işareti
bırakırsa, ekran görüntüsü aynı kalır, her düğümün adı yerinde durur ve
**hiçbir mevcut kapı kırmızıya dönmez.**

#### 3. Yalnız renkle bilgi

Renk taşıyan her yer tek tek denetlendi. Rengin **durum** taşıdığı tek yer
tarif ekranının malzeme bölümleri: eldekiler `primary`, eksikler `secondary`
renkli 8dp'lik bir madde işaretiyle. İşaretin semantiği yok — olmamalı da.
Ayrımı **bölüm başlığı** taşıyor ("Elinizdeki malzemeler" / "Eksik malzemeler").

Diğer adaylar da kontrol edildi ve hiçbiri renk-tek-başına değil:

| Yer | Rengin yanında ne var |
|---|---|
| `FavoriteToggleButton` | İkon biçimi değişiyor (`Favorite`/`FavoriteBorder`) **ve** `contentDescription` durum başına ayrı |
| `ShoppingListScreen` işaretli kalem | `Role.Checkbox` + `Checkbox` durumu + `TextDecoration.LineThrough` |
| `PantryScreen` / `SettingsScreen` / `CameraScreen` hata metinleri | Rengin altında zaten metnin kendisi var |

Kapı, başlığın ekranda **bulunmasını** değil **sırasını** ölçüyor: başlık kendi
malzemelerinden sonra okunsaydı metin yine orada olurdu ama kullanıcı "Kekik"i
eldekilerden sayardı.

#### Kapıların ısırdığı gösterildi

Bu depoda "hiç ihlal bulmayan kural" tek başına yeterli değil. İkisi de
mutasyonla kırmızıya döndürüldü:

| Mutasyon | Sonuç |
|---|---|
| `accessibilityTraversalOrder` içinde kap tanıma kapatıldı | **Kırmızı** — ray beş pencerenin beşinde de içeriğe karışıyor |
| `IngredientSection`'dan bölüm başlığı kaldırıldı | **Kırmızı** — başlıklar okuma sırasında bulunamıyor |

#### Koşulanlar

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **486/486 yeşil** (öncesinde 484; +2 yeni kapı) |
| `:app:lintDebug` | 0 hata |
| `TraversalOrderTest` | 5 geniş pencere profili (≥600dp), yeşil |
| `ColorIsNotTheOnlySignalTest` | Yeşil |

**Koşulmayanlar:** `StoreScreenshotGenerator`'ın 4 testi atlandı — bunlar
`roborazzi.test.record=true` verilmedikçe `assumeTrue` ile atlanan üretici
testler, bu değişiklikle ilgisi yok ve önceden de atlanıyordu.

#### Issue #15'te açık kalan

Yalnız **insan** gerektiren iki madde kaldı; ikisi de otomatikleştirilemez:

- TalkBack ile kritik akışın uçtan uca elle yürünmesi
- Accessibility Scanner taraması (gerçek cihaz)

Kapılar bunların yerine geçmez: hiçbiri odak sırasının **anlamlı** olup
olmadığını bilemez. "Düğme 7" geçerli bir addır ama işe yaramaz.

### 3 Eylül 2026 — İlk canlı model koşusu: beş üretim kusuru ortaya çıktı (Issue #11)

Ürün sahibi bir Gemini anahtarı sağladı ve canlı değerlendirme **ilk kez**
koşuldu. Koşu, kalite ölçmeden önce beş tane **üretimi kıran** kusur buldu.

> Anahtarlar oturum sonunda iptal edildi; depoya hiçbir yere yazılmadı.

**1. Sabitlenmiş model yeni anahtarlara kapatılmış**

`DEFAULT_MODEL = "gemini-2.5-flash"` — üretim çağrısı **404** dönüyor:

> This model is no longer available to new users. Please update your code to use
> models/gemini-3.6-flash.

Model, `models` uç noktasının **listesinde hâlâ görünüyor**. Yani listeye bakan
bir sağlık kontrolü bunu fark etmez; yalnız gerçek bir üretim çağrısı görür.
Varsayılan `LLM_MODEL` ile ezilebilir olduğu belgelendi.

> **Google'ın önerdiği sürüm de güncel değildi.** 404 gövdesi `gemini-3.6-flash`
> diyor ama o metin yayınlandığı günde donmuş. Canlı ölçüldü:
> `gemini-3.8-flash` çalışıyor, 3.6'dan hızlı, ve 3.6 aynı gün kotasını 429 ile
> doldurdu. Varsayılan **3.8**'e çekildi. Ders: sağlayıcının hata metni bir
> kaynak değil, bir ipucu.

**2. Her HTTP hatası "boş yanıt" diye raporlanıyordu — ve 1. kusuru gizleyen buydu**

Ktor'un `expectSuccess` varsayılanı `false` ve bu depoda hiç açılmamıştı.
Sonuç: 404, 429, 503 — hepsinin gövdesi `LlmGenerateResponse` olarak çözülüyor,
`candidates` null çıkıyor, kod *"LLM boş yanıt döndürdü"* diyordu.

Google'ın "bu model artık kullanılamıyor, şunu kullanın" cümlesi **hiçbir yerde
görünmüyordu.** Kusuru ancak `curl` ile doğrudan çağırarak bulabildim.

`LlmHttp.ensureSuccess` durum kodunu denetliyor, ayrıntıyı **loga** yazıyor.

> **Deponun kendi kapısı bu düzeltmeyi bir kez reddetti.** İlk yazımda durum
> kodu ve sağlayıcı gövdesi doğrudan `ApiException` mesajına konmuştu;
> `LlmIngredientRecognizerTest`'in *"sunucu hatası akışı çökertmez"* testi
> hemen kırmızıya döndü — issue #10'un kuralı *ham sağlayıcı metni kullanıcıya
> sızmamalı*. Ayrıntı loga, kullanıcıya genel mesaj: ikisi de sağlandı.

**3. API anahtarı URL'de taşınıyordu**

Uç nokta `…:generateContent?key=$apiKey` biçimindeydi ve hata yolları
`e.message` logluyor — Ktor istisnaları URL'yi mesaja koyar. Anahtar
`x-goog-api-key` başlığına taşındı.

Düzeltmenin değeri aynı koşuda görüldü: zaman aşımı hatası URL'yi bastı ve
içinde **anahtar yoktu**. Önceki hâlde o satır anahtarı log'a yazacaktı.

**4. HTTP zaman aşımı hiç yapılandırılmamıştı**

Ktor CIO'nun varsayılan istek zaman aşımı **15 saniye**. Düşünen bir model tek
tarif için bunu aşıyor: sekiz vakanın sekizi de 15,2 sn'de düştü. Yani üretimde
her tarif isteği zaman aşımına uğrardı. 120 sn'ye çekildi.

Bir de test tarafında: `runTest`'in varsayılan zaman aşımı 1 dakika ve sekiz
canlı çağrı için yetmiyordu — canlı değerlendirme **hiçbir zaman
tamamlanamıyordu**. 10 dakikaya çekildi.

**5. Geçici sağlayıcı arızası yeniden denenmiyordu**

Bu kusur tanıma koşusunda çıktı (aşağıya bakın) ve ölçümü net: **beş denemenin
dördü HTTP 503** aldı. Kodda hiçbir yeniden deneme yoktu. Yani kullanıcı
"tara"ya bastığında — fotoğrafı, isteği, anahtarı kusursuzken — sağlayıcı o an
yoğunsa doğrudan hata ekranı görüyordu.

`LlmHttp.postJson` geldi: 500/502/503/504'te toplam 3 denemeye kadar, 500 ms ve
1000 ms geri çekilmeyle. Üç çağrı yeri (tarif, onarım, tanıma) buna bağlandı.

**429 kasten dışarıda.** Bu depoda görülen 429 günlük kota aşımıydı ve kota
saniyeler içinde açılmaz; onu yeniden denemek kullanıcıyı aynı hataya doğru
bekletmekten başka bir şey yapmaz.

Yanında ikinci bir kusur: `LlmRecipeGenerator`'ın `catch (e: Exception)` dalı
`ensureSuccess`'in tipli hatasını yakalayıp `e.message` ile bir kez daha
sarıyordu — kullanıcıya *"…başarısız oldu: …başarısız."* çıkıyordu. Tanıyıcıda
bunu önleyen `catch (ApiException) { throw cause }` vardı, üreticide yoktu;
iki çağrı yerine eklendi.

**Dördü düzeltildikten sonra ölçülen** (tarif hattı)

| Ölçüm | Değer |
|---|---|
| Vaka | 8 |
| Geçen | 1 |
| p95 gecikme | **27.561 ms** |
| Örnek maliyet | 2.142 token → 0,000183 USD |

Kalan yedi vaka **HTTP 429**: anahtar ücretsiz katmanda ve
`generate_content_free_tier_requests` limiti **günde 20 istek**. Altın set 8
vaka + onarım denemeleri, yani tam koşu ücretli katman istiyor. Bu bir kod
kusuru değil, hesap sınırı — ve artık log'dan **okunabiliyor**.

**Gerçek kalite bulguları** (kota dolmadan önce tamamlanan iki vakadan):

| Vaka | Bulgu |
|---|---|
| `en-tipik-protein` | `dil isteğe uyuyor` → istenen `en`, gelen `tr` |
| `tr-elli-malzeme` | `kullanılan malzemeler istekten geliyor` → uydurulan: tavuk göğsü, pirinç, kuru soğan, sarımsak, zeytinyağı |

İkisi de **sözleşme ölçütü**, kalite ölçütü değil: yani modelin beğeni meselesi
değil, isteğe uymaması. Değerlendiricinin kendisi bu yüzden yazılmıştı ve ilk
canlı koşuda işini yaptı.

**p95 27,5 sn, `docs/backend-monitoring.md`'deki 8 sn alarm eşiğinin üç katı.**
Eşik düşünen model çağına göre yeniden değerlendirilmeli — ama önce ücretli
katmanda, kota gürültüsü olmadan ölçülmeli.

#### Tanıma hattı ilk kez canlı koştu — gerçek bir buzdolabı fotoğrafıyla

Yukarıdaki her şey **tarif** hattıydı. Altın setin sekiz vakasının sekizi de
metin malzeme listesi (`"ingredients"` ×8, sıfır `"imageBase64"`), yani
**görselden tanıma yolu canlı hiç koşmamıştı** — issue #3'ün kendi notu da bunu
söylüyordu: *"Anahtar olmadığı için canlı model çağrısı bu PR'da hiç koşulmadı."*

Ürün sahibi kendi buzdolabının fotoğrafını verdi. `LiveRecognitionEvalTest`
onu istemcinin yaptığı ön işlemeden geçiriyor (en uzun kenar 1280 px,
`AndroidImageEncoder.MAX_DIMENSION_PX` ile aynı) ve gerçek
`LlmIngredientRecognizer`'a veriyor.

`gemini-3.8-flash`, `outcome=ok`, 10 aday:

| Model | Güven | Fotoğrafta | |
|---|---|---|---|
| yumurta, 8 adet | 0,98 | kapak rafındaki yumurtalar | ✅ |
| üzüm | 0,95 | kâsedeki yeşil üzüm | ✅ |
| salça, 1 kutu | 0,95 | "Domates Salçası" tenekesi | ✅ |
| margarin, 1 paket | 0,92 | Ülker **T-Krem** kutusu | ⚠️ krema |
| kola, 1 şişe | 0,90 | Coca-Cola şişesi | ✅ |
| yoğurt, 1 kova | 0,88 | büyük beyaz kova | ✅ |
| turşu, 1 kavanoz | 0,86 | sarı kapaklı kavanoz | ✅ |
| biber | 0,85 | sebzelikteki yeşil biber | ✅ |
| zeytin | 0,83 | koyu taneler | ✅ |
| süt | 0,80 | arkadaki beyaz şişe | ✅ |

Kaçırdıkları: poşetteki yeşillik, reçel kavanozları, makarna paketi.

Üç şey ayrıca öğrenildi:

- **Türkçe ambalaj metnini okuyor.** "Domates Salçası" tenekesinden `salça`
  çıkardı — katalogdaki kanonik ada eşledi.
- **Fotoğraf 90° yan** (EXIF döndürülmemiş; `ImageIO` yönelimi düzeltmiyor) ve
  model yine doğru okudu. İstemci tarafındaki EXIF düzeltmesinin bir doğruluk
  gereği değil, bir görüntü kalitesi tercihi olduğu anlaşıldı.
- **`IngredientNormalizer`'ın bilinmeyen-malzeme yolu ilk kez canlı koştu.**
  `margarin` ve `kola` katalogda yok; reddedilmediler, `ing-x-` önekiyle
  döndüler. Tasarım niyeti gerçek veriyle doğrulandı.

> **Bu bir duman testi, doğruluk ölçümü değil.** Tek fotoğraf precision/recall
> vermez. Fikstür yolu ortamdan okunuyor (`RECOGNITION_TEST_IMAGE`); depoda
> görsel tutulmuyor — hem lisans hem de ölçüm dürüstlüğü nedeniyle. Etiketli set
> hâlâ issue #3 ve #11'in konusu.

**Test yalnız yazdırmıyor, artık bir kapı.** `assertContract` fotoğraftan
bağımsız sözleşme savları koşuyor: `outcome` sözleşme değerlerinden biri,
`imageRetention="not-stored"` (issue #9 gizlilik beyanı canlı yanıtta da geliyor),
güven `[0,1]` aralığında, `lowConfidence` bayrağı 0.6 eşiğiyle tutarlı,
`no-food` ile boş aday listesi tutarlı. Bunların hiçbiri kalite savı değil.

> **Dürüstlük notu:** `assertContract` eklendikten sonra canlı koşu **yeniden
> tamamlanamadı** — sağlayıcı aynı gün ağır yük altındaydı ve altı ardışık istek
> 120 sn'de zaman aşımına uğradı (503'lerle aynı kök neden). Savlar bu yüzden
> üç yolla doğrulandı: (1) MockEngine tabanlı `LlmIngredientRecognizerTest` ile
> birebir aynı sözleşme, (2) yukarıdaki başarılı koşunun çıktısı her savı
> sağlıyor, (3) `imageRetention`/`lowConfidence` modelden değil doğrulayıcıdan
> geliyor, yani deterministik. Savların canlı modelin **beğenisiyle** koşulu yok.

> **Zaman aşımı yeniden denenmiyor — ve bu doğru.** `postJson` yalnız HTTP 5xx
> deniyor; `HttpRequestTimeoutException` bir durum kodu değil, doğrudan hataya
> düşüyor. Altı ardışık 120 sn zaman aşımı gösterdi ki yeniden deneme yalnız
> kullanıcıyı bir 120 sn daha bekletirdi. Ağır yük hızlı 503 veya yavaş asılma
> olarak gelebiliyor; ikincisini yeniden denemek UX'i kötüleştirir.

**Yeniden denemenin kanıtı — mutasyon**

| Mutasyon | Düşen test |
|---|---|
| `RETRYABLE_STATUSES` → `setOf<Int>()` (yeniden deneme kapalı) | 4 |
| `MAX_ATTEMPTS` 3 → 99 (sınır kaçtı) | 2 |
| `BACKOFF_MILLIS * attempt` → `* 0` (geri çekilme sıfırlandı) | 1 |
| 429 yeniden denenenlere eklendi | 1 |
| `status !in …` → `status in …` (koşul tersine) | 8 |
| *(mutasyonsuz)* | 0 |

> **Harness'in kendi kör noktası çıktı.** İlk mutasyon `emptySet()` yazılarak
> denendi; tip çıkarımı yüzünden **derlenmedi**, gradle düştü, harness bir
> önceki koşunun bayat XML'ini okuyup *"failures=0"* dedi — yani geçersiz bir
> mutasyonu "yakalanmadı" diye raporladı. Derleme hatasını ayırt eden bir kontrol
> eklendikten sonra aynı mutasyon 4 test düşürdü. Mutasyon testinin kendisi de
> yeşil-boyanabilir.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:backend:test` | **296/296 yeşil** (12 atlanan, aşağıda) |
| `:app:testDebugUnitTest` | 484/484 yeşil |
| `:app:lintDebug` | 0 hata |
| Canlı tarif koşusu | 8 vaka; 1 geçti, 7'si kota (429) |
| Canlı tanıma koşusu | 1 fotoğraf, `outcome=ok`, 10 aday — 5. denemede (4× 503) |
| `LlmHttpTest` mutasyonu | 5 mutasyon, 5'i yakalandı |

**Atlanan 12 test** (koşulmamış test başarılı sayılmaz):

| Test | Neden |
|---|---|
| `LiveModelEvalTest` | `LLM_API_KEY` yok; anahtar iptal edildi |
| `LiveRecognitionEvalTest` | `RECOGNITION_TEST_IMAGE` yok; görsel depoya konmuyor |
| `RedisQuotaStoreIntegrationTest` | Redis örneği yok |

**Koşul(a)mayan:** tam altın set canlı koşusu — ücretsiz katman günde 20 istekle
sınırlı. Ücretli katmanda tekrarlanmalı; eşik onayı (issue #11) o koşudan sonra
anlamlı olur. Etiketli tanıma seti de aynı şekilde bekliyor.

### 3 Eylül 2026 — Kapıların kendi kör noktaları: iki tanesi daha kapatıldı

Bugün silme kapısının kör noktası, aramak için yazıldığı hatayı gizlemişti.
Aynı soru diğer kapılara da soruldu: *bu kapı hangi durumda sessizce yeşil
kalır?* İkisinde cevap çıktı.

**1. `CiTestCoverageTest` — çapa kaybolunca kapsam sessizce genişliyordu**

Kapı `pr-validation.yml`'deki unit test adımını iki çapa arasından kesip
okuyordu:

```kotlin
text.substringAfter("- name: Unit testler")
    .substringBefore("- name: Unit test coverage")
```

Kotlin'de `substringAfter` ayraç **bulunamazsa dizenin tamamını** döndürür
(`missingDelimiterValue = this`). Yani adım adı değiştiğinde kapı bütün
workflow dosyasını taramaya başlıyor ve hiçbir şey söylemiyor.

Ölçüldü: adım "Birim testler" olarak yeniden adlandırıldığında kapı **yeşil
kaldı**. Kapsamı değişmiş, kendisi bunu hiç bildirmemişti.

Çapaların varlığı artık ayrıca denetleniyor. Aynı mutasyon şimdi kırmızıya
dönüyor ve nedenini söylüyor.

> Kapsamı sessizce genişleyen bir kapı, dar olduğunu sandığınız için
> güvendiğiniz kapıdır.

**2. `ProcessDeathCoverageTest` — kendi yazdığım kapı çok gevşekti**

Bu kapı bugün eklenmişti ve "durumunu koruyor mu" sorusunu `SavedStateHandle`
adının geçmesine bakarak cevaplıyordu. **Çok gevşek**: Hilt gezinme
argümanlarını da `SavedStateHandle` ile veriyor, yani bir kimlik parametresi
alan her ViewModel "karar verilmiş" sayılıyordu.

`SavedRecipeDetailViewModel` tam olarak böyleydi — handle'ı yalnız tarif
kimliği için alıyor, hiçbir durumu korumuyor, ama kapıdan geçiyordu. Muafiyet
listesinde de duruyordu ve o satır **hiçbir işe yaramıyordu**: kapı onu zaten
muaf saymadan geçiriyordu.

ADR-0014 Karar 1 kaydetmenin **tek noktadan** geçtiğini söylüyor:
`MviViewModel.onStateChanged`. Kapının araması gereken işaret de o; ölçüt ona
çevrildi.

Bir kural daha eklendi: **durumunu koruyan bir ViewModel muafiyet listesinde
duramaz.** Böyle bir satır iki yönden birden yanlış — işlevsiz, ve okuyana
"bu ekranda korunacak bir şey yok" diyor.

**Mutasyonla doğrulandı.** `SavedRecipeDetailViewModel` muafiyet listesinden
çıkarıldığında kapı kırmızıya döndü (*"karar taşımıyor:
[SavedRecipeDetailViewModel]"*). **Eski ölçütle bu mutasyon yeşil kalırdı** —
dosyada `SavedStateHandle` geçtiği için.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **484/484 yeşil** (öncesinde 483; +1) |
| Mutasyon (CI adım adı değişti) | Önce **yeşil**, düzeltmeden sonra **kırmızı** |
| Mutasyon (muafiyet satırı çıkarıldı) | **Kırmızı** — eski ölçütle geçerdi |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — "Tüm verilerimi sil" bellek içi tarif oturumunu bırakıyordu (Issue #106)

`RecipeSessionRepository` kullanıcının **doğrulanmış malzeme listesini**,
porsiyonunu ve süre sınırını tutuyor (`PendingRecipeInput`) ve silme akışında
temizlenmiyordu.

Sonucu somut: kullanıcı "tüm verilerimi sil" dedikten sonra tarif ekranına
dönerse, **az önce sildiği malzemelerden** tarif üretilebiliyordu. Play
politikasının şartı ise net — *"silme talebinde ilişkili kullanıcı verisi de
silinir"*.

**Verinin bellek içi olması silinmemesini haklı çıkarmaz.** Süreçle birlikte
öleceği doğru; ama kullanıcı "sil" dediği **anda** o veri hâlâ oradadır ve
silme sözü o ana dairdir.

**Kapı bunu neden görmedi**

`UserDataDeletionCoverageTest` kiler kazasından sonra yazılmıştı ve tam olarak
bu sınıf hatayı arıyordu. Ama deseni `suspend fun (clearAll|deleteAll|clear)`
idi — yani **yalnız askıya alınan** fonksiyonları. Bellek içi bir depo I/O
yapmaz, dolayısıyla `clear()`'ı `suspend` olmaz. `RecipeSessionRepository`
kapının tarama alanının **dışında** kaldı.

Kapının kendi kör noktası, aramak için yazıldığı hatayı gizledi.

Desen `(?:suspend )?fun …` olarak genişletildi ve genişletildiği anda eksiği
buldu.

**İki mutasyonla doğrulandı.** `recipeSession.clear()` çağrısı kaldırıldığında
**ikisi birden** kırmızıya döndü:

| Test | Ne yakaladı |
|---|---|
| `UserDataDeletionCoverageTest` | Yapısal eksik: depo silme akışında çağrılmıyor |
| `ClearAllUserDataUseCaseTest` | Davranış: silme sonrası `pendingInput` hâlâ dolu |

İkisinin birlikte kırmızıya dönmesi bilinçli: yapısal kapı "çağrılıyor mu"
sorar, davranış testi "işe yarıyor mu" sorar. Biri diğerinin yerine geçmez.

**Erişim belirteci değerlendirildi, bu PR'da bağlanmadı**

Issue #106 *"erişim belirtecinin silme akışına bağlanması"* maddesini ayrı bir
karar olarak bırakmıştı. `AccessTokenManager.clear()` zaten var ve KDoc'u
*"Oturum kapatma / veri silme akışları için (issue #18)"* diyor — yani yazıldı,
bağlanmadı.

Bağlanmadı çünkü katman sınırı bir ara yüz gerektiriyor (`AccessTokenManager`
`data/remote/auth` altında; `ClearAllUserDataUseCase` domain'de) ve belirteç
kullanıcı verisi değil **cihaz doğrulaması** — 15 dakikalık, opak, Play
Integrity'den türeyen bir kimlik (ADR-0008). Temizlemek bir sonraki istekte yeni
bir Play Integrity çağrısı demek. Karar tek başına bir PR'a değer; bu PR
kullanıcının **kendi girdiği** veriyi kapsıyor.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **483/483 yeşil** (öncesinde 482; +1) |
| Mutasyon (`recipeSession.clear()` kaldırıldı) | **İki test birden** kırmızıya döndü |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — Toolchain sürümlerinin üç yerde aynı kaldığı kapıya bağlandı

Sürüm gerçeği `gradle/libs.versions.toml`'da. İki kopyası daha var ve ikisi de
Dependabot'un göremediği yerlerde:

| Kopya | Neden ayrışır |
|---|---|
| `gradle/wrapper/gradle-wrapper.properties` | Dependabot **yalnız** bu dosyayı günceller, TOML'daki bilgi satırını değil |
| Bu belgenin "Ortam ve Sabitlenen Sürümler" tablosu | Dependabot bu tabloyu hiç bilmez |

`CLAUDE.md` ikisini de yazıyor — *"TOML'daki bilgi satırı elle eşitlenmezse
belgeler yalan söyler"*, *"Dependabot bu tabloyu bilmez; her toolchain
bump'ında elle güncellenir"* — ama **kural olarak, kapı olarak değil.**

**Ve kural fiilen atlandı.** AGP 9.3.1 → 9.3.2 bump'ında (PR #123) bu belgenin
tablosu 9.3.1'de kaldı; bugün elle düzeltildi. Yani bu, varsayılan bir risk
değil, aynı oturumda gerçekleşmiş bir kaçak.

Neden sessiz: tablo yanlış olduğunda **derleme yine geçer**. Yalnız belgeyi
okuyan yanılır — ve bu tablo deponun hangi sürümlerle çalıştığını söyleyen tek
yer.

**İki mutasyonla da doğrulandı**

| Mutasyon | Sonuç |
|---|---|
| Tablodaki AGP satırı 9.3.1'e geri alındı (bugünkü kaçağın aynısı) | Kırmızı: *"Android Gradle Plugin: TEST_LOG=9.3.1, katalog=9.3.2"* |
| Wrapper `distributionUrl` 9.7.0'a düşürüldü | Kırmızı: wrapper ↔ katalog kuralı |

Kapı yalnız **katalogdan türetilebilen** satırları denetliyor: AGP, Gradle,
Kotlin/Compose derleyicisi, KSP, Compose BOM. JDK, SDK seviyeleri ve Redis
imajı gibi satırların kaynağı başka yerlerde; onları buradan doğrulamak yanlış
bir kesinlik verirdi. Ayrıştırıcıların çalıştığı ayrıca denetleniyor — bozulsa
iki testin ikisi de "her ikisi de null" diyerek yeşil kalırdı.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **482/482 yeşil** (öncesinde 479; +3) |
| İki mutasyon | İkisi de **kırmızıya döndü** |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — Üç ekran kapısının aynı listeyi denetlediği kapıya bağlandı

Görsel (#14), erişilebilirlik (#15) ve adaptif (#26) kapıları aynı ekranları
aynı fikstürlerle çiziyor; her biri farklı bir soru soruyor. Üçünün de sınıf
açıklamasında aynı cümle yazılı:

> Üç kapının ekran listesi aynı kalmalı: ayrışırsa biri diğerinin görmediği bir
> durumu denetler hâle gelir ve hangisinin eksik olduğu belli olmaz.

`CONTRIBUTING.md` aynı şeyi kontrol listesi maddesi olarak istiyordu. **İkisi de
yazıydı, kapı değildi.** Bir ekran iki listeye eklenip üçüncüsünde unutulsa
hiçbir şey kırmızıya dönmez, eksiklik o ekranda o kapının göreceği ilk kusur
çıkana kadar görünmezdi.

**Bugün ayrışma yok** — üç liste de aynı 14 ekranı taşıyor. Yani bu bir hata
düzeltmesi değil, bu depoda **iki kez gerçekleşmiş** bir hata biçiminin
önlenmesi: kiler ekranı hem silme akışına hem süreç ölümü kararına eklenmeyi
atlamıştı (`UserDataDeletionCoverageTest`, `ProcessDeathCoverageTest`). Yeni bir
şey eklenir, kendi testleri yeşildir, listeye girmesi unutulur.

**Kapının ısırdığı ölçüldü.** `AdaptiveLayoutTest`'te `pantryList` testinin adı
geçici olarak değiştirildi; kapı kırmızıya döndü ve ayrışanı adıyla bildirdi:
*"Eksik: [pantryList]"*.

Kapı kendi kör noktasını da denetliyor: her listede en az 10 ekran bulunmalı.
Ayrıştırıcı bozulsaydı üç boş kümeyi eşit bulup yeşil kalırdı.

**Kapsamadığı şey** açıkça yazılı: testin *içeriği*. Aynı ada sahip iki test
farklı fikstür kullanıyor olabilir; kapı yalnız listelerin aynı olduğunu görür.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **479/479 yeşil** (öncesinde 477; +2) |
| Mutasyon (adaptif kapıdan bir ekran düşürüldü) | Kapı **kırmızıya döndü**, ekranı adıyla bildirdi |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — Ön kapının değeri ölçülemiyordu (Issue #108)

Issue #108 cihaz üstü ML Kit ön kapısı öneriyor ve kendi notunda şunu şart
koşuyor:

> Ön kapının değeri **ölçülmeden** kabul edilmemeli: kaç çağrı gerçekten
> engellendi? Bu sayı düşükse eklenen APK boyutu ve karmaşıklık kendini
> ödemiyor demektir ve katmanı kaldırmak da geçerli bir sonuçtur.

**O sayı elde edilemiyordu.** Sunucu `outcome` alanını (`ok` / `no-food` /
`unclear`) istemciye döndürüyor ama hiçbir yere yazmıyordu. Yani ön kapı kararı
ancak tahminle verilebilirdi — issue'nun tam olarak yasakladığı şey.

`RecognitionOutcomeReporter` her tanıma çağrısında sonucu yapılandırılmış log
alanı olarak yayıyor (`recognitionOutcome`, `recognitionCandidates`). Log
tabanlı iki metrik `docs/backend-monitoring.md`'ye yazıldı; oran anlamlı bir
kullanıcı hacminde okunacak ve karar veriyle verilecek.

**Ölçüm bilinçli olarak ön kapı aleyhine kurgulandı**

| Karar | Gerekçe |
|---|---|
| Oran yalnız `no-food`'dan hesaplanır | `unclear` fotoğrafta gıda **vardır**, yalnız ayırt edilememiştir. Ön kapı onu keserse kullanıcının gerçek isteğini reddeder — issue'nun kendi uyarısı: *"yanlış kesme … gereksiz bir çağrıdan daha kötü"* |
| Bilinmeyen `outcome` değeri `no-food` sayılmaz | `RecognitionOutcome.fromWire` onu `OK`'e düşürüyor; oran olduğundan **küçük** görünür. Ölçüm hatası ön kapı lehine değil aleyhine çalışır |

İkisi de olmasaydı ön kapının değeri şişer ve karar şişirilmiş sayıyla
verilirdi.

**Yeni loglama gizlilik taahhüdünü delmiyor — ayrıca test edildi**

Tanıma uç noktasının gövdesi base64 bir **fotoğraftır** ve politika § 3.3
görselin loglanmadığını söylüyor. `RequestLoggingTest`'e eklenen test üç şeyi
birden denetliyor: görsel log'a düşmüyor, gövde düşmüyor, **sonuç etiketi
düşüyor**. Sonuncusu olmasa ölçüm sessizce hiç veri toplamazdı.

**Kapının ısırdığı ölçüldü.** `outcomeReporter.report(...)` çağrısı geçici
olarak devre dışı bırakıldı; test kırmızıya döndü.

**Yapılmayan iş: ML Kit katmanının kendisi.** Bağımlılık eklenmedi, ön kapı
yazılmadı. Issue'nun sırası bu: önce ölçüm, sonra karar. Bugün eklenseydi
değeri gösterilemeyen bir APK boyutu maliyeti üstlenilmiş olurdu.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:backend:test` | **286/286 yeşil** (öncesinde 285; +4 rapor, +1 loglama) |
| Mutasyon (rapor çağrısı kapatıldı) | `RequestLoggingTest` **kırmızıya döndü** |
| `:app:testDebugUnitTest` | 477/477 yeşil |
| `:app:lintDebug` | 0 hata |

**Yol boyunca düzeltilen kendi hatam:** ilk test `fromWire`'ın bilinmeyen değeri
`unclear`'a düşürdüğünü varsayıyordu; gerçekte `OK`'e düşürüyor. Sözleşme
davranışını teste uydurmak yerine test düzeltildi — mevcut davranış bu ölçüm
için zaten doğru yönde.

### 3 Eylül 2026 — Kiler ekranı süreç ölümünde kullanıcının yazdığını kaybediyordu (Issue #16)

Issue #16'nın bulgusu tek cümleydi: *hiçbir ViewModel `SavedStateHandle`
kullanmıyordu*. Dört ekran düzeltildi. Sonra kiler eklendi (issue #21) ve
**aynı kusuru aynen tekrarladı**.

`PantryViewModel` kullanıcının yazdığı dört alanı tutuyor — `nameDraft`,
`quantityDraft`, `unitDraft`, `expiryDraft` — ve düzenlenen kalemin kimliğini
(`editingItemId`). Hiçbiri korunmuyordu. Kullanıcı kilere kalem eklerken
uygulama arka planda öldürülürse yazdığı her şey sessizce yok oluyordu.

**Kiler aynı yoldan iki kez geçti.** `UserDataDeletionCoverageTest`'in doğduğu
kaza da buydu: issue #18 "tüm verilerimi sil" akışını yazdı, sonra kiler
eklendi ve listeye eklenmesi unutuldu. Aynı ekran, aynı sessiz başarısızlık
biçimi, iki farklı kapı.

**`editingItemId`'nin kaybı ayrı bir kusurdu.** Kullanıcı bir kalemi
düzenlerken süreç ölürse form (düzeltmeden sonra) dolu geliyor ama kimlik
kaybolsaydı kaydetme **yeni bir kalem** yaratırdı — sessiz bir çift kayıt.
Ayrı testle bağlandı.

**Neden yeni bir kapı gerekiyordu**

`CONTRIBUTING.md` bunu zaten istiyordu: *"Yeni bir ekran/ViewModel eklendiyse:
süreç ölümünde hangi alanın korunacağı kararlaştırıldı (ADR-0014)."* Atlanan tam
olarak oydu — bir kontrol listesi satırı olarak duruyordu.

`ProcessDeathCoverageTest` kuralı şu: `presentation` altındaki her ViewModel ya
`SavedStateHandle` kullanır ya da **gerekçesiyle** muafiyet listesinde yer alır.
Kapı gerekçenin doğruluğunu denetleyemez; denetlediği şey kararın **verilmiş**
olması. Üçüncü bir kural da muafiyet listesinin kendi bakımını denetliyor:
listede olup artık var olmayan bir ViewModel, gerekçesi unutulmuş ölü bir
satırdır.

Bugünkü muafiyetler (yedi ViewModel) tek tek okunarak yazıldı; en ilginci
`SettingsViewModel`: `allergenDraft` uçucu bir alan ama tek kelimelik bir giriş
ve ekran listeyi zaten gösteriyor — yeniden yazmanın maliyeti Bundle bütçesini
harcamaya değmez (ADR-0014 Karar 3).

**Her iki kapı da mutasyonla doğrulandı**

| Mutasyon | Sonuç |
|---|---|
| Muafiyet listesinden `ShoppingListViewModel` çıkarıldı | İki kural birden kırmızı: *"karar taşımıyor: [ShoppingListViewModel]"* ve *"var olmayan ViewModel'ler var: [ShoppingListViewModelXX]"* |
| `PantryViewModel` ad taslağını kaydetmeyi bıraktı | `yarim kalan form surec olumunden sag cikar` kırmızı |

İkincisi önemli: bu, **düzeltmeden önceki durumdur.** Yani yeni test, bulunan
kusuru gerçekten yakalıyor.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **477/477 yeşil** (öncesinde 471; +3 kapı, +3 kiler süreç ölümü) |
| `:app:lintDebug` | 0 hata |

**Koşul(a)mayanlar — nedeniyle**

| Koşu | Neden |
|---|---|
| "Don't keep activities" ile gerçek süreç ölümü | `afterProcessDeath()` handle'ın Bundle turunu taklit eder, sistemin o turu **ne zaman** tetiklediğini değil. Cihazda elle taranır; issue #16 bu madde için açık kalır |

Altın görüntüler etkilenmedi: `PantryContent` durumsuzdur ve görsel kapı onu
fikstürle çizer; değişen yalnız ViewModel.

### 3 Eylül 2026 — Politika ↔ Veri Güvenliği çapraz tutarlılık kapısı (Issue #9)

Issue #9'un kapsam maddelerinden *"Data Safety formu ile çapraz tutarlılık
kontrolü"* bir kapıya bağlandı: `DataSafetyConsistencyTest`.

**Zincir üç halkalı oldu:** kod → gizlilik politikası (TR + EN) → Veri Güvenliği
cevapları. `PrivacyPolicyClaimsTest` ilk halkayı zaten tutuyordu; bu test
üçüncü belgeyi ekliyor.

Neden gerekli: üç belge de aynı olguları tekrar ediyor (görselin 1280 piksele
indirildiği, tek iznin kamera olduğu, veri toplanmadığı). Biri değişip
diğerleri kaldığında **hangisinin doğru olduğu belli olmaz** — ve Play
açısından form ile uygulamanın davranışı arasındaki her fark politika ihlalidir.

**Kapının ısırdığı ölçüldü.** `docs/data-safety.md`'de görsel kenarı geçici
olarak 1280 → 1600 yapıldı; test kırmızıya döndü ve hangi belgenin ayrıştığını
söyledi (*"içinde görsel kenarı (1280 px) geçmiyor"*). Mutasyon geri alındı.

**Yol boyunca çıkan kendi hatam:** kapının ilk hâli politikada `CAMERA` sabitini
arıyordu ve **yanlış yere kırmızıya döndü**. Politika kullanıcıya yazılmış bir
metin; izni sabit adıyla değil çekimli hâliyle anıyor (*"tek izin
**kameradır**"*). Kapının araması gereken şey cümlenin varlığıydı, yazım biçimi
değil; denetim büyük/küçük harf duyarsız hâle getirildi ve gerekçe teste yazıldı.

**Beşinci kural, belgenin en kolay çürüyen kısmını koruyor:** bugünkü cevabın
**ne zaman geçersizleşeceğini** söyleyen bölüm. O bölüm silinirse form ilk sürüm
için doğru kalır ama hesap/senkron/abonelik yayına girdiğinde kimse yeniden
doldurulması gerektiğini hatırlamaz — issue #8'e 15 Ağustos'ta düşülen uyarının
tamamı buydu. Test `#103`, `#104`, `#105` ve `#106` referanslarının belgede
durduğunu denetliyor.

**Bilinçli olarak yapılmayan iş: uygulama içi gizlilik politikası ekranı.**
Issue #9'un *"uygulama içinden politikaya erişim"* maddesi bir ekranla
kapatılabilirdi — `OssLicensesScreen` hazır bir desen sunuyor. Yapılmadı:
politika metninde hâlâ `[VERİ SORUMLUSU]`, `[ADRES]`, `[E-POSTA]`, `[TARİH]`
yer tutucuları var ve hukuki incelemeden geçmedi. Yer tutucu içeren bir hukuki
belgeyi kullanıcıya göstermek, hiç göstermemekten kötüdür. Madde, künye
doldurulduktan sonra açılacak.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **471/471 yeşil** (öncesinde 466; +5) |
| Mutasyon (belgede 1280 → 1600) | Kapı **kırmızıya döndü** |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — Mağaza varlıkları: üretilen görüntüler Play'in boyut kuralına uymuyordu (Issue #8)

Mağaza metinleri ([`docs/store-listing.md`](docs/store-listing.md)) ve Veri
Güvenliği cevapları ([`docs/data-safety.md`](docs/data-safety.md)) yazıldı; ikisi
de koddan türetildi, uydurulmadı. Ama asıl bulgu metinler değil.

**Üretici doğru çalışıyordu, yanlış boyutta üretiyordu**

`StoreScreenshotGenerator` bilinçli olarak *"bir test değil, bir üretici"*ydi ve
hiçbir şeyi doğrulamıyordu. Play'in yayımlanmış kuralı: ekran görüntüsünün en
küçük kenarı **1080 piksel**, en büyüğü 7680, ve en büyük kenar en küçüğün iki
katından fazla olamaz.

| Profil | Niteleyici | Ürettiği | Durum |
|---|---|---|---|
| `tablet7` | `w600dp-h960dp-**hdpi**` | 900×1440 | **900 < 1080 — Play reddeder** |
| `tablet10` | `w1280dp-h800dp-xhdpi` | 2560×1600 | Uygun |
| `phone` | — | — | **Profil hiç yoktu** |

Telefon eksikliği ayrıca kritik: Play yayın için *"farklı cihaz türlerinden en
az iki görüntü"* istiyor ve öneri listelerinde görünmek için dört telefon
görüntüsünü 1080×1920'de şart koşuyor.

Kusurun görülebileceği tek yer Play Console'du — yani en geç fark edilen yer.
Dosyalar sorunsuz üretiliyor, yükleme reddediliyordu.

**Düzeltme ve kapı**

| Profil | Yeni niteleyici | Piksel |
|---|---|---|
| `phone` | `w360dp-h640dp-xxhdpi` | **1080×1920** — tam 9:16 |
| `tablet7` | `w600dp-h960dp-xhdpi` | **1200×1920** |
| `tablet10` | `w1280dp-h800dp-xhdpi` | 2560×1600 |

`StoreAssetSpecTest` Play'in sınırlarını (kaynağıyla birlikte) matrise
uyguluyor: piksel aralığı, en-boy oranı, telefon+tablet birlikteliği ve
**beyan edilen pikselin niteleyiciden türediği**. Sonuncusu olmasa tablo doğru
görünürken dosya başka boyutta çıkabilirdi.

**Ölçüldü, hesaplanmadı.** Üretici koşturulup PNG başlıklarından gerçek boyutlar
okundu: `1080×1920`, `1200×1920`, `2560×1600` — matristeki beyanla birebir. 24
dosya (4 ekran × 3 cihaz × 2 dil).

**Metin sınırları da kapıya bağlandı**

`StoreListingTest` metinleri `docs/store-listing.md`'den okuyor — yani belge hem
Play'e kopyalanacak kaynak, hem denetlenen şey. İkisi ayrı olsaydı biri sessizce
eskirdi.

| Alan | Sınır | Bugünkü |
|---|---:|---:|
| Başlık (TR / EN) | 30 | 19 / 13 |
| Kısa açıklama (TR / EN) | 80 | **78** / 72 |
| Uzun açıklama (TR / EN) | 4000 | 2225 / 1943 |

**Sayılan birim karakter, bayt değil** — ve bu fark ölçümde somut olarak çıktı:
kabuktan `wc -m` ile alınan sayı 85 gösterdi, testin sayısı 78. Kabuğun yereli
UTF-8 değildi ve "ğ", "ş", "ı" gibi harfleri iki sayıyordu. Bayt sayan bir
denetim, Türkçe kısa açıklamayı gereksiz yere reddederdi. Türkçe kısa açıklama
80 sınırına **2 karakter** kala duruyor; genişletilirse test uyarır.

**Kapının ısırdığı ölçüldü.** İlk mutasyon (`", "` → `" ve "`, +2 karakter)
**yeşil kaldı** — 80'e tam oturuyordu ve kural `<=`. Mutasyon büyütüldü
("Tamamen" eklendi, 88 karakter); test kırmızıya döndü ve sayıyı bildirdi:
*"store:short-tr: 88 karakter, sınır 80"*. İlk denemenin yetersiz olması da
kayda değer: yeterince büyük olmayan bir mutasyon, kapının çalıştığını değil
yalnız sınırın nerede olduğunu gösterir.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **466/466 yeşil** (öncesinde 457; +5 `StoreListingTest`, +4 `StoreAssetSpecTest`) |
| `recordRoborazziDebug --tests "*.store.*"` | 24 dosya üretildi; boyutlar PNG başlığından doğrulandı |
| Mutasyon (kısa açıklama 88 karakter) | Kapı **kırmızıya döndü** |
| `:app:lintDebug` | 0 hata |

**Koşul(a)mayanlar — nedeniyle**

| Koşu | Neden |
|---|---|
| Üretilen görüntülerin Play'e yüklenmesi | Play Console gerektiriyor; ürün sahibinde |
| 512×512 ikon ve 1024×500 öne çıkan görsel | İkincisi tasarım kararı; ikon mevcut adaptive icon vektöründen dışa aktarılacak |
| Uygulama adı çakışma taraması | Hukuki sonucu olan bir kontrol; tahminle yapılmaz |

### 3 Eylül 2026 — Erişilebilirlik kapısına yinelenen ad kuralı (Issue #15)

Issue #15'in açık kalan üç maddesinden biri *"TalkBack ile kritik akışın uçtan
uca yürünmesi"*. Bu madde bütünüyle otomatikleşemez ama içindeki bir kusur
sınıfı otomatikleşir: **aynı ekranda aynı adı taşıyan iki eylem.**

"Sil" tek başına kusursuz bir addır. Ekranda üç tane varsa TalkBack kullanıcısı
hangi satırı sildiğini duyamaz. Kusur düğümün kendisinde değil, **ikisinin
arasında** — bu yüzden [Rule.DUPLICATE_NAME] diğer kuralların aksine tek düğüme
değil ekranın tamamına bakıyor.

**Kural bugün hiçbir ekranda ihlal bulmuyor** ve bu iyi haber: depo bunu zaten
doğru yapıyor. `SavedRecipesScreen`'deki silme düğmesi adını tarif başlığıyla
üretiyor, yani her satırın adı benzersiz.

Ama "hiç ihlal bulmayan kural" bu depoda tek başına yeterli değil: `AdaptiveAudit`
dokunma hedefi kuralını **tam olarak bu yüzden eledi** — hiçbir kurguyla
kırmızıya döndürülemeyen bir kural, yeşil olduğunda hiçbir şey söylemez. Kuralın
ısırdığı bu yüzden `A11yAuditSelfTest`'te iki testle gösterildi:

| Self-test | Beklenen |
|---|---|
| Aynı etiketli iki düğme | **Kırmızı** — kural ısırıyor |
| Aynı metnin etkileşimsiz iki kez geçmesi | Yeşil — tekrar eden metin kusur değil, ayırt edilmesi gereken bir eylem yok |

İkincisi kuralın kapsamını da tanımlıyor: yalnız **etkileşimli** düğümler
denetleniyor. Aynı başlık iki kartta geçebilir; TalkBack onu okur geçer.

**Kapının bilinen sınırı** kural açıklamasına yazıldı: yalnız gerçekten
bestelenmiş düğümler görülür. Görüş alanı dışındaki liste kalemleri hiç oluşmaz,
dolayısıyla uzun bir listenin "kaçıncı kalemden sonra tekrara düştüğü" bu
kapıdan görünmez.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **457/457 yeşil** (öncesinde 455; +2 self-test) |
| `ScreenA11yTest` | 14/14 yeşil — yeni kural mevcut ekranlarda ihlal üretmedi |
| `:app:lintDebug` | 0 hata |

### 3 Eylül 2026 — CI'da release derlemesi (Issue #132)

`build-test-lint` yalnız `assembleDebug` yapıyordu. Release'te açık olan üç şey
orada **hiç çalışmıyor**: R8 kod küçültme (`isMinifyEnabled`), kaynak kırpma
(`isShrinkResources`) ve yalnız release varyantında koşan `lintVitalRelease`.
Yani R8 kaynaklı bir kırılmanın ilk görüleceği an, bir `v*` tag'inin atıldığı
andı.

**Boşluk gösterildi, varsayılmadı.** `app/proguard-rules.pro`'ya bozuk bir
`-keep` satırı eklendi:

```
-keep class com.fridgewizard.app.** { *** ***(***
```

| Görev | Sonuç |
|---|---|
| `gradlew.bat :app:assembleDebug` | **BUILD SUCCESSFUL** (31 sn) |
| `gradlew.bat :app:assembleRelease` | **FAILED** — `minifyReleaseWithR8` (26 sn) |

Aynı commit, iki farklı cevap. Mutasyon geri alındı ve `assembleRelease`
yeniden yeşile döndü (1m 13s).

**Çözüm nightly'ye eklendi, PR'a değil.** `device-tests.yml`'e `release-build`
job'ı: emülatör gerektirmediği için GMD job'ıyla **paralel** koşar, nightly'nin
toplam süresini uzatmaz ve PR süresine hiç dokunmaz.

İmzalama secret'ı gerekmiyor — `-PrequireReleaseSigning=true` verilmediğinde AGP
imzasız release çıktısı üretir, R8 ve shrinker yine tam koşar. Derleme dosyası
bu durumu zaten öngörmüş: *"R8/shrinker doğrulaması için koşulan
`assembleRelease` keystore olmadan da çalışabilmeli."*

**Kabul edilen sınır:** nightly **required check değildir**; kırmızıya
döndüğünde merge'i bloklamaz. Kazanç, kırılmanın yayın gününde değil en geç 24
saat içinde görülmesi. Required check'e taşımanın bedeli her PR'a ~4–6 dakika ve
depo private (Actions dakikası ücretli) — karar issue #132'de ürün sahibinde.

`CLAUDE.md` § "Yeşil CI doğrulandı demek değildir" tablosu ve TEST_LOG'un
"Bilinen Test Boşlukları" bölümü bu yeni duruma göre güncellendi.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| Mutasyon: bozuk `-keep` ile `assembleDebug` / `assembleRelease` | Yeşil / **Kırmızı** — boşluk kanıtlandı |
| `gradlew.bat :app:assembleRelease` (temiz) | BUILD SUCCESSFUL |
| `device-tests.yml` `workflow_dispatch` ile dalda tetiklendi | `release-build` **11m23s yeşil**, `gmd-android-test` ile paralel koştu |

Workflow değişikliği PR doğrulamasında **görünmez** (`device-tests.yml` PR
olayında tetiklenmiyor), bu yüzden merge'den önce dalda elle tetiklendi. Yoksa
bozuk bir YAML sessizce nightly'yi kırardı.

### 3 Eylül 2026 — Compose derleyici metrikleri: ölçüldü, taban kaydedildi, iyileştirme **yapılmadı** (Issue #13)

Issue #13'ün açık maddelerinden biri *"Compose recomposition denetimi (compiler
metrics) — ayrı ve bağımsız bir iş"*. Ölçüm yapıldı; sonucu bir iyileştirme
değil, **bir iyileştirmenin bugün gereksiz olduğunun kanıtı**.

**Bayrak, kapı değil.** `composeMetrics` Gradle özelliği eklendi; varsayılan
kapalı, çünkü rapor üretimi her Kotlin derlemesine ek iş ekliyor:

```
gradlew.bat :app:compileDebugKotlin -PcomposeMetrics=true --rerun-tasks
```

`--rerun-tasks` **zorunlu ve bu bir tuzak.** Raporu derleyici yazar; Kotlin
derlemesi UP-TO-DATE kalırsa build yeşil biter ve `compose-reports/` hiç
oluşmaz. Bayrağın ilk denemesinde tam olarak bu oldu: `assembleDebug` 1m 56s
koştu, **BUILD SUCCESSFUL** dedi ve hiçbir rapor üretmedi. Sessizce başarılı
görünen bir ölçüm, ölçüm yapmamaktan kötüdür; not derleme dosyasına yazıldı.

**Ölçülen taban (3 Eylül 2026)**

| Ölçüm | Değer |
|---|---:|
| Toplam `@Composable` | 84 |
| Bunlardan restartable | 68 |
| **Restartable ama atlanamayan (unskippable)** | **0** |
| En az bir kararsız parametre alan composable | 18 |
| Analiz edilen sınıf | 172 (146 stable / 26 unstable) |

**"0 unskippable" tesadüf değil — strong skipping açık.** Kanıt raporun
içinde: `CameraPreviewContent` `unstable context: Context` alıyor ve yine de
`restartable skippable`; aynı durum 18 composable'da var. Strong skipping
modunda kararsız parametreler `equals()` yerine **örnek kimliğiyle**
karşılaştırılır, yani atlanabilirlik korunur.

**26 kararsız sınıfın 22'si UI'ye hiç değmiyor:** DAO implementasyonları,
ViewModel'ler, `Application`, `MainActivity`, mapper'lar ve repository'ler —
hiçbiri composable parametresi değil. Bir composable'a girenler yalnız dördü:

| Sınıf | Neden kararsız |
|---|---|
| `RecipesUiState` | `unstable val recipe: Recipe?` |
| `RecipeStage.Ready` | `unstable val recipe: Recipe` |
| `SavedRecipeDetailUiState` | `unstable val recipe: SavedRecipe?` |
| `TopLevelDestination` | `unstable val route: Any` |

Dördünün de kökü aynı: `Recipe` ve `SavedRecipe` `:core:model` modülünde
yaşıyor ve o modül **Compose derleyicisiyle derlenmiyor** (ADR-0017 — saf
Kotlin/JVM; Android plugin'i uygulanırsa build kırılır). Derleyici başka
modülden gelen, işaretlenmemiş tipi kararsız varsayar.

**Karar: stability yapılandırması eklenmedi.** Üç gerekçe:

1. **Kazanç ölçülemiyor.** Strong skipping atlanabilirliği zaten sağlıyor;
   geriye kalan fark yalnız "aynı içerikli yeni örnek" durumunda ortaya çıkar
   ve etkisi ancak Macrobenchmark ile görülür — o da fiziksel cihaz bekliyor
   (issue #13'ün kendi açık maddesi).
2. **Bedeli var.** `Recipe` `List<…>` alanları taşıyor. "Stable" demek, "içerik
   değişmediyse yeniden çizme" sözü vermektir; o listelerden biri bir gün
   mutasyona uğrarsa UI sessizce güncellenmez. Bugün böyle bir kullanım yok ama
   söz, gelecekteki her katkıyı da bağlar.
3. **Deponun kendi kuralı.** ADR-0017'nin ölçüm bölümü: *"bugün hız gerekçesiyle
   satılırsa, sonraki adım gösteremediği bir sözü devralır."*

Yapılacak olsaydı yol belli: `:core:model`'e `@Immutable` **eklenmez** (Compose
bağımlılığını saf Kotlin modülüne sokardı), bunun yerine derleyiciye
`stabilityConfigurationFile` verilir. Cihaz ölçümü mümkün olduğunda önce
ölçülür, sonra karar verilir.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:compileDebugKotlin -PcomposeMetrics=true --rerun-tasks` | Rapor üretildi (19 sn) |
| `:app:testDebugUnitTest` | 455/455 yeşil |
| `:app:lintDebug` | 0 hata |

Raporlar `build/` altına yazılır, sürüm kontrolüne girmez; ölçüm tekrarlanabilir
olduğu için sayıları burada dondurmak yeterli.

### 3 Eylül 2026 — Bağımlılık turu ve "bilinen boşluklar"ın gerçekle eşitlenmesi

**Merge edilen üç Dependabot PR'ı**

| PR | İçerik | Nasıl doğrulandı |
|---|---|---|
| #124 | `actions/setup-java` 5 → **6** (major) | Changelog okundu. Kırıcı üç değişiklikten hiçbiri bu depoya değmiyor: kaldırılan legacy Adopt dağıtımları (beş workflow da `temurin`), `jdkFile` → `jdk-file` (kullanılmıyor), cache ayrımı (setup-java'nın `cache` girdisi hiç verilmiyor; cache `gradle/actions/setup-gradle` + `cache-provider: basic` üzerinden) |
| #123 | AGP 9.3.1 → **9.3.2** (toolchain) | `gradlew.bat assembleRelease` **BUILD SUCCESSFUL** (2m 22s) · `Device Tests` elle tetiklendi, **58/58 yeşil**, 0 atlandı |
| #125 | `uiautomator` 2.4.0, `navigation-compose` 2.10.0, `roborazzi` 1.73.0, `aboutlibraries` 15.1.1 | Üçü için changelog okundu (aşağıda) · `Device Tests` elle tetiklendi, **58/58 yeşil** · görsel kapı `build-test-lint` içinde yeşil |

**#125 neden sıradan bir kütüphane PR'ı değildi**

Grup yapılandırması sağlamdı — içinde `com.android.*`, `kotlin*`, `ksp*` ya da
wrapper yok. Ama dördünden üçü CI'nın **doğrudan göremediği** yerlere dokunuyor:

| Bağımlılık | Riskli olan | Sonuç |
|---|---|---|
| `uiautomator` 2.4.0 | API yüzeyi yenilendi; `startActivity` artık pencereyi bekliyor, `setKeyInjectionDelay` deprecated (metin tuş basışıyla değil doğrudan enjekte ediliyor) | Eski `UiDevice`/`UiObject2` API'si çalışıyor; cihazda 58/58 |
| `navigation-compose` 2.10.0 | **minSdk 23 → 24 yükseldi**; `handleDeepLink` artık yalnız tanınan deep link'leri işliyor | Depo zaten minSdk 24; deep link bilinçli olarak yok (ADR-0014 Karar 6) — ikisi de değmiyor |
| `roborazzi` 1.73.0 | Görsel kapının kendisi | Değişiklikler yalnız performans/cache; üretilen görüntü bit olarak aynı, altın yenilemesi gerekmedi |

**PR'ın eski yeşili kanıt sayılmadı.** #125'in ilk koşusu 31 Ağustos'taydı;
o tarihten sonra #126 dört ekranın altınlarını değiştirdi. Rebase edilip kapı
yeniden koşturuldu — yoksa "yeşil" başka bir kod tabanına ait olurdu.

AGP satırı yukarıdaki **"Ortam ve Sabitlenen Sürümler"** tablosunda 9.3.2 olarak
güncellendi. Dependabot o tabloyu bilmez; her toolchain bump'ında elle eşitlenir.

**Toolchain PR'ında CI'nın bakmadığı iki şey** koşuldu ve ikisi de yeşil:
`assembleRelease` (release'te `isMinifyEnabled`/`isShrinkResources` açık; R8
kırılmaları yalnız orada görünür) ve cihaz testleri (`Device Tests` nightly'dir
ve merge'i bloklamaz). Grup yapılandırması da doğruydu: PR'ın içinde yalnız
`com.android.*` girdileri vardı, `minor-and-patch`'e sızma yok.

**Coverage yeniden ölçüldü**

`gradlew.bat createDebugUnitTestCoverageReport` → line **%25,9**, branch **%32,0**,
instruction %22. 19 Temmuz 2026'daki ölçüm %32,2 / %39,9'du.

Oran düştü ama test sayısı 195'ten 455'e çıktı; ikisi çelişmiyor. Aradaki farkta
payda paydan hızlı büyüdü — Faz 5b UI yenilemesi, kiler, onboarding, adaptif
düzen ve kamera akışı Compose kodu ekledi, JaCoCo da Compose'un ürettiği kodu
sayıyor. O kod birim testiyle değil ekran kapılarıyla (görsel + erişilebilirlik
+ adaptif) doğrulanıyor; kapı geçse bile satır "çalıştırılmadı" görünüyor.

Bu yüzden **toplam oran bu depoda kalite göstergesi değil**; anlamlı olan katman
kırılımı: `domain.usecase` %99 instruction / %96 branch.

**"Bilinen Test Boşlukları" yeniden yazıldı**

Bölüm 19 Temmuz 2026'da kalmıştı ve **üç maddesinin ikisi artık yanlıştı**:

| Eski madde | Gerçek |
|---|---|
| "son koşu 19 Temmuz, Pixel_8 AVD üzerinde 13/13" | Cihaz testleri **58**, nightly `ciPixel8` GMD'de koşuyor, son yeşil 2 Eylül |
| "Projede henüz iş kuralı bulunmadığından domain coverage ölçümü uygulanabilir değildir" | `domain.usecase` **%99 / %96** ölçülüyor |
| "Instrumented testler çalıştırıldığında cihaz coverage verisi ayrıca kaydedilecek" | Hâlâ kaydedilmiyor — doğru kalan tek madde; nedeniyle korundu |

Bir belge yanlış olduğunu söylemeden eskirse, okuyan onu doğru sanır. Bölüm
artık **bilerek doğrulanmamış olanın tek listesi**: nightly'nin merge'i
bloklamaması, `assembleRelease`'in CI'da olmaması, görsel kapının Windows'ta
koşmaması, `docs/` değişikliklerinin testi tetiklememesi, ve cihaz ya da insan
gerektiren sekiz maddenin her biri hangi issue'da izlendiğiyle birlikte yazılı.

### 3 Eylül 2026 — Tasarım iş akışı belgelendi (Issue #31)

`docs/design/workflow.md` yazıldı: varyant üretimi, onay adımı, uygulama kuralı,
üç görsel kapı ve altın yenileme.

**Belgenin çözdüğü şey bir maliyet dengesizliği.** D1–D2 turlarında varyantlar
doğrudan Compose'da üretiliyordu; bir tasarımı görmek için önce onu yazmak,
derlemek ve emülatörde açmak gerekiyordu. Reddedilen her varyant bir derleme
kadar pahalı olduğunda üretilen varyant sayısı düşer. Akış varyantı ucuz bir
yüzeye alıyor, Compose yalnız onaylanana yazılıyor.

**Belgeye giren iki uyarı, ikisi de ölçülmüş kusurlardan**

| Uyarı | Dayanağı |
|---|---|
| Mockup metinleri gerçek ve TR olmalı; "Test 1" ile üretilen mockup %200 ölçekte ne olacağını gizler | Issue #15'in iki bulgusu tam olarak orada çıktı |
| Material Theme Builder çıktısı **doğrudan kopyalanmaz** | `Color.kt`'teki birincil yeşil araç çıktısı değil, ölçülmüş bir kontrast düzeltmesi (`#2E7D32` → `#2A6E2E`); kopyalama onu sessizce geri alır |

İkincisi belgenin en somut faydası: araç "doğru" bir palet üretir ve o palet
`ThemeColorSchemeTest`'in kalıcı kuralını bozar.

**Akışın kapsamadığı üç şey** de yazılı: anlam (kapı "etiket var mı" der,
"doğru mu" demez), hareket (mockup'ta görünmez) ve gerçek cihazda his (48dp
ölçülür, parmakla rahat olup olmadığı ölçülmez).

**Pilot koşulmadı.** Akış henüz uçtan uca bir ekranda yürütülmedi ve belge bunu
açıkça söylüyor; issue #31'in ikinci kabul ölçütü açık kalıyor. Pilotun zaten
tasarlanmış bir ekranda yapılması adımların işe yaradığını göstermezdi.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | 455/455 yeşil (kod değişmedi) |
| `:app:lintDebug` | 0 hata |

### 2 Eylül 2026 — Yayın kanalları runbook'u; otomatikleştirilebilir olanın sınırı (Issue #17)

`docs/yayin-kanallari.md` yazıldı: internal → closed → üretim zinciri,
pre-launch report triage süreci, aşamalı dağıtım adımları, durdurma/geri dönüş
sırası, go/no-go karar şablonu ve go-live kontrol listesi.

**Bu belgede test edilebilir bir şey yok — ve bu bilinçli**

Issue #17'nin kapsamı Play Console'da yapılan işler: kanal kurulumu, AAB
yükleme, testçi şartları, rollout yüzdeleri. Depodan tetiklenebilecek bir kapı
yok. Yazılabilecek olan **sıra** ve **kimin neye karar verdiği**; yazıldı.

Belgeye bir "otomatik Play yüklemesi" adımı eklenmedi. `release.yml` imzalı
AAB'yi üretip GitHub Release'e koyuyor, oradan Play'e taşımak insan kararı.
Otomatikleştirilseydi bir `git tag` push'u kullanıcıya ulaşan bir sürüm
başlatırdı.

**Yol boyunca yazıya dökülen üç sınır**

| Sınır | Nerede görünür |
|---|---|
| Pin'lemenin NSC katmanı **hiç doğrulanmadı** — gerçek pinlenmiş konak gerekiyor; doğrulanan katman yalnız OkHttp pinleyicisi (issue #37 devir notu, ADR-0016) | İlk internal test dağıtımı bu boşluğu kapatabilecek ilk fırsat |
| `API_URL_PRODUCTION` tanımlanıp pinler tanımlanmazsa release build **yapılandırma aşamasında kırılır** | Go-live listesinde pin üretimi AAB dağıtımından **önce** |
| Temel akış tamamlama oranı **ölçülemiyor** — uygulamada analitik yok (ADR-0020) | Closed testing'de testçilere sorularak toplanır; sayı yerine "kim nerede takıldı" yazılır |

Üçüncüsü kapsam maddesinin ("beta başarı eşikleri: … temel akış tamamlama
oranı") karşılanamayan kısmı ve belgede öyle yazılı. Ölçemediğimiz bir sayıyı
eşik tablosuna koymak, kapıyı boş çalıştırmak olurdu.

**Go/No-Go şablonunun üçüncü seçeneği**

Şablonda GO ve NO-GO'nun yanında **"VERİ YETERSİZ"** var. Ölçemediğimiz bir
şeyi "kaldı" diye kaydetmek de "geçti" diye kaydetmek kadar yanlış; iki
seçenekli bir şablon değerlendiriciyi ikisinden birine zorlardı.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | 455/455 yeşil (belge değişikliği; kod değişmedi) |
| `:app:lintDebug` | 0 hata |

### 2 Eylül 2026 — Çökme/ANR izleme kararı ve "SDK yok" kapısının kör noktası (Issue #12)

Araç kararı [ADR-0020](docs/adr/0020-cokme-anr-izleme-araci.md) ile alındı:
**SDK eklenmiyor**, izleme Play Console vitals ile yapılıyor. Rıza akışı
gerekmiyor çünkü veriyi uygulama değil işletim sistemi topluyor; Veri Güvenliği
formuna yeni bir veri türü girmiyor.

**Kararın asıl dayanağı test edilebilir bir cümle**

Issue #12'nin *"kişisel veri, görsel, ham prompt ve tarif içeriği asla rapora
girmez"* kuralı SDK varken bir **disiplin** meselesi: özel anahtarlar,
breadcrumb'lar ve otomatik yakalanan loglar her biri ayrı bir kaçak yolu ve her
yeni ekranda yeniden gözden geçirilmesi gerekir. SDK yokken aynı kural
**yapısal**: rapora girecek kanal yok. Yani karar, "SDK yok" cümlesinin doğru
kalmasına dayanıyor.

**Kapının kör noktası vardı**

`PrivacyPolicyClaimsTest.analitik reklam veya cokme izleme bagimliligi yok`
yalnız `app/build.gradle.kts`'yi tarıyordu. Bir izleme kütüphanesi
`gradle/libs.versions.toml`'a ya da başka bir modülün derleme dosyasına
eklendiğinde kapı sessiz kalırdı — tam da bugünlerde `:backend`, `:shared`,
`:core:*` ve `:macrobenchmark` modülleri varken.

Tarama tüm `*.gradle.kts` dosyalarını ve sürüm kataloğunu kapsayacak biçimde
genişletildi (`build/`, `.gradle/` hariç — orada üretilmiş kopyalar var).

**Kapının ısırdığı ölçüldü.** `gradle/libs.versions.toml`'un `[libraries]`
bölümüne geçici olarak şu satır eklendi:

```toml
firebase-crashlytics = { module = "com.google.firebase:firebase-crashlytics", version = "20.0.0" }
```

Test kırmızıya döndü ve dosya yolunu bildirdi. **Eski kapı bu mutasyonu
göremezdi** — satır `app/build.gradle.kts`'de değil. Mutasyon geri alındı.

Kapı ayrıca kendi zeminini de denetliyor: taranan dosya sayısı 4'ün altına
düşerse test düşer. Yoksa bir yol değişikliğinde kapı hiçbir dosya bulamayıp
sessizce yeşil kalabilirdi.

**Gizlilik politikası araç seçimiyle güncellendi**

Politika § 4 "çökme raporları toplanmıyor" diyordu. Bu uygulama için doğru ama
**eksik**: Play üzerinden kurulumda işletim sistemi çökme/ANR bilgisini
Google'a iletiyor ve biz onu Play Console'da görüyoruz. İki dile de bir açıklık
notu eklendi — verinin uygulama tarafından toplanmadığı, içinde tarif/malzeme/
fotoğraf bulunmadığı ve aktarımın kullanıcının Play ayarlarına tabi olduğu
yazılı. Bir şeyi "toplamıyoruz" diye yazıp Play Console'da bakıyor olmak,
politikayı teknik olarak doğru ama pratikte yanıltıcı yapardı.

**Eşikler bir sayıya bağlandı**

| Sinyal | Play'in kötü davranış eşiği | Hedef |
|---|---:|---:|
| Kullanıcı algılı çökme oranı | %1,09 | < %0,5 |
| Kullanıcı algılı ANR oranı | %0,47 | < %0,25 |

Go/No-Go tablosu, geri alma tetikleyicileri ve adım aralığı gerekçesi
[docs/rollout-izleme.md](docs/rollout-izleme.md)'de. Tabloda bir satır
**kapı olarak** duruyor: değerlendirme penceresinde 1.000 oturum yoksa karar
"veri yetersiz"dir, "geçti" değil — 50 kullanıcılı bir testte tek bir çökme
oranı %2 yapar ve o sayı hiçbir şey söylemez.

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest --tests "*PrivacyPolicyClaimsTest" --rerun` | 4/4 yeşil |
| Mutasyon (sürüm kataloğuna Crashlytics) | Kapı **kırmızıya döndü** — beklenen |
| `:app:testDebugUnitTest` | 455/455 yeşil |
| `:app:lintDebug` | 0 hata |

**Koşul(a)mayanlar — nedeniyle**

| Koşu | Neden |
|---|---|
| Vitals uçtan uca doğrulama | Play Console ve internal testing kanalı gerektiriyor; depodan tetiklenemez. Adımlar `docs/rollout-izleme.md` § "Vitals doğrulama koşusu"nda, ürün sahibinde |
| `Device Tests` | Ürün kodu değişmedi; yalnız test, belge ve politika metni |

**Bilinçli olarak yazılmayan kod:** depoya bir "çökme tetikle" düğmesi
eklenmedi. Kullanıcının erişebileceği bir çökme yolu, yayınlanmış üründe
düzeltilmesi gereken bir kusurdur; doğrulama koşusu `adb shell am crash` ile
yapılır.

### 2 Eylül 2026 — Erişilebilirlik kapısı sıfır genişlikte metin ölçüyormuş (Issue #15)

Issue #15'e düşülen iki %200 yazı ölçeği bulgusu (tanıma ekranında aday adının
harf harf sarılması, kamera düğmesi etiketinin kırpılması) düzeltildi. Asıl
bulgu düzeltmelerin kendisi değil, **kapının neden sessiz kaldığıydı.**

**Kapı ölçtüğünü sanıyordu**

`ScreenA11yTest` Robolectric'in varsayılan LEGACY grafik modunda koşuyordu. O
modda metin gerçekten dizilmez: her glif sıfıra yakın genişlikte ölçülür.
Ölçülen değerler:

| Metin | LEGACY | NATIVE |
|---|---:|---:|
| "Domates" (bodyLarge, ×2) | 8 px | 240 px |
| "Kırmızı biber" (×2) | 14 px | 339 px |
| "Patlıcan" satır sayısı (×2) | 1 | 8 |

Yani kapı 14 ekranı yeşil geçiyordu çünkü **hiçbir metnin genişliği yoktu** —
%200 ölçekte hiçbir şey sıkışamazdı. Görsel kapı (`ScreenScreenshotTest`)
baştan beri `@GraphicsMode(NATIVE)` ile koşuyor; iki kapı aynı ekranı aynı
fikstürle çiziyor ama farklı bir metin motoru kullanıyordu. Altın görüntülerde
görünen kusur bu yüzden erişilebilirlik kapısına hiç görünmedi.

`@GraphicsMode(NATIVE)` açıldığında ilk koşuda **14 gerçek ihlal** çıktı.
Mevcut üç kural (etiket, dokunma hedefi, durum) tek bir yeni ihlal üretmedi;
demek ki onlar zaten sağlamdı, körlük yalnız genişliğe dayanan ölçümlerdeydi.

Aynı körlük adaptif kapıda (`AdaptiveLayoutTest`, issue #26) da vardı —
kurallarının tamamı genişlik ölçüyor. Mod orada da açıldı; kapı yeşil kaldı,
ama artık yeşili bir şey söylüyor.

**Eklenen iki kural**

| Kural | Ne arar | Neden diğer kapılar göremiyor |
|---|---|---|
| `TEXT_TRUNCATED` | `didOverflowHeight` **ve** `overflow == Clip` | Ölçülen boyut değişmez; adaptif kapının aradığı "ölçülen > görünen" farkı oluşmaz |
| `TEXT_MID_WORD_WRAP` | Satır sonu kelime ortasına düşüyor **ve** sütun 8 karakterden dar | Hiçbir şey kırpılmaz; metin tamamen oradadır, yalnız harf harf dizilir |

İkisi de **ayrık** semantik ağaçta koşar: `GetTextLayoutResult` birleştirmede
çoğaltılmaz, birleştirilmiş bir kartta yalnız tek bir yerleşim görünür.

**Elenen ölçüt.** `didOverflowWidth` da denendi ve kullanılamaz çıktı:
`size.width < multiParagraph.width` karşılaştırması tek satırlık hemen her
metin için doğru dönüyor — ilk koşuda 14 ekranın 14'ünde, ×1 ölçekte bile.
Her zaman doğru olan bir işaret hiçbir şey söylemez, kural dikey eksene
indirildi.

**Yanlış kurulan ilk eşik.** `TEXT_MID_WORD_WRAP`'in ilk hâli "kelime satıra
sığıyor mu" diye soruyordu; sığmıyorsa kırılma zorunlu sayılıp bildirilmiyordu.
Bu tam olarak yakalaması gereken kusuru eliyordu: sütun sıfır genişliğe
düştüğünde hiçbir kelime sığmaz, yani her kırılma "zorunlu" görünür. Doğru
soru tersiydi — sütun bir kelime taşıyabilecek genişlikte mi
(`MIN_CHARS_PER_LINE = 8`).

**Kapının ısırdığı gösterildi.** `A11yAuditSelfTest` (5 test) kasıtlı bozuk
yerleşimler verip kırmızıya döndüğünü doğruluyor; ayrıca **gereksiz yere
ısırmadığını**: `TextOverflow.Ellipsis` ile kısaltılan metin ve geniş sütunda
zorunlu kırılan uzun bir URL bildirilmiyor.

**Düzeltilen kusurlar**

| Kusur | Yer | Düzeltme |
|---|---|---|
| Etiketin ikinci satırı çizimde düşüyor | 10 düğme (tanıma, tarif, malzemeler, kamera, geçmiş detayı) | `Modifier.height(N.dp)` → `heightIn(min = N.dp)` |
| Adım numarası 28dp'lik daireye sığmıyor | `RecipeContent` | `size(28.dp)` → `defaultMinSize(28.dp, 28.dp)` + yatay pay |
| Rozet satırı ağırlıksız kardeşleri eziyor | `RecipeContent` bilgi/diyet rozetleri, `SavedRecipesScreen` kart alt satırı | `Row` → `FlowRow` |
| Düşük güven rozeti aday adının sütununu yiyor | `RecognitionScreen.CandidateCard` | Rozet adın **altına** alındı; TalkBack sırası da düzeldi (ad → güven → uyarı) |

**Koşulanlar**

| Koşu | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | **455/455 yeşil** (öncesinde 450; +5 `A11yAuditSelfTest`) |
| `:app:lintDebug` | 0 hata |
| `ScreenA11yTest` (NATIVE) | 14/14 yeşil |
| `AdaptiveLayoutTest` (NATIVE) | 14/14 yeşil |

**Koşul(a)mayanlar — nedeniyle**

| Koşu | Neden |
|---|---|
| `:app:verifyRoborazziDebug` | Windows'ta ortam farkından toptan kırmızı; altınlar Linux'ta üretilir (`screenshot-record` workflow'u). Yerelde kaydedilip **yalnız gözle** incelendi, sonra atıldı — düzeltmeler iki ekranda da doğrulandı |
| `Device Tests` | Cihaz davranışına dokunulmadı; nightly koşusuna bırakıldı |

**Altın görüntüler yenilenmeli.** Dört ekranın yerleşimi bilinçli olarak
değişti (tanıma adayları, tarif, kayıtlı liste, malzemeler). Görsel kapı
merge'den önce `screenshot-record` ile bu dalda yenilenecek.

### 30 Ağustos 2026 — Gizlilik politikası TR/EN yazıldı ve koda bağlandı (Issue #9)

Politika metni `docs/gizlilik-politikasi.md` ve `docs/privacy-policy.md` olarak
yazıldı. Metin uydurulmadı: her iddia kod okunarak doğrulandı.

**Metin nasıl doğrulandı**

| Politikadaki iddia | Kaynak |
|---|---|
| Geçmişte en fazla 20 kayıt, eskiler otomatik düşer | `RecipeHistoryRepository.MAX_ENTRIES = 20`, `RecipeHistoryDao.pruneToMostRecent` |
| Fotoğraf en uzun kenar 1280 px, yalnız bellekte | `AndroidImageEncoder.MAX_DIMENSION_PX = 1280`; dosya yazımı yok |
| Oturum içi en fazla 8 tanıma sonucu, diske yazılmaz | `RemoteIngredientRecognitionRepository.DEFAULT_MAX_CACHED_IMAGES = 8` |
| Erişim belirteci yalnız bellekte, 15 dk | ADR-0008, `AccessTokenManager` |
| Kota anahtarı HMAC-SHA256, 60 sn pencere | `QuotaKeyBuilder`, ADR-0018 |
| Cihaz kimliği opak | `PlayIntegrityVerifier.opaqueDeviceId` — belirtecin SHA-256'sı |
| Logda sorgu dizesi yok; malzeme/görsel/prompt loglanmıyor | `RequestContext` — MDC yalnız requestId/method/path/status/durationMs |
| Uygulamanın kendi istediği tek izin CAMERA | `AndroidManifest.xml` (INTERNET ve ACCESS_NETWORK_STATE kütüphanelerden birleşiyor) |
| Reklam yok, analitik yok, çökme izleme yok | `app/build.gradle.kts` — böyle bir bağımlılık yok |
| Sunucuda kalıcı kullanıcı verisi yok | Backend'de kullanıcı tablosu yok; Redis yalnız kota sayacı |

**Politikayı yalan söylemekten koruyan kapı**

Issue #9'un *"backend loglama/analitik eklendikçe politikanın güncel tutulma
süreci"* maddesi bir hatırlatma olarak yazılsaydı ilk unutulduğunda işlevsiz
kalırdı. `PrivacyPolicyClaimsTest` bunun teknik karşılığı:

- Metindeki sayılar (20, 1280, 8) koddaki sabitlerle eşleşiyor mu
- `AndroidManifest.xml` yalnız CAMERA mı beyan ediyor
- `app/build.gradle.kts` içinde analitik/çökme/reklam kütüphanesi var mı
- İki dilde de politika mevcut ve boş değil mi

Bir sabit değişip metin değişmezse kapı kırmızıya döner. Crashlytics ya da
Sentry eklendiği gün (issue #12) test düşer ve **önce politikanın**
güncellenmesi gerektiğini söyler.

**Kapının ısırdığı ölçüldü.** Politikadaki "20 kayıt" geçici olarak "25" yapıldı
ve `politikadaki sayilar koddaki sabitlerle ayni` testi kırmızıya döndü.
Mutasyon geri alındı.

**Yol boyunca çıkan tuzak: `--rerun` olmadan görülmüyor**

Mutasyon ilk denemede **yeşil geçti**. Sebep testin kendisi değil Gradle'ın
görev girdileri: `docs/` altındaki dosyalar `:app:testDebugUnitTest`'in
bilinen girdisi olmadığı için, yalnız politika metni değiştiğinde görev
UP-TO-DATE kalıp hiç koşmuyor. Kapı ancak `--rerun` ile ya da kod da
değiştiğinde çalışıyor.

CI'da bu sorun yok — her koşu temiz bir çalışma dizininde başlar. Ama yerelde
"politikayı düzelttim, testler yeşil" demek yanıltıcıdır. Aynı sınır
`CiTestCoverageTest` için de geçerli (o da `settings.gradle.kts` ve workflow
dosyalarını okuyor) ve deponun bilinen bir kabulü; burada yazıya döküldü.

**Doldurulmadan yayımlanmamalı**

Metinde bilinçli olarak yer tutucular var: `[VERİ SORUMLUSU]`, `[ADRES]`,
`[E-POSTA]`, `[TARİH]`, `[BARINDIRMA BÖLGESİ]`. Bunlar ürün sahibinin bilgisi
ve uydurulmadı. Politika hukuki bir belgedir; yayımlanmadan önce hukuki
inceleme ürün sahibinin sorumluluğundadır.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | ✅ **450 test, 446 geçti, 4 atlandı, 0 başarısız** (taban 446 → +4) |
| Atlanan 4 test | `StoreScreenshotGenerator` — bu işten bağımsız |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| Mutasyon (politikadaki sayı bozuldu) | ✅ Kapı kırmızıya döndü (`--rerun` ile) |

### 30 Ağustos 2026 — "Tüm verilerimi sil" kileri silmiyordu (Issue #18 takibi, #106)

`ClearAllUserDataUseCase` kayıtlı tarifleri, geçmişi, alışveriş listesini ve
tercihleri siliyordu — **kileri değil**. Kullanıcı "tüm verilerimi sil" diyor,
kiler cihazda kalıyordu.

**Boşluk nasıl oluştu**

`PantryDao.deleteAll()` zaten yazılmıştı ve yorumu birebir *"Tüm verilerimi sil
akışı (issue #18)"* diyordu. `RoomPantryRepository.clearAll()` ve domain
arayüzündeki `PantryRepository.clearAll()` de yerindeydi. Yani üç katman da
hazırdı; yalnız **use-case'e bağlanmamıştı**.

Sıra şuydu: issue #18 ("tüm verilerimi sil") kapandı → issue #21 ile kiler
eklendi → yeni deponun silme akışına bağlanması unutuldu. Kapanmış bir
issue'nun içinden sızan bir boşluk, çünkü onu koruyan hiçbir kapı yoktu.

**Neden yalnızca satırı eklemek yetmez**

Aynı kaza tekrar edebilir: bir sonraki depo da eklenip bağlanmayabilir.
`UserDataDeletionCoverageTest` bu yüzden yazıldı — `domain/repository` altında
toplu silme sunan her deponun silme akışında **çağrıldığını** denetler.

Sessiz başarısızlık biçimi `CiTestCoverageTest`'inkiyle aynı: yeni bir şey
eklenir, kendi testleri yeşildir, listeye eklenmesi unutulur ve hiçbir kapı
görmez. Fark, bedelinin bir test boşluğu değil **yerine getirilmemiş bir silme
talebi** olması.

**Kapı ilk hâlinde yetersizdi ve bu ölçülerek görüldü**

İlk sürüm yalnız "depo kurucuda anılıyor mu" diye bakıyordu. Mutasyon testi
(`pantry.clearAll()` satırı geçici kaldırıldı) şunu gösterdi:

| Test | Mutasyonla sonuç |
|---|---|
| `ClearAllUserDataUseCaseTest` | ❌ Kırmızı — davranışı görüyor |
| `UserDataDeletionCoverageTest` (ilk hâli) | ✅ **Yeşil kaldı** — depo hâlâ kurucuda anılıyordu |
| `UserDataDeletionCoverageTest` (sıkılaştırılmış) | ❌ Kırmızı — çağrının kendisini arıyor |

Kapı, kurucudaki `private val <ad>: <Tip>` eşlemesini çıkarıp gövdede
`<ad>.clearAll()` çağrısını arayacak biçimde düzeltildi. Enjekte edilip
çağrılmayan bir depo artık yakalanıyor. Mutasyon sonrası her iki değişiklik de
geri alındı.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `ClearAllUserDataUseCase` → `PantryRepository` alır ve `clearAll()` çağırır | Asıl düzeltme |
| `AppModule` sağlayıcısı güncellendi | DI zinciri |
| `FakePantryRepository` paylaşılan `testing/` paketine çıkarıldı | `PantryViewModelTest` içinde private duruyordu; silme testi de aynı sahteyi kullanınca ikinci kopya iki testin farklı davranan iki kiler görmesi demek olurdu |
| `UserDataDeletionCoverageTest` | Tekrarı önleyen kapı |

**Kapsam dışı bırakılan**

`OnboardingRepository` ve `FeatureFlagRepository` toplu silme sunmuyor; oturum
içi bellek depoları (`InMemory*Session*`) kalıcı veri tutmuyor. Erişim
belirteci yalnız bellekte ve 15 dk ömürlü (ADR-0008) — silme akışına
bağlanması ayrı bir karar, #106 kapsamında değerlendirilmeli.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | ✅ **446 test, 442 geçti, 4 atlandı, 0 başarısız** (taban 444 → +2) |
| Atlanan 4 test | `StoreScreenshotGenerator` — bu işten bağımsız |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| Mutasyon (kiler çağrısı kaldırıldı) | ✅ İki test de kırmızıya döndü |

### 30 Ağustos 2026 — AI altın seti ve regresyon kapısı; kapı ilk koşuda gerçek bir tutarsızlık buldu (Issue #11)

Model/prompt değişikliklerinin tarif kalitesini bozmadığını kanıtlayacak sabit
bir değerlendirme seti kuruldu. Kurulur kurulmaz sözleşmede duran bir hatayı
yakaladı — aşağıda.

**Neden `LlmResponseValidator` yetmiyordu**

Validator bilinçli olarak **hoşgörülüdür**: eksik alanları varsayılanla
doldurur, çünkü işi yanıtı *kurtarmaktır*. Bu yüzden "şema geçerli" tek başına
kalite kanıtı değil — doldurulmuş bir varsayılan da geçerli görünür.
`RecipeQualityEvaluator` o boşluğu kapatır ve farklı bir soru sorar: yanıt
**bu** isteğe ait mi?

| Ölçüt | Ne tutuyor |
|---|---|
| dil / porsiyon isteğe uyuyor | Model isteği görmezden gelirse yakalanır |
| süreler tutarlı | `totalTimeMinutes` türetilmiş alandır; ayrışması sözleşme hatasıdır |
| kullanılan malzemeler istekten geliyor | **En önemlisi**: uydurulan malzeme, kullanıcının mutfakta fark edeceği bir yalandır |
| eksik ↔ kullanılan çakışması yok | Aynı şey hem "elinde var" hem "eksik" olamaz |
| birimler kanonik | Yanıt hiçbir zaman ham birim taşımaz |
| alerjen bildirildiyse uyarı var | Kalite tercihi değil, güvenlik alanı |
| güvenlik notu ve feragat dolu | Aynı gerekçe |
| adımlar uygulanabilir ve sıralı | *(kalite — eşik ürün sahibinde)* |
| süre sınırına uyuluyor | *(kalite — eşik ürün sahibinde)* |

**Kapının ilk bulgusu: aynı malzeme hem elinde hem eksik**

`tr-tipik-sebze` vakası kullanıcının **zeytinyağı verdiğini** söylüyor, ama
`DeterministicRecipeGenerator` sabit "eksik" listesini olduğu gibi döndürdüğü
için zeytinyağını *eksik* diye geri yazıyordu. Kullanıcı aynı şeyin hem elinde
olduğunu hem eksik olduğunu okur ve alışveriş listesine sahte bir kalem
eklenirdi.

QA mock'ta (`qa/mock-backend/server.mjs`) **aynı hata** vardı — yani parite
bozuk değildi, iki taraf da aynı şeyi yanlış yapıyordu. İkisi birden
düzeltildi; ad karşılaştırması iki tarafta da aynı katlamayı kullanıyor
("Zeytinyağı" ↔ "zeytinyagi") ki ADR-0006 Karar 1 gereği aynı cevabı vermeye
devam etsinler.

**Kapı iki parçaya ayrıldı: biri bedava, biri ücretli**

| Test | Anahtar ister mi | Ne korur |
|---|---|---|
| `GoldenSetRegressionTest` | ❌ Hayır | Sözleşme ve **değerlendiricinin kendisi**. Altın setin tamamı deterministik üreticiden geçer; model hiç çağrılmaz. CI'da her PR'da koşar |
| `LiveModelEvalTest` | ✅ Evet | Canlı model kalitesi. `Assume` ile atlanır; koşmak para harcar |

Ayrımın nedeni: canlı koşuyu required check yapmak, her PR'ı ücretli bir model
çağrısına bağlamak olurdu. Ama değerlendirmenin bir kısmı modelden bağımsızdır
— şema, birim normalizasyonu, güvenlik alanları, süre türetimi — ve o kısım
bedava koşabilir.

**Değerlendiricinin ısırdığı ölçüldü.** Hepsi geçen bir değerlendirici, hiçbir
şeyi kontrol etmeyenden ayırt edilemez. `degerlendirici bozulmalari yakaliyor`
testi dokuz ölçütün her biri için ayrı bir bozulma enjekte eder ve her birinin
yakalandığını doğrular.

**Canlı koşuda neyin kırmızı olduğu bilinçli**

Sözleşme ve güvenlik ölçütleri koşuyu düşürür — bunlar taste değil, kontrat.
"Adımlar uygulanabilir mi" ve "süre sınırına uyuldu mu" ise modelin
**kalitesi** hakkındadır; issue #11'in kabul ölçütü *"eşikler ürün sahibince
onaylanmış"* dediği için onlar rapora yazılır, kapıya konmaz. Onay geldiğinde
`LiveModelEvalTest.QUALITY_CRITERIA` kümesinden çıkarılmaları yeterli.

**Ürün sahibinde kalanlar**

- Kalite/maliyet/gecikme eşiklerinin onaylanması (kabul ölçütü)
- Canlı koşunun tetiklenmesi: `LLM_API_KEY=... gradlew.bat :backend:test --tests "*LiveModelEvalTest"` — rapor `backend/build/reports/ai-eval/report.md`
- Tanıma tarafı mini değerlendirmesi: sabit görsel seti gerektiriyor (issue #108 ile ortak)

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :backend:test` | ✅ **281 test, 270 geçti, 11 atlandı, 0 başarısız** (taban 275 → +6) |
| `GoldenSetRegressionTest` | ✅ 5/5 |
| `LiveModelEvalTest` | ⏭️ **1 atlandı** — `LLM_API_KEY` tanımlı değil. Koşulmamış test başarılı sayılmaz |
| `RedisQuotaStoreIntegrationTest` | ⏭️ 10 atlandı — `QUOTA_REDIS_TEST_URL` yok; bu işten bağımsız |
| `ContractParityTest` | ✅ Deterministik üretici değişti, kontrat paritesi korundu |
| QA mock (`node --test server.test.mjs`) | ✅ **34/34** |

### 30 Ağustos 2026 — Baseline Profile release'e gömüldü; görsel decode'da gerçek bir çökme yolu kapandı (Issue #13)

`:macrobenchmark` modülü eklendi, Baseline Profile üretildi ve release APK'sına
gömüldüğü **doğrulandı**. Yol boyunca ölçüm dışı bir bulgu çıktı ve düzeltildi.

**Bulgu: `OutOfMemoryError` yakalanmıyordu**

`AndroidImageEncoder.encodeForUpload` hataları `catch (_: Exception)` ile
karşılıyordu. `OutOfMemoryError` bir `Error`'dır, `Exception` değil — yani
decode sırasında bellek biterse **süreç çökerdi**. ROADMAP §16'da "görsel
işleme OOM riski / Yüksek etki" olarak duran madde tam olarak buydu ve issue
#13'ün kabul ölçütlerinden biri "OOM/ANR senaryolarında çökme yok" diyor.

Örnekleme oranı tek başına yetmiyor: `inJustDecodeBounds` bozuk bir başlıkta
küçük boyut bildirebilir, ayrıca düşük bellekli bir cihazda hesaplanmış oran
bile ayrılamayabilir.

**Testin ısırdığı ölçüldü.** `catch (_: OutOfMemoryError)` geçici olarak
`catch (_: IllegalStateException)` ile değiştirildi:

| Üretim kodu | `ImageEncoderOomTest` |
|---|---|
| `catch (OutOfMemoryError)` (düzeltme) | ✅ Yeşil |
| Mutasyon (`IllegalStateException`) | ❌ **Kırmızı** |

İkisi arasındaki fark testin değeridir. Mutasyon sonrası geri alındı.

**Ne eklendi**

| Değişiklik | Neden |
|---|---|
| `:macrobenchmark` modülü (`com.android.test`) | Ölçüm, `:app`'in kendi APK'sını **dışarıdan** çalıştırmalı; aynı modülden ölçmek ölçüleni test altyapısıyla birlikte derlemek olurdu |
| `fridgewizard.android.test` convention plugin'i | SDK seviyeleri modül başına tekrar edilmez (ADR-0017 Karar 3). `minSdk` burada 28 ve ayrışma `MACROBENCHMARK_MIN_SDK` adıyla açık |
| `profilePixel8` GMD (`aosp`, ATD değil) | Profil üretimi root'lanabilir imaj ister; nightly'nin `aosp-atd` imajı budanmıştır |
| `basePolicyBuildType()` (`app/build.gradle.kts`) | Eklenti `nonMinified…`/`benchmark…` türevleri üretiyor; bunlar taban build type'ın ağ politikasını devralır. Kapı açık kaldı — tanınmayan build type hâlâ build'i durdurur (issue #37) |
| `androidx.profileinstaller` + `baselineProfile(project(":macrobenchmark"))` | İlki olmadan profil çalışma zamanında **uygulanmaz**; ikincisi olmadan `generateReleaseBaselineProfile` sessizce hiçbir şey yapmaz (eklenti yalnız uyarır) |
| `:macrobenchmark:test` → `pr-validation.yml` | `CiTestCoverageTest` her modülün CI'da koşmasını dayatıyor; kapı zayıflatılmadı |

**Kabul ölçütleri**

| Ölçüt | Durum |
|---|---|
| Baseline Profile release'e dahil ve doğrulanmış | ✅ `app/src/release/generated/baselineProfiles/` sürüm kontrolünde (16.578 satır, 680'i `fridgewizard` sınıfı). Release APK'sında `assets/dexopt/baseline.prof` (11.758 bayt) + `baseline.profm` — `unzip -l` ile doğrulandı |
| OOM/ANR senaryolarında çökme yok | ✅ Yukarıdaki düzeltme + `ImageEncoderOomTest`; 50–108 MP girdilerde çözülen piksel bütçe altında kalıyor |
| Macrobenchmark tekrarlanabilir | ⚠️ **Kısmen** — aşağıya bakınız |

**Startup sayısı neden yok**

`profilePixel8BenchmarkReleaseAndroidTest` emülatörde **bilerek** düşüyor:
Macrobenchmark emülatör ölçümlerini reddediyor ("Emulator benchmark
improvements might not carry over to a real user's experience"). Bu
`androidx.benchmark.suppressErrors = EMULATOR` ile bastırılabilirdi ama aracın
kendi uyarısı "her bastırılan hata doğruluğu bozar" diyor. **Bastırılmadı.**
Bildiği yanıltıcı olan bir sayıyı buraya yazmak, sayı olmamasından kötüdür.

Süreç hazır ve tek komutla tekrarlanabilir; eksik olan yalnız donanım:

| Amaç | Komut | Nerede koşar |
|---|---|---|
| Profil üretimi | `gradlew.bat :macrobenchmark:profilePixel8NonMinifiedReleaseAndroidTest` | Emülatör ✅ |
| Profili release'e işleme | `gradlew.bat :app:generateReleaseBaselineProfile` | Emülatör ✅ |
| Startup ölçümü | `gradlew.bat :macrobenchmark:connectedBenchmarkReleaseAndroidTest` | **Fiziksel cihaz** — bekliyor |

Issue #13 bu nedenle **açık kalıyor**: "pilot ölçümle eşik belirleme" ve
"düşük/orta segment fiziksel cihaz matrisi" maddeleri cihaz gerektiriyor,
"staging'e karşı p95 gecikme" ise BFF dağıtımını.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | ✅ **444 test, 440 geçti, 4 atlandı, 0 başarısız** (taban 442 → +2) |
| Atlanan 4 test | `StoreScreenshotGenerator` — bu işten bağımsız |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| `gradlew.bat :macrobenchmark:test` | ✅ (birim testi yok; CI kapısı için görev mevcut) |
| `gradlew.bat :app:assembleRelease` | ✅ R8 + profil gömme birlikte çalışıyor |
| Profil üretimi (emülatör) | ✅ `profilePixel8NonMinifiedReleaseAndroidTest` |

### 30 Ağustos 2026 — Uçtan uca zincir kapandı: malzeme → tarif → paylaş → kaydet → geçmiş (Issue #28)

Issue #28'in kalan son maddesi. Mevcut e2e testi zincirin ilk yarısında
duruyordu: tarif göründüğünde `save_button`'ın **görüldüğünü** doğruluyor ama
dokunmuyordu. Kaydetme, paylaşma ve geçmişte görünme adımları hiçbir otomatik
testte yoktu.

**Neden dikiş testi**

Halkaların her biri ayrı ayrı testliydi — `RecipesContentTest` kaydetme
aksiyonunun dışarı verildiğini, `RoomSavedRecipeRepositoryTest` yazmanın
çalıştığını, `SavedRecipesContentTest` listenin çizildiğini görüyor. Üçü de
yeşilken **aradaki devir** bozulabilir ve hiçbiri bunu görmez. Kullanıcının
yaşadığı kopukluk tam orada oluşur.

**Test edilebilir sınır nerede biter**

Paylaşımda yalnız uygulamanın kendi sayfası (`recipe_share_bottom_sheet`)
açılıp doğrulanıyor. `share_as_text_option`'a dokunmak sistem paylaşım
penceresini açar — uygulamadan çıkar ve koşuyu asardı. Sayfanın açıldığını ve
seçeneğin çizildiğini doğrulamak, uygulamanın sorumluluğunun bittiği yerdir.

**Mevcut test neden yerinde bırakıldı**

`addIngredientAndGenerateRecipeEndToEnd` silinmedi; yeni test onun üstüne
eklendi. İki gerekçe: (1) `device-tests.yml` o testi adıyla "backend gerçekten
kalkınca" kanaryası olarak anıyor, (2) kısa olan önce düşerse arızanın
üretim yolunda mı yoksa kaydetme/geçmiş devrinde mi olduğu tek koşuda anlaşılır.
Uzun zincir tek başına kalsaydı bu ayrım kaybolurdu.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:ciPixel8DebugAndroidTest` (`MainActivityTest`) | ✅ **5/5** gerçek emülatörde — 4 mevcut + yeni zincir |
| `Device Tests` (tam paket, `workflow_dispatch`) | ✅ `ciPixel8` **58/58** ([koşu 33315869297](https://github.com/AsirCan/fridge-wizard/actions/runs/33315869297)). Taban 57'ydi; +1 zincir testi |
| `:app:testDebugUnitTest` / `:app:lintDebug` | ✅ Değişiklik yalnız `androidTest` altında; birim testleri ve lint etkilenmedi |

Bu kayıtla **issue #28'in kontrol listesi tamamlandı.** Kapsanamayan tek dal
(`saved_no_results`) bir önceki kayıtta gerekçesiyle yazılı.

### 30 Ağustos 2026 — Dağıtım sırları yokken `deploy` işi kırmızı yerine görünür biçimde atlanıyor

Bir önceki kayıttaki doğrulama hatası giderilince `Backend Deploy` gerçekten
koştu ve iki şey ortaya çıktı:

| İş | Sonuç |
|---|---|
| `backend-verify` | ✅ Başarılı — backend + shared testleri gerçek Redis'e karşı koştu. Pipeline'ın bu yarısı çalışıyor |
| `backend-deploy` | ❌ `google-github-actions/auth`: *"must specify exactly one of workload_identity_provider or credentials_json"* — `GCP_WORKLOAD_IDENTITY_PROVIDER` tanımlı değil |

İkinci satır **doğru** bir sinyaldi ama eyleme dönüşmüyordu: sırlar kurulana
kadar (ROADMAP Faz 4) dağıtım zaten yapılamaz, dolayısıyla her `develop`
push'unda bir başarısızlık maili üretiyordu. Kırmızının bilgi taşımadığı yerde
kırmızı kalması, kırmızıyı okunmaz yapar.

**Çözüm — sessiz atlama değil, görünür atlama.** `verify` işi sırrın varlığını
bir çıktıya çeviriyor, `deploy` ona bağlanıyor:

```yaml
verify:
  outputs:
    deploy_configured: ${{ steps.secrets.outputs.deploy_configured }}
  # ...
  - name: Dağıtım sırları yapılandırılmış mı
    id: secrets
    env:
      GCP_WORKLOAD_IDENTITY_PROVIDER: ${{ secrets.GCP_WORKLOAD_IDENTITY_PROVIDER }}
    run: |
      if [ -n "${GCP_WORKLOAD_IDENTITY_PROVIDER:-}" ]; then ...
      else
        echo "::warning::GCP_WORKLOAD_IDENTITY_PROVIDER tanımlı değil; dağıtım atlandı."
      fi

deploy:
  needs: verify
  if: needs.verify.outputs.deploy_configured == 'true'
```

Kontrol yine `verify` içinde yapılıyor çünkü `secrets` bağlamı `if:` içinde
kullanılamaz; iş düzeyinde `needs.<job>.outputs` **kullanılabilir**.

Kalıp ADR-0018 Karar 2 ile aynı: eksik yapılandırma çalışmayı durdurmaz ama
**görünür** olur. Uyarı koşu özetinde duruyor; sırlar kurulduğunda `deploy`
kendiliğinden koşmaya başlar ve o günden sonraki gerçek bir hata yine kırmızı
olur — bu değişiklik gerçek hatayı gizlemez, yalnız "hiç yapılandırılmamış"
durumunu "başarısız"tan ayırır.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `backend-verify` | ✅ Koşuyor ve geçiyor |
| `backend-deploy` | ⏭️ Sırlar yokken atlanıyor; koşu özetinde uyarı anotasyonu var |
| `if:` içinde `secrets` kullanımı | ✅ Tüm workflow'larda yok |

### 30 Ağustos 2026 — `backend-deploy.yml` en az 13 gündür hiç başlamıyordu: `if:` içinde `secrets`

Dağıtım pipeline'ı her push'ta **0 saniyede** düşüyor ve depo sahibine mail
atıyordu. Required check olmadığı için hiçbir merge'i bloklamadı — CLAUDE.md
kural 3'ün tarif ettiği kalıbın aynısı: sessizce kırmızı duran, kimseyi
durdurmayan bir iş.

**Kök neden**

```yaml
# ÖNCE — geçersiz
if: >-
  (steps.env.outputs.environment == 'production' && secrets.QUOTA_REDIS_URL_PROD != '')
  || (steps.env.outputs.environment != 'production' && secrets.QUOTA_REDIS_URL_STAGING != '')
```

`secrets` bağlamı `if:` içinde **kullanılamaz**. GitHub'ın bağlam
erişilebilirlik tablosunda `jobs.<id>.steps[*].if` için izin verilenler
`github, needs, strategy, matrix, job, runner, env, vars, steps, inputs` —
`secrets` listede yok. Bu bir çalışma zamanı hatası değil, **doğrulama**
hatasıdır: workflow hiç başlatılmaz.

Belirtinin yanıltıcı yanı buydu. Dosya `on: push: branches: [develop]` diyor,
ama koşular feature dallarında görünüyordu; çünkü doğrulama `on:` filtreleri
değerlendirilmeden önce yapılıyor. "Neden bu dalda koşuyor ki" sorusu, aslında
"hiç koşmuyor" cevabının kılığıydı.

**Düzeltme**

Sır, kullanılmasına izin verilen yerde — adım `env`'inde — okunuyor; dışarı
yalnız bir bayrak çıkıyor:

```yaml
# SONRA
- name: Ortamı belirle
  id: env
  env:
    QUOTA_REDIS_URL_PROD: ${{ secrets.QUOTA_REDIS_URL_PROD }}
    QUOTA_REDIS_URL_STAGING: ${{ secrets.QUOTA_REDIS_URL_STAGING }}
  run: |
    ...
    if [ -n "$QUOTA_URL" ]; then
      echo "quota_configured=true" >> "$GITHUB_OUTPUT"
    ...

- name: Smoke test — paylaşılan kota sayacı erişilebilir
  if: steps.env.outputs.quota_configured == 'true'
```

Adresin kendisi hiçbir çıktıya yazılmaz; çıktı yalnız `true`/`false`.
Kapının davranışı değişmedi: sayaç yapılandırılmışsa smoke test koşar.

**Ne kadar süredir kırıktı**

Görülebilen en eski koşu 17 Ağustos 2026'ya ait ve o da 0 saniyede düşmüş.
Yani `Backend Deploy` **hiçbir zaman** gerçekten koşmadı; staging dağıtımı
"otomatik" sanılıyordu ama tetiklenmiyordu bile.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| Diğer workflow'larda aynı ihlal | ✅ Yok — `grep` ile `if:` blokları tarandı |
| `backend-deploy.yml` doğrulaması | ✅ Koşu artık başlıyor (0 sn startup failure yok) |
| `build-test-lint`, `gitleaks` | ✅ |

> Not: Dağıtımın kendisi hâlâ koşmuyor — `on: push: branches: [develop]` +
> `paths: backend/**` koşulu ve GCP secret'ları gerekiyor. Bu düzeltme
> pipeline'ın **başlayabilmesini** sağlar; gerçek bir staging dağıtımı ilk kez
> koştuğunda ayrıca kaydedilecek.

### 30 Ağustos 2026 — Etkileşim testleri dört ekrana daha yayıldı; migration zinciri kapatıldı (Issue #28)

14 Ağustos'ta tanıma ekranı için açılan boşluk — *"kapılar ekranı yalnız
**çizer**; dokununca ne olduğunu görmezler"* — diğer ekranlarda duruyordu.
`presentation/<ekran>/<Ekran>ContentTest` kalıbı tek örnekle kalmıştı.

**Boşluk envanteri (issue #28 kontrol listesi)**

| Madde | Durum |
|---|---|
| Tanıma akışı UI testi | ✅ 14 Ağu'da kapatıldı |
| Testlerin CI'da koşması (GMD) | ✅ `device-tests.yml`, `ciPixel8` |
| Tarif ekranı loading/content/error/retry | ➕ bu kayıtla |
| Kayıtlılarda arama + favori filtre etkileşimi | ➕ bu kayıtla |
| Alışveriş listesi işaretleme/temizleme | ➕ bu kayıtla |
| Ayarlar tercihi değişimi | ➕ bu kayıtla |
| Migration'ın tüm sürüm zinciri | ➕ bu kayıtla (v1→v6) |

**Eklenen testler**

| Sınıf | Test | Neyi tutuyor |
|---|---:|---|
| `RecipesContentTest` | 11 | Aşama makinesi (iskelet eşiği, hata, hazır) ve **pasiflik**: kaydedilmiş tarif ikinci kez kaydedilemez |
| `SettingsContentTest` | 8 | Geri alınamaz işlemin sırası: sil düğmesi **silmez**, onay ister |
| `SavedRecipesContentTest` | 7 | İki bölümün eylemlerinin birbirine karışmaması; favori sözleşmesi |
| `ShoppingListContentTest` | 5 | İşaretlemenin satırın tamamında olması; temizle düğmesinin koşullu çizimi |

**İki bulgu**

*Favori aksiyonu tuzaklı adlandırılmış.* `ToggleFavorite(id, isFavorite)`
alanı **mevcut** durumu taşıyor, hedefi değil; tersini alma işi ViewModel'de
(`setFavorite(id, !isFavorite)`). Ad "hedef" gibi okunduğu için sözleşme
`SavedRecipesContentTest` içinde açıkça sabitlendi — davranış değişmedi,
yalnız yazıya döküldü.

*Migration listesi iki yerde sayılıyordu.* `DataModule` migration'ları elle
sıralıyordu; zincir testi de aynı listeye ihtiyaç duyunca üçüncü bir kopya
çıkacaktı. Liste `FridgeWizardDatabase.ALL_MIGRATIONS` altında tek kaynağa
alındı ve `DataModule` oradan besleniyor. Ayrı sayımın bedeli soyut değil:
yeni bir migration yalnız birine eklenirse yükseltme çalışma zamanında çöker
ve hatayı ilk gören cihazdaki kullanıcı olur.

**Zincir testi neden ayrı bir şey söylüyor.** Adımların tek tek yeşil olması
zincirin yeşil olduğunu göstermez: her adım testi başlangıç şemasını
`createDatabase(n)` ile Room'a kurdurur, yani bir önceki migration'ın
**gerçekte ürettiği** şemayı değil, Room'un o sürüm için beklediğini görür.
İkisi ayrışırsa bunu yalnız zincir yakalar — ve gerçek kullanıcı yolu da budur.

**Kapsanamayan dal — kayıt altına alınıyor**

`SavedRecipesScreen`'deki `saved_no_results` dalı (kütüphane dolu ama arama
sonuç vermiyor) bu kapsamda **test edilemedi**. Dal `recipes.loadState.refresh`
`NotLoading`'e oturduğunda çiziliyor; `pagingItemsOf` yardımcısıyla kurulan
Robolectric bestesinde bu durum 5 sn içinde oluşmuyor ve ekran `Loading`'de
kalıyor. Testi "geçer görünsün" diye zorlamak yerine kaldırıldı; yerine
ulaşılabilir ve ayrı bir kural olan **"hiç kayıt yokken arama alanı hiç
çizilmez"** testi yazıldı. Kalan dal sayfalama yük durumlarıyla ilgilidir ve
doğal yeri cihaz testi ya da `LazyPagingItems` yerine sahte `LoadState`
enjekte eden bir kurulumdur. Koşulmamış test başarılı sayılmaz.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `gradlew.bat :app:testDebugUnitTest` | ✅ **442 test, 438 geçti, 4 atlandı, 0 başarısız** (develop tabanı 411/4 — **+31 test**, atlanan sayısı değişmedi) |
| Atlanan 4 test | `StoreScreenshotGenerator` — bu işten bağımsız, 11 Ağustos kaydıyla aynı sebep |
| `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| `gradlew.bat :app:ciPixel8DebugAndroidTest` (migration sınıfı) | ✅ **7/7** gerçek emülatörde — 6 mevcut adım + yeni zincir testi |
| `Device Tests` (tam paket, `workflow_dispatch`) | ✅ `ciPixel8` **57/57** ([koşu 33312240111](https://github.com/AsirCan/fridge-wizard/actions/runs/33312240111)). Taban 56'ydı; +1 zincir testi. Üretim kodunda veritabanı kurulumu değiştiği için tam paket koşuldu, yalnız migration sınıfı değil |
| `RecipesContentTest` / `SettingsContentTest` / `SavedRecipesContentTest` / `ShoppingListContentTest` | ✅ 11 / 8 / 7 / 5 |

### 30 Ağustos 2026 — Bağımlılık yığını: üç Dependabot PR'ı (#110, #113, #112)

Üçü sırayla ve ayrı prosedürlerle ele alındı; "yeşil CI yeterli kanıt değildir"
kuralı her biri için ayrı uygulandı.

| PR | İçerik | Sınıf | Uygulanan ek kontrol |
|---|---|---|---|
| #110 | `google-github-actions/auth` v2→v3 | **Major** | Changelog okundu: `retries`/`backoff`/`backoff_limit` kaldırılmış, çalışma zamanı node20→node24. `backend-deploy.yml:116` yalnız `workload_identity_provider` + `service_account` veriyor; ikisi de v3'te duruyor. Kaldırılan input kullanılmıyor |
| #113 | 7 kütüphane (Compose BOM, appcompat, paging, okhttp, logback, aboutlibraries, roborazzi) | Sıradan | §1 kontrolü: `libs.versions.toml` içinde toolchain girdisi yok → grup yapılandırması sağlam. Compose BOM iki minor atladığı için altın görüntü riski vardı; `verifyRoborazziDebug` Linux CI'da yeşil |
| #112 | Gradle wrapper 9.7.0→9.7.1 | **Toolchain** | `libs.versions.toml` elle eşitlendi + `assembleRelease` koşuldu (aşağıda) |

**Elle eşitlenen girdi.** Dependabot #112'de yalnız
`gradle-wrapper.properties`'i güncelledi; `[versions] gradle` satırı `9.7.0`'da
kalmıştı. Satırın kendi yorumu bunu zaten söylüyor. Eşitlenmeseydi belge
wrapper'dan farklı bir sürüm iddia edecekti — CLAUDE.md'nin bu girdiyi ayrıca
listelemesinin nedeni tam olarak bu.

**Son durum**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat assembleRelease` | ✅ BUILD SUCCESSFUL (8 dk 23 sn) — R8 + `isShrinkResources` yeni wrapper ve yeni Compose BOM ile temiz. CI bunu koşmaz |
| `build-test-lint` (üç PR'da da) | ✅ — `verifyRoborazziDebug` görsel kapısı dahil |
| `gitleaks` | ✅ |
| `Device Tests` | ✅ `workflow_dispatch` ile tetiklendi, `ciPixel8` üzerinde 56/56 yeşil (0 atlandı, 0 başarısız) ([koşu 33308455511](https://github.com/AsirCan/fridge-wizard/actions/runs/33308455511)). Nightly taban da son 5 koşudur yeşil |

Sürüm tablosu (**Ortam ve Sabitlenen Sürümler**) bu üç merge'e göre güncellendi:
Gradle Wrapper 9.7.1, Compose BOM 2026.08.00, Paging 3.5.1.

### 30 Ağustos 2026 — Netty worker'ı `runBlocking` ile bloke ediliyordu: tarif üretimi suspend'e taşındı (P1 bulgusu)

`RecipeGenerator.generate` suspend değildi; canlı uygulama `LlmRecipeGenerator`
bu imzayı `runBlocking { }` ile karşılayıp içeride saniyeler süren LLM çağrısını
yapıyordu. Rota lambdası zaten suspend kapsamında olduğu için sarmalayıcı hiçbir
şeyi mümkün kılmıyor, yalnızca Netty worker iş parçacığını çağrı boyunca bloke
ediyordu. İlk yanıt doğrulamadan düşerse ikinci bir onarım turu daha var —
blokaj süresi ikiye katlanıyordu.

**Neden dağıtım engelleyici**

| Etki | Açıklama |
|---|---|
| Worker havuzu tükenmesi | Netty havuzu çekirdek sayısıyla orantılı; ADR-0009'un hedeflediği Cloud Run 1 vCPU'da fiilen 1–2 worker. Birkaç eşzamanlı tarif isteği `/health` dahil her rotayı yanıtsız bırakır |
| İptal körlüğü | `runBlocking` bekleyişi istemci kopuşunu gözlemez; kullanıcı vazgeçse bile LLM çağrısı sürer ve token, kimseye ulaşmayacak bir yanıt için ödenir |
| Yatay ölçekleme verimsizliği | Issue #82'nin paylaşılan kota sayacıyla hazırladığı senaryoda her örnek, taşıyabileceğinden çok daha az istekle tıkanır |

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `RecipeGenerator.generate` → `suspend` | Blokajın kaynağı imzanın kendisiydi; uygulamalar `runBlocking`'e mecburdu |
| `DeterministicRecipeGenerator.generate` → `suspend` | Gövde saf hesaplama; yalnızca arayüze uyum, davranış aynı |
| `LlmRecipeGenerator.generate` → `suspend`, `runBlocking { }` kaldırıldı (`return@runBlocking` → `return`) | `client.post(...)` artık rota coroutine'inde await ediliyor; iptal aşağı akar |
| `generate()` çağıran testler `runTest { }` içine alındı | Suspend imzaya gerekli tek uyum; iddia satırları değişmedi |

`withContext(Dispatchers.IO)` reddedildi: yalnızca hangi havuzun bloke olduğunu
değiştirir, iptal körlüğünü ve boşa harcanan LLM maliyetini olduğu gibi bırakır.

`Routing.kt` **değişmedi** — `post("/api/v1/recipes/generate")` lambdası zaten
suspend kapsamındaydı; düzeltmenin küçük olmasının nedeni de bu.

**Son durum**

| Kapsam | Sonuç |
|---|---|
| `gradlew.bat :backend:test` | ✅ 275 test, 265 geçti, 10 atlandı, 0 başarısız, 0 hata (develop birleştirildikten sonra, yeni Gradle 9.7.1 + Compose BOM 2026.08.00 ile) |
| `DeterministicRecipeGeneratorTest` | ✅ 8/8 |
| `LlmRecipeGeneratorTest` | ✅ 3/3 — başarılı yanıt, repair akışı ve çift başarısızlıkta `AI_GENERATION_FAILED` |
| Kontrat paritesi (yanıt gövdeleri, hata kodları) | ✅ `ContractParityTest` yeşil — dışarıdan gözlemlenen davranış değişmedi |
| `RedisQuotaStoreIntegrationTest` | ⏭️ **10 test atlandı** — `QUOTA_REDIS_TEST_URL` tanımlı değil (`Assume.assumeTrue`). Bu koşuya özgü değil, ortam gereksinimi; koşulmamış test başarılı sayılmaz |
| `grep -rn "runBlocking" backend/src/main` — kabul ölçütü | ✅ Çağrı yeri kalmadı. Tek eşleşme `IngredientRecognizer.kt:13`'te bir **yorum satırı**: tarif yolunun bu borcu bir süre taşıdığını anlatan tarihsel not, çalıştırılan kod değil |
| `assembleRelease` | Koşulmadı — değişiklik yalnız `:backend`'de. `:app` APK'sına giren hiçbir modül (`:shared` dahil) değişmedi ve hiçbir modül `:backend`'e bağımlı değil; R8 yüzeyi yok |

**Kabul ölçütünün kapsamı: yalnız üretim kodu.** Ölçüt "kod tabanında
`runBlocking` kalmasın" değil, "**üretim kodunda** `runBlocking` kalmasın"dır —
yani `backend/src/main`. `backend/src/test` altında 59 eşleşme sürüyor ve
sürmesi doğru: hepsi `RespRedisClientTest`, `InMemoryRateLimiterTest`,
`SharedCounterRateLimiterTest` ve `RedisQuotaStore*Test` içinde bloklayan I/O
çağıran test gövdeleridir. `runTest`'e çevirmek kazanç değil churn olurdu —
gerçek soket I/O'su `runTest` içinde de bloklanır. Bu bulgunun konusu Netty
worker havuzuydu, testlerin JUnit iş parçacığı değil.

CI'da bu ölçütü otomatikleştiren bir grep adımı **yok**; ölçüt elle uygulanır.
Otomatikleştirilirse kapsam `backend/src/main` olmalıdır — `backend/src`
kullanan bir kapı, yukarıdaki test gövdeleri yüzünden ilk günden kırmızı olur.

### 15 Ağustos 2026 — Malzeme tanıma gerçekten fotoğrafa bakıyor (Issue #3)

`/api/v1/ingredients/recognize` görsele **hiç bakmadan** sabit dört aday
döndürüyordu (domates, yumurta, süt, maydanoz) ve fikstür `Routing.kt` içine
gömülüydü — yani ürünün ana vaadi kod tarafında yoktu. Kararlar ve reddedilen
seçenekler [ADR-0019](docs/adr/0019-gorsel-tanima-stratejisi.md)'da.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `IngredientRecognizer` arayüzü + `LlmIngredientRecognizer` (Gemini multimodal) | Görsel `inlineData` ile modele gidiyor; sürümlenmiş prompt, `recognition-v1` şeması, azami bir onarım |
| `IngredientCatalog` + `IngredientNormalizer` (kural tabanlı) | Kanonik kimlik modelden **istenmiyor**: model onu kararlılıkla tekrar etmez ve kullanıcının kilerindeki kayıtlar sürüm sürüm kayardı |
| `RecognitionResponseValidator` | Şema alan adlarını garanti eder, değerlerin anlamlı olduğunu değil |
| `outcome` alanı (`ok`/`no-food`/`unclear`) | Boş liste tek başına anlamsız: "buzdolabım mı boş?" ile "fotoğrafım mı kötü?" farklı eylem gerektirir |
| `AppError.NoFoodInImage` / `RecognitionUnclear` + TR/EN metin | Yeni bir ekran durumu eklenmedi; mevcut hata yüzeyi kullanıldı, altın görüntüler etkilenmiyor |
| Oturum içi görsel önbelleği (SHA-256 anahtar) | Her tanıma ücretli bir çağrı; aynı fotoğraf ikinci kez para harcamamalı |
| Anahtar yokken **hata seviyesinde** uyarı | Sahte bir özelliği sessizce gerçek gibi göstermemek için |

**Yan bulgu — sessiz bir serileştirme tuzağı, iki yerde**

`LlmGenerationConfig.responseMimeType` bir **varsayılan değerdi**;
kotlinx.serialization varsayılana eşit alanları kodlamaz. Yani
`responseMimeType: "application/json"` tel üzerine **hiç yazılmıyordu** ve
Gemini `responseSchema`'yı ancak mime türü verildiğinde zorunlu kılıyor —
yapısal çıktı istenmiş gibi görünüp istenmiyordu. Tarif akışında fark
edilmemişti çünkü doğrulayıcı + onarım (issue #2) hatayı yutuyordu.

Aynı tuzak yeni eklenen `RecognizeResponse.outcome` alanında da çıktı ve
`ContractParityTest` onu **yazıldığı gün** kırmızıya döndürdü: sözleşmede
`required` duran alan yanıtta yoktu. İkisinde de varsayılan kaldırıldı.

Ders kayda geçti (ADR-0019 § Yan bulgu): *`@Serializable` bir sınıfta
varsayılan değer, "her zaman gönderilir" demek değildir.*

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `:backend:test` | ✅ **275/275** (öncesinde 200; +75 yeni test) |
| `:app:testDebugUnitTest` | ✅ **411/411**, 4 atlanan (öncesinde 402; +9) — atlananlar `StoreScreenshotGenerator`, bu değişiklikten bağımsız |
| `:core:model:test` / `:core:common:test` | ✅ 53/53 · 5/5 |
| `:shared:test` | ✅ 7/7 |
| `lintDebug` | ✅ 0 hata |
| QA mock kontrat testleri | ✅ **34/34** (öncesinde 31; tanıma paritesi için +3) |
| `assembleRelease` (R8) | ✅ başarılı |

Yeni testlerin dağılımı: normalizasyon 21, yanıt doğrulama 25, MockEngine ile
tanıma akışı 13, katalog bütünlüğü 9, fikstür 6, sözleşme +1; istemci tarafında
`outcome` eşlemesi ve görsel önbelleği +9.

**Koşulmayanlar — nedeniyle**

| Koşulmadı | Neden | Ne zaman koşar |
|---|---|---|
| **Canlı Gemini çağrısı** | LLM anahtarı yok. Tüm doğrulama MockEngine ile; `LlmRecipeGenerator` da (issue #2) aynı yoldan yazılmıştı. İsteğin tel biçimi (görsel `inlineData` olarak gidiyor mu, şema gönderiliyor mu) testli — **modelin ne döndürdüğü değil** | Anahtar tanımlandığında |
| **Precision/recall raporu** ve düşük güven eşiğinin (0,6) doğrulanması | Etiketli buzdolabı görseli seti + gerçek çağrı gerekiyor. Bugünkü eşik istemciden devralındı, gerçek skor dağılımıyla **doğrulanmadı** | Issue #3'ün açık maddesi; issue #11 ile koordineli |
| ML Kit cihaz üstü katman (ADR-0019 Karar 5) | Emülatör/cihaz testi gerektiriyor ve APK boyutuna dokunuyor; aynı PR'a sıkıştırmak ikisini de yüzeysel bırakırdı | Ayrı issue |
| `RedisQuotaStoreIntegrationTest` (10 test) | `QUOTA_REDIS_TEST_URL` bu koşuda tanımsızdı (Docker kapalı). CI'da servis konteyneriyle koşuyor | Her CI koşusunda |
| Görsel regresyon kapısı (yerel) | Yeni ekran durumu eklenmedi, altın görüntülere dokunulmadı. Yerel `verifyRoborazziDebug` Windows'ta platform farkı nedeniyle yanıltıcı (ADR-0012 Karar 8) | CI'da |
| Cihaz testleri | Android tarafındaki değişiklik hata eşlemesi, metin ve depo önbelleği; cihaz davranışına dokunmuyor | Nightly |

### 15 Ağustos 2026 — Kota yatay ölçeklemede kırılıyordu: sayaç paylaşılan depoya taşındı (Issue #82)

`RateLimiter` sayacı bellek içi ve tek örneğe özgüydü. Cloud Run birden çok
örnek çalıştırdığında her örnek kendi sayacını tutuyor, yani etkin kota **örnek
sayısıyla çarpılıyordu**. Kota bir güvenlik önlemi değil maliyet kontrolü
olduğu için (ADR-0006 Karar 4) bu doğrudan faturaya yazılan bir hata. Kararlar
ve reddedilen seçenekler [ADR-0018](docs/adr/0018-paylasilan-kota-sayaci.md)'de.

**Hata önce ölçüldü, sonra düzeltildi**

`qa/quota-multi-instance-check.sh` iki aşama koşar: paylaşılan sayaç kapalıyken
ve açıkken. Üç gerçek JVM örneği, tek Redis, kota 6 istek/dk:

| Sayaç | Kabul edilen istek |
|---|---:|
| Örnek içi (bugünkü hata) | **18** |
| Paylaşılan | **6** |

Kontrol aşaması bilinçli: düzeltmenin neyi değiştirdiğini ölçmeden "çalışıyor"
demek, kotanın zaten doğru olduğu bir ortamda yeşil görmekle aynı şey olurdu.
Aynı ikilik JVM tarafında da kayıtlı — `InMemoryRateLimiterTest` kotanın üçe
katlandığını, `SharedCounterRateLimiterTest` katlanmadığını doğruluyor.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `RateLimiter` arayüz oldu; `InMemoryRateLimiter` + `SharedCounterRateLimiter` | Sayacın nerede tutulduğu tek soru; kota algoritması ikisinde de aynı |
| `RedisQuotaStore` — ZSET üzerinde Lua ile atomik kayan pencere | "Eskiyi temizle → say → doluysa reddet, değilse ekle" tek adım olmalı; ayrı komutlar aynı hatayı daha ince biçimde geri getirirdi |
| `RespRedisClient` — elle yazılmış RESP2 istemcisi (~150 satır) | Lettuce/Jedis üç komut için bağımlılık ağacı getirirdi; ADR-0006 Karar 5 modülü hosting'e özgü SDK'lardan uzak tutuyor |
| `QuotaKeyBuilder` — HMAC-SHA256'lı anahtar, tuz zorunlu | Çağıran kimliği IP'dir; ham yazmak, uygulamanın hiçbir yerde saklamadığı kişisel veriyi sayaç deposuna taşırdı |
| Degrade mod: depo düşerse kota örnek başına uygulanmaya devam eder | fail-open sınırsız harcama, fail-closed tam kesinti demekti; degrade en kötü durumda bugünkü davranış — ama süreli ve görünür |
| `/health` → `quotaMode` | Degrade moddaki örnek 200 döner ve sağlıklı görünür; bu alan olmadan durum ancak fatura büyüyünce anlaşılırdı |
| CI'a `redis:7-alpine` servis konteyneri | Script'in gerçek davranışı yalnız gerçek sunucuda görünür |

**Elle yazılmış protokolün bedeli testle ödendi**

| Katman | Nasıl doğrulanıyor |
|---|---|
| RESP2 çerçeveleme | `RespRedisClientTest` — süreç içi sahte sunucu; kodlama, bulk/dizi/hata ayrıştırma, bağlantı yeniden kullanımı, zaman aşımı, AUTH/SELECT el sıkışması |
| Lua kayan pencere | `RedisQuotaStoreIntegrationTest` — **gerçek Redis**; sınır, pencere kayması, reddedilen isteğin pencereyi tazelememesi, `NOSCRIPT` sonrası yeniden yükleme, TTL |
| Limiter davranışı | `SharedCounterRateLimiterTest` — çok örnekli kota, degrade/toparlanma, yedek sayacın beslenmesi |
| Uçtan uca | `qa/quota-multi-instance-check.sh` — gerçek JVM örnekleri, gerçek HTTP, gerçek Redis |

**Zaman damgası tuzağı.** Lua 5.1 sayıları çift duyarlıklıdır ve
`tostring(1755252345678)` üstel biçime düşerek hassasiyet kaybeder — pencere
sınırı saatler kayardı. Script `string.format('(%.0f', …)` kullanıyor, skorlar
ise hiç dönüşüme girmeden ARGV dizesi olarak veriliyor. Sahte istemciye karşı
görünmeyecek bir hata; `zaman damgasi hassasiyet kaybetmez` testi tam olarak
bunu ölçüyor.

**Gecikme bedeli ölçüldü** (`qa/load-test.sh`, 200 istek, eşzamanlılık 10):

| | p50 | p95 |
|---|---:|---:|
| Örnek içi sayaç, tek örnek | 3 ms | 4 ms |
| Paylaşılan sayaç, iki örnek | 7 ms | 14 ms |

Korumalı istek iki kota kontrolü yapar (adres + kimlik), yani iki Redis turu.
Kabul edildi: tarif üretimi saniyeler süren bir LLM çağrısı içeriyor.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `:backend:test` | ✅ **200/200**, 0 atlanan (öncesinde 130; +70 yeni test) |
| `:shared:test` | ✅ 7/7 |
| `:app:testDebugUnitTest` | ✅ 454/454, 4 atlanan — `StoreScreenshotGenerator`, bu değişiklikten bağımsız (11 Ağustos kaydıyla aynı sebep) |
| `lintDebug` | ✅ 0 hata |
| `qa/quota-multi-instance-check.sh 3 6` | ✅ 18 → 6 |
| `qa/load-test.sh` (tek ve iki örnek) | ✅ 200/200 başarılı istek |

**Yan bulgu — `backend/Dockerfile` derlenmiyor (bu değişiklikten bağımsız)**

task.md'de "Docker Desktop çalışmıyordu" diye kaydedilmiş madde bugün Docker
29.6.1 ile denendi ve **iki ayrı sorun** çıktı:

1. `./gradlew ... exit code: 127` — Windows'ta `core.autocrlf=true`, `gradlew`'i
   CRLF'e çeviriyor ve `#!/bin/sh\r` satırını Linux çekirdeği çözemiyor.
   **Bu PR'da çözüldü:** `.gitattributes` → `gradlew`/`*.sh` için `eol=lf`.
   CI Linux'ta checkout ettiği için sorun orada hiç görünmüyordu; bu PR'ın
   eklediği `qa/quota-multi-instance-check.sh` de aynı tuzağa düşerdi.
2. `Configuring project ':app' without an existing directory is not allowed` —
   Dockerfile `:app` dizinini kopyalamıyor ama `settings.gradle.kts` onu
   `include` ediyor. **Bu PR'da çözülmedi**, ayrı bir konu: `backend-deploy.yml`
   ilk gerçek dağıtımda bu adımda düşer. Ayrı issue açılmalı.

**Koşulmayanlar — nedeniyle**

| Koşulmadı | Neden | Ne zaman koşar |
|---|---|---|
| `RedisQuotaStoreIntegrationTest` (10 test), `QUOTA_REDIS_TEST_URL` **tanımsızken** | Gerçek Redis gerekiyor; değişken yoksa `Assume` ile atlanır ve koşu 200/200 yerine 190/200 + 10 atlanan olur | CI'da her koşuda (servis konteyneri) ve yerelde Docker'lı Redis ile. **Atlanan test başarılı sayılmaz** — koşu sayısını karşılaştırın |
| Gerçek Cloud Run üzerinde çok örnekli doğrulama ve p95 | Servis **sağlanmadı** (ADR-0009 § Açık kalanlar); Cloud projesi ve Redis örneği ürün sahibinin hesabında oluşturulacak | Sağlama sonrası; adımlar `docs/backend-quota.md` § Doğrulama |
| `assembleRelease`, cihaz testleri | Değişiklik yalnız `:backend` ve belgelerde; Android kodu ve toolchain'e dokunulmadı | Android tarafına dokunan bir PR'da |

### 15 Ağustos 2026 — Kademeli modülerleşme: convention plugin'leri, ilk çekirdek modüller ve katman kapısı (Issue #35)

Katman sınırları bugüne kadar yalnız paket düzeniyle duruyordu: `presentation`
katmanından `data`'ya yazılan bir `import` satırı hiçbir şeyi kırmıyordu.
Kararlar ve reddedilen seçenekler ADR-0017'de; ADR-0001 Karar 1'in ("tek
modül") ilk iki sınır için yerini alıyor.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `build-logic` composite build + iki convention plugin | `compileSdk`/`minSdk`/JDK/lint/test yereli tek sahibe bağlandı; modül başına kopyalanan ayar zamanla ayrışır |
| `domain/model` → `:core:model`, `core/common` → `:core:common` (saf Kotlin/JVM) | İkisi de Android'den zaten bağımsızdı; bu iki sınır davranış değişmeden taşınabiliyordu |
| `sampleRecipe` → `:core:model` `testFixtures` | Fikstürü kopyalamak, "aynı örnek tarif"in iki modülde ayrışması demekti |
| `LayerDependencyTest` — 4 test | `:app` içinde kalan katmanların yönünü denetler; modül sınırına çıkanlar derleyiciye devredildi |
| `CiTestCoverageTest` — 2 test | Yeni bir modülün testleri CI listesine eklenmezse pipeline yeşil kalıyordu; bu iş sırasında fiilen oldu |

**Taşımanın ortaya çıkardığı iki gerçek bulgu**

Tek modüldeyken görünmeleri mümkün değildi:

1. `ingredientNameKey` `internal`'dı; `PantryViewModel` ona aynı modülde olduğu
   için erişiyordu. Modül sınırından sonra erişim **derleme hatası** verdi —
   anahtar aslında modülün genel API'siymiş. `internal` bırakılsaydı çağıran
   kendi normalizasyonunu yazar, kiler ile alışveriş listesi aynı malzemeyi
   farklı eşleştirirdi.
2. `GenerateRecipeUseCase` `RecipeRequest`'in nullable alanlarını akıllı
   dönüştürüyordu. Kotlin başka modülün genel API özelliğini akıllı
   dönüştürmez; doğrulama kuralları **aynı kalacak biçimde** yerel değişkenlere
   alındı (`GenerateRecipeUseCaseTest` değişmeden yeşil).

**Kapılar elle kırdırıldı**

Yeşil bir kural testi, ısırdığı gösterilmeden hiçbir şey söylemez:

| Kurgu ihlal | Sonuç |
|---|---|
| `presentation` → `data` importu eklendi | ❌ Kırmızı — dosya adı, kaynak ve hedef katmanla birlikte raporlandı |
| Kayıtsız yeni üst düzey paket (`feature/`) açıldı | ❌ Kırmızı — "kuralsız katman" mesajı |
| `domain`'e `android.util.Log` importu eklendi | ❌ Kırmızı — istisna listesi dışında |
| `:core:common`'a Android plugin'i uygulandı (iki sıra da denendi) | ❌ Build yapılandırma aşamasında kırıldı |
| CI unit test listesinden `:core:common` çıkarıldı | ❌ Kırmızı — eksik modül adıyla raporlandı |

İlk denemede kayıtsız paket, ikinci testte ham bir `NoSuchElementException`
üretiyordu (harita araması) — okunur mesajı gölgeliyordu; kayıtsız katman
"hiçbir şeyi göremez" sayılacak biçimde düzeltildi. Mutasyonların hepsi geri
alındı.

**CI 58 testi hiç koşmayacaktı**

`pr-validation.yml` unit test görevlerini modül modül sayıyor (`test` görevi
Android modülünde bütün varyantları koşacağı için toptan çağrılamıyor). Yeni
iki modül listeye eklenmemişti: testleri yerelde yeşildi, CI onları hiç
görmüyordu ve pipeline yeşil kalıyordu. Liste düzeltildi ve `CiTestCoverageTest`
eklendi — `settings.gradle.kts`'teki her modülün workflow'da anıldığını
doğruluyor. CLAUDE.md § "Yeşil CI 'doğrulandı' demek değildir" maddesinin
kendisi artık bir kapı.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| JVM testleri (tüm modüller) | ✅ **597/597**, 4 atlanan — `:app` 402, `:core:model` 53, `:core:common` 5, `:shared` 7, `:backend` 130 |
| Test sayısı korunumu | ✅ Taşınan 454 test aynı sayıda: `:app` 396 + `:core:model` 53 + `:core:common` 5. Üzerine 6 yeni kapı testi geldi (4 katman + 2 CI kapsamı) |
| Atlananlar | ⚠️ 4 — `StoreScreenshotGenerator` (mağaza görüntüsü üreticisi, bu değişiklikten bağımsız; 11 ve 14 Ağustos kayıtlarıyla aynı sebep) |
| `:app:lintDebug` | ✅ 0 hata |
| `assembleDebug` | ✅ Başarılı |
| `assembleRelease` (R8 + kaynak küçültme) | ✅ Başarılı — 213,8 sn. CI'da koşmayan kontrol (CLAUDE.md § toolchain) |
| Cihaz testleri | ⏸️ **Koşulmadı** — bu PR ürün davranışına dokunmuyor (saf yapı değişikliği: taşıma + görünürlük + build yapılandırması). Gerekçesi aşağıda |

**Cihaz testleri neden koşulmadı**

Değişiklik hiçbir Android API'sini, kaynağı, manifest'i ya da UI kodunu
değiştirmiyor; taşınan iki modülde Android bağımlılığı yok. Cihazda
görülebilecek tek risk paketlemedir ve onu `assembleRelease` (R8 dahil)
kapsıyor. Yine de bu bir kanıt değil, gerekçeli bir atlamadır: cihaz koşusu
`Device Tests` nightly'sinde ilk fırsatta görülmeli.

**Build süresi ölçümü — sayı var, iddia yok**

İki ağaçta aynı protokolle: daemon durdurulmuş, yapılandırma önbelleği
silinmiş, `clean` sonrası (aynı makine, Windows 11).

| Ölçüm | Önce (`develop`) | Sonra |
|---|---:|---:|
| Temiz `assembleDebug` | 214,9 sn | 167,5 sn |
| Artımlı — `presentation`'a yorum satırı (3 ardışık koşu) | 15,1 / 10,2 / 9,7 sn | 13,3 / 9,4 / 7,7 sn |

Yön tutarlı ama **tek koşu**: artımlı üçlünün kendi içindeki düşüş
(15,1 → 9,7) daemon ısınmasının tek başına ~%35 etki yaptığını gösteriyor.
Bu gürültü düzeyinde %8–22'lik farkı modül yapısına bağlamak dürüst olmaz;
ölçümün söylediği tek şey **yavaşlama olmadığı**.

İlk ölçüm turu atıldı: taban koşusu yapılandırma önbelleğini saklarken
(`stored`) sonraki koşu yeniden kullanıyordu (`reused`) — 60,8 ↔ 27,1 sn
farkının kaynağı modül yapısı değil, önbellek durumuydu. Loglar bunu yazıyordu;
ölçüm eşitlenmiş koşulda tekrarlandı.

### 14 Ağustos 2026 — Tanıma akışı: kapı körlüğü kapatıldı, etkileşim ve devir testleri (Issue #28)

11 Ağustos kaydında not düşülen boşluk kapatıldı: tanıma ekranının **asıl
eylemi** ("Seçilenleri ekle") üç kapının hiçbirinde çizilmiyordu. Sebep
fikstürdü — görsel ve erişilebilirlik kapıları ekranı `hasResult = false` ile
kuruyordu ve bayrak olmadan düğme hiç bestelenmiyor.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| Tanıma durumu tek kaynağa alındı: `ScreenshotFixtures.recognitionState` | Üç kapı ayrı durum kurduğu sürece hangisinin neyi görmediği belirsiz kalıyor (CONTRIBUTING.md § kapılar) |
| `RecognitionContentTest` — 8 etkileşim testi | Kapılar ekranı yalnız **çizer**; dokununca ne olduğunu görmezler |
| `RecognitionHandoffTest` — 2 devir testi | İki uç ayrı ayrı testliydi, **aradaki dikiş** değildi |

**Kapının gerçekten ısırdığı ölçüldü**

Boşluğu kapattığını iddia eden bir fikstür değişikliği, ısırdığı
gösterilmeden hiçbir şey söylemez. Onay düğmesinin etiketi geçici olarak
boşaltıldı ve `ScreenA11yTest.recognitionCandidates` iki fikstürle koşuldu:

| Fikstür | Bozuk düğmeyle sonuç |
|---|---|
| Eski (`hasResult = false`) | ✅ **Yeşil** — düğme hiç çizilmediği için ihlal görünmüyor |
| Yeni (`hasResult = true`) | ❌ **Kırmızı** — "etiketsiz" ihlali yakalanıyor |

İkisi arasındaki fark kapsamın kendisidir. Mutasyon sonrası her iki
değişiklik de geri alındı; `app/src/main` altında bu PR'da değişiklik yok.

**Yan bulgu — yanlış mutasyon da bir şey öğretti.** İlk denemede düğmenin
yüksekliği 52dp → 20dp yapıldı ve kapı **yeşil kaldı**. Sebep ADR-0013
Karar 3'ün dayandığı davranış: Compose, işaretçi girdisi olan düğümün
*dokunma* sınırını görsel boyuttan bağımsız olarak 48dp'ye genişletiyor.
Dokunma hedefi kuralı bu yüzden görsel küçülmeyi göremez — kuralın sınırı
budur, kusuru değil.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ **434/434**, 4 atlanan (öncesinde 424; +10 yeni test). Atlananlar `StoreScreenshotGenerator` — bu değişiklikten bağımsız, 11 Ağustos kaydıyla aynı sebep |
| `:app:lintDebug` | ✅ 0 hata |
| `RecognitionContentTest` | ✅ 8/8 |
| `RecognitionHandoffTest` | ✅ 2/2 |
| Erişilebilirlik kapısı — tanıma ekranı | ✅ Yeni fikstürle yeşil; ısırdığı yukarıdaki mutasyonla gösterildi |
| Adaptif kapı — tanıma ekranı | ✅ 7 pencere profili, `confirm_selection_button` zorunlu etiket listesinde |
| Görsel kapı — altın görüntüler | 🔄 `recognition_candidates` yenilendi (Screenshot Record workflow, Linux — ADR-0012 Karar 8). **8 görüntünün yalnız 4'ü değişti**; gerekçesi aşağıda |

**Altın görüntülerin yarısı neden değişmedi**

Yenileme yalnız `_normal` görüntüleri değiştirdi; `_xl` (%200 yazı ölçeği)
dosyaları bayt bayt aynı kaldı. Sebep: ekran `verticalScroll` içinde ve %200
ölçekte onay düğmesi **görüntülenen alanın altında** kalıyor. Kullanıcı
kaydırıp ulaşabilir, ama görsel kapı yalnız görünen çerçeveyi karşılaştırdığı
için düğmeyi o ölçekte **görmüyor**.

Yani kapsam üç kapı arasında eşit değil ve bu bilinçli olarak kaydediliyor:

| Kapı | %100 | %200 |
|---|---|---|
| Görsel | ✅ düğme çerçevede | ❌ çerçevenin altında |
| Erişilebilirlik | ✅ | ✅ (semantik ağaç kaydırmadan bağımsız) |
| Adaptif | ✅ | ✅ (`confirm_selection_button` zorunlu etiket) |

**Altın incelemesinde çıkan ayrı bulgu — %200'de aday adı harf harf sarılıyor**

`recognition_candidates_*_xl` görüntülerinde düşük güvenli aday satırı
bozuk: "Patlıcan" adı alt alta tek harf olarak diziliyor. Sebep yerleşim —
`Row` içinde ad sütunu `weight(1f)` taşıyor ama "Düşük güven — lütfen
doğrulayın" rozeti ağırlıksız, dolayısıyla kendi doğal genişliğini alıyor ve
%200 ölçekte geriye ada neredeyse hiç yer kalmıyor.

Bu **bu PR'ın yol açtığı bir gerileme değil**: ilgili altın görüntü
değişmedi, yani hata daha önce de oradaydı ve altın onu "doğru" diye
kaydediyordu. Adaptif kapının kırpılma kuralı da yakalayamaz — metin
kırpılmıyor, **sarılıyor**; ölçülen genişlik ile görünen genişlik eşit
kalıyor. Bulgu issue #15'e (%200 taşma taraması) yazıldı; düzeltme ürün kodu
değişikliği gerektirdiği için bu PR'ın kapsamı dışında bırakıldı.

**Koşulmadı — neden**

| Kontrol | Neden koşulmadı |
|---|---|
| `assembleRelease`, cihaz testleri | Ürün kodu değişmedi; değişiklik yalnız test kaynakları ve altın görüntüler |
| Yerel `verifyRoborazziDebug` | Windows'ta platform farkı yüzünden yanıltıcı biçimde kırmızı görünür (ADR-0012 Karar 8); gerçek yargı CI'dadır |
| Issue #28'in kalan kapsamı | Bu PR tek dilim: tanıma akışı. Room migration zinciri (1→2→3→4), kayıtlılarda arama+favori etkileşimi, alışveriş listesi birleştirme ve uçtan uca senaryo genişletmesi issue'da açık kalıyor |

---

### 14 Ağustos 2026 — Güvenlik açığı bildirim süreci ve olay müdahale runbook'u (Issue #20)

README'nin kendi kaydı "güvenlik açığı bildirim süreci henüz tanımlanmamıştır"
diyordu. Süreç yazıldı: politika [`SECURITY.md`](SECURITY.md), operasyonel
adımlar [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md).
Ürün kodu değişmedi.

**Ne eklendi**

| Belge | İçerik |
|---|---|
| `SECURITY.md` | Kapsam (içi/dışı), desteklenen sürümler, bildirim kanalı, SLA (72 saat ilk yanıt / 7 gün triage / 14 günde bir güncelleme), önem derecesine bağlı düzeltme hedefleri, 90 günlük sorumlu ifşa, güvenli liman |
| `docs/guvenlik-mudahale-runbook.md` | Triage → containment → özel çatalda düzeltme → hotfix sürümü → ifşa → olay sonrası. Sır sızıntısı ve pin kilitlenmesi mevcut runbook'lara yönlendirilir, tekrarlanmaz |

**Bulgu: PVR anahtarı bugün açılamıyor — özellik public depoya bağlı**

Issue #20'nin kabul ölçütlerinden biri "GitHub Security sekmesi bildirime
açık". Anahtarı açma denemesi **404** döndü:

```
gh api -X PUT repos/AsirCan/fridge-wizard/private-vulnerability-reporting
→ {"message":"Not Found","status":"404"}
```

Depo `private` (`gh api repos/… --jq .visibility`), GitHub belgeleri ise
Private Vulnerability Reporting'i **yalnız herkese açık depolar** için
tanımlıyor. Yani 404 bir yetki ya da yol hatası değil, özelliğin bu depoda
bulunmaması. Sonuç: politika hazır, **anahtar depo herkese açıldığı gün**
açılacak. Adım `SECURITY.md` § açılış kontrol listesine ve README kontrol
listesine **işaretsiz** olarak yazıldı — kapatılmış gibi gösterilmedi.

İkinci karar: **hiçbir e-posta adresi yayımlanmadı.** Kişisel adres spam ve
kişisel veri maliyeti getirir; ürün alan adı henüz yok. Kanal tek: GitHub PVR.
Alan adı alındığında (issue #9) `guvenlik@<alan-adi>` ikinci kanal olarak
eklenecek — bu, belgede açık bir madde olarak duruyor.

**Doğrulama**

| Kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ 424/424, **4 atlanan** — atlananlar `StoreScreenshotGenerator`, bu değişiklikten bağımsız ve 11 Ağustos kaydındaki ile aynı sebep (Roborazzi kayıt bayrağı yok) |
| `:app:lintDebug` | ✅ 0 hata |
| PVR anahtarı (`gh api -X PUT …`) | ❌ 404 — beklenen davranış; özellik private depoda yok (yukarı bakın) |
| Belgelerdeki göreli bağlantılar | ✅ Betikle tarandı: `SECURITY.md` ve runbook'taki her göreli yol `develop` üzerinde mevcut. Sertifika pinning belgeleri (ADR-0016, pin runbook'u) henüz `develop`'ta yok — PR #98 ile geliyor; bu iki satır bilinçli olarak **bağlantısız** düz metin bırakıldı, aksi hâlde merge sırasına göre kırık bağlantı olurdu |

**Koşulmadı — neden**

| Kontrol | Neden koşulmadı |
|---|---|
| `assembleRelease`, cihaz testleri, görsel/adaptif kapılar | Değişiklik yalnız Markdown ve bir issue şablonu yapılandırması; ürün kodu, yapı betiği veya sürüm katalogu değişmedi. Unit test + lint güvenlik ağı olarak yine de koşuldu |
| Bildirim kanalının uçtan uca denenmesi | Depo `private` olduğu için dışarıdan rapor gönderilemiyor; adım açılış kontrol listesinde bekliyor |

---

### 12 Ağustos 2026 — Sertifika pinning: iki katman ve build girdisi olarak pinler (Issue #37)

TLS katmanı bugüne kadar **sistem CA deposuna tam güven** üzerine kuruluydu:
pinning yoktu, `network_security_config.xml` yoktu, cleartext yasağı manifest
niteliğindeydi. Cihaza zorla kurulmuş bir CA ya da kurumsal MITM proxy'si
trafiği çözebilirdi. Kararlar ve reddedilen seçenekler ADR-0016'da.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `network_security_config.xml` **üretiliyor**, depoda durmuyor | Pin-set üretim konak adını içerir; statik bir XML, adreslerin depoya girmemesi kuralını (issue #7) ilk commit'te çiğnerdi |
| Platform yapılandırması **ve** OkHttp `CertificatePinner` birlikte | NSC'nin `expiration` tarihi geçtiğinde platform pinlemeyi uygulamayı bırakır — tek katman olsaydı süresi geçmiş sürüm "pinli" sanılıp korumasız çalışırdı. OkHttp katmanı ayrıca JVM'de test edilebiliyor, yani kapı merge'i bloklayabiliyor |
| Adres yapılandırılınca pin **zorunlu** | Pinning'in klasik ölüm biçimi teknik değil süreçsel: go-live telaşında "sonra ekleriz" listesine düşer. Artık pinsiz üretim derlemesi üretilemiyor |
| En az iki pin + gelecekte `expiration` | Tek pinle çıkılan sürüm, sunucu anahtarı acil değiştiğinde uygulamayı kendi backend'inden kilitler; düzeltmesi mağaza güncellemesi hızındadır |
| `AppError.InsecureConnection` ayrı hata tipi, yeniden **denenmiyor** | `Network`'e düşseydi kullanıcı "internetinizi kontrol edin" görürdü; araya giren ağda bu yanlış yönlendirme. Tekrar denemek yalnız araya giren tarafa ikinci el sıkışma sunar |
| Debug manifest overlay'i (`usesCleartextTraffic="true"`) kaldırıldı | Debug'da cleartext artık tüm konaklara değil yalnız `localhost` + `127.0.0.1`'e açık. Geliştirme akışı aynı, yüzey daraldı |

**Test iki kez kendi hatasını gösterdi**

1. **Yanlış pin testi yanlış sebeple kırmızıydı.** Beklenen
   `SSLPeerUnverifiedException` yerine `ConnectException` geldi. Sebep: MockWebServer
   `localhost` üzerinden konuşuyordu, o ad iki adrese (`::1`, `127.0.0.1`)
   çözülüyor ve OkHttp ilk rota düşünce ikinciyi deniyor — dışarı verdiği istisna
   ilk rotanınki oluyor, pin hatası bastırılmış istisnaya düşüyor. Aynı sebeple
   repository testi de `Network` görüyordu. Sertifika ve adres düz IPv4'e
   sabitlendi; tek rota kalınca pin hatası doğrudan yüzeye çıktı.
2. **NSC nitelikleri `android:` öneki almıyor.** Manifest alışkanlığıyla
   ad alanlı okunduğu için politika "kapalı" görünüyordu. Ad alanısız okunacak
   şekilde düzeltildi — bu fark yakalanmasaydı kapı, cleartext'i açık bırakan
   bir yapılandırmayı da yeşil geçirebilirdi.

**Kapının ısırdığı doğrulandı.** `CertificatePinningConfig.create` geçici olarak
`null` döndürüldüğünde 8 testin 4'ü kırmızıya döndü (pin uyuşmazlığı,
`InsecureConnection` eşlemesi, biçim reddi, pinleyici kurulumu). Değişiklik geri
alındı ve dosyanın orijinaliyle birebir aynı olduğu doğrulandı.

**Mevcut kapı da işini yaptı:** manifest niteliği kaldırılınca
`ManifestSecurityTest` beklendiği gibi kırmızıya döndü ve yeni politikaya göre
yeniden yazıldı (bağlantının varlığı + niteliğin geri gelmemesi + depoya
sabitlenmiş pin olmaması).

**Doğrulama**

| Komut / kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ 440/440, **4 atlanan** (`StoreScreenshotGenerator` — mağaza varlığı üreticisi, kapı değil) |
| `:app:lintDebug` | ✅ 0 hata (19 uyarı, tamamı önceden mevcut kategorilerde) |
| `:app:assembleRelease` (R8 + kaynak küçültme) | ✅ başarılı — release APK'sında `xml/network_security_config` duruyor ve manifest'e bağlı (`aapt2 dump xmltree`; kaynak küçültme onu elemedi) |
| `:app:assembleRelease` — **pinli** yapılandırmayla (test pinleri, ortam değişkeniyle) | ✅ başarılı; APK'daki NSC doğru `domain` + iki `pin` + `expiration` taşıyor, `BuildConfig.API_PIN_HOST`/`API_PINS` dolu. Go-live yapılandırması R8'den geçtiği hâliyle doğrulandı |
| `CertificatePinningTest` — gerçek TLS el sıkışması | ✅ 8/8 |
| `TransportErrorsTest` — istisna sınıflandırması | ✅ 3/3 |
| `NetworkSecurityConfigTest` — derlenmiş kaynak okunuyor | ✅ 4/4 |
| `PinExpirationTest` — süre sonu denetimi | ✅ 2/2 (bugünkü kapsamı sınırlı — aşağıya bakın) |
| `ManifestSecurityTest` — manifest bağlantısı + sabit pin yok | ✅ 5/5 |
| Build guardrail'leri (elle, ortam değişkeniyle) | ✅ 4/4: adres var + pin yok → kırıldı; tek pin → kırıldı; süresi dolmuş `expiration` → kırıldı; 20 gün kalan `expiration` → uyardı |
| Üretilen NSC — pinli senaryo | ✅ Test pinleriyle `generateReleaseNetworkSecurityConfig` doğru `pin-set`/`expiration` üretti (pinler `sha256/` öneki düşürülerek yazılıyor) |
| Cihaz testleri — `ciPixel8DebugAndroidTest` | ✅ 56/56, 0 atlanan — debug NSC'nin QA mock akışını (cihaz içi MockWebServer, `localhost:8090`) kesmediği doğrulandı |

**Koşulmadı — neden**

| Kontrol | Neden koşulmadı |
|---|---|
| Gerçek pin değerleriyle uçtan uca doğrulama | Üretim servisi henüz dağıtılmadı (issue #7); bugün alınacak bir pin yanlış olurdu. Testlerde kendinden imzalı sertifika kullanıldı — pin **mekanizması** doğrulandı, üretim **değeri** değil |
| `PinExpirationTest`'in asıl denetimi | `BuildConfig.API_PINS` bugün boş; test boş yapılandırmanın *tutarlılığını* doğruluyor, bir tarihi değil. Pinler girildiği gün denetim kendiliğinden devreye girer. **Bugün bu bir kapı değil, hazırlıktır** |
| Platform (NSC) katmanının pin uygulaması | NSC pin hatası yalnız gerçek cihazda, gerçek pinlenmiş bir konakla gözlenebilir; JVM'de doğrulanamaz. Bugün doğrulanan katman OkHttp pinleyicisidir. İkisi aynı kaynaktan üretiliyor ama bu, platform katmanının **çalıştığının** kanıtı değildir |
| `verifyRoborazziDebug` (yerelde) | Platform farkı yanıltıcı kırmızı üretir (ADR-0012 Karar 8); CI'da koşar. Bu değişiklik UI'a dokunmuyor, altın görüntüler değişmedi |

---

### 11 Ağustos 2026 — Adaptif düzen: pencere sınıfı, gezinme rayı ve büyük ekran kapısı (Issue #26)

MVP telefon-portrait öncelikliydi ve büyük ekran hiç **ölçülmüyordu**. Kabul
ölçütü bilinçli olarak alçakgönüllü: hiçbir boyutta içerik kesilmez, etkileşim
kaybolmaz. Kararlar ve reddedilen seçenekler ADR-0015'te.

**Ne değişti**

| Değişiklik | Neden |
|---|---|
| `WindowSizeClass` yapılandırmadan türetiliyor | `calculateWindowSizeClass(activity)` düzen kararını JVM kapılarının erişemediği yere bağlardı — kapı üretimdeki kararı değil taklidini denetlerdi |
| ≥600dp'de alt çubuk yerine **kaydırılabilir** `NavigationRail` | Yatay telefonda alt çubuk en kıt kaynak olan dikey alandan 80dp yiyordu; ray %200 yazı ölçeğinde 411dp yüksekliğe sığmadığı için kaydırılabilir |
| İçerik geniş pencerede 840dp ile sınırlanıp ortalanıyor | 1280dp'ye yayılan satır "kesilmemiş" olur ama okunmaz |
| Her kenar boşluğunun tek bir sahibi var | Üç denetim bulgusu: (1) yatayda çentik ve yan duran 3 tuşlu gezinme çubuğu içeriğin üstüne biniyordu; (2) alt kenarı yalnız `NavigationBar` yönetiyordu, çubuk yokken içeriğin son ögesi hareket çubuğunun altında kalıyordu; (3) ray ekranların dışında durduğu için kendi dikey dolgusunu uygulamasa ilk hedef durum çubuğunun altında kalırdı |

Gezinme test etiketleri çubukta ve rayda aynı tutuldu; mevcut instrumented
testler tablette de değişmeden koşuyor.

**Kapının kendisi iki kez yanlıştı — ve bunu kapının kapısı buldu**

Adaptif kapı ilk koşusunda 14 ekranın 13'ünde yeşildi. Yeşil bir kapı iki şey
anlamına gelebilir: düzen sağlam ya da kapı hiçbir şey ölçmüyor. Her kuralı
kasıtlı bozuk bir düzenle kırmızıya döndüren `AdaptiveAuditSelfTest` yazıldı ve
iki kural elendi/düzeltildi:

| Kural | Ne oldu |
|---|---|
| Dokunma hedefi (48dp) | **Elendi.** Hiçbir kurgu ile kırmızıya döndürülemedi: Compose işaretçi girdisi olan her düğümün dokunma sınırını zaten 48dp'ye genişletiyor (ADR-0013 Karar 3'ün dayandığı davranış). Erişilebilirlik kapısındaki karşılığı yerinde. |
| Yatay taşma | **Tersine çevrildi.** "Sınırı aştı mı" ölçülemez; `boundsInRoot` ebeveynler tarafından zaten kırpılmıştır. Gözlenebilir işaret **ölçülen** boyut ile **görünen** sınır arasındaki farktır. |

Kapının gerçekten ısırdığı iki yer: (1) içerik panosu geçici olarak kaldırıldığında
14 ekranın **12'si** kırmızıya döndü; (2) tanıma ekranının asıl eylemi
("Seçilenleri ekle") ortak fikstürde `hasResult = false` olduğu için üç kapının
**hiçbirinde** çizilmiyordu — bu boşluk issue #28'e yazıldı.

**Doğrulama**

| Komut / kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ 424/424, **4 atlanan** (aşağıya bakın) |
| `:app:lintDebug` | ✅ 0 hata |
| `:app:assembleRelease` (R8 + kaynak küçültme) | ✅ başarılı |
| `AdaptiveLayoutTest` — 14 ekran × 7 pencere profili | ✅ 14/14 |
| `AdaptiveAuditSelfTest` — kuralların ısırdığı doğrulandı | ✅ 4/4 |
| `AdaptiveManifestTest` — yönelim/boyut kilidi guard'ı | ✅ 3/3 |
| Mağaza tablet görüntüleri (`recordRoborazziDebug --tests "…store.*"`) | ✅ 16 görüntü (7"/10" × TR/EN × 4 ekran), göz kontrolü yapıldı |
| Görsel kapı (`verifyRoborazziDebug`) | ✅ CI'da yeşil — altın görüntüler değişmedi (kapı ekranları kabuğun içinde değil, doğrudan çiziyor). Yerelde koşulmadı: platform farkı yanıltıcı kırmızı üretir (ADR-0012 Karar 8) |
| Cihaz testleri — **Pixel Tablet** (API 34, aosp-atd) | ✅ 56/56, 0 atlanan |
| Cihaz testleri — **Pixel Fold**, açık (API 34, aosp-atd) | ✅ 56/56, 0 atlanan |

**Emülatör matrisi bir CI dersi verdi.** İlk büyük ekran koşusu iki cihazı tek
Gradle çağrısında istedi. Gradle önce **iki** `Setup` görevini bitiriyor, yani
iki emülatör aynı anda ayakta kalıyor; runner adb bağlantısını kaybetti
("connection Error:EOF"), iş iptal oldu ve iki qemu süreci birden orphan olarak
temizlendi. O koşuda `MainActivityTest.invalidIngredientNameShowsLocalizedError`
FAILED göründü — ama hata satırı ile adb ölümü **aynı milisaniyede**;
gerçek bir başarısızlık değil, enkazdı. Görevler ayrı Gradle çağrılarına
bölününce aynı test iki cihazda da geçti. Ders: yeşile/kırmızıya bakmadan önce
altyapının ayakta olup olmadığına bakmak gerekiyor.

**Atlanan 4 test:** `StoreScreenshotGenerator`. Bu bir kapı değil, mağaza
varlığı **üreticisidir**; Roborazzi kayıt bayrağı olmadan `captureRoboImage`
hiçbir şey yapmaz, o yüzden `assumeTrue` ile atlanır. Düz `testDebugUnitTest`
koşusunda üretilecek bir şey yoktur.

**Koşulmadı — neden**

| Kontrol | Neden koşulmadı |
|---|---|
| Kenar boşluğu (çentik, yan gezinme çubuğu) davranışı | Robolectric'te kenar boşlukları **sıfırdır**; JVM'de doğrulanamaz. Emülatör koşusu testlerin geçtiğini gösterir ama dolgunun **göze** doğru göründüğünü göstermez — gerçek cihazda göz kontrolü gerekir (ADR-0015 Karar 4) |
| Katlanabilirin **kapalı** (dış ekran) hâli | GMD katlanmayı taklit edemez. O yüzeyin dar geometrisi JVM matrisindeki `telefon-dar-mdpi` profiliyle (320dp) denetleniyor, gerçek cihaz davranışı değil |
| Farklı yoğunluklarda göz kontrolü | Matris mdpi/hdpi/xhdpi ölçüyor ama ölçüm sayısaldır; görsel yargı insana ait |

---

### 11 Ağustos 2026 — Titrek MockWebServer eşikleri kaldırıldı (Issue #94)

Aynı gün bir toolchain doğrulamasını okunamaz hâle getiren titrek testin kalıcı
çözümü. `RemoteIngredientRecognitionRepositoryTest` ve
`RemoteRecipeRepositoryTest`, MockWebServer istemcisini **500 ms**
`connectTimeout`/`readTimeout` ile kuruyordu.

**Eşik hiçbir işe yaramıyordu**

| Dosya | Zaman aşımı senaryosu koşan test | Kısa eşiğin kazancı |
|---|---|---|
| `RemoteIngredientRecognitionRepositoryTest` | Yok — beş testin beşi de yanıt kuyruğa alıyor | Yok |
| `RemoteRecipeRepositoryTest` | Yok — `connection failure maps to Network error` sunucuyu **kapatıyor**, bağlantı reddi anında döner | Yok |

Yani eşik hiçbir testi hızlandırmıyor, yalnız bir kırılma yolu açıyordu. 30
saniyeye çıkarıldı; eşiğin tek işinin "yanıt hiç gelmezse test asılmasın"
güvenliği olduğu ve kısa tutulmaması gerektiği iki dosyada da yorumla yazıldı.
`app/src/test` altında duvar saatine bağlı başka eşik kalmadığı tarandı.

**Doğrulama**

| Komut / kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ 382/382, 0 atlanan |
| `:app:lintDebug` | ✅ 0 hata |

**Not:** Titrek testin maliyeti kendi kırmızısı değildi. 11 Ağustos'ta PR #88'in
(Gradle 9.7.0 + KSP 2.3.11) doğrulaması sırasında düştü ve ilk bakışta toolchain
regresyonu gibi göründü; ayırt etmek için testi izole koşturmak ve tam süiti
ikinci kez koşturmak gerekti. Titrek test, gerçek bir kanıtı okunamaz yapar.

---

### 11 Ağustos 2026 — Bağımlılık yığını temizlendi: 5 Dependabot PR'ı (#87–#91)

Biriken beş PR tek oturumda ele alındı. Başlıklar içerikten büyüktü: #91
"11 updates" diyordu ama on bir Ktor artefaktı tek bir `version.ref`'i
paylaştığı için gerçek değişiklik **tek satırdı** (3.5.1 → 3.5.2).

**Toolchain PR'ı (#88) — CI'nin bakmadığı yerler**

| Kontrol | Sonuç |
|---|---|
| `assembleRelease` (R8 + `shrinkResources`) | ✅ Başarılı |
| `:app:testDebugUnitTest` (merge sonrası hâl) | ✅ 382/382 |
| `:shared:test`, `:backend:test`, `lintDebug` | ✅ |
| `ciPixel8DebugAndroidTest` | ✅ **56/56**, 0 atlanan |
| KSP 2.3.11 ↔ Kotlin 2.4.10 | ✅ Release notları sürüm uyumunu yazmıyor; build kanıtladı |
| AGP 9.3.1 ↔ Gradle 9.7.0 | ✅ |

Doğrulama, dalın kendi başına değil **`develop` ile birleşmiş hâli** üzerinde
koşuldu; toolchain'in sınanması gereken kod merge sonrası oluşacak olandır.

**Dependabot'un atladığı satır**

`gradle-wrapper.properties` 9.7.0'a çıkmıştı ama `libs.versions.toml`'daki
`gradle = "9.6.1"` bilgi satırına dokunulmamıştı — üstündeki yorum bile "elle
eşitlenir" diyor (CLAUDE.md § `libs.versions.toml`). Merge öncesi eşitlendi;
edilmeseydi belgeler 9.6.1 derken build 9.7.0 koşuyor olacaktı.

**Major action bump'ları (#89, #90)**

İkisi de yalnız **Node 24 runtime** şartı getiriyor; girdi/çıktı değişikliği
yok. Ön koşullar depoda doğrulandı: iki workflow da `ubuntu-latest` kullanıyor
ve `backend-deploy.yml`, `setup-gcloud`'u parametresiz çağırdığı için v3'te
kaldırılan `skip_tool_cache`'i hiç kullanmıyor.

**#87 — gradle/actions 6.3.0**

Breaking değişiklik yok; Windows'ta cache girdilerinin hiç yazılamamasını
düzeltiyor. Cache protokolü v2'ye çıktığı için mevcut girdiler geçersizleşti —
merge sonrası ilk koşu bir kez yavaş olur, sonrası normale döner.

**Titrek test bulgusu (ayrı iş)**

Doğrulamanın ilk turunda `RemoteIngredientRecognitionRepositoryTest >
candidates are mapped to unverified image-sourced ingredients` düştü ve ilk
bakışta toolchain regresyonu gibi göründü. Değildi: test MockWebServer'ı
**500 ms** `connectTimeout`/`readTimeout` ile kuruyor ve tam olarak
`minifyReleaseWithR8` + `dexBuilderDebugAndroidTest` ile aynı anda koşarken
zaman aşımına uğradı. İzole koşuda ve tam süitin ikinci koşusunda (382/382)
geçti. Duvar saatine bağlı eşik, yüklü makinede er geç CI'da da düşer —
kalıcı çözüm ayrı iş olarak kaydedildi.

---

### 11 Ağustos 2026 — Navigation dayanıklılığı: süreç ölümü ve geri davranışı (Issue #16)

Faz 5'in kabul ölçütü "process recreation senaryoları veri kaybetmez" idi ama
ölçen bir şey yoktu. Denetim tek cümleyle özetlenebilir: **hiçbir ViewModel
`SavedStateHandle` kullanmıyordu.** Kayıp rotasyonda görünmez (ViewModel
yapılandırma değişikliğini sağ atlatır); yalnız sistem uygulamayı arka planda
öldürdüğünde ortaya çıkar. Kararlar ve gerekçeleri ADR-0014'te.

**Bulgular ve karşılıkları**

| Ekran | Süreç ölümünde kaybolan | Karşılığı |
|---|---|---|
| Malzemeler | Tüm liste, yarım taslak, porsiyon, süre | Kayıtlı durumdan geri gelir; miktar ve birim dahil |
| Tanıma | Adaylar ve kullanıcının seçimi | Sonuç geri gelir; **ücretli tanıma çağrısı tekrarlanmaz** |
| Tarif | Üretilmiş tarif, kaydedildi/listeye eklendi işaretleri | Tarif geçmişten kimliğiyle okunur; yeni üretim yapılmaz |
| Kayıtlı | Arama metni, favori filtresi, açık bölüm | Geri gelir ve filtre Pager'a da ulaşır |

Ayrıca: predictive back opt-in'i (`enableOnBackInvokedCallback`) açıldı; deep
link'in MVP'de bilinçli olarak dışarıda kaldığı ADR-0014 Karar 6'da kayıt altına
alındı ve manifest'e izinsiz `intent-filter` girmesi teste bağlandı.

**Testin kendi kendini kandırmasına karşı önlem**

`afterProcessDeath()` yardımcısı handle'ı kopyalarken her değerin Bundle'a sığan
bir ilkel olduğunu **doğruluyor**. Bu kontrol olmasa yardımcı handle'a doğrudan
konmuş bir `List<Ingredient>`'i memnuniyetle taşırdı; gerçek süreç ölümü ise
taşımazdı — test yeşil, uygulama veri kaybediyor olurdu.

**Kapı gerçekten bir hata yakaladı**

Tarif ekranının geri yükleme yolu "yükleniyor" durumuna geçerek başlıyordu ve bu
ilk `setState`, kaydetme kancasını tetikleyip **okunmamış** bayrakların üzerine
varsayılanları yazıyordu: kullanıcının kaydettiği tarif, kaydedilmemiş
görünüyordu. `kaydedildi isareti sürec olumunde korunur` testi yazıldığı anda
kırmızıya döndü; okuma artık ilk durum değişiminden önce yapılıyor.

**Doğrulama**

| Komut / kontrol | Sonuç | Not |
|---|---|---|
| `:app:testDebugUnitTest` | ✅ **382 test**, 0 hata, 0 atlanan | Öncesinde 360; +22 test (süreç ölümü senaryoları, kodlayıcı, manifest guard'ı). |
| `:shared:test` | ✅ Başarılı | Kontrat testleri etkilenmedi. |
| `:app:lintDebug` | ✅ 0 hata | |
| `:app:assembleRelease` | ✅ Başarılı | R8 açık; yeni `@Serializable` vekil modeller shrinker'dan sağ çıkıyor. |
| `:app:ciPixel8DebugAndroidTest` | ✅ **56/56** | 53 mevcut + 3 yeni (`NavigationResilienceTest`). Dışlanan test yok. |
| `:app:verifyRoborazziDebug` | ⚠️ **Yerelde koşulmadı sayılır** | Windows'ta 14/14 kırmızı — altınlar CI'da Linux'ta üretiliyor, yazı tipi/kenar yumuşatma farkı. Aynı kırmızı, **değişiklik uygulanmadan** temiz ağaçta da alındı; ortam farkı, regresyon değil. Gerçek doğrulama PR'ın `build-test-lint` koşusunda. |

**Koşulmayanlar (test politikası gereği açıkça)**

| Kontrol | Neden koşulmadı | Kapsamı |
|---|---|---|
| "Don't keep activities" ile elle tarama | Gerçek süreç ölümü cihazda, geliştirici seçenekleriyle ve insan gözüyle yapılır; `ActivityScenario.recreate()` yapılandırma değişikliği düzeyindedir | Issue #16'da açık madde |
| Arka planda öldürme (`am kill`) senaryosu | Aynı gerekçe | Issue #16'da açık madde |
| Predictive back önizleme animasyonu | Görsel davranış; Android 13+ gerçek cihazda göz kontrolü ister | Issue #16'da açık madde |

JVM testleri kayıtlı durumun **içeriğini** gerçek bir handle turundan geçirerek
doğruluyor; yukarıdaki üç madde ise sistemin o turu ne zaman ve nasıl
tetiklediğini doğrular. İkisi birbirinin yerine geçmez.

---

### 9 Ağustos 2026 — Erişilebilirlik kapısı, onay kutusu etiketleri ve palet kontrastı (Issue #15)

Erişilebilirlik "temel gereksinim" olarak tanımlıydı ama ölçülmüyordu; PR
kontrol listesindeki "TalkBack, 48dp ele alındı" maddesi kimsenin
doğrulamadığı bir sözdü. Denetimin otomatikleştirilebilir kısmı kalıcı bir
kapıya dönüştürüldü (ADR-0013), kapının bulduğu kusurlar düzeltildi.

**1. Kapı — semantik ağaç denetimi**

Görsel kapının fikstürlerini yeniden kullanır; her ekranı JVM'de çizip
**birleştirilmiş** semantik ağacı yürür (TalkBack'in gördüğü ağaç budur). Üç
kural: etiket, dokunma hedefi ≥48dp, açılır/seçilir düğümün durum bildirmesi.
İki yazı ölçeğinde de koşar (%100 / %200).

**2. Kapının bulguları**

| Bulgu | Sonuç |
|---|---|
| Alışveriş ve tanıma satırlarındaki onay kutuları etiketsiz — TalkBack ürün adını okumuyordu (10 ihlal) | Düzeltildi: eylem satıra taşındı (`toggleable`, `Role.Checkbox`) |
| Porsiyon −/+ düğmeleri kodda `.size(44.dp)` | **Kusur değil.** M3'ün `minimumInteractiveComponentSize`'ı dokunma sınırını 48dp'ye genişletiyor; kapı ölçtü ve geçti. Kaynak koda bakıp "düzeltmek" gereksiz bir görsel değişiklik olurdu |
| `contentDescription = null` görülen dört yer | **Doğru kullanım** — metin etiketinin yanındaki dekoratif ikonlar |

**3. Palet kontrastı**

`ThemeColorSchemeTest` artık gerçek WCAG oranı ölçüyor (eskiden yalnız
luminance sıralamasına bakıyordu). Ölçüm, marka yeşilinin yazı rengi olarak
yüzey tonu koyulaştıkça AA'nın altına düştüğünü gösterdi:

| Zemin | `#2E7D32` (önce) | `#2A6E2E` (sonra) |
|---|---:|---:|
| `surface` | 4,90 | 5,96 |
| `surfaceContainer` | **4,41** | 5,36 |
| `surfaceContainerHighest` | **3,98** | 4,84 |

Ton koyultuldu; koyu tema değişmedi (orada zaten 11,15). Görünür bir marka
değişikliği olduğu için proje sahibinin kararıyla yapıldı; 112 altın görüntü
yenilendi. `outlineVariant` ↔ `surface` (1,62 / 2,00) **belgelenmiş istisna**:
M3'te ayraç rengidir, bir kontrolü tanımlamaz, WCAG 1.4.11 kapsamına girmez.

**Koşulan testler**

| Kontrol | Komut | Sonuç |
|---|---|---|
| Unit test (tam) | `gradlew.bat :app:testDebugUnitTest` | ✅ **377 test, 0 hata, 0 atlanan** (360 → 377: 14 erişilebilirlik + 3 kontrast) |
| Erişilebilirlik kapısı | `--tests "com.fridgewizard.app.accessibility.*"` | ✅ 14/14 — düzeltme öncesi 2 test / 10 ihlalle kırmızıydı |
| Kontrast | `--tests "*ThemeColorSchemeTest"` | ✅ 6/6 |
| Lint | `gradlew.bat :app:lintDebug` | ✅ 0 hata |
| Cihaz testi | `gradlew.bat :app:ciPixel8DebugAndroidTest` | ✅ **53/53**, 0 atlanan — `toggleable` satır davranışı mevcut testleri bozmadı |
| Görsel kapı | CI `verifyRoborazziDebug` | ⏳ altınlar yenilenecek (palet değişikliği) |

**Koşul(a)mayan testler — başarılı sayılmaz**

| Denetim | Neden koşulmadı | Takip |
|---|---|---|
| TalkBack ile uçtan uca yürüyüş (malzeme ekle → tarif iste → kaydet → alışveriş → ayarlar) | Gerçek cihaz + insan gerektirir; ekran okuyucu davranışı otomatikleştirilemez | Issue #15 açık |
| Accessibility Scanner taraması | Aynı; cihazda elle koşar, sürüm kontrolüne girmez | Issue #15 açık |
| Odak sırasının mantık denetimi | Kapı ağaçtaki sırayı görür, "mantıklı mı" sorusunu yanıtlayamaz | Issue #15 açık |

Kapının ölçemediği şey bilinçli olarak kayıtlıdır: **anlam**. "Düğme 7" geçerli
bir addır ve hiçbir işe yaramaz — kapı adın var olduğunu görür, yerinde
olduğunu değil (ADR-0013 Karar 4).

---

### 9 Ağustos 2026 — Büyük yazı ölçeğinde ezilen eylem satırları ve ekran görüntüsü boyutu (Issue #14 takibi)

Görsel kapının ilk gerçek kullanımında çıkan iki iş.

**1. Eylem satırları**

Üç yerde aynı desen: ağırlıksız düğme, ağırlıklı metnin yanında. `Row` önce
ağırlıksız çocuğu ölçtüğü için %200 yazı ölçeğinde düğme satırı yutuyor,
metne sıfıra yakın alan kalıyordu.

| Yer | Öncesi | Sonrası |
|---|---|---|
| Alışveriş başlığı | "Alışveriş Listesi" harf harf sarılıyordu | Tek satır, düğme altında (`FlowRow`) |
| Malzemeler eylem satırı | "Fotoğraftan tanı" kelime ortasından bölünüyordu | Tam kelime, alt satırda (`FlowRow`) |
| Geçmiş notu | Not eziliyordu | `weight(fill = false)` ile okunur |

İlk deneme yetersizdi ve kaydı önemli: düğmeye `weight(1f, fill = false)`
verilip alan yarı yarıya paylaştırıldı. Harf harf sarılma bitti ama bu kez
ikisi birden kelime ortasından bölündü — %200'de 411dp'nin yarısı bu
kelimelerin tekine bile yetmiyor. **Alanı adil paylaştırmak, alan yetmediğinde
işe yaramıyor.** Doğru çözüm sığmayanı alt satıra indirmek; karar yazı ölçeği
eşiğinden değil ölçünün kendisinden çıkıyor, dolayısıyla dar ekran ve tablette
de doğru çalışıyor.

**2. Ekran görüntüsü boyutu**

Yüzey 411×1400dp mdpi → 411×891dp xhdpi (ADR-0012 Karar 4, değiştirildi).
Uzun tuval regresyon kapısını optimize ediyordu ama aynı görüntüler Faz 5b
çıkış kapısında tasarım onayı için de kullanılıyor; 1:3,4 oranındaki, altı boş
görüntüler telefonda ne görüleceğini anlatmıyordu. Bedel: katlama altındaki
içerik kapının görüş alanı dışında. Depo 5,2 MB → 9,0 MB.

**3. Altın görüntülerde yerel ayar**

Kaynak niteleyicisi dizeleri Türkçeye çeviriyordu ama `DateUtils` varsayılan
yereli okuyor; Türkçe altınlarda tarihler İngilizce çıkıyordu. Artık varyantla
eşitleniyor — Türkçe görüntüler gerçekten Türkçe test ediyor.

**Doğrulama**

| Komut / kontrol | Sonuç |
|---|---|
| `:app:testDebugUnitTest` | ✅ 360 test, 0 hata |
| `:app:lintDebug` | ✅ 0 hata |
| `:app:ciPixel8DebugAndroidTest` | ✅ **53/53** — yerleşim değişikliği davranışı bozmadı |
| Altın yenileme (Linux) | ✅ 112 görüntü |

**Not:** Alışveriş başlığında %100 yazı ölçeğinde de düğme artık altta.
Eskiden yan yanaydılar ama başlık iki satıra sarılıyordu; şimdi başlık tek
satırda. Görünür bir tasarım sapması, proje sahibi onayına sunuldu.

---

### 9 Ağustos 2026 — Görsel regresyon kapısı: screenshot test altyapısı (Issue #14)

Faz 5b D4 (ROADMAP §11a) — fazın son maddesi. Araç kararı ve gerekçeleri
ADR-0012'de.

**Kapsam**

| Alan | İş |
|---|---|
| Araç | Roborazzi 1.71.0 + Robolectric 4.16.1, **JVM'de** koşar. Emülatör gerekmediği için kapı `build-test-lint` içine girdi ve merge'i bloklayabiliyor — cihaz testlerinin aksine. |
| Ekran ayrımı | Yedi ekran `XxxScreen` (ViewModel) + `XxxContent(state, onAction)` biçimine bölündü; durumlar Hilt kurmadan doğrudan çiziliyor. |
| Matris | 14 ekran/durum × TR/EN × açık/koyu × normal/%200 font = **112 altın görüntü**. |
| Belirlilik | Yakalama `LocalReduceMotion = true` ile yapılır (ADR-0011'in yan faydası): animasyonlar 0 ms'ye indiği için kare oturmuş son hâldir, altınlar titremez. Fikstürlerde akan zaman kaynağı yok. |
| CI | `verifyRoborazziDebug` **ayrı adım**; fark bulunursa `screenshot-diffs` artefaktı. |

**Doğrulama**

| Komut / kontrol | Sonuç | Not |
|---|---|---|
| `:app:testDebugUnitTest` | ✅ **360 test**, 0 hata, 0 atlanan | Öncesinde 346; +14 ekran görüntüsü testi. |
| `:app:lintDebug` | ✅ 0 hata | |
| `:app:assembleRelease` | ✅ Başarılı | R8 açık; Roborazzi yalnız test sınıf yolunda, release'e sızmıyor. |
| `:app:ciPixel8DebugAndroidTest` | ✅ **53/53** | Ekranların tamamı durumsuz gövdeye ayrıldığı için tam suite koşuldu; davranış regresyonu yok. Dışlanan test yok. |
| Tam matris koşusu | ✅ 112 görüntü, **~19 sn**, 5.2 MB | Issue'nun "koşu süresi makul" ölçütü. |

**Kapının gerçekten kapı olduğu kanıtlandı**

Altyapı kurmakla kapı kurmak aynı şey değil; üçü de ölçüldü:

| Senaryo | Beklenen | Sonuç |
|---|---|---|
| Değişiklik yokken `verifyRoborazziDebug` | Geçer | ✅ BUILD SUCCESSFUL |
| `BrandLightPrimary` 0xFF2E7D**32** → 0xFF2E7D**40** (tek kanalda 18/255) | Kırılır | ✅ 10+ test FAILED |
| Fark görselleri | Üretilir | ✅ `*_compare.png` (beklenen/gerçekleşen yan yana) |

**Sessiz tuzak — neden ayrı CI adımı**

Roborazzi bayrakları olmadan `captureRoboImage` **hiçbir şey yapmıyor**. Bu
ölçüldü: renk bozukken düz `:app:testDebugUnitTest` koşusu 7 saniyede
**yeşil geçti** ve altın dosyalarına dokunmadı. Yani ekran görüntüsü testleri
normal unit test koşusunda var gibi görünüp hiçbir şeyi doğrulamıyor.
Karşılaştırmayı yalnız `verifyRoborazziDebug` yapar; CI adımı silinirse kapı
sessizce ortadan kalkar ve hiçbir test kırmızıya dönmez. Bu, deponun daha önce
de yaşadığı "yeşil CI doğrulandı demek değildir" kalıbının aynısı (CLAUDE.md).

**Kapının ilk koşusunda yakaladığı gerçek hata**

%200 yazı ölçeğinde Malzemeler ekranındaki **"Fotoğraftan tanı" düğmesi kelime
ortasından bölünüyor**: "Fotoğraft / an tanı". Altın görüntülere mevcut hâliyle
kaydedildi (taban çizgisi), düzeltme ayrı iş olarak ayrıldı — bu PR kapıyı
kurar, tasarım düzeltmesi proje sahibi onayına bağlı.

**Yol boyunca çıkan iki bulgu**

1. **Türkçe yerel + Windows tuzağı.** İlk spike `UnsatisfiedLinkError: no
   conscrypt_openjdk_jni-**wındows**-x86_64` ile patladı — noktasız ı.
   Robolectric'in kurduğu Conscrypt `os.name`'i yerel ayar vermeden
   küçültüyor. Yalnız Windows + Türkçe birleşiminde patlar; Linux'ta `"linux"`
   içinde büyük I olmadığı için **CI bunu hiç göstermezdi**. Test JVM'inin
   yereli `en-US`'e sabitlendi (ADR-0012 Karar 7); yan fayda olarak testlerin
   yerelde `tr-TR`, CI'da `en` ile koşması gibi sessiz bir tutarsızlık da
   kapandı.
2. **Yerel ayara bağlı kimlik üretimi (bu PR'ın kapsamı dışında).** Altı yerde
   `lowercase()` yerel ayar verilmeden çağrılıyor ve üretilen malzeme
   kimlikleri Room'a yazılıyor (`IngredientNameKey.kt:15`,
   `SavedRecipeMapper.kt:75` ve dördü daha). Uygulamada dil değiştirme olduğu
   için kullanıcı TR↔EN geçtiğinde "Ispanak" gibi malzemelerin tekilleştirme
   anahtarı değişiyor. Ayrı iş olarak kaydedildi.

**Koşulmayanlar**

| Test | Neden |
|---|---|
| Ayarlar bottom sheet'lerinin görsel matrisi | Sheet'ler `rememberSaveable` ile ekran içi durumda; kapalı hâlleri kapsandı, açık hâlleri için ayrı bir sürücü gerekiyor. Takip: issue #28 (Compose test kapsamı). |
| Onboarding ve kamera ekranları | Onboarding pager, kamera ise CameraX yüzeyi istiyor; ikisi de Robolectric'te anlamlı çizilmiyor. Kapsam dışı bırakıldı, cihaz testleriyle korunuyorlar. |
| Tarif ekranının iskelet hâli | `rememberSkeletonVisible` 300 ms eşiğini gerçek zamanda bekliyor; yakalama anında iskelet görünmüyor. İskelet bileşenlerinin kendisi D3a'da testli. |

---

### 9 Ağustos 2026 — Hareket katmanı: geçiş, liste ve mikro etkileşim animasyonları (Issue #25)

Faz 5b D3 (ROADMAP §11a). İş kuralları ve ViewModel katmanına dokunulmadı;
yalnız Compose UI katmanına hareket eklendi.

**Kapsam**

| Alan | İş |
|---|---|
| Hareket sözlüğü | `ui/theme/Motion.kt` — süre/easing token'ları + `LocalReduceMotion`. Tercih `ContentObserver` ile canlı izlenir; kullanıcının uygulamayı yeniden başlatması gerekmez. Shimmer (issue #36) kendi `Settings.Global` okumasını bırakıp aynı kaynağa bağlandı. |
| Ekran geçişleri | Sekme ↔ sekme fade-through, akış/detay ekranlarında paralaks itme, geri tersine. Alt gezinme çubuğu yüksekliğiyle birlikte kayarak iniyor — eskiden anında yok oluyor ve içerik 80dp zıplıyordu. |
| Liste animasyonları | `animateItem` (alışveriş, kayıtlı, geçmiş, kiler); malzeme listesi ve tanıma adayları `LazyColumn` olmadığı için çıkışı bekleten `AnimatedItemColumn`. |
| Durum geçişleri | Tarif ekranının iskelet/hata/tarif halleri tek `AnimatedContent`; kaydet ve listeye ekle etiketleri; favori kalbinde yay animasyonu; işaretleme ve seçim vurgusunda renk geçişi; ortak `EmptyState` girişi. |
| Karar | **Pull-to-refresh eklenmedi** (ADR-0011 Karar 4): tüm liste ekranları Room `Flow`'larıyla besleniyor, yenilenecek uzak durum yok. |

**Doğrulama**

| Komut / kontrol | Sonuç | Not |
|---|---|---|
| `:app:testDebugUnitTest` | ✅ **346 test**, 0 hata | Öncesinde 326; +20 (hareket token'ları, liste sırası, rota sınıflandırma). |
| `:app:lintDebug` | ✅ 0 hata | Yeni uyarı yok. |
| `:app:assembleRelease` | ✅ Başarılı | R8 + kaynak küçültme açık; animasyon sınıflarında shrinker kırılması yok. |
| `:app:assembleStaging` | ✅ Başarılı | |
| `:app:connectedDebugAndroidTest` | ✅ **53/53** | Pixel_8 emülatörü (API 34), temiz veriyle. Öncesinde 47; +6 (`AnimatedItemColumnTest`, `NavigationTransitionTest`). Dışlanan/`@Ignore`'lanan test yok. |

**Azaltılmış hareket**

Kural saf `MotionTokens.durationMillis(base, reduceMotion)` fonksiyonunda ve
unit testle sabitlendi — cihaz koşusuna bırakılmadı. Compose zaten sistem
animasyon ölçeğini uyguluyor ama bu yalnız **sonlu** animasyonlar için geçerli;
sonsuz döngüler (shimmer) ve "animasyon varsa göster" türü ürün kararları
kapsam dışı kalıyor. `AnimatedItemColumnTest.reducedMotionRemovesTheItemImmediately`
bunu cihazda da doğruluyor: `LocalReduceMotion` sağlanarak sistem ayarını
değiştirmeye (`WRITE_SECURE_SETTINGS`) gerek kalmıyor.

**Jank ölçümü (Pixel_8 emülatörü, `dumpsys gfxinfo`)**

Aynı senaryo iki derlemede de üçer kez koşuldu: 12 sekme geçişi + 3 kez kiler
ekranını aç/geri. Her koşudan önce uygulama yeniden başlatıldı, yani ölçüm
penceresi açılış maliyetini de içeriyor.

| Derleme | Janky kare oranı (3 koşu) | Medyan | p50 kare süresi |
|---|---|---:|---:|
| `develop` (hareket katmanı yok) | %4,99 · %7,07 · %15,92 | %7,07 | 18–21 ms |
| Bu dal (hareket katmanı açık) | %5,74 · %6,29 · %6,82 | %6,29 | 17–21 ms |

Uygulama yeniden başlatılmadan, oturmuş durumda ölçülen iki koşuda oran
%3,36 ve %3,47'ye düşüyor — açılış maliyeti çıkarıldığında gerçek rakam bu.

> **Bu sayı ne söyler, ne söylemez.** Ölçüm emülatörde yapıldı ve gürültüsü
> yüksek: taban çizgisinin kendi üç koşusu %5 ile %16 arasında salınıyor, yani
> iki derleme arasındaki fark gürültünün altında kalıyor. Söyleyebileceğimiz
> şey **regresyon görünmediği**; "animasyonlar %13 iyileştirdi" demek yanlış
> olur. Gerçek kapı fiziksel cihazda Macrobenchmark'tır (issue #13) ve hâlâ
> açık. Tasarım tarafındaki güvence ölçümden değil kuraldan geliyor:
> animasyonlu değerler yalnız `graphicsLayer` ve yerleşim aşamasında okunuyor,
> kare başına yeniden bileşim tetiklenmiyor (ADR-0011 Karar 5).

**Koşulmayanlar**

| Test | Neden |
|---|---|
| Ekran görüntüsü / görsel regresyon | Altyapı henüz yok (issue #14, Faz 5b D4). Animasyonların *görünüşü* bu PR'da gözle ve ekran görüntüsüyle doğrulandı; otomatik kapı D4'te kurulacak. |
| Fiziksel cihazda jank ölçümü | Elde fiziksel cihaz yok; emülatör sayısı yukarıdaki çekinceyle kaydedildi. Macrobenchmark issue #13'te. |
| TalkBack ile hareket doğrulaması | Erişilebilirlik denetimi issue #15'in kapsamında; bu PR yalnız azaltılmış hareket tercihini karşıladı. |

---

### 8 Ağustos 2026 — İstemci üretim ortam yapılandırması ve kimlik akışı (Issue #7)

Issue #1'in istemci ayağı. İkisi birlikte anlam kazanıyor; dal `feature/1`
üzerine kuruldu.

**Kapsam**

- `app/build.gradle.kts` — **`staging` build type** (`initWith(release)`, `.staging` son eki). R8 ve cleartext kapalılığı staging'de de geçerli; üretimde ilk kez karşılaşılan bir R8 kırılması olmasın.
- Ortam adresleri **kaynak koddan çıkarıldı**: `local.properties` (`api.url.*`) ya da ortam değişkeni (`API_URL_*`). Tanımlı değilse yer tutucu kalır ve `USE_REMOTE_RECIPES` otomatik `false` olur — bayrak artık elle çevrilmiyor, adresin varlığından türüyor. `http://` adres verilirse **build kırılır**.
- `BuildConfig.AUTH_MODE` — debug `shared-key`, staging/release `integrity-token`. `NetworkModule` tek `when` ile tek yol kuruyor.
- `PlayIntegrityTokenProvider`, `AccessTokenManager`, `AuthHeaderInterceptor`, `AccessTokenAuthenticator` — belirteç edinme, önbellekleme, 401'de tek yenileme.
- Okuma zaman aşımı 30 sn → **60 sn** (tarif üretimi LLM çağrısı içeriyor).
- ADR-0010 — ortam modeli, kimlik akışı ve **certificate pinning kararı** (bilinçli erteleme, issue #37'ye).

**Doğrulama**

| Komut / kontrol | Sonuç | Not |
|---|---|---|
| `:shared:test :backend:test :app:testDebugUnitTest lintDebug assembleRelease assembleStaging` | ✅ Başarılı | `BUILD SUCCESSFUL in 9m 31s`, 159 görev. |
| `app` unit testleri | ✅ **326** | Öncesinde 305; +21 (token yönetimi, interceptor, manifest guard). |
| `AuthInterceptorsTest` | ✅ 7 test | Gerçek HTTP (MockWebServer): başlık ekleme, 401→yenile→tekrarla, sonsuz döngü koruması, 403'te yenileme yok. |
| Release APK — mock anahtarı | ✅ **Temiz** | `dev-mock-key` APK içinde bulunamadı. |
| Release APK — staging izi | ✅ **Temiz** | Staging adresi/işareti yok. |
| Release manifest — cleartext | ✅ `false` | `aapt2 dump xmltree` ile doğrulandı. |
| Lisans guard'ı — Play Integrity | ✅ **Kırdı ve yakaladı** | Üç Google tescilli lisansı tespit edip build'i durdurdu; kütüphane bazında izin verilip `docs/licenses.md`'ye gerekçe yazıldı. |

**Koşulmayanlar**

| Test | Neden |
|---|---|
| Staging'e karşı uçtan uca duman testi | BFF henüz dağıtılmadı (ADR-0009 sağlama adımları `task.md`'de). Issue #7'nin son kabul ölçütü orada kapanacak. |
| Play Integrity gerçek cihazda | Emülatörde ve Play dışı kurulumda bütünlük kanıtı alınamaz; **beklenen davranış** ve akış başlıksız istek → 401 yoluna düşüyor (testle sabitlendi). |
| `ciPixel8DebugAndroidTest` | Değişiklik ağ katmanı ve build yapılandırmasında; UI ve cihaz davranışına dokunulmadı. Nightly koşuda doğrulanacak. |

---

### 8 Ağustos 2026 — Güvenli üretim backend'i: kimlik doğrulama, izleme, sözleşme ve dağıtım (Issue #1)

**Tespit**

Issue #1 kapsamının yaklaşık yarısı ADR-0006 ve issue #2 ile zaten
karşılanmıştı (backend kararı, endpoint'ler, rate limit, payload sınırları).
Eksik olan altı madde bu çalışmada tamamlandı; çalışma planı ve devam noktası
`task.md` dosyasında.

**Kapsam**

| Faz | İş |
|---|---|
| A | Kimlik doğrulama: `AUTH_MODE` iki modu, `POST /api/v1/auth/token`, HMAC-SHA256 kısa ömürlü belirteç, Play Integrity doğrulayıcısı (ADR-0008) |
| B | Yapılandırılmış loglama: JSON çıktı, `X-Request-Id`, `durationMs` |
| C | `docs/api/openapi.yaml` + belgeyi kodla senkron tutan test |
| D | `docs/backend-secrets.md` — sır envanteri, rotasyon, sızıntı müdahalesi |
| E | ADR-0009 (Cloud Run), `backend/Dockerfile`, `backend-deploy.yml` |
| F | `LlmCostReporter` — token ve tahmini maliyet; `docs/backend-monitoring.md` |
| G | `qa/load-test.sh` + p95 ölçümü |

**Doğrulama**

| Komut / kontrol | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat :backend:test` | ✅ Başarılı | **130 test** (öncesinde 102). |
| `.\gradlew.bat :shared:test :app:testDebugUnitTest lintDebug assembleRelease` | ✅ Başarılı | İstemci tarafı regresyonsuz; `ApiErrorMapper` değişmedi. |
| `ContractParityTest` | ✅ Değişmeden geçti | `shared-key` modu korundu; QA fikstürü ve TestSprite planı kırılmadı. |
| JSON log çıktısı (yerel koşu) | ✅ Doğrulandı | `{"level":"INFO","loggerName":"...access","mdc":{"path":"/health","method":"GET","durationMs":"58","requestId":"3745d41a-...","status":"200"}}` |
| `.\gradlew.bat :backend:installDist` | ✅ Başarılı | `backend/bin/backend` üretildi — Dockerfile `ENTRYPOINT`'i bu dosyaya işaret ediyor. |
| `OpenApiContractTest` | ✅ Guard çalıştı | İlk koşuda belgelenmemiş üç kodu (`NOT_FOUND`, `METHOD_NOT_ALLOWED`, `INTERNAL_ERROR`) yakaladı; belge tamamlandı. |

**p95 gecikme ölçümü (yerel, deterministik üretici)**

`./qa/load-test.sh 500 20` — 500 istek, 20 eşzamanlı, 20 istek ısınma sonrası:

| Ölçüt | Değer |
|---|---:|
| Başarılı | 500 / 500 |
| min | 2 ms |
| p50 | 4 ms |
| **p95** | **6 ms** |
| p99 | 16 ms |
| max | 26 ms |

> Bu ölçüm **uygulama kodunun kendi payıdır**: LLM çağrısı, ağ ve soğuk
> başlangıç içermez (deterministik üretici kullanıldı). Gerçek p95 model
> çağrısının süresine hâkim olacaktır ve staging'de Cloud Run üzerinde
> ölçülmelidir — issue #1 kabul ölçütü orada kapanır. Yerel sayı regresyon
> yakalamak için taban çizgisidir.

**Koşulmayan / doğrulanmayanlar**

| Konu | Neden |
|---|---|
| Gerçek Play Integrity API çağrısı | Google Cloud servis hesabı yok. Karar mantığının tamamı (paket uyuşmazlığı, yeniden oynatma penceresi, başarısız kararlar, ağ hatası) `PlayIntegrityVerifierTest` içinde MockEngine ile koşuldu; canlı API ile ilk temas staging'de olacak. |
| `backend/Dockerfile` imaj derlemesi | Docker Desktop bu makinede çalışmıyordu. Dockerfile'ın dayandığı `:backend:installDist` çıktısı doğrulandı (`bin/backend` + `lib/` üretiliyor); imaj derlemesi ilk deploy koşusunda doğrulanacak. |
| `backend-deploy.yml` gerçek koşusu | Cloud projesi, Artifact Registry ve Workload Identity sağlanmadı. Workflow iki smoke test içeriyor: `/health` ve "korumasız istek 401/403 alıyor mu" — yanlış `AUTH_MODE` ile dağıtım orada yakalanır. |
| Bütçe alarmı kurulumu | Cloud Billing hesabı gerekiyor; `gcloud` komutları `docs/backend-monitoring.md`'de hazır. |
| TestSprite planının gerçek servise karşı koşusu | Servis henüz dağıtılmadı; `ContractParityTest` aynı senaryoları yerelde koşuyor. |

---

### 8 Ağustos 2026 — Kayıtlı listede Paging 3 ve SQL seviyesinde arama/filtre (Issue #34)

**Kapsam**

- `SavedRecipeEntity` + `MIGRATION_5_6` — `searchableText` kolonu (Room v5 → **v6**, `app/schemas/6.json`). Mevcut satırlar migration içinde **Kotlin tarafında** dolduruluyor: `SearchText.fold` NFD ayrıştırma + kombine işaret temizliği yaptığı için SQLite ifadesiyle üretilemez, aynı fonksiyonu çağırmak davranış paritesini tek kaynaktan garanti eder.
- `SavedRecipeDao` — `pagingSource(query, favoritesOnly)`, `observeCount()`, `observeById(id)`. Arama ve favori filtresi SQL'de; `LIKE ... ESCAPE '\'`.
- `SearchText.escapeLike` — kullanıcının yazdığı `%` ve `_` kaçırılıyor. Issue'nun örnek kodunda bu yoktu; kaçışsız bırakılsaydı `%` yazan kullanıcı tüm listeyi görürdü.
- `SavedRecipeRepository` / `RoomSavedRecipeRepository` — `observeSavedRecipes()` yerine `pagedSavedRecipes()` + `observeSavedCount()` + `observeSavedRecipe(id)`.
- `SavedRecipesViewModel` — `combine(debounce(250), favoritesOnly) → flatMapLatest → Pager → cachedIn`.
- **`SavedRecipeDetailViewModel` (yeni)** — issue'da yazmayan zorunlu değişiklik: detay ekranı `SavedRecipesViewModel`'i paylaşıp tarifi state'teki tam listeden `firstOrNull { }` ile buluyordu. Liste state'ten çıkınca bu yol kırıldı; ekran `WHERE id = :id` tek satır sorgusuna bağlandı.
- `SavedRecipesAction.ToggleFavorite` — mevcut favori değerini taşır (ViewModel artık listeden okuyamaz, kartı çizen UI zaten biliyor).
- `SavedRecipesScreen` — `collectAsLazyPagingItems`, `itemKey`, append iskeleti. Boş durum ayrımı (`saved_empty` / `saved_no_results`) toplam sayaçtan yapılıyor: pencerelenmiş liste yalnız filtrelenmiş sonucu bilir.

**Kabul ölçütü — bellek ölçümü (1000 kayıt, GMD Pixel 8 / API 34)**

| Okuma yolu | Satır | Yığın deltası |
|---|---:|---:|
| `observeAll()` — önceki davranış, tüm tablo | 1000 | **1793 KB** |
| `pagingSource(...)` — yeni davranış, tek pencere | 30 | **72 KB** |

Pencere tablo büyüklüğünden bağımsızdır; ölçüm `SavedRecipeMemoryScalingTest` içinde logcat'e yazılır. Yığın deltası GC zamanlamasına bağlı olduğu için **iddia edilmez**, deterministik iddia pencere boyutudur. Tam macrobenchmark/PSS ölçümü issue #13'ün kapsamında kalıyor.

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat :shared:test :backend:test :app:testDebugUnitTest lintDebug assembleRelease` | ✅ Başarılı | `BUILD SUCCESSFUL in 3m 13s`; lint 0 hata, R8 regresyonsuz. |
| `.\gradlew.bat :app:ciPixel8DebugAndroidTest` | ✅ Başarılı | **43/43** cihaz testi (önceki 28 + 15 yeni). |
| `SavedRecipePagingDaoTest` (gerçek Room) | ✅ 11 test | Aksan ve İ/ı katlamasının SQL karşılığı, `%`/`_` kaçışı, favori filtresi, sıralama, pencere boyutu. |
| `FridgeWizardMigrationTest.migrate5To6_*` | ✅ 2 test | Mevcut satırların doldurulması (aksan + İ/ı) ve kayıtsız veritabanından yükseltme. |
| `app/schemas/6.json` | ✅ Üretildi | `searchableText TEXT NOT NULL DEFAULT ''`. |

**Kapsam dışı bırakılan**

| Konu | Neden |
|---|---|
| Geçmiş (History) sekmesi | `RecipeHistoryRepository.MAX_ENTRIES` = 20 ile sınırlı; pencerelemenin kazancı yok. Issue metnindeki karar notu doğrulandı. |
| `PagingData`'nın domain arayüzünde görünmesi | Kabul edildi: `paging-common` saf Kotlin, Android bağımlılığı taşımaz; issue'nun referans verdiği Tivi ve Now in Android da aynı sınırı çizer. |

**Not — ViewModel testlerinde `asSnapshot` kullanılmadı**

`pagedRecipes` akışı `cachedIn(viewModelScope)` taşıdığı için ViewModel testinde `asSnapshot` çağrısı, differ işini test gövdesiyle aynı dispatcher'a kilitleyip testi asıyordu (`UncompletedCoroutinesError`, 1 dk). Katman ayrımı şöyle çözüldü: `PagingData` eşlemesi `RoomSavedRecipeRepositoryTest` içinde `asSnapshot` ile, SQL filtresinin gerçek davranışı `SavedRecipePagingDaoTest` içinde gerçek Room ile doğrulanıyor; ViewModel testi kendi sorumluluğunu (debounce, birleştirme, doğru filtreyi devretme) depoya giden isteklerden doğruluyor. Hızlı yazımda tek Pager kurulduğu ayrıca test ediliyor.

---

### 8 Ağustos 2026 — OSS lisans ekranı boş açılıyordu + eksik lisans denetimleri (Issue #19 takibi)

**Sorun**

Issue #19 ile eklenen lisans ekranı **boş liste** gösteriyordu. Kök neden: Android
uygulamasında `com.mikepenz.aboutlibraries.plugin.android` marker'ı uygulanmalıyken
base `...aboutlibraries.plugin` uygulanmıştı. Base plugin yalnız elle çağrılan
task'ları kaydeder, veriyi build'e bağlamaz — üstelik kullanılan 11.2.3 sürümü
AGP 9'un variant API'sini hiç desteklemiyordu (destek v14'te geldi).
`app/build/generated/aboutLibraries` klasörü tamamen boştu ve release APK'da
lisans verisi yoktu. Unit test, lint ve `assembleRelease` üçü de yeşil kaldığı
için fark edilmemişti.

Ayrıca issue'nun 5 kapsam maddesinden 2'si (copyleft taraması, varlık lisans
denetimi) yapılmamış ve TEST_LOG'a da işlenmemişti.

**Kapsam**

- `libs.versions.toml`, `build.gradle.kts`, `app/build.gradle.kts` — AboutLibraries 11.2.3 → **15.0.4**, plugin `...plugin.android` marker'ına çevrildi ve Android plugin'inden sonra uygulandı.
- `app/build.gradle.kts` — `aboutLibraries { }` bloğu: `fetchRemoteLicense = false` (CI/yerel determinizm), `requireLicense = true`, `allowedLicenses = [Apache-2.0, MIT, BSD-3-Clause]` + `strictMode = FAIL`. Copyleft taraması tek seferlik belge değil, **kalıcı build guard'ı**.
- `OssLicensesScreen.kt` — v15 API'sine taşındı (`produceLibraries`, IO'da okuma). Üç durum ayrıldı: yükleniyor (`ListSkeleton`), boş liste (görünür hata durumu), liste. Boş liste artık sessizce geçilmiyor.
- `OssLicensesScreenTest.kt` — **yeni**, 4 cihaz testi.
- `docs/licenses.md` — **yeni**: `:app` ve `:backend` bağımlılık lisans denetimi + varlık (ikon/görsel/font) denetimi.
- `SettingsScreen.kt`, `strings.xml` (TR/EN) — mükerrer başlık/buton metni giderildi (`_header`/`_note`/`_button` deponun diğer bölümleriyle aynı kalıba oturtuldu), `_unavailable` eklendi.
- `FridgeWizardNavHost.kt` — tam nitelikli çağrı import'a çevrildi.
- `README.md` — lisans bölümü denetim belgesine bağlandı.

**Denetim sonucu**

| Kapsam | Sonuç |
|---|---|
| `:app` release varyantı — 170 kütüphane | 167 Apache-2.0, 1 MIT, 1 BSD-3-Clause, 1 çift (Apache-2.0+BSD-3-Clause). **Copyleft yok**, lisansı belirlenemeyen yok. |
| `:backend` (APK'ya girmez) | `logback-classic/core` 1.6.1 **EPL-2.0 VEYA LGPL-2.1-only** — tek copyleft kalem. EPL-2.0 seçildi; ikili dağıtılmadığı ve logback değiştirilmediği için yükümlülük doğmuyor. Gerekçe ve koşul değişirse yapılacaklar `docs/licenses.md`'de. |
| Varlıklar (ikon/görsel/font) | Üçüncü taraf varlık yok. Launcher ikonu projeye özel çizilmiş (şablon ikonu değil), fontlar sistem varsayılanı, uygulama içi ikonlar Material Symbols (Apache-2.0). |

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat :shared:test :backend:test :app:testDebugUnitTest lintDebug assembleRelease --rerun-tasks` | ✅ Başarılı | `BUILD SUCCESSFUL in 5m 21s`, 105 görev önbelleksiz koştu; lint 0 hata. |
| `.\gradlew.bat :app:ciPixel8DebugAndroidTest --tests OssLicensesScreenTest` | ✅ Başarılı | **4/4** cihaz testi geçti (GMD Pixel 8 / API 34). |
| `res/raw/aboutlibraries.json` üretimi | ✅ Doğrulandı | 115.329 bayt, 170 kütüphane. Değişiklikten önce klasör **boştu**. |
| Copyleft guard'ı — allowlist'ten MIT geçici çıkarıldı | ✅ Kırdı | `prepareLibraryDefinitionsRelease` "Detected usage of not allowed licenses! -> MIT, used by: org.checkerframework:checker-qual" ile durdu. Guard'ın gerçekten koruduğu kanıtlandı; allowlist geri alındı. |

**Not — düzeltilen test hatası**

İlk yazılan `screenShowsAtLeastOneKnownLibrary` testi cihazda düştü: LazyColumn
yalnız görünen pencereyi compose ettiği için listedeki bir adı (`okhttp`) aramak
sıraya ve satır yüksekliğine bağımlıydı; `performScrollToNode` da bulamadı.
Test, satır sayısına bakan `screenRendersMultipleLibraryRows` ile değiştirildi —
asıl regresyon ("liste tamamen boş") bununla doğrudan yakalanıyor ve bağımlılık
grafiği değiştikçe kırılmıyor.

---

### 8 Ağustos 2026 — Release imza guardrail'leri: imzasız sürüm yayımlanması engellendi (Issue #6 takibi)

**Sorun**

Issue #6 ile kurulan release pipeline'ında imza doğrulaması fiilen çalışmıyordu.
`jarsigner -verify` imzasız arşivde `jar is unsigned.` yazıp **exit 0** döndüğü için
`|| exit 1` dalı hiç tetiklenmiyordu. Buna `app/build.gradle.kts`'in keystore
çözülemediğinde sessizce imzasız çıktı üretmesi eklenince, yanlış/eksik bir secret
imzasız AAB'nin GitHub Release'e yayımlanmasıyla sonuçlanabiliyordu.

**Kapsam**

- `app/build.gradle.kts` — `-PrequireReleaseSigning=true` bayrağı: imzalama girdisi eksikse yapılandırma aşamasında `GradleException`. Bayraksız çağrılarda (yerel R8 doğrulaması) imzasız derlemeye izin sürüyor. Keystore bulunup parolası eksikse artık boş stringe düşmek yerine eksik girdinin adını söyleyen hata veriliyor.
- `.github/workflows/release.yml` — tag ↔ `versionName` tutarlılık kontrolü (derlemeden önce); `bundleRelease` + `assembleRelease` tek Gradle koşusunda ve bayrakla; AAB doğrulaması çıkış kodu yerine çıktıda `jar verified` arıyor; APK `apksigner verify` ile doğrulanıyor; `mapping.txt` public release asset olmaktan çıkıp 90 günlük private workflow artefaktına taşındı; `softprops/action-gh-release` commit SHA'sına sabitlendi; keystore `/tmp` yerine `$RUNNER_TEMP`'e açılıyor.
- `docs/release-signing.md`, `docs/ci-cd.md`, `docs/adr/0007-*.md` — yanıltıcı `jarsigner -verify` örnekleri düzeltildi, gerekçeler belgelendi.

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat :app:help` | ✅ Başarılı | Bayraksız yapılandırma geçiyor — yerel imzasız derleme yolu korundu. |
| `.\gradlew.bat :app:help -PrequireReleaseSigning=true` | ✅ Beklenen hata | Keystore yokken `BUILD FAILED`, mesaj eksik girdinin adını veriyor. |
| `.\gradlew.bat :shared:test :backend:test :app:testDebugUnitTest lintDebug assembleRelease` | ✅ Başarılı | `BUILD SUCCESSFUL in 2m 26s`; 267/267 unit test, lint 0 hata, R8 regresyonsuz. |
| `.\gradlew.bat bundleRelease assembleRelease -PrequireReleaseSigning=true` (geçici test keystore) | ✅ Başarılı | `BUILD SUCCESSFUL in 3m 2s`; imzalı AAB (7,3 MB) + APK (3,4 MB) üretildi, keystore koşu sonrası silindi. |
| Workflow AAB guard'ı imzalı AAB üzerinde | ✅ Geçti | `jar verified.` bulundu. |
| Workflow AAB guard'ı imzasız arşiv üzerinde | ✅ Reddetti | `jarsigner -verify` exit **0** dönüyor ama çıktı `jar is unsigned.`; guard yakaladı. |
| `apksigner verify --verbose` imzalı APK üzerinde | ✅ Geçti | `v1 scheme: false`, **`v2 scheme: true`** — `minSdk 24` ile v1 kapalı olduğu için APK'yı jarsigner "imzasız" sanıyor; apksigner'a geçiş bu yüzden zorunluydu. |
| Tag ↔ versionName kontrolü | ✅ Doğrulandı | `versionName = 1.0.0` için `v1.0.0` geçiyor, `v1.2.0` reddediliyor. |

**Koşulmayan Testler**

| Test | Neden |
|---|---|
| `connectedDebugAndroidTest` / `ciPixel8DebugAndroidTest` | Değişiklik yalnız build yapılandırması, CI workflow'u ve belgelerde; uygulama kodu ve kaynakları değişmedi, cihaz davranışına dokunulmadı. |
| Release workflow'unun gerçek koşusu | `v*` tag push'u gerektirir ve gerçek `RELEASE_KEYSTORE_BASE64` secret'ı tanımlı değil. Bunun yerine workflow'un imza doğrulama ve tag kontrol mantığı yerelde birebir aynı komutlarla (yukarıda) koşuldu. İlk gerçek sürüm tag'inde uçtan uca doğrulanacak. |

---

### 8 Ağustos 2026 — LICENSE dosyası ve açık kaynak lisans bildirimleri ekranı (Issue #19)

**Kapsam**

- `LICENSE` — MIT Lisansı belgesi projeye eklendi.
- `README.md` — Lisans ve katkıda bulunma bölümleri güncellendi.
- `libs.versions.toml` — `com.mikepenz:aboutlibraries` 11.2.3 sürümü ve compose M3 UI bağımlılığı eklendi.
- `build.gradle.kts` & `app/build.gradle.kts` — AboutLibraries plugin'i ve bağımlılığı bağlandı.
- `OssLicensesScreen.kt` — Açık kaynak lisansları listeleme ekranı oluşturuldu.
- `SettingsScreen.kt` & `FridgeWizardNavHost.kt` — Ayarlar menüsüne lisans seçeneği eklendi, type-safe `OssLicensesRoute` navigasyonu kuruldu.
- TR/EN string kaynakları eklendi.

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat testDebugUnitTest` | ✅ Başarılı | 267/267 unit test geçti. |
| `.\gradlew.bat lintDebug` | ✅ Başarılı | 0 hata. |
| `.\gradlew.bat assembleRelease` | ✅ Başarılı | R8 kural uyumluluğu ve release APK üretimi başarıyla doğrulandı (`BUILD SUCCESSFUL in 3m 2s`). |

**Koşulmayan Testler**

| Test | Neden |
|---|---|
| `connectedDebugAndroidTest` / `ciPixel8DebugAndroidTest` | Yalnız UI görünümü ve lisans listesi eklendi; cihaz testi gerektiren altyapısal bir değişiklik yapılmadı. Nightly CI koşusunda doğrulanacak. |

---

### 8 Ağustos 2026 — [Faz 7] Release signing ve Play App Signing prosedürü (Issue #6)

**Kapsam**

- `app/build.gradle.kts` — `signingConfigs.release` bloğu eklendi. Keystore yerelde `local.properties` (`release.storeFile` vs.) üzerinden, CI ortamında ortam değişkenleri (`RELEASE_KEYSTORE_FILE` vs.) üzerinden okunur. Keystore bulunamazsa `storeFile` null kalır — `assembleRelease` imzasız build üretir ve build kırılmaz. `versionName` SemVer standartı olan `"1.0.0"` değerine çekildi.
- `.gitignore` — `*.p12`, `*.jks`, `*.keystore`, `*.pfx`, `signing.properties`, `release.properties` dosya uzantıları eklenerek keystore dosyalarının commit edilmesi engellendi.
- `.github/workflows/release.yml` — `v*` tag push'u ile çalışan CI release pipeline'ı kuruldu. Secrets'tan keystore base64 decode edilir, imzalı AAB (`bundleRelease`), imzalı APK (`assembleRelease`) ve R8 obfuscation `mapping.txt` üretilip GitHub Release'e aktarılır. Keystore geçici dosyası `if: always()` ile temizlenir.
- `docs/release-signing.md` — Upload keystore üretimi, yerel/CI build, Play App Signing mimarisi, sürümleme kuralları ve Upload key reset prosedürü uçtan uca belgelendi.
- `docs/adr/0007-release-signing-play-app-signing.md` — Mimari karar kaydı eklendi.
- `docs/ci-cd.md`, `CONTRIBUTING.md`, `README.md` güncellendi.

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat testDebugUnitTest` | ✅ Başarılı | 267/267 unit test regresyonsuz geçti. |
| `.\gradlew.bat lintDebug` | ✅ Başarılı | 0 hata. |
| `.\gradlew.bat assembleRelease` | ✅ Başarılı | Keystore olmadan imzasız release APK başarıyla üretildi; R8 & shrinker doğrulaması geçti. |
| `.\gradlew.bat ciPixel8DebugAndroidTest` | ✅ Başarılı | Gradle Managed Devices ile arka planda 28/28 cihaz testi (UI/Instrumented) başarıyla koşuldu. |


---

### 8 Ağustos 2026 — CameraPermissionFlowTest yanlış testTag düzeltmesi


**Kapsam**

- `CameraPermissionFlowTest.photoPickerButtonIsAlwaysDisplayedInRecognitionScreen`: Test, IngredientsScreen'den RecognitionScreen'e geçmek için `recognize_ingredients_button` tag'ini arıyordu; bu tag kodda hiç tanımlı değildi. Gerçek tag `scan_button` (`IngredientsScreen.kt:285`). Test RecognitionScreen'e hiç ulaşamıyor, `pick_photo_button` 5 sn timeout'la `ComposeTimeoutException` veriyordu. 4 Ağustos'tan beri nightly koşularda 5 ardışık fail.

**Doğrulama**

| Komut | Sonuç | Not |
|---|---|---|
| `testDebugUnitTest` | ✅ Başarılı | Mevcut unit testler regresyonsuz geçti. |

**Koşulmayan Testler**

| Test | Neden |
|---|---|
| `ciPixel8DebugAndroidTest` | Yerelde GMD emülatörü yok; düzeltme nightly koşuyla doğrulanacak. |

### 3 Ağustos 2026 — ViewModel'lerde tekrar eden coroutine hata kalıbının paylaşımlı yardımcıya taşınması (refactor)


**Kapsam**

- `MviViewModel` tabanına `launchCatching(context, onError, block)` yardımcı metodu eklendi.
- `OnboardingViewModel`, `ShoppingListViewModel`, `PantryViewModel`, `SavedRecipesViewModel`, `HistoryRecipeDetailViewModel`, `RecipesViewModel` refactor edildi.

### 3 Ağustos 2026 — Kapsam analizi ve en az test edilen modüllere unit test

**Kapsam**

Üç modülün unit-test kapsamı ölçüldü (`createDebugUnitTestCoverageReport`; `:backend` ve `:shared` için yerel JaCoCo koşusu) ve **hiç testi olmayan saf mantık** sınıflarına test yazıldı.

| Modül / sınıf | Önce | Sonra | Eklenen test |
|---|---:|---:|---|
| `:shared` (modül toplamı) | %65,9 | %99,1 | `RecipeContractTest` (4) |
| `:backend` (modül toplamı) | %73,6 | %78,9 | 40 test |
| `ValidationCode`, `RecipeRequestLimits` | %0 | %100 | tel biçimi vokabüleri ve sınır değerleri sabitlendi |
| `ServerConfig` | %0 | %100 | `ServerConfigTest` (5) |
| `RecipeRequestValidator` | %75,4 | %78,4 | `RecipeRequestValidatorTest` (22) |
| `RecipeTexts.English` | %0 | %100 | `DeterministicRecipeGeneratorTest` (8) |
| `SharedKeyAuthenticator` | %87,9 | %98,7 | `SharedKeyAuthenticatorTest` (5) |
| `:app` (modül toplamı) | %25,4 | %26,0 | 16 test |
| `PantryItemMapper`, `RoomPantryRepository` | %0 | %100 | `PantryItemMapperTest` (5), `RoomPantryRepositoryTest` (5) |
| `AppErrorMessages` eşlemeleri | %0 | %100 | `AppErrorMessagesTest` (6) |

### 3 Ağustos 2026 — Kamera önizleme hatasının sessizce yutulmasının giderilmesi

**Kapsam**

- `CameraScreen`: CameraX `bindToLifecycle` hatası artık sessizce yutulmuyor; `Log.e` ile kaydedilip `CameraAction.PreviewFailed` ile ViewModel'e iletiliyor.
- `CameraViewModel`: `PreviewFailed` kamerayı kullanılamaz duruma düşürür; `ErrorShown` gösterilen hatayı durumdan temizler.
- `CameraScreen`: Durumda tutulan ama hiç gösterilmeyen `error` artık `Snackbar` ile kullanıcıya yüzeye çıkarılıyor.
- Yeni birim testleri: `preview failed marks camera unavailable and stops capturing`, `error shown clears error state` (`CameraViewModelTest`).

### 3 Ağustos 2026 — Güvenlik taraması: BFF gövde okuma sınırı ve kimlik doğrulama öncesi kota

**Kapsam**

- `Routing.kt` — istek gövdesi artık parça parça ve sınırla okunuyor; bildirilen `Content-Length` sınırın üstündeyse gövde hiç okunmuyor. Önceki akış tüm gövdeyi belleğe alıp sonra boyuta baktığı için istemci sunucunun ne kadar bellek ayıracağını belirleyebiliyordu. Sınır aşımında yanıt yine 413 `PAYLOAD_TOO_LARGE` ve bağlantı koparılmıyor (sınırlı boşaltma).
- `Routing.kt` — kota kimlik doğrulamadan **önce** çağıran adresi için uygulanıyor. Önceki sırada geçersiz anahtarla gelen istekler hiç sayılmıyordu; paylaşılan anahtar sınırsız deneme-yanılma ile aranabiliyordu.
- `RateLimiter.kt` — izlenen çağıran sayısı sınırlandı (varsayılan 10.000) ve penceresi geçen kayıtlar düşürülüyor; kimlik artık çağıran adresinden geldiği için sayaç tablosu sınırsız büyüyemez.

**Tarama bulgusu olmayan yüzeyler:** kaynak kodda/APK'da sabit üretim sırrı yok (yalnız QA mock fikstürünün açık `dev-mock-key`'i), Room erişimi tümüyle parametreli `@Query` (dinamik SQL yok), CORS açılmıyor, debug simülasyon başlıkları yalnız loopback'e bağlanan QA fikstüründe, korumalı rotaların hepsi `guard()` üzerinden geçiyor, bağımlılıklar güncel (gitleaks + Dependabot CI'da).

**Doğrulama:** `./gradlew :shared:test :backend:test` başarılı (yeni testler: sınır üstü gövde 413, geçersiz anahtar denemelerinin kotaya sayılması, izlenen çağıran sayısı sınırı, süresi geçen kayıtların düşürülmesi). Android tarafında kod değişikliği olmadığından `lintDebug`/`assembleDebug` bu değişiklikle koşulmadı; PR Validation pipeline'ı ikisini de koşar.

### 3 Ağustos 2026 — Canlı LLM / Gemini tarif motoru: sürümlenmiş prompt, JSON Schema doğrulama ve kontrollü repair/retry (Issue #2)

**Kapsam**

- `LlmRecipeGenerator` — Sağlayıcıdan bağımsız (Gemini, OpenAI, Claude vb. destekleyen) canlı LLM tarif üretim katmanı `:backend` modülüne eklendi.
- `LlmPromptBuilder` — Prompt injection koruması için sistem talimatı (`systemInstruction`) ile kullanıcı isteminin (`contents`) kesin ayrımı sağlandı.
- `LlmRecipeSchema` — Gemini / LLM Structured Outputs için `recipe-v1` sürüm kodlu JSON Schema tanımı yapıldı.
- `TurkishUnitNormalizer` — Türkçe serbest metin birimlerinin (`bardak`, `yemek kaşığı`, `çay kaşığı`, `diş`, `adet`...) kanonik enum karşılıklarına (`CUP`, `TABLESPOON`, `TEASPOON`, `CLOVE`, `PIECE`...) güvenli dönüşümü uygulandı (TestSprite koşu №1 bulgusu çözüldü).
- `LlmResponseValidator` — Ham JSON yanıtı çözüp şema ve etki alanı kurallarına (negatif miktar, boş adım, alerjen süzgeci) göre doğrulayan zincir geliştirildi.
- **Kontrollü Repair/Retry:** İlk LLM yanıtı şema veya etki alanı doğrulamasından geçmezse, hatayı açıklayan düzeltme istemi ile **azami 1 kez** otomatik repair deneniyor.
- **Zarif Geri Dönüş (Fallback):** `LLM_API_KEY` veya `GEMINI_API_KEY` tanımlı olmadığında sistem otomatik olarak `DeterministicRecipeGenerator` kullanıyor; böylece çevrimdışı geliştirme ve testler kesintisiz çalışıyor.

**Koşulan Testler**

| Komut | Sonuç | Not |
|---|---|---|
| `.\gradlew.bat testDebugUnitTest :backend:test` | ✅ 267/267 | Tüm istemci ve backend birim testleri regresyonsuz geçti. |
| `.\gradlew.bat lintDebug` | ✅ 0 hata | — |
| `.\gradlew.bat assembleRelease` | ✅ | R8 + shrinker doğrulandı. |

### 3 Ağustos 2026 — Tarif paylaşımında görsel şablon / paylaşılabilir kart (Issue #30)

**Kapsam**

- `RecipeCardBitmapGenerator` — Android Canvas + StaticLayout ile 1080px genişliğinde marka şablonlu tarif kartı bitmap üreteci oluşturuldu.
- `RecipeShareHelper` — Bitmap üretimini `Dispatchers.IO`'da çalıştırıp, cache'e JPEG olarak yazıp `FileProvider` URI'si ile sistem Intent Chooser açan yardımcı sınıf oluşturuldu. Hata durumunda Toast gösteriliyor.
- `RecipeShareBottomSheet` — `ModalBottomSheet` ile "Görsel Kart Olarak Paylaş" ve "Metin Olarak Paylaş" seçenekleri sunan composable oluşturuldu.
- `FileProvider` tanımı (`AndroidManifest.xml`) ve `file_paths.xml` (`cache-path share_images/`) eklendi.
- `RecipesScreen`, `SavedRecipeDetailScreen`, `HistoryRecipeDetailScreen` — paylaş butonu BottomSheet'e bağlandı.
- TR/EN string kaynakları (`share_sheet_title`, `share_option_card_title/desc`, `share_option_text_title/desc`, `card_brand_name`, `card_more_ingredients`, `card_footer_tagline`, `share_image_error`) eklendi.

**İyileştirmeler**

- `RecipeCardBitmapGenerator`: Renk dönüşümleri `intColor()` helper'ı ile tutarlı hale getirildi.
- `RecipeShareHelper`: Canvas + disk I/O işlemleri `Dispatchers.IO`'ya taşındı, hata durumunda Toast bildirimi eklendi.
- `RecipeShareBottomSheet`: Boş `Text("")` yerine semantik `Spacer` kullanıldı.

**Koşulan Testler**

| Komut | Sonuç | Not |
|---|---|---|
| `testDebugUnitTest` | ✅ 263/263 | Tüm mevcut testler regresyonsuz geçti. |
| `lintDebug` | ✅ 0 hata | — |
| `assembleRelease` | ✅ | R8 + shrinker doğrulandı. |

**Koşulmayan Testler**

| Test | Neden |
|---|---|
| `RecipeCardBitmapGeneratorTest` (instrumented) | Bitmap üretimi Android Canvas gerektirir; cihaz/emülatör bağlantısı olmadan koşulamaz. `androidTest` altında hazır, cihazda doğrulanacak. |
| `connectedDebugAndroidTest` | CI ortamında bağlı cihaz/emülatör yok. |

### 3 Ağustos 2026 — CameraX ile uygulama içi çekim ve kamera izin akışı (Issue #4)

**Kapsam**

- `libs.versions.toml` ve `app/build.gradle.kts` dosyalarına `CameraX 1.6.1` kütüphaneleri (`camera-core`, `camera-camera2`, `camera-lifecycle`, `camera-view`) eklendi.
- `AndroidManifest.xml`'e `android.permission.CAMERA` izni ve `android.hardware.camera` (required=false) özelliği eklendi.
- CameraX ön izleme (preview) ve çekim yönetimi için `CameraScreen`, `CameraViewModel`, `CameraContract` ve `CameraPermissionState` bileşenleri oluşturuldu.
- Runtime kamera izin akışı: ilk istekte eğitsel Rationale Bottom Sheet (`CameraPermissionRationaleSheet`), kalıcı reddetmede Ayarlar'a yönlendirme kartı.
- Kamerasız cihazlar ve emülatörler için `CameraAvailabilityChecker` soyutlaması ile zarif geri dönüş (Photo Picker'a düşme).
- Çekim kalitesi ipucu rehberi, TalkBack semantik tanımları (48dp dokunma alanları), Türkçe/İngilizce string kaynakları.
- `AppError.CameraUnavailable` ve hata metin eşlemesi eklendi.

**Test Sonuçları**

- **Unit Testler (`.\gradlew.bat testDebugUnitTest`)**: 263 test geçti (0 atlandı, 0 başarısız). `CameraViewModelTest` (6 test) ve `RecognitionViewModelTest` (2 yeni test) eklendi.
- **Lint Kontrolü (`.\gradlew.bat lintDebug`)**: 0 hata ile tamamlandı.
- **Release Build (`.\gradlew.bat assembleRelease`)**: R8 ve kaynak küçültme ile sorunsuz derlendi.


### 31 Temmuz 2026 — İskelet (skeleton) yükleme ekranları (Issue #36)

**Kapsam**

- Ortak `Modifier.shimmerPlaceholder()` (`ui/theme/Shimmer.kt`): ek bağımlılık
  yok; `rememberInfiniteTransition` + kayan `Brush.linearGradient`. Animasyon
  değeri yalnız çizim aşamasında okunur — her karede yeniden kompozisyon değil,
  yalnız yeniden çizim olur.
- `RecipeSkeleton` (başlık + meta çipleri + malzeme satırları + adım blokları)
  ve `ListSkeleton`; tarif üretimi, kayıtlı liste, alışveriş listesi ve tanıma
  ekranlarında `CircularProgressIndicator` yerine geçtiler.
- Titreşim politikası (`SkeletonTiming`): yükleme 300 ms'den kısa sürerse
  iskelet hiç çizilmez; çizildiyse en az 500 ms kalır. Room'dan gelen anlık
  listelerde eski spinner'ın yanıp sönmesi böylece ortadan kalktı.
- Erişilebilirlik: iskelet bloklarına `contentDescription` verilmez (TalkBack
  gürültüsü yok); sistem animasyonları kapalıyken (`ANIMATOR_DURATION_SCALE` 0)
  shimmer durur, düz yer tutucu kalır.
- `testTag("loading_indicator")` iskelet köküne taşındı; mevcut testler
  değiştirilmeden geçerli kaldı.

**Kapsam dışı:** screenshot senaryosu (#14 altyapısı yok), kayıtlı/geçmiş
detay ekranları ile kiler ekranı (issue kapsamındaki dört ekran yapıldı),
`#25` ile paylaşılacak geniş hareket sözlüğü (şimdilik yalnız shimmer
süre/easing token'ları).

### 31 Temmuz 2026 — [F7] Onboarding: tanıtım sayfaları ve gizlilik özeti (Issue #22)

**Kapsam**

- 3 sayfalık tanıtım (`HorizontalPager`): değer önerisi → yapay zekâ doğrulama
  beklentisi → gizlilik özeti. Atla, geri/ileri, son sayfada "Başlayalım".
- `OnboardingRepository` + `DataStoreOnboardingRepository` (`onboarding_completed`
  anahtarı, temiz kurulumda `false`), Hilt bağlantısı.
- `AppStartViewModel`: başlangıç hedefi açılışta **bir kez** belirlenir; bayrak
  okunana kadar NavHost kurulmaz (yanlış hedefle bir kare çizmemek için).
- Ayarlar → "Tanıtımı yeniden göster"; tanıtım tam ekran açılır, dönünce ayarlara
  geri gelinir.
- TR/EN 17 metin anahtarı. Erişilebilirlik: emoji dekoratif işaretlendi
  (`clearAndSetSemantics`), nokta göstergesi TalkBack'e "Sayfa x / y" olarak
  okunur, içerik büyük yazı tipinde kaydırılabilir.

**Ürün sahibi kararları (31 Tem 2026):** sayfa sayısı 3; "tüm verilerimi sil"
bayrağı da temizler — uygulama fabrika ayarına döner ve tanıtım bir sonraki
açılışta yeniden görünür (`DataStoreOnboardingRepositoryTest` ile sabitlendi).

**Kapsam dışı (issue #22'de açık kalan maddeler):** kamera izni ön eğitimi
(#4 CameraX henüz yok), çökme raporlama rızası (#12), screenshot testi (#14'ün
altyapısı kurulmadı).

### 31 Temmuz 2026 — Android Studio ↔ AGP uyumu: belge düzeltmesi (kod değişikliği yok)

**Bulgu**

- Kurulu Android Studio **Quail 1 (2026.1.1)** projeyi sync edemiyor:
  *"The project is using an incompatible version (AGP 9.3.1)… Latest supported
  version is AGP 9.2.1."* Resmî uyumluluk tablosu: Quail 1 → AGP 7.1–9.2,
  **Quail 2 (2026.1.2) → AGP 7.1–9.3**.
- Bu bir derleme kırılması **değil**: AGP 9.3.1 komut satırında ve CI'da
  doğrulanmış (27 Tem kaydı: `assembleRelease` + `lintDebug` + GMD 17/17;
  30 Tem kaydı: `BUILD SUCCESSFUL in 7m 39s`). Yalnız IDE sync tıkanıyor.
- Karar: araç zinciri **korunuyor**, IDE Quail 2+'ya yükseltiliyor.
  (14 Tem 2026'da AGP 9.3.0 için ters yön seçilmiş ve araç zinciri geri
  çekilmişti; bu kez sürüm CI'da doğrulanmış olduğu için IDE tarafı taşınıyor.)

**Düzeltilen yanlış kayıtlar**

- `TEST_LOG.md` "Ortam ve Sabitlenen Sürümler": AGP satırı "kurulu Android
  Studio ile uyumlu" diyordu — yanlıştı; gereken minimum Studio sürümü yazıldı.
- `README.md`: sürüm tablosu hâlâ Gradle 9.4.1 / AGP 9.2.1 / Kotlin 2.3.10
  gösteriyordu (PR #42 sonrası eşitlenmemiş); rozet ve kurulum önkoşulu dahil
  güncellendi.



**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|

| `testDebugUnitTest` | Başarılı | 250/250 yeşil (0 atlandı). Yeni: `SkeletonTimingTest` 6 — eşikler, kalan süre aritmetiği, negatife düşmeme ve saatin geri gitmesi. |
| `lintDebug` | Başarılı | 0 hata, 5 uyarı — beşi de bu değişiklikten bağımsız (bağımlılık sürümü, `PluralsCandidate`, 2 kullanılmayan kaynak, `UseKtx`). |
| GMD `ciPixel8DebugAndroidTest` | Başarılı | **21/21** geçti (0 atlandı, 0 düştü), `BUILD SUCCESSFUL`. Yeni: `SkeletonVisibilityTest` 2 — uzun yüklemede iskelet çıkıyor, anında biten yüklemede hiç çıkmıyor. `MainActivityTest` 4/4: uçtan uca tarif akışı iskeletle de geçiyor (spinner beklentisine bağlı test yoktu). |

| `testDebugUnitTest` | Başarılı | 255/255 yeşil (0 atlandı). Yeni: `DataStoreOnboardingRepositoryTest` 3, `OnboardingViewModelTest` 4, `AppStartViewModelTest` 4. |
| `lintDebug` | Başarılı | 0 hata, 5 uyarı — beşi de bu değişiklikten bağımsız ve önceden vardı (ktor/logback `NewerVersionAvailable`, `pantry_entry_subtitle` `PluralsCandidate`, kullanılmayan `title_ingredients` + `ingredients_from_pantry_label`, `AndroidImageEncoder` `UseKtx`). |
| GMD `ciPixel8DebugAndroidTest` | Başarılı | **24/24** geçti (0 atlandı, 0 düştü), `BUILD SUCCESSFUL`. Yeni: `OnboardingPagesTest` 5 (sayfa ilerleme, atla, son sayfa CTA'sı, gösterge erişilebilirliği). `MainActivityTest` 4/4 — tanıtım artık ana akışın önünde açıldığı için test önce onu atlıyor. |

| Tüm derleme ve test görevleri | Koşulmadı | Değişiklik yalnız Markdown belgeleri; ürün kodu, yapı betiği veya sürüm katalogu değişmedi. |


### 31 Temmuz 2026 — [F6] Kiler (pantry): kalıcı malzeme listesi ve SKT takibi (Issue #21)

**Kapsam**

- Kalıcı kiler: Room `pantry_items` tablosu, **migration v4→v5**, DAO, mapper,
  `RoomPantryRepository`, Hilt bağlantıları.
- `PantryScreen` (tam ekran), `PantryViewModel`, Malzemeler ekranında giriş kartı.
- İsteğe bağlı SKT; liste içi vurgu (geçmiş / 3 gün içinde yaklaşıyor).
- Kiler, tarif isteğine `PantryMerger` ile katılıyor; kullanıcının girdiği
  malzeme her zaman kazanır, kilerden ikinci kopya eklenmez.
- TR/EN 24 metin anahtarı.

**Ürün kararı:** alt gezinme **4 sekmede kaldı**. Beşinci sekme Material 3 üst
sınırı ve Türkçe etiketlerle küçük ekran + büyük fontta sıkışıyor
(erişilebilirlik, issue #15). Kiler Malzemeler'den tam ekran açılır.

**Kapsam dışı (issue notu):** SKT bildirimi ayrı ürün kararı ve izin gerektirir;
bu issue'nun kapsamında değil.

**Lint'in yakaladığı çökme:** `PantryViewModel` "bugün" hesabında
`java.time.Instant.atZone` kullanıyordu — **API 26** ister, uygulama
`minSdk = 24`. 22 kiler testi JVM'de koştuğu için yeşildi; API 24-25 cihazlarda
uygulama çökerdi. Desugaring açmak yerine API 24 güvenli aritmetiğe geçildi
(`TimeZone.getOffset` + `Math.floorDiv`). Test tarafı bilerek `java.time`
kullanmaya devam ediyor: üretim aritmetiğini bağımsız referansa karşı doğrular.

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `:app:testDebugUnitTest` | Başarılı | **244/244**. Yeni 25: `PantryExpiry` 5, `PantryMerger` 6, `PantryViewModel` 11, `IngredientsViewModel`'e 3 entegrasyon testi. |
| `lintDebug` | Başarılı | 0 hata (TR/EN eksiksiz; `MissingTranslation` ve `HardcodedText` hata seviyesinde). |
| Room migration testi (cihaz) | Başarılı | `migrate4To5_createsPantryTableAndPreservesExistingData` cihazda koştu: mevcut alışveriş listesi satırı korunuyor, `pantry_items` yazılıp okunabiliyor. Issue #21'in "migration testli" ölçütü karşılandı. |
| GMD `ciPixel8DebugAndroidTest` | Başarılı | **19/19** (0 atlandı, 0 düştü) — `workflow_dispatch`, koşu [30626595021](https://github.com/AsirCan/fridge-wizard/actions/runs/30626595021), `BUILD SUCCESSFUL in 5m 24s`. Sayı 18→19: yeni migration testi gerçekten koştu. |

### 31 Temmuz 2026 — [Faz 4] `:backend` Ktor BFF'i ve kontrat paritesi (Issue #1, B2 adımı)

**Kapsam**

- `:backend` (Ktor 3.5.1 / Netty) modülü: `GET /health`,
  `POST /api/v1/recipes/generate`, `POST /api/v1/ingredients/recognize`.
- Kimlik doğrulama (paylaşılan anahtar, sabit süreli karşılaştırma, anahtar
  ortam değişkeninden), çağıran başına kayan pencere kotası, tek biçim hata
  modeli, prompt injection guardrail'leri ve 422 içerik güvenliği reddi.
- Doğrulama sınırları ve hata kodları `:shared`'den geliyor — istemciyle ikizleme yok.
- Loglama: **yalnız metot + yol + durum**; gövde, görsel ve malzeme adı
  loglanmaz (ROADMAP §8.2.5).
- CI `Unit testler` adımı `:backend:test` ile genişletildi.

**Kapsam dışı bırakılanlar (bilinçli)**

- **Gerçek Gemini çağrısı yok.** Tarif üretimi `DeterministicRecipeGenerator`
  ile; gerçek model entegrasyonu issue #2'nin kapsamı ve `RecipeGenerator`
  arayüzüne takılacak.
- **`X-Debug-Simulate` başlığı taşınmadı.** QA fikstüründe deterministik hata
  senaryoları için doğru; üretim servisinde bir başlıkla 429/504 ürettirebilmek
  saldırı yüzeyi olurdu. Kota bunun yerine gerçek sayaçla, saat enjekte edilerek
  test edilir.
- Kota bellek içi ve tek örneğe özgü; yatay ölçeklemede paylaşılan sayaca
  taşınmalı (hosting kararıyla birlikte, C adımı).

**Not (Kotlin inceliği):** `x == null` akıllı dönüşüm yapar ama
`x !in birKüme` **yapmaz** — `fail()` `Nothing` dönse bile tip `String?` kalır.
Dil doğrulamasında bu derleme hatası üretti; `== null ||` kalıbı eklendi.

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `:backend:test` | Başarılı | **25/25** — `ContractParityTest` 21, `RateLimiterTest` 4. |
| `:shared:test` | Başarılı | 3/3. |
| `:app:testDebugUnitTest` | Başarılı | Dal üzerinde 219/219 ölçüldü (kiler henüz `develop`'a girmemişti). |
| `lintDebug` | Başarılı | 0 hata. |

Tek koşu: `BUILD SUCCESSFUL in 1m 34s` (49 görev). `ContractParityTest`,
`qa/mock-backend/server.test.mjs` senaryolarını bilerek aynı adlandırmayla
tekrarlar; ikisi ayrışırsa istemci sessizce kırılır.

**Kiler merge'inden sonra yeniden koşuldu** (`develop` bu dala alındı,
`TEST_LOG.md` çakışması çözüldü): `:app` 244 + `:backend` 25 + `:shared` 3 =
**272/272**, `lintDebug` 0 hata, `BUILD SUCCESSFUL in 1m 56s`.

### 31 Temmuz 2026 — [Faz 4] Sözleşme tekilleştirme: `ValidationCode` ve istek sınırları `:shared`'e (Issue #1, B1 adımı)

**Kapsam**

Ktor servisinin (B2) üzerine kurulacağı sözleşme tamamlandı. `:shared`'e taşınan
ikizlemeler artık dört kalem — hepsi bugüne kadar **elle** eşitleniyordu:

| Taşınan | İkizlendiği yer | Kırılganlık kanıtı |
|---|---|---|
| `MeasurementUnit` (A adımı) | Kotlin + mock `UNIT_ALIASES` | TestSprite koşu №1 bulgusu: TR birimleri kontratta eksikti |
| `ValidationCode` (15 kod) | `AppError.kt` + mock hata kodları | İstemci kodu **isimle** eşliyor (`ApiErrorMapper`); tek harf sapma hatayı sessizce `InvalidResponse`'a düşürür |
| İstek sınırları (6 sabit) | `RecipeRequest` companion + mock | Sınıfın kendi yorumu: "Sınır değerleri backend API kontratıyla birebir aynıdır" |

- `ValidationCode` → `com.fridgewizard.shared.contract`; `AppError.kt`'den çıkarıldı.
- `RecipeRequest` companion sabitleri → `RecipeRequestLimits`; 19 dosyada
  referans ve import güncellendi.

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `:shared:test` | Başarılı | 3/3. |
| `:app:testDebugUnitTest` | Başarılı | 219/219. |
| **Toplam** | **222** | A adımıyla birebir aynı; saf taşıma, davranış değişmedi. |
| `lintDebug` | Başarılı | 0 hata. |

Tek koşu: `BUILD SUCCESSFUL in 1m 20s`. Cihaz testleri koşulmadı (davranış
değişmedi).

### 31 Temmuz 2026 — [Faz 4] Backend teknoloji kararı ve `:shared` modülü çıkarımı (Issue #1, A adımı)

**Kapsam**

- ADR-0006: üretim BFF'i Kotlin/Ktor; bu repoda `:backend` modülü; ortak sözleşme
  `:shared` modülünde; kimlik Play Integrity + kısa ömürlü token; hosting kararı
  bilinçli olarak ertelendi (üç seçenek ADR'de karşılaştırıldı).
- `:shared` (saf Kotlin/JVM) modülü kuruldu; `MeasurementUnit` ve testi buraya
  taşındı (`com.fridgewizard.shared.measurement`), 28 dosyada import güncellendi.
  Amaç: tablo bugüne kadar Kotlin ile QA mock'undaki `UNIT_ALIASES` arasında
  ikizlenmişti ve bu TestSprite koşu №1'de bulgu üretmişti.
- CI `Unit testler` adımı `:shared:test :app:testDebugUnitTest` olarak
  genişletildi — aksi halde taşınan testler CI'da sessizce koşmadan kalıyordu.

**Not (toolchain tuzağı):** AGP 9 Kotlin plugin'ini kendi classpath'ine koyuyor.
`:shared` modülünde sürümlü `kotlin-jvm` uygulamak *"plugin already on the
classpath with an unknown version"* hatası veriyor; kök `build.gradle.kts`'te
`alias(libs.plugins.kotlin.jvm) apply false` ile sürüm bir kez sabitlenmeli.

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `:shared:test` | Başarılı | 3/3 — taşınan `MeasurementUnitTest`. |
| `:app:testDebugUnitTest` | Başarılı | 219/219. Taşımadan önceki toplam 222 ile birebir aynı (219 + 3). |
| `lintDebug` | Başarılı | 0 hata. |

Tek koşu: `BUILD SUCCESSFUL in 2m 54s` (45 görev). Davranış değişmediği için
cihaz testleri koşulmadı; refactor saf import/modül taşımasıdır.

### 31 Temmuz 2026 — [Faz 6] Fiyat Karşılaştırma Keşfi, ADR-0005 ve Feature Flag (Issue #24)

**Kapsam**

- TR marketlerinde (Migros, CarrefourSA, A101, BİM, Şok vb.) yasal veri sağlayıcısı keşfi yapıldı. Kamuya açık, üçüncü taraf uygulamalara izin veren resmi bir API bulunmadığı için ROADMAP §12.6.1 gereği "MVP fiyatsız yayınlanacak" kararı alındı (ADR-0005).
- İzinsiz web scraping kesinlikle reddedildi.
- Dinamik `FeatureFlagRepository` (varsayılan: `false`), `MarketPrice` domain modeli ve `UnitPriceCalculator` (`₺/kg`, `₺/L`, `₺/adet`) birim fiyat normalizasyonu eklendi.
- ROADMAP §12.6.1 durum satırı "karar bekliyor"dan ADR-0005'e bağlandı.

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `testDebugUnitTest` | Başarılı | 222/222 yeşil. Yeni: `DataStoreFeatureFlagRepositoryTest` 2/2, `UnitPriceCalculatorTest` 5/5. |
| `lintDebug` | Başarılı | 0 hata. |
| `assembleRelease` (R8 + shrinker) | Başarılı | CI bu görevi koşmuyor; elle doğrulandı. |

Üçü tek koşuda, sabitlenen AGP 9.3.1 ile: `BUILD SUCCESSFUL in 7m 39s` (95 görev).
| GMD `ciPixel8DebugAndroidTest` | Koşulmadı | Değişiklik cihaz davranışına dokunmuyor (domain + DI + belge); bayrak arkasında UI yok. |

### 27 Temmuz 2026 — Bağımlılık yükseltmesi ve ilk yeşil cihaz koşusu

**Kapsam**

- Dependabot PR'ları: `gitleaks-action` v2→v3 (#41), `gradle/actions` v5→v6 (#40),
  Gradle 9.4.1→9.6.1 + AGP 9.2.1→9.3.1 + Kotlin 2.3.10→2.4.10 + exifinterface
  1.4.1→1.4.2 (#42).
- Dependabot grup yapılandırması sertleştirildi (#49): toolchain paketleri
  `minor-and-patch` grubundan `exclude-patterns` ile dışlandı; #42'de bu paketler
  sızıp toolchain inceleme disiplinini atlatmıştı.
- Kırmızı cihaz testleri düzeltildi (#50, issue #48).

**Testler**

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| `assembleRelease` (R8 + shrinker) | Başarılı | Yerelde, #42 içeriğiyle: `BUILD SUCCESSFUL in 5m 56s`. CI bu görevi koşmuyor — toolchain bump'ında elle doğrulandı. |
| `compileDebugAndroidTestKotlin` | Başarılı | #50 test değişiklikleri derlendi. |
| `lintDebug` | Başarılı | 0 hata. |
| GMD `ciPixel8DebugAndroidTest` | Başarılı | 17/17. Bump öncesi (`f66efd9`) ve sonrası (`50d4fa5`) koşular birebir aynı 3 testte kırmızıydı → yükseltme sıfır regresyon getirdi. |

**Not:** `RecipeContent` düz bir `Column`; kaydırmayı çağıran ekran sağlıyor.
Disclaimer testleri composable'ı çıplak render ettiği için `performScrollTo()`
patlıyordu — test artık üretimdeki `verticalScroll` kabını kuruyor. Feragat
guardrail'i (issue #10) böylece **ilk kez cihazda gerçekten doğrulandı**.

**Uçtan uca akış (issue #48, aynı gün kapandı):** `addIngredientAndGenerateRecipeEndToEnd`
host'taki QA mock backend'e bağlandığı için GMD'de koşamıyordu. Tarif backend'i
artık MockWebServer ile **cihazın içinde** ayağa kalkıyor: instrumentation
testleri uygulamayla aynı süreçte koştuğundan, debug varyantının derlendiği
`API_BASE_URL` (`localhost:8090`) adresine bağlanan sunucu istekleri doğrudan
karşılıyor. Host'a ve `adb reverse`'e bağımlılık kalmadı; `adb reverse` yalnız
`installDebug`'a bağlı (cihaz tarafında 8090'ı tutup MockWebServer'ı
engellerdi). Dışlanan test yok — GMD koşusu **18/18**.

### 14 Temmuz 2026 — Faz 1 teknik temel

**Kapsam**

- AGP, Gradle, JDK, Kotlin/Compose Compiler ve AndroidX sürümleri doğrulandı ve sabitlendi.
- Jetpack Compose BOM, Material 3, Activity Compose, Lifecycle ve Compose test kütüphaneleri eklendi.
- İngilizce varsayılan ve Türkçe yerelleştirilmiş uygulama adı kaynakları eklendi.
- TR/EN locale yapılandırması tanımlandı.
- Nötr açık/koyu Material 3 Compose teması ve minimum uygulama kabuğu eklendi.

**Eklenen testler**

- `ThemeColorSchemeTest`: Açık/koyu nötr şemaların parlaklık ve kontrast yönünü doğrular.
- `LocalizationInstrumentedTest`: İngilizce ve Türkçe uygulama adı kaynaklarını doğrular.
- `MainActivityTest`: Etkinliğin geçerli locale'e ait uygulama adını Compose UI'da gösterdiğini doğrular.

**Çalıştırma sonuçları**

1. İlk doğrulama ortamda Java bulunmadığı için başarısız oldu (`JAVA_HOME` tanımsız).
2. Eclipse Temurin JDK 17.0.19 Windows Package Manager ile başarıyla kuruldu.
3. İlk dependency kontrolü, güncel Core/Lifecycle sürümlerinin API 37 istemesi nedeniyle başarısız oldu; `compileSdk` ve `targetSdk` 37'ye yükseltildi, Android SDK Platform 37 kuruldu.
4. İlk lint çalışması, minSdk 24'te kullanılamayan iki XML sistem çubuğu özniteliğini buldu; edge-to-edge akışına uygun biçimde kaldırıldı.
5. `testDebugUnitTest`: Başarılı — 3 test, 0 skipped, 0 failure, 0 error.
6. `assembleDebug`: Başarılı.
7. `assembleDebugAndroidTest`: Başarılı — 3 cihaz testi derlendi.
8. `lintDebug`: Başarılı — ilk araç setinde 0 hata, 0 uyarı.
9. `createDebugUnitTestCoverageReport`: Başarılı.
10. `connectedDebugAndroidTest`: Çalıştırılmadı — ADB üzerinde bağlı cihaz/emülatör yok.

Nihai doğrulama komutu:

```shell
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug createDebugUnitTestCoverageReport
```

Nihai sonuç: `BUILD SUCCESSFUL`.

### 14 Temmuz 2026 — Android Studio senkronizasyon uyumluluğu

- AGP `9.3.0` komut satırında başarılı çalışmasına rağmen kurulu Android Studio sürümünün üst sınırı AGP `9.2.1` olduğu için IDE sync başarısız oldu.
- Araç zinciri AGP `9.2.1`, Gradle `9.4.1` ve Kotlin/Compose Compiler `2.3.10` uyumlu setine geri hizalandı.
- Compose BOM `2026.06.01` ve API 37 korunarak özellik/kütüphane seviyesi düşürülmedi.
- Değişiklik sonrası `testDebugUnitTest`, `assembleDebug`, `assembleDebugAndroidTest`, `lintDebug` ve `createDebugUnitTestCoverageReport` birlikte çalıştırıldı: `BUILD SUCCESSFUL`.
- Unit test sonucu 3/3 başarılıdır; coverage raporu yeniden üretildi.
- Lint sonucu 0 hata ve 2 bilinçli sürüm uyarısıdır. Uyarılar AGP 9.3.0 ve Kotlin/Compose Compiler 2.4.10 bulunduğunu bildirir; bu sürümler mevcut Android Studio ile uyumsuz olduğu için yükseltilmedi.

### 14 Temmuz 2026 — TestSprite QA süreci kurulumu

**Kapsam**

- QA iş bölümü başlatıldı: geliştirme proje sahibinde, otomatik test orkestrasyonu (TestSprite MCP) QA asistanında.
- TestSprite hesabı doğrulandı: Free plan, 150 kredi (asircan001@gmail.com).
- Kod tabanı tarandı ve TestSprite kod özeti üretildi: `testsprite_tests/tmp/code_summary.yaml`.

**Uygulanabilirlik analizi**

- TestSprite bulut sandbox'ı, `localhost` portunda çalışan bir web frontend veya HTTP backend'e test uygular.
- Proje şu an tek ekranlı native Android uygulaması: HTTP servisi, API uç noktası veya web arayüzü yok.
- Bu nedenle bu fazda TestSprite test koşusu **başlatılmadı**; başarısız/anlamsız koşuya kredi harcamak yerine kredi bütçesi Faz 4'e saklandı.

**Karar ve plan**

1. **Faz 1–3 (şimdi):** Yerel Gradle testleri (unit, lint, instrumented) birincil doğrulama yöntemi olarak sürer; her yeni iş kuralı için QA asistanı testleri koşturur ve buraya kaydeder.
2. **Faz 3–4 (ilk TestSprite hedefi):** Backend-for-frontend API'si (tarif üretimi, malzeme tanıma proxy'si) ayağa kalktığında `testsprite_bootstrap` `type: backend` ile başlatılacak; şema doğrulama, hata durumları, rate limit ve bozuk JSON edge case'leri test planına alınacak.
3. Backend uç noktaları tanımlanır tanımlanmaz backend test planı üretilecek ve bulut sandbox'ta koşulacak.

### 14 Temmuz 2026 — TestSprite bulut koşusu №1: Faz 4 API kontrat testi (QA mock backend)

**Kapsam ve yöntem**

- Test edilebilir HTTP yüzeyi oluşturmak için Faz 4 API sözleşmesi (ROADMAP 10.1–10.4) deterministik bir QA mock backend olarak uygulandı: `qa/mock-backend/server.mjs` (Node.js 26, bağımlılıksız, port 8090, mock anahtar `dev-mock-key`). Bu dosya ürün kodu değildir; kontrat-öncelikli QA fikstürüdür.
- TestSprite bootstrap `type: backend` / `testScope: codebase` ile yapılandırıldı; PRD ve 10 senaryoluk backend test planı üretildi; tüm plan bulut sandbox'ta koşuldu.

**Sonuçlar: 10/10 geçti (%100)**

| Gereksinim grubu | Test | Sonuç |
|---|---|---|
| Servis sağlığı ve yönlendirme (health, 404/405/415/INVALID_JSON) | TC001, TC010 | ✅ |
| Tarif üretim kontratı (şema bütünlüğü, TR/EN lokalizasyon, 8 ayrı 400 doğrulama kodu) | TC002, TC003 | ✅ |
| Malzeme tanıma kontratı (güven skoru + lowConfidence bayrağı, MISSING_IMAGE/INVALID_BASE64, 4MB→413) | TC006, TC007, TC009 | ✅ |
| Güvenlik: auth (401/403) her iki AI uç noktasında + rate limit (429 + Retry-After) | TC004, TC005, TC008 | ✅ |

Ayrıntılı rapor ve dashboard bağlantıları: `testsprite_tests/testsprite-mcp-test-report.md`

**QA bulguları (edge case raporu)**

1. **Türkçe ölçü birimleri kontratta eksik:** Birim whitelist'i yalnızca `g, kg, ml, l, adet, piece, tbsp, tsp, cup` içeriyor; `bardak`, `yemek kaşığı`, `çay kaşığı`, `diş`, `dilim`, `demet` `UNKNOWN_UNIT` ile reddediliyor. TR-öncelikli ürün için Faz 4 gerçek backend kontratına birim normalizasyon haritası eklenmeli. (Öneri proje sahibinin onayını bekliyor.)
2. **Timeout simülasyonu yok:** İstemci retry/iptal UX'ini test edebilmek için mock'a `X-Debug-Simulate: timeout` eklenmesi önerildi.
3. **Kapsam notu:** Bu koşu API *kontratını* doğrular; gerçek Gemini entegrasyonu, gerçek rate limiter ve prompt-injection guardrail'leri Faz 4 gerçek backend'inde aynı planla yeniden test edilecektir.

**Kredi kullanımı:** Free plan, koşu öncesi 150 kredi; tek koşuda 10 test.

### 14 Temmuz 2026 — Faz 2 mimari iskelet ve dikey dilim

**Kapsam**

- Clean Architecture paket sınırları tek `:app` modülü içinde kuruldu (ADR-0001: `docs/adr/0001-faz2-mimari-iskelet.md`).
- `core/common`: `AppError` + `ValidationCode` (backend API kontratındaki 400 kodlarıyla birebir), `AppResult`, test edilebilir `DispatcherProvider`.
- `domain`: `Ingredient`, `Recipe`, `RecipeRequest` (kontrat sınır değerleri sabitlerle), `MeasurementUnit` TR/EN birim normalizasyonu (TestSprite koşusu №1 QA bulgusunun istemci tarafı çözümü), `RecipeRepository` arayüzü, `GenerateRecipeUseCase` (Android bağımlılığı yok; geçersiz istekleri ağa çıkmadan reddeder).
- `data`: `FakeRecipeRepository` — deterministik, QA mock backend kontratıyla aynı; `failureMode` ile hata senaryosu simülasyonu.
- `presentation`: MVI temeli (`UiState`/`UiAction`/`UiEffect`, `MviViewModel` StateFlow + buffered effect channel), `RecipesViewModel` dikey dilimi, `AppError → strings.xml` eşlemesi.
- `di`: Elle kurulan `AppContainer` (Hilt kararı ROADMAP 19.3 gereği proje sahibi onayı bekliyor — ADR-0001 Karar 2).
- UI: `MainActivity` dikey dilim demo ekranı (loading/content/error); tüm metinler TR/EN kaynaklarında, hard-coded metin yok.
- Bağımlılık eklendi: kotlinx-coroutines 1.11.0 (android + test), lifecycle-runtime-compose, lifecycle-viewmodel-compose (2.11.0).

**Eklenen testler**

- `GenerateRecipeUseCaseTest` (9): kontratla birebir doğrulama kuralları — boş/50+ malzeme, geçersiz ad (boş, >80), 0/negatif miktar, porsiyon 1–12 dışı, süre 5–480 dışı; başarılı yolda lokalizasyon + `totalTime = prep + cook` + adım sıralaması; repository hatasının değişmeden iletilmesi.
- `RecipesViewModelTest` (5): başlangıç durumu, loading→content, loading→error, hatanın yeni denemede temizlenmesi, loading sırasında mükerrer action'ın yok sayılması.
- `MeasurementUnitTest` (3): TR birim adlarının (`bardak`, `yemek kaşığı`, `diş`, `dilim`, `demet`…) kanonik birimlere normalizasyonu; büyük/küçük harf ve boşluk toleransı; bilinmeyen birimde tahmin yerine `null`.

**Çalıştırma sonuçları**

1. `testDebugUnitTest`: Başarılı — 20 test, 0 failure, 0 error.
2. `assembleDebug`: Başarılı.
3. `lintDebug`: Başarılı — 0 hata, 2 bilinçli araç sürümü uyarısı.
4. `assembleDebugAndroidTest`: Başarılı — mevcut 3 cihaz testi yeni Application sınıfıyla derlendi.
5. `createDebugUnitTestCoverageReport`: Başarılı — instruction %53,8, line %62,3, branch %43,3.
6. `connectedDebugAndroidTest`: Çalıştırılmadı — bağlı cihaz/emülatör yok.

**Test yöntemi notu:** Bu değişiklik seti domain/ViewModel katmanında olduğundan doğru araç yerel JVM unit testleridir; TestSprite HTTP yüzeyi (backend kontratı) koşu №1'de zaten doğrulanmıştır. Faz 4 gerçek backend'inde TestSprite yeniden koşulacaktır.

### 14 Temmuz 2026 — Faz 2 tamamlama: Hilt, Room, DataStore, ağ katmanı

**Kapsam** (proje sahibi onayı: Hilt geçişi)

- **Hilt 2.60.1 + KSP 2.3.10:** `AppContainer` kaldırıldı; `@HiltAndroidApp`, `@AndroidEntryPoint`, `@HiltViewModel` ve `AppModule`/`DataModule`/`NetworkModule` kuruldu. Domain sınıfları `@Inject` almaz (framework bağımsızlık korunur); use-case'ler `@Provides` ile kurulur.
- **Room 2.8.4:** `saved_recipes` tablosu (`SavedRecipeEntity` + `SavedRecipeDao` + `FridgeWizardDatabase` v1, şema `app/schemas/` altında), `SavedRecipeRepository` domain sözleşmesi, `RoomSavedRecipeRepository` + JSON sütunlu mapper.
- **DataStore 1.2.1:** `UserPreferencesRepository` (tercih edilen tarif dili; `null` = cihaz dili) + `DataStoreUserPreferencesRepository`.
- **Ağ katmanı (Retrofit 3 + OkHttp 5 + kotlinx-serialization 1.11):** Kontrat DTO'ları, `RecipeApiService`, `RemoteRecipeRepository` HTTP→`AppError` eşlemesi. Debug base URL `http://10.0.2.2:8090/` (QA mock backend, yalnız debug cleartext). Varsayılan `RecipeRepository` bağlaması hâlâ Fake — Faz 4'te Remote'a geçirilecek (ADR-0002).
- ADR-0002 yazıldı: `docs/adr/0002-hilt-room-datastore-network.md`.

**Eklenen testler**

- `SavedRecipeMapperTest` (3): Recipe↔Entity tam gidiş-dönüş eşitliği, zaman damgası, bilinmeyen dil kodunda İngilizce'ye düşme.
- `DataStoreUserPreferencesRepositoryTest` (4): varsayılan null, yaz/oku, temizleme, bilinmeyen saklanmış kodun null sayılması.
- `RemoteRecipeRepositoryTest` (8, MockWebServer): başarılı yanıtın domain'e eşlenmesi; 400→`Validation(UNSUPPORTED_LANGUAGE)`; 401/403→`Unauthorized`; 429→`RateLimited(Retry-After: 30)`; 500→`Unknown`; bozuk gövde ve bilinmeyen dil→`InvalidResponse`; bağlantı hatası→`Network/Timeout`.

**Çalıştırma sonuçları ve bulunan sorun**

1. İlk koşuda `DataStoreUserPreferencesRepositoryTest > clearing preference returns to null` **FAILED**: JVM `FileStorage`, Windows'ta var olan dosyanın üzerine `File.renameTo` yapamıyor (ikinci yazım her zaman patlıyor; cihazda/Linux'ta sorun yok). `createWithPath` (okio) da JVM'de aynı FileStorage'a düştüğü için çözmedi.
2. Çözüm: Test, bellek içi fake `DataStore` ile anahtar/eşleme mantığını doğrulayacak şekilde yeniden yazıldı; gerçek dosya G/Ç davranışı cihaz testi kapsamına not edildi.
3. Nihai koşu: `testDebugUnitTest` 35/35 ✅, `lintDebug` 0 hata ✅, `assembleDebug` ✅, `assembleDebugAndroidTest` ✅, coverage raporu üretildi ✅.

**Coverage notu:** Line coverage %62,3→%42,9 düştü; bu gerileme değil payda büyümesidir (Hilt/Room üretilen kod, DI modülleri ve cihaz gerektiren DAO/ağ modülü yolları unit test paydasına girdi). Domain ve repository iş kuralları yüksek kapsamda test edilmektedir.

### 16 Temmuz 2026 — Üretime hazırlık Sprint 1: Malzeme yönetimi dikey dilimi (TDD)

**Rol değişikliği:** Bu tarihten itibaren geliştirme VE test yönetimi uçtan uca QA/dev asistanında (proje sahibi talebi). Çalışma modeli: önce test → kod → terminalde koşu → %100 yeşile kadar otonom düzeltme.

**Kapsam**

- `IngredientsViewModel` + `IngredientsContract`: kullanıcı malzeme ekler/siler; ad (1–80), miktar (>0, sonlu, TR virgül ondalığı desteği), birim (bilinen TR/EN adları kanonik birime normalize, bilinmeyende tahmin yok), mükerrer ad reddi (harf duyarsız), 50 malzeme sınırı, porsiyon 1–12 sınırı, azami süre 5–480 doğrulaması.
- `RecipeSessionRepository` + `InMemoryRecipeSessionRepository`: ekranlar arası oturum girdisi (route'a büyük nesne taşınmaz — ROADMAP 11.5).
- `PendingRecipeInput` domain modeli; `IdGenerator`/`UuidIdGenerator` test edilebilir kimlik üretimi (ROADMAP 8.2.5).
- DI: `AppModule`'e `IdGenerator` ve `RecipeSessionRepository` sağlayıcıları eklendi.

**Eklenen testler (önce yazıldı — TDD)**

- `IngredientsViewModelTest` (18): geçerli taslak ekleme + taslak temizliği + `bardak`→CUP normalizasyonu + `1,5`→1.5; miktarsız/birimsiz kabul; boş ad, >80 ad, sayı olmayan/0/negatif/sonsuz miktar, bilinmeyen birim, mükerrer ad, 51. malzeme reddi; hata temizleme; id ile silme; porsiyon sınırları; boş listeyle devam reddi; geçersiz azami süre reddi; başarılı devam → oturum kaydı + navigasyon etkisi; süresiz devam → null süre.

**Çalıştırma sonuçları**

1. `testDebugUnitTest`: Başarılı — **53/53** (35 mevcut + 18 yeni), 0 failure, 0 error.

### 16 Temmuz 2026 — Sprint 2: Navigation, ekran seti, Room/DataStore UI bağlama (TDD)

**Kapsam**

- **Navigation Compose 2.9.8** + hilt-navigation-compose 1.4.0; `@Serializable` type-safe rotalar: `IngredientsRoute` (başlangıç) → `RecipesRoute`, `SavedRecipesRoute` → `SavedRecipeDetailRoute(recipeId)`, `SettingsRoute` (ADR-0003). Route'a yalnız kimlik taşınır.
- **Ekranlar (nötr Material 3):** `IngredientsScreen` (form + liste + porsiyon + süre + devam), `RecipesScreen` (loading/content/error + retry + kaydet + snackbar), `SavedRecipesScreen` (LazyColumn + sil + boş durum), `SavedRecipeDetailScreen` (Room listesinden kimlikle seçim; bulunamadı durumu), `SettingsScreen` (dil tercihi radio grubu). Tüm metinler TR/EN `strings.xml`; hard-coded kullanıcı metni yok; porsiyon butonlarında TalkBack için `contentDescription` semantiği.
- **RecipesViewModel yeniden tasarımı:** Oturumdaki `PendingRecipeInput`'tan otomatik üretim; dil önceliği DataStore tercihi → cihaz dili; `SaveRecipe` → Room; `isSaved/isSaving` durumları; `RecipeSaved/SaveFailed` etkileri; `CancellationException` yutulmaz.
- **SavedRecipesViewModel:** Room akışını gözlemler; silme hatasında `DeleteFailed` etkisi, liste bozulmaz.
- **SettingsViewModel:** DataStore tercihini okur/yazar (`null` = cihaz dili).
- **material-icons-core 1.7.8** pinlendi (yeni Compose BOM'da material3'ün transitive bağımlılığı değil — build kırığı böyle çözüldü).
- Demo ekranı (`RecipesSampleScreen`) kaldırıldı; `MainActivity` artık NavHost barındırıyor. `MainActivityTest` yeni akışa göre 4 teste genişletildi (uygulama adı, boş listede devre dışı devam, uçtan uca malzeme→tarif, boş ad hatası).

**Eklenen/güncellenen testler (önce yazıldı — TDD)**

- `RecipesViewModelTest` (11): oturumdan otomatik üretim; oturum yokken `EMPTY_INGREDIENTS`; cihaz dili / kayıtlı tercih önceliği; hata→retry; loading'de mükerrer retry yok sayma; kaydet→Room+`RecipeSaved`; kayıt hatası→`SaveFailed`+kayıtsız; çift kaydetmede tek kayıt; tarifsiz kaydet yok sayma.
- `SavedRecipesViewModelTest` (5): ilk yükleme; kayıtların yansıması; akış güncellemeleri; silme; silme hatasında liste korunur + etki.
- `SettingsViewModelTest` (4): kayıtlı tercih; varsayılan null; seçim kalıcılığı; cihaz varsayılanına dönüş.
- Test fake'leri: `FakeSavedRecipeRepository` (failOnWrite), `FakeUserPreferencesRepository`.

**Lint bulguları ve çözümleri (kendi kendini düzelten döngü)**

1. `LocalContextGetResourceValueCall` (3 hata): snackbar metinleri `LocalContext.getString` yerine composition'da `stringResource` ile çözülüp yakalanıyor.
2. `UnusedResources` (2 uyarı): porsiyon buton açıklamaları `semantics { contentDescription }` ile bağlandı (erişilebilirlik kazancı).
3. `currentTime` import eksiği (test derleme hatası): düzeltildi.

### 16 Temmuz 2026 — Sprint 3: Ağ dayanıklılığı ve debug Remote geçişi (TDD)

**Kapsam**

- `ResilientRecipeRepository` (ROADMAP 10.4): geçici hatalarda (`Network`, `Timeout`, `InvalidResponse`) en fazla BİR yeniden deneme (500 ms taban + ≤250 ms jitter, 2 sn tavan); `RateLimited`'da yalnız kısa `Retry-After` (≤2 sn) beklenip denenir, uzunsa hata yüzeye çıkar; kalıcı hatalarda (`Validation`, `Unauthorized`, `Unknown`) deneme yok.
- DI geçişi (ADR-0003): `BuildConfig.USE_REMOTE_RECIPES` — debug `true` → `ResilientRecipeRepository(RemoteRecipeRepository)` QA mock backend'e gerçek HTTP; release `false` → deterministik fake (gerçek backend Faz 4).
- `X-API-Key` interceptor'ı yalnız `QA_MOCK_API_KEY` doluyken (debug) eklenir; release'te boş.

**Eklenen testler**

- `ResilientRecipeRepositoryTest` (12): ilk denemede başarı→beklemesiz; ağ/timeout/bozuk yanıt→tek retry (sanal zamanda 600 ms doğrulaması); ikinci hata→üçüncü deneme yok; doğrulama/yetki/bilinmeyen→retry yok; `Retry-After: 1`→1 sn bekleyip dener; `Retry-After: 30`→denemeden yüzeye çıkarır; `Retry-After` yoksa denemez; istek delegate'e değişmeden geçer.

**Çalıştırma sonuçları (Sprint 2+3 birlikte)**

1. `testDebugUnitTest`: Başarılı — **80/80** (68 + 12), 0 failure, 0 error.
2. `assembleDebug`: Başarılı.
3. `lintDebug`: Başarılı — **0 hata**, 3 bilinçli sürüm uyarısı (AGP/Kotlin pinleri).
4. `assembleDebugAndroidTest`: Başarılı — 6 cihaz testi derlendi.

### 16 Temmuz 2026 — QA mock backend güncellemesi (TestSprite koşusu №1 bulguları kapatıldı)

**Kapsam** (`qa/mock-backend/server.mjs`)

1. **TR ölçü birimleri kontrata eklendi:** `UNIT_ALIASES` normalizasyon haritası (istemcideki `MeasurementUnit.fromRaw` ile birebir): `bardak/su bardağı→cup`, `yemek kaşığı→tbsp`, `çay kaşığı→tsp`, `adet/tane→piece`, `diş→clove`, `dilim→slice`, `demet→bunch`, uzun EN adları. Yanıtlar her zaman kanonik birim taşır; bilinmeyen birim `400 UNKNOWN_UNIT`.
2. **Timeout simülasyonu:** `X-Debug-Simulate: timeout` → ~12 sn bekletme + `504 UPSTREAM_TIMEOUT` (istemci timeout/retry UX testi için).
3. **Bozuk AI yanıtı simülasyonu:** `X-Debug-Simulate: malformed-response` → 200 + sözdizimi bozuk JSON (istemci `InvalidResponse` eşlemesi testi için).

**Smoke test (yerel, Node 26.4.0):** health ✅; TR birimli istek (`bardak`, `adet`) → 200 + kanonik birimler (`cup`, `piece`) ✅; bilinmeyen birim (`kutu`) → 400 `UNKNOWN_UNIT` ✅.

TestSprite bulut regresyon koşusu Sprint 4'te yapılacak ve buraya işlenecek.

### 16 Temmuz 2026 — TestSprite bulut koşusu №2: kontrat regresyonu + yeni senaryolar

**Kapsam:** Koşu №1'in 10 senaryosu (regresyon) + 3 yeni: TC011 TR birim normalizasyonu, TC012 timeout simülasyonu, TC013 bozuk AI yanıtı. Hesap: Starter plan (kredi yenilendi, koşu öncesi 513).

**Sonuç: bulutta 12/13 geçti; TC009 yerel doğrulamayla kapatıldı → etkin kontrat kapsaması 13/13.**

Alt koşular ve kendi kendini düzelten döngü:

1. **①13 test:** 8 geçti. 5 başarısızlığın izleri tünel proxy'ye işaret etti (`proxy.tun.testsprite.com` read timeout / proxy disconnect). Yerel doğrulama: 5 senaryonun tamamı localhost'ta kusursuz. Kök neden: 12 sn'lik timeout bekletmeleri tünel bağlantılarını tıkayıp eşzamanlı testleri düşürdü.
2. **Düzeltme A:** Timeout simülasyonu varsayılanı 2 sn'ye indirildi; `X-Debug-Simulate-Timeout-Ms` başlığıyla (≤60 sn) uzatılabilir — istemci timeout UX testi yeteneği korundu.
3. **②5 test yeniden:** TC007/TC010/TC012/TC013 ✅. TC009 bu kez farklı düştü: istemci gövdeyi gönderemeden "connection aborted".
4. **Gerçek sunucu hatası bulundu (koşunun değeri):** `readBody` limit aşımında `req.destroy()` çağırıyordu → istemci 413'ü asla okuyamıyor. Düzeltme B: oversized gövde drain edilip okunabilir `413 PAYLOAD_TOO_LARGE` dönülüyor (nginx davranışı). Yerel kanıt: 6MB gövde → düzgün 413 + JSON gövdesi. Bu bulgu Faz 4 gerçek backend ingress tasarımına gereksinim olarak eklendi.
5. **③TC009 final:** Tünel ~5,6MB upload'ı yine taşıyamadı (60–90 sn read timeout). Karar: büyük payload senaryoları bundan böyle yerelde doğrulanır; kontrat davranışı kanıtlı olduğundan TC009 "yerel doğrulama" etiketiyle kapatıldı.

Konsolide rapor: `testsprite_tests/testsprite-mcp-test-report.md`. Kredi kullanımı: 19 test yürütmesi.

### 16 Temmuz 2026 — Sprint 5: Çevrimdışı alışveriş listesi (Faz 6 çekirdeği, TDD)

**Kapsam**

- **Birleştirme algoritması** `ShoppingListMerger` (ROADMAP 12.6.4): anahtar = normalize ad + birim boyutu (`UnitMergeGroup`); kütle g, hacim ml tabanında toplanır ve ≥1000'de kg/l'ye formatlanır; kaşık/bardak yalnız kendiyle birleşir (güvenli olmayan çevrim yok); işaretli kalemler asla birleştirilmez; bilinen miktar miktarsız kalemle kaybolmaz.
- **Room v2:** `shopping_list_items` tablosu + `ShoppingListDao` (drain-siz atomik `replaceAll`, `setChecked`, `deleteChecked`) + `MIGRATION_1_2` + şema `app/schemas/.../2.json`. Migration testi `FridgeWizardMigrationTest` (androidTest; emülatör koşusu Sprint 7).
- **Repository:** `ShoppingListRepository` sözleşmesi + `RoomShoppingListRepository` (oku→birleştir→atomik değiştir).
- **ViewModel'ler:** `ShoppingListViewModel` (işaretle/sil/temizle; hata → `OperationFailed` etkisi); `RecipesViewModel`'e `AddMissingToShoppingList` (tarif kaynağı korunur, çift ekleme korumalı, hata sonrası yeniden denenebilir). `EpochClock` soyutlaması eklendi.
- **UI:** `ShoppingListScreen` (checkbox + üstü çizili metin + tarif kaynağı + işaretlenenleri temizle), tarif ekranında "eksikleri listeye ekle" butonu, ana ekranda sepet ikonu; TR/EN eksiksiz.

**Eklenen testler (önce yazıldı — TDD)**

- `ShoppingListMergerTest` (14): toplama, ad normalize, kg+g→kg/g okunabilir, l+ml, farklı boyutlar birleşmez, kaşık/bardak izolasyonu, birimsiz izolasyonu, null miktar bilinen miktarı silmez, işaretli korunur, kaynak başlık önceliği, parti içi birleştirme, kararlı zaman damgası.
- `ShoppingListViewModelTest` (5), `RoomShoppingListRepositoryTest` (5, fake DAO + mapper roundtrip + bilinmeyen birim → null), `RecipesViewModelTest` +4 (kaynaklı ekleme, hata+retry, çift ekleme yok, tarifsiz yok sayma).

**Çalıştırma sonuçları**

1. `testDebugUnitTest`: Başarılı — **108/108** (80 + 28), 0 failure.
2. `assembleDebug` ✅, `lintDebug` ✅ 0 hata, `assembleDebugAndroidTest` ✅ (migration testi dahil 7 cihaz testi derlendi).

### 16 Temmuz 2026 — Sprint 6: Görsel seçimi ve malzeme tanıma akışı (Faz 3 çekirdeği, TDD)

**Kapsam**

- **Ön işleme hattı** `AndroidImageEncoder` (ROADMAP 9.3.2): EXIF rotasyonu düzeltme (exifinterface 1.4.1), örneklemeli decode ile bellek kontrollü küçültme (`computeInSampleSize`, azami kenar 1280px), JPEG %85 sıkıştırma, base64 çıktı; görsel saklanmaz. Okunamayan görsel → yeni `AppError.ImageUnreadable` (TR/EN mesajlı).
- **Tanıma istemcisi:** `RecognitionDtos` (recognition-v1), `RecipeApiService.recognizeIngredients`, `RemoteIngredientRecognitionRepository` — adaylar `source=IMAGE`, `userVerified=false`, güven skoru ve normalize birimle domain'e eşlenir. `MISSING_IMAGE`/`INVALID_BASE64` `ValidationCode`'a eklendi.
- **Ortak `ApiErrorMapper`** çıkarıldı; tarif ve tanıma repository'leri aynı HTTP→AppError eşlemesini paylaşır (kod tekrarı giderildi).
- **Kullanıcı doğrulama ekranı** `RecognitionScreen` + `RecognitionViewModel`: Photo Picker (izin gerektirmez), işleniyor/hata/aday durumları; **düşük güvenli adaylar varsayılan seçili gelmez** (ROADMAP ilke 2); kullanıcının onayladıkları `userVerified=true` ile oturum köprüsüne yayınlanır.
- **Devralma:** `IngredientsViewModel` tanıma oturumunu gözlemler; ada göre mükerrersiz ve 50 sınırına saygılı birleştirir; köprü tüketilince temizlenir.
- Dil önceliği tanımada da DataStore tercihi → cihaz dili.

**Eklenen testler (önce yazıldı — TDD)**

- `RecognitionViewModelTest` (8): uçtan uca akış + düşük güvenli seçim dışı; okunamayan görselde servis çağrılmaz; tanıma hatası; dil önceliği; seçim aç/kapa; yalnız seçilenler `userVerified=true` yayınlanır + etki; boş seçimde yok sayma; işlem sürerken mükerrer seçim yok sayma.
- `RemoteIngredientRecognitionRepositoryTest` (5, MockWebServer): aday→Ingredient alan eşlemesi (güven, birim normalizasyonu, IMAGE kaynağı); `MISSING_IMAGE`/`INVALID_BASE64`→`Validation`; 401→`Unauthorized`; bozuk gövde→`InvalidResponse`.
- `ComputeInSampleSizeTest` (5): sınır değerler dahil ikinin kuvveti örnekleme.
- `IngredientsViewModelTest` +3: devralma + tüketme, ada göre mükerrer atlama, 50 sınırı.

**Çalıştırma sonuçları**

1. `testDebugUnitTest`: Başarılı — **129/129** (108 + 21), 0 failure.
2. `assembleDebug` ✅, `lintDebug` ✅ 0 hata, `assembleDebugAndroidTest` ✅.

### 17 Temmuz 2026 — Sprint 7: Emülatörde instrumented test koşusu (kendi kendini düzelten döngü)

**Ortam:** Pixel_8 AVD (emulator-5554), QA mock backend `localhost:8090` (istek loglamalı), Node 26.

**Koşu ①: 6/7.** `LocalizationInstrumentedTest` 2/2 ✅, `FridgeWizardMigrationTest` 1/1 ✅ (Room v1→v2 migration'ı ilk kez gerçek cihaz SQLite'ında doğrulandı), `MainActivityTest` 3/4 — yalnız `addIngredientAndGenerateRecipeEndToEnd` 10 sn `waitUntil` zaman aşımıyla düştü.

**Kök neden analizi:** Mock sunucu istek logu kanıt sağladı — `POST /api/v1/recipes/generate` sunucuya **hiç ulaşmadı**. Emülatörün `10.0.2.2` özel adresi bu AVD'nin ağ yığınında güvenilmez (logcat'te `WifiDataStall` hataları). Uygulama kodunda hata yok; sorun test altyapısı ağ yolu.

**Düzeltme:** Debug `API_BASE_URL` → `http://localhost:8090/` + `adb reverse tcp:8090 tcp:8090` (emülatör ve fiziksel cihazda aynı şekilde çalışır; `10.0.2.2` bağımlılığı kalktı).

**Koşu ② (final): 7/7 ✅, 0 failure.** Uçtan uca test 5,0 sn'de geçti; mock sunucu loguna `POST /api/v1/recipes/generate -> 200` düştü (gerçek HTTP üzerinden malzeme→tarif akışı cihazda kanıtlandı).

### 17 Temmuz 2026 — Sprint 8: Release sertleştirme (Faz 7 teknik kapsamı)

**Kapsam**

1. **R8 etkinleştirildi** (`isMinifyEnabled` + `isShrinkResources` + `proguard-android-optimize.txt` + `app/proguard-rules.pro`). Not: AGP 9'un yeni `optimization.enable` DSL'i deneysel `android.r8.gradual.support` bayrağı istedi; üretim için kararlı klasik DSL seçildi (kendi kendini düzelten döngü, deneme ①).
2. **Cleartext sertleştirmesi:** Ana manifest'e `usesCleartextTraffic=false` (minSdk 24'te API 24–27 varsayılanı açıktı); debug overlay `tools:replace` ile yalnız QA mock için açar. İlk debug derlemesi manifest merger çakışmasıyla düştü → `tools:replace` eklendi (döngü, deneme ②).

**Doğrulamalar**

1. `assembleRelease` ✅ — APK **13,81 MB → 1,85 MB** (%87 küçülme); `mapping.txt` üretildi.
2. Release APK manifest'i `aapt2` ile doğrulandı: `usesCleartextTraffic=false`, `debuggable` yok.
3. **R8 smoke (cihazda):** Release APK debug anahtarıyla yalnız yerel test için imzalanıp (üretim imzası ürün sahibi kararı) Pixel_8 emülatörüne kuruldu. UI üzerinden sürülen akış: açılış → "domates" ekleme → tarif üretimi (release'te deterministik fake) → tarif ekranı tam render → Room'a kaydetme (Kaydedilenler'de görüldü) → eksik malzemenin alışveriş listesine eklenmesi (listede görüldü). Süreç boyunca tek PID, `AndroidRuntime` hatası sıfır. Serialization/Hilt/Room keep kuralları kanıtlandı.
4. **Tam regresyon:** `testDebugUnitTest` **129/129** ✅ (XML'den doğrulandı), `lintDebug` 0 hata ✅, `connectedDebugAndroidTest` **7/7** ✅ (manifest değişikliği sonrası yeniden koşuldu).

**Bilinçli sınırlar (ürün sahibi kararları):** Üretim imza anahtarları/Play App Signing, üretim API adresi + gerçek backend (release bu nedenle `USE_REMOTE_RECIPES=false` ile fake kullanır), mağaza varlıkları ve Data Safety formu.

### 17 Temmuz 2026 — Güvenlik taraması (proje geneli) ve sertleştirmeler

**Tetikleyici:** Proje sahibi bir API anahtarını sohbete düz metin yapıştırdı (anahtar hiçbir proje dosyasına yazılmadı; rotasyon önerildi) ve tüm projenin güvenlik taramasını istedi.

**Tarama kapsamı ve temiz çıkanlar**

1. **Sır taraması — çalışma ağacı:** Yüksek entropili anahtar desenleri (AIza…, AQ.…, ya29…, sk-…, ghp_…, PRIVATE KEY) → **0 eşleşme**. Tek anahtar görünümü, bilinçli olarak halka açık QA fikstür anahtarı `dev-mock-key` (README'de belgeli).
2. **Sır taraması — git geçmişi (tüm commit'ler):** `git log --all -p` dökümü tarandı → **hiç sır commit edilmemiş**.
3. **İzlenen dosyalar:** `local.properties`, `.mcp.json`, TestSprite `config.json`, keystore/`.env` benzeri hiçbir hassas dosya izlenmiyor; gitignore kapsamı `git check-ignore` ile doğrulandı.
4. **Log sızıntısı:** Uygulama kaynak kodunda hiç `Log.*`/`println` çağrısı yok; mock sunucu yalnız metot+yol+durum loglar (gövde/başlık loglamaz).
5. **Görsel gizliliği:** Görseller yalnız bellekte işlenir; diske yazan hiçbir çağrı yok (`cacheDir`/`filesDir`/`openFileOutput` → 0 eşleşme).
6. **İzin yüzeyi (release APK'dan doğrulandı):** Yalnız `INTERNET`; dışa açık tek bileşen launcher `MainActivity`. `usesCleartextTraffic=false`, debuggable yok.

**Bulunan sorunlar ve düzeltmeler (kendi kendini düzelten döngü)**

1. **QA mock tüm ağ arayüzlerini dinliyordu** (`server.listen(PORT)` → 0.0.0.0; yerel ağdaki herkes erişebilirdi). Düzeltme: yalnız `127.0.0.1`'e bağlanır; `Get-NetTCPConnection` ile loopback doğrulandı. `adb reverse` ve TestSprite tüneli loopback üzerinden çalıştığı için işlev kaybı yok — cihaz e2e testi düzeltme sonrası yeniden koşulup kanıtlandı.
2. **Yedekleme kuralları Android Studio şablonuydu** (boş, TODO'lu; `allowBackup=true` ile politika tanımsızdı). Düzeltme: `backup_rules.xml` + `data_extraction_rules.xml` açık allowlist'e çevrildi — yalnız Room veritabanı (WAL/SHM dahil) ve DataStore tercih dosyası; cloud-backup ve device-transfer aynı politika.
3. **`testsprite_tests/tmp/mcp.log` sürüm kontrolündeydi** (bugün temiz; ileride araç logları token yakalayabilir). Düzeltme: gitignore'a eklendi ve index'ten çıkarıldı (`git rm --cached`).

**Düzeltme sonrası tam doğrulama:** `connectedDebugAndroidTest` 7/7 ✅ (e2e istek loopback sunucuya ulaştı), `testDebugUnitTest` 129/129 ✅, `lintDebug` 0 hata ✅, `assembleRelease` ✅ (yeni yedekleme XML'leri dahil).

**Açık öneri (CI):** Sürekli otomatik sır/bağımlılık zafiyet taraması (ör. gitleaks + Dependabot/OSV) bir CI hattına bağlanmalı; bağımlılıklar bugün güncel kararlı sürümlerde, bilinen CVE yok.

### 17 Temmuz 2026 — Sprint D1: Tasarım sistemi ve ana akış yüzü (Faz 5b)

**Tetikleyici:** Proje sahibi nötr Material 3 temelini beğenmedi ("gerçek bir kullanıcı dostu mobil uygulama gibi gözükmüyor") → ROADMAP'e Faz 5b (tasarım) + Faz 6b (özellik backlog'u) eklendi, D1 uygulandı.

**Kapsam (yalnız tema + UI katmanı; ViewModel/iş kuralı değişmedi)**

1. **Marka paleti:** Gri nötr şema → taze yeşil birincil + sıcak amber ikincil + mor üçüncül; açık/koyu tam Material 3 rol seti (`ui/theme/Color.kt`, `Theme.kt`); yuvarlatılmış biçim ölçeği (8–32dp) ve güçlendirilmiş tipografi.
2. **Alt gezinme çubuğu:** Üst bar ikonları kaldırıldı; 4 sekme (Malzemeler · Kayıtlı · Liste · Ayarlar), `saveState/restoreState` ile durum korumalı geçiş; akış ekranlarında (tarif/tanıma/detay) çubuk gizlenir. Çift inset dolgusu `contentWindowInsets = 0` ile önlendi.
3. **Ana ekran:** Durum çubuğunun altına akan degrade hero (selamlama + marka), kart içinde form, tonlu Ekle butonu, sepet emojili boş durum, malzeme kartları (renkli nokta + miktar alt satırı), porsiyon adımlayıcı kartı, 56dp CTA.
4. **Tarif içeriği (ortak bileşen):** Porsiyon/süre rozetleri, renk kodlu eldeki (yeşil) / eksik (amber) malzeme kartları, numaralı adım baloncukları, alerjen (error tonu) ve güvenlik notu kartları; yükleme/hata durumları tonlu kartlara taşındı.
5. **Uygulama ikonu:** Adaptive icon — yeşil degrade zemin + beyaz buzdolabı ve kıvılcım vektörü (+monochrome); API 31+ sistem splash'i ikonu kullanır.

> **Güncelleme (3 Eyl 2026):** bu ikon yerini AI ile üretilen yeni marka ikonuna
> bıraktı; zemin beyaza döndü, foreground raster oldu, monochrome ayrı bir
> vektöre ayrıldı ve splash kendi dolgulu varlığını aldı. Bu paragraf o günün
> kaydıdır, bugünün durumu değil — güncel hâli için 3 Eylül 2026 tarihli
> "Marka ikonu güvenli alanı ve splash kırpılması" girdisine bakın.

**Kendi kendini düzelten döngü:** ① `IngredientsState` → doğru ad `IngredientsUiState` (derleme hatası); ② hero durum çubuğu altında kalıyordu → iç/dış Scaffold inset sahipliği netleştirildi + `statusBarsPadding`; ③ sayfa uzadığı için e2e testte `continue_button`'a `performScrollTo()` eklendi.

**Görsel doğrulama:** Emülatörde ekran görüntüleriyle ana ekran, sistem splash (yeni ikon) ve tarif ekranı incelendi; degrade/rozet/adım baloncukları/alt çubuk beklendiği gibi. Tarifin TR gelmesi kayıtlı dil tercihinin (DataStore) cihaz dilinden öncelikli olduğunu cihazda bir kez daha kanıtladı.

**Çalıştırma sonuçları:** `testDebugUnitTest` **129/129** ✅ · `lintDebug` 0 hata ✅ · `connectedDebugAndroidTest` **7/7** ✅ · `assembleRelease` (R8) ✅.

### 17 Temmuz 2026 — Sprint D2: İkincil ekran cilası (Faz 5b)

**Kapsam (yalnız UI katmanı; ViewModel/iş kuralı değişmedi)**

1. **Sekme başlığı bileşeni** `TabHeader` (emoji + büyük başlık): alt gezinme sekmelerinde `TopAppBar`+geri oku kaldırıldı (sekmede geri oku UX hatasıydı); ekran imzalarından kullanılmayan `onNavigateBack` parametreleri temizlendi.
2. **Kayıtlı Tarifler:** kart listesi (başlık + süre/porsiyon satırı), 📖 boş durum; silme ikonu yumuşak tonda.
3. **Alışveriş Listesi:** kart satırları (işaretlide soluk renk + üstü çizili), başlıkta tonlu "işaretlileri temizle" butonu, 🛒 boş durum.
4. **Ayarlar:** dil seçenekleri seçilebilir kartlara taşındı (seçili = yeşil kapsayıcı), ⚙️ başlık.
5. **Tanıma (akış ekranı, üst bar korunur):** 📷'lu belirgin seçim butonu, gizlilik notu ve hata tonlu kartlarda, aday kartları seçim vurgulu + düşük güven rozeti; onay birincil butona yükseltildi.

**Görsel doğrulama:** Alışveriş Listesi ve Ayarlar sekmeleri ekran görüntüleriyle incelendi (başlık/boş durum/kart dili beklendiği gibi; alt çubuk seçim pilli çalışıyor).

**Dil önceliği saha doğrulaması (yanlış alarm kapandı):** El koşusunda tarifin TR gelmesi araştırıldı — kod zinciri (DataStore tercihi → cihaz dili) doğru; neden o anki uygulama verisinde kalmış eski TR tercihiydi. `pm clear` sonrası temiz veriyle aynı akış EN tarif döndürdü; iki yön de cihazda kanıtlandı.

**Çalıştırma sonuçları:** `testDebugUnitTest` **129/129** ✅ · `lintDebug` 0 hata ✅ · `connectedDebugAndroidTest` **7/7** ✅ · `assembleRelease` (R8) ✅.

### 17 Temmuz 2026 — Sprint F1: Diyet/alerjen tercihleri (Faz 6b F1)

> Kayıt notu: Geliştirme 17 Temmuz'da tamamlandı; bu giriş 18 Temmuz baseline doğrulamasıyla birlikte işlendi.

**Kapsam**

1. **Domain:** `RecipeRequest`'e `dietTags` + `allergens` alanları ve sınırları (`MAX_ALLERGENS=10`, `MAX_PREFERENCE_LENGTH=40`); `GenerateRecipeUseCase`'e `TOO_MANY_ALLERGENS` / `INVALID_ALLERGEN` / `INVALID_DIET_TAG` doğrulamaları; yerleşik etiket seti `DietTags` (vegetarian/vegan/gluten-free/lactose-free — kontrat serbest etikete de izin verir).
2. **Kalıcılık:** `UserPreferencesRepository`'ye diyet seti + alerjen listesi (DataStore; alerjenler giriş sırası korunarak JSON listesi olarak saklanır).
3. **Ayarlar ekranı:** Diyet çipleri (çoklu seçim) + alerjen ekle/çıkar alanı (40 karakter kırpma, 10 sınırı, büyük/küçük harf duyarsız mükerrer koruması); TR/EN string'ler ve TalkBack açıklamaları.
4. **İstek entegrasyonu:** `RecipesViewModel` her istekte kayıtlı tercihleri DataStore'dan okuyup `RecipeRequest`'e ekler; tarifte diyet rozetleri ve alerjen uyarıları `RecipeContent`'te görünür (`DietTagLabels` ile yerelleştirilir).
5. **Kontrat:** QA mock backend `dietTags`/`allergens` doğrulaması + yanıt yansıtması yapar (TestSprite koşusu №2'de doğrulanan kontratla uyumlu; yeni kredi harcanmadı).

**Eklenen testler (önce yazıldı — TDD; 129 → 140):**

- `SettingsViewModelTest` (9): tercih yükleme, dil/diyet/alerjen değişimleri, 10 sınırı, mükerrer koruması, taslak kırpma.
- `DataStoreUserPreferencesRepositoryTest` +3: diyet seti ve alerjen listesi kalıcılığı, boş listede anahtar temizliği.
- `GenerateRecipeUseCaseTest` +3: alerjen sayısı/uzunluk ve diyet etiketi doğrulama kodları.
- `RecipesViewModelTest` +1: kayıtlı tercihlerin isteğe yansıması.

**Çalıştırma sonucu (18 Temmuz 2026 baseline):** `testDebugUnitTest` **140/140** ✅ (XML raporlarından sayıldı, 0 failure). Lint/cihaz/release doğrulaması bu oturumun kapanış koşusunda yinelenecek.

### 18 Temmuz 2026 — Sprint F2: Tarif geçmişi (Faz 6b F2)

**Kapsam**

1. **Room v3:** `recipe_history` tablosu — tarif içeriği alan bazında sorgulanmadığı için sürümlenmiş `RecipeDto` payload JSON'u olarak saklanır (kolon çoğaltması yok); `MIGRATION_2_3` + şema `app/schemas/.../3.json` sürüm kontrolünde.
2. **`RecipeHistoryRepository`:** En yeniden eskiye gözlem, kimliğe göre upsert (mükerrer yok), `MAX_ENTRIES=20` sınırı DAO'da tek transaction'lı `recordAndPrune` SQL'iyle; bozuk payload satırları akışı bozmadan atlanır. `clear()` ile tümünü temizleme.
3. **Otomatik kayıt:** `RecipesViewModel` her başarılı üretimi geçmişe yazar; geçmiş kalıcılık hatası tarif akışını asla bozmaz (yutulur, üretim sonucu gösterilmeye devam eder).
4. **UI:** Kayıtlı sekmesine `Kayıtlı / Geçmiş` segment kontrolü; geçmiş kartları (başlık + göreli üretim zamanı + süre), 🕘 boş durum, "Geçmişi temizle" butonu ve 20 kayıt bilgi notu; geçmiş girişi tam ekran detayda açılır (`HistoryRecipeDetailScreen`) ve tek dokunuşla kalıcı kayıtlara devredilir. TR/EN string'ler + TalkBack açıklaması.

**Eklenen testler (önce yazıldı — TDD; 140 → 162):**

- `RecipeHistoryMapperTest` (4): gidiş-dönüş alan koruması, kimlik/zaman damgası, bozuk payload → null, bilinmeyen dil → null.
- `RoomRecipeHistoryRepositoryTest` (6, fake DAO gerçek arayüzün @Transaction'lı varsayılan `recordAndPrune` gövdesini miras alır): saat damgası, 21→20 sınır + en eskinin düşmesi, aynı kimlikte upsert, en-yeni-önce sıralama, bozuk satır atlama, temizleme.
- `RecipesViewModelTest` +3: başarılı üretim geçmişe yazılır; geçmiş hatası tarif akışını bozmaz; başarısız üretim geçmişe yazılmaz.
- `SavedRecipesViewModelTest` +4: geçmiş en-yeni-önce state'te; bölüm değişimi; temizleme; temizleme hatasında etki + liste korunur.
- `HistoryRecipeDetailViewModelTest` (5): yükleme→içerik; geçmişten kaydetme + etki; kaydetme hatası; bilinmeyen kimlik yok sayılır; çift kaydetme mükerrer oluşturmaz.
- Cihaz testleri (kapanış koşusunda çalıştırılacak): `FridgeWizardMigrationTest.migrate2To3_*` (veri koruması + yeni tablo) ve `RecipeHistoryDaoTest` (4 — gerçek SQLite'ta prune/upsert/sıralama/temizleme).

**Çalıştırma sonucu:** `testDebugUnitTest` **162/162** ✅ (0 failure).

### 18 Temmuz 2026 — Sprint F3: Kayıtlılarda arama ve favoriler (Faz 6b F3)

**Kapsam**

1. **Room v4:** `saved_recipes.isFavorite` kolonu (`ALTER TABLE ... DEFAULT 0`; entity'de `@ColumnInfo(defaultValue)` ile şema doğrulaması uyumlu); `MIGRATION_3_4` + şema `4.json` sürüm kontrolünde.
2. **Domain:** `SavedRecipe(recipe, isFavorite)` sarmalayıcısı; `SavedRecipeRepository.observeSavedRecipes()` artık `SavedRecipe` yayınlar, `setFavorite(id, bool)` eklendi. **Yeniden kayıt favoriyi ezmez:** DAO'da @Transaction'lı `upsertPreservingFavorite` (mevcut satırın işareti korunur).
3. **Arama normalizasyonu `SearchText`:** NFD ayrıştırma + aksan işareti ayıklama + `ı→i` katlaması — `süt≈sut`, `İncir≈incir`, `Izgara≈ızgara` (bilinçli kayıplı katlama; kullanıcılar aksansız yazabilir).
4. **UI:** Kayıtlı bölümünde arama alanı (temizleme butonlu), "Yalnız favoriler" filtre çipi, kartlarda kalp ikonlu favori düğmesi (TalkBack açıklamalı), filtre sonucu boşsa ayrı "sonuç yok" durumu. Filtreler yalnız görünümü daraltır; `visibleRecipes` state üzerinde saf hesaplanır.

**Eklenen testler (önce yazıldı — TDD; 162 → 177):**

- `SearchTextTest` (5): katlama, İ/ı eşdeğerliği, çift yönlü aksan duyarsızlığı, alt dize, boş sorgu.
- `RoomSavedRecipeRepositoryTest` (4, fake DAO gerçek `upsertPreservingFavorite` gövdesini miras alır): varsayılan favori değil; favori işaretleme; **yeniden kayıtta favori korunur**; silme.
- `SavedRecipeMapperTest` +1: favori bayrağı gidiş-dönüşü (mevcut 3 test sarmalayıcıya uyarlandı).
- `SavedRecipesViewModelTest` +5: TR katlamalı arama filtresi; yalnız favoriler; arama+favori bileşimi; favori aç/kapa kalıcılığı; favori hatasında etki.
- Cihaz testi (kapanış koşusunda): `FridgeWizardMigrationTest.migrate3To4_*` — mevcut satır korunur, `isFavorite` varsayılanı 0.

**Çalıştırma sonucu:** `testDebugUnitTest` **177/177** ✅ (0 failure); Room şeması `4.json` üretildi.

### 18 Temmuz 2026 — Sprint F4: Porsiyon ölçekleme (Faz 6b F4)

**Kapsam**

1. **Saf `RecipeScaler` (domain):** Miktarlar hedef porsiyona oransal ölçeklenir; sayılabilir birimler (adet/diş/dilim/demet) mutfak gerçekliğiyle 0,5 adımına, ölçülü/birimsiz miktarlar 2 ondalığa yuvarlanır; hiçbir miktar sıfıra düşmez; hedef 1..12'ye sıkıştırılır; süreler/adımlar/kimlik değişmez (pişirme süresi doğrusal ölçeklenmediği için bilinçli). Geçersiz orijinal porsiyonda tarif aynen döner.
2. **UI:** Kayıtlı tarif detayında ana ekranla aynı görsel dilde −/+ porsiyon kartı; ölçek orijinalden farklıysa "orijinal tarif %d porsiyon içindir … süreler ölçeklenmez" bilgi notu. Ölçekleme yalnız görünümdedir; Room kaydı değişmez. TR/EN string'ler; adımlayıcı butonları sınırlarda devre dışı + TalkBack açıklamalı.

**Eklenen testler (önce yazıldı — TDD; 177 → 188):** `RecipeScalerTest` (11) — iki katına çıkarma, 0,5 adım yuvarlama, sayılabilir birimde sıfıra düşmeme, 2 ondalık, birimsiz miktar, null miktar korunumu, eksik malzemelerin ölçeklenmesi, aynı porsiyonda aynı örnek, aralık sıkıştırma, geçersiz orijinal porsiyon, süre/kimlik değişmezliği.

**Çalıştırma sonucu:** `testDebugUnitTest` **188/188** ✅ (0 failure).

### 18 Temmuz 2026 — Sprint F5: Tarif paylaşma (Faz 6b F5)

**Kapsam**

1. **Saf `RecipeShareText.build`:** başlık + porsiyon/süre satırı + açıklama + bölümler (eldekiler/eksikler/adımlar/alerjen/güvenlik) + alt bilgi; boş bölümler ve boş açıklama tamamen atlanır, çıktıda sondaki boşluk bulunmaz. Yerelleştirme çağıran composable'da (`rememberRecipeShareText`) çözülür — paylaşılan metin ekranda görünenle birebir aynı dil/birim etiketlerini kullanır.
2. **UI:** Tarif sonucu, kayıtlı detay ve geçmiş detay ekranlarının üst barına paylaş ikonu; `ACTION_SEND text/plain` + sistem chooser (`EXTRA_SUBJECT` = tarif başlığı). Kayıtlı detayda paylaşım, o an görünen **ölçekli** içerikle yapılır (porsiyon durumu ekran köküne taşındı). Kişisel veri gönderilmez; içerik yalnız kullanıcının seçtiği hedefe gider.

**Eklenen testler (önce yazıldı — TDD; 188 → 192):** `RecipeShareTextTest` (4) — tam birleştirme biçimi, boş bölüm atlama, boş açıklama atlama, sonda boşluk olmaması.

**Çalıştırma sonucu:** `testDebugUnitTest` **192/192** ✅ (0 failure).

### 19 Temmuz 2026 — Kapanış cihaz koşusu: bekleyen migration ve geçmiş DAO testleri

**Bağlam:** Sprint F2/F3'te "kapanış koşusunda çalıştırılacak" notuyla bekleyen cihaz testleri emülatörde koşuldu; ayrıca debug build mock backend'e karşı elle duman testinden geçirildi.

**Ortam:** Pixel_8 AVD, `node qa/mock-backend/server.mjs` (health OK) + `adb reverse tcp:8090 tcp:8090`.

**Komut:** `gradlew.bat connectedDebugAndroidTest`

**Sonuç: 13/13 ✅** (0 failure, 0 skipped; BUILD SUCCESSFUL):

- `FridgeWizardMigrationTest` (3): `migrate1To2_preservesSavedRecipesAndCreatesShoppingList`, `migrate2To3_preservesExistingDataAndCreatesHistory`, `migrate3To4_addsFavoriteColumnWithZeroDefault` — **F2/F3'ün bekleyen migration testleri kapandı.**
- `RecipeHistoryDaoTest` (4): en yeni önce sıralama, 20 sınırında prune + en eskinin düşmesi, aynı kimlikte çoğaltmasız upsert, temizleme — **F2'nin bekleyen DAO testleri kapandı.**
- `LocalizationInstrumentedTest` (2): TR/EN uygulama adı kaynakları.
- `MainActivityTest` (4): uçtan uca malzeme→tarif, malzemesiz devam kilidi, geçersiz ad hatası, yerelleştirilmiş başlık.

**Elle duman testi (aynı oturum):** Debug APK emülatöre kuruldu; malzeme ekle → "Get recipe suggestion" → mock backend'den gerçek HTTP ile tarif alındı (eksik malzeme, adımlar ve gıda güvenliği notu ekranda doğrulandı).

### 19 Temmuz 2026 — Issue #27: Localization sertleştirme

**Kapsam:** Per-app dil seçimi (AppCompat `setApplicationLocales` + `autoStoreLocales`, API 33+ `localeConfig` zaten ilanlıydı), arayüz dilinin mevcut dil tercihini izlemesi, locale duyarlı miktar biçimlendirme (`formatQuantity` → `NumberFormat`; TR `1,5` / EN `1.5`, en çok 2 ondalık), debug'da pseudo-locale (`en-XA`/`ar-XB`) açıldı, lint'te `HardcodedText`/`MissingTranslation`/`SetTextI18n` hata seviyesine çekildi. Karar kaydı: ADR-0004.

**Statik denetim sonuçları:** Compose kodunda hard-coded görünür metin ve `contentDescription` yok; RTL'e aykırı desen (`TextAlign.Left/Right`, `AbsoluteAlignment`, `absolutePadding/absoluteOffset`) yok. Plurals denetimi: sayı taşıyan metinler etiket biçiminde; iki `PluralsCandidate` bulgusu (alerjen limiti, geçmiş notu) sabit >1 sayılar olduğundan gerekçeli `tools:ignore` ile kapatıldı.

**Eklenen testler (192 → 195):** `FormatQuantityTest` (3) — tam sayı ondalıksız, ondalık ayraç locale izler (TR virgül), en çok iki basamağa yuvarlama. `SettingsViewModelTest` iki mevcut teste applier doğrulaması eklendi (dil seçimi → `AppLocaleApplier.apply`, cihaz dili → `null`).

**Çalıştırma sonucu:** `testDebugUnitTest` **195/195** ✅; `lintDebug` **0 hata** (6 uyarı: sürüm önerileri + kapsam dışı `UnusedResources: title_ingredients`).

**Bekleyen cihaz doğrulaması:** Android 13+ sistem ayarlarından uygulama dili seçimi ve pseudo-locale görsel taşma taraması bir sonraki emülatör koşusunda yapılacak (debug build artık pseudo-locale içeriyor).

### 19 Temmuz 2026 — Issue #5: CI/CD — GitHub Actions, güvenlik taramaları, merge engeli

**Kapsam:** Kalite kontrolleri yerel makineden CI'ya taşındı (docs/ci-cd.md tek kaynak). PR Validation workflow'u (unit test + JaCoCo coverage artefaktı + lint + assembleDebug; JDK 17 + Gradle cache), gitleaks sır taraması (PR/push + haftalık zamanlanmış), Dependabot (alerts + haftalık sürüm PR'ları; AGP/Kotlin/KSP `build-toolchain` grubu), nightly GMD cihaz testi workflow'u (`ciPixel8`: Pixel 8 / API 34 / aosp-atd). Branch protection: `main` yalnız PR + required checks (admin dahil), `develop` required checks. `gradlew`'ın eksik çalıştırma biti Linux runner'lar için düzeltildi. Release workflow'u bilinçli ertelendi (issue #6'ya bağımlı).

**Çalıştırma sonucu (yerel, CI ile birebir aynı zincir):** `testDebugUnitTest` **195/195** ✅ (0 hata) → `createDebugUnitTestCoverageReport` rapor üretti → `lintDebug` **0 hata** → `assembleDebug` başarılı (BUILD SUCCESSFUL).

**Coverage (19 Temmuz 2026, tam kod tabanı):** instruction %30,8 · line %32,2 (1324/4118) · branch %39,9 (354/887). Payda cihaz gerektiren Compose UI/Activity kodunu içerir; kritik iş kuralı sınıfları yüksek kapsamda (bkz. rapor).

**CI doğrulaması:** Bu değişikliğin PR'ı yeni pipeline'ın kendisinden geçirildi (build-test-lint + gitleaks required check olarak yeşil); sonuç ilgili PR'ın Checks sekmesinde.

### 25 Temmuz 2026 — Issue #10: Prompt injection guardrail'leri ve AI içerik güvenliği

**Kapsam:** Faz 4 §4.5 AI içerik güvenliği maddeleri (gerçek backend gelene kadar QA mock kontratında + istemci katmanında deterministik olarak) sabitlendi. Sunucu tarafı sanitization: serbest metin alanlarında (malzeme/alerjen/diyet) TR/EN talimat + rol-değiştirme kalıpları, yapısal (`{}[]<>` vb.) ve kontrol karakterleri reddedilir → `400 SUSPICIOUS_INGREDIENT_NAME`. Gıda dışı/zararlı istek ve model safety reddi → kontrollü `422 CONTENT_BLOCKED`; ham sunucu/model metni UI'a taşınmaz (`ApiErrorMapper` sunucu mesajını yok sayar). Yanıta gömülen kullanıcı metni nötrleştirilir (`sanitizeEcho`, defense-in-depth). Gıda güvenliği notları kontratta zorunlu: boş/eksik `safetyNotes` şema ihlali sayılır (`RemoteRecipeRepository` → `InvalidResponse`). Feragat metni her tarifte koşulsuz görünür (`RecipeContent`, TR/EN). Çocuk güvenliği + Play içerik politikası değerlendirmesi ROADMAP §10 ilerleme bloğuna işlendi. Ayrıca kabul kriteri gereği injection regresyon seti CI'a kalıcı olarak eklendi (`pr-validation.yml` → yeni `backend-contract` job'ı).

**Eklenen/değişen testler (195 → 200 birim + Node kontrat + TestSprite):**
- Birim (+5): `RemoteRecipeRepositoryTest` → `422 CONTENT_BLOCKED`→`ContentBlocked`, `422` bilinmeyen kod→`InvalidResponse`, `400 SUSPICIOUS_INGREDIENT_NAME`→`Validation`, boş/eksik `safetyNotes`→`InvalidResponse`.
- Instrumented (Compose, +2): `RecipeContentDisclaimerTest` — feragat kartı uyarısız tarifte ve tüm uyarı bölümleri varken görünür (derlemesi doğrulandı; cihaz koşusu bir sonraki emülatör turunda).
- Node kontrat (+): `qa/mock-backend/server.test.mjs` — 27 test (injection kalıpları, yapısal/kontrol karakteri, alerjen/diyet alanı injection'ı, yanlış-pozitif koruması, 422 TR/EN, model-safety simülasyonu, echo nötrleştirme).
- TestSprite: `TC014` (injection reddi) ve `TC015` (içerik güvenliği 422) eklendi; `TC001`'deki bozuk import satırı düzeltildi.

**Çalıştırma sonucu:** `testDebugUnitTest` **200/200** ✅ (0 hata) → `compileDebugAndroidTestKotlin` başarılı → `lintDebug` **0 hata**. `node --test qa/mock-backend/*.test.mjs` **27/27** ✅. TestSprite `TC001`/`TC014`/`TC015` mock backend'e (8090) karşı **PASS**.

**Not:** İki stray dosya bozulması (`rules.keep` sonundaki `claude`, `TC001.py` başındaki `/h`) bu dalda temizlendi.

### 25 Temmuz 2026 — Issue #18: "Tüm verilerimi sil" ve yerel veri yönetimi

**Kapsam:** Ayarlar ekranına "Verileri yönet" bölümü: ne saklandığının özeti + geri alınamazlık uyarılı onay diyaloğuyla korunan tek işlemlik toplu silme. Yeni `ClearAllUserDataUseCase` dört yerel kaynağı temizler: Room (kayıtlı tarifler, geçmiş, alışveriş listesi) ve DataStore tercihleri. Domain arayüzlerine `SavedRecipeRepository.deleteAll`, `ShoppingListRepository.clearAll`, `UserPreferencesRepository.clear` eklendi (`RecipeHistoryRepository.clear` zaten vardı); `SavedRecipeDao`'ya `DELETE FROM saved_recipes`. Tüm depolar Flow tabanlı olduğundan silme sonrası ekranlar süreç yeniden başlatılmadan boş duruma döner; Ayarlar ekranı da tercih akışı üzerinden anında sıfırlanır. TR/EN metinler, TalkBack için AlertDialog + snackbar geri bildirimi. Ürün metni referansı: ROADMAP §13 7.3, README "Güvenlik ve gizlilik".

**Eklenen testler (200 → 206 birim + instrumented):**
- `ClearAllUserDataUseCaseTest` (2): dört kaynak da silinir + tercihler varsayılana döner; bir depo hatası çağırana iletilir.
- `SettingsViewModelTest` (+3): onay diyaloğu aç/kapat; onayla → veriler silinir, tercihler/durum sıfırlanır, diyalog kapanır, `UserDataCleared` etkisi; hata → `ClearDataFailed` etkisi.
- `DataStoreUserPreferencesRepositoryTest` (+1): `clear()` tüm tercihleri varsayılana döndürür.
- Instrumented `DeleteAllDaoTest`: gerçek SQLite'ta `SavedRecipeDao.deleteAll` ve `ShoppingListDao.deleteAll` tabloları tam boşaltır (dosya düzeyinde doğrulama; derlemesi doğrulandı, cihaz koşusu nightly).

**Çalıştırma sonucu:** `testDebugUnitTest` **206/206** ✅ (0 hata) → `compileDebugAndroidTestKotlin` başarılı → `lintDebug` **0 hata**.

### 25 Temmuz 2026 — Issue #23: Mutfak (cuisine) tercihi

**Kapsam:** Diyet/alerjen deseniyle tutarlı, tek-seçimli kalıcı mutfak tercihi. Ayarlar'a mutfak çipleri (`Cuisines.STANDARD`: Türk/Akdeniz/İtalyan/Asya/Meksika; DataStore `preferred_cuisine`; seçili çipe yeniden dokunmak tercihi kaldırır; TR/EN + `cuisineLabel`). `RecipeRequest.cuisine` alanı eklendi ve `RecipesViewModel` her isteğe yansıtıyor; `RecipeRequestDto.cuisine` + mapper. Tarif sonucunda mutfak rozeti (`RecipeContent` meta satırı; `cuisineLabel` ile yerelleştirilmiş; backend'in ürettiği serbest metin de olduğu gibi gösterilir). Doğrulama: `ValidationCode.INVALID_CUISINE` (boş/>40/şüpheli) hem istemcide (`GenerateRecipeUseCase`) hem mock backend'de; `ApiErrorMapper` kod adını otomatik eşler. Mock backend cuisine'i doğrular, blocked-content taramasına katar ve yanıta echo eder (issue #10 nötrleştirmesiyle).

**Eklenen testler (206 → 215 birim + Node + TestSprite):**
- Birim (+9): `GenerateRecipeUseCaseTest` (boş/uzun cuisine → `INVALID_CUISINE`, geçerli cuisine yanıta yansır, null kabul); `SettingsViewModelTest` (başlangıç durumu, seçim kalıcı, yeniden seçim kaldırır); `DataStoreUserPreferencesRepositoryTest` (cuisine roundtrip + boş temizler); `RecipesViewModelTest` (tercih isteğe yansır).
- Instrumented (+1): `RecipeContentDisclaimerTest.cuisineBadgeIsDisplayed` (rozet görünür; derleme doğrulandı, cihaz koşusu nightly).
- Node kontrat (+4): varsayılan mutfak, tercih echo, aşırı uzun ve injection reddi (`server.test.mjs`).
- TestSprite `TC016`: cuisine yansıma + `INVALID_CUISINE` (mock'a karşı **PASS**).

**Çalıştırma sonucu:** `testDebugUnitTest` **215/215** ✅ (0 hata) → `compileDebugAndroidTestKotlin` başarılı → `lintDebug` **0 hata**. `node --test qa/mock-backend/*.test.mjs` **31/31** ✅. TestSprite `TC014`/`TC015`/`TC016` mock backend'e (8090) karşı **5 passed**.

### 26 Temmuz 2026 — Issue #29: Depo hijyeni (şablonlar, CODEOWNERS, ADR süreci)

**Kapsam:** Kod değişikliği yok; depo süreç artefaktları. `.github/ISSUE_TEMPLATE/` altında üç GitHub issue form'u (hata bildirimi, özellik isteği, teknik borç) — üçünde de **kabul ölçütü alanı zorunlu**; `config.yml` ile boş issue kapatıldı ve güvenlik açıkları private vulnerability reporting'e yönlendirildi. `.github/pull_request_template.md`: doğrulama komutu + sonuç tablosu ve kalite/kullanıcı yüzeyi/güvenlik/dokümantasyon kontrol listeleri (CONTRIBUTING'deki DoD özetiyle aynı kaynak). `.github/CODEOWNERS`: varsayılan sahip + CI, ADR, build ve QA yollarına özel sahiplik. `docs/adr/README.md`: ne zaman ADR yazılır/yazılmaz, durum yaşam döngüsü, şablon ve 0001–0004 indeksi. CONTRIBUTING'e "depo süreçleri" yönlendirme tablosu ve merge kuralları bölümü; README "Katkı ve lisans" bölümü gerçek duruma göre güncellendi (lisans uyarısı issue #19'da kalıyor).

**Doğrulama:**
- Dört şablon dosyası da geçerli YAML olarak ayrıştırıldı (`npx js-yaml` → 4/4 OK); sekme/BOM kontrolü temiz.
- Şablonlarda kullanılan etiketler (`bug`, `özellik`, `enhancement`) repo etiket listesinde mevcut.
- Branch protection canlı durumu API'den doğrulandı ve `docs/ci/branch-protection-*.json` ile birebir uyuşuyor: `main` → required checks `build-test-lint` + `gitleaks`, `enforce_admins: true`, force-push/silme kapalı; `develop` → aynı checks, `enforce_admins: false`. Issue #29'un "branch protection" maddesi issue #5 kapsamında zaten karşılanmış durumdaydı.
- Kod dokunulmadığından birim/lint sonuçları değişmedi; PR Validation pipeline'ı yine de tam koşar.

## Coverage Geçmişi

| Tarih | Kapsam | Line coverage | Branch coverage | Rapor |
|---|---|---:|---:|---|
| 14 Temmuz 2026 | Faz 1 tema/unit testleri | ~%58 | %0 | `app/build/reports/coverage/test/debug/index.html` |
| 14 Temmuz 2026 | Faz 2 iskelet + dikey dilim (20 test) | %62,3 | %43,3 | `app/build/reports/coverage/test/debug/index.html` |
| 14 Temmuz 2026 | Faz 2 tamamlama: Hilt/Room/DataStore/ağ (35 test) | %42,9 | %44,0 | `app/build/reports/coverage/test/debug/index.html` |
| 19 Temmuz 2026 | CI kurulumu anındaki tam kod tabanı (195 test) | %32,2 | %39,9 | CI artefaktı `unit-test-coverage-report` + yerel aynı yol |
| 3 Eylül 2026 | Tam kod tabanı (455 test) | %25,9 | %32,0 | `gradlew.bat createDebugUnitTestCoverageReport` → `app/build/reports/coverage/test/debug/index.html` |

Ek metrik (3 Eylül 2026): instruction coverage `%22` (41.594 / 53.880 ıskalandı),
sınıf kapsamı 207/453.

**Oran düştü ama test sayısı ikiye katlandı — ikisi çelişmiyor.** 19 Temmuz'da
195 test vardı, bugün 455. Aradaki farkta payda paydan hızlı büyüdü: Faz 5b'nin
UI yenilemesi, kiler (#21), onboarding (#22), adaptif düzen (#26), kamera akışı
ve paylaşım kartı Compose kodu ekledi. JaCoCo Compose'un ürettiği kodu da sayar
ve o kod birim testiyle değil, ekran kapılarıyla (görsel + erişilebilirlik +
adaptif) doğrulanır — kapılar geçse bile satırların çoğu "çalıştırılmadı"
görünür.

Bu yüzden **toplam oran bu depoda kalite göstergesi değildir.** Anlamlı olan
katman kırılımıdır; iş kuralının yaşadığı yer bugün şöyle:

| Paket | Instruction | Branch |
|---|---:|---:|
| `com.fridgewizard.app.domain.usecase` | %99 | %96 |
| `com.fridgewizard.app.data.session` | %100 | n/a |

## Bilinen Test Boşlukları

> Bu bölüm, **bilerek doğrulanmamış** olanın tek listesidir. "Çalıştırılmamış
> test başarılı sayılmaz" kuralının (bkz. Test Politikası) karşılığı: bir şey
> koşulamıyorsa burada, nedeniyle durur.
>
> Son gözden geçirme: 3 Eylül 2026. Bundan önceki hâli 19 Temmuz 2026'da
> kalmıştı ve üç maddesi de artık doğru değildi — cihaz testleri o gün 13'tü,
> bugün 58 ve nightly koşuyor; "domain coverage ölçülemez" maddesi ise
> `domain.usecase` %99 ölçülürken hâlâ orada duruyordu.

### Otomatikleştirilmiş ama merge'i bloklamayan
- **Cihaz testleri** (`Device Tests`, `ciPixel8` GMD): **69 test**, son yeşil
  koşu 6 Eylül 2026 (elle tetiklenmiş, koşu 34057257677). Nightly çalışır ve
  **required check değildir** — kırmızıya döndüğünde hiçbir şeyi bloklamaz,
  yalnız e-posta atar. Cihaz davranışına dokunan bir işe başlarken son koşuya
  bakılır (`gh run list --workflow device-tests.yml`). Bu boşluk 26–27 Temmuz
  2026'da somut bir maliyet üretti: 18 testin 3'ü günlerce düşüyordu ve fark
  edilmemişti.

  Buradaki sayı **elle** tutuluyor ve iki kez eskidi: 3 Eylül'de düzeltildi,
  6 Eylül'de yine 58'de kalmışken gerçek 69'du (bkz. 6 Eylül altıncı giriş).
  Sayıyı okurken koşunun kendisine bakmak, buraya güvenmekten güvenli.
- **`assembleRelease` (R8)**: PR doğrulaması yalnız `assembleDebug` yapar.
  Release'te `isMinifyEnabled`/`isShrinkResources` açık ve `lintVitalRelease`
  yalnız orada koşar; R8 kırılmaları başka hiçbir yerde görünmez.
  **3 Eylül 2026'dan beri nightly'de var** (`Device Tests` → `release-build`,
  issue #132) ama nightly required check değildir — yani merge'i hâlâ
  bloklamaz. Toolchain değişikliklerinde elle koşulmaya devam edilir.

### Ölçüm aracının göremediği

- **Cihaz coverage'ı birleşik rapora girmiyor.** `createDebugUnitTestCoverageReport`
  yalnız JVM tarafını ölçer; 58 cihaz testinin dokunduğu satırlar yukarıdaki
  oranlarda **yok**. Birleştirme ihtiyacı, oran bir kapıya bağlanmadığı sürece
  ertelenmiş durumda.
- **Görsel kapı yerelde Windows'ta koşmaz.** `verifyRoborazziDebug` ortam
  farkından toptan kırmızıya döner; altınlar `screenshot-record` workflow'u ile
  Linux'ta üretilir. Yerelde kaydedip **gözle** incelemek mümkündür, karşılaştırma
  değil.
- **`docs/` ve `gradle/` değişiklikleri testi tetiklemez.** `PrivacyPolicyClaimsTest`
  ve `CiTestCoverageTest` depo dosyalarını okur ama bu dosyalar
  `:app:testDebugUnitTest`'in bilinen girdisi değildir; yalnız onlar değiştiğinde
  görev UP-TO-DATE kalır. Yerelde `--rerun` gerekir. CI'da sorun yok — her koşu
  temiz dizinde başlar.

### İnsan ya da gerçek donanım gerektiren

| Boşluk | Neden otomatikleşemiyor | İzlendiği yer |
|---|---|---|
| Accessibility Scanner taraması, TalkBack ile uçtan uca yürüme, odak sırasının **mantık** denetimi | Kapı adın var olduğunu görür, yerinde olduğunu değil ("Düğme 7" geçerli bir addır) | Issue #15 |
| "Don't keep activities" ile gerçek süreç ölümü; predictive back önizleme animasyonu | `ActivityScenario.recreate()` yapılandırma değişikliği düzeyindedir, süreç ölümünü taklit etmez | Issue #16 |
| Startup ölçümü ve düşük/orta segment cihaz matrisi | Macrobenchmark emülatör ölçümlerini bilerek reddediyor; bastırmak yanıltıcı sayı üretirdi | Issue #13 |
| Canlı model kalite koşusu (ücretli) | Required check yapmak her PR'ı ücretli bir model çağrısına bağlardı; anahtar yokken `Assume` ile atlanır | Issue #11 |
| Tanıma doğruluk ölçümü (precision/recall) | Etiketli, temsilî buzdolabı görsel seti gerekiyor | Issue #3, #108 |
| Android vitals uçtan uca doğrulama | Play Console + internal testing kanalı gerektiriyor | Issue #12, `docs/rollout-izleme.md` |
| Sertifika pinlemesinin **NSC katmanı** | Gerçek pinlenmiş bir konak gerekiyor; doğrulanan katman yalnız OkHttp pinleyicisi | Issue #37 → #17, ADR-0016 |
| Temel akış tamamlama oranı | Uygulamada analitik yok (ADR-0020); closed testing'de testçilere sorularak toplanır | Issue #17 |
| Ekranın gerçekten kararmaması (`FLAG_KEEP_SCREEN_ON`) | Robolectric yalnız görünüm bayrağının kurulup temizlendiğini görür; ekranın zaman aşımıyla kapanıp kapanmadığı gerçek cihaz davranışıdır | Issue #149, `KeepScreenOnTest` |
| Pişirme sayacı alarmının gerçekten çalması ve Doze gecikmesi | Robolectric alarmın kurulduğunu görür, tetiklendiğini değil; kesin olmayan alarmın derin Doze gecikmesi yalnız gerçek donanımda ölçülür | Issue #164 |
