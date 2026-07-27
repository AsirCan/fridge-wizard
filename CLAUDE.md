# CLAUDE.md — Buzdolabı Sihirbazı

Bu depoda çalışan her Claude oturumu için bağlayıcı kurallar. Süreçlerin tamamı
ayrı belgelerdedir; burada yalnızca **kolayca atlanan ve atlanınca pahalıya
patlayan** kurallar var.

| Konu | Tek kaynak |
|---|---|
| Branch modeli, commit biçimi, PR kontrol listesi | [`CONTRIBUTING.md`](CONTRIBUTING.md) |
| CI pipeline'ları, branch protection, Dependabot politikası | [`docs/ci-cd.md`](docs/ci-cd.md) |
| Test politikası ve sabitlenen sürüm tablosu | [`TEST_LOG.md`](TEST_LOG.md) |
| Mimari kararlar | [`docs/adr/`](docs/adr/) |

## Genel

- Depo dili Türkçe: kod yorumları, commit mesajları, PR açıklamaları ve belgeler Türkçe.
- Commit ve PR'lara Claude co-author / "Generated with" imzası **eklenmez**.
- Varsayılan dal `develop`; `main` ve `develop` korumalıdır, doğrudan push yapılmaz.
- Windows'ta wrapper `gradlew.bat`, bash/CI'da `./gradlew`.

## Bağımlılık güncellemeleri (Dependabot)

**Yeşil CI, Dependabot PR'ı için yeterli kanıt değildir.** `build-test-lint`
yalnız `testDebugUnitTest` + `lintDebug` + `assembleDebug` koşar. Aşağıdaki üç
şey CI'da hiç görünmez ve elle doğrulanır.

### 1. Toolchain PR'ı mı, sıradan kütüphane PR'ı mı?

Önce PR'ın hangi grubtan geldiğine değil, **içinde ne olduğuna** bak:

- İçinde `com.android.*`, `org.jetbrains.kotlin*`, `com.google.devtools.ksp*`
  veya Gradle wrapper varsa bu bir **toolchain** PR'ıdır — aşağıdaki tam
  prosedür uygulanır.
- Bunlar `minor-and-patch` PR'ında görünüyorsa **grup yapılandırması
  bozulmuştur**: merge etmeden önce `.github/dependabot.yml`'i düzelt.
  (27 Tem 2026'da tam olarak bu oldu — PR #42 AGP ve Kotlin'i sıradan bir
  kütüphane PR'ı gibi getirdi ve toolchain disiplinini atlattı.)

### 2. Toolchain PR'ında zorunlu iki ekstra kontrol

CI bunlara bakmaz:

- **`gradlew.bat assembleRelease`** — release'te `isMinifyEnabled` ve
  `isShrinkResources` açık. R8/shrinker kaynaklı kırılmalar **yalnız burada**
  görünür; CI sadece `assembleDebug` yapar.
- **Cihaz testleri** — `Device Tests` nightly'dir ve merge'i bloklamaz.
  Toolchain yükseltmesinde `workflow_dispatch` ile elle tetikle veya lokalde
  `gradlew.bat ciPixel8DebugAndroidTest` koş.

### 3. `libs.versions.toml`'da elle eşitlenecek girdiler

Dependabot bazı bağlı girdileri göremez:

| Girdi | Kural |
|---|---|
| `[versions] gradle` ↔ `gradle-wrapper.properties` | Dependabot yalnız `.properties`'i günceller; TOML'daki bilgi satırı elle eşitlenmezse belgeler yalan söyler. |
| `kotlin` ↔ Compose derleyici plugin'i | İkisi de `version.ref = "kotlin"` — tek girdi, ayrışamaz. |
| `kotlin` ↔ `ksp` | **Lockstep değildir.** KSP kendi hattında sürümlenir (ör. KSP 2.3.10, Kotlin 2.4.x'i destekler). Kotlin yükseldiğinde KSP'yi refleksle bump etme; [KSP release notlarından](https://github.com/google/ksp/releases) hedef Kotlin sürümünü **doğrula**. |
| `agp` ↔ `gradle` | AGP'nin gerektirdiği minimum Gradle sürümü sağlanmalı. |

### 4. Merge sonrası

- `TEST_LOG.md` → **"Ortam ve Sabitlenen Sürümler"** tablosunu güncelle.
  Dependabot bu tabloyu bilmez; her toolchain bump'ında elle güncellenir.
- Koşulan ve koşul(a)mayan testleri TEST_LOG disiplinine göre kaydet —
  koşulmamış test başarılı sayılmaz.

### 5. Major bump'lar

Grup dışıdır, ayrı PR'da gelir. **Changelog okunmadan merge edilmez**; özellikle
GitHub Action major'larında lisans/çalışma modeli değişebiliyor. Örnek:
`gradle/actions` v6, cache'i `gradle-actions-caching` adlı tescilli bileşene
taşıdı ve varsayılan yaptı — bu depo **private** olduğu için o bileşen "Free
Preview" kapsamında, ileride ücretli olabilir. Gerekirse
`cache-provider: basic` ile MIT lisanslı cache'e dönülür.
