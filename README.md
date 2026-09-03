# Buzdolabı Sihirbazı

> Buzdolabındaki malzemeleri keşfetmeyi, doğrulamayı ve kişiselleştirilmiş tariflere dönüştürmeyi hedefleyen Android uygulaması.

![Platform](https://img.shields.io/badge/platform-Android-3DDC84?logo=android&logoColor=white)
![Kotlin](https://img.shields.io/badge/Kotlin-2.4.10-7F52FF?logo=kotlin&logoColor=white)
![API](https://img.shields.io/badge/minSdk-24-blue)
![Target](https://img.shields.io/badge/targetSdk-37-blue)
![Status](https://img.shields.io/badge/status-active_development-orange)

**Buzdolabı Sihirbazı**, kullanıcının buzdolabını kamera veya galeriden taramasını, yapay zekâ tarafından bulunan malzemeleri doğrulamasını ve bu malzemelerden kişiselleştirilmiş tarifler üretmesini amaçlar. Uzun vadeli ürün kapsamı; çevrimdışı alışveriş listesi ile yasal ve sürdürülebilir veri kaynaklarına dayalı market fiyat karşılaştırmasını da içerir.

> [!WARNING]
> Proje aktif geliştirme aşamasındadır ve henüz mağazada yayınlanmış bir üretim sürümü yoktur. Uygulama içi akışlar (malzeme girişi, fotoğraftan tanıma, tarif üretimi, kaydetme, alışveriş listesi, ayarlar) uçtan uca çalışır ve testlidir; ancak tarif/tanıma **gerçek AI backend'ine değil** debug'da QA mock backend'ine, release'te deterministik fake repository'ye bağlıdır. Gerçek backend, üretim imzası ve Play yayını ürün sahibi kararlarını beklemektedir.

**Son doğrulanan proje durumu:** 18 Temmuz 2026  
**Ayrıntılı plan:** [`ROADMAP.md`](ROADMAP.md)  
**Test geçmişi:** [`TEST_LOG.md`](TEST_LOG.md)

## İçindekiler

- [Ürün vizyonu](#ürün-vizyonu)
- [Mevcut durum](#mevcut-durum)
- [Özellik matrisi](#özellik-matrisi)
- [Mevcut uygulama akışı](#mevcut-uygulama-akışı)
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

Proje Clean Architecture sınırlarını kullanan, Kotlin ve Jetpack Compose tabanlı bir Android uygulamasıdır. Uygulama kodu `:app` modülünde; alan modeli ve ortak yardımcılar Android'den bağımsız `:core:model` ve `:core:common` modüllerine ayrılmıştır (ADR-0017).

### Bugün çalışanlar

- Navigation Compose ile çok ekranlı uçtan uca akış: malzemeler → tarif → kaydedilenler/detay, alışveriş listesi, ayarlar, fotoğraftan tanıma.
- İlk açılış tanıtımı: değer önerisi, yapay zekâ doğrulama beklentisi ve gizlilik özeti; DataStore bayrağıyla bir kez gösterilir, Ayarlar'dan yeniden açılabilir.
- Malzeme yönetimi: ad/miktar/birim doğrulama, TR birim normalizasyonu, mükerrer ve sınır kontrolleri.
- Fotoğraftan malzeme tanıma akışı: Photo Picker, EXIF düzeltmeli ve bellek kontrollü görsel ön işleme, düşük güvenli adayların kullanıcı onayı (debug'da QA mock'a karşı çalışır). Sunucu tarafında gerçek Gemini multimodal tanıma ve kural tabanlı kanonik malzeme kimliği yazıldı (issue #3, [ADR-0019](docs/adr/0019-gorsel-tanima-stratejisi.md)); aynı fotoğraf oturum içinde ikinci kez ücretli çağrı üretmiyor.
- Tarif üretimi: debug'da gerçek HTTP (QA mock + tek kontrollü retry'lı dayanıklılık katmanı), release'te deterministik fake.
- Tarif kaydetme (Room, migration testli) ve kaydedilen tarifler/detay ekranları.
- Tarif geçmişi: her başarılı üretim otomatik kaydedilir (son 20), Kayıtlı/Geçmiş segmentiyle gezilir, geçmişten tek dokunuşla kalıcı kayda devredilir.
- Kayıtlılarda aksan/İ-ı duyarsız arama, kalp ikonlu favori işaretleme ve "yalnız favoriler" filtresi (yeniden kayıt favoriyi ezmez).
- Kayıtlı tarif detayında porsiyon ölçekleme: miktarlar birim güvenli yuvarlamayla oransal güncellenir, süreler bilinçli sabit kalır.
- Tarif paylaşma: üç ekrandan sistem paylaşım sayfasıyla yerelleştirilmiş düz metin dışa aktarımı (kayıtlı detayda ölçekli haliyle).
- Çevrimdışı alışveriş listesi: birim boyutuna göre güvenli birleştirme, işaretleme, tarif kaynağı takibi.
- DataStore tabanlı ayarlar: tarif dili tercihi, diyet çipleri ve alerjen listesi; tercihler her tarif isteğine otomatik yansır, tarifte rozet/uyarı olarak görünür.
- Sistem tercihine uyumlu açık/koyu tema; TR/EN yerelleştirme; TalkBack semantiği.
- İskelet (shimmer) yükleme ekranları: tarif üretimi, kayıtlı liste, alışveriş listesi ve tanıma ekranlarında spinner yerine gelecek içeriğin biçimi çizilir; kısa yüklemelerde hiç görünmez, sistem animasyonları kapalıysa shimmer durur.
- `UiState` / `UiAction` / `UiEffect` tabanlı MVVM + MVI, Hilt DI.
- Yerelleştirilmiş uygulama hata modeli ve HTTP hata eşlemesi.
- 192 JVM unit testi, emülatörde 13/13 instrumented test (19 Temmuz 2026: migration 1→2→3→4 + geçmiş DAO dahil), lint 0 hata, TestSprite kontrat kapsaması 13/13.
- R8 kod+kaynak küçültmeli, cleartext'i kapalı release build (yerel smoke'tan geçti).
- Gerçek AI kullanmayan, bağımlılıksız QA kontrat mock backend'i.

### Henüz çalışmayan veya eksik alanlar

- CameraX ile doğrudan kamera çekimi ve çalışma zamanı kamera izni akışı (mevcut akış izin gerektirmeyen Photo Picker kullanır).
- Gerçek Gemini entegrasyonunun **canlı doğrulaması**: tarif üretimi ve tanıma kod tarafında hazır ama LLM anahtarı olmadığı için hiç canlı çağrı koşulmadı; doğruluk ölçümü ve düşük güven eşiğinin doğrulanması anahtarı bekliyor.
- Market ürünü eşleştirme ve fiyat karşılaştırma (yasal veri sağlayıcı kararı bekliyor).
- Üretim API adresi, release signing anahtarları ve Play Store dağıtım varlıkları (ürün sahibi kararları).

## Özellik matrisi

| Alan | Durum | Açıklama |
|---|---|---|
| Kotlin + Compose uygulama kabuğu | ✅ Hazır | Material 3, light/dark tema ve TR/EN kaynaklar aktif. |
| Clean Architecture + MVI | ✅ Hazır | `:core:model` / `:core:common` ayrı modülde (derleyici sınırı), `:app` içindeki katmanlar kural testiyle korunuyor; `StateFlow` ve effect channel kullanılıyor. |
| Domain doğrulaması | ✅ Hazır | Malzeme, porsiyon ve süre sınırları repository çağrısından önce doğrulanıyor. |
| Malzeme yönetimi ekranı | ✅ Hazır | Ekle/sil, TR birim normalizasyonu, mükerrer ve sınır kontrolleri (21 unit test). |
| Tam UI ve navigasyon | ✅ Hazır | Navigation Compose type-safe rotalar; 7 ekran uçtan uca bağlı. |
| Tarif kaydetme + kaydedilenler | ✅ Hazır | Room v2, migration cihazda testli; liste/detay/silme akışları çalışır. |
| DataStore dil tercihi | ✅ Hazır | Ayarlar ekranı ve tarif dil önceliği (tercih → cihaz dili) aktif. |
| Diyet/alerjen tercihleri | ✅ Hazır | Kalıcı tercihler her isteğe yansır; tarifte rozet ve uyarı olarak görünür (Faz 6b F1). |
| Tarif geçmişi | ✅ Hazır | Son 20 üretim Room v3'te; Kayıtlı/Geçmiş segmenti ve geçmişten kaydetme (Faz 6b F2). |
| Kayıtlılarda arama + favori | ✅ Hazır | Aksan/İ-ı duyarsız arama, favori işaretleme ve filtre. Arama ve filtre SQL'de koşar, liste Paging 3 ile pencerelenir (Room v6, Faz 6b F3 + issue #34). |
| Porsiyon ölçekleme | ✅ Hazır | Detayda −/+ ile miktarlar birim güvenli oransal ölçeklenir; süreler sabit (Faz 6b F4). |
| Tarif paylaşma | ✅ Hazır | Üç ekrandan sistem paylaşım sayfasıyla yerelleştirilmiş metin dışa aktarımı (Faz 6b F5). |
| Alışveriş listesi | ✅ Hazır | Çevrimdışı, birim boyutuna göre güvenli birleştirme, tarif kaynağı takibi. |
| Galeri seçimi + malzeme tanıma akışı | ✅ Hazır | Photo Picker + EXIF/bellek kontrollü ön işleme + kullanıcı doğrulama; debug'da QA mock'a bağlı. |
| Uzak tarif API istemcisi | ✅ Hazır | Retrofit + tek kontrollü retry katmanı; debug'da gerçek HTTP ile sürekli doğrulanıyor. |
| Kamera (CameraX) çekimi | ⏳ Planlandı | Photo Picker mevcut; doğrudan kamera akışı ürün kararı sonrası. |
| Gerçek AI tarif/tanıma motoru | 🟡 Kod hazır, anahtar bekliyor | BFF tarafında gerçek Gemini entegrasyonu yazıldı: tarif üretimi (issue #2) ve **görsel tanıma** (issue #3, ADR-0019) — sürümlenmiş prompt, Structured Outputs, kural tabanlı kanonik malzeme kimliği, yanıt doğrulama ve onarım. LLM anahtarı tanımlanana kadar servis fikstüre düşer ve bunu **hata seviyesinde loglar**. Canlı çağrı henüz hiç koşulmadı; doğruluk ölçümü anahtar bekliyor. |
| Market fiyat karşılaştırma | ⚠️ Koşullu | Yasal ve sürdürülebilir sağlayıcı bulunursa Faz 6'da pilot. |
| Release sertleştirme (R8, cleartext) | ✅ Hazır | Kod+kaynak küçültme etkin, cleartext kapalı, temel akışlar R8 sonrası cihazda smoke'tan geçti. |

| İskelet yükleme ekranları | ✅ Hazır | Shimmer'lı yer tutucular + titreşim politikası (300 ms/500 ms); animasyon kapalıyken statik (Faz 5b D3a). |

| Onboarding + gizlilik özeti | ✅ Hazır | İlk açılışta 3 sayfalık tanıtım (DataStore bayrağı), atlanabilir; Ayarlar'dan yeniden açılır (Faz 6b F7). |

| Google Play yayını | ⏳ Planlandı | İmza anahtarları, mağaza varlıkları ve go/no-go ürün sahibi kararları. |

Durum açıklamaları:

- ✅ **Hazır:** Kod tabanında uygulanmış ve mevcut kapsamda doğrulanmış.
- 🧩 **Altyapı hazır:** Teknik katman mevcut, ancak kullanıcıya açık akış tamamlanmamış.
- ⏳ **Planlandı:** Yol haritasında var, henüz uygulanmamış.
- ⚠️ **Koşullu:** Teknik çalışmadan önce ürün, yasal uygunluk veya sağlayıcı kararı gerekiyor.

## Mevcut uygulama akışı

Uygulama ilk kurulumda tanıtımla, sonraki açılışlarda doğrudan malzeme yönetimi
ekranıyla başlar; buradan tüm akışlara ulaşılır:

```mermaid
flowchart TD
    S[İlk açılış: tanıtım + gizlilik özeti] -->|Atla / Başlayalım| A
    A[Malzemeler ekranı] -->|elle ekleme| B[Doğrulama + birim normalizasyonu]
    A -->|Fotoğraftan tanı| P[Photo Picker + görsel ön işleme]
    P --> Q[Tanıma adayları + kullanıcı onayı]
    Q --> A
    B --> C[Tarif iste]
    C --> D[GenerateRecipeUseCase]
    D --> E{Domain doğrulaması}
    E -->|Geçersiz| F[Yerelleştirilmiş hata]
    E -->|Geçerli| G[RecipeRepository]
    G -->|debug| H[Resilient + Remote → QA mock backend]
    G -->|release| I[Deterministik fake]
    H --> J[Tarif ekranı]
    I --> J
    J -->|otomatik| N[Room v4 - tarif geçmişi, son 20]
    J -->|Kaydet / Paylaş| K[Room v4 - kaydedilen tarifler]
    J -->|Eksikleri ekle| L[Room v4 - alışveriş listesi]
    N -->|Geçmiş segmenti| O[Geçmiş detayı → kaydet / paylaş]
    K -->|arama + favori filtre| P[Detay: porsiyon ölçekleme + paylaş]
    A --> M[Ayarlar: dil, diyet, alerjen - DataStore]
    M -->|Tanıtımı yeniden göster| S
```

> [!NOTE]
> Debug build QA mock backend'e gerçek HTTP ile bağlanır. Android Studio'da ▶ Run (`installDebug`) yeterlidir: mock backend ayakta değilse otomatik başlatılır ve `adb reverse tcp:8090 tcp:8090` otomatik kurulur (Node.js gerekir; bkz. [QA mock backend](#qa-mock-backend)). Release build gerçek backend gelene kadar bilinçli olarak deterministik fake repository kullanır (`USE_REMOTE_RECIPES=false`).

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

Room katmanı tarifleri `upsert` ile saklar, kayıtları `savedAtEpochMillis` azalan sırasıyla yayınlar ve liste alanlarını JSON sütunlarında tutar. Room şeması migration testleri için `app/schemas/` altında sürüm kontrolündedir. Yeniden kayıt, kullanıcının favori işaretini korur (`upsertPreservingFavorite`, tek transaction).

#### 8. Tarif geçmişi sınırı

Her başarılı üretim `recipe_history` tablosuna kimliğe göre upsert edilir ve aynı transaction'da en yeni **20** giriş dışındakiler silinir:

```sql
DELETE FROM recipe_history WHERE id NOT IN (
  SELECT id FROM recipe_history ORDER BY generatedAtEpochMillis DESC, id DESC LIMIT 20
)
```

Geçmiş bir kolaylıktır: kalıcılık hatası tarif akışını asla bozmaz; bozuk payload satırları gösterimde sessizce atlanır.

#### 9. Aramada Türkçe katlama

Kayıtlı tarif araması `SearchText.fold` ile normalize edilir: küçük harfe çevir (ROOT), NFD ayrıştır, birleşik aksan işaretlerini at, `ı → i`. Böylece `süt≈sut`, `İncir≈incir`, `Izgara≈ızgara` eşleşir. Katlama bilinçli olarak kayıplıdır; kullanıcılar aksansız yazabilir.

Katlanmış başlık, yazım anında `saved_recipes.searchableText` kolonuna denormalize edilir (Room v6, issue #34) ve arama `LIKE ... ESCAPE '\'` ile **SQL'de** koşar — liste hiçbir zaman tümüyle belleğe alınmaz. Katlama NFD ayrıştırma gerektirdiği için SQLite ifadesiyle üretilemez; v5→v6 migration'ı mevcut satırları okuyup aynı Kotlin fonksiyonunu uygulayarak doldurur, böylece davranış paritesi tek kaynaktan korunur. Kullanıcının yazdığı `%` ve `_` kaçırılır, aksi halde arama sessizce tüm listeyi döndürürdü.

#### 10. Porsiyon ölçekleme

```text
factor = hedefPorsiyon / orijinalPorsiyon   (hedef 1..12'ye sıkıştırılır)
```

Sayılabilir birimler (`adet`, `diş`, `dilim`, `demet`) 0,5 adımına, diğer miktarlar 2 ondalığa yuvarlanır; hiçbir miktar sıfıra düşmez; `null` miktarlar dokunulmadan kalır. Süreler ve adımlar ölçeklenmez (pişirme süresi porsiyonla doğrusal değildir) ve bu kullanıcıya not olarak gösterilir. Ölçekleme yalnız görünümdedir; Room kaydı değişmez.

#### 11. Paylaşım metni birleştirme

`RecipeShareText.build` başlık + porsiyon/süre satırı + açıklama + bölümleri (eldekiler, eksikler, adımlar, alerjen, güvenlik) boş olanları atlayarak tek düz metinde birleştirir; çıktı sondaki boşluklardan arındırılır ve ekrandaki dil/birim etiketleriyle birebir aynıdır.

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
| Dil | Kotlin 2.4.10 |
| UI | Jetpack Compose, Material 3 |
| Mimari | Clean Architecture, MVVM, MVI/UDF |
| Asenkron | Kotlin Coroutines, Flow, StateFlow, Channel |
| Dependency injection | Hilt 2.60.1, KSP 2.3.10 |
| Yerel veri | Room 2.8.4 |
| Tercihler | DataStore Preferences 1.2.1 |
| Ağ | Retrofit 3.0.0, OkHttp 5.4.0 |
| JSON | kotlinx.serialization 1.11.0 |
| Test | JUnit 4, Coroutines Test, MockWebServer, AndroidX Test, Compose UI Test |
| Build | Gradle 9.7.0, AGP 9.3.1, Kotlin DSL, Version Catalog, `build-logic` convention plugin'leri |
| Java | JDK 17 |
| Android | minSdk 24, targetSdk 37, compileSdk 37 |

Sabitlenmiş sürümlerin tamamı [`gradle/libs.versions.toml`](gradle/libs.versions.toml) içinde yönetilir.

## Proje yapısı

```text
BuzdolabiSihirbazi/
├── build-logic/                 # Convention plugin'leri (ADR-0017)
│   └── convention/              # fridgewizard.android.application / .jvm.library
├── app/
│   ├── schemas/                 # Room şema geçmişi
│   └── src/
│       ├── main/
│       │   ├── java/com/fridgewizard/app/
│       │   │   ├── data/               # Room, DataStore, remote ve repository'ler
│       │   │   ├── di/                 # Hilt modülleri
│       │   │   ├── domain/             # Repository sözleşmesi ve use-case'ler
│       │   │   ├── presentation/       # MVI ve ekran ViewModel'leri
│       │   │   └── ui/theme/           # Material 3 tema temeli
│       │   └── res/                    # TR/EN kaynaklar ve Android kaynakları
│       ├── test/                        # JVM unit/repository testleri
│       └── androidTest/                 # Compose ve localization cihaz testleri
├── core/
│   ├── model/                   # Alan modeli + saf hesaplar (Android'siz, ADR-0017)
│   └── common/                  # AppError, AppResult, dispatcher (Android'siz)
├── shared/                      # İstemci ↔ backend ortak sözleşmesi (ADR-0006)
├── backend/                     # Üretim BFF'i (Ktor)
├── docs/adr/                    # Architecture Decision Records
├── docs/design/                 # Tasarımcısız tasarım iş akışı (issue #31)
├── qa/mock-backend/             # Ürün kodu olmayan kontrat QA fikstürü
├── testsprite_tests/             # TestSprite plan ve raporları
├── ROADMAP.md                    # Ayrıntılı ürün ve teslimat planı
├── TEST_LOG.md                   # Çalıştırılan testlerin tarihsel kaydı
└── README.md
```

Katman sınırları iki ayrı mekanizmayla korunur (ADR-0017): `:core:*` modülleri
`:app`'i **göremez** (derleyici garantisi), `:app` içinde kalan katmanların yönü
ise `LayerDependencyTest` ile denetlenir — `presentation → data` gibi bir import
`build-test-lint`'i kırar.

## Kurulum

### Gereksinimler

- Android Studio Quail 2 (`2026.1.2`) veya üstü — AGP `9.3.1` bunu gerektirir;
  Quail 1 (`2026.1.1`) ve öncesi IDE sync'te "incompatible version of the
  Android Gradle plugin" hatası verir (komut satırı derlemesi etkilenmez)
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
6. `app` yapılandırmasını API 24+ emülatör veya cihazda ▶ Run ile çalıştırın — debug için QA mock backend ve `adb reverse` otomatik kurulur (Node.js gerekir).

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

Release build teknik olarak sertleştirilmiş ve doğrulanmıştır (17 Temmuz 2026):

- **R8 kod + kaynak küçültme etkin:** APK 13,8 MB (debug) → 1,85 MB; `mapping.txt` üretilir. Keep kuralları `app/proguard-rules.pro` (kotlinx-serialization, Retrofit imzaları).
- **Cleartext trafik kapalı:** Ana manifest `usesCleartextTraffic=false` (minSdk 24'te API 24–27 için de geçerli); yalnız debug overlay QA mock için açar. Release APK manifest'i `aapt2` ile doğrulandı.
- **R8 sonrası smoke geçti:** Debug anahtarıyla yerel imzalanan release APK emülatörde uçtan uca sürüldü — açılış → malzeme ekleme → tarif üretimi → Room'a kaydetme → alışveriş listesi; sıfır çökme.

Mağaza dağıtımı için hâlâ **ürün sahibi kararı bekleyenler**:

- API adresi `https://api.invalid/` yer tutucusudur. **Üretim BFF'i kod tarafında hazırdır** (issue #1): kimlik doğrulama, kota, payload sınırları, yapılandırılmış loglama, maliyet raporlama ve dağıtım pipeline'ı yazıldı ve test edildi. Eksik olan yalnız **sağlama**: Cloud projesi, Play Integrity servis hesabı ve bütçe alarmı ürün sahibinin hesabında oluşturulacak (adımlar [`task.md`](task.md)). Servis dağıtılana ve istemci ayağı (issue #7) tamamlanana kadar release bilinçli olarak fake repository kullanır.
- Kota sayacı için bir **Redis örneği** sağlanmalıdır (issue #82, ADR-0018). Sağlanmadığı sürece dağıtım tek örnekle çıkar (`max-instances=1`): paylaşılan sayaç olmadan yatay ölçekleme, etkin kotayı örnek sayısıyla çarpar ve kota bir maliyet kontrolü olduğu için bu doğrudan faturaya yazılır. Sağlayıcı seçimi ve doğrulama adımları: [`docs/backend-quota.md`](docs/backend-quota.md).
- Üretim upload key ve Play App Signing prosedürü tanımlanmıştır: [`docs/release-signing.md`](docs/release-signing.md).

Backend belgeleri: [ADR-0008 (kimlik doğrulama)](docs/adr/0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) ·
[ADR-0009 (dağıtım hedefi)](docs/adr/0009-backend-dagitim-hedefi.md) ·
[ADR-0018 (paylaşılan kota sayacı)](docs/adr/0018-paylasilan-kota-sayaci.md) ·
[API sözleşmesi](docs/api/openapi.yaml) ·
[sırlar ve rotasyon](docs/backend-secrets.md) ·
[kota işletimi](docs/backend-quota.md) ·
[izleme ve bütçe](docs/backend-monitoring.md)

Bu kararlar verilmeden oluşan release çıktıları mağazada dağıtılmamalıdır.

## QA mock backend

`qa/mock-backend/server.mjs`, gerçek backend gelmeden API sözleşmesini test etmek için kullanılan bağımlılıksız bir Node.js fikstürüdür. **Ürün backend'i değildir**, gerçek AI çağrısı yapmaz ve gerçek secret içermez.

Çalıştırma — normalde gerek yoktur: `installDebug` (Android Studio ▶ Run) ve `connectedDebugAndroidTest`, backend ayakta değilse **otomatik başlatır** (`startQaMockBackend`, log: `build/qa-mock-backend.log`) ve bağlı cihazlarda **`adb reverse`'ü otomatik kurar** (`adbReverseQaMock`). Önkoşulları elle kurmak için tek komut:

```bash
gradlew.bat devUp
```

Elle başlatma (isteğe bağlı):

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

Android istemcisi debug'da `http://localhost:8090/` adresine bağlanır; `adb reverse` ile bu port host makineye yönlenir (10.0.2.2 bazı emülatör ağ yığınlarında güvenilmez olduğu için bilinçli tercih). Bu yönlendirme `installDebug` sırasında otomatik kurulur.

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
- [ ] Kota sayacı paylaşılan bir depoda (`/health` → `quotaMode: shared`); yoksa `max-instances=1` (ADR-0018).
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
- [x] 48dp hedefler, etiketler ve büyük font: her PR'da otomatik denetleniyor (erişilebilirlik kapısı — ADR-0013, 9 Ağustos 2026).
- [x] Kontrast: marka paleti WCAG AA'ya karşı testle kilitlendi (9 Ağustos 2026).
- [ ] TalkBack ile uçtan uca yürüyüş ve focus sırası doğrulandı — **elle**, gerçek cihazda; kapı bunu ölçemez (issue #15).
- [x] Büyük ekran ve landscape: 14 ekran, 320dp'den 1280dp'ye 7 pencere profilinde her PR'da denetleniyor (adaptif kapı — ADR-0015, 11 Ağustos 2026).
- [ ] Kenar boşlukları (çentik, yan gezinme çubuğu) gerçek cihazda doğrulandı — Robolectric'te kenar boşlukları sıfırdır, kapı bunu ölçemez (issue #26).

### Güvenlik ve gizlilik

- [x] Secret taraması yapıldı (17 Temmuz 2026 el taraması; 19 Temmuz 2026'dan beri gitleaks CI'da her PR/push'ta ve haftalık zamanlanmış koşuyor — docs/ci-cd.md).
- [x] Bağımlılık zafiyet taraması CI'da sürekli çalışıyor (19 Temmuz 2026: Dependabot alerts etkin + haftalık `dependabot.yml` sürüm güncellemeleri — docs/ci-cd.md).
- [x] Production cleartext trafiği kapalı (17 Temmuz 2026; 12 Ağustos 2026'da politika `network_security_config.xml`'e taşındı ve testle sabitlendi — ADR-0016).
- [x] Sertifika pinning altyapısı kurulu: SPKI pin-set + zorunlu yedek pin + rotasyon runbook'u; adres yapılandırıldığında pinsiz üretim derlemesi **üretilemiyor** (12 Ağustos 2026, issue #37). Pin **değerleri** servis dağıtıldığında girilir (docs/pin-rotasyon-runbook.md § go-live).
- [x] Güvenlik açığı bildirim politikası tanımlı: kapsam, kanal, 72 saatlik ilk yanıt SLA'i, sorumlu ifşa ve müdahale runbook'u (14 Ağustos 2026, issue #20 — `SECURITY.md`).
- [ ] GitHub Private Vulnerability Reporting anahtarı açık — **depo herkese açılana kadar açılamaz**; özellik yalnız public depolarda var (issue #20, `SECURITY.md` § açılış kontrol listesi).
- [x] Görsel saklama/silme politikası uygulama davranışıyla aynı: politika "fotoğraf yalnız işlem süresince bellekte, saklanmıyor" diyor ve kod bunu yapıyor (30 Ağustos 2026, issue #9 — [`docs/gizlilik-politikasi.md`](docs/gizlilik-politikasi.md) § 3.2).
- [x] Loglarda token, görsel, prompt veya kişisel veri bulunmuyor (17 Temmuz 2026: uygulama kodunda hiç log çağrısı yok; mock yalnız metot+yol+durum loglar).
- [x] Yedekleme ve yerel hassas veri politikası gözden geçirildi (17 Temmuz 2026: açık allowlist — yalnız Room DB + DataStore tercihi; istemcide sır yok).
- [x] Gizlilik politikası metni TR/EN yazıldı ve **koda bağlandı**: `PrivacyPolicyClaimsTest` metindeki sayıların (geçmiş sınırı, önbellek boyutu, görsel kenarı), izin listesinin ve "analitik yok" taahhüdünün kodla uyumunu her koşuda denetler (30 Ağustos 2026, issue #9 — [`docs/gizlilik-politikasi.md`](docs/gizlilik-politikasi.md) / [`docs/privacy-policy.md`](docs/privacy-policy.md)).
- [ ] Gizlilik politikası **yayında**: künye alanları (`[VERİ SORUMLUSU]`, `[E-POSTA]`, `[TARİH]`, `[BARINDIRMA BÖLGESİ]`) dolduruldu, herkese açık kalıcı URL alındı ve Play Console'a girildi (issue #9, #8).
- [ ] Uygulama içinden politikaya tek dokunuşla erişim — URL alınana kadar bağlanamaz (issue #9).
- [ ] Play Data Safety formu politikayla çapraz kontrol edildi (issue #8).

### Release ve operasyon

- [ ] Production API URL'si ve ortam yönetimi tamamlandı.
- [x] Release signing ve Play App Signing prosedürü hazır (8 Ağustos 2026; docs/release-signing.md).
- [x] R8, minification ve resource shrinking etkin ve testli (17 Temmuz 2026; cihazda smoke doğrulaması TEST_LOG'da).
- [ ] İmzalı release AAB smoke testten geçti.
- [ ] Store listing, ikon, feature graphic ve ekran görüntüleri hazır. **Metinler ve ekran görüntüleri hazır** (3 Eylül 2026; docs/store-listing.md; `StoreScreenshotGenerator` telefon + 7"/10" tablet × TR/EN üretiyor, boyutlar `StoreAssetSpecTest` ile Play kurallarına karşı denetleniyor). Kalan: 512×512 ikon PNG'si, 1024×500 öne çıkan görsel ve uygulama adı çakışma taraması — ürün sahibinde.
- [x] Crash/ANR ve backend gözlemlenebilirliği gizlilik değerlendirmesiyle **karara bağlandı** (2 Eylül 2026; ADR-0020, docs/rollout-izleme.md). Araç SDK'sız: Play Console vitals. Kalan tek adım ürün sahibinde: internal testing kanalında vitals doğrulama koşusu.
- [x] Rollout durdurma, feature flag ve incident sorumluluğu **yazılı** (2 Eylül 2026; docs/yayin-kanallari.md § "Durdurma ve geri dönüş", docs/rollout-izleme.md § "Geri alma tetikleyicileri", SECURITY.md).
- [ ] Internal/closed testing ve Play pre-launch kritik bulguları tamamlandı.
- [ ] Yazılı go/no-go onayı alındı (şablon hazır: docs/yayin-kanallari.md § "Go/No-Go karar şablonu").

## Güvenlik ve gizlilik

- Üretim AI anahtarları Android istemcisine eklenmez; güvenli backend proxy kullanılır.
- `local.properties` ve yerel secret dosyaları Git dışında tutulur.
- QA anahtarı `dev-mock-key` yalnız yerel, deterministik kontrat fikstürüne aittir.
- Ağ güvenliği politikası tek dosyada toplanır: `network_security_config.xml` varyant başına build zamanında üretilir (ADR-0016). Cleartext her ortamda kapalıdır; debug'da yalnız `localhost` ve `127.0.0.1` muaftır — QA mock backend içindir, tüm konaklara değil.
- Üretim/staging trafiği sunucunun açık anahtarına (SPKI) pinlenir. Pinler kaynak kodda tutulmaz; adresler gibi `local.properties` ya da ortam değişkeninden gelir ve **en az bir çevrimdışı yedek pin** ile `expiration` tarihi zorunludur. Rotasyon ve acil kilitlenme prosedürü: [`docs/pin-rotasyon-runbook.md`](docs/pin-rotasyon-runbook.md).
- Pin doğrulaması başarısız olursa istek **yeniden denenmez** ve kullanıcıya ham SSL istisnası değil, ayrı bir "güvenli bağlantı doğrulanamadı" mesajı gösterilir.
- Görsellerin kalıcı saklanması varsayılan değildir; politika Faz 3'te kullanıcıya açık biçimde kesinleştirilecektir.
- Analitik olaylarında görsel, ham prompt, tarif içeriği veya kişisel veri gönderilmemelidir.
- Market verisi scraping varsayımıyla alınmaz; kullanım hakkı belgelenmemiş fiyat üretimde gösterilmez.
- Bu uygulama tıbbi veya diyetetik tavsiye vermez; AI sonucu alerjen güvenliği garantisi değildir.
- Ayarlar → **Verileri yönet** ile tüm yerel kullanıcı verisi (kayıtlı tarifler, geçmiş, alışveriş listesi, tercihler) geri alınamazlık uyarılı onayla tek işlemde silinebilir (issue #18).

### Güvenlik açığı bildirimi

Bir güvenlik açığı bulduysanız **herkese açık issue açmayın**. Bildirim
[GitHub Private Vulnerability Reporting](https://github.com/AsirCan/fridge-wizard/security/advisories/new)
üzerinden yapılır; rapor yalnız depo sahiplerine görünür. (Depo şu an
`private`; bu özellik yalnız public depolarda etkinleştirilebildiği için
anahtar depo herkese açıldığında açılır — `SECURITY.md` § açılış kontrol
listesi.)

Kapsam, desteklenen sürümler, yanıt SLA'i (72 saat içinde ilk yanıt) ve
sorumlu ifşa politikası: **[`SECURITY.md`](SECURITY.md)** (issue #20, 14 Ağustos 2026).
Bir bulgu geldiğinde izlenen operasyonel adımlar — yayılmayı durdurma, özel
çatalda düzeltme, hotfix sürümü ve ifşa —
[`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md)
belgesindedir.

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

### CI/CD

GitHub Actions üç workflow koşar (19 Temmuz 2026'dan beri; ayrıntı ve branch protection kuralları için tek kaynak: [docs/ci-cd.md](docs/ci-cd.md)):

- **PR Validation** — her PR ve develop/main push'unda `testDebugUnitTest` + coverage raporu + `lintDebug` + `assembleDebug`; kırmızı pipeline merge'i engeller.
- **Security Scan** — gitleaks sır taraması (PR + push + haftalık zamanlanmış); bağımlılık zafiyetleri Dependabot ile izlenir.
- **Device Tests** — nightly Gradle Managed Devices instrumented koşusu (`ciPixel8DebugAndroidTest`).

İmzalı release AAB üreten workflow release signing prosedürüne (issue #6) ertelendi.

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

Crash/ANR izleme aracı karara bağlandı: SDK yok, Play Console vitals (ADR-0020) — rıza adımı gerekmiyor, Data Safety beyanına yeni veri türü eklenmiyor. **Analitik** aracı hâlâ ayrı ürün/gizlilik onayı gerektirir.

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

Branch politikası, commit biçimi, PR süreci ve code review sahipliği tanımlıdır — tek kaynak: **[CONTRIBUTING.md](CONTRIBUTING.md)**.

| Süreç | Kaynak |
|---|---|
| Branch modeli ve günlük akış | [CONTRIBUTING.md](CONTRIBUTING.md) |
| Issue şablonları (hata / özellik / teknik borç) | [`.github/ISSUE_TEMPLATE/`](.github/ISSUE_TEMPLATE/) |
| PR şablonu ve kontrol listesi | [`.github/pull_request_template.md`](.github/pull_request_template.md) |
| Review sahipliği | [`.github/CODEOWNERS`](.github/CODEOWNERS) |
| Mimari karar süreci (ADR) | [`docs/adr/README.md`](docs/adr/README.md) |
| Güvenlik açığı bildirimi ve müdahale | [`SECURITY.md`](SECURITY.md) · [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md) |

`main` ve `develop` korumalıdır: doğrudan push kapalı, PR + yeşil CI (`build-test-lint`, `gitleaks`) zorunludur.

> [!NOTE]
> Proje geliştirme aşamasındadır; **harici** katkı henüz alınmamaktadır. Güvenlik açığı bildirim süreci tanımlıdır ([`SECURITY.md`](SECURITY.md), issue #20); davranış kuralları (Code of Conduct) repo herkese açılmadan önce eklenecektir.

> [!NOTE]
> Proje kodları **MIT Lisansı** ile sunulmaktadır. İzin verilen kullanım şartları için projedeki [`LICENSE`](LICENSE) dosyasına bakabilirsiniz. Kullanılan üçüncü parti açık kaynaklı kütüphaneler ve lisanslarına uygulama içindeki **Ayarlar → Açık kaynak lisanslarını göster** menüsünden ulaşabilirsiniz.

Bağımlılık ve varlık lisanslarının denetimi [`docs/licenses.md`](docs/licenses.md) belgesindedir: APK'ya giren 170 kütüphanenin tamamı izin verici lisanslıdır (Apache-2.0 / MIT / BSD-3-Clause), copyleft bağımlılık yoktur. Denetim tek seferlik değildir — izin verilen lisans listesi dışında bir bağımlılık eklenirse derleme kırılır.

---

**Ürün adı:** Buzdolabı Sihirbazı / Fridge Wizard  
**Paket:** `com.fridgewizard.app`  
**Mevcut sürüm:** `1.0` (`versionCode 1`, geliştirme sürümü)  
**Platform:** Android 7.0+ (API 24+)
