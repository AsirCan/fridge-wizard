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
3. **CI Depolama:** GitHub Actions secrets üzerinde `RELEASE_KEYSTORE_BASE64`, `RELEASE_KEYSTORE_PASSWORD`, `RELEASE_KEY_ALIAS`, `RELEASE_KEY_PASSWORD` şeklinde saklanır. Pipeline sırasında `$RUNNER_TEMP/upload-keystore.p12` olarak decode edilir ve derleme sonrası `always()` adımıyla silinir.
4. **Sürümleme:** `versionCode` monoton artar, `versionName` SemVer (`MAJOR.MINOR.PATCH`) kalıbına uyar. `release/*` branch'inde manuel artırılır. Tag push (`v*`) CI `release.yml` workflow'unu tetikler; workflow tag ile `versionName`'i karşılaştırır ve uyuşmazsa derlemeden önce durur.
5. **İmzasızlık bir hata durumudur (8 Ağu 2026 revizyonu):** İlk kurulumda keystore çözülemediğinde AGP sessizce imzasız çıktı üretiyor, doğrulama adımı da bunu yakalayamıyordu. `-PrequireReleaseSigning=true` bayrağı yapılandırma aşamasında kırar ve release pipeline'ı bu bayrağı her zaman verir; bayraksız yerel çağrılarda imzasız derlemeye izin devam eder (aşağıdaki "Olumlu" maddesi).
6. **İmza doğrulaması çıktı metnine bakar:** `jarsigner -verify` imzasız arşivde de exit 0 döndüğü, `-strict` ise self-signed upload key'i reddettiği için AAB doğrulaması çıktıda `jar verified` arar. `minSdk = 24` ile AGP release APK'da v1 imzasını kapattığından APK `apksigner verify` ile doğrulanır.
7. **`mapping.txt` public yayımlanmaz:** R8 eşleme tablosu GitHub Release asset'i yerine `actions/upload-artifact` ile 90 gün saklanan private workflow artefaktına yazılır; release asset'leri depo görünürlüğünü takip ettiği için depo herkese açıldığında sızardı.

---

## 4. Sonuçlar

### Olumlu
- Keystore veya parola hiçbir zaman git geçmişine girmez (`.gitignore` + gitleaks korumalı).
- Keystore olmadığı durumlarda `assembleRelease` imzasız build üretir ve geliştiricilerin yerel derlemeleri (özellikle R8 doğrulaması) kırılmaz — ama bu izin artık `requireReleaseSigning` bayrağıyla release yolundan ayrılmıştır.
- Upload Key kaybedilse bile Google Play Console üzerinden sıfırlanabilir.
- CI üzerinden otomatik imzalı AAB ve APK üretilir; imzasızlık üç ayrı noktada (yapılandırma bayrağı, jarsigner çıktı kontrolü, apksigner) yakalanır.

### Riskler ve Önlemler
- **Secret Sızıntısı:** Gitleaks CI taraması ve `.gitignore` ile önlenmiştir.
- **Keystore Kaybı:** Sıfırlama süreci `docs/release-signing.md` belgesinde adım adım tanımlanmıştır.
