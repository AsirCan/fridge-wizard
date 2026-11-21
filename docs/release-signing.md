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
# 1. local.properties'te signing ve üretim yapılandırma bilgileri tanımlı olmalı
# 2. İmzalı üretim AAB'si üret — bayraklar, girdi eksikse yapılandırma aşamasında build'i kırar
.\gradlew.bat bundleRelease -PrequireReleaseSigning=true -PrequireProductionConfig=true -PsignInEnabled=false

# 3. İmzayı doğrula (aşağıdaki uyarıyı mutlaka oku)
jarsigner -verify app\build\outputs\bundle\release\app-release.aab
```

**Release derleme bayrakları (`app/build.gradle.kts`, issue #6 / #230):**

| Bayrak | Ne zaman açılır | Açıkken neyi zorunlu kılar |
|---|---|---|
| `-PrequireReleaseSigning=true` | `release.yml` ve mağazaya yüklenecek yerel üretim paketlerinde | Upload keystore (`RELEASE_KEYSTORE_FILE` / `release.storeFile`) ve parolaları. Kapalıyken yerel R8 doğrulaması (`gradlew.bat assembleRelease`) imzasız çıktı üretebilir |
| `-PrequireProductionConfig=true` | `release.yml` ve mağazaya yüklenecek yerel üretim paketlerinde (`ProductionConfigGate`) | `API_URL_PRODUCTION` (`api.url.production`, `api.invalid` olamaz), `PRIVACY_POLICY_URL` (`privacy.policy.url`, `privacy.invalid` olamaz) ve açık `-PsignInEnabled` kararı. Kapalıyken yerel `assembleRelease` yer tutucu adreslerle çalışır |
| `-PsignInEnabled=true\|false` | `-PrequireProductionConfig=true` ile birlikte **zorunlu** karar girdisi | `false` iken (v1.0 kararı, issue #236) boş `GOOGLE_WEB_CLIENT_ID` geçerlidir ve giriş kapatılır; `true` iken `GOOGLE_WEB_CLIENT_ID` (`google.web.client.id`) zorunludur; hiç verilmezse derleme kırılır |

> [!CAUTION]
> **`jarsigner -verify`'ın çıkış koduna güvenme.** İmzasız bir arşivde
> `jar is unsigned.` yazar ve yine de **0** döner. Tek geçerli ölçüt çıktının
> `jar verified.` içermesidir; gördüğün başka her şey (özellikle
> `jar is unsigned.`) başarısızlıktır.
>
> `-strict` de çözüm değildir: upload key self-signed olduğu için
> `chainNotValidated` sayılır ve **doğru imzalanmış** AAB'yi exit 4 ile
> reddeder. Çıktıdaki "self-signed" ve "certificate chain is invalid"
> uyarıları Play App Signing modelinde **beklenen** durumdur.

APK'yı aynı komutla doğrulama: `minSdk = 24` olduğu için AGP release APK'da
v1 (JAR) imzasını kapatır, APK jarsigner'a imzasız görünür. APK için doğru
araç `apksigner`'dır:

```powershell
& "$env:ANDROID_HOME\build-tools\37.0.0\apksigner.bat" verify --verbose `
  app\build\outputs\apk\release\app-release.apk
```

## CI Release Build

Git tag'i push edildiğinde `.github/workflows/release.yml` otomatik çalışır:

```powershell
# Sürüm artır (build.gradle.kts'te versionCode ve versionName)
# Commit ve tag oluştur — tag, versionName ile birebir eşleşmeli: v{versionName}
git tag v1.0.0
git push origin v1.0.0
# → CI tetiklenir → GitHub Release + imzalı AAB/APK
```

Workflow ilk adımda tag'i `app/build.gradle.kts`'teki `versionName` ile
karşılaştırır ve uyuşmazsa **derlemeden önce** durur; böylece `v1.2.0` etiketli
ama içinde `versionName = "1.0.0"` yazan artefakt üretilemez.

`mapping.txt` bilinçli olarak GitHub Release'e eklenmez: release asset'leri depo
görünürlüğünü takip eder ve depo herkese açıldığında R8 deobfuscation tablosu da
public olurdu. Dosya workflow çalışmasının `r8-mapping-<tag>` artefaktından
indirilir (90 gün) ve Play Console → App bundle explorer üzerinden yüklenir.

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
.\gradlew.bat bundleRelease -PrequireReleaseSigning=true
jarsigner -verify app\build\outputs\bundle\release\app-release.aab
```

Çıktıda **`jar verified.`** görmelisin (yukarıdaki CAUTION kutusu: çıkış kodu
imzasız arşivde de 0'dır). Yeni key ile imzalı AAB'yi Play Console'a test
yüklemesiyle doğrula.

## Google OAuth Client Kaydı — dört SHA-1 (issue #103, ADR-0021)

Google ile giriş, Cloud Console'da **paket adı + SHA-1** çifti olarak kayıtlı bir
Android OAuth client ister. İmzalama kimliği başına ayrı bir girdi gerekir ve
eksik olan hiçbir derleme hatası üretmez — giriş yalnız o kimlikle imzalanmış
kurulumda sessizce çalışmaz.

| # | İmzalama kimliği | Paket adı | SHA-1 nereden |
|---|---|---|---|
| 1 | Debug keystore | `com.fridgewizard.app` | `keytool -list -v -keystore ~/.android/debug.keystore -alias androiddebugkey -storepass android` |
| 2 | **Debug keystore (staging)** | `com.fridgewizard.app.staging` | Aynı SHA-1, **farklı paket adı** → **ayrı girdi**. `applicationIdSuffix = ".staging"` yüzünden; en kolay atlanan madde |
| 3 | Upload key | `com.fridgewizard.app` | `keytool -list -v -keystore <upload.jks> -alias <alias>` |
| 4 | **Play App Signing sertifikası** | `com.fridgewizard.app` | Play Console → Yayınlama → Uygulama bütünlüğü → Uygulama imzalama anahtarı sertifikası |

**4. madde unutulursa giriş yalnız Play'den kurulan sürümde çalışmaz** ve hiçbir
yerel testte görünmez — APK'yı Play yeniden imzaladığı için imza, upload key'inki
değil o sertifikanınkidir (ADR-0007).

Ayrıca **web** client ID gerekir (Android client ID değil): ID token'ın `aud`
talebi ona eşit olur ve sunucu tam olarak bunu doğrular. İstemcide
`google.web.client.id` / `GOOGLE_WEB_CLIENT_ID`, backend'de aynı adlı ortam
değişkeni olarak verilir (bkz. `docs/backend-secrets.md`).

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
