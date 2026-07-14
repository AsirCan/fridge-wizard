# Buzdolabı Sihirbazı

> Buzdolabındaki malzemeleri keşfetmeyi, doğrulamayı ve kişiselleştirilmiş tariflere dönüştürmeyi hedefleyen Android uygulaması.

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.3.10-7F52FF?logo=kotlin&logoColor=white)
![API](https://img.shields.io/badge/minSdk-24-blue)
![Target](https://img.shields.io/badge/targetSdk-37-blue)
![Status](https://img.shields.io/badge/status-active_development-orange)

**Buzdolabı Sihirbazı**, kullanıcının buzdolabını kamera veya galeriden taramasını, yapay zekâ tarafından bulunan malzemeleri doğrulamasını ve bu malzemelerden kişiselleştirilmiş tarifler üretmesini amaçlar. Uzun vadeli ürün kapsamı; çevrimdışı alışveriş listesi ile yasal ve sürdürülebilir veri kaynaklarına dayalı market fiyat karşılaştırmasını da içerir.

> [!WARNING]
> Proje aktif geliştirme aşamasındadır ve henüz üretim sürümü değildir. Mevcut uygulama, sabit yumurta ve domates girdisiyle **deterministik fake repository** üzerinden örnek tarif üreten Faz 2 mimari demosudur. Kamera, gerçek AI/backend, alışveriş listesi ve fiyat karşılaştırma henüz kullanıcıya açık değildir.

**Son doğrulanan proje durumu:** 14 Temmuz 2026  
**Ayrıntılı plan:** [`ROADMAP.md`](ROADMAP.md)  
**Test geçmişi:** [`TEST_LOG.md`](TEST_LOG.md)

## İçindekiler

- [Ürün vizyonu](#ürün-vizyonu)
- [Mevcut durum](#mevcut-durum)
- [Özellik matrisi](#özellik-matrisi)
- [Mevcut demo akışı](#mevcut-demo-akışı)
- [Mimari](#mimari)
- [Algoritmalar ve iş kuralları](#algoritmalar-ve-iş-kuralları)
- [Teknoloji yığını](#teknoloji-yığını)
- [Proje yapısı](#proje-yapısı)
- [Kurulum](#kurulum)
- [Build ve test](#build-ve-test)
- [QA mock backend](#qa-mock-backend)
- [Roadmap](#roadmap)
- [Üretime hazırlık kriterleri](#üretime-hazırlık-kriterleri)
- [Güvenlik ve gizlilik](#güvenlik-ve-gizlilik)
- [Kalite yaklaşımı](#kalite-yaklaşımı)
- [README bakım rehberi](#readme-bakım-rehberi)
- [Katkı ve lisans](#katkı-ve-lisans)

## Ürün vizyonu

Hedeflenen uçtan uca kullanıcı yolculuğu:

1. Kullanıcı kamera veya galeriden bir buzdolabı görseli sağlar.
2. Görsel, güvenli ve bellek kontrollü bir ön işleme hattından geçirilir.
3. Tanıma servisi malzeme adaylarını kaynak ve güven skorlarıyla döndürür.
4. Kullanıcı düşük güvenli sonuçları inceler; malzeme ekler, siler veya düzeltir.
5. Doğrulanmış malzemeler; dil, porsiyon, süre, mutfak, diyet ve alerjen tercihleriyle tarif motoruna gönderilir.
6. Yapılandırılmış tarif yanıtı şema ve domain kurallarına göre doğrulanır.
7. Kullanıcı tarifi kaydeder veya eksik malzemeleri çevrimdışı alışveriş listesine ekler.
8. Onaylı bir fiyat sağlayıcı varsa eşdeğer ürünler birim fiyat ve veri güncelliğiyle karşılaştırılır.

### Ürün ilkeleri

- **AI sonucu kesin bilgi değildir:** Malzeme tanıma sonuçları kullanıcı onayından geçer.
- **Gizlilik varsayılandır:** Görseller yalnız gerekli süre boyunca ve açık bilgilendirmeyle işlenir.
- **İstemcide üretim sırrı tutulmaz:** AI ve veri sağlayıcı anahtarları APK/AAB içine gömülmez.
- **Yapılandırılmış çıktı kullanılır:** Serbest AI metni yerine sürümlenmiş ve doğrulanabilir sözleşmeler tercih edilir.
- **Çevrimdışı dayanıklılık korunur:** Kaydedilmiş tarifler ve alışveriş listesi ağdan bağımsız çalışabilmelidir.
- **Yasal veri kullanılır:** Market fiyatları yalnız resmi, lisanslı veya açıkça izin verilmiş kaynaklardan alınır.
- **Erişilebilirlik temel gereksinimdir:** TR/EN, TalkBack, büyük yazı, kontrast ve dokunma hedefleri sonradan eklenen işler değildir.
- **Ölçülebilir kalite aranır:** Her faz test, kabul kriteri ve açık çıkış kapısıyla tamamlanır.

## Mevcut durum

Proje tek `:app` modülü içinde Clean Architecture paket sınırlarını kullanan, Kotlin ve Jetpack Compose tabanlı bir Android uygulamasıdır.

### Bugün çalışanlar

- Jetpack Compose ve Material 3 ile tek ekranlı uygulama kabuğu.
- Sistem tercihine uyumlu açık/koyu tema.
- Android kaynakları üzerinden Türkçe ve İngilizce yerelleştirme.
- `UiState` / `UiAction` / `UiEffect` tabanlı MVVM + MVI akışı.
- Sabit örnek malzemelerle deterministik fake tarif üretimi.
- Tarif isteği için istemci tarafı domain doğrulaması.
- Hilt tabanlı dependency injection.
- Room tabanlı kaydedilmiş tarif altyapısı; henüz UI'ya bağlı değil.
- DataStore tabanlı tarif dili tercihi; henüz aktif kullanıcı akışına bağlı değil.
- Retrofit/OkHttp tabanlı uzak tarif repository'si; hazır fakat varsayılan DI bağlaması fake repository'de.
- Yerelleştirilmiş uygulama hata modeli ve HTTP hata eşlemesi.
- JVM unit testleri, Compose/instrumented test iskeleti, lint ve coverage raporu.
- Gerçek AI kullanmayan, bağımlılıksız QA kontrat mock backend'i.

### Henüz çalışmayan veya eksik alanlar

- CameraX, Photo Picker ve çalışma zamanı kamera izni akışı.
- Görsel ön işleme ve gerçek malzeme tanıma.
- Güvenli üretim backend'i ve gerçek Gemini entegrasyonu.
- Kullanıcının malzeme, filtre, diyet veya alerjen girişi yapabileceği ekranlar.
- Navigation Compose tabanlı uçtan uca ekran akışı.
- Tarif kaydetme arayüzü ve kaydedilen tarifler ekranı.
- Çevrimdışı alışveriş listesi.
- Market ürünü eşleştirme ve fiyat karşılaştırma.
- Üretim API adresi, release signing, R8/resource shrinking ve Play Store dağıtım varlıkları.
- Fiziksel cihaz/emülatör üzerinde tamamlanmış instrumented test koşusu.

## Özellik matrisi

| Alan | Durum | Açıklama |
|---|---|---|
| Kotlin + Compose uygulama kabuğu | ✅ Hazır | Material 3, light/dark tema ve TR/EN kaynaklar aktif. |
| Clean Architecture + MVI | ✅ Hazır | Tek modül içinde paket sınırları, `StateFlow` ve effect channel kullanılıyor. |
| Domain doğrulaması | ✅ Hazır | Malzeme, porsiyon ve süre sınırları repository çağrısından önce doğrulanıyor. |
| Fake tarif üretimi | ✅ Hazır | Deterministik geliştirme demosu; gerçek AI değildir. |
| Room kaydedilmiş tarif altyapısı | 🧩 Altyapı hazır | DAO/repository/schema mevcut; UI ve kullanıcı akışına bağlı değil. |
| DataStore dil tercihi | 🧩 Altyapı hazır | Repository mevcut; ayarlar ekranı ve ViewModel bağlantısı eksik. |
| Uzak tarif API istemcisi | 🧩 Altyapı hazır | Retrofit repository ve hata eşleme testli; uygulamada fake bağlama aktif. |
| Kamera ve galeri | ⏳ Planlandı | Faz 3. |
| Malzeme tanıma | ⏳ Planlandı | ML Kit/Gemini görev paylaşımı ve kullanıcı doğrulaması Faz 3. |
| Gerçek AI tarif motoru | ⏳ Planlandı | Güvenli backend, şema doğrulama ve guardrail'ler Faz 4. |
| Tam UI ve navigasyon | ⏳ Planlandı | Faz 5; ekranlar ürün sahibi onayıyla tek tek tasarlanacak. |
| Alışveriş listesi | ⏳ Planlandı | Faz 6; Room ile çevrimdışı kullanım hedefleniyor. |
| Market fiyat karşılaştırma | ⚠️ Koşullu | Yasal ve sürdürülebilir sağlayıcı bulunursa Faz 6'da pilot. |
| Google Play yayını | ⏳ Planlandı | Faz 7; proje şu anda release-ready değildir. |

Durum açıklamaları:

- ✅ **Hazır:** Kod tabanında uygulanmış ve mevcut kapsamda doğrulanmış.
- 🧩 **Altyapı hazır:** Teknik katman mevcut, ancak kullanıcıya açık akış tamamlanmamış.
- ⏳ **Planlandı:** Yol haritasında var, henüz uygulanmamış.
- ⚠️ **Koşullu:** Teknik çalışmadan önce ürün, yasal uygunluk veya sağlayıcı kararı gerekiyor.

## Mevcut demo akışı

Mevcut uygulama açıldığında kullanıcı yalnızca örnek tarif üretme eylemini başlatabilir:

```mermaid
flowchart TD
    A[Compose demo ekranı] --> B[Örnek tarif üret]
    B --> C[RecipesViewModel]
    C --> D[Sabit yumurta ve domates isteği]
    D --> E[GenerateRecipeUseCase]
    E --> F{Domain doğrulaması}
    F -->|Geçersiz| G[Yerelleştirilmiş hata durumu]
    F -->|Geçerli| H[RecipeRepository]
    H --> I[FakeRecipeRepository]
    I --> J[Deterministik tarif]
    J --> K[RecipesUiState]
    K --> L[Loading / content / error UI]
```

> [!NOTE]
> `RemoteRecipeRepository` ve Room kalıcılık katmanı bu demo akışında kullanılmaz. Varsayılan `RecipeRepository` bağlaması bilerek fake tutulmuştur.

## Mimari

### Yaklaşım

- **UI:** Jetpack Compose + Material 3
- **Sunum:** MVVM tabanlı MVI / Unidirectional Data Flow
- **Domain:** Android framework'ünden bağımsız modeller, repository sözleşmeleri ve use-case'ler
- **Data:** Fake, Room ve Retrofit repository uygulamaları
- **DI:** Hilt + KSP
- **Asenkron akış:** Kotlin Coroutines, `StateFlow`, `Flow`, buffered `Channel`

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
    API -. Faz 4 .-> BFF[Güvenli production BFF]
    BFF -. planlandı .-> AI[Gemini / ML servisleri]
```

Bağımlılık yönü `presentation → domain ← data` şeklindedir. Domain katmanı Android veya DI framework'ü anotasyonlarına bağımlı değildir.

### MVI sözleşmesi

- `UiState`: Ekranın tek ve immutable durum modeli.
- `UiAction`: Kullanıcı veya sistem tarafından üretilen olay.
- `UiEffect`: Navigasyon, snackbar veya izin isteği gibi tek seferlik etki.
- `MviViewModel`: Action işleme, state azaltma ve effect yayınlama temeli.
- Compose ekranları iş kuralı çalıştırmaz; state gösterir ve action iletir.

### Mimari karar kayıtları

- [`ADR-0001 — Faz 2 mimari iskeleti`](docs/adr/0001-faz2-mimari-iskelet.md)
- [`ADR-0002 — Hilt, Room, DataStore ve ağ katmanı`](docs/adr/0002-hilt-room-datastore-network.md)

`ADR-0002`, `ADR-0001` içindeki geçici manuel DI kararının yerini alır.

## Algoritmalar ve iş kuralları

Bu bölümde **uygulanmış** algoritmalar ile üretim kalitesi için **planlanan** algoritmalar ayrı tutulur.

### Uygulanmış algoritmalar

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

#### 2. Ölçü birimi normalizasyonu

Kullanıcı/API girdisi kırpılır, küçük harfe çevrilir ve kanonik birime eşlenir. Örnekler:

| Yerel girdi | Kanonik değer |
|---|---|
| `bardak` | `cup` |
| `yemek kaşığı` | `tbsp` |
| `çay kaşığı` | `tsp` |
| `adet` | `piece` |
| `diş` | `clove` |

Bilinmeyen birimler tahmin edilmez; sessiz veri bozulmasını önlemek için `null` döndürülür.

#### 3. Düşük güvenli malzeme işareti

AI kaynaklı bir malzemenin güven skoru `0.6` altında olduğunda `isLowConfidence` değeri doğru olur. Domain kuralı hazırdır; kamera/tanıma ekranı henüz bu modeli kullanmamaktadır.

#### 4. Toplam tarif süresi

Domain modeli, uzaktan gelen toplam süre alanına körü körüne güvenmek yerine:

```text
totalTimeMinutes = prepTimeMinutes + cookTimeMinutes
```

hesabını kullanır.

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
| Diğer HTTP durumları | `AppError.Unknown` |

#### 6. Deterministik fake tarif üretimi

Fake repository; ilk malzemeyi ana malzeme kabul eder, girdiden kararlı bir tarif kimliği üretir, sabit gecikmeyle TR/EN tarif döndürür ve testlerin ağ veya AI maliyeti olmadan tekrarlanabilir kalmasını sağlar.

#### 7. Tarif kalıcılığı

Room katmanı tarifleri `upsert` ile saklar, kayıtları `savedAtEpochMillis` azalan sırasıyla yayınlar ve liste alanlarını JSON sütunlarında tutar. Room şeması migration testleri için `app/schemas/` altında sürüm kontrolündedir.

### Üretim kalitesi için planlanan algoritmalar

> [!IMPORTANT]
> Aşağıdaki maddeler tasarım hedefidir; tamamlanmış özellik olarak değerlendirilmemelidir. Her algoritma uygulandığında bu bölümde durum, ölçüm sonucu ve ilgili test bağlantısı güncellenmelidir.

#### Görsel işleme ve tarama

1. EXIF rotasyonunu düzelt.
2. Görseli en-boy oranını koruyarak servis limitine küçült.
3. Kontrollü kaliteyle sıkıştır ve bitmap belleğini sınırla.
4. Bulanıklık/karanlık kalite sinyallerini ölç.
5. İçerik hash'iyle aynı oturumdaki yinelenen çağrıları engelle.
6. ML Kit ön analizi ile backend multimodal sonucunu birleştir.
7. Adayları canonical ingredient kimliğine normalize et.
8. Düşük güvenli ve çelişkili sonuçları kullanıcı doğrulamasına yönlendir.
9. İşlem sonrasında geçici görseli saklama politikasına göre güvenli biçimde sil.

#### Yapılandırılmış AI tarifi

1. Yalnız kullanıcı tarafından doğrulanmış malzemeleri kabul et.
2. Girdiyi uzunluk, tip, locale, porsiyon ve süre sınırlarıyla doğrula.
3. Sürümlenmiş prompt ve JSON Schema kullan.
4. Yanıtı önce şema, sonra domain kurallarıyla doğrula.
5. Negatif miktar, bilinmeyen birim, eksik adım ve aşırı uzun yanıtı reddet.
6. Güvenli sınırlar içinde en fazla bir kontrollü repair/retry uygula.
7. Alerjen ve gıda güvenliği uyarılarını kullanıcıya görünür tut.
8. Model, prompt/schema sürümü, gecikme ve maliyet metriklerini kişisel veri içermeden kaydet.

#### Alışveriş listesi birleştirme

Planlanan birleştirme anahtarı:

```text
canonicalIngredientId + compatibleMeasurementDimension
```

Aynı boyuttaki birimler önce ortak tabana çevrilir (`kg → g`, `L → ml`), miktarlar toplanır ve okunabilir birime geri formatlanır. Boyutu uyuşmayan veya dönüşümü güvenli olmayan kalemler otomatik birleştirilmez; kullanıcı seçimine bırakılır.

#### Market ürünü eşleştirme ve fiyat karşılaştırma

Planlanan pipeline:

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

Karşılaştırmada kampanya koşulları, üyelik, teslimat, bölge, stok belirsizliği ve veri zamanı ayrıca gösterilir. Eski veya lisansı doğrulanmamış veri “güncel fiyat” olarak sunulmaz.

#### Cache ve dayanıklılık

- Tarifler için son başarılı sonucu yerel saklama.
- Fiyatlar için sağlayıcı koşullarına uygun cache-first veya stale-while-revalidate.
- Sınırlı exponential backoff, jitter ve iptal desteği.
- 429 durumunda `Retry-After` değerine uyma.
- Offline durumda tarif/kayıt/liste akışını koruma.
- Feature flag ile fiyat sağlayıcısını ana ürün akışından izole etme.

## Teknoloji yığını

| Katman | Teknoloji |
|---|---|
| Dil | Kotlin 2.3.10 |
| UI | Jetpack Compose, Material 3 |
| Mimari | Clean Architecture, MVVM, MVI/UDF |
| Asenkron | Kotlin Coroutines, Flow, StateFlow, Channel |
| Dependency injection | Hilt 2.60.1, KSP 2.3.10 |
| Yerel veri | Room 2.8.4 |
| Tercihler | DataStore Preferences 1.2.1 |
| Ağ | Retrofit 3.0.0, OkHttp 5.4.0 |
| JSON | kotlinx.serialization 1.11.0 |
| Test | JUnit 4, Coroutines Test, MockWebServer, AndroidX Test, Compose UI Test |
| Build | Gradle 9.4.1, AGP 9.2.1, Kotlin DSL, Version Catalog |
| Java | JDK 17 |
| Android | minSdk 24, targetSdk 37, compileSdk 37 |

Sabitlenmiş sürümlerin tamamı [`gradle/libs.versions.toml`](gradle/libs.versions.toml) içinde yönetilir.

## Proje yapısı

```text
BuzdolabiSihirbazi/
├── app/
│   ├── schemas/                 # Room şema geçmişi
│   └── src/
│       ├── main/
│       │   ├── java/com/fridgewizard/app/
│       │   │   ├── core/common/        # AppError, AppResult, dispatcher
│       │   │   ├── data/               # Room, DataStore, remote ve repository'ler
│       │   │   ├── di/                 # Hilt modülleri
│       │   │   ├── domain/             # Model, repository sözleşmesi, use-case
│       │   │   ├── presentation/       # MVI ve ekran ViewModel'leri
│       │   │   └── ui/theme/           # Material 3 tema temeli
│       │   └── res/                    # TR/EN kaynaklar ve Android kaynakları
│       ├── test/                        # JVM unit/repository testleri
│       └── androidTest/                 # Compose ve localization cihaz testleri
├── docs/adr/                    # Architecture Decision Records
├── qa/mock-backend/             # Ürün kodu olmayan kontrat QA fikstürü
├── testsprite_tests/             # TestSprite plan ve raporları
├── ROADMAP.md                    # Ayrıntılı ürün ve teslimat planı
├── TEST_LOG.md                   # Çalıştırılan testlerin tarihsel kaydı
└── README.md
```

## Kurulum

### Gereksinimler

- Android Studio'nun AGP `9.2.1` ile uyumlu bir sürümü
- JDK 17
- Android SDK Platform 37
- Android SDK Build Tools ve ADB
- Instrumented testler için API 24+ emülatör veya fiziksel cihaz
- İsteğe bağlı QA mock backend için Node.js 26

### Projeyi açma

1. Repository'yi klonlayın.
2. Android Studio'da proje kökünü açın.
3. Gradle JDK olarak JDK 17 seçin.
4. Android SDK Platform 37'nin kurulu olduğundan emin olun.
5. Gradle senkronizasyonunu tamamlayın.
6. `app` yapılandırmasını API 24+ emülatör veya cihazda çalıştırın.

`local.properties`, Android SDK yoluna özel yerel bir dosyadır ve Git'e eklenmez. Üretim sırrı veya API anahtarı repository'ye yazılmamalıdır.

### Komut satırından ilk doğrulama

Windows:

```bat
gradlew.bat testDebugUnitTest assembleDebug lintDebug
```

macOS/Linux:

```bash
./gradlew testDebugUnitTest assembleDebug lintDebug
```

Debug APK standart olarak `app/build/outputs/apk/debug/` altında üretilir.

## Build ve test

### Hızlı komutlar

| Amaç | Windows | macOS/Linux |
|---|---|---|
| Unit test | `gradlew.bat testDebugUnitTest` | `./gradlew testDebugUnitTest` |
| Debug APK | `gradlew.bat assembleDebug` | `./gradlew assembleDebug` |
| Android test APK | `gradlew.bat assembleDebugAndroidTest` | `./gradlew assembleDebugAndroidTest` |
| Lint | `gradlew.bat lintDebug` | `./gradlew lintDebug` |
| Unit coverage | `gradlew.bat createDebugUnitTestCoverageReport` | `./gradlew createDebugUnitTestCoverageReport` |
| Cihaz testleri | `gradlew.bat connectedDebugAndroidTest` | `./gradlew connectedDebugAndroidTest` |

Tam yerel doğrulama:

```bat
gradlew.bat testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug createDebugUnitTestCoverageReport
```

```bash
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug createDebugUnitTestCoverageReport
```

### Son kayıtlı kalite durumu

| Kontrol | Sonuç |
|---|---|
| JVM unit test | ✅ 35/35 |
| Debug build | ✅ Başarılı |
| Android test APK | ✅ Başarılı |
| Android Lint | ✅ 0 hata, 2 bilinçli araç sürümü uyarısı |
| Line coverage | %42,9 |
| Branch coverage | %44,0 |
| TestSprite kontrat testi | ✅ 10/10 |
| Instrumented localization test | ⚪ Derlendi, cihaz olmadığı için çalıştırılmadı |
| Compose UI test | ⚪ Derlendi, cihaz olmadığı için çalıştırılmadı |

Bu değerler geçmişte çalıştırılmış kontrollerden alınır; ayrıntılar ve komut kayıtları [`TEST_LOG.md`](TEST_LOG.md) içindedir. Çalıştırılmamış cihaz testleri başarılı kabul edilmez.

Coverage raporu:

```text
app/build/reports/coverage/test/debug/index.html
```

> [!NOTE]
> Toplam coverage; Hilt/Room tarafından üretilen ve cihaz gerektiren yolları da içerir. Tek başına toplam yüzde yerine kritik domain ve repository kurallarının kapsanması kalite ölçütü olarak kullanılır.

### Release durumu

Standart görevler `assembleRelease` ve `bundleRelease` olsa da mevcut release yapılandırması **üretime hazır değildir**:

- API adresi `https://api.invalid/` yer tutucusudur.
- Release optimizasyonu kapalıdır.
- İmzalama yapılandırması tanımlanmamıştır.
- R8/resource shrinking doğrulanmamıştır.
- Üretim backend'i ve auth akışı yoktur.

Bu eksikler tamamlanmadan oluşan release çıktıları dağıtılmamalıdır.

## QA mock backend

`qa/mock-backend/server.mjs`, gerçek backend gelmeden API sözleşmesini test etmek için kullanılan bağımlılıksız bir Node.js fikstürüdür. **Ürün backend'i değildir**, gerçek AI çağrısı yapmaz ve gerçek secret içermez.

Çalıştırma:

```bash
node qa/mock-backend/server.mjs
```

Servis `8090` portunu dinler:

| Metot | Endpoint | Amaç |
|---|---|---|
| `GET` | `/health` | Sağlık kontrolü |
| `POST` | `/api/v1/recipes/generate` | Yapılandırılmış fake tarif kontratı |
| `POST` | `/api/v1/ingredients/recognize` | Güven skorlu fake malzeme adayları |

`/api/v1/*` istekleri yalnız QA amacıyla `X-API-Key: dev-mock-key` başlığını bekler. Bu değer kasıtlı olarak açık bir mock anahtardır ve üretimde kullanılamaz.

Android emülatörü debug ortamında host makinedeki servise `http://10.0.2.2:8090/` ile erişecek şekilde yapılandırılmıştır. Ancak uygulamanın DI bağlaması şu anda fake repository kullandığından mock backend normal demo akışında çağrılmaz.

## Roadmap

Ayrıntılı iş paketleri, kabul ölçütleri, riskler ve çıkış kapıları için [`ROADMAP.md`](ROADMAP.md) esas alınır.

| Faz | Kapsam | Durum | Çıkış ölçütü |
|---:|---|---|---|
| 1 | Kotlin, Compose, Material 3, TR/EN, build temeli | ✅ Tamamlandı | Build, unit test ve lint temeli çalışıyor. |
| 2 | Clean Architecture, MVI, Hilt, Room, DataStore, network | ✅ Teknik olarak tamamlandı | 35 unit test ve mimari dikey dilim; teknik inceleme kapısı açık. |
| 3 | Kamera, galeri, ön işleme, malzeme tanıma | ⏳ Sıradaki | Kullanıcı onaylı malzeme listesi ve doğruluk ölçümü. |
| 4 | Güvenli backend ve AI tarif motoru | 🧩 Kısmi altyapı | Gerçek BFF, schema/domain doğrulama, güvenlik ve kalite eşikleri. |
| 5 | Design system, ekranlar ve navigasyon | 🧩 Başlangıç | Uçtan uca onaylı, erişilebilir MVP akışı. |
| 6 | Alışveriş listesi ve koşullu fiyat pilotu | ⏳ Planlandı | Offline liste; sağlayıcı varsa yasal ve güncel fiyat karşılaştırma. |
| 7 | Test, performans, güvenlik ve Play yayını | 🧩 Kalite temeli var | İmzalı AAB, pre-launch onayı ve go/no-go kararı. |

### Yakın dönem öncelikleri

- [ ] Kamera ve Photo Picker teknik yaklaşımını onayla.
- [ ] Görsel saklama/silme ve gizlilik politikasını kesinleştir.
- [ ] Malzeme tanıma API sözleşmesini gerçek backend hedefiyle netleştir.
- [ ] Düşük güvenli sonuçların kullanıcı doğrulama davranışını tasarla.
- [ ] Faz 3 doğruluk veri seti ve precision/recall ölçüm yöntemini oluştur.
- [ ] Instrumented ve Compose UI testlerini emülatör/fiziksel cihazda çalıştır.

### MVP dışında veya koşullu kapsam

- iOS ve web istemcileri.
- Sosyal ağ ve kullanıcılar arası tarif paylaşımı.
- Otomatik market siparişi veya ödeme.
- Geniş ülke/market kapsamı.
- Tıbbi beslenme tavsiyesi veya kalori doğruluğu garantisi.
- Görselden yüzde yüz doğru gramaj ya da son kullanma tarihi tespiti.
- Yasal veri sağlayıcı bulunamazsa fiyat karşılaştırma.

## Üretime hazırlık kriterleri

Aşağıdaki kontrol listesi tamamlanmadan proje “production-ready” olarak işaretlenmemelidir.

### Ürün

- [ ] Tarama → doğrulama → tarif → kaydetme/liste akışı uçtan uca çalışıyor.
- [ ] Tüm kritik loading, empty, error, offline ve permission durumları tasarlandı.
- [ ] TR/EN içerik ve kullanıcı güvenliği metinleri ürün sahibi tarafından onaylandı.
- [ ] Fiyat özelliği varsa sağlayıcı, ülke/market kapsamı ve veri güncellik politikası onaylandı.

### Backend ve AI

- [ ] Üretim BFF'i kimlik doğrulama, rate limit, quota ve secret yönetimi sağlıyor.
- [ ] APK/AAB içinde üretim API anahtarı bulunmadığı doğrulandı.
- [ ] Prompt ve JSON Schema sürümleniyor.
- [ ] Bozuk AI yanıtı, timeout, quota ve prompt-injection senaryoları test edildi.
- [ ] TR/EN altın veri setinde kalite, maliyet ve p95 gecikme eşikleri karşılandı.
- [ ] Alerjen ve gıda güvenliği riskleri için ürün metni ve guardrail'ler doğrulandı.

### Android kalite

- [ ] Unit, repository, Room migration, Compose UI ve navigation testleri geçiyor.
- [ ] Kamera/Photo Picker instrumented testleri gerçek cihazlarda çalışıyor.
- [ ] Kritik uçtan uca senaryolar blocker/critical hata olmadan geçiyor.
- [ ] Macrobenchmark ve Baseline Profile eklendi.
- [ ] Başlangıç, frame time, bellek, ağ ve batarya profillendi.
- [ ] Düşük/orta segment cihazlarda OOM, ANR ve rotasyon testleri tamamlandı.
- [ ] TalkBack, 48dp hedefler, büyük font, kontrast ve focus sırası doğrulandı.

### Güvenlik ve gizlilik

- [ ] Secret ve bağımlılık zafiyet taraması çalışıyor.
- [ ] Production cleartext trafiği kapalı.
- [ ] Görsel saklama/silme politikası uygulama davranışıyla aynı.
- [ ] Loglarda token, görsel, prompt veya kişisel veri bulunmuyor.
- [ ] Yedekleme ve yerel hassas veri politikası gözden geçirildi.
- [ ] Gizlilik politikası ve Play Data Safety formu gerçek veri akışını yansıtıyor.

### Release ve operasyon

- [ ] Production API URL'si ve ortam yönetimi tamamlandı.
- [ ] Release signing ve Play App Signing prosedürü hazır.
- [ ] R8, minification ve resource shrinking etkin ve testli.
- [ ] İmzalı release AAB smoke testten geçti.
- [ ] Store listing, ikon, feature graphic ve ekran görüntüleri hazır.
- [ ] Crash/ANR ve backend gözlemlenebilirliği gizlilik değerlendirmesiyle kuruldu.
- [ ] Rollout durdurma, feature flag ve incident sorumluluğu tanımlandı.
- [ ] Internal/closed testing ve Play pre-launch kritik bulguları tamamlandı.
- [ ] Yazılı go/no-go onayı alındı.

## Güvenlik ve gizlilik

- Üretim AI anahtarları Android istemcisine eklenmez; güvenli backend proxy kullanılır.
- `local.properties` ve yerel secret dosyaları Git dışında tutulur.
- QA anahtarı `dev-mock-key` yalnız yerel, deterministik kontrat fikstürüne aittir.
- Debug cleartext erişimi yalnız emülatörün yerel mock backend'e erişebilmesi içindir.
- Görsellerin kalıcı saklanması varsayılan değildir; politika Faz 3'te kullanıcıya açık biçimde kesinleştirilecektir.
- Analitik olaylarında görsel, ham prompt, tarif içeriği veya kişisel veri gönderilmemelidir.
- Market verisi scraping varsayımıyla alınmaz; kullanım hakkı belgelenmemiş fiyat üretimde gösterilmez.
- Bu uygulama tıbbi veya diyetetik tavsiye vermez; AI sonucu alerjen güvenliği garantisi değildir.

Güvenlik açığı bildirim süreci henüz tanımlanmamıştır. Repository herkese açılmadan veya beta başlamadan önce özel bildirim kanalı ve yanıt SLA'i bu bölüme eklenmelidir.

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
- İlgili unit/UI/integration testleri eklenmiş ve gerçekten çalıştırılmıştır.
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

Analitik aracı ve rıza modeli ayrı ürün/gizlilik onayı gerektirir.

## README bakım rehberi

> [!IMPORTANT]
> Bu README yaşayan bir proje belgesidir. Bir özellik tamamlandığında yalnız kodu değil, aşağıdaki ilgili alanları da aynı değişiklik içinde güncelleyin.

### Her özellik değişikliğinde

- [ ] Üstteki **son doğrulanan proje durumu** tarihini güncelle.
- [ ] **Mevcut durum** ve **özellik matrisi** içindeki durum etiketini değiştir.
- [ ] Kullanıcı/veri akışı değiştiyse Mermaid diyagramını güncelle.
- [ ] Yeni veya değişen iş kuralını **Algoritmalar** bölümüne ekle.
- [ ] Yeni bağımlılık veya SDK sürümünü **Teknoloji yığını** bölümüne yansıt.
- [ ] Yeni paket/modül varsa **Proje yapısı** bölümünü güncelle.
- [ ] Çalıştırılan testleri ve gerçek sonuçları `TEST_LOG.md` ile birlikte güncelle.
- [ ] Roadmap fazı ve yakın dönem checklist'ini güncelle.
- [ ] Güvenlik, gizlilik, maliyet veya yasal etkiyi belgeye ekle.
- [ ] Kullanıcıya açık ekran geldiyse gerçek ekran görüntülerini ekle.

### Özellikle güncellenecek yer tutucular

- **Faz 3 tamamlanınca:** Kamera/galeri ekran görüntüleri, izin matrisi, görsel pipeline ve doğruluk metrikleri.
- **Faz 4 tamamlanınca:** Production API kurulumu, auth modeli, OpenAPI bağlantısı, prompt/schema sürümü ve AI kalite sonuçları.
- **Faz 5 tamamlanınca:** Kullanıcı akış diyagramı, ekran kataloğu, navigasyon haritası ve erişilebilirlik sonuçları.
- **Faz 6 tamamlanınca:** Alışveriş birleştirme kuralları, sağlayıcı bilgisi, güncellik politikası ve fiyat formülü testleri.
- **Faz 7 tamamlanınca:** İmzalı AAB süreci, Play Store bağlantısı, release notes, destek/güvenlik kanalı ve production metrikleri.

Belge güncellenirken planlanan bir özellik “hazır” gibi yazılmamalı; `✅ Hazır`, `🧩 Altyapı hazır`, `⏳ Planlandı` ve `⚠️ Koşullu` ayrımı korunmalıdır.

## Katkı ve lisans

Proje geliştirme aşamasındadır; harici katkı süreci, branch politikası, code review sahipliği ve davranış kuralları henüz kesinleştirilmemiştir.

> [!CAUTION]
> Repository için henüz bir lisans dosyası tanımlanmamıştır. Açık kaynak kullanım, dağıtım veya türev eser hakları varsayılmamalıdır. Proje herkese açılmadan önce uygun lisans seçilip bu bölüm güncellenmelidir.

---

**Ürün adı:** Buzdolabı Sihirbazı / Fridge Wizard  
**Paket:** `com.fridgewizard.app`  
**Mevcut sürüm:** `1.0` (`versionCode 1`, geliştirme sürümü)  
**Platform:** Android 7.0+ (API 24+)
