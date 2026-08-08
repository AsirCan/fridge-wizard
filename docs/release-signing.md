# Release Signing Prosedürü

> Kuruluş: 8 Ağustos 2026 (issue #6).
> Bu belge üretim imzalama anahtarlarının yönetim prosedürünü tanımlar.

## Mimari

```text
┌─────────────────────────────────────────────────────────┐
│                  Google Play Console                     │
│                                                          │
│  App Signing Key (Google yönetir — biz dokunmayız)       │
│       │                                                  │
│       ▼                                                  │
│  Upload Key (biz yönetiriz)                              │
│       │                                                  │
│       ▼                                                  │
│  AAB'yi upload key ile imzala → Play upload key'i        │
│  doğrular → app signing key ile yeniden imzalar          │
│  → kullanıcıya dağıtır                                   │
└─────────────────────────────────────────────────────────┘
```

**İki anahtarlı model (Play App Signing):**

| Anahtar | Kim yönetir | Kaybedilirse |
|---|---|---|
| App signing key | Google | Kurtarılamaz ama Google kaybetmez |
| Upload key | Biz | Play Console'dan sıfırlanabilir |

## Upload Keystore Konumu ve Erişim

| Ortam | Kaynak | Detay |
|---|---|---|
| Yerel geliştirme | `local.properties` → `release.storeFile` | Dosya proje dışında: `~/.android-keystores/upload-keystore.p12` |
| CI (GitHub Actions) | `RELEASE_KEYSTORE_BASE64` secret | Base64 decode → geçici dosya → iş bitince silinir |
| Yedek | Parola yöneticisi | Keystore dosyası + parolalar burada da saklanır |

## Yerel Release Build

```powershell
# 1. local.properties'te signing bilgileri tanımlı olmalı
# 2. İmzalı AAB üret
.\gradlew.bat bundleRelease

# 3. İmzayı doğrula
jarsigner -verify app\build\outputs\bundle\release\app-release.aab
```

## CI Release Build

Git tag'i push edildiğinde `.github/workflows/release.yml` otomatik çalışır:

```powershell
# Sürüm artır (build.gradle.kts'te versionCode ve versionName)
# Commit ve tag oluştur
git tag v1.0.0
git push origin v1.0.0
# → CI tetiklenir → GitHub Release + imzalı AAB/APK + mapping.txt
```

## Sürüm Artış Prosedürü

1. `develop`'tan `release/v1.x.x` branch'i aç
2. `app/build.gradle.kts`'te `versionCode` +1, `versionName` güncelle (SemVer)
3. `CHANGELOG.md` güncelle (varsa)
4. PR aç → `develop`'a merge
5. `develop` → `main` PR aç → merge
6. `main`'de tag oluştur: `git tag v1.x.x && git push origin v1.x.x`
7. CI release workflow çalışır → GitHub Release
8. AAB'yi Play Console'a yükle

## Upload Key Kaybı / Çalınması Durumunda Reset

> [!CAUTION]
> Upload key çalındıysa (yetkisiz kişi AAB imzalayıp yükleyebilir) hemen sıfırla.
> Upload key kaybedildiyse (keystore dosyası silinmiş/bozulmuş) yeni key üretip sıfırla.

### Adım 1 — Yeni upload keystore üret

```powershell
keytool -genkeypair `
  -alias upload-v2 `
  -keyalg RSA `
  -keysize 2048 `
  -validity 10000 `
  -storetype PKCS12 `
  -keystore "$env:USERPROFILE\.android-keystores\upload-keystore-v2.p12"
```

### Adım 2 — Yeni upload key'in sertifikasını çıkar (PEM)

```powershell
keytool -exportcert `
  -alias upload-v2 `
  -keystore "$env:USERPROFILE\.android-keystores\upload-keystore-v2.p12" `
  -rfc `
  -file upload-v2.pem
```

### Adım 3 — Play Console'da upload key sıfırla

1. Play Console → Setup → App signing
2. "Request upload key reset" tıkla
3. `upload-v2.pem` dosyasını yükle
4. Google onay e-postası gönderir (genelde 1-3 iş günü)

### Adım 4 — Onay geldikten sonra

1. `local.properties`'i yeni keystore yoluna güncelle
2. GitHub Actions secrets'ı yeni keystore ile güncelle:
   - `RELEASE_KEYSTORE_BASE64` → yeni dosyanın base64'ü
   - `RELEASE_KEYSTORE_PASSWORD` → yeni parola
   - `RELEASE_KEY_ALIAS` → `upload-v2`
   - `RELEASE_KEY_PASSWORD` → yeni parola
3. Eski keystore'u arşivle (silme — audit trail için sakla)

### Adım 5 — Doğrulama

```powershell
.\gradlew.bat bundleRelease
jarsigner -verify app\build\outputs\bundle\release\app-release.aab
```

Yeni key ile imzalı AAB'yi Play Console'a test yüklemesiyle doğrula.

## Erişim Matrisi

| Kişi / Sistem | Keystore dosyası | Keystore parolası | Play Console |
|---|---|---|---|
| Proje sahibi (AsirCan) | ✅ | ✅ | ✅ |
| GitHub Actions CI | ✅ (base64 secret) | ✅ (secret) | ❌ |
| Diğer geliştiriciler | ❌ | ❌ | Gerekirse davet |

## Güvenlik Kontrol Listesi

- [ ] Keystore dosyası proje dizininde değil (`~/.android-keystores/`)
- [ ] `.gitignore`'da `*.p12`, `*.jks`, `*.keystore` kuralları var
- [ ] `local.properties` `.gitignore`'da (zaten mevcut)
- [ ] Gitleaks CI'da taranıyor (zaten mevcut)
- [ ] Keystore ve parolalar parola yöneticisinde yedekli
- [ ] GitHub Actions secrets'ta keystore base64 ve parolalar tanımlı
- [ ] CI loglarında parola veya keystore içeriği görünmüyor (`jarsigner` çıktısı güvenli)
