/# Buzdolabı Sihirbazı (Fridge Wizard) — Proje Yol Haritası

> Belge durumu: Onaylandı — Uygulama süreci başlatıldı  
> Son güncelleme: 14 Temmuz 2026  
> Platform: Android  
> Ana teknoloji: Kotlin, Jetpack Compose, Material 3, MVVM/MVI, Clean Architecture, Kotlin DSL

## 1. Proje Vizyonu

Buzdolabı Sihirbazı; kullanıcının buzdolabını kamera ile taramasını, görüntüdeki malzemeleri yapay zekâ yardımıyla belirlemesini, bu malzemelerden kişiselleştirilmiş ve hızlı tarifler üretmesini, eksik malzemeleri alışveriş listesine eklemesini ve desteklenen yerel marketlerde fiyat karşılaştırması yapmasını sağlayan bir Android uygulamasıdır.

Temel kullanıcı akışı:

1. Kullanıcı kamera veya galeriden bir buzdolabı görseli sağlar.
2. Uygulama görseli işler ve olası malzemeleri güven skorlarıyla çıkarır.
3. Kullanıcı sonuçları gözden geçirir; yanlış sonuçları düzeltir, eksikleri ekler.
4. AI tarif motoru; malzemeler, tercihler ve kısıtlarla tarif önerir.
5. Kullanıcı tarifi kaydeder veya eksik malzemeleri alışveriş listesine ekler.
6. Veri sağlayıcı mevcutsa market fiyatları; birim fiyat, güncellik ve mağaza bilgisiyle karşılaştırılır.

## 2. Başarı Tanımı ve MVP Kapsamı

### 2.1 MVP hedefleri

- Türkçe ve İngilizce çalışan, erişilebilir ve kararlı bir Android uygulaması.
- Kamera/galeri üzerinden görüntü alma ve kullanıcı onaylı malzeme listesi oluşturma.
- AI destekli, yapılandırılmış ve doğrulanabilir tarif üretimi.
- Tarif detayında malzemeler, adımlar, süre, porsiyon ve eksik malzemelerin gösterimi.
- Yerel ve çevrimdışı kullanılabilen alışveriş listesi.
- En az bir yasal ve sürdürülebilir fiyat veri kaynağı bulunursa fiyat karşılaştırma pilotu.
- Google Play iç test, kapalı test ve üretim dağıtımına hazır AAB paketi.

### 2.2 İlk sürüm dışında tutulabilecek konular

Aşağıdaki işler MVP başarısı için zorunlu değildir ve ayrı ürün kararıyla sonraki sürümlere bırakılabilir:

- iOS ve web istemcileri.
- Sosyal ağ, takip sistemi ve kullanıcılar arası tarif paylaşımı.
- Otomatik market siparişi veya ödeme alma.
- Çok geniş ülke/market kapsamı.
- Tıbbi beslenme tavsiyesi ya da kalori doğruluğu garantisi.
- Görüntüden yüzde yüz doğru miktar, gramaj veya son kullanma tarihi tespiti.

## 3. Mevcut Proje Durumu

14 Temmuz 2026 itibarıyla proje:

- Tek `:app` modülünden oluşan temel Android iskeletidir.
- `applicationId` ve `namespace` değeri `com.fridgewizard.app` olarak tanımlıdır.
- Başlangıçta `minSdk` 24, `targetSdk` 36 ve `compileSdk` 36.1 olarak ayarlanmıştır; Faz 1 uyumluluk kontrolünde `targetSdk` ve `compileSdk` 37'ye yükseltilmiştir.
- Gradle yapılandırması Kotlin DSL ve Version Catalog kullanmaktadır.
- Kotlin, Jetpack Compose, Material 3 Compose, DI, navigasyon, ağ, veri tabanı ve AI bağımlılıkları henüz kurulmamıştır.
- Sürüm kodu `1`, sürüm adı `1.0` durumundadır; yayın politikası Faz 7'de kesinleştirilecektir.

Bu yol haritası, mevcut iskeletin kontrollü biçimde üretim kalitesinde bir uygulamaya dönüştürülmesini planlar.

## 4. Teknik ve Ürün İlkeleri

1. **UI/UX onay kapısı:** Ekranlar, kullanıcı akışları veya görsel dil proje sahibinin açık onayı olmadan varsayılarak tamamlanmayacaktır.
2. **Kullanıcı doğrulaması:** AI tarafından bulunan malzemeler doğrudan kesin kabul edilmeyecek; kullanıcıya düzenlenebilir bir doğrulama adımı sunulacaktır.
3. **Gizlilik odaklı tasarım:** Kamera görüntüsü yalnızca gerekli amaçla ve açık bilgilendirmeyle işlenecek; saklama ve silme politikası görünür olacaktır.
4. **İstemcide gizli anahtar yok:** Gemini ve fiyat sağlayıcılarına ait üretim anahtarları APK/AAB içine gömülmeyecektir. Üretimde güvenli bir sunucu vekili kullanılacaktır.
5. **Yapılandırılmış AI çıktısı:** Serbest metin yerine şeması tanımlı ve uygulama tarafında doğrulanan JSON yanıtları kullanılacaktır.
6. **Çevrimdışı dayanıklılık:** Kaydedilmiş tarifler, malzeme listesi ve alışveriş listesi mümkün olduğunca çevrimdışı çalışacaktır.
7. **Ölçülebilir kalite:** Her faz; test, kabul ölçütü ve çıkış/onay kapısıyla tamamlanacaktır.
8. **Yasal veri kullanımı:** Market verileri yalnızca resmi API, lisanslı veri akışı, ortaklık/affiliate akışı veya yazılı olarak izin verilen yöntemlerle alınacaktır. İzinsiz scraping yol haritasının varsayılanı değildir.
9. **Aşamalı teslimat:** Büyük toplu teslimler yerine küçük, incelenebilir ve geri alınabilir değişiklikler yapılacaktır.
10. **Erişilebilirlik:** Renk kontrastı, dokunma hedefleri, ekran okuyucu etiketleri ve dinamik yazı boyutu sonradan eklenen değil, temel gereksinimler olacaktır.

## 5. Hedef Teknik Mimari

Sunum katmanında MVVM tabanlı MVI/Unidirectional Data Flow kullanılacaktır:

- `UiState`: Ekranın tek ve değişmez durum modeli.
- `UiAction` / `Intent`: Kullanıcı veya sistem olayları.
- `UiEffect`: Navigasyon, snackbar ve izin isteme gibi tek seferlik etkiler.
- `ViewModel`: Action işleme, use-case çağırma ve `StateFlow` ile durum üretme.
- Compose ekranları: Durum gösterir, olay iletir; iş kuralı içermez.

Clean Architecture bağımlılık yönü:

```mermaid
flowchart TD
    UI[Compose UI] --> VM[ViewModel ve MVI]
    VM --> UC[Domain Use Cases]
    UC --> RI[Repository Arayüzleri]
    DR[Repository Uygulamaları] --> RI
    DR --> LOCAL[Room ve DataStore]
    DR --> REMOTE[Güvenli Backend API]
    REMOTE --> AI[Gemini ve ML Servisleri]
    REMOTE --> MARKET[Yetkili Market Veri Kaynakları]
```

Planlanan modül yapısı, Faz 2'de build süresi ve ekip ölçeği gözetilerek kesinleştirilecektir:

```text
:app
:core:common
:core:model
:core:designsystem
:core:ui
:core:network
:core:database
:core:testing
:domain
:data
:feature:scan
:feature:ingredients
:feature:recipes
:feature:shopping
:feature:prices
:feature:settings
```

Başlangıçta gereksiz modül maliyeti oluşursa aynı sınırlar tek modül içindeki paketlerle kurulabilir; ayrıştırma noktaları korunur ve ölçüm sonucu modülerleştirme yapılır. Bu karar bir Architecture Decision Record (ADR) ile kaydedilir.

## 6. Genel Zaman ve Bağımlılık Planı

Tahminler, birincil Android geliştirme akışını ve düzenli ürün onaylarını varsayan göreli planlamadır. Market anlaşmaları, backend operasyonu, mağaza incelemesi ve tasarım onaylarında geçen dış bekleme süreleri tahminlere dahil değildir.

| Faz | Başlık | Tahmini süre | Temel bağımlılık | Ana kilometre taşı |
|---|---|---:|---|---|
| 1 | Altyapı ve Çok Dillilik | 1–2 hafta | Yol haritası onayı | TR/EN çalışan Compose temeli |
| 2 | Mimari Yapı ve Klasörleme | 1–2 hafta | Faz 1 | Test edilebilir mimari iskelet |
| 3 | Kamera ve Malzeme Tanıma | 2–4 hafta | Faz 2, AI yaklaşımı kararı | Kullanıcı onaylı malzeme listesi |
| 4 | AI Tarif Motoru ve API | 2–3 hafta | Faz 2–3, güvenli backend | Doğrulanan tarif üretimi |
| 5 | UI ve Navigasyon | 3–5 hafta | Adım adım UI/UX onayları | Uçtan uca kullanılabilir MVP akışı |
| 6 | Fiyat Karşılaştırma ve Liste | 2–4 hafta | Veri sağlayıcı kararı | Alışveriş listesi ve fiyat pilotu |
| 7 | Test, Optimizasyon ve Yayın | 2–3 hafta | Tüm MVP özellikleri | Google Play üretim adayı |

**Toplam öngörü:** Yaklaşık 13–23 geliştirme haftası. Faz 3, Faz 5 ve Faz 6'daki dış kararlar toplam süreyi en çok etkileyen alanlardır.

## 7. Faz 1 — Altyapı ve Çok Dillilik

### Amaç

Projeyi yüzde yüz Kotlin ve Jetpack Compose tabanına taşımak; tekrarlanabilir build, temel kalite kontrolleri ve Türkçe/İngilizce kaynak altyapısını kurmak.

