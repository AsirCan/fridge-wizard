# CI/CD Pipeline (issue #5)

> Kuruluş: 19 Temmuz 2026. GitHub Actions tabanlı doğrulama, güvenlik taramaları ve dallanma korumalarının tek referansı.

## Workflow'lar

| Workflow | Dosya | Tetikleyici | İçerik |
|---|---|---|---|
| PR Validation | `.github/workflows/pr-validation.yml` | PR (develop/main) + push (develop/main) | `testDebugUnitTest` → `createDebugUnitTestCoverageReport` → `lintDebug` → `assembleDebug`; JDK 17 + Gradle cache; coverage raporu artefakt |
| Security Scan | `.github/workflows/security-scan.yml` | PR + push + haftalık cron (Pzt 06:17 UTC) + elle | gitleaks ile tam git geçmişi sır taraması |
| Device Tests | `.github/workflows/device-tests.yml` | Nightly cron (02:43 UTC) + elle | Gradle Managed Devices (`ciPixel8`, Pixel 8 / API 34 / aosp-atd) ile instrumented testler |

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

Sınır: GMD görevi QA mock backend'e bağlanmaz (dev kolaylığı görevleri yalnız `installDebug`/`connectedDebugAndroidTest`'i kablolar).

Bu sınıra 27 Tem 2026'da fiilen çarpıldı: `MainActivityTest.addIngredientAndGenerateRecipeEndToEnd` tarif üretimi için mock'a bağlanıyor ve GMD koşusunda 10 sn timeout ile patlıyordu. Çözüm olarak ağ gerektiren testler `@RequiresQaMockBackend` ile işaretlenir ve nightly workflow bunları `notAnnotation` argümanıyla dışlar; testler yerelde `connectedDebugAndroidTest` ile koşmaya devam eder. Mock'un CI'da başlatılıp GMD emülatörüne yönlendirilmesi (veya androidTest için Hilt ile deterministik fake enjekte edilmesi) hâlâ açık bir tasarım işidir.

## Release workflow'u — bilinçli olarak ertelendi

Tag'den imzalı AAB üreten workflow, keystore/parolaların GitHub Actions secrets'a taşınması ve `mapping.txt` arşivi **release signing prosedürüne bağlıdır** (issue #6). Signing kararı verilmeden CI'ya imzalama eklemek yarım/yanıltıcı olurdu; issue #6 kapanırken bu pipeline'a `release.yml` eklenecek.

## Sırlar

- Workflow'lar yalnız `GITHUB_TOKEN` kullanır; başka secret tanımlı değildir.
- Keystore, API anahtarı veya kişisel veri hiçbir workflow dosyasına, loga veya artefakta girmez (gitleaks bunu sürekli denetler).
