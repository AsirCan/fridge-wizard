# `:backend` — Üretim Backend-for-Frontend (BFF)

Kotlin/Ktor servisi. Karar gerekçeleri:
[ADR-0006](../docs/adr/0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md).

## Ne yapar, ne yapmaz

**Yapar:** kimlik doğrulama, çağıran başına kota, istek doğrulama, prompt
injection guardrail'leri, içerik güvenliği reddi ve kişisel veri sızdırmayan
loglama.

**Yapmaz:** `LLM_API_KEY` tanımlı değilken gerçek model çağrısı. Anahtar
verilmezse tarif üretimi `DeterministicRecipeGenerator` fikstürüne düşer,
malzeme tanıma sabit fikstürle çalışır ve bu durum log'a hata olarak yazılır.
`APP_ENV=staging|production` iken bu yapılandırma **hiç açılmaz** (aşağısı).

> **Güncelleme (17 Kas 2026):** Bu paragraf "gerçek Gemini çağrısı yapılmaz,
> tarif üretimi `DeterministicRecipeGenerator` ile yapılır" diyordu. Canlı
> `LlmRecipeGenerator` / `LlmIngredientRecognizer` (issue #2: sürümlenmiş
> prompt, JSON Schema, en fazla bir kontrollü repair/retry) artık var; seçim
> anahtarın varlığına bağlı.

## Çalıştırma

Varsayılan mod `AUTH_MODE=shared-key`'dir ve `FRIDGE_WIZARD_API_KEY`
zorunludur; yoksa servis bilerek açılmaz (sır kaynak kodda tutulmaz).

```bash
FRIDGE_WIZARD_API_KEY=local-dev-key ./gradlew :backend:run
```

| Ortam değişkeni | Varsayılan | Açıklama |
|---|---:|---|
| `FRIDGE_WIZARD_API_KEY` | — | **Zorunlu** (`shared-key` modunda). İstemci paylaşılan anahtarı. |
| `PORT` | `8080` | Dinlenen port (Cloud Run / Fly.io / Railway ortak sözleşmesi). |
| `RATE_LIMIT_REQUESTS` | `30` | Pencere başına istek üst sınırı (kimlik başına kota). |
| `RATE_LIMIT_WINDOW_SECONDS` | `60` | Kota penceresi. |
| `APP_ENV` | `development` | `development` \| `staging` \| `production`. `staging`/`production` fail-closed açılır. |
| `AUTH_MODE` | `shared-key` | `shared-key` (yerel/QA) \| `integrity-token` (Play Integrity). |
| `LLM_API_KEY` | — | Gemini anahtarı. Tanımsızsa fikstür üreteci; `staging`/`production`'da **zorunlu**. |
| `TRUSTED_PROXY_HOPS` | `0` | Önümüzdeki güvenilen vekil sayısı (`0..5`); `0` = `X-Forwarded-For` okunmaz. |
| `IP_RATE_LIMIT_REQUESTS` | `300` | Adres başına kaba fren; kimlik kotasından ayrı (NAT arkasındaki kalabalık için). |
| `LLM_DAILY_REQUEST_LIMIT` | — | Model çağıran isteklerin servis genelinde günlük tavanı; aşılırsa 429 + `Retry-After`. |
| `INTEGRITY_NONCE_REQUIRED` | `false` | `true` ise sunucu nonce'u taşımayan Play Integrity belirteçleri reddedilir. |

Bu değişkenlerin tamamı **katı ayrıştırılır**: geçersiz bir değer sessizce
varsayılana düşmez, `ServerConfig.fromEnvironment` hata verir ve servis
açılmaz.

### `APP_ENV` ve açılış kapısı

`APP_ENV=staging` ve `APP_ENV=production` iken eksik yapılandırma servisi
**durdurur**; `/health` yanıtı beklenmeden ölür. Zorunlular:

| `APP_ENV` | Zorunlu |
|---|---|
| `development` | Yalnız modun kendi sırrı (`shared-key` → `FRIDGE_WIZARD_API_KEY`; `integrity-token` → `AUTH_TOKEN_SECRET` + `ANDROID_PACKAGE_NAME`) |
| `staging` | `AUTH_MODE=integrity-token`, `GOOGLE_SERVICE_ACCOUNT_EMAIL`, `GOOGLE_SERVICE_ACCOUNT_PRIVATE_KEY`, `LLM_API_KEY` |
| `production` | Yukarıdakiler + `QUOTA_REDIS_URL` |

Eksikler tek bir hata mesajında **hep birlikte** listelenir (adlar yazılır,
değerler yazılmaz). Bu, denetim bulgusu K6'nın sonucudur: önceden eksik
servis hesabı `PermissiveIntegrityVerifier`'a, eksik model anahtarı fikstür
üretecine düşüyor ve yalnız loglanıyordu — `/health` `ok` derken kapı açık
olabiliyordu.

### İstemci adresi ve `TRUSTED_PROXY_HOPS`

`TRUSTED_PROXY_HOPS`, adres kotasının hangi adrese uygulanacağını belirler:
`N > 0` ise istemci adresi `X-Forwarded-For` zincirinin **sondan** N. değeridir
(önündeki değerler istemcinin uydurabildiği kısımdır). Zincir beklenen vekil
sayısından kısaysa doğrudan TCP eşine düşülür. `0` yerel geliştirme ve testler
için doğrudur; Cloud Run önünde `1`, global external Application Load Balancer
arkasında `2` beklenir. IPv6 adresler /64 önekiyle kovalanır: tek bir abone
2^64 adres üretip kotayı atlayamaz.