### İş paketleri

#### 1.1 Gradle ve Kotlin temeli

- Mevcut AGP, Gradle, JDK ve Kotlin uyumluluğu doğrulanır; desteklenen sürümler Version Catalog'da sabitlenir.
- Kotlin Android desteği, Compose compiler yaklaşımı ve JVM toolchain yapılandırılır.
- Jetpack Compose BOM, Material 3, Activity Compose, Lifecycle ve gerekli temel bağımlılıklar eklenir.
- Debug ve release davranışları ayrıştırılır.
- Release minification/resource shrinking yaklaşımı Faz 7'de etkinleştirilmek üzere hazırlanır.
- Build uyarıları, bağımlılık güncelleme politikası ve tekrarlanabilir build ilkeleri belgelenir.

#### 1.2 Uygulama kimliği ve ortamlar

- Uygulamanın görünen Türkçe/İngilizce adı kesinleştirilir.
- `applicationId`, namespace, sürümleme ve minimum Android sürümü ürün/yayın hedefleriyle doğrulanır.
- `debug` ve `release` için ortam yapılandırma modeli oluşturulur.
- Yerel sırlar `local.properties` veya güvenli secret mekanizmasında tutulur; Git'e eklenmez.
- Üretim servis anahtarlarının mobil uygulamada bulunmayacağı kuralı uygulanır.

#### 1.3 Localization (TR/EN)

- Varsayılan kaynaklar için `res/values/strings.xml`, Türkçe için `res/values-tr/strings.xml` oluşturulur.
- Varsayılan dil/fallback politikası belirlenir. Öneri: Tam kapsama garantisi için varsayılan kaynaklar İngilizce, `values-tr` Türkçe.
- Metinler ekran bazlı adlandırma standardıyla tutulur; Compose içinde sabit kullanıcı metni yazılmaz.
- Çoğul ifadeler `plurals`, değişken metinler biçimlendirme argümanlarıyla tanımlanır.
- Android 13+ uygulama dili seçimi ve desteklenen eski sürümler için uyum yaklaşımı planlanır.
- `localeConfig` ile desteklenen diller ilan edilir.
- Tarih, saat, sayı, ölçü birimi ve para birimi cihaz locale'ine göre biçimlendirilir.
- Pseudo-localization ile taşma ve çevrilmemiş kaynak kontrolleri debug sürecine eklenir.
- Yeni dil eklemeyi engellemeyecek kaynak ve içerik modeli kurulur.

#### 1.4 Kalite başlangıç çizgisi

- Android Lint ve temel Kotlin statik analiz yaklaşımı belirlenir.
- Unit test ve instrumented test kaynakları doğrulanır.
- CI için en az `assembleDebug`, unit test ve lint adımları planlanır/kurulur.
- README'ye yerel kurulum, gerekli JDK ve build komutları eklenmesi planlanır.

### Teslimatlar

- Kotlin ve Compose ile açılan minimum uygulama kabuğu.
- Material 3 tema başlangıcı; nihai renk/typography kararı olmadan nötr temel.
- Eksiksiz TR/EN kaynak iskeleti ve uygulama dili altyapısı.
- Merkezi dependency/version yönetimi.
- Temel CI ve kalite komutları.

### Kabul ölçütleri

- Uygulama desteklenen minimum ve güncel Android sürümlerinde açılır.
- Dil değişiminde görünen tüm örnek metinler uygulamayı yeniden kurmadan doğru kaynaklardan gelir.
- Kodda kullanıcıya görünen hard-coded metin bulunmaz.
- Debug build, unit test ve lint başarılıdır.
- Hiçbir gizli anahtar repository veya APK içinde değildir.

### Faz çıkış kapısı

Proje sahibi; uygulama adlarını, desteklenen dilleri, minimum sürüm kararını ve teknik temel çıktısını onaylar.

## 8. Faz 2 — Mimari Yapı ve Klasörleme

### Amaç

Özelliklerin birbirinden ayrıldığı, test edilebilir, bakım yapılabilir ve büyümeye açık Clean Architecture + MVVM/MVI iskeletini kurmak.

### İş paketleri

#### 2.1 Mimari kararlar

- Katman ve modül sınırları ADR olarak belgelenir.
- Domain katmanı Android framework bağımlılıklarından arındırılır.
- Repository arayüzleri domain tarafında, uygulamaları data tarafında konumlanır.
- DTO, entity, domain model ve UI model dönüşümleri açıkça ayrılır.
- Ortak hata modeli (`AppError` benzeri), sonuç tipi ve kullanıcıya gösterilecek hata eşlemesi tanımlanır.

#### 2.2 MVI sözleşmesi

- `UiState`, `UiAction` ve `UiEffect` standardı oluşturulur.
- ViewModel'lerde Kotlin Coroutines ve `StateFlow` kullanılır.
- Lifecycle-aware state toplama ve tek seferlik olay politikası belirlenir.
- Loading, empty, content, partial ve error durumları ortak prensiplere bağlanır.

#### 2.3 Dependency Injection

- Android ekosistemiyle uyumlu DI çözümü kurulur. Varsayılan öneri: Hilt ve KSP.
- Network, database, repository, use-case ve dispatcher bağımlılıkları modüllere ayrılır.
- Testlerde değiştirilebilir fake/stub uygulamalar için bağlama noktaları bırakılır.
- `Application` ve navigation scope'ları gereksiz singleton kullanımından kaçınacak şekilde tasarlanır.

#### 2.4 Veri altyapısı

- Room: Malzemeler, kaydedilmiş tarifler, alışveriş listesi ve fiyat önbelleği için temel veri tabanı.
- DataStore: Dil, onboarding, kullanıcı tercihleri ve küçük ayarlar.
- Ağ katmanı: OkHttp + Retrofit veya eşdeğer Kotlin uyumlu çözüm; JSON için Kotlin serialization önceliği.
- Timeout, retry, exponential backoff, bağlantı durumu ve hata ayrıştırma politikası.
- API sürümleme ve geriye uyumluluk kuralları.

#### 2.5 Ortak bileşenler

- Dispatcher provider, clock ve ID üreticisi gibi test edilebilir soyutlamalar.
- Loglama politikasında kişisel veri ve görsel içeriğin loglanmasının engellenmesi.
- Design system ile feature UI arasındaki sınırlar.
- Test fixture/fake üretimi için `core:testing` yaklaşımı.

### Önerilen paket sorumlulukları

```text
presentation/  -> Compose, ViewModel, UiState, UiAction, UiEffect
domain/        -> Model, repository contract, use-case, saf iş kuralları
data/          -> Repository implementation, mapper, local/remote source
core/          -> Ağ, veri tabanı, tasarım sistemi, ortak yardımcılar
```

### Teslimatlar

- Derlenebilir mimari iskelet ve DI grafiği.
- Örnek bir dikey dilim: fake repository → use-case → ViewModel → örnek Compose state.
- Room/DataStore/network temel sözleşmeleri.
- Mimari ve kodlama standartlarını açıklayan ADR/dokümantasyon.

### Kabul ölçütleri

- Domain use-case'leri Android bağımlılığı olmadan unit test edilebilir.
- UI, doğrudan remote/local data source'a erişmez.
- Repository uygulamaları testlerde fake ile değiştirilebilir.
- Bağımlılık yönleri Clean Architecture kuralına uyar.
- Örnek loading/content/error akışı testlerle doğrulanır.

### Faz 2 ilerleme durumu (14 Temmuz 2026)

- [x] Tek modül + Clean Architecture paket sınırları kuruldu; ADR-0001 yazıldı (`docs/adr/0001-faz2-mimari-iskelet.md`).
- [x] MVI sözleşmesi: `UiState`/`UiAction`/`UiEffect` + `MviViewModel` (StateFlow, buffered effect channel).
- [x] Ortak hata modeli: `AppError` + `ValidationCode` (TestSprite ile doğrulanan API kontratı kodlarıyla birebir) ve `AppResult`.
- [x] Dikey dilim: `FakeRecipeRepository` → `GenerateRecipeUseCase` → `RecipesViewModel` → Compose demo ekranı (loading/content/error); 20/20 unit test geçti (bkz. TEST_LOG).
- [x] Kabul ölçütü doğrulandı: domain use-case Android bağımlılığı olmadan test ediliyor; UI data source'a erişmiyor; repository fake ile değiştirilebiliyor; loading/content/error akışı testli.
- [x] `MeasurementUnit` TR/EN birim normalizasyonu (TestSprite koşusu №1 QA bulgusu çözümü, regresyon testli).
- [x] DI: Hilt 2.60.1 + KSP 2.3.10 kuruldu (proje sahibi onayı alındı, 14 Temmuz 2026 — ADR-0002).
- [x] Room 2.8.4: `saved_recipes` + `SavedRecipeRepository`; şemalar sürüm kontrolünde (`app/schemas/`).
- [x] DataStore 1.2.1: `UserPreferencesRepository` (tarif dili tercihi).
- [x] Ağ katmanı: Retrofit 3 + OkHttp 5 + kotlinx-serialization; `RemoteRecipeRepository` HTTP→AppError eşlemesi MockWebServer testli. Varsayılan bağlama Fake; Faz 4'te Remote'a geçiş tek satır.
- [x] Toplam 35/35 unit test, lint 0 hata (bkz. TEST_LOG).

Faz 2'nin planlanan tüm iş paketleri tamamlandı; faz çıkış kapısı teknik inceleme onayına hazır.

### Faz çıkış kapısı

Modülleme seviyesi, DI seçimi, ağ/veri tabanı araçları ve MVI sözleşmesi teknik incelemede onaylanır.

## 9. Faz 3 — Kamera, Görüntü İşleme ve Malzeme Tanıma

### Amaç

Kullanıcıdan güvenli biçimde görsel almak, görüntüyü işlemeye hazırlamak, malzeme adaylarını üretmek ve kullanıcı onayından geçen güvenilir bir liste oluşturmak.

