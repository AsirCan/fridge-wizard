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
| `GOOGLE_SERVICE_ACCOUNT_EMAIL` | Play Integrity API kimliği | `APP_ENV` = staging/production (açılış kapısı) | Kesintisiz (yeni anahtar eklenip eskisi silinebilir) |
| `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY` | Servis hesabı özel anahtarı | `APP_ENV` = staging/production (açılış kapısı) | Kesintisiz (aynı) |
| `LLM_API_KEY` (veya `GEMINI_API_KEY`) | Tarif üretimi ve malzeme tanıma model çağrısı | `APP_ENV` = staging/production; canlı LLM istenen her ortam | Yeni anahtar hazırlanıp geçilir, kesinti yok |
| `QUOTA_REDIS_URL` | Paylaşılan kota sayacının adresi; parola içerir | `APP_ENV=production` iken **zorunlu**; birden çok örnek çalıştıran her ortam | Kesintisiz: eski adres okunmaz olduğunda örnek degrade moda düşer, yeni adresle düzelir |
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
`RATE_LIMIT_REQUESTS`, `RATE_LIMIT_WINDOW_SECONDS`, `ACCOUNT_QUOTA_REQUESTS`,
`ACCOUNT_QUOTA_WINDOW_SECONDS`, `LLM_MODEL`, `LLM_THINKING_BUDGET`,
`QUOTA_KEY_PREFIX`.

#### Ortam ve kötüye kullanım ayarları

Aşağıdakiler sır değildir ama **katı ayrıştırılır**: geçersiz bir değer
varsayılana düşmez, `ServerConfig.fromEnvironment` hata verir ve servis
açılmaz. Bir yazım hatası sessizce "kota kapalı" ya da "bütün çağıranlar tek
kovada" demeye dönüşmemelidir.