Doğrulanmış değer henüz yok: resmî Google belgeleri doğrudan `*.run.app`
erişiminde başlığın biçimini yazmıyor. İlk staging dağıtımında erişim
logundaki `forwardedForCount` alanına bakılır — bu alan yalnız **girdi
sayısıdır** (KVKK): `X-Forwarded-For` göndermeyen bir istekte `1` görülüyorsa
`1` doğrudur, `2` görülüyorsa `2` yapılmalıdır.

### Play Integrity nonce'u

`integrity-token` modunda `POST /api/v1/auth/integrity-nonce` tek kullanımlık
bir nonce verir (2 dakika ömür, Redis varsa tek kullanım). Yeni istemciler Play
Integrity belirtecini bu nonce'a bağlar. `INTEGRITY_NONCE_REQUIRED=false`
(varsayılan) eski istemcilerin rastgele nonce'unu kabul eder; nonce gönderen
istemci sürümü kullanıcılara ulaştıktan sonra `true` yapılır. Biçimi tutan ama
geçersiz/süresi dolmuş/ikinci kez kullanılmış sunucu nonce'u her iki durumda da
reddedilir.

ADR-0006 Karar 5 gereği modül **hosting'e özgü hiçbir SDK içermez**; dağıtım
kararı [ADR-0009](../docs/adr/0009-backend-dagitim-hedefi.md) ile verildi.

> **Güncelleme (17 Kas 2026):** Burada "dağıtım kararı ayrı bir ADR ile
> verilecektir" yazıyordu; karar ADR-0009'da verildi ve dağıtım
> `backend-deploy.yml` ile Cloud Run'a yapılıyor.

## Endpoint'ler

| Metot | Yol | Not |
|---|---|---|
| `GET` | `/health` | Kimlik doğrulaması istemez. |
| `POST` | `/api/v1/recipes/generate` | `X-API-Key` zorunlu. |
| `POST` | `/api/v1/ingredients/recognize` | `X-API-Key` zorunlu. |

Hata biçimi: `{ "error": { "code", "message" } }`. 400 doğrulama kodları
[`ValidationCode`](../shared/src/main/kotlin/com/fridgewizard/shared/contract/ValidationCode.kt)
içinde istemciyle **ortak** tanımlıdır — istemci kodu `name` üzerinden eşler,
dolayısıyla sapma sessiz kırılma üretir.

## QA mock fikstürüyle ilişki

`qa/mock-backend/server.mjs` **silinmez**: TestSprite kontrat koşusu ve
deterministik hata simülasyonları (`X-Debug-Simulate`) ona bağlıdır. Bu servis
onunla birebir aynı hata kodlarını ve doğrulama sınırlarını üretmek zorundadır;
parite `ContractParityTest` ile korunur — mock'un test senaryoları burada
bilerek aynı adlandırmayla tekrarlanmıştır.

## Konteyner imajı

`backend/Dockerfile` çok aşamalıdır: derleme JDK 17 imajında yapılır, çalışma
zamanı imajı yalnız JRE taşır ve süreç root olmayan `bff` kullanıcısıyla koşar.
`PORT` ortam değişkeninden okunur; imaj hosting'e özgü hiçbir şey bilmez.

Derleme aşaması kök `settings.gradle.kts` yerine
`backend/docker/settings.gradle.kts` dosyasını `/workspace/settings.gradle.kts`
olarak kullanır; o dosya yalnız `:shared` ve `:backend` modüllerini tanımlar.
Kök dosya Android modüllerini de içerdiği ve o dizinler konteynere
kopyalanmadığı için Gradle 9 "Configuring project … without an existing
directory" hatasıyla derlemeyi durdurur. Kök `settings.gradle.kts`'te
`pluginManagement`, `foojay` eklentisi veya depolar değişirse bu dosya da elle
eşitlenmelidir.

`.dockerignore` derleme bağlamından `local.properties`, `signing.properties`,
`*.jks`, `*.keystore`, `*.p12` gibi sırları ve kullanılmayan Android
modüllerini çıkarır. `build-logic/` bilinçli olarak dışlanmaz: `:shared`
modülünün convention plugin'i ondan gelir.

CI imajı **derler** (`backend-image.yml` ve `backend-deploy.yml`'in `verify`
job'u; hiçbir yere göndermez). Yalnız `deploy` job'u imajı Artifact
Registry'ye gönderip Cloud Run'a dağıtır.

## Bilinen sınırlar

- **Kota, `QUOTA_REDIS_URL` tanımlı değilse bellek içidir ve tek örneğe
  özgüdür.** Paylaşılan sayaç tanımlıyken kota örnek sayısından bağımsızdır;
  tanımsızken yatay ölçeklemede etkin kota örnek sayısıyla çarpılır
  (ADR-0018). Adres kotası kimlik doğrulamadan **önce**, kimlik kotası sonra
  uygulanır. Vekil arkasında adres, `TRUSTED_PROXY_HOPS` ile beyan edilen
  sayıda güvenilen vekilden okunur; `0` iken başlığa hiç güvenilmez ve
  bağlantının kendi adresi kullanılır.

  > **Güncelleme (17 Kas 2026):** Bu madde "kota bellek içidir (paylaşılan
  > sayaç yok)" ve "şu an `X-Forwarded-For`'a güvenilmez" diyordu; ikisi de
  > artık yapılandırmaya bağlı. Paylaşılan sayaç ve vekil-farkında adres
  > çözümü K3/K6 kapsamında eklendi.
- **Paylaşılan anahtar üretim için yeterli değildir.** APK'ya gömülen her sır
  çıkarılabilir. Üretim modeli Play Integrity + kısa ömürlü token'dır
  (ADR-0006 Karar 4); istemci ayağı issue #7.
- `X-Debug-Simulate` başlığı bu serviste **yoktur** — yalnız QA fikstürüne özgü
  bir test kolaylığıdır ve üretim servisine taşınması saldırı yüzeyi olurdu.
