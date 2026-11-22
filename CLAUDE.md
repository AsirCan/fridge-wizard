# CLAUDE.md — Buzdolabı Sihirbazı

Her oturumda bağlama yüklenir; bu yüzden yalnız **atlanınca pahalıya patlayan**
kurallar burada, kısa hâlde. Gerekçeler ve yaşanmış olaylar:
[`docs/surec-dersleri.md`](docs/surec-dersleri.md).

| Konu | Tek kaynak |
|---|---|
| Branch modeli, commit biçimi, PR kontrol listesi | [`CONTRIBUTING.md`](CONTRIBUTING.md) |
| CI, branch protection, **Dependabot prosedürü** | [`docs/ci-cd.md`](docs/ci-cd.md) |
| Test politikası, sürüm tablosu, giriş şablonu | [`TEST_LOG.md`](TEST_LOG.md) |
| Mimari kararlar | [`docs/adr/`](docs/adr/) |
| Güvenlik açığı bildirimi | [`SECURITY.md`](SECURITY.md) — **herkese açık issue açılmaz** |

## Genel

- Depo dili Türkçe: kod yorumları, commit, PR, belgeler.
- Commit ve PR'lara AI co-author / "Generated with" imzası **eklenmez**.
- Varsayılan dal `develop`; `main` ve `develop` korumalı, doğrudan push yok.
- Windows'ta `gradlew.bat`, bash/CI'da `./gradlew`.

## İş akışı

1. **Açmadan önce bak.** `gh issue list` / `gh pr list`. Açık issue varsa
   yenisini açma.
2. **Issue bitene kadar tek dal.** Çok maddeli issue'da madde başına bir commit
   at. PR'ı sonda `Closes #N` ile aç. CI, Device Tests, Roborazzi altın kaydı
   ve TEST_LOG girişi **bir kez** yapılır. Issue'ya ilerleme yorumu yalnız iş
   yarıda kalırsa yazılır. Riskli bir madde (kalıcı veri, migration) diff'i
   aşırı büyütüyorsa ayrı PR öner.
3. **Yeşil CI ≠ doğrulandı.** `build-test-lint` yalnız `testDebugUnitTest` +
   `lintDebug` + `assembleDebug` koşar. Merge öncesi elle doğrula:
   - `gradlew.bat assembleRelease`: R8, shrinker ve `lintVitalRelease` yalnız
     burada koşar.
   - Cihaz davranışına dokunduysan Device Tests'i tetikle:
     `gh workflow run device-tests.yml --ref <dal>`. Nightly'dir, required
     değildir, merge'i bloklamaz.
4. **`skipped` ≠ `success`.** Koşu yeşil görünse de iş atlanmış olabilir.
   Koşuya değil işlere bak. Sırra veya dağıtıma bağlı işlerde bu zorunlu.
5. **CI sonucunu modelle okuma.** `scripts/ci-ozet.sh <pr-no|run-id>` iş
   sonuçlarını (`skipped` ayrı) ve Device Tests test sayısını tek komutla
   basar.
6. **Nightly'yi kontrol et.** Cihaz davranışına dokunan bir işe başlarken ve
   her Dependabot/toolchain turunda şunu koş:
   `gh run list --workflow device-tests.yml --limit 5`.
   Kırığın kaynağını bulmak için şüpheli dalı `develop`'ın kendi koşusuyla
   karşılaştır.
7. **Testi dışlayarak yeşile boyama.** `@Ignore` veya kapsam dışı bırakmak
   gerekiyorsa:
   - TEST_LOG'a ayrı satırda, nedeni ve issue numarasıyla yaz.
   - Kullanıcıya kaç testin dışlandığını söyle (18/18 ile 17/17 aynı şey değil).
   - Kalıcı çözüm için issue aç.

## `TEST_LOG.md` — Definition of Done

- Merge **öncesi** güncelle. Koşulmayan test başarılı sayılmaz; nedeniyle
  ayrı satıra yazılır.
- Dosyayı **bütün olarak okuma.** Yeni girişi `## Son Durum` altına
  şablonla ekle (TEST_LOG § Test Politikası › Giriş şablonu). En alttaki
  giriş `docs/test-log-arsiv/` altındaki ay dosyasına taşınır.
- Toolchain sürümü değiştiyse "Ortam ve Sabitlenen Sürümler" tablosunu
  güncelle. `ToolchainVersionConsistencyTest` bu tabloyu katalogla
  karşılaştırır.

## Dependabot ve toolchain

PR'ın içinde `com.android.*`, `org.jetbrains.kotlin*`,
`com.google.devtools.ksp*` ya da Gradle wrapper varsa bu bir toolchain PR'ıdır.
Bu durumda [`docs/ci-cd.md` § Dependabot prosedürü](docs/ci-cd.md#dependabot-prosedürü)
uygulanır: `assembleRelease`, cihaz testi, TOML eşlemeleri ve sürüm tablosu.
Major bump'lar changelog okunmadan merge edilmez.
