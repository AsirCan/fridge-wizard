# ADR-0006 — Üretim Backend'i: Ktor, Monorepo Yerleşimi, Paylaşılan Modül ve Kimlik Doğrulama Modeli

- Durum: Kabul edildi
- Tarih: 31 Temmuz 2026
- Kapsam: Issue #1, ROADMAP §10.4.3 (Faz 4 — Güvenli API katmanı)
- Bağlam: Uygulama debug'da `qa/mock-backend/server.mjs` fikstürüne, release'te
  deterministik fake repository'ye bağlı. Gemini üretim anahtarı istemciye
  gömülemeyeceği için (ROADMAP §4 madde 4) gerçek AI özellikleri ancak güvenli
  bir backend-for-frontend ile açılabilir. #2, #3 ve #7 issue'larının üçü de
  gövdelerinde bu issue'yu bağımlılık olarak gösteriyor.

## Karar 1 — Üretim backend'i Kotlin/Ktor ile yazılacaktır

BFF, JVM üzerinde Kotlin/Ktor ile geliştirilir; Node/TypeScript prototipi
(`qa/mock-backend/server.mjs`) ürün kodu olarak terfi ettirilmez.

- Gerekçe: Bugün birim normalizasyon tablosu **iki yerde kopyalanmış** durumda —
  `MeasurementUnit.fromRaw` (Kotlin) ve `UNIT_ALIASES` (`server.mjs`). Mock'un
  kendi yorumu bunu kabul ediyor: *"Mirrors the Android client's
  MeasurementUnit.fromRaw table."* Bu ikizleme TestSprite koşu №1'de somut bir
  bulguya yol açtı (TR birimleri kontratta eksikti). Ortak dil, doğrulama
  kurallarının tek kaynaktan derlenmesini mümkün kılar; istemci/sunucu kayması
  derleyici hatasına dönüşür. ROADMAP §10.4.3 zaten Ktor'u öneriyor.
