# ADR-0023 — Bağlantıdan Tarif Ayrıştırma BFF'te Yapılır, İstemcide Değil

- Durum: Kabul edildi
- Tarih: 7 Eylül 2026
- Kapsam: Issue #150 kapsam maddesi *"Mimari karar (ADR): Ayrıştırmanın
  istemcide mi (HTML/JSON-LD parser) yoksa BFF backend proxy üzerinden mi
  (SSRF korumalı, rate limitli) yapılacağının netleştirilmesi"*
- İlişkili: [ADR-0006](0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md)
  (BFF'in varlık gerekçesi) · [ADR-0016](0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md)
  (pinleme ve ağ güvenlik politikası) · [ADR-0018](0018-paylasilan-kota-sayaci.md)
  (kota) · issue #9 (gizlilik politikası)

## Bağlam

Kullanıcı bir tarif sayfasının bağlantısını yapıştırıyor ya da paylaşım
menüsünden gönderiyor; uygulama o sayfadan `schema.org/Recipe` verisini
çıkarıp yerel tarif defterine ekliyor.

Sayfayı **kim indirecek ve kim ayrıştıracak**: uygulama mı, BFF mi. İki seçenek
de çalışır; fark, her birinin bu depoda neyi bozduğunda.

### Ölçülen kısıtlar

| Kısıt | Bugünkü durum | Kaynak |
|---|---|---|
| İstemci ağ istemcisi tek konağa pinli | `CertificatePinningConfig.create(API_PIN_HOST, API_PINS)` — pin **konak bazlı**, yani başka konaklar teknik olarak engellenmiyor | `NetworkModule` |
| Ağ güvenlik politikası | Cleartext release'te kapalı; politika tek dosyada ve **üretim konağı için** yazılıyor | ADR-0016 |
| İstemcide HTML ayrıştırıcı | **Yok** | `app/build.gradle.kts` |
| BFF'te HTTP istemcisi ve JSON | **Var** (`ktor-client-cio`, `kotlinx.serialization`) | `backend/build.gradle.kts` |
| Kota ve kötüye kullanım koruması | **Yalnız BFF'te var** (ADR-0018) | `Routing.guard()` |

## Karar 1 — Sayfayı BFF indirir ve ayrıştırır

İstemci yalnız URL'yi gönderir, BFF normalleştirilmiş tarifi döndürür.

Belirleyici olan üç şey:

1. **Kötüye kullanım koruması yalnız BFF'te var.** Rastgele bir URL indirmek,
   uygulamayı isteyen herkesin isteğini taşıyan bir vekile çevirir. İstemcide
   kota yok — orada yapılan indirme hiçbir sınıra tabi olmaz. BFF'te ise
   `guard()` zaten çalışıyor ve bu uç nokta ona takılır.
2. **İstemciye HTML ayrıştırıcı sokmamak.** Bugün yok; eklemek APK'ya yeni bir
   kütüphane ve yeni bir lisans satırı demek (`docs/licenses.md`). BFF'te
   ayrıştırma, JSON-LD için ek kütüphane bile gerektirmiyor (Karar 3).
3. **Tek yerde düzeltmek.** Ayrıştırma dünyanın en kırılgan işlerinden biri:
   siteler biçimlerini haber vermeden değiştirir. İstemcide olsaydı her düzeltme
   bir mağaza güncellemesi hızında yayılırdı; BFF'te bir dağıtım yeterli.

**Reddedilen: istemcide ayrıştırma.** Tek gerçek üstünlüğü, kullanıcının
URL'sinin sunucumuza hiç uğramaması olurdu — gizlilik açısından gerçek bir
kazanç. Karar 4 bunun bedelini ödemeye çalışıyor: URL saklanmıyor ve bu yazılı
bir taahhüde bağlanıyor.

## Karar 2 — SSRF koruması uç noktanın **içinde**, çağıranda değil

BFF'in rastgele URL indirmesi, iç ağa açılan bir kapıdır: `http://169.254.169.254/`
(bulut meta veri servisi) ya da `http://10.0.0.5:8080/` gibi adresler
istemciden gelebilir.

Koruma listesi uç noktanın kendisinde ve **reddetme varsayılan**:

- Yalnız `https` şeması,
- Yalnız 443 portu,
- Çözünen IP adresi özel/bağlantı-yerel/geri döngü aralıklarındaysa **red**
  (DNS çözümlemesinden **sonra** kontrol; ad kontrolü tek başına yetmez —
  bir alan adı 127.0.0.1'e çözülebilir),
- Yönlendirme takibi kapalı ya da her adımda aynı kontrol,
- Gövde boyutu ve zaman aşımı sınırlı.

Bu liste `Routing.kt`'de bir `if` yığını olarak değil, kendi tipinde ve kendi
testinde duracak: bir korumanın atlanması tek satırlık bir değişikliktir ve
kod incelemesinde kolayca gözden kaçar.

## Karar 3 — Önce JSON-LD; Microdata ertelendi

Issue ikisini de sayıyor. Bu turda yalnız **JSON-LD** yapılıyor:

- JSON-LD `<script type="application/ld+json">` içinde durur ve çıkarılması bir
  **HTML ayrıştırıcısı gerektirmez**; blok metinden alınıp `kotlinx.serialization`
  ile okunur. Microdata ise HTML ağacında dağılmış niteliklerdir ve gerçek bir
  DOM ayrıştırıcısı ister (jsoup ya da benzeri).
- Yani Microdata desteği bir **bağımlılık kararıdır**, ayrıştırma kararı değil;
  aynı ADR'de karara bağlanması ikisini birbirine karıştırırdı.

Microdata'nın eklenmesi ayrı bir issue ve ayrı bir bağımlılık değerlendirmesidir.
Desteklenmeyen sayfa, issue #150'nin kabul ölçütü gereği **anlaşılır bir hata**
döndürür — sessiz bir boş tarif değil.

## Karar 4 — URL saklanmaz; yalnız işlenir

Gönderilen bağlantı, isteğin ömrü boyunca bellekte kalır ve **hiçbir yere
yazılmaz**: ne veritabanına (zaten kullanıcı tablosu yok), ne log satırına.

Bu, fotoğraf için verilen kararla (ADR-0019, gizlilik politikası § 3.2) aynı
kalıptır ve aynı gerekçeyle yazılıdır: bir kullanıcının hangi tarif sayfasına
baktığı, saklandığında kişisel veridir. `RequestLoggingTest`'in "gövde
loglanmaz" kuralı bu uç noktayı da kapsar.

**Gizlilik politikası bu iş yayına girmeden önce güncellenir** (issue #9):
§ 3'e "bağlantıdan tarif aktarırken" bölümü girer ve `PrivacyPolicyClaimsTest`
zinciri korunur.

## Karar 5 — Kaynak bağlantı tarifle birlikte **cihazda** saklanır

`saved_recipes` şemasına `sourceUrl` eklenir (issue #150 kapsam maddesi).
Kullanıcının kendi arşivinde tarifin nereden geldiğini görmesi telif açısından
da doğru olan: içerik yeniden dağıtılmıyor, kaynağa dönüş yolu korunuyor.

Bu alan **cihazda** durur; sunucuya gitmez. Karar 4 ile çelişmiyor: orada
saklanmayan şey sunucudaki kopyadır.

## Sonuçlar

**Kazanılan:** kötüye kullanım koruması ilk günden var; istemciye yeni
kütüphane girmiyor; ayrıştırıcı düzeltmeleri mağaza güncellemesi beklemiyor.

**Ödenen bedel:** kullanıcının bakmakta olduğu tarif sayfasının adresi
sunucumuza uğruyor. Karar 4 bunu saklamamaya bağlıyor ama "uğramıyor" ile
"uğrayıp saklanmıyor" aynı şey değildir ve politika bunu açıkça yazmalıdır.

**Açık kalan:** Microdata (ayrı issue). Paylaşım menüsü girişi (`ACTION_SEND`
`text/plain`) [ADR-0014 Karar 7](0014-durum-korunumu-ve-geri-davranisi.md#karar-7--gelen-payla%C5%9F%C4%B1m-action_send-textplain-kabul)
kapsamında #195 ile karşılandı; gelen deep link (`ACTION_VIEW` / `BROWSABLE`)
ise ADR-0014 Karar 6'da ertelenmiş durumda.

## Ek — 8 Eylül 2026: yönlendirme politikası kesinleşti

Karar 2 yönlendirme için iki seçenek bırakmıştı: *"takip kapalı **ya da** her
adımda aynı kontrol"*. Seçilen: **her adımda aynı kontrol**, en çok 5 adım.

`http`→`https` ve kök→`www` yönlendirmeleri gerçek tarif sitelerinde o kadar
yaygın ki takibi tamamen kapatmak, sıradan sayfaları "desteklenmiyor" saymak
olurdu.

**Uygulama bu kararı ihlal etmişti.** `RecipeImporter` paylaşılan Ktor
istemcisini kullanıyordu; Ktor'un `HttpRedirect` eklentisi varsayılan olarak
kuruludur, yani yönlendirme **takip ediliyordu** ve guard yalnız ilk adresi
görüyordu. İkisinden hiçbiri sağlanmamıştı.

Sonuç, Karar 2'nin kapatmak için yazıldığı kapının açık kalmasıydı ve bu kez
DNS oyunu bile gerekmiyordu: saldırgan kendi genel sunucusunu verir, sunucu
`302` ile `http://169.254.169.254/…` adresine yönlendirir, BFF oraya kendisi
gider. `ImportUrlGuard`'ın **kabul edilmiş** TOCTOU riskinden çok daha ucuz bir
yol — o risk "çözümleme ile istek arasında adres değişebilir" diyordu; burada
adres değişmiyor, sunucu başka bir adrese gitmesi söylendiği için gidiyor.

Ölçüldü: yönlendirme takibi açıkken dört testin dördü de düşüyor, kapalıyken
12/12 geçiyor.

**Alınan ders kararın kendisinde değil, kararın kapıya bağlanmamasında.** Karar
2'nin diğer dört maddesinin (`https`, port, çözünen IP, gövde sınırı) hepsinin
`ImportUrlGuardTest` ve `RecipeImporterTest`'te testi vardı; yönlendirme
maddesinin yoktu. Kapısı olmayan madde, yazılmış olmasına rağmen uygulanmadı ve
bunu kimse fark etmedi — deponun `CLAUDE.md`'de tekrarladığı *"yazıydı, kapı
değildi"* kalıbının aynısı, bu kez bir ADR maddesinde.
