# CI/CD Pipeline (issue #5)

> Kuruluş: 19 Temmuz 2026. GitHub Actions tabanlı doğrulama, güvenlik taramaları ve dallanma korumalarının tek referansı.

## Workflow'lar

| Workflow | Dosya | Tetikleyici | İçerik |
|---|---|---|---|
| PR Validation | `.github/workflows/pr-validation.yml` | Her PR + develop/main push'u (yalnız Gradle önbellek anahtarı dosyaları değiştiyse, [aşağısı](#merge-sonrası-push-koşusu)) + elle | `testDebugUnitTest` → `createDebugUnitTestCoverageReport` → `verifyRoborazziDebug` → `lintDebug` → `assembleDebug`; JDK 17 + Gradle cache; coverage raporu ve görsel farklar artefakt |
| Security Scan | `.github/workflows/security-scan.yml` | PR + push + haftalık cron (Pzt 06:17 UTC) + elle | gitleaks ile tam git geçmişi sır taraması |
| Device Tests | `.github/workflows/device-tests.yml` | Nightly cron (02:43 UTC) + elle | Gradle Managed Devices ile instrumented testler; nightly `ciPixel8`, elle tetiklemede `gradle_task` girdisiyle büyük ekran matrisi (`ciPixelTablet`, `ciPixelFold`) |
| Release | `.github/workflows/release.yml` | Tag push (`v*`) | Tag ↔ versionName kontrolü → unit test + lint → `bundleRelease` + `assembleRelease` (imzalı, `requireReleaseSigning` + `requireProductionConfig`) → imza doğrulama (AAB: jarsigner, APK: apksigner) → `mapping.txt` private artefakt → GitHub Release |
| Backend Deploy | `.github/workflows/backend-deploy.yml` | `develop` push (`backend/**`, `shared/**`) → staging; elle → staging veya production | `:shared:test` + `:backend:test` → imaj derleme (`verify`, gönderme yok) → imaj derle+push → Cloud Run (ADR-0009) → iki smoke test (`/health` ve "korumasız istek 401/403 alıyor mu") |
| Backend Image | `.github/workflows/backend-image.yml` | PR — yalnız `backend/**`, `shared/**`, `build-logic/**`, `gradle/**`, kök derleme dosyaları, `.dockerignore` ve workflow dosyası (path filtresi) | `docker build -f backend/Dockerfile` — imaj hiçbir yere gönderilmez. **Required check değildir** (aşağısı) |

> [!NOTE]
> Production'a **otomatik dağıtım yoktur**: para harcayan ve kullanıcıya
> dokunan bir adım insan onayı olmadan tetiklenmemeli. `workflow_dispatch` ile
> ortam seçilerek koşulur.

## Merge engeli (branch protection)

- **`main`**: yalnız PR ile güncellenir (doğrudan push kapalı, admin dahil); required check'ler: `build-test-lint`, `gitleaks`; force-push ve silme kapalı.
- **`develop`**: required check'ler `build-test-lint`, `gitleaks` — kırmızı pipeline PR merge'ini engeller. Admin bypass açık (solo geliştirme akışını kilitlememek için) fakat uyarı gösterilir.
- Required check adları workflow **job adlarıdır**. Job adını değiştirirsen branch protection ayarını da güncelle; aksi halde PR'lar süresiz "beklemede" kalır.

> [!WARNING]
> **`pull_request` tetikleyicisine `branches` filtresi eklemeyin.** O filtre
> PR'ın *base* dalına bakar; `[develop, main]` yazıldığında bir feature dalını
> hedefleyen PR (stacked PR) **hiç doğrulanmaz** ve tek bir check koşmadan
> merge edilebilir görünür.
>
> 9 Ağu 2026'da bu somut bir kazaya yol açtı: PR #80 base olarak
> `feature/1-bff-kimlik-dogrulama`'yı hedefliyordu; ne `build-test-lint` ne
> `gitleaks` koştu. Filtre `pr-validation.yml` ve `security-scan.yml`'den
> kaldırıldı — doğrulanmayan bir PR, doğrulanmış gibi durur.

