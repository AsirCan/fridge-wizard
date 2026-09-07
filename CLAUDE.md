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
| Güvenlik açığı bildirimi ve olay müdahalesi | [`SECURITY.md`](SECURITY.md) — güvenlik açığı **herkese açık issue olarak açılmaz** |

## Genel

- Depo dili Türkçe: kod yorumları, commit mesajları, PR açıklamaları ve belgeler Türkçe.
- Commit ve PR'lara Claude co-author / "Generated with" imzası **eklenmez**.
- Varsayılan dal `develop`; `main` ve `develop` korumalıdır, doğrudan push yapılmaz.
- Windows'ta wrapper `gradlew.bat`, bash/CI'da `./gradlew`.

## İş akışı — atlanınca pahalıya patlayan dört kural

Bunların dördü de 27 Tem 2026 oturumunda fiilen atlandı; her biri gerçek bir
maliyet üretti.

### 1. Issue/PR açmadan önce açık olanlara bak

`gh issue list` ve `gh pr list` çalıştır. O gün issue #51 açıldı ve #48'in
kopyası çıktı — #48 aynı iki sorunu daha önce, üstelik daha iyi kabul
ölçütleriyle tarif ediyordu. Kopya issue, tartışmayı ikiye böler ve emeği
harcar.

Zaten açık bir issue varsa yeni açma: ona yorum yaz, ilerlemeyi ve kalan
kabul ölçütlerini oraya işle.

### 2. Yeşil CI "doğrulandı" demek değildir

Merge etmeden önce pipeline'ın **ne koşmadığını** bil. `build-test-lint`
yalnız `testDebugUnitTest` + `lintDebug` + `assembleDebug` koşar. Koşmadıkları:

