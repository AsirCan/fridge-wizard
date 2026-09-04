# ADR-0022 — Uzun Pencereli Kota Yalnız Hesap Bağlı Kimliğe Uygulanır

- Durum: Kabul edildi
- Tarih: 4 Eylül 2026
- Kapsam: Issue #146; #107'nin (ücretsiz katman ve plan bazlı kota) ön koşulu
- İlişkili: [ADR-0018](0018-paylasilan-kota-sayaci.md) (genişletir) ·
  [ADR-0021](0021-istege-bagli-google-girisi.md) Karar 4 (ilk kayıt) ·
  [ADR-0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) Karar 5
  (Play Integrity kalıcı tanımlayıcı vermez) ·
  [ADR-0006](0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md) Karar 4
  (kotanın amacı) — bozulmuyor

## Bağlam

Çağıran kimliği (`ClientIdentity.id`) **her belirteç takasında değişiyor**:
cihaz kimliği bütünlük *belirtecinin* SHA-256 özetidir
(`PlayIntegrityVerifier.opaqueDeviceId`) ve Play Integrity her çağrıda farklı
bir belirteç döndürür.

Ölçüldü, uydurulmadı — varsayılanlar `RATE_LIMIT_WINDOW_SECONDS=60`,
`AUTH_TOKEN_TTL_SECONDS=900`:

| Senaryo | Durum | Neden |
|---|---|---|
| Kısa pencereli kota (30/dk) | ✅ Çalışıyor | Anahtar 900 sn yaşıyor, pencere 60 sn. Ayrıca `guard()` her korumalı çağrıda önce `ip:` uyguluyor |
| **Uzun pencereli kota (günlük/aylık)** | ❌ **İmkânsız** | Kimlik günler boyunca kalıcı olmalı; bugün 15 dakika yaşıyor |

Bu bir **güvenlik açığı değil, tasarım engelidir**. Issue #146 ilk açıldığında
"kimlik bazlı kota fiilen uygulanmıyor" diye yazılmıştı ve `güvenlik` etiketi
taşıyordu; ölçüm bunun fazla ağır olduğunu gösterdi ve issue düzeltildi. Kayda
geçirmeye değer: sorunu olduğundan büyük tarif etmek de yanlış tariftir.

Engelin bedeli somut: #107 (ücretsiz katman), #105 (Play Billing hak sahipliği)
ve plan bazlı her kota bu kimliğe dayanmak zorunda.

## Karar 1 — Uzun pencereli kota yalnız `identity.accountId != null` iken uygulanır

Korumalı çağrıda üçüncü bir kota katmanı çalışır (`AccountQuota`) ve bu katman
**yalnız giriş yapmış çağırana** işler. Anonim çağıran için katman atlanır;
bugünkü kısa pencereli davranış (`ip:` + kimlik) aynen korunur.

### Gerekçe

