# ADR-0016 — Sertifika Pinning: İki Katman, Build Girdisi Olarak Pinler ve Rotasyon Disiplini

- Durum: Kabul edildi
- Tarih: 12 Ağustos 2026
- Kapsam: Issue #37, ROADMAP §13 7.3
- İlişkili: [ADR-0010](0010-istemci-ortam-modeli-ve-kimlik-akisi.md) Karar 4'ü
  kapatır (pinning "issue #37'ye bırakılır" demişti),
  [ADR-0009](0009-backend-dagitim-hedefi.md) (Cloud Run yönetilen sertifika),
  [ADR-0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) (belirteç takası)

## Bağlam

TLS katmanı bugüne kadar **sistem CA deposuna tam güven** üzerine kuruluydu:
`NetworkModule`'da pinning yoktu, `network_security_config.xml` yoktu ve
cleartext yasağı manifest niteliğiyle taşınıyordu. Cihaza zorla kurulmuş bir CA
ya da kurumsal MITM proxy'si, kullanıcının buzdolabı görselini ve malzeme
listesini çözebilirdi.

ADR-0010 Karar 4 pinning'i bilinçli olarak ertelemişti; gerekçeleri hâlâ
geçerli ve bu ADR onları çürütmüyor, **karşılıyor**:

| ADR-0010'un çekincesi | Bu ADR'deki karşılığı |
|---|---|
| Pin rotasyonu yanlış yönetilirse kurulu istemciler kilitlenir | Karar 2 (yedek pin **zorunlu**), Karar 5 (rotasyon runbook'u), Karar 6 (süre denetimi) |
| Pin, dağıtılmış servisin zincirinden alınır; servis yok | Karar 2: pin bir **build girdisi**; altyapı bugün kurulur, değer go-live'da girer |
| Cloud Run yönetilen sertifikası kendiliğinden yenilenir | Karar 3: yaprak sertifika değil, **anahtar politikası** pinlenir |

Bugün yapılan iş, pin değerlerini seçmek değil; pinlemeyi **unutulamaz** hâle
getirmek.

## Karar 1 — İki katman birden: üretilen NSC **ve** OkHttp `CertificatePinner`

Platform yapılandırması (`network_security_config.xml`) ile OkHttp pinleyicisi
birlikte kurulur; ikisi de aynı `NetworkSecurityPolicy` nesnesinden yazılır.

- **Gerekçe — NSC tek başına yetmiyor:** NSC'nin `pin-set` niteliği zorunlu bir
  `expiration` taşır ve **o tarihten sonra platform pinlemeyi uygulamaz**. Bu,
  kilitlenmeye karşı bilinçli bir sübaptır; ama tek katman olsaydı, süresi
  geçmiş bir sürüm "pinli" sanılıp korumasız çalışırdı. OkHttp katmanının
  böyle bir sübabı yoktur.
- **Gerekçe — OkHttp tek başına yetmiyor:** NSC politikayı **platform TLS
  yığınına** yazar; ileride OkHttp'den geçmeyen bir bağlantı (WebView, üçüncü
  parti SDK, `HttpURLConnection`) doğarsa onu da kapsar. Ayrıca cleartext
  politikasının tek doğruluk kaynağı olur.
- **Gerekçe — test edilebilirlik:** NSC pin hatası yalnız cihazda gözlenir;
  OkHttp katmanı JVM'de, gerçek TLS el sıkışmasıyla doğrulanabilir
  (`CertificatePinningTest`) ve bu sayede kapı `build-test-lint` içinde koşup
  **merge'i bloklayabiliyor**. Cihaz testleri nightly'dir ve bloklamaz
  (CLAUDE.md § "yeşil CI doğrulandı demek değildir").
