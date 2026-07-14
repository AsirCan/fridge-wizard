# Buzdolabı Sihirbazı — Test Günlüğü

> Bu belge; her kod, kütüphane entegrasyonu ve özellik değişikliğiyle birlikte güncellenir.  
> Son güncelleme: 14 Temmuz 2026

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
| Android Gradle Plugin | 9.2.1 — kurulu Android Studio ile uyumlu |
| Gradle Wrapper | 9.4.1 |
| JDK runtime / bytecode hedefi | Temurin 17.0.19 / Java 17 |
| Kotlin / Compose Compiler | 2.3.10 |
| Compose BOM | 2026.06.01 |
| Compile / target / minimum SDK | 37 / 37 / 24 |
| Activity Compose | 1.13.0 |
| Lifecycle | 2.11.0 |
| AndroidX Core | 1.19.0 |

## Son Durum

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| Unit test | Başarılı | 35/35 geçti: Theme 3, MeasurementUnit 3, GenerateRecipeUseCase 9, RecipesViewModel 5, SavedRecipeMapper 3, DataStoreUserPreferences 4, RemoteRecipeRepository 8. |
| Instrumented localization test | Derlendi / çalıştırılmadı | 2 test başarıyla test APK'sına derlendi; bağlı cihaz/emülatör yok. |
| Compose UI test | Derlendi / çalıştırılmadı | 1 test güncel Compose Test v2 API'siyle derlendi; bağlı cihaz/emülatör yok. |
| Debug build | Başarılı | `assembleDebug` tamamlandı (Faz 2 iskeleti dahil). |
| Android test APK | Başarılı | `assembleDebugAndroidTest` tamamlandı. |
| Android Lint | Başarılı | `lintDebug`: 0 hata, 2 bilinçli araç sürümü uyarısı (AGP/Kotlin sürümleri Android Studio uyumluluğu için sabit). |
| Coverage | Başarılı | Unit-test raporu: instruction %45,7, line %42,9, branch %44,0 (payda Hilt/Room/DI üretilen ve cihaz gerektiren kodla büyüdü). |
| TestSprite bulut testi (backend kontratı) | Başarılı | 10/10 — ayrıntı aşağıda ve `testsprite_tests/testsprite-mcp-test-report.md`. |
| TestSprite bulut testi (backend kontratı) | Başarılı | 10/10 test geçti — Faz 4 API kontratını temsil eden QA mock backend üzerinde (auth, doğrulama, rate limit, payload limitleri, lokalizasyon). Rapor: `testsprite_tests/testsprite-mcp-test-report.md`. |

## Değişiklik ve Test Kayıtları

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

## Coverage Geçmişi

| Tarih | Kapsam | Line coverage | Branch coverage | Rapor |
|---|---|---:|---:|---|
| 14 Temmuz 2026 | Faz 1 tema/unit testleri | ~%58 | %0 | `app/build/reports/coverage/test/debug/index.html` |
| 14 Temmuz 2026 | Faz 2 iskelet + dikey dilim (20 test) | %62,3 | %43,3 | `app/build/reports/coverage/test/debug/index.html` |
| 14 Temmuz 2026 | Faz 2 tamamlama: Hilt/Room/DataStore/ağ (35 test) | %42,9 | %44,0 | `app/build/reports/coverage/test/debug/index.html` |

Ek metrik: instruction coverage `%49`. Mevcut toplam oran, henüz cihazda çalıştırılamayan Activity/Compose UI yollarını da paydada içerir.

## Bilinen Test Boşlukları

- Instrumented ve Compose UI testleri çalışan bir emülatör/fiziksel cihaz gerektirir.
- Projede henüz iş kuralı bulunmadığından domain coverage ölçümü uygulanabilir değildir.
- Instrumented testler çalıştırıldığında cihaz coverage verisi ayrıca kaydedilecek ve birleşik raporlama ihtiyacı yeniden değerlendirilecektir.
