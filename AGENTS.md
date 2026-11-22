# AGENTS.md

Bu depoda çalışan **tüm** AI kodlama araçları için giriş noktası.

> **Tek kaynak: [`CLAUDE.md`](CLAUDE.md).** Çalışmaya başlamadan önce onu oku.
> Bu dosya yalnız özet ve yönlendirmedir; kural değişikliği `CLAUDE.md`'ye
> yazılır, buraya kopyalanmaz.

## Değiştirmeden önce oku

| Konu | Kaynak |
|---|---|
| İş akışı kuralları, bağımlılık PR'ı prosedürü | [`CLAUDE.md`](CLAUDE.md) |
| Branch modeli, commit biçimi, PR kontrol listesi | [`CONTRIBUTING.md`](CONTRIBUTING.md) |
| CI pipeline'ları ve branch protection | [`docs/ci-cd.md`](docs/ci-cd.md) |
| Test politikası ve sürüm tablosu | [`TEST_LOG.md`](TEST_LOG.md) |
| Mimari kararlar | [`docs/adr/`](docs/adr/) |

## Pazarlıksız kurallar

1. **Depo dili Türkçe** — kod yorumları, commit mesajları, PR açıklamaları,
   belgeler. Kullanıcıya görünen metinlerde hard-coded string yok; TR/EN
   kaynaklar eksiksiz.
2. **Commit ve PR'lara AI imzası eklenmez** — co-author satırı, "Generated
   with…" footer'ı yok.
3. **`main` ve `develop`'a doğrudan push yok.** Varsayılan dal `develop`;
   iş `feature/*` veya `fix/*` dalında yapılır, PR ile döner.
4. **Yeşil CI "doğrulandı" demek değildir.** Pipeline `assembleRelease`
   (R8) ve cihaz testlerini koşmaz. Ayrıntı: `CLAUDE.md` § "İş akışı".
5. **Issue/PR açmadan önce açık olanlara bak** (`gh issue list`,
   `gh pr list`) — kopya açma.
6. **`TEST_LOG.md`'yi merge öncesi güncelle.** Koşulmayan test başarılı
   sayılmaz; nedeniyle birlikte ayrı satırda kaydedilir. Dosyayı bütün
   olarak okuma; girişi şablonla `## Son Durum` altına ekle.
7. **Testi dışlayarak yeşile boyama.** Kapsam dışına almak bazen doğrudur,
   ama açıkça raporlanır ve kalıcı çözüm için issue açılır.
8. **Issue bitene kadar tek dal.** Çok maddeli issue'da madde başına commit
   at, PR'ı sonda `Closes #N` ile aç. CI ve cihaz testleri bir kez koşulur.
9. **CI sonucunu `scripts/ci-ozet.sh <pr-no|run-id>` ile oku.** Ham log
   okuma; `skipped` işler ayrı listelenir.

## Sık kullanılan komutlar

```bash
gradlew.bat testDebugUnitTest        # unit testler
gradlew.bat lintDebug                # 0 hata politikası
gradlew.bat assembleRelease          # R8 + shrinker — CI bunu koşmaz
gradlew.bat connectedDebugAndroidTest # bağlı cihaz/emülatörde instrumented
gradlew.bat ciPixel8DebugAndroidTest # GMD emülatöründe (CI ile aynı)
gradlew.bat devUp                    # QA mock backend + adb reverse
```
