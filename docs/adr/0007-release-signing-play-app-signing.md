# ADR-0007: Release Signing Yapılandırması ve Play App Signing Yöntemi

> **Tarih:** 8 Ağustos 2026  
> **Durum:** Onaylandı  
> **İlişkili Issue:** #6  
> **Karar Vericiler:** AsirCan (Proje Sahibi)

---

## 1. Bağlam ve Sorun

Uygulamanın R8 sertleştirmesi ve cleartext koruması tamamlanmış durumdadır; ancak üretim imzalama anahtarları, imzalama yapılandırması (`signingConfigs.release`) ve Play App Signing prosedürü tanımlı değildir.

İmzasız veya geçici debug anahtarıyla imzalanmış APK/AAB çıktıları Google Play Store'a yüklenemez ve üretimde güvenle dağıtılamaz. Ayrıca keystore dosyalarının ve parolalarının sürüm kontrolüne sızmaması (gitleaks / security scan) garanti edilmelidir.

---

## 2. Değerlendirilen Seçenekler

### Seçenek A: Tek Anahtar Modeli (Klasik Android İmzalama)
- Uygulama geliştiricisi tek bir keystore üretir ve APK/AAB bu anahtarla imzalanır.
- **Dezavantaj:** Anahtar kaybedilirse uygulamanın yeni sürümleri yayınlanamaz (uygulama terk edilmek zorunda kalır). Anahtar sızarsa güvenlik tamamen çöker.

### Seçenek B: Google Play App Signing + Upload Key (Seçilen)
- Google Play Console üzerinde "Google-generated app signing key" kullanılır.
- Geliştirici yalnızca bir **Upload Key** tutar.
- AAB Upload Key ile imzalanarak Play Console'a yüklenir. Play Console yüklemeyi doğrular ve Google'ın kendi güvenli ortamındaki App Signing Key ile yeniden imzalayarak kullanıcılara sunar.
- **Avantaj:** Upload Key kaybedilirse veya sızarsa Play Console üzerinden sıfırlama talebinde bulunulabilir (`upload key reset`). App Signing Key hiçbir zaman kaybedilmez.

---

## 3. Karar

**Seçenek B (Play App Signing + Upload Key)** kabul edilmiştir.

1. **Upload Keystore Formatı:** PKCS12 (`.p12`), RSA 2048-bit, 10.000 gün geçerlilik.
2. **Yerel Depolama:** Keystore dosyası proje dizini dışında tutulur (`~/.android-keystores/upload-keystore.p12`). `local.properties` dosyasında `release.storeFile`, `release.storePassword`, `release.keyAlias`, `release.keyPassword` tanımlanır.
3. **CI Depolama:** GitHub Actions secrets üzerinde `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` şeklinde saklanır. Pipeline sırasında `/tmp/upload-keystore.p12` olarak decode edilir ve derleme sonrası `always()` adımıyla silinir.
4. **Sürümleme:** `versionCode` monoton artar, `versionName` SemVer (`MAJOR.MINOR.PATCH`) kalıbına uyar. `release/*` branch'inde manuel artırılır. Tag push (`v*`) CI `release.yml` workflow'unu tetikler.

---

## 4. Sonuçlar

### Olumlu
- Keystore veya parola hiçbir zaman git geçmişine girmez (`.gitignore` + gitleaks korumalı).
- Keystore olmadığı durumlarda `assembleRelease` imzasız build üretir ve geliştiricilerin yerel derlemeleri kırılmaz.
- Upload Key kaybedilse bile Google Play Console üzerinden sıfırlanabilir.
- CI üzerinden otomatik imzalı AAB, APK ve `mapping.txt` (R8 deobfuscation) GitHub Release olarak üretilir.

### Riskler ve Önlemler
- **Secret Sızıntısı:** Gitleaks CI taraması ve `.gitignore` ile önlenmiştir.
- **Keystore Kaybı:** Sıfırlama süreci `docs/release-signing.md` belgesinde adım adım tanımlanmıştır.