### İş paketleri

#### 3.1 Kamera ve medya girişi

- CameraX ile preview, image capture, lifecycle ve cihaz rotasyonu yönetimi.
- Runtime kamera izni; reddetme, kalıcı reddetme ve ayarlara yönlendirme durumları.
- Galeriden görsel seçme alternatifi ve Android Photo Picker kullanımı.
- Kamera bulunmayan/emülatör/düşük bellekli cihaz senaryoları.
- Çekim kalitesi rehberi: ışık, bulanıklık, kapalı paketler ve birden fazla açı önerileri.

#### 3.2 Görüntü ön işleme

- EXIF rotasyonu düzeltme.
- Sunucu limitlerine uygun yeniden boyutlandırma ve kontrollü sıkıştırma.
- Bellek tüketimini sınırlayan bitmap işleme.
- Gerekirse bulanıklık/karanlık görüntü kalite kontrolü.
- Geçici dosya yaşam döngüsü ve işlem sonrası güvenli silme.

#### 3.3 Tanıma stratejisi

Hibrit yaklaşım planlanır:

- **ML Kit (cihaz üzerinde):** Barkod, metin/OCR veya genel etiketleme gibi hızlı ön analizler. Genel image labeling tek başına ayrıntılı gıda tanıma için yeterli kabul edilmez.
- **Gemini multimodal API (sunucu üzerinden):** Görsel bağlamdan malzeme adı, olası kategori, tahmini adet/miktar ve güven skoru üretimi.
- **Kural tabanlı normalizasyon:** Eş anlamlılar, tekil/çoğul, dil karşılıkları ve standart malzeme kimlikleri.
- **Kullanıcı doğrulaması:** Düşük güvenli sonuçların işaretlenmesi; ekleme, silme ve düzeltme.

#### 3.4 Tanıma veri sözleşmesi

Her aday için en az:

- Standart malzeme kimliği.
- Yerelleştirilmiş görünen ad.
- AI tarafından dönen ham ad.
- Kategori.
- Güven skoru.
- Varsa tahmini miktar ve birim.
- Kaynak: görsel, barkod, OCR veya kullanıcı.
- Kullanıcı tarafından doğrulanma durumu.

#### 3.5 Gizlilik ve güvenlik

- Kamera öncesi anlaşılır amaç açıklaması.
- Görsellerin nereye gönderildiği ve ne kadar tutulduğu açıkça belirtilir.
- Varsayılan yaklaşım: işlem için gereken en kısa süre; kullanıcı seçmedikçe kalıcı görsel saklamama.
- TLS, kısa ömürlü oturum/token yaklaşımı ve sunucu tarafı rate limit.
- Gemini anahtarı istemcide tutulmaz.
- Analitik olaylarında görsel, ham prompt, kişisel veri ve kullanıcı tarif içeriği bulunmaz.

#### 3.6 Hata ve maliyet yönetimi

- Çevrimdışı, timeout, quota, rate limit, uygunsuz görsel ve parse hataları ayrı ele alınır.
- İptal edilebilir tarama akışı.
- Aynı görsel için gereksiz tekrar çağrılarını engelleyen oturum önbelleği/hash yaklaşımı.
- Görsel boyutu, token kullanımı, gecikme ve çağrı başı maliyet izleme planı.

### Teslimatlar

- Kamera ve galeri kaynaklı çalışan görüntü alma altyapısı.
- Ön işleme pipeline'ı.
- Fake servisle ve geliştirme ortamı backend'iyle çalışan tanıma sözleşmesi.
- Düzenlenebilir malzeme doğrulama akışının işlevsel prototipi.
- Tanıma doğruluğu değerlendirme veri seti ve ölçüm yöntemi.

### Kabul ölçütleri

- İzin, rotasyon, iptal, düşük bellek ve bağlantı hataları uygulamayı çökertmez.
- Kullanıcı AI sonucunu tarif üretmeden önce değiştirebilir.
- Düşük güvenli sonuçlar kesin sonuç gibi gösterilmez.
- Test görsel setinde precision/recall ve kullanıcı düzeltme oranı raporlanır; hedef eşik pilot sonuçlarına göre onaylanır.
- Görsel dosyaları ve API anahtarları gizlilik politikasına uygun yönetilir.

### Faz 3 ilerleme durumu (16 Temmuz 2026)