Kurulum API ile yapıldı (tekrar gerekirse):

```bash
gh api -X PUT repos/AsirCan/fridge-wizard/branches/main/protection \
  --input docs/ci/branch-protection-main.json
gh api -X PUT repos/AsirCan/fridge-wizard/branches/develop/protection \
  --input docs/ci/branch-protection-develop.json
```

## Merge sonrası push koşusu

> Karar: 24 Kas 2026. Neden: Actions kotası (3.000 dk/ay, private depo) ayın
> 24'ünde %90'a ulaştı. Kasım'da PR Validation'ın push tetiklemesi 35 koşu,
> ~390 dk yedi.

**Karar.** `pr-validation.yml`'nin `push` tetiklemesi kaldırılmadı;
`paths` filtresiyle yalnız Gradle önbellek anahtarını değiştiren dosyalara
(`**/*.gradle*`, `gradle-wrapper.properties`, `gradle/*.versions.toml` …) ve
workflow dosyasının kendisine dokunan merge'lerde koşuyor. Önbelleği elle
yeniden yazmak için `workflow_dispatch` eklendi. `security-scan.yml`
değişmedi.

**Push koşusu neyi koruyordu?** İki şeyi:

1. **Gradle önbelleğinin tek yazıcısı.** Bütün workflow'lar
   `cache-read-only`; yalnız develop/main push'u yazar. Anahtar
   (`setup-java-Linux-x64-gradle-<hash>`) yalnız derleme dosyalarının
   hash'idir ve tam eşleşme ister: kısmi eşleşmeye düşmez, bulamazsa boş
   başlar. Ölçüm: önbellek isabetli koşu ~7–13 dk, isabetsiz ~13–19 dk.
   Push tamamen kaldırılsaydı her PR koşusu soğuk başlardı. Ayda ~67 PR
   koşusunda bu fark tasarrufu yer, Device Tests ve Release de soğuk
   kalırdı. Bu yüzden **tamamen kaldırmak reddedildi.**
2. **Birleşik hâlin doğrulanması.** Branch protection'da "require branches
   to be up to date" **kapalı** (`strict: false`, develop ve main). İki PR
   ayrı ayrı yeşilken birleşimleri kırık olabilir; bunu merge anında gören
   tek koşu push koşusuydu. Pratikte hiç tetiklenmedi: push koşusunun
   bütün geçmişinde (170 koşu) **tek bir kırmızı yok**; 142 başarılı,
   27 iptal (yeni push eskisini iptal eder).

**Filtre neden bu dosyalar?** Bu dosyalar değişmediyse anahtar zaten
vardır. Push koşusu bu durumda önbelleğe hiçbir şey yazmaz ve PR'da
doğrulanmış kodu ikinci kez doğrular. Kasım'da 35 push'un 10'u anahtar
dosyalarına dokundu (toolchain/Dependabot), 25'i dokunmadı. Tahmini tasarruf
~250 dk/ay, push maliyetinin ~%65'i. Anahtar değiştiren merge'ler zaten en
riskli olanlar (AGP/Kotlin/Gradle), push doğrulaması onlarda sürüyor.

**Reddedilen seçenekler**

| Seçenek | Neden olmadı |
|---|---|
| Push'u tamamen kaldırmak | Önbellek yazıcısı kalmaz, PR'lar soğuk koşar (yukarıda madde 1). Net kazanç belirsiz, büyük ihtimalle eksi. |
| `paths-ignore` ile salt doküman değişikliklerini atlamak | Kasım'daki 35 push'un **hiçbiri** salt doküman değildi; kazanç ~0. Ayrıca dokümanlar testlere girdi: `ToolchainVersionConsistencyTest` `TEST_LOG.md`'yi, `AccountDeletionPageTest` ve `RolloutGateThresholdsTest` `docs/` altını okur. "Salt doküman" değişikliği de derlemeyi kırabilir. |
| Push'ta ucuz alt küme (ör. yalnız derleme) | Önbelleğe yalnız o alt kümenin bağımlılıkları yazılır. Anahtar dolu sayıldığı için lint/Roborazzi bağımlılıkları bir sonraki anahtar değişimine kadar hiçbir PR'da önbelleğe girmez. Anahtar değişmeyen merge'lerde ise koşmaya hiç gerek yok. |

