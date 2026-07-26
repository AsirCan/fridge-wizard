<!--
  PR şablonu (issue #29). Kontrol listesi CONTRIBUTING.md'deki Definition of
  Done özetiyle aynı kaynaktan gelir; oradaki değişiklik buraya da yansımalı.
  İlgisiz maddeyi silme — "yok/gerekmiyor" diye işaretle ki atlanmadığı belli olsun.
-->

## Ne değişti?

<!-- Bir paragraf: ne yapıldı ve neden. Uzun gerekçe ADR'ye gider. -->

Closes #

## Nasıl doğrulandı?

<!--
  Komut + sonuç yaz, "test ettim" yetmez. Örnek:
  `gradlew.bat testDebugUnitTest` → 131 test, 0 hata
-->

| Kontrol | Komut | Sonuç |
|---|---|---|
| Unit test | `gradlew.bat testDebugUnitTest` | |
| Lint | `gradlew.bat lintDebug` | |
| Cihaz testi (davranış değiştiyse) | `gradlew.bat connectedDebugAndroidTest` | |

## Kontrol listesi

### Kalite kapıları

- [ ] Unit testler yeşil; cihaz davranışı değiştiyse instrumented testler de koşuldu
- [ ] `lintDebug` 0 hata
- [ ] Yeni davranış en az bir otomatik testle bağlandı (TDD tercih edilir)
- [ ] `TEST_LOG.md` bu değişikliğin kanıtıyla güncellendi

### Kullanıcıya görünen yüzey

- [ ] TR/EN kaynaklar eksiksiz; hard-coded kullanıcı metni yok (`HardcodedText`, `MissingTranslation` hata seviyesinde)
- [ ] Loading / error / empty / offline durumları ele alındı
- [ ] Erişilebilirlik: TalkBack etiketleri, 48dp dokunma hedefi, dinamik font ölçeği
- [ ] Locale duyarlı biçimlendirme (sayı, tarih, miktar) bozulmadı

### Güvenlik ve gizlilik

- [ ] Gizli bilgi (anahtar, token, kişisel veri) commit'lenmedi
- [ ] Yeni kişisel veri işleniyorsa gizlilik etkisi issue'da kaydedildi
- [ ] Yeni bağımlılık eklendiyse lisansı ve tedarik zinciri riski gözden geçirildi

### Dokümantasyon

- [ ] Gerekiyorsa README güncellendi ([README bakım rehberi](../README.md#readme-bakım-rehberi) — özellik durumu `✅ / 🧩 / ⏳ / ⚠️` ayrımı korundu)
- [ ] Gerekiyorsa ROADMAP durumu güncellendi
- [ ] Mimari karar verildiyse ADR eklendi ([docs/adr/README.md](../docs/adr/README.md))

## Notlar

<!-- Bilinen sınırlar, takip issue'ları, gözden kaçmasını istemediğin yerler. -->