- [x] Galeri/Photo Picker ile görsel alma (9.3.1'in izinsiz çalışan bölümü; CameraX canlı önizleme ayrı karar).
- [x] Ön işleme hattı (9.3.2): EXIF rotasyonu, örneklemeli bellek-kontrollü decode (≤1280px), JPEG %85, base64; görsel saklanmaz (gizlilik notu ekranda).
- [x] Tanıma veri sözleşmesi (9.3.4) istemcide: güven skoru, kaynak, kullanıcı doğrulama durumu; düşük güvenli sonuçlar kesin gibi gösterilmez.
- [x] Kullanıcı doğrulama akışı (9.3.3 son adım): aday seç/çıkar → onaylananlar malzeme listesine `userVerified=true` ile devrolur.
- [x] **Sunucu tarafı gerçek tanıma** (15 Ağu 2026, issue #3 / ADR-0019): Gemini multimodal, `recognition-v1` şeması, kural tabanlı kanonik malzeme kimliği, yanıt doğrulama, gıda dışı görsel davranışı (`outcome`). Sabit fikstür artık yalnız anahtar yokken devreye giriyor ve bunu hata seviyesinde logluyor.
- [ ] ML Kit cihaz üstü ön kapı (ADR-0019 Karar 5): "bu fotoğrafta yiyecek var mı" ön denetimi + barkod/OCR. Ayrı issue; cihaz testi gerektiriyor.
- [ ] Doğruluk ölçüm seti ve pilot eşiğin onayı — **LLM anahtarı ve etiketli görsel seti bekliyor**; canlı model çağrısı henüz hiç koşulmadı.
- [ ] CameraX canlı önizleme/çekim (ürün kararı: Photo Picker MVP için yeterli mi?).

### Faz çıkış kapısı

ML Kit/Gemini görev paylaşımı, kullanıcı onay ekranının davranışı, veri saklama politikası ve pilot doğruluk eşiği onaylanır.

## 10. Faz 4 — AI Tarif Motoru ve API Entegrasyonu

### Amaç

Doğrulanmış malzemelerden güvenli, tutarlı, yerelleştirilmiş ve uygulamanın işleyebileceği yapılandırılmış tarifler üretmek.

### İş paketleri

#### 4.1 Tarif domain modeli

- Tarif kimliği ve başlık.
- Kısa açıklama ve görsel alanı (varsa).
- Porsiyon, hazırlık/pişirme/toplam süre.
- Kullanılan mevcut malzemeler ve eksik malzemeler.
- Miktar ve birimler.
- Sıralı hazırlama adımları.
- Zorluk, mutfak türü ve diyet etiketleri.
- Alerjen uyarıları ve gıda güvenliği notları.
- AI üretim bilgisi, prompt/schema sürümü ve oluşturulma zamanı.

#### 4.2 Prompt ve orkestrasyon

- Sistem talimatları ve kullanıcı girdileri birbirinden ayrılır.
- Girdi: doğrulanmış malzemeler, dil, porsiyon, süre sınırı, mutfak tercihi, diyet ve alerjen kısıtları.
- JSON Schema ile zorunlu alanlar, veri tipleri ve limitler tanımlanır.
- Prompt versiyonlanır; her değişiklik kalite setiyle değerlendirilir.
- Prompt injection ve beklenmeyen kullanıcı metni için sunucu tarafı sanitization/guardrail uygulanır.
- Kullanıcının tercih dilinde tarif üretimi sağlanır; yalnızca UI metinlerini çevirmekle yetinilmez.

#### 4.3 Güvenli API katmanı

- Android uygulaması Gemini'ye doğrudan üretim anahtarıyla bağlanmaz.
- Önerilen üretim modeli: Kimlik doğrulamalı Kotlin/Ktor tabanlı backend-for-frontend veya eşdeğer güvenli proxy.
- Backend; secret yönetimi, model seçimi, rate limit, quota, prompt sürümü ve gözlemlenebilirliği yönetir.
- API sözleşmesi OpenAPI veya eşdeğer yöntemle belgelenir.
- Debug/mock ortamı gerçek maliyet oluşturmadan UI geliştirmeyi destekler.

#### 4.4 Yanıt doğrulama ve dayanıklılık

- JSON parse ve schema doğrulaması.
- Bilinmeyen birimler, negatif miktarlar, eksik adımlar ve aşırı uzun yanıtlar için domain doğrulaması.
- Güvenli sınırlar içinde tek kontrollü yeniden deneme/repair isteği.
- Timeout, iptal, bağlantı kesilmesi ve quota durumunda kullanıcıya eyleme dönük hata.
- Son başarılı tariflerin yerel önbelleği ve kaydetme özelliği.

#### 4.5 Güvenlik ve içerik kalitesi

- Alerji, çiğ et/yumurta, saklama sıcaklığı gibi riskli alanlarda açık uyarılar.
- Uygulamanın tıbbi tavsiye vermediğinin belirtilmesi.
- Diyet/alerjen filtrelerinin kesin güvenlik garantisi olmadığına dair uygun ürün metni.
- Zararlı, gıda dışı veya uygunsuz içerik için model safety sonuçlarının ele alınması.
- Çocuk güvenliği ve Play içerik politikalarının değerlendirilmesi.

#### 4.6 Kalite değerlendirmesi

- Türkçe ve İngilizce altın test prompt seti.
- Ölçütler: şema geçerliliği, tarif uygulanabilirliği, malzeme uyumu, eksik malzeme doğruluğu, süre tutarlılığı, dil kalitesi ve güvenlik.
- Model/prompt değişikliklerinde regresyon değerlendirmesi.
- Maliyet ve p95 yanıt süresi için pilot hedefler.

### Teslimatlar

- Sürüm kontrollü tarif API sözleşmesi.
- Mock, hata ve canlı geliştirme ortamlarıyla çalışan repository/use-case.
- Yapılandırılmış tarif üretimi ve yerel cache/kaydetme altyapısı.
- TR/EN tarif kalite değerlendirme raporu.

### Kabul ölçütleri

- Başarılı yanıtların tamamı schema ve domain doğrulamasından geçer.
- Uygulama bozuk/eksik AI yanıtında çökmez ve kullanıcıya ham JSON göstermez.
- Alerjen/diyet tercihleri isteğe doğru yansır ve sonuçta görünür biçimde sunulur.
- API anahtarı APK, source control veya istemci loglarında bulunmaz.
- Onaylı test setinde kalite, gecikme ve maliyet eşikleri karşılanır.

### Faz 4 istemci tarafı ilerleme durumu (16 Temmuz 2026)

- [x] İstemci dayanıklılığı (10.4): `ResilientRecipeRepository` — geçici hatalarda tek kontrollü retry, `Retry-After` bütçesi, jitter'lı backoff; 12 unit test (ADR-0003 Karar 5).
- [x] Debug build gerçek HTTP'ye geçti: `USE_REMOTE_RECIPES=true` → QA mock backend kontratı geliştirme sırasında sürekli doğrulanıyor.
- [x] QA mock kontratına TR birim normalizasyonu, timeout ve bozuk yanıt simülasyonları eklendi (bkz. 13a ve TEST_LOG).
- [ ] Gerçek güvenli backend (BFF), Gemini entegrasyonu, üretim URL ve kimlik doğrulama — ürün sahibi kararları bekliyor (19.3, 19.4).

### İçerik güvenliği ve prompt injection guardrail'leri (issue #10 — 25 Temmuz 2026)

Faz 4 §4.5 kapsamındaki AI içerik güvenliği maddeleri, gerçek backend gelene kadar
QA mock kontratında ve istemci katmanında sabitlendi (deterministik guardrail'ler;
gerçek backend model safety sinyalini aynı sözleşmeye eşleyecek):

- [x] Sunucu tarafı girdi sanitization: serbest metin alanlarında (malzeme/alerjen/diyet)
  talimat ve rol-değiştirme kalıpları (TR/EN), yapısal (`{}[]<>` vb.) ve kontrol
  karakterleri prompt'a girmeden reddedilir → `400 SUSPICIOUS_INGREDIENT_NAME`.
- [x] Injection regresyon seti kalıcı: `qa/mock-backend/server.test.mjs` (her PR'da
  `node --test`) ve TestSprite `TC014` — "ignore previous instructions", rol değişimi,
  şema kaçışı ve yanlış-pozitif (masum gıda adı) senaryoları.
- [x] Model safety / gıda dışı-zararlı istek → kontrollü `422 CONTENT_BLOCKED`; ham
  sunucu/model metni UI'a taşınmaz (`ApiErrorMapper` sunucu mesajını yok sayar,
  yalnız yerelleştirilmiş metin gösterilir). TestSprite `TC015` ile sabitlendi.
- [x] Gıda güvenliği notları kontratta zorunlu: boş/eksik `safetyNotes` şema ihlali
  sayılır (`RemoteRecipeRepository` → `InvalidResponse`); tarif uyarısız gösterilmez.
- [x] Feragat metni her tarifte koşulsuz görünür — backend yanıtından bağımsız
  (`RecipeContent` + Compose testi). TR/EN son metin `strings.xml`'de.
- [x] Çocuk güvenliği ve Play içerik politikası değerlendirmesi (aşağıda).

**Çocuk güvenliği ve Play içerik politikası değerlendirmesi:** Uygulama gıda/tarif
odaklıdır; tek kullanıcı-üretimli yüzey serbest metin malzeme/alerjen/diyet adlarıdır
ve yukarıdaki guardrail'lerle sınırlandırılmıştır. AI çıktısı yapılandırılmış şemaya
bağlıdır; ham/serbest model metni kullanıcıya sunulmaz. Uygulama çocuklara yönelik
pazarlanmaz ve hedef kitlesi çocuklar değildir → Play "Families / Designed for
Families" programı kapsamı **dışındadır**; içerik derecelendirmesi anketinde şiddet,
cinsellik, kumar vb. yoktur. Kullanıcılar arası içerik paylaşımı yoktur (tarif
paylaşımı issue #30 ayrı ele alınır; eklendiğinde UGC politikası açısından yeniden
değerlendirilecektir). Gizlilik/veri yaşam döngüsü issue #9'da ayrıca yürütülür.

### Faz çıkış kapısı

Backend yaklaşımı, model seçimi, tarif şeması, ürün güvenliği metinleri ve kabul edilen çağrı maliyeti onaylanır.

## 11. Faz 5 — Kullanıcı Arayüzü ve Navigasyon

### Amaç

Onaylanan UI/UX kararlarını Material 3 ve Compose ile erişilebilir, tutarlı ve uçtan uca çalışan deneyime dönüştürmek.

> Bu fazın temel kuralı: Ekranların görsel tasarımı ve kullanıcı deneyimi proje sahibiyle ekran ekran belirlenecek; onaylanmamış tasarım kararları kalıcı ürün kararı gibi uygulanmayacaktır.
>
> Bu kuralın nasıl işletildiği: [docs/design/workflow.md](docs/design/workflow.md)
> (issue #31) — varyant üretimi, onay adımı, üç görsel kapı ve altın yenileme.

### Planlanan ekran/akış envanteri

Nihai kapsam tasarım oturumlarında onaylanmak üzere:

1. Splash/başlangıç yönlendirmesi.
2. Onboarding, gizlilik özeti ve gerekli izin eğitimi.
3. Ana ekran.
4. Kamera tarama ve galeri seçimi.
5. İşleniyor/tarama durumu.
6. Malzeme doğrulama ve düzenleme.
7. Tarif filtreleri/tercihleri.
8. Tarif önerileri listesi.
9. Tarif detayı.
10. Kaydedilen tarifler.
11. Alışveriş listesi.
12. Market fiyat karşılaştırma.
13. Ayarlar, dil, gizlilik ve veri yönetimi.
14. Ortak empty/error/offline/permission durumları.

### Ekran başına çalışma yöntemi

1. Kullanıcı amacı ve başarı kriteri yazılır.
2. Bilgi mimarisi ve low-fidelity wireframe onaylanır.
3. Loading, empty, content, error, offline ve permission durumları belirlenir.
4. Material 3 bileşenleri, renk, typography, spacing ve ikonlar onaylanır.
5. Compose implementation ve preview'lar hazırlanır.
6. Accessibility ve farklı ekran boyutu kontrolü yapılır.
7. Proje sahibi incelemesi sonrası ekran tamamlanır.

### İş paketleri

#### 5.1 Design system

- Renk token'ları, typography, shape, elevation ve spacing sistemi.
- Light/dark theme kararı; mümkünse ikisi de desteklenir.
- Ortak buton, input, chip, kart, dialog, snackbar, loading ve error bileşenleri.
- İkon ve görsel kullanım/lisans politikası.
- Compose Preview senaryoları ve bileşen kataloğu.

#### 5.2 Navigation

- Navigation Compose ile type-safe rota yaklaşımı.
- Alt navigasyon veya alternatif ana bilgi mimarisi ürün kararıyla seçilir.
- Deep link ihtiyacı, geri tuşu, process recreation ve state restoration —
  **karara bağlandı (11 Ağustos 2026, issue #16, ADR-0014):** korunacak durum
  ViewModel'lerin `SavedStateHandle`'ında tek bir kancadan yazılır, predictive
  back açıldı, deep link MVP'de bilinçli olarak dışarıda. Gerçek süreç ölümünün
  elle taranması issue #16'da açık madde.
- Tarif detayı gibi ekranlarda yalnızca kimlik taşınır; büyük nesneler route'a eklenmez.
- Kimlik doğrulama/onboarding/izin gibi yönlendirme kuralları merkezi yönetilir.

#### 5.3 Responsive ve adaptive UI

- Telefon portrait öncelikli MVP.
- Landscape, farklı yoğunluklar ve büyük font ölçekleri.
- Tablet/foldable için en az bozulmayan adaptive düzen; ürün kararına göre list-detail genişletmesi.
- Edge-to-edge ve sistem barlarıyla doğru çalışma.

> **Durum (11 Ağustos 2026, issue #26 / ADR-0015):** Pencere sınıfına bağlı düzen
> uygulandı — ≥600dp'de gezinme rayı, geniş pencerede 840dp ile sınırlanmış
> ortalanmış tek kolon, yatay güvenli alan dolgusu. Adaptif kapı (14 ekran × 7
> pencere profili) her PR'da koşuyor. **Liste-detay ertelendi** (ADR-0015 Karar 3);
> cihazda kenar boşluğu göz kontrolü issue #26'da açık madde.

#### 5.4 Erişilebilirlik ve kullanılabilirlik

- TalkBack açıklamaları ve anlamlı focus sırası.
- En az 48dp etkileşim hedefleri.
- Yalnız renkle bilgi vermeme ve uygun kontrast.
- Dinamik font ölçeklerinde kesilmeyen içerik.
- Animasyon azaltma tercihine saygı.
- Kritik akışlar için görev tabanlı kullanılabilirlik testi.

### Teslimatlar

- Onaylı design system.
- Onaylanan ekranların Compose uygulaması.
- Uçtan uca tarama → malzeme doğrulama → tarif → alışveriş listesi navigasyonu.
- Preview/screenshot test altyapısı ve erişilebilirlik kontrol listesi.

### Kabul ölçütleri

- Tüm ekranların durumları tasarım dokümanındaki davranışla eşleşir.
- TR/EN ve büyük fontta kritik içerik kesilmez.
- Navigasyon geri davranışı ve process recreation senaryoları veri kaybetmez.
- Kritik akış TalkBack ve erişilebilir dokunma hedefleriyle kullanılabilir.
- Proje sahibi ekranları tek tek onaylamıştır.

### Faz 5 ilerleme durumu (16 Temmuz 2026)

- [x] Navigation Compose 2.9.8, `@Serializable` type-safe rotalar; route'ta yalnız kimlik (11.5.2) — ADR-0003.
- [x] Çekirdek ekran seti nötr Material 3 ile kuruldu: Malzemeler (form+doğrulama+porsiyon+süre), Tarif Önerisi (loading/content/error/retry/kaydet), Kayıtlı Tarifler (+detay), Ayarlar (tarif dili). TR/EN eksiksiz; TalkBack açıklamaları eklendi.
- [x] Uçtan uca akış çalışıyor: malzeme girişi → tarif → kaydet → kayıtlı liste/detay.
- [ ] Ekran ekran görsel tasarım onayı (bu fazın kuralı gereği ürün sahibiyle): mevcut ekranlar nötr temeldir, ürün kararıyla revize edilebilir.
- [ ] Kamera/tarama ekranları (Faz 3 ile birlikte), adaptive düzen ve screenshot test altyapısı.

### Faz çıkış kapısı

Tüm MVP ekranları, tasarım sistemi, navigasyon ve kritik kullanıcı akışları için ürün kabulü alınır.

## 11a. Faz 5b — Ürün Tasarım Dili ve UI Yenileme

> Eklendi: 17 Temmuz 2026 — proje sahibi geri bildirimi: "nötr Material 3 temeli gerçek bir tüketici uygulaması gibi görünmüyor". Bu faz, işlevsel iskeleti ürün yüzüne dönüştürür. İş kuralları/ViewModel katmanına dokunulmaz; yalnız tema + Compose UI katmanı değişir, mevcut testler yeşil kalır.

### Tasarım dili kararları

- **Marka paleti:** Taze yeşil (birincil — tazelik/malzeme), sıcak amber (ikincil — iştah/aksiyon), yumuşak mor (üçüncül — "sihirbaz" kimliği). Açık/koyu şemalar tam Material 3 rol setiyle (container/variant/error dahil) tanımlanır; kontrast oranları erişilebilirlik sınırlarını korur.
- **Biçim ve tipografi:** 12–28dp yuvarlatılmış köşe ölçeği, kart tabanlı yüzey hiyerarşisi, belirgin başlık ağırlıkları.
- **Gezinme modeli:** Üst bar ikonları yerine **alt gezinme çubuğu** (Malzemeler · Kayıtlı · Liste · Ayarlar); tarif/tanıma gibi akış ekranları tam ekran + geri ile açılır.
- **Duygu katmanı:** Selamlaşan hero başlık, boş durum illüstrasyonları (emoji/vektör, ek asset bağımlılığı yok), durum renkleri (eldeki=yeşil, eksik=amber).
- **Uygulama ikonu:** Adaptive icon (yeşil zemin + buzdolabı/sihir kıvılcımı vektörü); API 31+ sistem splash'i bu ikonu kullanır.

### Sprint planı

- **D1 — Tasarım sistemi + ana akış yüzü (17 Temmuz 2026 — TAMAMLANDI ✅):** Renk/tipografi/biçim token'ları, alt gezinme iskeleti, Malzemeler ve Tarif ekranlarının yeniden tasarımı, boş durumlar, uygulama ikonu. Kabul sağlandı: 129 unit + 7 cihaz testi yeşil, lint 0 hata, release (R8) derlendi; ekran görüntüleri TEST_LOG'da. Proje sahibi görsel onayı bekleniyor.
- **D2 — İkincil ekran cilası (17 Temmuz 2026 — TAMAMLANDI ✅):** Kayıtlı/Alışveriş/Ayarlar/Tanıma ekranları aynı dile taşındı (sekme başlıkları, kart listeleri, boş durumlar, seçim vurguları); sekmelerdeki yersiz geri oku kaldırıldı. Tam suite yeşil (TEST_LOG). Animasyonlar D3'e bırakıldı.
- **D3 — Hareket ve mikro etkileşim (9 Ağustos 2026 — TAMAMLANDI ✅, issue #25):** Süre/easing token'ları `MotionTokens`'da toplandı; `LocalReduceMotion` tema seviyesinde sağlanıyor ve `ContentObserver` ile canlı izleniyor (D3a'nın kendi kontrolü de buraya bağlandı). Sekme geçişi fade-through, akış ekranları paralaks itme; alt gezinme çubuğu artık aniden yok olmuyor. Liste ekleme/silme: `LazyColumn`'larda `animateItem`, `Column` tabanlı listelerde çıkışı bekleten `AnimatedItemColumn`. Tarif ekranının iskelet/hata/tarif halleri tek `AnimatedContent` ile dönüşüyor; favori kalbi, işaretleme ve buton etiketleri mikro geçişler kazandı. **Pull-to-refresh eklenmedi** — tüm listeler Room `Flow`'larıyla besleniyor, yenilenecek uzak durum yok (gerekçe: ADR-0011 Karar 4). Azaltılmış hareket tercihinde her animasyon süre 0'a ya da `None`'a düşer; kural saf `MotionTokens.durationMillis` ile unit testte sabitlendi.
- **D3a — İskelet (skeleton) yükleme ekranları (31 Temmuz 2026 — TAMAMLANDI ✅, issue #36):** Ortak `Modifier.shimmerPlaceholder()` (ek bağımlılık yok; hareket sözlüğünün ilk süre/easing token'ları), tarif üretimi + kayıtlı liste + alışveriş listesi + tanıma ekranlarında spinner yerine içerik biçimini taklit eden iskeletler. Titreşim politikası saf `SkeletonTiming` ile testlendi: 300 ms altındaki yüklemede iskelet hiç görünmez, göründüyse en az 500 ms kalır. Sistem animasyonları kapalıysa shimmer durur, düz yer tutucu kalır. `testTag("loading_indicator")` iskelet köküne taşındı, mevcut testler değişmeden yeşil kaldı.
- **D4 — Görsel doğrulama altyapısı (9 Ağustos 2026 — TAMAMLANDI ✅, issue #14):** Roborazzi + Robolectric ile **JVM'de** koşan ekran görüntüsü testleri (ADR-0012); emülatör gerekmediği için kapı `build-test-lint` içinde required check olarak koşuyor ve merge'i bloklayabiliyor. 14 ekran/durum × TR/EN × açık/koyu × normal/%200 font = **112 altın görüntü**, tam matris ~19 saniye. Ekranlar durumsuz `XxxContent(state, onAction)` bileşenine ayrıldı; hata/boş/dolu hâller Hilt kurmadan doğrudan çiziliyor. Yakalama azaltılmış hareket modunda yapılır (ADR-0011'in yan faydası): kare oturmuş son hâldir, altınlar titremez. Kapının ilk koşusu gerçek bir hata yakaladı — %200 fontta "Fotoğraftan tanı" düğmesi kelime ortasından bölünüyor (ayrı iş olarak kaydedildi).

### Faz çıkış kapısı

Proje sahibi ekran görüntüleri üzerinden tasarımı onaylar; onaylanmayan ekran bir sonraki tasarım turunda revize edilir.

## 12. Faz 6 — Market Fiyat Karşılaştırma ve Alışveriş Listesi

### Amaç

Eksik malzemeleri kalıcı ve kullanışlı bir alışveriş listesine dönüştürmek; yasal, güncel ve karşılaştırılabilir veri bulunması halinde market fiyatlarını sunmak.

### İş paketleri

#### 6.1 Veri sağlayıcı keşfi ve uygunluk

Teknik entegrasyondan önce aşağıdaki doğrulanır:

- Hedef ülke/şehir ve ilk desteklenecek marketler.
- Resmi API, affiliate/product feed, lisans, kullanım şartları ve maliyet.
- Fiyatların mağaza/şube/konum bazında olup olmadığı.
- Güncelleme sıklığı ve cache izni.
- Ürün görsellerini, marka adlarını ve fiyatları gösterme hakkı.
- Kullanıcı konumu gerekip gerekmediği ve Play Data Safety etkisi.

Uygun sağlayıcı bulunamazsa MVP, alışveriş listesiyle yayınlanabilir; fiyat özelliği `feature flag` arkasında tutulur. Sahte veya güncelmiş gibi sunulan demo fiyatlar üretimde kullanılmaz.

#### 6.2 Ürün ve fiyat veri modeli

- Standart malzeme kimliği ile market SKU/ürün eşlemesi.
- Barkod, marka, ürün adı, paket miktarı ve birim.
- Normal fiyat, indirimli fiyat, para birimi.
- Birim fiyat (`₺/kg`, `₺/L`, `₺/adet`) ile adil karşılaştırma.
- Market, şube/online kanal, bölge ve fiyat zamanı.
- Stok durumu biliniyorsa ayrı alan; bilinmiyorsa varsayım yapılmaz.
- Veri kaynağı ve son güncelleme bilgisinin kullanıcıya gösterimi.

#### 6.3 Eşleştirme ve karşılaştırma motoru

- AI malzeme adı → canonical ingredient → market ürünleri pipeline'ı.
- Paket boyutları ve ölçü birimleri için normalizasyon.
- Marka tercihi, en düşük fiyat, toplam sepet ve market bazlı gruplama.
- Belirsiz eşleşmeler için kullanıcı seçimi.
- Fiyat güncellik eşiği; eski verinin uyarıyla gösterilmesi veya gizlenmesi.
- Teslimat, üyelik ve bölgesel farkların toplam maliyete etkisinin açık belirtilmesi.

#### 6.4 Alışveriş listesi

- Tarif eksiklerini tek işlemle listeye ekleme.
- Manuel öğe ekleme, düzenleme, silme, işaretleme ve geri alma.
- Aynı malzemeleri birleştirme ve miktar toplama.
- Tarif kaynağını koruma.
- Room ile çevrimdışı kalıcılık.
- İsteğe bağlı paylaşım; kullanıcı onayı olmadan kişi/veri erişimi yok.
- Hesap/senkronizasyon MVP'ye alınırsa conflict ve silme politikası ayrıca tasarlanır.

#### 6.5 Dayanıklılık ve gözlemlenebilirlik

- Sağlayıcı timeout/rate limit ve kısmi sonuçları.
- Cache-first veya stale-while-revalidate politikası.
- Fiyat istek maliyeti ve sağlayıcı kotası.
- Eşleşme başarısı, güncellik ve kullanıcı seçimi için kişisel veri içermeyen metrikler.
- Sağlayıcı kesintisinde alışveriş listesinin çalışmaya devam etmesi.

### Teslimatlar

- Çevrimdışı çalışan alışveriş listesi.
- Sağlayıcı uygunluk/karar belgesi.
- Onaylı sağlayıcı varsa fiyat repository'si, eşleştirme ve karşılaştırma pilotu.
- Sağlayıcı yoksa üretimde kapalı fiyat özelliği ve ileride entegrasyona hazır sözleşme.

### Kabul ölçütleri

- Liste uygulama kapanıp açıldığında korunur ve çevrimdışı düzenlenebilir.
- Fiyatlarda para birimi, paket/birim, market ve güncelleme zamanı görünürdür.
- Farklı paketler yalnız toplam etiket fiyatıyla yanıltıcı biçimde kıyaslanmaz.
- Sağlayıcı hatası ana tarif ve alışveriş akışını bozmaz.
- Üretimde gösterilen tüm fiyat verilerinin yasal kullanım dayanağı belgelenmiştir.

### Faz 6 ilerleme durumu (16 Temmuz 2026)

- [x] Çevrimdışı alışveriş listesi (12.6.4): Room v2 `shopping_list_items` + migration 1→2 (testli), işaretleme/silme/toplu temizlik, tarif kaynağı korunuyor.
- [x] Birleştirme motoru: normalize ad + birim boyutu anahtarı; kütle/hacim ortak tabana çevrilip okunabilir birime formatlanıyor; güvenli olmayan çevrimler otomatik birleştirilmiyor (14 unit test).
- [x] Tarif eksiklerini tek işlemle listeye ekleme (çift ekleme korumalı).
- [x] Fiyat karşılaştırma (12.6.1): sağlayıcı keşfi tamamlandı; kamuya açık yasal API bulunmadığı için **MVP fiyatsız yayınlanır** ([ADR-0005](docs/adr/0005-fiyat-karsilastirma-saglayici-ve-feature-flag.md)). Özellik `FeatureFlagRepository` arkasında kapalı; `MarketPrice` / `UnitPriceCalculator` sözleşmesi ileride sağlayıcı bulunursa kullanılmak üzere donduruldu.

### Faz çıkış kapısı

İlk pazar/market kapsamı, sağlayıcı sözleşmesi, fiyat güncellik politikası ve fiyat özelliğinin MVP'de açık/kapalı olması onaylanır.

## 12a. Faz 6b — Özellik Genişletme Backlog'u

> Eklendi: 17 Temmuz 2026 — proje sahibi talebi: "daha çok özellik". Sıralama değer/karmaşıklık dengesine göredir; her madde kendi sprint'inde TDD ile gelir ve TR/EN + erişilebilirlik + test kapıları (bkz. 14) uygulanır.

- **F1 — Diyet/alerjen tercihleri (17 Temmuz 2026 — TAMAMLANDI ✅):** Ayarlar'da kalıcı diyet çipleri + alerjen listesi (DataStore), her tarif isteğine otomatik yansıtma, tarifte diyet rozetleri ve alerjen uyarıları. Kontrata `dietTags`/`allergens` alanları eklendi (mock senkron; doğrulama kodları `TOO_MANY_ALLERGENS`/`INVALID_ALLERGEN`/`INVALID_DIET_TAG`). 140/140 unit test (TEST_LOG Sprint F1). Mutfak tercihi alanı ayrıca ele alındı (aşağıda, issue #23).
- **F1b — Mutfak (cuisine) tercihi (25 Temmuz 2026 — TAMAMLANDI ✅, issue #23):** Ayarlar'da tek-seçimli kalıcı mutfak çipleri (DataStore; yeniden dokunmak tercihi kaldırır; TR/EN), her tarif isteğine otomatik yansıma, tarifte mutfak rozeti. Kontrata `RecipeRequestDto.cuisine` alanı + `INVALID_CUISINE` doğrulaması eklendi (mock senkron; injection guardrail'i cuisine alanında da açık, echo nötrleştirmesiyle yanıta yansır). Unit + Node kontrat + TestSprite `TC016` ile sabitlendi (TEST_LOG 25 Tem).
- **F2 — Tarif geçmişi (18 Temmuz 2026 — TAMAMLANDI ✅):** Her başarılı üretim Room v3 `recipe_history` tablosuna otomatik yazılır (son 20; kimliğe göre upsert; geçmiş hatası ana akışı bozmaz). Kayıtlı sekmesinde Kayıtlı/Geçmiş segmenti, geçmiş detayından tek dokunuşla kalıcı kayda devretme. 162/162 unit test (TEST_LOG Sprint F2).
- **F3 — Kayıtlılarda arama ve favori (18 Temmuz 2026 — TAMAMLANDI ✅):** Aksan/İ-ı duyarsız metin arama (`SearchText` katlaması), kalp ikonlu favori işaretleme (Room v4 `isFavorite`; yeniden kayıt favoriyi ezmez), "Yalnız favoriler" filtresi ve sonuç-yok durumu. 177/177 unit test (TEST_LOG Sprint F3).
- **F4 — Porsiyon ölçekleme (18 Temmuz 2026 — TAMAMLANDI ✅):** Kayıtlı tarif detayında −/+ porsiyon kartı; saf `RecipeScaler` ile oransal miktar (sayılabilir birimde 0,5 adımı, diğerlerinde 2 ondalık, sıfıra düşmeme, 1..12 aralığı); süreler bilinçli olarak ölçeklenmez ve not gösterilir. 188/188 unit test (TEST_LOG Sprint F4).
- **F5 — Tarif paylaşma (18 Temmuz 2026 — TAMAMLANDI ✅):** Tarif sonucu, kayıtlı detay (ölçekli haliyle) ve geçmiş detay ekranlarından sistem paylaşım sayfasıyla yerelleştirilmiş düz metin dışa aktarma; saf birleştirici testli, boş bölümler atlanır. Görsel şablon sonraki tur. 192/192 unit test (TEST_LOG Sprint F5).
- **F6 — Kiler (pantry):** Kalıcı "evde hep var" malzeme listesi; tarif isteğinde otomatik birleşir; SKT alanı + yaklaşan tarih vurgusu (bildirim, izin gerektirdiği için ayrı ürün kararı).
- **F7 — Onboarding (31 Temmuz 2026 — TAMAMLANDI ✅, issue #22):** İlk açılışta 3 sayfalık tanıtım (değer önerisi / yapay zekâ doğrulama beklentisi / gizlilik özeti), DataStore `onboarding_completed` bayrağı, her sayfadan atlanabilirlik ve son sayfada başlat CTA'sı; Ayarlar'dan her zaman yeniden açılır. Başlangıç hedefi açılışta **bir kez** belirlenir (tepkisel değil): "tüm verilerimi sil" bayrağı da temizler, tanıtım bir sonraki açılışta görünür (ürün sahibi kararı). Kamera izni ön eğitimi (F8/#4) ve çökme rızası (#12) ilgili işler geldiğinde bu akışa eklenecek; screenshot testi #14'ün altyapısını bekliyor.
- **F8 — CameraX ile doğrudan çekim:** Photo Picker'a ek olarak uygulama içi kamera (izin akışı + eğitim ekranı, ROADMAP 9.2 ile birleşir).

Fiyat karşılaştırma (12.6.1) ve gerçek backend (Faz 4) bu backlog'dan bağımsız olarak kendi kapılarını bekler.

## 13. Faz 7 — Test, Performans Optimizasyonu ve Google Play Yayını

### Amaç

Uygulamayı işlevsel, güvenli, erişilebilir, performanslı ve Google Play politikalarına uygun bir üretim sürümüne dönüştürmek.

### İş paketleri

#### 7.1 Test stratejisi

- **Unit test:** Use-case, mapper, normalizasyon, fiyat karşılaştırma, validation ve ViewModel reducer/state geçişleri.
- **Repository test:** Fake server, hata eşleme, cache ve retry davranışı.
- **Room migration test:** Şema yükseltmeleri ve veri kaybı kontrolü.
- **Compose UI test:** Kritik ekran durumları ve kullanıcı etkileşimleri.
- **Navigation test:** Ana akış, geri davranışı ve deep link senaryoları.
- **Instrumented test:** Kamera izinleri, Photo Picker ve cihaz bağımlı akışlar.
- **Screenshot test:** TR/EN, light/dark ve büyük font regresyonları.
- **End-to-end test:** Tarama → doğrulama → tarif → alışveriş listesi.
- **AI evaluation:** Sabit görsel/prompt veri setiyle model ve prompt regresyonu.

Kritik iş kurallarında yüksek kapsama hedeflenir; toplam coverage yüzdesi tek başına kalite ölçütü olarak kullanılmaz.

#### 7.2 Performans ve kararlılık

- Cold/warm startup, frame time/jank, bellek, network ve batarya profilleme.
- Macrobenchmark ve Baseline Profile.
- Görsel decode/sıkıştırma sırasında bellek sınırları ve OOM testleri.
- Compose recomposition ve kararlı model kontrolleri.
- Ağ payload boyutu, cache ve p95 AI gecikmesi ölçümü.
- Düşük/orta segment fiziksel Android cihaz testleri.
- ANR ve crash-free kullanıcı hedefleri.

#### 7.3 Güvenlik ve gizlilik incelemesi

- Secret scanning ve bağımlılık zafiyet kontrolü.
- Network Security Config; cleartext trafiğin kapatılması.
- R8/ProGuard kuralları, minification ve resource shrinking.
- Loglarda token, görsel, prompt ve kişisel veri kontrolü.
- Yerel hassas veri varsa şifreleme ve Android Keystore değerlendirmesi.
- Kullanıcı verisi görüntüleme/silme akışları.
- Gizlilik politikası ile gerçek veri akışının eşleştirilmesi.
- Kamera, fotoğraf, konum ve bildirim izinlerinin minimumda tutulması.

#### 7.4 Google Play hazırlığı

- Benzersiz uygulama adı, package kimliği ve marka varlıklarının son kontrolü.
- Play App Signing ve güvenli upload key prosedürü.
- Release AAB üretimi, imza ve sürümleme (`versionCode`/`versionName`) politikası.
- TR/EN mağaza başlığı, kısa açıklama ve uzun açıklama — **yazıldı**: [docs/store-listing.md](docs/store-listing.md); karakter sınırları `StoreListingTest` ile denetleniyor (issue #8).
- Uygulama ikonu, feature graphic, telefon/tablet ekran görüntüleri ve gerekirse tanıtım videosu — ekran görüntüleri `StoreScreenshotGenerator` ile tek komutta üretiliyor (telefon + 7"/10" tablet × TR/EN); ikon ve feature graphic ürün sahibinde.
- Gizlilik politikası için herkese açık URL.
- Data Safety formu: görüntüler, uygulama etkinliği, konum, cihaz kimlikleri ve üçüncü taraf paylaşımı gerçek entegrasyonlara göre doldurulur — **bugünkü cevaplar dayanaklarıyla** [docs/data-safety.md](docs/data-safety.md)'de; #103/#104/#105 sonrası neyin değişeceği aynı belgede ayrı bölümde.
- Content Rating, target audience, ads declaration ve app access alanları.
- Kamera/konum gibi hassas izinler için Play beyanlarının hazırlanması.
- AI-generated content ve kullanıcı güvenliğiyle ilgili güncel Play politikalarının yayın tarihinde yeniden kontrolü.
- Lisanslar ve açık kaynak bildirimleri.

#### 7.5 Test kanalları ve yayın

> Kanal zinciri, pre-launch report triage süreci, go/no-go karar şablonu ve
> go-live kontrol listesi: [docs/yayin-kanallari.md](docs/yayin-kanallari.md)
> (issue #17).

1. Yerel release build ve imzalı AAB smoke testi.
2. Google Play Internal Testing.
3. Pre-launch report ve otomatik cihaz testlerinin incelenmesi.
4. Closed Testing; Play'in geçerli hesap/süre gereksinimlerinin uygulanması.
5. Gerekirse Open Testing.
6. Üretime aşamalı dağıtım: öneri `%5 → %20 → %50 → %100`.
7. Her adımda crash, ANR, rating, API hata oranı ve maliyet kontrolü — ölçütler ve eşikler [docs/rollout-izleme.md](docs/rollout-izleme.md) Go/No-Go tablosunda; adımlar arası en az 24 saat (vitals gerçek zamanlı değil).
8. Kritik sorunda rollout durdurma, feature flag kapatma veya önceki güvenli sürüme dönüş planı — sıra ve gerekçesi [docs/yayin-kanallari.md](docs/yayin-kanallari.md) § "Durdurma ve geri dönüş"te. Sunucu revizyonuna dönüş bilinçli olarak istemci sürümünden **önce** gelir: biri dakikalar, diğeri günler sürer.

#### 7.6 Yayın sonrası operasyon

- Crash ve ANR izleme **SDK'sız**: Play Console vitals (ADR-0020, issue #12). Rıza adımı gerekmiyor — veriyi uygulama değil işletim sistemi topluyor; Data Safety beyanına yeni veri türü eklenmiyor. Eşikler ve go/no-go: [docs/rollout-izleme.md](docs/rollout-izleme.md).
- Backend uptime, p95 latency, AI hata oranı, token maliyeti ve market sağlayıcı sağlığı.
- Kullanıcı destek kanalı ve geri bildirim sınıflandırma.
- Haftalık ilk sürüm triage; kritik güvenlik sorunları için acil düzeltme prosedürü — **hazır** (14 Ağustos 2026, issue #20): bildirim politikası `SECURITY.md`, müdahale ve hotfix adımları `docs/guvenlik-mudahale-runbook.md`.
- 1.1 backlog'u: beta geri bildirimi, doğruluk iyileştirmeleri ve sağlayıcı kapsamı.

### Faz 7 ilerleme durumu (17 Temmuz 2026)

- [x] **7.1 kısmen:** 129 JVM unit testi; emülatörde 7/7 instrumented koşu (Room migration, lokalizasyon, uçtan uca malzeme→tarif — Sprint 7, TEST_LOG). Screenshot/macrobenchmark testleri henüz yok.
- [x] **7.3 R8/ProGuard:** Kod + kaynak küçültme etkin (klasik DSL; AGP 9 `optimization.enable` deneysel bayrak istiyor). APK 13,8→1,85 MB; keep kuralları `app/proguard-rules.pro`.
- [x] **7.3 cleartext:** Release'te tüm API seviyelerinde kapalı (ana manifest `usesCleartextTraffic=false`, debug overlay `tools:replace` ile yalnız QA mock için açar); release APK manifest'i doğrulandı.
- [x] **Release adayı ölçütü "R8 sonrası temel akışlar çalışır":** Debug anahtarıyla yerel imzalı release APK cihazda smoke'tan geçti (açılış→malzeme→tarif→Room kaydet→alışveriş listesi; TEST_LOG Sprint 8).
- [x] **7.3 güvenlik taraması (17 Temmuz 2026):** Sır taraması (çalışma ağacı + tüm git geçmişi) temiz; loglarda veri sızıntısı yok; izin yüzeyi minimal (yalnız INTERNET); yedekleme kuralları açık allowlist'e çevrildi; QA mock loopback'e sabitlendi; `mcp.log` sürüm kontrolünden çıkarıldı. Ayrıntı TEST_LOG'da; sürekli CI sır/bağımlılık taraması önerisi açık.
- [x] **7.3 kullanıcı verisi silme akışı (issue #18, 25 Temmuz 2026):** Ayarlar → "Verileri yönet" ile tüm yerel veri (Room: kayıtlı tarifler + geçmiş + alışveriş listesi; DataStore tercihleri) `ClearAllUserDataUseCase` ile tek işlemde silinir; geri alınamazlık uyarılı onay diyaloğu, TR/EN metinler ve TalkBack. Flow tabanlı olduğundan silme sonrası ekranlar yeniden başlatmasız boş duruma döner. Unit + instrumented testlerle sabitlendi (gizlilik politikası "verinizi silebilirsiniz" taahhüdünün uygulama karşılığı).
- [ ] Play App Signing, üretim imza anahtarları, mağaza varlıkları, gizlilik politikası URL'si, Data Safety formu — ürün sahibi kararları (7.4).
- [ ] Üretim backend'i gelmeden release bilinçli olarak deterministik fake kullanır (`USE_REMOTE_RECIPES=false`); üretim API adresi Faz 4 kararına bağlı.
- [ ] Performans profilleme, Baseline Profile ve fiziksel cihaz matrisi (7.2) — yayın öncesi pencerede.

### Release adayı kabul ölçütleri

- Kritik uçtan uca akışlarda açık blocker/critical hata yoktur.
- Release build ve AAB doğrulanmıştır; R8 sonrası temel akışlar çalışır.
- Play pre-launch report'taki kritik bulgular kapatılmış veya belgeli olarak kabul edilmiştir.
- Crash-free ve ANR hedefleri **iki kademede** karşılanır: kapalı test → production geçişi nitel ve çökme odaklı kapıdır ([docs/rollout-izleme.md](docs/rollout-izleme.md)); çökme oranı < %0,5 ve ANR oranı < %0,25'tir, ≥1.000 oturumluk değerlendirme penceresi ise yalnız production'ın %20 ve üstü adımlarında aranır (ADR-0020 Karar 2). Pencere bu hacme ulaşmazsa karar "veri yetersiz"dir, "geçti" değil.
- TR/EN içerikler, erişilebilirlik ve mağaza varlıkları onaylanmıştır.
- Gizlilik politikası, Data Safety formu ve uygulamanın gerçek veri davranışı tutarlıdır.
- Backend, rate limit, bütçe alarmı ve incident sorumluluğu hazırdır.
- Ürün sahibi üretim yayını için yazılı go/no-go kararı vermiştir.

### Faz çıkış kapısı

Go-live kontrol listesi tamamlanır; teknik lider, ürün sahibi ve varsa veri sağlayıcı/backend sorumlusu üretim yayınını onaylar.

## 13a. QA Otomasyonu — TestSprite Entegrasyon Planı

> Eklendi: 14 Temmuz 2026 — QA asistanı tarafından yürütülür; ayrıntılı kayıtlar `TEST_LOG.md` içindedir.

- **Rol dağılımı:** Özellik geliştirme proje sahibinde; test orkestrasyonu, sonuç analizi ve hata raporlama QA asistanında (TestSprite MCP bulut sandbox).
- **Faz 1–2 durumu:** Uygulama native Android istemcisi olduğu ve HTTP servisi içermediği için Android istemcisinin doğrulaması yerel Gradle testleriyle yapılır. Kod özeti `testsprite_tests/tmp/code_summary.yaml` dosyasında hazırdır.
- **Kontrat-öncelikli test (14 Temmuz 2026 — TAMAMLANDI ✅):** Faz 4 API sözleşmesi, deterministik QA mock backend (`qa/mock-backend/server.mjs`, port 8090) olarak uygulandı ve TestSprite bulut sandbox'ında **10/10 test geçti**: health/routing, tarif üretim şeması ve 8 doğrulama edge case'i, malzeme tanıma güven skorları, auth (401/403), rate limit (429), payload limitleri (413/415). Rapor: `testsprite_tests/testsprite-mcp-test-report.md`. Bulgu: Türkçe ölçü birimleri (`bardak`, `yemek kaşığı` vb.) kontrat birim listesinde eksik — Faz 4 gerçek backend'e birim normalizasyonu eklenmeli.
- **Faz 4 gerçek backend hedefi:** Ktor backend ayağa kalktığında aynı TestSprite planı gerçek servise karşı yeniden koşulacaktır. Ek öncelikli senaryolar: bozuk/eksik AI yanıtı, gerçek timeout davranışı, prompt-injection guardrail'leri.
- **Kredi politikası:** TestSprite kredileri yalnızca koşulabilir bir test yüzeyi varken harcanır; her koşu ve sonucu `TEST_LOG.md`'ye işlenir, doğrulanan maddeler bu yol haritasında güncellenir. (16 Temmuz 2026: Starter plana geçildi.)
- **Koşu №2 (16 Temmuz 2026 — TAMAMLANDI ✅):** Kontrat regresyonu + 3 yeni senaryo; bulutta 12/13, TC009 (4MB→413) tünel bant genişliği kısıtı nedeniyle yerel doğrulamayla kapatıldı → etkin kapsam 13/13. Koşu №1'in TR birim bulgusu kontrata eklenip TC011 ile doğrulandı; timeout ve bozuk-yanıt simülasyonları eklendi (TC012–TC013). Koşu, mock'ta gerçek bir davranış hatası da yakaladı (oversized gövdede bağlantı koparma → drain+413 düzeltmesi). Rapor: `testsprite_tests/testsprite-mcp-test-report.md`.

## 14. Test ve Kalite Kapıları — Fazlar Arası Ortak Kurallar

Her fazın tamamlanmış sayılması için:

- Kod derlenmeli ve ilgili otomatik testler geçmelidir.
- Yeni kullanıcı metinleri TR/EN kaynaklarında bulunmalıdır.
- Loading, error, empty ve offline davranışları düşünülmelidir.
- Yeni veri toplama veya üçüncü taraf servis kullanımı gizlilik açısından değerlendirilmelidir.
- İlgili dokümantasyon ve ADR güncellenmelidir.
- Erişilebilirlik etkisi kontrol edilmelidir.
- Gizli bilgi source control'e girmemelidir.
- Ürün davranışı proje sahibi tarafından onaylanmalıdır.

## 15. Definition of Ready ve Definition of Done

### Definition of Ready

Bir geliştirme işi başlamadan önce:

- Kullanıcı değeri ve kapsamı açık olmalıdır.
- Kabul ölçütleri yazılmalıdır.
- UI işi ise wireframe/davranış onayı bulunmalıdır.
- API/veri bağımlılıkları ve hata durumları tanımlanmalıdır.
- Localization ve erişilebilirlik gereksinimleri belirlenmelidir.
- Bilinen gizlilik, maliyet veya yasal riskler kaydedilmelidir.

### Definition of Done

Bir geliştirme işi tamamlandığında:

- Kabul ölçütlerini karşılayan kod hazırlanmıştır.
- İlgili unit/UI/integration testleri eklenmiş ve geçmiştir.
- TR/EN kaynakları tamamdır; hard-coded kullanıcı metni yoktur.
- Erişilebilirlik, hata ve çevrimdışı durumları ele alınmıştır.
- Loglar ve veri akışı gizlilik politikasına uygundur.
- Dokümantasyon günceldir.
- Review bulguları kapatılmıştır.
- İlgili ekran veya davranış proje sahibi tarafından kabul edilmiştir.

## 16. Risk Kaydı ve Azaltma Planı

| Risk | Etki | Olasılık | Azaltma |
|---|---|---|---|
| Görselden malzeme tanıma doğruluğunun düşük olması | Yüksek | Orta | Hibrit pipeline, güven skoru, kullanıcı doğrulaması, pilot veri seti |
| Gemini maliyeti veya kota aşımı | Yüksek | Orta | Backend rate limit, cache, görsel küçültme, bütçe alarmı, model seçimi |
| API anahtarının mobil uygulamadan sızması | Yüksek | Orta | Anahtarı istemciye koymama, güvenli backend proxy, secret rotation |
| Market verisi için yasal/teknik sağlayıcı bulunamaması | Yüksek | Yüksek | Faz 6 öncesi keşif, feature flag, listeyi bağımsız yayınlama |
| Fiyatların eski veya paket bazında yanıltıcı olması | Yüksek | Orta | Güncellik zamanı, birim fiyat, stale politikası, kaynak gösterimi |
| UI onaylarının gecikmesi | Orta | Orta | Ekran bazlı küçük onaylar, mock data, haftalık demo |
| AI tarifinde alerjen/gıda güvenliği hatası | Yüksek | Orta | Guardrail, schema/domain validation, uyarı, test seti, kullanıcı tercihi |
| Kamera ve büyük bitmap kaynaklı OOM | Yüksek | Orta | Boyut sınırı, streaming/örneklemeli decode, profiler ve düşük cihaz testi |
| Play politikası veya target API değişikliği | Orta | Orta | Faz 7'de güncel politika kontrolü, erken internal test |
| Backend kesintisinin ana akışı durdurması | Yüksek | Orta | Timeout, retry sınırı, cache, kullanıcıya anlaşılır hata, izleme |
| Kapsamın MVP sırasında büyümesi | Orta | Yüksek | Faz onay kapıları, MVP dışı backlog, değişiklik etkisi analizi |

## 17. Ölçüm ve Ürün KPI Önerileri

Kesin hedef değerler alfa/beta verisiyle belirlenecektir:

- Kamera başlatma ve başarılı görsel yakalama oranı.
- Taramanın teknik başarı oranı ve p50/p95 süresi.
- Malzeme başına kullanıcı düzeltme/silme/ekleme oranı.
- Tarif üretim başarı ve schema doğrulama oranı.
- Tarif üretim p50/p95 gecikmesi ve başarılı istek başı maliyet.
- Tarif kaydetme ve alışveriş listesine ekleme oranı.
- Fiyat eşleştirme kapsama ve kullanıcı seçim oranı.
- Crash-free users, ANR oranı ve uygulama başlangıç süresi.
- 1/7/30 günlük geri dönüş; yalnız açık gizlilik politikasına uygun analitikle.

Analitik aracı seçimi ayrı onaya tabidir. Gereksiz kullanıcı takibi yapılmayacak; mümkün olan en az veri toplanacaktır.

## 18. Proje Yönetimi ve İletişim Modeli

- **Backlog:** Her faz; epic → user story → teknik görev → kabul ölçütü şeklinde ayrılır.
- **Çalışma ritmi:** Öneri olarak haftalık planlama, ara teknik kontrol ve haftalık demo/ürün onayı.
- **Önceliklendirme:** Kullanıcı değeri, risk azaltma, bağımlılık ve efor birlikte değerlendirilir.
- **Kararlar:** Mimari, veri sağlayıcı, gizlilik ve maliyet kararları ADR/karar günlüğünde tutulur.
- **Değişiklik yönetimi:** Yeni kapsam için süre, maliyet, gizlilik ve yayın etkisi yazılır; onay sonrası backlog'a alınır.
- **Git akışı:** Küçük odaklı değişiklikler, code review ve korunan ana dal. Branch/commit politikası ekip tercihiyle kesinleştirilir.
- **Demo verisi:** UI geliştirmesi gerçek API'ye bağımlı olmadan deterministik fake verilerle yürütülür.

## 19. Ana Karar Noktaları

Geliştirme sırasında aşağıdaki kararlar açık onay gerektirir:

1. Varsayılan dil, uygulama adı ve package kimliğinin kesin hali.
2. Tek modül veya başlangıçtan multi-module yaklaşımı.
3. Hilt, ağ istemcisi, serialization ve backend teknolojisi.
4. Gemini modeli, görsel işleme politikası, maliyet limiti ve veri saklama süresi.
5. Her ekranın wireframe'i ve görsel tasarımı.
6. Kullanıcı hesabı/senkronizasyonun MVP kapsamına girip girmemesi.
7. İlk ülke, şehir, market ve fiyat veri sağlayıcısı.
8. ~~Analitik/crash reporting aracı ve rıza modeli.~~ **Karara bağlandı** — ADR-0020: SDK yok, Play Console vitals, rıza adımı gerekmiyor. Analitik hâlâ açık.
9. Beta başarı eşikleri ve üretim rollout yüzdeleri.

## 20. Onay Sonrası İlk Uygulama Sırası

Bu yol haritası onaylandığında yalnızca **Faz 1** başlatılacaktır:

1. Mevcut Gradle/AGP/JDK uyumluluğunu doğrulama.
2. Kotlin ve Jetpack Compose temelini kurma.
3. Material 3 minimum uygulama kabuğunu oluşturma.
4. TR/EN string kaynaklarını ve locale yapılandırmasını ekleme.
5. Temel tema, test ve lint altyapısını kurma.
6. Faz 1 build/test sonuçlarını ve değişiklik özetini sunma.
7. Faz 2'ye geçmeden önce proje sahibi onayı alma.

---

## Proje Onayı

- [x] Yol haritası kapsamı onaylandı.
- [x] MVP kapsamı onaylandı.
- [x] Faz 1'in başlaması onaylandı.
- [x] UI/UX kararlarının ekran bazında ayrıca verileceği teyit edildi.

Onay tarihi: 14 Temmuz 2026  
Onaylayan: Proje sahibi  
Notlar: Faz 1 teknik hazırlıkları başlatıldı.