**Kalan risk ve telafisi.** Anahtar dosyalarına dokunmayan iki paralel PR'ın
birleşimi kırılırsa bunu merge anında gören koşu artık yok. Görülme yolları:

- Sonraki PR'ın koşusu: `pull_request` güncel develop ile birleşik
  `merge` ref'inde koşar ve kırığı ilk sonraki PR'da kırmızı gösterir.
  Kırmızının kaynağı o PR değilse develop'ın son merge'lerine bak.
- Her PR `TEST_LOG.md`'de aynı yere giriş ekler. Paralel PR'lar bu yüzden
  metin çakışmasına düşer ve güncellenip yeniden koşar. Bu, Dependabot
  dışındaki PR'larda fiilî bir "up to date" kuralı yerine geçer.
- `release.yml` tag'de unit test + lint koşar; kırık develop sürüme çıkmaz.
- Nightly Device Tests develop'ı derler (1 Ara 2026'ya kadar kota için
  kapalı).

Riski tamamen kapatmak gerekirse doğru araç `strict: true`'dur ("require
branches to be up to date"); push koşusunu geri açmak değil. Bu bir
branch-protection kararıdır ve depo sahibine aittir. Bedeli: develop
ilerledikçe açık PR'ların güncellenip yeniden koşması.

**Önbellek düşerse.** GitHub 7 gün okunmayan önbelleği siler. Uzun bir
aradan sonra PR koşularında `Basic caching did not find an entry to
restore` görünürse önbelleği yeniden yazdır:

```bash
gh workflow run pr-validation.yml --ref develop
```

