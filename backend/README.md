# `:backend` — Üretim Backend-for-Frontend (BFF)

Kotlin/Ktor servisi. Karar gerekçeleri:
[ADR-0006](../docs/adr/0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md).

## Ne yapar, ne yapmaz

**Yapar:** kimlik doğrulama, çağıran başına kota, istek doğrulama, prompt
injection guardrail'leri, içerik güvenliği reddi ve kişisel veri sızdırmayan
loglama.

**Yapmaz:** gerçek Gemini çağrısı. Tarif üretimi şu an `DeterministicRecipeGenerator`
ile yapılır; gerçek model entegrasyonu (sürümlenmiş prompt, JSON Schema
doğrulaması, kontrollü repair/retry) **issue #2**'nin kapsamındadır ve
`RecipeGenerator` arayüzüne takılacaktır.

## Çalıştırma

`FRIDGE_WIZARD_API_KEY` zorunludur; yoksa servis bilerek açılmaz (sır kaynak
kodda tutulmaz).

```bash
FRIDGE_WIZARD_API_KEY=local-dev-key ./gradlew :backend:run
```

| Ortam değişkeni | Varsayılan | Açıklama |
|---|---:|---|
| `FRIDGE_WIZARD_API_KEY` | — | **Zorunlu.** İstemci paylaşılan anahtarı. |
| `PORT` | `8080` | Dinlenen port (Cloud Run / Fly.io / Railway ortak sözleşmesi). |
| `RATE_LIMIT_REQUESTS` | `30` | Pencere başına istek üst sınırı. |
| `RATE_LIMIT_WINDOW_SECONDS` | `60` | Kota penceresi. |

ADR-0006 Karar 5 gereği modül **hosting'e özgü hiçbir SDK içermez**; dağıtım
kararı ayrı bir ADR ile verilecektir.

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

## Bilinen sınırlar

- **Kota bellek içidir ve tek örneğe özgüdür.** Yatay ölçeklemede paylaşılan bir
  sayaca (Redis vb.) taşınmalıdır; karar hosting kararıyla birlikte verilecektir.
  Kota kimlik doğrulamadan önce çağıran adresi için, sonra da geçerli çağıran
  kimliği için uygulanır; ters vekil arkasında adres vekilden geldiği için
  `X-Forwarded-For`'a güvenilecekse bu bilinçli bir yapılandırma kararıdır
  (şu an başlığa güvenilmez, bağlantının kendi adresi kullanılır).
- **Paylaşılan anahtar üretim için yeterli değildir.** APK'ya gömülen her sır
  çıkarılabilir. Üretim modeli Play Integrity + kısa ömürlü token'dır
  (ADR-0006 Karar 4); istemci ayağı issue #7.
- `X-Debug-Simulate` başlığı bu serviste **yoktur** — yalnız QA fikstürüne özgü
  bir test kolaylığıdır ve üretim servisine taşınması saldırı yüzeyi olurdu.
