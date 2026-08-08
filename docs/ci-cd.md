# CI/CD Pipeline (issue #5)

> Kuruluş: 19 Temmuz 2026. GitHub Actions tabanlı doğrulama, güvenlik taramaları ve dallanma korumalarının tek referansı.

## Workflow'lar

| Workflow | Dosya | Tetikleyici | İçerik |
|---|---|---|---|
| PR Validation | `.github/workflows/pr-validation.yml` | PR (develop/main) + push (develop/main) | `testDebugUnitTest` → `createDebugUnitTestCoverageReport` → `lintDebug` → `assembleDebug`; JDK 17 + Gradle cache; coverage raporu artefakt |
| Security Scan | `.github/workflows/security-scan.yml` | PR + push + haftalık cron (Pzt 06:17 UTC) + elle | gitleaks ile tam git geçmişi sır taraması |
| Device Tests | `.github/workflows/device-tests.yml` | Nightly cron (02:43 UTC) + elle | Gradle Managed Devices (`ciPixel8`, Pixel 8 / API 34 / aosp-atd) ile instrumented testler |
| Release | `.github/workflows/release.yml` | Tag push (`v*`) | Unit test + lint → `bundleRelease` (imzalı AAB) + `assembleRelease` (imzalı APK) → `mapping.txt` → GitHub Release |

## Merge engeli (branch protection)

- **`main`**: yalnız PR ile güncellenir (doğrudan push kapalı, admin dahil); required check'ler: `build-test-lint`, `gitleaks`; force-push ve silme kapalı.
- **`develop`**: required check'ler `build-test-lint`, `gitleaks` — kırmızı pipeline PR merge'ini engeller. Admin bypass açık (solo geliştirme akışını kilitlememek için) fakat uyarı gösterilir.
- Required check adları workflow **job adlarıdır**. Job adını değiştirirsen branch protection ayarını da güncelle; aksi halde PR'lar süresiz "beklemede" kalır.

Kurulum API ile yapıldı (tekrar gerekirse):

```bash
gh api -X PUT repos/AsirCan/fridge-wizard/branches/main/protection \
  --input docs/ci/branch-protection-main.json
gh api -X PUT repos/AsirCan/fridge-wizard/branches/develop/protection \
  --input docs/ci/branch-protection-develop.json
```

## Bağımlılık zafiyet taraması ve güncelleme politikası

- **Dependabot alerts** repo ayarında etkin: bilinen CVE'li bağımlılık görünür uyarı üretir.
- **Sürüm güncellemeleri** (`.github/dependabot.yml`): haftalık, Pazartesi.
  - `build-toolchain` grubu — AGP, Kotlin, KSP ve Gradle wrapper birlikte tek PR'da gelir; bunlar minör sürümde bile davranış değiştirebildiğinden PR'da `TEST_LOG.md` disiplinine uyulur, `assembleRelease` (R8) ve cihaz testi de koşulur.
  - `minor-and-patch` grubu — kalan kütüphanelerin minör/patch'leri tek PR'da toplanır. Toolchain paketleri bu gruptan `exclude-patterns` ile **açıkça dışlanmıştır**: 27 Tem 2026'da yalnız grup sırasına güvenildiği için AGP ve Kotlin bu PR'dan sızmış ve toolchain disiplinini atlatmıştı (PR #42).
  - Major güncellemeler grup dışıdır; ayrı PR'da, changelog okunarak elle değerlendirilir.
- Her Dependabot PR'ı normal PR doğrulama pipeline'ından geçer; kırmızıysa merge edilmez. Yeşil pipeline tek başına yeterli değildir — pipeline `assembleRelease` ve cihaz testi koşmaz; toolchain PR'larında bu ikisi elle doğrulanır (bkz. [`CLAUDE.md`](../CLAUDE.md)).

## Cihaz testleri

Nightly workflow `ciPixel8DebugAndroidTest` koşar (GMD, KVM etkin ubuntu runner). PR pipeline'ına bilerek bağlanmadı: emülatör koşusu uzun/kırılgan olabilir, merge'i bloklamamalı. Cihaz davranışı değiştiren PR'larda workflow elle tetiklenir (`workflow_dispatch`) veya yerelde `gradlew.bat ciPixel8DebugAndroidTest` koşulur.

Ağ gerektiren instrumented testler (issue #48): tarif backend'i **cihazın içinde** MockWebServer ile ayağa kaldırılır. Instrumentation testleri uygulamayla aynı süreçte koştuğu için, debug varyantının derlendiği `API_BASE_URL = http://localhost:8090/` adresine bağlanan MockWebServer uygulamanın isteklerini doğrudan karşılar — host'ta sunucuya ve `adb reverse`'e gerek kalmaz. Test yerelde ve GMD'de aynı şekilde koşar.

Bu yüzden `adb reverse` yalnız `installDebug`'a bağlıdır (elle çalıştırma kolaylığı); `connectedDebugAndroidTest`'e bilerek bağlanmaz, çünkü cihaz tarafında 8090'ı tutup MockWebServer'ı engellerdi.

## Release workflow'u

`release.yml`: `v*` kalıbında git tag push'u tetikler (issue #6). Keystore, GitHub Actions secrets'tan base64 decode ile alınır; imzalı AAB + APK + `mapping.txt` GitHub Release'e yüklenir. Detaylı prosedür: [`docs/release-signing.md`](release-signing.md).

### Gerekli GitHub Actions secrets

| Secret | İçerik |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Upload keystore'un base64 kodlanmış hali |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore parolası |
| `RELEASE_KEY_ALIAS` | Anahtar alias'ı (ör. `upload`) |
| `RELEASE_KEY_PASSWORD` | Anahtar parolası |

## Sırlar

- **PR Validation / Device Tests / Security Scan:** Yalnız `GITHUB_TOKEN`; başka secret tanımlı değildir.
- **Release:** `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` — yalnız tag push'unda kullanılır.
- Keystore base64'ü CI'da geçici dosyaya decode edilir ve iş bitince silinir (`rm -f`). Log'a parola veya keystore içeriği yansımaz.
- Gitleaks sürekli tarar; yanlışlıkla commit'lenen sır yakalanır.

