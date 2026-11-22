# Buzdolabı Sihirbazı — Test Günlüğü

> Bu belge; her kod, kütüphane entegrasyonu ve özellik değişikliğiyle birlikte güncellenir.  
> Son güncelleme: 19 Kasım 2026

## Test Politikası

- İş kuralları ve dönüşümler için unit test yazılır.
- Compose ekranları ve kullanıcı etkileşimleri için UI/instrumented test yazılır.
- Kaynak, izin ve Android framework davranışları cihaz/emülatör üzerinde doğrulanır.
- Her değişiklikte önce en dar ilgili testler, ardından build ve uygun genişlikte regresyon kontrolleri çalıştırılır.
- Çalıştırılamayan testler nedeni ile birlikte açıkça kaydedilir; çalıştırılmamış test başarılı kabul edilmez.
- Coverage sonucu mevcutsa oran ve rapor yolu yazılır; henüz ölçülmüyorsa `Ölçülmedi` olarak belirtilir.

**Giriş şablonu**

- `### <tarih> — #<issue> <konu> (dal <dal>)`
- `- **Değişti:** …`
- `- **Koşuldu:** <komut> → <sonuç: X test, Y hata, Z atlanan>`
- `- **Koşulmadı:** <ne> — <neden>`
- `- **Not:** (isteğe bağlı)`
- Çok maddeli bir issue için tek giriş yazılır; madde başına ayrı giriş açılmaz.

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

> Son 15 giriş burada; daha eskileri ay ay [`docs/test-log-arsiv/`](docs/test-log-arsiv/) altında. Giriş eklenince en alttaki giriş ilgili ay dosyasının en üstüne taşınır.

### 22 Kasım 2026 (üçüncü giriş) — Süreç: token tasarrufu (dal chore/token-tasarrufu-surec)

- **Değişti:** TEST_LOG 509 KB'tan ~59 KB'a indi; 143 eski giriş `docs/test-log-arsiv/2026-MM.md` dosyalarına içerik değiştirilmeden taşındı. Başlık sayısı (158) ve gövdeler birebir doğrulandı. Kısa giriş şablonu eklendi. `CLAUDE.md` 9,4 KB'tan 3,7 KB'a indi: kurallar korundu, olaylar `docs/surec-dersleri.md`'ye, Dependabot prosedürü `docs/ci-cd.md`'ye taşındı. Yeni kural: issue bitene kadar tek dal. `scripts/ci-ozet.sh` eklendi; `device-tests.yml` test sayısını `DEVICE_TEST_TOTALS` satırıyla loga ve job summary'ye yazıyor.
- **Koşuldu:** `gradlew.bat :app:testDebugUnitTest --tests "*architecture*"` (worktree) → 59 test, 0 hata, 0 atlanan (`ToolchainVersionConsistencyTest` dahil; sürüm tablosu bozulmadı). `scripts/ci-ozet.sh 255` → PR kontrolleri ve dalın son Device Tests koşusu 11 sn'de, model kullanılmadan listelendi. Device Tests (run 45015533960) → `gmd-android-test` ve `release-build` success; yeni özet adımı `DEVICE_TEST_TOTALS files=1 tests=79 failures=0 errors=0 skipped=0` yazdı ve `scripts/ci-ozet.sh` bu satırı okudu. PR #256 CI: `build-test-lint`, `backend-contract`, `gitleaks` pass; atlanan iş yok.
- **Koşulmadı:** Tam `testDebugUnitTest` — yalnız belge, betik ve workflow değişti; ürün kodu değişmedi.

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