Rotasyona dirençli tek kimlik **Google'ın attest ettiği hesaptır**
(`account:<HMAC(sub)>`, issue #103). Diğer iki aday kapalı:

- **Play Integrity kalıcı bir cihaz tanımlayıcısı vermiyor** ve bu bilinçli bir
  gizlilik tasarımı (ADR-0008 Karar 5). "Belirteçten kalıcı kimlik türet"
  seçeneği yok.
- **İstemcinin ilettiği hiçbir kimlik rotasyona dirençli değildir.** İstemcide
  üretilen bir kurulum kimliği (UUID + DataStore) dürüst kullanıcıya kararlı bir
  anahtar verir, ama kötü niyetli istemci her istekte yenisini üretir. Bu bir
  **adalet** mekanizmasıdır, güvenlik sınırı değil.

Karar üç şeyle tutarlı:

1. **Zaten doğal.** #105 hak sahipliğini Google hesabına bağlıyor; ücretli plan
   hesapsız olamaz. Ücretsiz katmanın da aynı kimliğe dayanması tutarlı.
2. **Dürüst.** Anonim kullanıcı için uygulanabilir tek şey kısa pencereli sınır
   ve bütünlük doğrulamasının maliyetidir. Bunu "aylık kotanız var" diye sunmak
   yanlış olurdu.
3. **Yeni bağımlılık ya da yeni kişisel veri yok.** ADR-0006 Karar 4 (zorunlu
   hesap reddi) ve ADR-0021 Karar 1 (giriş isteğe bağlı) bozulmuyor.

### Yan fayda

ADR-0021'in açık bıraktığı "giriş kullanıcıya bugün bir şey vermiyor" sorusuna
kısmi cevap: giriş yapan kullanıcı daha uzun pencereli (ve #107 ile daha geniş)
bir kota alır.

### Reddedilen seçenekler

- **İstemcide üretilen kalıcı kurulum kimliği.** Adalet için faydalı ama
  güvenlik sınırı değil. Uzun pencereli kotayı ona dayandırmak, kotanın
  çalıştığını sanmak olurdu. *(Adalet amacıyla sonradan eklenebilir; o zaman
  belgelerde açıkça "istemcinin beyanı, doğrulanmıyor" denmeli.)*
- **Hesabı zorunlu kılmak.** ADR-0006 Karar 4 ve ADR-0021 Karar 1 gereği
  reddedilir.
- **`opaqueDeviceId`'yi Play Integrity yanıtının başka bir alanından türetmek.**
  API kalıcı tanımlayıcı vermiyor; araştırıldı, yok.
- **Kısa pencereyi uzatmak (ör. 1 saat).** Anahtar 15 dakikada döndüğü için
  pencereyi uzatmak kotayı gevşetir, sıkmaz. Sorunun yönünü yanlış anlamak olur.

## Karar 2 — Kapı tipin içindedir, çağıranda değil

`AccountQuota.retryAfterSecondsFor` bir `ClientIdentity` alır ve hesap yoksa
sayaca **hiç dokunmadan** `null` döner.

### Gerekçe

Çağıran tarafta unutulabilecek bir `if` bırakılmadı: kapı bir kez atlanırsa
uzun pencereli kota anonim çağırana uygulanır ve dakikalar içinde dönen cihaz
kimlikleri paylaşılan depoda çöp anahtar biriktirir. Kusurun aylarca fark
edilmemesinin sebebi zaten bu davranışı ölçen bir testin olmamasıydı; kapıyı
tipe koymak, aynı hatanın ikinci kez sessizce olmasını engeller.

Anahtar ad alanı da yapısal olarak ayrıldı: kısa pencereli kimlik
`account:<hmac>`, uzun pencereli anahtar `account-window:<hmac>`. Aynı dize
olsaydı iki katman paylaşılan depoda **aynı sayaca** yazardı — iki farklı sınır
ve iki farklı pencere tek anahtarı taşıyamaz.

## Karar 3 — Sayısal değerler yapılandırmadadır ve varsayılan "katman kapalı"

`ACCOUNT_QUOTA_REQUESTS` verilmediği sürece katman kurulmaz; kota bugünkü kısa
pencereli davranışın aynısıdır. Verildiğinde `ACCOUNT_QUOTA_WINDOW_SECONDS`
(varsayılan 86 400 sn) ile birlikte çalışır.

### Gerekçe

Ücretsiz katmanın büyüklüğü bir **ürün** kararıdır ve #107'ye aittir; bu ADR
yalnız mekanizmayı ve kimin kapsandığını sabitler. Bir sayı uydurup varsayılan
yapmak, #107'nin kararını sessizce vermiş olurdu.

**Geçersiz değer sessizce varsayılana düşmez** — servis açılmaz. Bu,
`RATE_LIMIT_*` davranışından bilinçli olarak farklıdır: orada varsayılan çalışan
bir kotadır, burada varsayılan "katman kapalı" demektir. `=200` yerine `=2OO`
yazan bir dağıtım, kotanın uygulandığını sanarak çalışırdı.

Kota verilmiş ama Google ile giriş yapılandırılmamışsa (`GOOGLE_WEB_CLIENT_ID`
yok) katman hiç tetiklenemez. Servis yine açılır ama durum hata seviyesinde
loglanır — ADR-0018 Karar 2'nin aynı tercihi: sessizce zayıf çalışmak, hangi
modda olduğunu log'dan okumaktan kötüdür.

## Karar 4 — Reddedilen istek bugün `RATE_LIMITED` koduyla döner

Uzun pencereli kota dolduğunda yanıt 429 ve kod `RATE_LIMITED`; mesaj ayrışır
("Account quota exceeded"), kod ayrışmaz.

### Gerekçe

İstemci 429'u ve `Retry-After`'ı zaten ele alıyor. Yeni bir hata kodu `:shared`
sözleşmesini, OpenAPI belgesini, `ContractParityTest`'i ve istemci eşlemesini
birlikte değiştirmeyi gerektirir. "Günlük kotan doldu" ile "çok hızlı
gidiyorsun" ayrımının **kullanıcıya görünmesi** gerektiği an #107'dir; o iş
ücretsiz katmanı zaten kullanıcıya anlatmak zorunda ve kodu orada ayırmak
karşılığında gerçek bir ekran metni üretir.

Bilinçli bir eksikliktir, unutulmuş değil.

## Sonuçlar

### Olumlu

- Uzun pencereli kota artık **mümkün**; #107 kimlik sorununu çözmek zorunda değil.
- Bugünkü davranış üç testle sabitlendi (kimliğin döndüğü, hesabın kalıcı
  olduğu, anonim çağrının kapsanmadığı). Kusurun sessiz kalma yolu kapandı.
- Girişin kullanıcıya somut bir karşılığı oluştu.

### Bedel

- **Korumalı istek başına üçüncü bir sayaç turu** — yalnız giriş yapmış
  çağıranda. Paylaşılan depoda bu bir Redis turu daha demektir; ADR-0018'in
  ölçtüğü +10 ms'lik büyüklük sınıfında ve tarif üretimindeki LLM çağrısının
  yanında ölçülemez. Gerçek dağıtımda p95 ölçümü tekrarlanmalı.
- **Anonim kullanıcı uzun pencereli kotadan muaf.** Kötüye kullanım yüzeyi
  kısa pencereli sınır, `ip:` üst sınırı ve bütünlük doğrulamasının maliyetiyle
  sınırlı kalıyor. Bu bilinçli: uygulanamayan bir kotayı uygular gibi yapmaktan
  iyidir.
- **Bellek içi yedek sayaçta tablo baskısı, uzun pencerede orantısız bir
  `Retry-After` üretebiliyor.** `InMemoryRateLimiter` izlediği çağıran tablosu
  dolduğunda yeni kimliğe **bir pencere** bekleme süresi döner; kısa pencerede
  bu 60 sn, uzun pencerede 86 400 sn'dir. Erişilebilir tek yol, paylaşılan
  deponun **düşmüş** olması *ve* pencerede 10 000'den fazla hesabın etkin
  olmasıdır (depo sağlıklıyken yerel karar zaten yok sayılıyor,
  `SharedCounterRateLimiter`). Dar bir yol ama ADR-0018 Karar 2'nin "degrade
  hiçbir durumda bugünkünden kötü olamaz" iddiasını bu köşede zayıflatıyor;
  bilinerek bırakıldı, ölçülmedi ve #107 kotayı gerçekten açtığında yeniden
  değerlendirilmeli.

### Açık kalanlar

- Ücretsiz katmanın sayıları (#107).
- Uzun pencereli reddin kullanıcıya ayrı bir hata kodu ve ekran metniyle
  gösterilmesi (#107).
- NAT/CGNAT arkasında adalet **çözülmedi** ve bu ADR'nin konusu değil: sebebi
  `ip:` üst sınırıdır, kimlik kotası eklense de o toplam kapıyor. Ayrı bir
  tasarım sorunu.