**Security Scan push'u neden aynen kaldı?** gitleaks koşusu <1 dk sürüyor
(Kasım'da 35 koşu ≈ 35 dk). develop'ta admin bypass açık; PR'sız doğrudan
bir push'u anında tarayan tek kapı bu koşu. Haftalık tam tarama bu açığı
ancak 7 güne kadar gecikmeyle kapatır. Sızan bir sır için bu bedel
tasarruftan büyük.

## Bağımlılık zafiyet taraması ve güncelleme politikası

- **Dependabot alerts** repo ayarında etkin: bilinen CVE'li bağımlılık görünür uyarı üretir.
- **Sürüm güncellemeleri** (`.github/dependabot.yml`): haftalık, Pazartesi.
  - `build-toolchain` grubu — AGP, Kotlin, KSP ve Gradle wrapper birlikte tek PR'da gelir; bunlar minör sürümde bile davranış değiştirebildiğinden PR'da `TEST_LOG.md` disiplinine uyulur, `assembleRelease` (R8) ve cihaz testi de koşulur.
  - `minor-and-patch` grubu — kalan kütüphanelerin minör/patch'leri tek PR'da toplanır. Toolchain paketleri bu gruptan `exclude-patterns` ile **açıkça dışlanmıştır**: 27 Tem 2026'da yalnız grup sırasına güvenildiği için AGP ve Kotlin bu PR'dan sızmış ve toolchain disiplinini atlatmıştı (PR #42).
  - Major güncellemeler grup dışıdır; ayrı PR'da, changelog okunarak elle değerlendirilir.
- Her Dependabot PR'ı normal PR doğrulama pipeline'ından geçer; kırmızıysa merge edilmez. Yeşil pipeline tek başına yeterli değildir — pipeline `assembleRelease` ve cihaz testi koşmaz; toolchain PR'larında bu ikisi elle doğrulanır (bkz. aşağıdaki prosedür).

### Dependabot prosedürü

`CLAUDE.md` her oturumda yüklendiği için bu nadir prosedür burada durur.
Olaylar: [`surec-dersleri.md` § Dependabot](surec-dersleri.md#dependabot).

**1. Toolchain PR'ı mı, sıradan kütüphane PR'ı mı?** Grubun adına değil
PR'ın içeriğine bak. İçinde `com.android.*`, `org.jetbrains.kotlin*`,
`com.google.devtools.ksp*` ya da Gradle wrapper varsa PR toolchain PR'ıdır.
Bunlar `minor-and-patch` PR'ında görünüyorsa grup yapılandırması bozulmuştur;
merge etmeden önce `.github/dependabot.yml`'i düzelt.

**2. Toolchain PR'ında iki ekstra kontrol** (CI bunlara bakmaz):
- `gradlew.bat assembleRelease`: R8 ve shrinker kırılmaları yalnız burada
  görünür.
- Cihaz testleri: `gh workflow run device-tests.yml --ref <dal>` ya da lokalde
  `gradlew.bat ciPixel8DebugAndroidTest`.

**3. `libs.versions.toml`'da elle eşitlenecek girdiler**

| Girdi | Kural |
|---|---|
| `[versions] gradle` ↔ `gradle-wrapper.properties` | Dependabot yalnız `.properties`'i günceller; TOML'daki satır elle eşitlenir. Kapıya bağlı: `ToolchainVersionConsistencyTest`. |
| `kotlin` ↔ Compose derleyici plugin'i | İkisi de `version.ref = "kotlin"`; tek girdi olduğu için ayrışamaz. |
| `kotlin` ↔ `ksp` | **Lockstep değildir.** KSP kendi hattında sürümlenir (ör. KSP 2.3.10, Kotlin 2.4.x'i destekler). Kotlin yükseldiğinde KSP'yi refleksle bump etme; hedef Kotlin sürümünü [KSP release notlarından](https://github.com/google/ksp/releases) doğrula. |
| `agp` ↔ `gradle` | AGP'nin istediği minimum Gradle sürümü sağlanmalı. |

**4. Merge sonrası:** `TEST_LOG.md` → "Ortam ve Sabitlenen Sürümler"
tablosunu güncelle (kapıya bağlı: `ToolchainVersionConsistencyTest`).
Koşulan ve koşulamayan testleri TEST_LOG disiplinine göre kaydet.

**5. Major bump'lar** grup dışıdır ve ayrı PR'da gelir; changelog okunmadan
merge edilmez. GitHub Action major'larında lisans ya da çalışma modeli
değişebilir. Örnek: `gradle/actions` v6, cache'i tescilli
`gradle-actions-caching` bileşenine taşıdı ve varsayılan yaptı. Bu depo
private olduğu için bileşen "Free Preview" kapsamında ve ileride ücretli
olabilir. Gerekirse `cache-provider: basic` ile MIT lisanslı cache'e dönülür.

## Kota sayacı servis konteyneri (issue #82, ADR-0018)

`build-test-lint` ve `backend-verify` job'ları bir `redis:7-alpine` **servis
konteyneri** kaldırır ve `QUOTA_REDIS_TEST_URL` değişkenini verir. Kotanın kayan
pencere Lua script'i gerçek Redis'e karşı koşar (`RedisQuotaStoreIntegrationTest`).

**Servis silinirse kapı sessizce ortadan kalkar:** o testler `Assume` ile
atlanır, koşu yeşil kalır ve script hiç doğrulanmamış olur. Görsel regresyon
kapısındaki tuzağın aynısı — atlanan test başarılı sayılmaz, koşu sayısını
karşılaştırın (`TEST_LOG.md`).

`backend-deploy.yml` ayrıca dağıtım sonrası `/health` yanıtındaki `quotaMode`
alanını kapı olarak kullanır: sayaç yapılandırılmışken `shared` görülmezse
dağıtım düşer.

## Backend imajı, sırları ve dağıtılan ortam değişkenleri (issue #178, K3/K6)

### Konteyner imajı kapısı

`backend-deploy.yml`'deki `deploy` işi dağıtım sırları tanımlı değilken
**atlanıyordu** (`skipped`, issue #178). İmaj derlemesi o işin içinde olduğu
için hiç çalışmamış ve `backend/Dockerfile` sessizce kırılabilmişti. Artık imaj
iki yerde derlenir:

- `.github/workflows/backend-image.yml` (`backend-image` job'u) — yalnız ilgili
  PR'larda, path filtresiyle; imaj hiçbir yere gönderilmez.
- `backend-deploy.yml`'in `verify` job'u — sırlar eksik olsa bile, her dağıtım
  denemesinde.

**`backend-image` bilinçli olarak required check değildir.** `paths` filtresi
taşıyan bir iş branch protection'da zorunlu yapılırsa, bu dosyalara dokunmayan
PR'larda hiç tetiklenmez ve süresiz "beklemede" kalır — yani merge edilemez.
Zorunlu kılınıp kılınmayacağı bir branch-protection kararıdır; kılınırsa önce
filtre kaldırılmalı ya da iş filtresiz bir workflow'a taşınmalıdır.

Docker derlemesi kök `settings.gradle.kts` yerine
`backend/docker/settings.gradle.kts` kullanır (yalnız `:shared` ve `:backend`):
Gradle 9, tanımlı ama dizini bulunmayan projelerde "Configuring project …
without an existing directory" hatasıyla durur ve Android modülleri konteynere
kopyalanmaz. `.dockerignore` `local.properties` ve imzalama dosyalarını
(`*.jks`, `*.keystore`, `*.p12` …) derleme bağlamının dışında tutar; imaj
katmanlarına sır sızmaz.

### Dağıtım sırları kapısı

`verify` job'u, hedef ortamdan bağımsız olarak `GCP_PROJECT_ID`, `GCP_REGION`,
`GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_DEPLOY_SERVICE_ACCOUNT`,
`GOOGLE_SERVICE_ACCOUNT_EMAIL`, `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY` ve hedef
ortamın `AUTH_TOKEN_SECRET_*` + `LLM_API_KEY_*` çiftini ister. Bunlara ek olarak
kota sırları:

| Ortam | Zorunlu | Ek kontrol |
|---|---|---|
| `production` | `QUOTA_REDIS_URL_PROD` **ve** `QUOTA_KEY_SALT_PROD` | Sunucu `APP_ENV=production` iken `QUOTA_REDIS_URL` olmadan açılmıyor (fail-closed) |
| `staging` | — (kota sırları isteğe bağlı) | `QUOTA_REDIS_URL_STAGING` tanımlı ama `QUOTA_KEY_SALT_STAGING` boşsa job **kırmızı** |

Yarım kurulum hiçbir zaman bilinçli bir hâl değildir; adları eksik olanlar
yazılır, değerler hiçbir çıktıya çıkmaz.

Staging'de Redis'siz çalışmak geçerli bir degrade yoldur (tek örnek); ama adres
varken tuz yoksa sunucu yine açılmaz, dolayısıyla bu kombinasyon Cloud Run'a
gönderilmez.

### Ortam değişkeni dosyası

Sırlar `--set-env-vars` ile komut satırına **yazılmaz** (süreç listesinde
görünürdü). Değerler `$RUNNER_TEMP` içinde `umask 077` ile (600 kipi) üretilen
bir **JSON** dosyasına yazılır, `gcloud run deploy --env-vars-file` ile geçirilir
ve dağıtımdan hemen sonra, ardından da `if: always()` ile koşan temizlik
adımında silinir. JSON seçildi çünkü `"` veya `\` içeren bir sır YAML'ı bozardı;
JSON geçerli YAML'dır.

Dosya ortamdan bağımsız olarak şu değerleri **açıkça** yazar:

| Değişken | Değer | Neden |
|---|---|---|
| `APP_ENV` | `production` veya `staging` | Açılış kapısı: eksik sırda servis açılmaz (K6) |
| `AUTH_MODE` | `integrity-token` | Paylaşılan anahtar üretimde kabul edilmez (ADR-0008) |
| `TRUSTED_PROXY_HOPS` | `1` | Cloud Run ön ucu istemci adresini `X-Forwarded-For`a ekler (K3) |
| `IP_RATE_LIMIT_REQUESTS` | `300` | Adres başına kaba fren; kimlik kotasından (30) ayrı (K3) |

Geri kalanlar (`AUTH_TOKEN_SECRET`, `LLM_API_KEY`, `QUOTA_REDIS_URL`,
`QUOTA_KEY_SALT`, servis hesabı çifti) hedef ortamın secret'ından okunur.

### `TRUSTED_PROXY_HOPS=1` doğrulaması

Resmî Google belgeleri **doğrudan** `*.run.app` erişiminde `X-Forwarded-For`
biçimini yazmıyor. Global external Application Load Balancer arkasında biçim
`[client-supplied,]CLIENT_IP,LB_IP` şeklindedir. Bu yüzden değer ilk staging
dağıtımında erişim logundan doğrulanır: `forwardedForCount` alanı isteğin kaç
XFF girdisiyle geldiğini söyler (adresler loglanmaz, KVKK). `X-Forwarded-For`
göndermeyen bir istekte sayı `1` ise `1` doğrudur; `2` ise değer `2`
yapılmalıdır. Yanlış değerde bütün kullanıcılar tek kota kovasını paylaşır ve
arıza yalnız 429 şikâyetleriyle görünür.

## Görsel regresyon kapısı (issue #14, ADR-0012)

`build-test-lint` içinde ayrı bir adım: `:app:verifyRoborazziDebug`. Ekran
görüntüleri Roborazzi ile JVM'de üretilir, emülatör gerekmez — kapı bu yüzden
required check'in içinde koşabiliyor ve merge'i bloklayabiliyor (cihaz
testlerinin aksine, bkz. aşağısı).

**Adımın ayrı olması zorunlu.** Roborazzi bayrakları olmadan `captureRoboImage`
hiçbir şey yapmaz: ekran görüntüsü testleri düz `testDebugUnitTest` koşusunda
yeşil görünür ama hiçbir şeyi doğrulamaz. Adım silinirse kapı sessizce ortadan
kalkar, hiçbir test kırmızıya dönmez. Fark bulunduğunda `*_compare.png`
dosyaları `screenshot-diffs` artefaktı olarak yüklenir.

Altın görüntüleri güncelleme prosedürü: [CONTRIBUTING.md](../CONTRIBUTING.md#görsel-regresyon-altın-görüntüler-issue-14-adr-0012).

## Cihaz testleri

Nightly workflow `ciPixel8DebugAndroidTest` koşar (GMD, KVM etkin ubuntu runner). PR pipeline'ına bilerek bağlanmadı: emülatör koşusu uzun/kırılgan olabilir, merge'i bloklamamalı. Cihaz davranışı değiştiren PR'larda workflow elle tetiklenir (`workflow_dispatch`) veya yerelde `gradlew.bat ciPixel8DebugAndroidTest` koşulur.

**Büyük ekran matrisi (issue #26, ADR-0015 Karar 6):** `ciPixelTablet` ve `ciPixelFold` cihazları tanımlıdır ama nightly'ye **eklenmedi** — her ek emülatör runner'da ~7.2 GB userdata istiyor ve nightly zaten disk açarak koşuyor. Elle tetiklenir: `workflow_dispatch` → `gradle_task` girdisine `ciPixelTabletDebugAndroidTest ciPixelFoldDebugAndroidTest`. Katlanabilirin **kapalı** hâli GMD ile taklit edilemez; o yüzey JVM adaptif kapısındaki dar profille (320dp) denetlenir.

Ağ gerektiren instrumented testler (issue #48): tarif backend'i **cihazın içinde** MockWebServer ile ayağa kaldırılır. Instrumentation testleri uygulamayla aynı süreçte koştuğu için, debug varyantının derlendiği `API_BASE_URL = http://localhost:8090/` adresine bağlanan MockWebServer uygulamanın isteklerini doğrudan karşılar — host'ta sunucuya ve `adb reverse`'e gerek kalmaz. Test yerelde ve GMD'de aynı şekilde koşar.

Bu yüzden `adb reverse` yalnız `installDebug`'a bağlıdır (elle çalıştırma kolaylığı); `connectedDebugAndroidTest`'e bilerek bağlanmaz, çünkü cihaz tarafında 8090'ı tutup MockWebServer'ı engellerdi.

## Release workflow'u

`release.yml`: `v*` kalıbında git tag push'u tetikler (issue #6). Keystore, GitHub Actions secrets'tan base64 decode ile alınır; imzalı AAB + APK GitHub Release'e yüklenir. Detaylı prosedür: [`docs/release-signing.md`](release-signing.md).

### İmzasız sürüm yayımlanmasına karşı üç kilit

İlk kurulumda (issue #6) imza doğrulaması fiilen çalışmıyordu; üç nokta ayrı ayrı düzeltildi:

1. **`-PrequireReleaseSigning=true`** — `app/build.gradle.kts` imzalama girdisi eksikse *yapılandırma aşamasında* kırılır. Bayraksız çağrılarda (yerel `assembleRelease` ile R8 doğrulaması) imzasız çıktıya hâlâ izin verilir; bayrağı yalnız release pipeline'ı verir.
2. **AAB doğrulaması çıktı metnine bakar, çıkış koduna değil.** `jarsigner -verify` imzasız arşivde `jar is unsigned.` yazıp **exit 0** döner — eski `|| exit 1` kalıbı hiç tetiklenmiyordu. `-strict` de çözüm değil: self-signed upload key'i `chainNotValidated` sayıp exit 4 verir, yani doğru imzalanmış AAB'yi reddederdi. Tek deterministik ölçüt çıktıda `jar verified` aramaktır.
3. **APK için `apksigner`.** `minSdk = 24` olduğundan AGP release APK'da v1 (JAR) imzasını kapatır; APK jarsigner'a "imzasız" görünür. v2/v3 imzasını yalnız `apksigner verify` doğru okur.

### mapping.txt neden release'e eklenmiyor

`mapping.txt` R8 deobfuscation tablosudur. Release asset'leri deponun görünürlüğünü takip eder; depo herkese açıldığında (issue #19/#20 hazırlığı) geçmiş sürümlerin mapping dosyaları da public olurdu. Bu yüzden `actions/upload-artifact` ile **depo erişimi olanlara açık** workflow artefaktı olarak saklanır (90 gün) ve crash deobfuscation için Play Console'a yüklenir.

### Üçüncü taraf action sabitleme

`softprops/action-gh-release` deponun tek üçüncü taraf action'ı ve `contents: write` izniyle koşuyor; tam commit SHA'sına sabitlendi (`# v2.6.2` yorumu Dependabot'un güncellemesi için durur). Diğer action'lar GitHub veya Gradle resmî olduğundan sürüm etiketiyle kullanılmaya devam eder.

### Gerekli GitHub Actions secrets

| Secret | İçerik |
|---|---|
| `RELEASE_KEYSTORE_BASE64` | Upload keystore'un base64 kodlanmış hali |
| `RELEASE_KEYSTORE_PASSWORD` | Keystore parolası |
| `RELEASE_KEY_ALIAS` | Anahtar alias'ı (ör. `upload`) |
| `RELEASE_KEY_PASSWORD` | Anahtar parolası |

`release.yml` derlemeyi `-PrequireProductionConfig=true` ve (v1.0 kararı gereği,
issue #236) `-PsignInEnabled=false` bayraklarıyla koşar (issue #230). Bayrak
açıkken aşağıdaki üretim girdileri eksikse veya `.invalid` yer tutucusunda
(`https://api.invalid/`, `https://privacy.invalid/`) kalırsa derleme
**yapılandırma aşamasında kırılır** — sahte tarifli (`FakeRecipeRepository`) ya
da gizlilik politikası bağlantısız imzalı AAB üretilmez. Bayrak kapalıyken
(yerel `assembleRelease` R8 doğrulaması ve nightly `release-build`) yer tutucu
adreslere hâlâ izin verilir.

| Secret | İçerik | Kural |
|---|---|---|
| `API_URL_PRODUCTION` | Üretim BFF adresi (`https://…/`) | `-PrequireProductionConfig=true` iken zorunlu (`api.invalid` olamaz, issue #7 / #230) |
| `API_PINS_PRODUCTION` | Virgülle ayrılmış SPKI pinleri — **en az iki**, biri çevrimdışı yedek | Adresle **birlikte** zorunlu; adres varken pin yoksa release build'i kırılır (ADR-0016) |
| `API_PINS_PRODUCTION_EXPIRATION` | Pin-set son kullanma tarihi (`yyyy-MM-dd`) | Adresle birlikte zorunlu |
| `PRIVACY_POLICY_URL` | Herkese açık gizlilik politikası adresi (`https://…`) | `-PrequireProductionConfig=true` iken zorunlu (`privacy.invalid` olamaz, issue #9 / #230) |
| `GOOGLE_WEB_CLIENT_ID` | Google ile giriş **web** OAuth istemci kimliği | `-PsignInEnabled` kararıyla yönetilir: `-PsignInEnabled=false` iken (v1.0, issue #236) boş bırakılabilir; `-PsignInEnabled=true` iken zorunlu; bayrak hiç verilmezse derleme kırılır |

> [!WARNING]
> `API_URL_PRODUCTION`, `API_PINS_PRODUCTION` ve `API_PINS_PRODUCTION_EXPIRATION`
> üçlüsü ayrılmaz. `API_URL_PRODUCTION` tek başına tanımlanırsa release
> derlemesi **bilinçli olarak** yapılandırma aşamasında kırılır: pinsiz bir
> üretim sürümü sistem CA deposuna tam güvenir. Pin üretimi ve rotasyon:
> [`docs/pin-rotasyon-runbook.md`](pin-rotasyon-runbook.md).

## Sırlar

- **PR Validation / Device Tests / Security Scan / Backend Image:** Yalnız `GITHUB_TOKEN`; başka secret tanımlı değildir.
- **Backend Deploy:** `GCP_PROJECT_ID`, `GCP_REGION`, `GCP_WORKLOAD_IDENTITY_PROVIDER`, `GCP_DEPLOY_SERVICE_ACCOUNT`, `GOOGLE_SERVICE_ACCOUNT_EMAIL`, `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY`, `AUTH_TOKEN_SECRET_*`, `LLM_API_KEY_*`, `QUOTA_REDIS_URL_*`, `QUOTA_KEY_SALT_*`; envanter ve rotasyon: [`backend-secrets.md`](backend-secrets.md).
- **Release:** `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD`, `API_URL_PRODUCTION`, `API_PINS_PRODUCTION`, `API_PINS_PRODUCTION_EXPIRATION`, `PRIVACY_POLICY_URL`, `GOOGLE_WEB_CLIENT_ID` — yalnız tag push'unda kullanılır.
- Keystore base64'ü CI'da geçici dosyaya decode edilir ve iş bitince silinir (`rm -f`). Log'a parola veya keystore içeriği yansımaz.
- Gitleaks sürekli tarar; yanlışlıkla commit'lenen sır yakalanır.