- Reddedilen seçenekler:
  - **Node/TypeScript (mock'u terfi ettirmek):** En hızlı yol ve kontratı
    TestSprite ile kanıtlanmış. Reddedildi: birim/doğrulama ikizlemesi kalıcı
    hale gelir ve repoya ikinci bir toolchain (npm, ayrı Dependabot ekosistemi,
    ayrı lint/test hattı) girer. Hız kazancı, kayma riskini karşılamıyor.
  - **Doğrudan Gemini SDK'sını istemciye gömmek:** ROADMAP §4 madde 4 ile
    çelişir; APK'dan çıkarılabilen üretim anahtarı kabul edilemez.
- Sonuç: Mock backend **QA fikstürü olarak yerinde kalır** (deterministik hata
  senaryoları ve TestSprite kontrat koşusu ona bağlı). Ktor servisi mock ile
  birebir aynı hata kodlarını ve doğrulama sınırlarını üretmek zorundadır;
  parite bir test yükümlülüğüdür, niyet beyanı değil.

## Karar 2 — Backend bu repoda `:backend` Gradle modülü olarak yaşayacaktır

Depo çok modüllü hale getirilir: `:app` (Android), `:backend` (Ktor/JVM) ve
ikisinin ortak kullandığı `:shared` (saf Kotlin/JVM).

- Gerekçe: CI, branch protection, Dependabot politikası, ADR disiplini ve
  `TEST_LOG.md` tek yerde kalır. Kod paylaşımı Gradle proje bağımlılığıyla
  doğal olur; ayrı repoda aynı şey yayınlanmış artefakt ve sürüm eşitleme
  yükü doğururdu. Tek kişilik ekipte ikinci bir süreç hattı net kayıptır.
- Reddedilen seçenekler:
  - **Ayrı repo:** Backend ve istemcinin bağımsız sürümlenmesi cazip; ancak
    ikinci CI/branch protection/Dependabot kurulumu ve paylaşılan kodun
    artefakt üzerinden taşınması gerekirdi. Bu ölçekte erken.
  - **Kod paylaşmadan tek repoda iki bağımsız modül:** İkizlemeyi çözmediği
    için Karar 1'in gerekçesini boşa çıkarır.
- Sonuç: `settings.gradle.kts` üç modül içerir. Android'e özgü bağımlılıklar
  `:shared` içine **giremez**; modül saf Kotlin/JVM kalır ve bu kısıt derleme
  zamanında kendini korur.

## Karar 3 — Paylaşılan sözleşme `:shared` modülünde tek kaynaktan tanımlanır

Ölçü birimleri ve serbest metin doğrulama kuralları gibi istemci ile sunucunun
**aynı cevabı vermek zorunda olduğu** mantık `:shared` modülüne taşınır.

- Gerekçe: Kaymanın yapısal olarak imkânsız hale gelmesi, disiplinle
  önlenmesinden üstündür. İlk taşınan `MeasurementUnit`'tir: saf Kotlin, hiç
  Android bağımlılığı yok ve bugün ikizlenmiş olan tam da bu tablo.
- Reddedilen seçenekler:
  - **Tüm domain modelini taşımak:** `Recipe`, `ShoppingListItem` gibi tipler
    istemci sunum ihtiyaçlarını taşıyor; sunucunun bunlara ihtiyacı yok.
    Gereksiz bağlaşım yaratacağı için reddedildi — `:shared` dar tutulur.
  - **Kuralları belgeye yazıp iki tarafta elle eşitlemek:** Bugünkü durum bu ve
    zaten bir QA bulgusu üretti.
- Sonuç: `:shared`'e giren her tip iki tarafın da sözleşmesi olur; değiştirmek
  hem istemciyi hem sunucuyu etkiler ve her ikisinin testleriyle doğrulanır.

## Karar 4 — İstemci kimliği Play Integrity ile doğrulanır, BFF kısa ömürlü token üretir

Statik API anahtarı üretimde kullanılmaz. İstemci, Play Integrity API'den aldığı
bütünlük belirtecini BFF'e sunar; BFF bunu doğrulayıp kısa ömürlü kendi
token'ını döner ve `/api/v1/*` çağrıları bu token ile yapılır.

- Gerekçe: APK'ya gömülen her sır çıkarılabilir; `X-API-Key: dev-mock-key`
  modeli fikstür için doğru, üretim için değildir. Play Integrity, kullanıcıdan
  hesap açmasını istemeden "bu istek gerçekten bizim uygulamamızdan geliyor"
  sinyalini verir. Asıl savunma yine de **kota ve rate limit**'tir: bütünlük
  doğrulaması maliyeti sınırlar, sıfırlamaz.
- Reddedilen seçenekler:
  - **Statik API anahtarı:** Tek satırlık çözüm ama APK'dan çıkarılır; anahtar
    sızdığında rotasyon tüm kurulu istemcileri kırar.
  - **Zorunlu kullanıcı hesabı (Firebase Auth vb.):** Güçlü kimlik verir ama
    ürün "aç ve kullan" vaadine sürtünme ekler ve KVKK/Data Safety yüzeyini
    kişisel veriyle genişletir. MVP için maliyeti faydasından yüksek.
    **(4 Eyl 2026 — ADR-0021 ile kısmen değiştirildi:** reddedilen şey *zorunlu*
    hesaptı ve o red **duruyor**. ADR-0021 **isteğe bağlı** Google girişi
    ekliyor; girişsiz kullanıcı tüm akışları kullanmaya devam ediyor. Düşen tek
    şey "uygulamada hesap kavramı yok" cümlesidir. Play Integrity hâlâ birincil
    istemci kimliğidir ve giriş onun yerine geçmez — ikisi ayrı sorulara cevap
    verir.**)
  - **Kimlik doğrulaması olmayan açık endpoint:** Gemini maliyeti doğrudan
    saldırı yüzeyi olur; değerlendirilmedi bile.
- Sonuç: Backend, bütünlük doğrulaması **kapalıyken de** çalışabilen bir
  yapılandırmayla gelir (yerel geliştirme ve kontrat testleri için); üretim
  profilinde zorunludur. Play Integrity entegrasyonu istemci tarafında issue #7
  kapsamındadır.

## Karar 5 — Hosting kararı ertelenmiştir; seçenekler burada karşılaştırılmıştır

Deploy hedefi bu ADR'de **seçilmemiştir**. Servis, hosting'e özgü hiçbir API'ye
bağlanmadan (yapılandırma ortam değişkeninden, port `PORT` değişkeninden)
geliştirilir; karar ayrı bir ADR ile verilir.

- Gerekçe: Hosting seçimi para taahhüdü ve p95 gecikme ölçümü gerektiriyor;
  ikisi de servis çalışır hale gelmeden anlamlı değil. Taşınabilir kalmak, bu
  kararı ucuza ertelemenin bedelidir ve bedeli düşüktür.
- Değerlendirilen seçenekler:

  | Seçenek | Artı | Eksi |
  |---|---|---|
  | Google Cloud Run | Sıfıra ölçeklenir (boşta maliyet yok); Gemini ile aynı faturalandırma/IAM | Soğuk başlangıç gecikmesi p95 hedefini etkileyebilir; JVM açılışı bunu büyütür |
  | Fly.io / Railway | Basit deploy, öngörülebilir düşük sabit ücret | Gemini için ayrı anahtar/kota yönetimi; sıfıra ölçeklenmezse boşta maliyet |
  | Kendi VPS'i | Tam kontrol, sabit maliyet | İşletim, TLS, yama ve izleme yükü tek kişilik ekipte orantısız |

- Sonuç: `:backend` modülü, hosting'e özgü bağımlılık **içermez**. Bu kısıt
  ihlal edilirse karar geri alınamaz hale gelir; kod incelemesinde gözetilir.