| Değişken | Varsayılan | Davranış |
|---|---:|---|
| `APP_ENV` | `development` | `development` \| `staging` \| `production`. `staging`/`production` **fail-closed** açılır; ayrıntı: § [Dağıtım ortamı ve açılış kapısı](#dağıtım-ortamı-ve-açılış-kapısı-app_env). |
| `ANDROID_PACKAGE_NAME` | — | `AUTH_MODE=integrity-token` iken **zorunlu**. Play Integrity kararındaki `requestPackageName` bununla eşleşmelidir. `backend-deploy.yml`, `DEPLOY_ENV`'e göre staging'de `com.fridgewizard.app.staging`, production'da `com.fridgewizard.app` üretir (issue #231). |
| `TRUSTED_PROXY_HOPS` | `0` | `0..5`. Önümüzdeki güvenilen vekil sayısı. İstemci adresi `X-Forwarded-For` zincirinin **sondan** N. değeridir; `0` = başlık hiç okunmaz (yerel/vekil yok). |
| `IP_RATE_LIMIT_REQUESTS` | `300` | Adres başına kaba fren, `RATE_LIMIT_WINDOW_SECONDS` penceresinde. Kimlik başına kotadan (`RATE_LIMIT_REQUESTS`, 30) **ayrıdır**: birçok mobil kullanıcı aynı operatör NAT adresini paylaşır. IPv6 adresler /64 önekiyle kovalanır. |
| `ACCOUNT_QUOTA_REQUESTS` | — (kapalı) | Giriş yapmış kullanıcılar için uzun pencereli (`ACCOUNT_QUOTA_WINDOW_SECONDS`, varsayılan 24 sa) hesap kotası (issue #146, ADR-0022). Boş veya tanımsızsa katman **kapalıdır** (yalnız kısa pencereli kota işler). Pozitif tam sayı değilse servis **açılmaz**. Sayı verildiği hâlde `GOOGLE_WEB_CLIENT_ID` boşsa servis açılır ancak katmanın hiç tetiklenemeyeceği **hata seviyesinde loglanır**. |
| `LLM_DAILY_REQUEST_LIMIT` | — (`production`'da **zorunlu**) | Model çağıran isteklerin (tarif üretimi, malzeme tanıma) **servis genelinde** günlük tavanı. Aşılırsa 429 + `Retry-After`. **`APP_ENV=production` iken zorunludur**: eksik veya boşsa hem `backend-deploy.yml` `verify` ön kontrolü (`vars.LLM_DAILY_REQUEST_LIMIT_PROD`) imaj gönderilmeden dağıtımı durdurur (`::error::`) hem de sunucu açılışı reddeder (`checkDeploymentReadiness`, issue #231) — bütçe alarmı harcamayı durdurmaz, tavan durdurur. `staging`'de boş/tanımsızsa `verify` uyarı düşer (`::warning::`), servis tavan olmadan açılır ve durumu **hata olarak loglar**. Geçersiz/sıfır/negatif değerde servis hiçbir ortamda açılmaz. |
| `LLM_THINKING_BUDGET` | — (model varsayılanı) | Düşünen modellerin çağrı başına düşünme token bütçesi (issue #11, #231). Boş veya tanımsızsa model varsayılanında kalır (gecikme ve maliyet artabilir). |
| `INTEGRITY_NONCE_REQUIRED` | `false` | `true`/`false`. `true` iken sunucu nonce'u taşımayan Play Integrity belirteçleri reddedilir; yalnız nonce gönderen istemci sürümü kullanıcılara ulaştıktan sonra açılır (aşağısı). |

**`TRUSTED_PROXY_HOPS` neden başlığa koşulsuz güvenmiyor:** `X-Forwarded-For`
istemcinin yazabildiği bir başlıktır. Güvenilecek değer, **bizim**
vekillerimizin listenin sonuna eklediği değerdir; zincir beklenen vekil
sayısından kısaysa doğrudan TCP eşine düşülür.

| Ortam | Beklenen değer | Gerekçe |
|---|---:|---|
| Yerel geliştirme, testler | `0` | Önünde vekil yok; başlık okunmaz |
| Cloud Run (doğrudan `*.run.app`) | `1` | Resmî Google belgeleri bu erişimde başlığın biçimini **yazmıyor**; ilk staging dağıtımında doğrulanmalı (aşağısı) |
| Global external Application Load Balancer arkasında | `2` | Biçim `[client-supplied,]CLIENT_IP,LB_IP` |

Dağıtım workflow'u `1` verir. Doğrulama, erişim logundaki `forwardedForCount`
alanıyla yapılır — bu alan **girdi sayısıdır**, adreslerin kendisi değil (KVKK):
`X-Forwarded-For` göndermeyen bir istekle sayı `1` görülüyorsa `1` doğrudur;
`2` görülüyorsa değer `2` olmalıdır. Alan `RequestContext` erişim satırına
yazılır; adresler hiçbir zaman loglanmaz.

#### Play Integrity nonce'u (`INTEGRITY_NONCE_REQUIRED`)

`integrity-token` modunda sunucu `POST /api/v1/auth/integrity-nonce` ile
tek kullanımlık bir nonce üretir. Yeni istemciler Play Integrity belirtecini bu
nonce'a bağlar: nonce 2 dakika yaşar, bir kez kullanılabilir ve Play nonce'u
base64url ile kodlanmış olarak taşınır.

- `INTEGRITY_NONCE_REQUIRED=false` (varsayılan): eski istemcilerin rastgele
  nonce'u kabul edilir, yani sürüm geçişi kullanıcıyı kilitlemez.
- `INTEGRITY_NONCE_REQUIRED=true`: sunucu nonce'u taşımayan belirteçler
  reddedilir. **Yalnız** nonce gönderen istemci sürümü kullanıcılara
  ulaştıktan sonra açılır.
- Biçimi tutan ama geçersiz/süresi dolmuş/ikinci kez kullanılmış **sunucu**
  nonce'u her iki durumda da reddedilir. Açık bırakmak bunu değiştirmez.

Doğrulama için Redis (`QUOTA_REDIS_URL`) gerekir; depo yoksa nonce yalnız
süresiyle korunur ve durum hata olarak loglanır.

## Dağıtım ortamı ve açılış kapısı (`APP_ENV`)

`APP_ENV` servisin **hangi yapılandırmayla açılmaya izin verdiğini** belirler.
`staging` ve `production` değerlerinde eksik yapılandırma servisi durdurur:
yanlış yapılandırmayla ayağa kalkıp sessizce korumasız çalışmak, çökmekten
daha kötüdür.

| `APP_ENV` | Zorunlu yapılandırma |
|---|---|
| `development` (varsayılan) | Yalnız modun kendi sırrı: `shared-key` → `FRIDGE_WIZARD_API_KEY`; `integrity-token` → `AUTH_TOKEN_SECRET` + `ANDROID_PACKAGE_NAME`. Eksik bütünlük doğrulayıcısı ve fikstür üreticisi kabul edilir. |
| `staging` | `AUTH_MODE=integrity-token`, `GOOGLE_SERVICE_ACCOUNT_EMAIL`, `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY`, `LLM_API_KEY` (veya `GEMINI_API_KEY`) |
| `production` | Yukarıdakilerin tamamı + `QUOTA_REDIS_URL` (veya `REDIS_URL`) + `LLM_DAILY_REQUEST_LIMIT` |

Bütün eksikler tek tek değil, **tek hata mesajında ve hep birlikte** listelenir:
sırları elle giren biri her denemede yalnız bir eksik öğrenseydi kurulum
döngüye girerdi. Hata adları listeler, **değerleri asla** yazmaz.

> [!IMPORTANT]
> **Değişen davranış (denetim bulgusu K6).** Önceden `APP_ENV` yoktu: servis
> hesabı tanımsızken `PermissiveIntegrityVerifier` (boş olmayan **her** dizeyi
> geçerli sayan doğrulayıcı), model anahtarı tanımsızken fikstür tarif üreteci
> ile açılıyordu ve durum yalnız loglanıyordu. `/health` `ok` derken kapı açık
> olabiliyordu. Bu yüzden staging/production artık açılmıyor; uyarıyı logdan
> okuyacak birini beklemek bir güvenlik önlemi değildir.

## Nerede durur

| Ortam | Kaynak |
|---|---|
| Yerel geliştirme | Kabuk ortam değişkeni veya IDE run configuration. **`local.properties`'e yazılmaz** — o dosya Android istemcisinindir. |
| CI (kontrat testleri) | Gerek yok: testler sahte doğrulayıcı ve sabit test anahtarı kullanır. |
| Staging / Production | Dağıtım hedefinin secret ve variable deposu: GitHub Actions secrets & variables → Cloud Run ortam değişkeni. `backend-deploy.yml` değerleri komut satırına yazmaz; `$RUNNER_TEMP` içinde **600 kipli JSON** dosyası (`env.json`) üretir, `--env-vars-file` ile geçirir ve iş sonunda siler. |
| Yedek | Parola yöneticisi. Kurtarma yolu tek değilse sır kaybı hizmet kaybına dönüşür. |

### `backend-deploy.yml` (`env.json`) girdi eşlemesi ve boş/eksik davranışları (issue #231)

`gcloud run deploy --env-vars-file` servisin ortam değişkenlerinin **tamamını**
`env.json` ile değiştirir; dosyada olmayan her değişken silinir. Bu yüzden
sunucunun okuduğu tüm dağıtım değişkenleri `env.json` içinde yer alır ve bu
sözleşme `BackendDeployEnvContractTest` ile korunur.

Ortama özgü tüm secret ve variable çiftleri adıma `_PROD` / `_STAGING` olarak
**ayrı** geçirilir ve seçim `env.json` üreten Python betiğinde `DEPLOY_ENV`'e
göre yapılır: production'da bir `*_PROD` kaynağı boşsa değer `""` kalır, **asla**
`*_STAGING` değerine düşmez (fail-closed).

> [!IMPORTANT]
> `_PROD` / `_STAGING` son ekli bu Actions variable ve secret'ları GitHub'da
> **depo düzeyinde** (Settings → Secrets and variables → Actions → Repository)
> tanımlanmalıdır, ortam (Environment) düzeyinde değil; `verify` işi
> `environment:` tanımlamadığı için ortam düzeyindeki değerleri göremez.
> Production'da `LLM_DAILY_REQUEST_LIMIT_PROD` ortam düzeyinde tanımlanırsa
> `verify` onu eksik sayıp dağıtımı durdurur.

| `env.json` anahtarı | GitHub Actions kaynağı (Staging / Production) | Tür | Boş / eksik olduğunda davranış |
|---|---|---|---|
| `ANDROID_PACKAGE_NAME` | `DEPLOY_ENV`'den otomatik (`com.fridgewizard.app.staging` / `com.fridgewizard.app`) | Türetilmiş | Boş olamaz (`AUTH_MODE=integrity-token` açılışta zorunlu kılar). Staging APK'sının `.staging` sonekiyle birebir eşleşir. |
| `ACCOUNT_ID_SALT` | `secrets.ACCOUNT_ID_SALT_STAGING` / `secrets.ACCOUNT_ID_SALT_PROD` | **Secret** | `GOOGLE_WEB_CLIENT_ID` ile **birlikte** boşsa Google ile giriş kapalı kalır (`/api/v1/auth/nonce` yayımlanmaz, servis normal çalışır). Yalnız biri doluysa `ServerConfig.fromEnvironment` açılışı **reddeder** (fail-closed, ADR-0021). En az 32 karakter olmalıdır. |
| `GOOGLE_WEB_CLIENT_ID` | `vars.GOOGLE_WEB_CLIENT_ID_STAGING` / `vars.GOOGLE_WEB_CLIENT_ID_PROD` | **Variable** | `ACCOUNT_ID_SALT` ile birlikte boşsa Google ile giriş kapalı kalır; yalnız biri doluysa servis **açılmaz**. |
| `ACCOUNT_QUOTA_REQUESTS` | `vars.ACCOUNT_QUOTA_REQUESTS_STAGING` / `vars.ACCOUNT_QUOTA_REQUESTS_PROD` | **Variable** | Boşsa uzun pencereli hesap kotası katmanı **kapalıdır** (`null`; yalnız kısa pencereli `RATE_LIMIT_REQUESTS` ve `IP_RATE_LIMIT_REQUESTS` işler). Doluysa pozitif tam sayı (`>= 1`) olmalıdır; aksi halde servis **açılmaz** (ADR-0022). |
| `LLM_DAILY_REQUEST_LIMIT` | `vars.LLM_DAILY_REQUEST_LIMIT_STAGING` / `vars.LLM_DAILY_REQUEST_LIMIT_PROD` | **Variable** | **`APP_ENV=production`'da zorunludur**: boş veya eksikse önce `verify` ön kontrolü imaj gönderilmeden dağıtımı kırmızıyla durdurur (`::error::`), sunucuda da `checkDeploymentReadiness` açılışı **reddeder** (fail-closed). `staging`'de boşsa `verify` uyarı (`::warning::`) düşer, küresel günlük tavan kapalıdır (`null`) ve açılışta hata seviyesinde uyarı loglanır. Doluysa pozitif tam sayı (`>= 1`) olmalıdır. |
| `LLM_THINKING_BUDGET` | `vars.LLM_THINKING_BUDGET_STAGING` / `vars.LLM_THINKING_BUDGET_PROD` | **Variable** | Boşsa düşünme bütçesi ezilmez ve model varsayılanında kalır (gecikme ve token maliyeti artabilir, issue #11). |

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
| Açılış kontrolü | `ServerConfig.fromEnvironment` + `checkDeploymentReadiness` | Modun gerektirdiği sır yoksa servis açılmaz; `APP_ENV=staging`/`production` iken eksikler (bütünlük doğrulayıcı, model anahtarı, üretimde paylaşılan sayaç ve günlük LLM tavanı) açılışı **fail-closed** durdurur |
| Dağıtım ön kontrolü | `backend-deploy.yml` (`backend-verify` → `Dağıtım sırları yapılandırılmış mı`) | Yarım kurulumdaki eksik sırları, staging'de tuzsuz Redis'i ve production'da eksik `vars.LLM_DAILY_REQUEST_LIMIT_PROD` değişkenini imaj gönderilmeden önce durdurur (`::error::`, issue #178, #231) |
| Dağıtım `env.json` sözleşmesi | `BackendDeployEnvContractTest` (`:backend:test`, `backend-verify` içinde) | `:backend` kaynaklarında okunan ortam değişkenleri ile `backend-deploy.yml` `env.json` anahtar kümesi ayrışırsa veya `_PROD`/`_STAGING` eşlemesi bozulursa doğrulama işini kırar (issue #231) |

> [!IMPORTANT]
> Yeni bir sır eklendiğinde: (1) bu tabloya satır ekle, (2) rotasyon
> prosedürünü yaz, (3) log'a düşmediğini doğrula, (4) gitleaks'in yakalayacağı
> bir biçimde olduğundan emin ol.
