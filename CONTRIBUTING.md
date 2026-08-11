# Katkı Rehberi

> Kuruluş: 19 Temmuz 2026. Güncelleme: 26 Temmuz 2026 (issue #29 — şablonlar, CODEOWNERS, ADR süreci).
> Bu belge branch modeli ve günlük çalışma akışının tek kaynağıdır.

## Depo süreçleri — nerede ne var?

| Konu | Kaynak |
|---|---|
| Issue açma (hata / özellik / teknik borç) | [`.github/ISSUE_TEMPLATE/`](.github/ISSUE_TEMPLATE/) — boş issue kapalı, kabul ölçütü zorunlu |
| PR açma | [`.github/pull_request_template.md`](.github/pull_request_template.md) |
| Review sahipliği | [`.github/CODEOWNERS`](.github/CODEOWNERS) |
| Mimari karar yazma | [`docs/adr/README.md`](docs/adr/README.md) |
| Branch koruma ayarları | [`docs/ci/branch-protection-*.json`](docs/ci/) |
| CI pipeline'ları | [`docs/ci-cd.md`](docs/ci-cd.md) |
| AI kodlama araçları için çalışma kuralları | [`AGENTS.md`](AGENTS.md) → [`CLAUDE.md`](CLAUDE.md) |
| Bağımlılık (Dependabot) PR'ı inceleme prosedürü | [`CLAUDE.md`](CLAUDE.md) |

## Branch modeli

| Branch | Amaç | Kural |
|---|---|---|
| `main` | Yayın adayı, her zaman kararlı | **Korumalı:** doğrudan push kapalı, yalnız PR ile güncellenir; force-push ve silme kapalı |
| `develop` | Entegrasyon dalı (**GitHub varsayılanı**) | Feature PR'larının hedefi; her commit derlenir ve testler yeşildir |
| `feature/<konu>` | Yeni özellik / issue çözümü | `develop`'tan açılır, PR ile `develop`'a döner |
| `fix/<konu>` | Hata düzeltme | `develop`'tan açılır, PR ile `develop`'a döner |
| `release/vX.Y` | Yayın hazırlığı (sürüm artışı, son rötuş) | `develop`'tan açılır; `main`'e PR + etiket, geri `develop`'a merge |
| `hotfix/vX.Y.Z` | Üretimdeki kritik hata | `main`'den açılır; `main` + `develop`'a döner |

## Günlük akış

1. GitHub'dan issue seç (yoksa şablonlardan biriyle aç; kabul ölçütü alanı zorunludur).
2. `develop`'tan branch aç: `git checkout develop && git pull && git checkout -b feature/<konu>`.
3. Küçük, odaklı commit'ler yap; TDD tercih edilir (önce test).
4. PR'ı `develop`'a aç; açıklamada issue'yu bağla (`Closes #N`).
5. Kontrol listesi (aşağıda) sağlanmadan merge etme.
6. Yayın zamanı: `develop` → `main` PR'ı (release), sürüm etiketi ve mağaza süreci (issue #6, #17).

## Commit mesajı biçimi

Conventional Commits: `feat|fix|test|docs|chore|refactor(scope): kısa özet`

Örnek: `feat(pantry): kiler listesi Room tablosu ve migration (Closes #21)`

## PR kontrol listesi (Definition of Done özeti)

- [ ] `gradlew.bat testDebugUnitTest` yeşil; cihaz davranışı değiştiyse `connectedDebugAndroidTest` de koşuldu
- [ ] `gradlew.bat lintDebug` 0 hata
- [ ] Görsel kapı yeşil; tasarım bilerek değiştiyse altın görüntüler yenilendi (aşağıya bakın)
- [ ] TR/EN kaynaklar eksiksiz; kullanıcıya görünen hard-coded metin yok
- [ ] Loading / error / empty / offline durumları ve erişilebilirlik (TalkBack, 48dp) ele alındı
- [ ] Yeni bir ekran/ViewModel eklendiyse: süreç ölümünde hangi alanın korunacağı kararlaştırıldı (ADR-0014) ve `afterProcessDeath()` senaryosu yazıldı
- [ ] `TEST_LOG.md` güncellendi; gerekiyorsa README / ROADMAP / ADR de
- [ ] Gizli bilgi (anahtar, token, kişisel veri) commit'lenmedi

Bu liste [PR şablonunda](.github/pull_request_template.md) genişletilmiş
biçimde otomatik gelir — iki belge birlikte güncellenir.

Ayrıntılı Definition of Ready / Definition of Done: [README — Kalite yaklaşımı](README.md#kalite-yaklaşımı). Süreç ilkeleri: [ROADMAP §18](ROADMAP.md).

## Görsel regresyon: altın görüntüler (issue #14, ADR-0012)

Tasarım dili `app/src/test/screenshots/` altındaki **altın görüntülerle**
korunur: 14 ekran/durum × TR/EN × açık/koyu × normal/%200 yazı ölçeği.
Emülatör gerekmez, tam matris ~19 saniyede JVM'de koşar.

```bash
./gradlew :app:verifyRoborazziDebug --tests "com.fridgewizard.app.screenshot.*"
```

Kapı kırmızıysa iki ihtimal var ve **hangisi olduğuna karar vermek sizin
işiniz**:

| Durum | Ne yapılır |
|---|---|
| Değişiklik **istenmeyen** bir regresyon | Kodu düzeltin. Farkı `app/build/outputs/roborazzi/*_compare.png` dosyasında yan yana görürsünüz; CI'da aynı dosyalar `screenshot-diffs` artefaktındadır. |
| Değişiklik **bilinçli** bir tasarım kararı | Altınları yenileyin ve **diff'i PR'da gözden geçirin** — yenilenen her görüntü bir tasarım kararıdır, gözden kaçan bir kırpılma da öyle görünür. |

### Altınlar nasıl yenilenir — **kendi makinenizde değil**

Altın görüntüler **yalnız Linux'ta**, GitHub Actions üzerinde üretilir:
Actions → **Screenshot Record** → `Run workflow` → dal adını girin. Workflow
altınları yeniler ve dalınıza commit'ler.

Nedeni platform farkı: aynı Compose kodu Windows ve Linux'ta aynı yerleşimi
üretir ama metni farklı rasterize eder. Windows'ta kaydedilen altınların
tamamı Ubuntu'daki kapıda düşer — ölçüldü (ADR-0012 Karar 8). Tolerans
tanımlamak çözüm değil: gürültüyü yutacak bir eşik, bir kelimelik gerçek metin
değişikliğini de yutar.

Yerelde `recordRoborazziDebug` koşabilirsiniz ama ürettiği altınlar **CI'da
kabul edilmez**; yerel `verifyRoborazziDebug` de platform farkı yüzünden
yanıltıcı biçimde kırmızı görünebilir. Yerel koşunun anlamı "test hiç koşuyor
mu" kontrolüdür, gerçek yargı CI'dadır.

### Bilinmesi gereken tuzak

Roborazzi bayrakları olmadan `captureRoboImage` **hiçbir şey yapmaz**. Yani
ekran görüntüsü testleri düz `testDebugUnitTest` koşusunda yeşil görünür ama
hiçbir şeyi doğrulamaz — karşılaştırmayı yalnız `verifyRoborazziDebug` yapar
ve CI'da bu ayrı bir adımdır.

## Merge kuralları

`main` ve `develop` korumalıdır: doğrudan push, force-push ve silme kapalı;
PR'ın merge edilebilmesi için `build-test-lint` ve `gitleaks` check'leri yeşil
olmalıdır. `main` ayrıca yöneticiler için de zorunludur (`enforce_admins`).
Ayarların sürüm kontrolündeki karşılığı: [`docs/ci/`](docs/ci/).

Nightly cihaz testleri (`Device Tests`) merge'i **bloklamaz**; emülatör koşusu
uzun ve ortama duyarlı olduğu için required check değildir.

## Sürümleme

- **versionCode**: Her Play Store yüklemesinde monoton artar (Play zorunluluğu). `release/*` dalında geliştirici elle artırır.
- **versionName**: SemVer (`MAJOR.MINOR.PATCH`). Hata düzeltmesi PATCH, yeni özellik MINOR, kırıcı değişiklik MAJOR artırır (ör. `1.0.0`).
- **Git etiketi**: `v{versionName}` kalıbında (ör. `v1.0.0`). Tag push'u CI release workflow'unu tetikler.
- Release signing prosedürü: [`docs/release-signing.md`](docs/release-signing.md).


## Yerel geliştirme

Android Studio'da ▶ Run yeterlidir: debug kurulumu QA mock backend'i otomatik başlatır ve `adb reverse`'ü kurar (bkz. [README — QA mock backend](README.md#qa-mock-backend)).
