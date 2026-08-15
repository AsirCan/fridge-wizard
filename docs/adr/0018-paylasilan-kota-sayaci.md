# ADR-0018 — Kota Sayacı Paylaşılan Bir Depoya Taşınır: Redis, Kayan Pencere ve Degrade Davranışı

- Durum: Kabul edildi
- Tarih: 15 Ağustos 2026
- Kapsam: Issue #82, ROADMAP §13 7.6
- İlişkili: [ADR-0006](0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md)
  Karar 4 (kotanın amacı) ve Karar 5 (hosting'e özgü SDK yasağı) ·
  [ADR-0009](0009-backend-dagitim-hedefi.md) (`max-instances` notunu bu ADR kapatır)

## Bağlam

`RateLimiter` sayacı bellek içi ve tek örneğe özgüydü (`ConcurrentHashMap`).
Cloud Run birden çok örnek çalıştırdığında her örnek kendi sayacını tutar;
etkin kota **örnek sayısıyla çarpılır**. `RATE_LIMIT_REQUESTS=30` ve 5 örnek,
dakikada 150 istek demektir.

Bu bir kullanılabilirlik sorunu değil **bütçe** sorunudur: ADR-0006 Karar 4
kotanın güvenlik değil maliyet kontrolü olduğunu söylüyor — her istek bir Gemini
çağrısıdır, yani para. Sessizce beşe katlanan bir kota, bütçe alarmını da
anlamsızlaştırır.

Sınır bugüne kadar `max-instances` düşük tutularak (staging 2, production 10)
**ertelenmişti, çözülmemişti**. Bu tavan trafik arttığında kaldırılmak zorunda
kalacaktı ve o an kota sessizce delinecekti.

Ölçüldü — `qa/quota-multi-instance-check.sh`, üç örnek, kota 6/dk:

| Sayaç | Kabul edilen istek |
|---|---|
| Örnek içi (bugünkü) | **18** |
| Paylaşılan | **6** |

## Karar 1 — Sayaç Redis'te tutulur; erişim RESP2 üzerinden, elle yazılmış asgari bir istemciyle olur

Paylaşılan sayaç deposu **Redis**'tir. `:backend` ona kendi RESP2 istemcisiyle
bağlanır (`RespRedisClient`, ~150 satır); hazır bir Redis kütüphanesi
eklenmez.

### Gerekçe

Depo seçiminde belirleyici üç kısıt vardı:

1. **Atomik "oku-karar ver-yaz".** Üç ayrı tur olursa iki örnek aynı anda son
   slotu görür ve kota yine aşılır — düzeltmeye çalıştığımız hatanın daha ince
   biçimi.
2. **VPC bağlayıcısı gerektirmemeli.** Cloud Run'dan özel ağa çıkmak Serverless
   VPC Access bağlayıcısı ister; henüz kullanıcısı olmayan bir projede bu, boşta
   duran sabit bir maliyettir.
3. **Hosting'e özgü SDK olmamalı** (ADR-0006 Karar 5). Bu kısıt ADR-0009'da
   dağıtım kararı verilirken bilinçli olarak korundu.

Redis üçünü de karşılar: `EVAL` ile atomik dallanma, TLS üzerinden doğrudan
erişim, ve protokolü tek bir sağlayıcıya bağlı olmayan açık bir kablo biçimi.
`REDIS_URL` bugün yerel bir konteyneri, yarın Memorystore'u ya da yönetilen bir
sağlayıcıyı gösterebilir; kod değişmez.

### Reddedilen seçenekler

- **Cloud Firestore.** Google SDK'sı ADR-0006 Karar 5'i deler. Teknik olarak da
  uygun değil: kota sayacı **her istekte aynı belgeye yazar** ve Firestore'un
  belge başına sürdürülebilir yazma sınırı ~1/sn'dir. Yani tam olarak kotanın
  anlam kazandığı trafik seviyesinde çöker.
- **Lettuce / Jedis.** Doğru çalışırdı ama üç komut için bir bağımlılık ağacı,
  ikinci bir bağlantı yönetimi modeli ve (Lettuce'ta) Netty'nin ikinci bir
  kopyası gelirdi. `:backend` bugüne kadar üç bağımlılıkla yaşıyor; RESP2 kablo
  biçimi bu üçünden küçük.
- **Memorystore + VPC bağlayıcısı.** Aynı Redis, ~40 USD/ay taban maliyet ve bir
  VPC bağlayıcısı. Karar 1 zaten Redis; bu bir *sağlayıcı* seçimidir ve
  `REDIS_URL` değiştirilerek sonradan alınabilir — bugün alınması gerekmiyor.
- **Yalnızca `max-instances=1`.** Kotayı doğru tutar ama servisi tek örneğe
  hapseder; ölçeklenebilirliği kalıcı olarak feda etmek, çözülebilir bir sorun
  için ağır bedel. Yine de **sayaç yapılandırılmadığında** uygulanır (Karar 5).
- **Cloud Run eşzamanlılık sınırı.** Aynı anda işlenen istek sayısını sınırlar,
  belirli bir sürede yapılan istek sayısını değil. Kota bir *oran*; bu bir
  *paralellik* ayarı. Farklı şeyler.

## Karar 2 — Depoya ulaşılamadığında kota örnek başına uygulanmaya devam eder

Ne fail-open (kota hiç uygulanmaz) ne fail-closed (istek reddedilir): örnek
**degrade moda** düşer ve kotayı kendi belleğindeki sayaçla uygulamaya devam
eder.

### Gerekçe

| Seçenek | Sayaç deposu düştüğünde |
|---|---|
| fail-open | Kota yok. Bir altyapı arızası sınırsız Gemini harcamasına dönüşür. |
| fail-closed | Tam kesinti. Kota bir maliyet kontrolüdür; kullanılabilirliğin ön koşulu değil. |
| **degrade** | En kötü durumda `kota × örnek sayısı`. Yani bugünkü hata — ama **süreli** ve **görünür**. |

Degrade, kötü iki seçenek arasında bir orta yol değil; **üstlerinde** bir
seçenek: hiçbir durumda bugünkünden kötü olamaz.

İki ayrıntı bunu gerçekten çalışır kılıyor:

- **Yedek sayaç arıza anında sıfırdan başlamaz.** Depo çalışırken de her kabul
  edilen istek yerel sayaca işlenir. İşlenmeseydi, arıza anında her çağırana bir
  pencere dolusu bedava istek verilirdi — kota tam da maliyetin arttığı anda
  gevşerdi. Yerel sayaç paylaşılanın alt kümesini gördüğü için yerel karar
  kullanılmaz, yalnız beslenir.
- **Ölü depo her istekte yeniden denenmez.** Denenirse her isteğe bağlantı zaman
  aşımı kadar gecikme eklenir. Arızadan sonra 5 saniye beklenir; ilk başarılı
  turda mod kendiliğinden düzelir.

Script hatası (`-ERR`) da aynı yoldan degrade moda düşer. Bu bir kusurdur,
geçici arıza değil — ama kullanıcıya tam kesinti yaşatmak yerine log'a yüksek
sesle yazmak doğru ödünleşim.

## Karar 3 — Kota modu `/health` üzerinden yayımlanır

`HealthResponse` yeni bir alan taşır: `quotaMode` ∈ `in-memory` · `shared` ·
`shared-degraded`.

Gerekçe: degrade moddaki bir örnek isteklere 200 döner ve dışarıdan bakınca
sağlıklıdır. Bu alan olmadan kotanın örnek başına uygulandığı ancak fatura
büyüdüğünde anlaşılırdı. Alan iki yerde kapıya bağlandı:

- `backend-deploy.yml` smoke test'i — sayaç yapılandırılmışken `shared`
  görmezse dağıtımı **düşürür**; yanlış adres, kapalı port ve yanlış parola
  burada yakalanır.
- Rollout sırasında izlenecek metrik listesi (issue #12).

## Karar 4 — Kota anahtarı HMAC'lenir; tuz paylaşılan sayaçta zorunludur

Depoya yazılan anahtar `HMAC-SHA256(tuz, çağıran kimliği)`'nin ilk 128 bitidir.
`QUOTA_KEY_SALT` tanımlı değilken `QUOTA_REDIS_URL` verilirse servis **açılmaz**.

### Gerekçe

Çağıran kimliği `ip:88.x.y.z` ya da bir erişim belirteci kimliğidir; ikisi de
kişisel veridir (issue #9, Data Safety yüzeyi). Ham yazmak, uygulamanın hiçbir
yerde saklamadığı bir veriyi bir sayaç deposuna taşırdı.

Düz SHA-256 yetmez: IPv4 uzayı 2^32'dir, tuzsuz özet dakikalar içinde geri
çevrilir. Tuz ayrıca **tüm örneklerde aynı** olmalıdır — farklıysa örnekler ayrı
anahtarlara yazar ve paylaşılan sayaç hiçbir şey çözmez. İki başarısızlık da
sessizdir; bu yüzden eksik tuz bir uyarı değil, açılış hatasıdır (aynı disiplin:
`AUTH_TOKEN_SECRET`, ADR-0008).

Yan fayda: anahtar uzunluğu sabittir ve `PEXPIRE` ile pencere kadar yaşar, yani
depo anahtar tablosu sessizleşen çağıranlardan kendiliğinden temizlenir.

## Karar 5 — `max-instances` tavanı artık bir kota güvencesi değildir

ADR-0009 tavanı bilinçli olarak düşük tutmuştu ("kota bellek içi ve örneğe özgü
olduğu için çok sayıda örnek, etkin kotayı örnek sayısıyla çarpar"). Bu gerekçe
ortadan kalktı: paylaşılan sayaç yapılandırıldığında tavan yalnız bir kapasite
ve maliyet ayarıdır, trafikle birlikte büyütülebilir.

Buna karşılık `backend-deploy.yml`, `QUOTA_REDIS_URL` **tanımlı değilken**
tavanı 1'e indirir ve uyarı basar. Böylece kota her yapılandırmada yapısı gereği
doğru kalır: ya sayaç ortaktır, ya da tek örnek vardır.

## Sonuçlar

### Olumlu

- Etkin kota örnek sayısından bağımsız; ölçülerek doğrulandı (18 → 6).
- `:backend` hâlâ hosting'e özgü SDK içermiyor; `REDIS_URL` değiştirilerek
  sağlayıcı değişebilir.
- Sayaç deposunun arızası kesintiye değil, süreli ve görünür bir degrade moda
  yol açıyor.
- Ham çağıran kimliği süreç dışına çıkmıyor.

### Bedel

- **Gecikme.** Korumalı bir istek iki kota kontrolü yapar (adres + kimlik), yani
  iki Redis turu. Yerel ölçüm (`qa/load-test.sh`, 200 istek, eşzamanlılık 10):

  | | p50 | p95 |
  |---|---|---|
  | Örnek içi sayaç | 3 ms | 4 ms |
  | Paylaşılan sayaç | 7 ms | 14 ms |

  Kabul ediliyor: tarif üretimi saniyeler süren bir LLM çağrısı içerir, +10 ms
  algılanan sürenin ölçülemez bir payı. Ölçüm gerçek dağıtımda tekrarlanmalı.
- **Elle yazılmış protokol istemcisi.** Bedeli testle ödendi: RESP2 çerçeveleme
  sahte bir sunucuya karşı, kayan pencere script'i **gerçek Redis'e** karşı
  koşuyor ve ikisi de `build-test-lint` içinde (servis konteyneri).
- **Yeni bir işletim bileşeni.** Redis'in sağlanması, `maxmemory-policy` ayarı ve
  izlenmesi gerekir: `docs/backend-quota.md`.

### Açık kalanlar

- Redis sağlayıcısı seçilmedi ve sağlanmadı; `QUOTA_REDIS_URL_*` secret'ları
  boş olduğu sürece dağıtım tek örnekle çıkar (Karar 5).
- Gerçek dağıtımda p95 ölçümü tekrarlanmalı (ADR-0009 Faz G ile aynı ölçüm).
