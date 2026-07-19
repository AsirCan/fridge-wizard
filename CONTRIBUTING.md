# Katkı Rehberi

> Kuruluş: 19 Temmuz 2026. Bu belge branch modeli ve günlük çalışma akışının tek kaynağıdır; şablonlar ve CODEOWNERS için bkz. issue #29.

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

1. GitHub'dan issue seç (yoksa kabul ölçütleriyle aç; milestone/etiket ver).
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
- [ ] TR/EN kaynaklar eksiksiz; kullanıcıya görünen hard-coded metin yok
- [ ] Loading / error / empty / offline durumları ve erişilebilirlik (TalkBack, 48dp) ele alındı
- [ ] `TEST_LOG.md` güncellendi; gerekiyorsa README / ROADMAP / ADR de
- [ ] Gizli bilgi (anahtar, token, kişisel veri) commit'lenmedi

Ayrıntılı Definition of Ready / Definition of Done: [README — Kalite yaklaşımı](README.md#kalite-yaklaşımı). Süreç ilkeleri: [ROADMAP §18](ROADMAP.md).

## Sürümleme

`versionCode`/`versionName` yalnız `release/*` dalında artar; politika release signing prosedürüyle birlikte kesinleşecek (issue #6).

## Yerel geliştirme

Android Studio'da ▶ Run yeterlidir: debug kurulumu QA mock backend'i otomatik başlatır ve `adb reverse`'ü kurar (bkz. [README — QA mock backend](README.md#qa-mock-backend)).