- **Reddedilen seçenek — yalnız NSC:** issue #37'nin metni bunu öneriyordu
  ("OkHttp `CertificatePinner` yalnız NSC'nin kapsamadığı bir senaryo doğarsa").
  Kapsanmayan senaryo hemen doğdu: kabul ölçütünün kendisi
  ("MockWebServer + kendinden imzalı sertifika ile pin başarısızlık senaryosu
  otomatik testli") yalnız NSC ile karşılanamıyor.
- **Reddedilen seçenek — yalnız OkHttp:** cleartext politikasının manifest'te
  kalması gerekirdi; issue #37 bunu açıkça tek dosyada topluyor.
- **Sonuç:** İki katman ayrışabilir. Ayrışmayı yapısal olarak engellemek için
  ikisi de tek kaynaktan üretilir ve **tam konak adını** pinler (alt alan adı
  kapsanmaz) — farklı konak kümeleri pinleseydi biri diğerini sessizce etkisiz
  bırakabilirdi.

## Karar 2 — Pinler kaynak kodda değil, build girdisinde; adres varsa pin zorunlu

Pinler `api.pins.<env>` / `API_PINS_<ENV>` üzerinden okunur (adreslerle aynı
mekanizma, ADR-0010 Karar 2). Gerçek bir adres yapılandırıldığı **anda** pin
yoksa yapılandırma aşamasında build kırılır.

- **Gerekçe:** Pinning'in klasik ölüm biçimi teknik değil, süreçseldir:
  go-live telaşında "sonra ekleriz" listesine düşer. Guardrail bunu imkânsız
  kılıyor — pinsiz bir üretim derlemesi artık **üretilemiyor**. Yer tutucu
  adresli (`https://api.invalid/`) derleme muaf: o build zaten ağa çıkmıyor.
- **Gerekçe — depoya pin yazılmaması:** Rotasyonu kod değişikliğine bağlamak,
  acil bir sertifika değişiminde düzeltmeyi mağaza güncellemesi hızına indirir.
  Ayrıca üretim konak adı `pin-set` içinde geçtiği için statik bir XML,
  issue #7'nin "adres depoya girmez" ölçütünü ilk commit'te çiğnerdi. Bu yüzden
  `network_security_config.xml` **üretiliyor**, depoda durmuyor.
- **Zorunlu doğrulamalar (build):** biçim (`sha256/` + 43 karakter base64),
  tekrar yok, **en az iki pin**, geçerli ve gelecekte bir `expiration`.
- **Reddedilen seçenek — tek pin:** OWASP MASVS yedek pini şart koşuyor ve
  gerekçe pratiktir: tek pinle çıkılan sürüm, sunucu anahtarı acil değiştiğinde
  uygulamayı kendi backend'inden kilitler.
- **Sonuç:** Yedek pin **çevrimdışı** üretilmiş, sunucuda hiç bulunmamış bir
  anahtarın pini olmalı; aksi halde sunucuya giren saldırgan iki pini birden
  geçersizleştirebilir. Üretimi runbook'ta.

## Karar 3 — Cloud Run'da yaprak sertifika pinlenmez; anahtar politikası pinlenir

Pin değeri go-live'da girilir ve **hangi anahtarın** pinleneceği sunum
katmanına göre seçilir:

| Sunum | Pinlenecek | Bedel |
|---|---|---|
| Cloud Run yönetilen sertifika (bugünkü) | Ara CA'nın (Google Trust Services) SPKI'si | Koruma "bu CA'nın verdiği herhangi bir sertifika" düzeyine iner |
| HTTPS yük dengeleyici + kendi sertifikamız | Kendi açık anahtarımızın SPKI'si + çevrimdışı yedek | Sertifika yönetimi bize geçer |

- **Gerekçe:** Google yönetilen sertifikayı kendiliğinden yeniliyor ve
  **anahtarı koruduğu garanti değil**. Yaprak SPKI'yi pinlemek, uygulamayı
  bizim kontrolümüzde olmayan bir takvimle kilitlenmeye açık bırakır —
  ADR-0010'un çekincesi tam olarak buydu ve teknik olarak haklıydı.
- **Reddedilen seçenek — yaprağı pinleyip sık sürüm çıkmak:** rotasyon
  penceresini mağaza inceleme süresine bağlar; bir gecikme tüm kurulu tabanı
  düşürür.
- **Sonuç:** Ara CA pinlemesi bir ara çözümdür ve bunu saklamıyoruz: koruma
  "sistem CA deposundaki **herhangi** bir CA" yerine "tek bir CA" demektir —
  cihaza kurulmuş sahte kurumsal CA'yı yine de eler, ki tehdit modelinin ana
  maddesi odur. Kendi anahtarımıza geçiş, yük dengeleyiciye taşındığında
  yapılacak iş olarak runbook'ta.

## Karar 4 — Pin hatası kendi hata tipini alır ve **yeniden denenmez**

`SSLPeerUnverifiedException` ve `SSLHandshakeException` →
`AppError.InsecureConnection`; `ResilientRecipeRepository` bu hatayı yeniden
denemez.

- **Gerekçe — ayrı tip:** `AppError.Network`'e düşseydi kullanıcı "internetinizi
  kontrol edin" görürdü; araya giren bir ağda bu yanlış yönlendirmedir. Ayrım
  gözlemlenebilirlik için de gerekli — MITM girişimi ile sertifika rotasyon
  kazası, çevrimdışılık gürültüsünün içinde ayırt edilemezdi.
- **Gerekçe — yeniden denememe:** pin uyuşmazlığı geçici bir aksaklık değil,
  deterministik bir rettir; tekrar denemek yalnız araya giren tarafa ikinci bir
  el sıkışma sunar.
- **Reddedilen seçenek — tüm `SSLException`'ları güvensiz saymak:** sıradan
  bağlantı kopmaları da o sınıfa düşüyor; kullanıcıya sebepsiz güvenlik uyarısı
  gösterilirdi.
- **Sonuç:** Kullanıcı metni bilinçli olarak ürkütmüyor, yönlendiriyor: en sık
  sebep saldırı değil, araya giren kurumsal/halka açık ağdır. Ham SSL istisnası
  hiçbir zaman UI'a taşınmaz.

## Karar 5 — Certificate Transparency doğrulaması **eklenmez**

`appmattus/certificatetransparency` değerlendirildi, bu sürüme alınmadı.

- **Gerekçe:** CT, pinning'in alternatifi değil tamamlayıcısıdır ve farklı bir
  saldırıyı hedefler (kamuya açık bir CA'nın izinsiz sertifika üretmesi).
  Karar 3'teki ara CA pinlemesi zaten aynı CA'ya daraltıyor; CT'nin bu
  yapılandırmada eklediği koruma dar, getirdiği bağımlılık ve log listesi
  bakımı gerçek.
- **Sonuç:** Kendi anahtarımıza (yük dengeleyici) geçildiğinde yeniden
  değerlendirilir. Yeniden değerlendirme tetiği runbook'ta kayıtlı.

## Karar 6 — Süre sonu iki yerde denetlenir; sayaç #12'ye bırakılır

Build, süresi geçmiş pin-set'le derlemeyi kırar ve son 60 güne girildiğinde
uyarır; `PinExpirationTest` derlenmiş APK'nın taşıdığı tarihi denetler ve
30 günün altında kırmızıya döner.

- **Gerekçe:** Sertifika yenileme + mağaza incelemesi + kademeli rollout
  birlikte haftalar sürer. Süre sonunun sessizce geçmesi, pinlemenin sessizce
  kapanması demektir (Karar 1).
- **Bugünkü sınır — dürüstçe:** üretim adresi henüz yapılandırılmadığı için
  `BuildConfig.API_PINS` boştur; `PinExpirationTest` boş yapılandırmanın
  *tutarlılığını* doğrular, bir tarihi değil. Asıl denetim pinler girildiği gün
  kendiliğinden devreye girer. TEST_LOG.md bunu ayrı satırda kaydeder —
  koşulmamış bir denetim başarılı sayılmaz.
- **Reddedilen seçenek — pin hatası sayacı eklemek:** issue #37'nin
  gözlemlenebilirlik maddesi, sayacın **nereye** gideceğine bağlı ve o karar
  issue #12'nin (araç seçimi, rıza, Data Safety etkisi) konusu. Hiçbir yere
  akmayan bir sayaç, ölçülüyor sanılan bir metrik üretirdi.
- **Sonuç:** `AppError.InsecureConnection` ayrımı sayacın bağlanacağı yeri
  hazırlıyor; issue #12 kapandığında tek noktadan beslenir.

## Sonuçlar

- Debug manifest overlay'i (`usesCleartextTraffic="true"`) **kaldırıldı**:
  debug'da cleartext artık tüm konaklara değil yalnız `localhost` ve
  `127.0.0.1`'e açık. Geliştirme akışı (QA mock, `adb reverse`, instrumented
  testlerin cihaz içi MockWebServer'ı) etkilenmiyor, yüzey daralıyor.
- Yeni bir build type eklenip politikası tanımlanmazsa build kırılır; sessizce
  pinsiz varyant üretilemez.
- Go-live kontrol listesine iki girdi eklendi: pin üretimi ve
  `API_PINS_PRODUCTION*` secret'larının release workflow'una tanıtılması
  (`docs/pin-rotasyon-runbook.md`).
- Karar 3'ün ara CA seçimi, yük dengeleyiciye geçişte yeniden ele alınacak açık
  maddedir.
