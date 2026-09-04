# Backend Sırları ve Rotasyon Prosedürü

> Kuruluş: 8 Ağustos 2026 (issue #1, kapsam maddesi 5).
> İlgili: [ADR-0006](adr/0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md),
> [ADR-0008](adr/0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md),
> [release-signing.md](release-signing.md) (imzalama anahtarları ayrı belgede).

Bu belge `:backend` servisinin çalışması için gereken sırları, nerede
durduklarını ve **nasıl döndürüleceğini** tanımlar.

## Temel kural

Hiçbir sır kaynak koda, APK'ya veya log'a girmez. Servis, modunun gerektirdiği
sır tanımlı değilse **bilinçli olarak açılmaz** — yanlış yapılandırmayla ayağa
kalkıp sessizce korumasız çalışmak, çökmekten daha kötüdür.

## Sır envanteri

| Sır | Ne işe yarar | Zorunlu olduğu mod | Rotasyon etkisi |
|---|---|---|---|
| `FRIDGE_WIZARD_API_KEY` | Paylaşılan anahtar doğrulaması | `AUTH_MODE=shared-key` | Tüm istemciler anında kırılır |
| `AUTH_TOKEN_SECRET` | Erişim belirteçlerinin HMAC imzası | `AUTH_MODE=integrity-token` | Dağıtılmış belirteçler geçersizleşir (≤15 dk etki) |
| `GOOGLE_SERVICE_ACCOUNT_EMAIL` | Play Integrity API kimliği | `integrity-token` (üretim) | Kesintisiz (yeni anahtar eklenip eskisi silinebilir) |
| `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY` | Servis hesabı özel anahtarı | `integrity-token` (üretim) | Kesintisiz (aynı) |
| `LLM_API_KEY` (veya `GEMINI_API_KEY`) | Tarif üretimi model çağrısı | Canlı LLM istenen her ortam | Yeni anahtar hazırlanıp geçilir, kesinti yok |
| `QUOTA_REDIS_URL` | Paylaşılan kota sayacının adresi; parola içerir | Birden çok örnek çalıştıran her ortam | Kesintisiz: eski adres okunmaz olduğunda örnek degrade moda düşer, yeni adresle düzelir |
| `QUOTA_KEY_SALT` | Kota anahtarının HMAC tuzu (ADR-0018 Karar 4) | `QUOTA_REDIS_URL` tanımlıysa **zorunlu** | Sayaçlar sıfırlanır (bir pencere boyunca kota gevşer); **tüm örneklerde aynı anda değişmeli** |
| `GOOGLE_WEB_CLIENT_ID` | Google ID token'ının `aud` kontrolü (issue #103) | Google ile giriş istenen ortam | Eski istemcilerin token'ları reddedilir; istemci sürümüyle birlikte planlanmalı |
| `ACCOUNT_ID_SALT` | Google `sub` → dahili hesap kimliği HMAC tuzu | `GOOGLE_WEB_CLIENT_ID` tanımlıysa **zorunlu** | **Tüm hesap kimlikleri değişir.** Rotasyon rutin değildir; #104 sunucuda veri tutmaya başladığında bir migrasyon işidir |

`GOOGLE_WEB_CLIENT_ID` teknik olarak sır değildir (APK'dan zaten okunabilir) ama
diğerleriyle aynı yerden verilir: yapılandırmanın tek kaynağı olsun.

**`ACCOUNT_ID_SALT` neden `AUTH_TOKEN_SECRET`'ten türetilmiyor:** rotasyon
semantikleri karşıt. `AUTH_TOKEN_SECRET` istendiği zaman döndürülebilir —
belirteçler 15 dakika yaşıyor, en kötüsü kullanıcı bir kez yeniden takas yapar.
`ACCOUNT_ID_SALT` ise kalıcı kimliği belirler; ikisini aynı sırra bağlamak,
rutin bir güvenlik işlemini sessiz bir veri kaybına çevirirdi.

**İkisi birlikte verilir.** Yalnız biri tanımlıysa servis açılmaz: `aud`
kontrolsüz doğrulama ya da tuzsuz hesap kimliği demek olurdu.

`QUOTA_KEY_SALT` neden sır: tuzun amacı, depoya yazılan anahtarın ham
IP'ye geri çevrilememesidir. Tuz sızarsa IPv4 uzayı (2^32) dakikalar içinde
taranır ve depo yeniden kişisel veri taşımaya başlar.

**Rotasyon tuzağı:** tuz örnekler arasında farklıysa her örnek ayrı anahtara
yazar ve paylaşılan sayaç sessizce hiçbir şey yapmaz. Cloud Run revizyonu
atomik olduğu için normal dağıtımda sorun yoktur; elle `--update-env-vars`
yapılırken tüm servisler tek komutta güncellenmeli.

### Sır olmayan yapılandırma

Bunlar gizli değildir, ortam değişkeni olarak verilir ve belgelenebilir:
`PORT`, `AUTH_MODE`, `AUTH_TOKEN_TTL_SECONDS`, `ANDROID_PACKAGE_NAME`,
`RATE_LIMIT_REQUESTS`, `RATE_LIMIT_WINDOW_SECONDS`, `LLM_MODEL`,
`QUOTA_KEY_PREFIX`.

## Nerede durur

| Ortam | Kaynak |
|---|---|
| Yerel geliştirme | Kabuk ortam değişkeni veya IDE run configuration. **`local.properties`'e yazılmaz** — o dosya Android istemcisinindir. |
| CI (kontrat testleri) | Gerek yok: testler sahte doğrulayıcı ve sabit test anahtarı kullanır. |
| Staging / Production | Dağıtım hedefinin secret deposu (ADR-0009 ile kesinleşecek). Ortam değişkeni olarak enjekte edilir. |
| Yedek | Parola yöneticisi. Kurtarma yolu tek değilse sır kaybı hizmet kaybına dönüşür. |

## Üretim sırlarını hazırlama

```bash
# AUTH_TOKEN_SECRET — en az 32 karakter (AccessTokenService bunu zorunlu kılar)
openssl rand -base64 48
```

`GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY` çok satırlıdır. Ortam değişkenine
yazarken satır sonları `\n` olarak kaçırılır; kod her iki biçimi de kabul eder
(`ServiceAccountTokenProvider.parsePrivateKey`).

## Rotasyon prosedürleri

### `AUTH_TOKEN_SECRET`

Etki penceresi belirteç ömrü kadardır (varsayılan 15 dk).

1. Yeni sırrı üret (`openssl rand -base64 48`).
2. Ortam değişkenini güncelle ve servisi yeniden başlat.
3. Eski sırla imzalanmış belirteçler `INVALID_AUTH_TOKEN` alır; istemci
   `/api/v1/auth/token` ile yenisini alır ve akış kendiliğinden düzelir.
4. Eski sırrı parola yöneticisinden sil.

> [!NOTE]
> Kesintisiz rotasyon (eski sırrı bir süre doğrulamada kabul etmek) bilinçli
> olarak **uygulanmadı**: 15 dakikalık pencerede istemci zaten belirteç
> yeniliyor ve iki sırrı aynı anda geçerli tutmak saldırı yüzeyini büyütür.

### `LLM_API_KEY`

Kesintisiz yapılabilir.

1. Google AI Studio / Cloud Console'da **yeni** anahtar üret.
2. Yeni anahtarı staging'e ver, `/health` ve bir tarif isteğiyle doğrula.
3. Production ortam değişkenini güncelle, servisi yeniden başlat.
4. Eski anahtarı konsoldan **sil** (devre dışı bırakmak yetmez).
5. Kota ve bütçe alarmının yeni anahtara bağlı olduğunu doğrula.

### `FRIDGE_WIZARD_API_KEY`

> [!CAUTION]
> Bu anahtar `shared-key` modundadır ve döndürülmesi **tüm kurulu
> istemcileri kırar**. Üretimde bu modun kullanılmama sebebi tam olarak budur
> (ADR-0006 Karar 4). Yerel/QA dışında bir yerde bu anahtara bağımlıysanız,
> rotasyondan önce `integrity-token` moduna geçin.

1. Yeni anahtarı üret.
2. QA fikstürü ve TestSprite yapılandırmasını güncelle.
3. Servisi yeniden başlat.

### Servis hesabı anahtarı (Play Integrity)

Kesintisiz yapılabilir; Google servis hesapları birden çok anahtarı aynı anda
kabul eder.

1. Cloud Console → IAM → Servis hesapları → **yeni anahtar** oluştur (JSON).
2. `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY` ve `..._EMAIL` değerlerini güncelle,
   servisi yeniden başlat.
3. Bir bütünlük doğrulamasının geçtiğini staging'de doğrula.
4. **Eski anahtarı Cloud Console'dan sil.**

## Sızıntı durumunda müdahale sırası

Sıra maliyet ve etkiye göredir; en pahalı olan önce durdurulur.

1. **`LLM_API_KEY` sızdıysa — önce onu iptal et.** Doğrudan para harcanan tek
   sır budur. Konsoldan sil, yeni anahtar üret, bütçe alarmına bak
   (`docs/backend-monitoring.md`).
2. **`AUTH_TOKEN_SECRET` sızdıysa** — hemen döndür. Saldırgan geçerli belirteç
   üretebilir; pencere sırrı değiştirene kadar açıktır.
3. **Servis hesabı anahtarı sızdıysa** — Cloud Console'dan sil, yeni üret.
   Yetkisi yalnız Play Integrity kapsamıdır; başka kaynağa erişemez.
4. **`FRIDGE_WIZARD_API_KEY` sızdıysa** — yerel/QA kapsamındaysa aciliyeti
   düşüktür; üretimde kullanılıyorsa önce `integrity-token` moduna geç.
5. Her durumda: git geçmişine girip girmediğini kontrol et.
   ```bash
   gh workflow run security-scan.yml
   ```
6. Olayı `TEST_LOG.md`'ye tarih ve etki penceresiyle kaydet.

## Sızıntıya karşı otomatik korumalar

| Koruma | Nerede | Neyi yakalar |
|---|---|---|
| gitleaks | `.github/workflows/security-scan.yml` — her PR/push + haftalık | Commit'lenen sır (tüm geçmiş taranır) |
| `.gitignore` | `*.p12`, `*.jks`, `*.keystore`, `local.properties` | Anahtar dosyalarının yanlışlıkla eklenmesi |
| Log filtresi | `RequestContext` erişim satırı | Gövde, başlık ve sorgu dizesi loglanmaz — API anahtarı log'a düşemez (`RequestLoggingTest`) |
| Açılış kontrolü | `ServerConfig.fromEnvironment` | Modun gerektirdiği sır yoksa servis açılmaz |

> [!IMPORTANT]
> Yeni bir sır eklendiğinde: (1) bu tabloya satır ekle, (2) rotasyon
> prosedürünü yaz, (3) log'a düşmediğini doğrula, (4) gitleaks'in yakalayacağı
> bir biçimde olduğundan emin ol.