| Koşmayan | Neden önemli | Nasıl doğrulanır |
|---|---|---|
| `assembleRelease` | Release'te `isMinifyEnabled`/`isShrinkResources` açık ve `lintVitalRelease` yalnız orada koşar; R8 kırılmaları başka hiçbir yerde görünmez. **Nightly'de var** (`Device Tests` → `release-build`, issue #132) ama nightly required check değildir | `gradlew.bat assembleRelease` |
| `Device Tests` | Nightly, **required check değil** — merge'i bloklamaz | `gh workflow run device-tests.yml --ref <dal>` |

Ölçüldü, uydurulmadı: `app/proguard-rules.pro`'ya bozuk bir `-keep` satırı
eklendiğinde `assembleDebug` **BUILD SUCCESSFUL** verirken `assembleRelease`
`minifyReleaseWithR8` görevinde düşüyor (3 Eylül 2026, issue #132). Aynı commit,
iki farklı cevap.

#### `skipped` ≠ `success`

Yukarıdaki iki satır pipeline'ın **koşmadıklarını** anlatıyor. Üçüncü ve daha
sinsi bir kategori var: iş **tanımlı**, koşu **yeşil**, ama iş hiç koşmadı.

`Backend Deploy` 39 koşunun hepsinde yeşildi. `backend-deploy` işi
**hepsinde `skipped`**, çünkü `if: needs.verify.outputs.deploy_configured == 'true'`
ve depoda hiç Actions secret'ı yok. Yani **backend bugüne kadar hiç dağıtılmadı**
ve bunu kimse fark etmedi (7 Eylül 2026, issue #178). Birkaç issue yorumu
"hâlihazırda dağıtılan Ktor backend" varsayımı üzerine kurulmuştu.

Workflow bunu saklamıyor, `::warning::` ile söylüyor — ama uyarı anotasyonu
koşu listesinde görünmüyor ve kimse okumuyor. Koşu listesi iş ayrıntısını
göstermez; `conclusion: success` ile `conclusion: skipped` aynı yeşil noktayı
verir.

Dağıtıma ya da sırlara bağlı bir işin gerçekten koştuğundan emin olman
gerekiyorsa **işlere bak, koşuya değil**:

```bash
gh run view <run-id> --json jobs --jq '.jobs[] | "\(.name): \(.conclusion)"'
```

### 3. Nightly `Device Tests` kırmızıysa fark et

Bu iş required check olmadığı için kırmızıya döndüğünde **hiçbir şeyi
bloklamaz**; yalnız sessizce mail atar. 26–27 Tem 2026'da 18 testin 3'ü
günlerce düşüyordu ve fark edilmemişti — feragat guardrail'i (issue #10) için
yazılmış test hiç koşmamıştı.

**7 Eylül 2026'da aynısı tekrarlandı.** #171 (issue #106) hesap ekranındaki
çıkış notunu "yalnız giriş yapılmışken" hâline getirdi; `AccountSignInFlowTest`
notun koşulsuz görünmesini bekliyordu ve debug'da giriş kapalı olduğu için
kırıldı. Nightly bir geceden fazla kırmızı kaldı ve ancak **başka bir işi
doğrularken tesadüfen** görüldü (PR #179).

Bu, kuralın işlemediğini gösteriyor: "işe başlarken bak" demek, kimse o alana
dokunmadığında hiç bakılmaması demek. Kırığın hangi commit'ten geldiğini
bulmanın yolu, şüpheliyi `develop`'ın kendi koşusuyla karşılaştırmak — AGP
bump'ı bu sayede temize çıktı.

Cihaz davranışına dokunan bir işe başlarken **ve her Dependabot/toolchain
turunda** son koşuya bak:
`gh run list --workflow device-tests.yml --limit 5`.

### 4. Testi dışlayarak yeşile boyama

Bir testi `@Ignore`'lamak, anotasyonla dışlamak veya kapsam dışına almak
bazen doğru karardır — ama o zaman:

- `TEST_LOG.md`'ye **ayrı satırda**, nedeni ve issue referansıyla yaz.
  Test politikasının kendi kuralı: *"Çalıştırılamayan testler nedeni ile
  birlikte açıkça kaydedilir; çalıştırılmamış test başarılı kabul edilmez."*
- Kullanıcıya "yeşil" derken **kaç testin dışlandığını** söyle.
- Kalıcı çözüm için issue aç.

Koşu sayısını karşılaştır: 18/18 ile 17/17 aynı şey değildir.

## `TEST_LOG.md` — her değişiklikte

Bu yalnız bağımlılık işlerinin kuralı değil, deponun genel Definition of
Done'ı (bkz. `CONTRIBUTING.md` PR kontrol listesi). 27 Tem'de PR #50'de
atlandı, ardından ayrı bir PR (#52) gerekti.

Merge etmeden **önce** güncelle:

- **"Ortam ve Sabitlenen Sürümler"** tablosu — toolchain sürümü değiştiyse.
- **"Son Durum"** tablosu — koşulan testlerin gerçek sonucu; koşulmayanlar
  ayrı satırda, nedeniyle.
- Kayda değer bir iş yaptıysan **tarihli değişiklik kaydı** ekle.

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
| `[versions] gradle` ↔ `gradle-wrapper.properties` | Dependabot yalnız `.properties`'i günceller; TOML'daki bilgi satırı elle eşitlenmezse belgeler yalan söyler. **Artık kapıya bağlı:** `ToolchainVersionConsistencyTest`. |
| `kotlin` ↔ Compose derleyici plugin'i | İkisi de `version.ref = "kotlin"` — tek girdi, ayrışamaz. |
| `kotlin` ↔ `ksp` | **Lockstep değildir.** KSP kendi hattında sürümlenir (ör. KSP 2.3.10, Kotlin 2.4.x'i destekler). Kotlin yükseldiğinde KSP'yi refleksle bump etme; [KSP release notlarından](https://github.com/google/ksp/releases) hedef Kotlin sürümünü **doğrula**. |
| `agp` ↔ `gradle` | AGP'nin gerektirdiği minimum Gradle sürümü sağlanmalı. |

### 4. Merge sonrası

- `TEST_LOG.md` → **"Ortam ve Sabitlenen Sürümler"** tablosunu güncelle.
  Dependabot bu tabloyu bilmez; her toolchain bump'ında elle güncellenir.
  **Artık kapıya bağlı:** `ToolchainVersionConsistencyTest` tabloyu katalogla
  karşılaştırır. Kural buradaydı ama yalnız yazıydı ve 3 Eyl 2026'da atlandı —
  AGP 9.3.2'ye çıktı, tablo 9.3.1'de kaldı.
- Koşulan ve koşul(a)mayan testleri TEST_LOG disiplinine göre kaydet —
  koşulmamış test başarılı sayılmaz.

### 5. Major bump'lar

Grup dışıdır, ayrı PR'da gelir. **Changelog okunmadan merge edilmez**; özellikle
GitHub Action major'larında lisans/çalışma modeli değişebiliyor. Örnek:
`gradle/actions` v6, cache'i `gradle-actions-caching` adlı tescilli bileşene
taşıdı ve varsayılan yaptı — bu depo **private** olduğu için o bileşen "Free
Preview" kapsamında, ileride ücretli olabilir. Gerekirse
`cache-provider: basic` ile MIT lisanslı cache'e dönülür.
