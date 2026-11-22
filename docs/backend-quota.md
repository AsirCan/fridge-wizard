# Kota Sayacı: İşletim ve Doğrulama

> Kuruluş: 15 Ağustos 2026 (issue #82). Hesap bağlı katman: 4 Eylül 2026 (issue #146).
> Karar ve gerekçeler: [ADR-0018](adr/0018-paylasilan-kota-sayaci.md) ·
> [ADR-0022](adr/0022-uzun-pencereli-kota-hesaba-baglanir.md).
> İlgili: [backend-secrets.md](backend-secrets.md) ·
> [backend-monitoring.md](backend-monitoring.md) · [ADR-0009](adr/0009-backend-dagitim-hedefi.md)

Kota bir güvenlik önlemi değil **maliyet kontrolüdür**: her korumalı istek bir
Gemini çağrısına, yani paraya dönüşebilir (ADR-0006 Karar 4). Bu belge kotanın
üretimde nasıl doğru kaldığını, nasıl doğrulandığını ve bozulduğunda nasıl
anlaşıldığını anlatır.

## İki katman

Korumalı bir istek en çok üç sayaç kontrolünden geçer:

| Katman | Anahtar | Kimlere | Pencere |
|---|---|---|---|
| Adres | `ip:<adres>` | herkes, kimlik doğrulamadan **önce** | `RATE_LIMIT_WINDOW_SECONDS` |
| Çağıran | `device:<opak>` ya da `account:<hmac>` | herkes | `RATE_LIMIT_WINDOW_SECONDS` |
| **Hesap** | `account-window:<hmac>` | **yalnız giriş yapmış çağıran** | `ACCOUNT_QUOTA_WINDOW_SECONDS` |

Üçüncü katman neden yalnız giriş yapmışa uygulanıyor: cihaz kimliği bütünlük
**belirtecinin** özetidir ve her belirteç takasında değişir (~15 dk). Bir
dakikalık pencere için bu yeterli, günlük/aylık bir pencere için değil —
kalıcı olan tek kimlik Google'ın attest ettiği hesaptır. Gerekçenin tamamı ve
reddedilen seçenekler [ADR-0022](adr/0022-uzun-pencereli-kota-hesaba-baglanir.md).

Anonim kullanıcıya bu yüzden "günlük/aylık kotanız var" denmez; ona uygulanan
şey kısa pencereli sınırdır. Ücretsiz katmanın sayıları ve kullanıcıya nasıl
anlatılacağı issue #107'de.

## İki kip

| Kip | Ne zaman | Etkin kota |
|---|---|---|
| `in-memory` | `QUOTA_REDIS_URL` tanımlı değil | `RATE_LIMIT_REQUESTS` **× örnek sayısı** |
| `shared` | `QUOTA_REDIS_URL` tanımlı, sayaç erişilebilir | `RATE_LIMIT_REQUESTS` |
| `shared-degraded` | Sayaç yapılandırılmış ama erişilemiyor | `RATE_LIMIT_REQUESTS` × örnek sayısı, **geçici** |

Kip `/health` yanıtındaki `quotaMode` alanından okunur:

```bash
curl -s https://<servis>/health
```

```json
{"status":"ok","service":"fridge-wizard-bff","schemaVersion":"...","quotaMode":"shared"}
```

## Yapılandırma

| Değişken | Zorunlu | Açıklama |
|---|---|---|
| `QUOTA_REDIS_URL` | hayır | `redis://host:6379` veya `rediss://:parola@host:6380`. Yoksa kota örnek başına uygulanır. `REDIS_URL` de okunur. |
| `QUOTA_KEY_SALT` | `QUOTA_REDIS_URL` varsa **evet** | Kota anahtarının HMAC tuzu. **Tüm örneklerde aynı olmalı.** Yoksa servis açılmaz. |
| `QUOTA_KEY_PREFIX` | hayır | Anahtar ön eki, varsayılan `fw:quota:`. Staging ve production aynı Redis'i paylaşmak zorunda kalırsa ayrıştırır. |
| `RATE_LIMIT_REQUESTS` | hayır | Pencere başına istek, varsayılan 30. |
| `RATE_LIMIT_WINDOW_SECONDS` | hayır | Pencere, varsayılan 60. |
| `ACCOUNT_QUOTA_REQUESTS` | hayır | Uzun pencereli hesap kotası. **Verilmezse katman kapalıdır.** Geçersiz ya da sıfır/negatif değer verilirse servis açılmaz — sessizce kapalı bir kota, olmayan bir kotadan yanıltıcıdır (ADR-0022 Karar 3). |
| `ACCOUNT_QUOTA_WINDOW_SECONDS` | hayır | Uzun pencere, varsayılan 86 400 (24 sa). Yalnız `ACCOUNT_QUOTA_REQUESTS` verildiğinde anlamlıdır. |

`ACCOUNT_QUOTA_REQUESTS` verilip Google ile giriş yapılandırılmamışsa
(`GOOGLE_WEB_CLIENT_ID` yok) katman hiç tetiklenemez; servis açılır ama hata
seviyesinde uyarı basar.

Üretim profilinde (`AUTH_MODE=integrity-token`) `QUOTA_REDIS_URL` yoksa servis
açılırken **hata seviyesinde** uyarı basar ve `backend-deploy.yml` tavanı
`max-instances=1`'e indirir (ADR-0018 Karar 5).

## Redis'ten beklenenler

- **Sürüm:** 7.x (Lua `EVAL`/`EVALSHA` ve `ZRANGE ... WITHSCORES`). 6.x de
  yeterlidir.
- **Bellek politikası:** `maxmemory-policy` mutlaka ayarlanmalı. Anahtarlar her
  vuruşta `PEXPIRE` ile pencere kadar yaşar, yani sessizleşen çağıranlar
  kendiliğinden düşer; ama kimlik döndüren bir saldırı kısa sürede çok anahtar
  üretebilir. Önerilen: `volatile-ttl` (tüm anahtarlarımızın TTL'i var) ya da
  `allkeys-lru`. `noeviction` **seçilmemeli**: bellek dolduğunda yazmalar hata
  döner ve kota degrade moda düşer.
- **Kalıcılık:** gerekmez. Sayaç bir pencere kadar anlamlı; Redis yeniden
  başlarsa en fazla bir pencerelik kota affedilir.
- **Ağ:** TLS (`rediss://`) tercih edilir. Servis sunucu adını doğrular; adı
  eşleşmeyen sertifika bağlantıyı düşürür.

## Doğrulama

### 1. Çok örnekli kota (kabul ölçütü)

Kotanın örnek sayısından bağımsız olduğunu **ölçen** betik:

```bash
docker run -d --rm --name fw-quota-redis -p 6399:6379 redis:7-alpine
./qa/quota-multi-instance-check.sh 3 6
```

Betik iki aşama koşar: önce paylaşılan sayaç kapalıyken (beklenen: kota ×
örnek sayısı), sonra açıkken (beklenen: kota). Kontrol aşaması bilinçlidir —
düzeltmenin neyi değiştirdiğini ölçmeden "çalışıyor" demek, kotanın zaten doğru
olduğu bir ortamda yeşil görmekle aynı şey olurdu.

### 2. Script davranışı (otomatik)

`RedisQuotaStoreIntegrationTest` kayan pencere script'ini gerçek Redis'e karşı
koşar ve `build-test-lint` içinde bir `redis:7-alpine` servis konteyneriyle
otomatik çalışır. Yerelde:

```bash
QUOTA_REDIS_TEST_URL=redis://127.0.0.1:6399 ./gradlew :backend:test
```

Değişken tanımlı değilse bu testler **atlanır** — atlandıklarında koşu sayısı
düşer; `TEST_LOG.md` disiplinine göre atlanan test başarılı sayılmaz.

### 3. Gecikme

```bash
BASE_URLS="http://localhost:8101 http://localhost:8102" ./qa/load-test.sh 200 10
```

Korumalı bir istek **iki** kota kontrolü yapar (adres + kimlik), yani iki Redis
turu. Yerel ölçüm: p50 3 → 7 ms, p95 4 → 14 ms.

## Bozulduğunda

| Belirti | Olası neden | Ne yapılır |
|---|---|---|
| `/health` → `shared-degraded` | Adres/parola yanlış, port kapalı, Redis düşmüş | Log'da `Paylaşılan kota sayacına ulaşılamıyor` satırındaki nedene bakın. Servis çalışmaya devam eder; kota geçici olarak örnek başınadır. |
| `/health` → `in-memory` (üretimde) | `QUOTA_REDIS_URL` dağıtıma geçmemiş | Secret'ı tanımlayıp yeniden dağıtın. Bu durumda dağıtım tavanı zaten 1'e inmiştir. |
| Servis hiç açılmıyor, `QUOTA_KEY_SALT` hatası | Adres verilmiş, tuz verilmemiş | Tuzu tanımlayın. Bu bilinçli bir açılış hatasıdır (ADR-0018 Karar 4). |
| Kota beklenenden gevşek | Örnekler farklı `QUOTA_KEY_SALT` ya da farklı `QUOTA_KEY_PREFIX` kullanıyor | Tüm örneklerde aynı değeri verin; `./qa/quota-multi-instance-check.sh` ile doğrulayın. |
| Redis belleği doluyor | `maxmemory-policy=noeviction` | `volatile-ttl` ya da `allkeys-lru` yapın. |

Degrade mod **sessiz değildir**: ilk düşüşte log'a hata seviyesinde tek satır,
toparlanmada uyarı seviyesinde tek satır yazılır. Tekrarlayan satırlarla log
şişirilmez — mod bilgisi `/health`'tedir.

## Sınırlar — bilinçli olarak yapılmayanlar

- **Kotanın kendisi çağıran başınadır, küresel değildir.** Toplam harcamayı
  sınırlayan bir üst kota yok; onun yeri bütçe alarmı (issue #1) ve LLM
  sağlayıcısının kotasıdır.
- **Sayaç deposu tek bölgede.** Çok bölgeli bir dağıtımda bölgeler arası tur
  gecikmesi anlamlı hale gelir; bugün tek bölge dağıtımı var (ADR-0009).
- **Kota, kimlik doğrulamadan önce adres bazında da uygulanır.** Bu bilinçli
  (bkz. `Routing.kt`): aksi halde geçersiz anahtarla gelen istek seli ücretsiz
  kalırdı. Bedeli, korumalı istek başına iki Redis turudur (giriş yapmış
  çağıranda ve hesap katmanı açıkken üç).
- **Anonim çağırana uzun pencereli kota uygulanmıyor.** Uygulanamıyor: kimliği
  15 dakikada bir dönüyor. Kötüye kullanım yüzeyi kısa pencereli sınır, `ip:`
  üst sınırı ve bütünlük doğrulamasının maliyetiyle sınırlı (ADR-0022).
- **Hesap bazlı uzun pencereli red ayrı bir hata kodu taşımıyor; küresel LLM
  tavanı ise ayrışıyor.** Kişi başı uzun pencereli hesap kotası
  (`ACCOUNT_QUOTA_REQUESTS`) aşıldığında 429 ve `RATE_LIMITED` döner
  (kullanıcıya "günlük kotan doldu" demek gerektiğinde kod #107 ile ayrılır).
  Servis genelindeki günlük model çağrısı tavanı (`LLM_DAILY_REQUEST_LIMIT`,
  issue #232) dolduğunda ise yine 429 ve `Retry-After` ile
  **`SERVICE_CAPACITY_EXHAUSTED`** döner; istemci bu kodu kullanıcı hız
  sınırından ayırt eder ve otomatik yeniden deneme yapmaz.
- **Degrade modda uzun pencere için `Retry-After` orantısız olabilir.** Bellek
  içi yedek sayaç, izlediği çağıran tablosu (10 000) dolduğunda yeni kimliğe bir
  pencere dolusu bekleme döner — uzun pencerede bu 24 saattir. Yalnız depo
  düşmüşken *ve* pencerede 10 000'den fazla hesap etkinken görülebilir; depo
  sağlıklıyken yerel karar zaten yok sayılıyor. Bilinen sınır, ADR-0022 "Bedel".
