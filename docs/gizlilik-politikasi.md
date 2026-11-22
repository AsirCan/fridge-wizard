# Buzdolabı Sihirbazı — Gizlilik Politikası

**Yürürlük tarihi:** `[TARİH]`
**Son güncelleme:** `[TARİH]`
**English version:** [privacy-policy.md](privacy-policy.md)

> **Doldurulacak alanlar:** `[VERİ SORUMLUSU]`, `[ADRES]`, `[E-POSTA]`, `[TARİH]`,
> `[BARINDIRMA BÖLGESİ]`. Bu alanlar doldurulmadan politika yayımlanmamalıdır.

---

## Kısaca

Buzdolabı Sihirbazı, elinizdeki malzemelerden tarif öneren bir Android
uygulamasıdır.

- **Hesap açmanız gerekmez.** Ad, e-posta, telefon veya konum toplamıyoruz.
- **Reklam yok, analitik yok, çökme izleme yok.** Uygulamada üçüncü taraf
  reklam, analitik veya çökme izleme yazılımı bulunmuyor. (Play üzerinden
  kurulumda işletim sisteminin ilettiği çökme bilgisi için bkz. § 4.)
- **Kaydettikleriniz cihazınızda kalır.** Tarifler, alışveriş listesi, kiler ve
  tercihler yalnızca telefonunuzda saklanır; sunucularımızda kopyası yoktur.
- **Fotoğraflar saklanmaz.** Çektiğiniz fotoğraf yalnızca o analiz süresince
  işlenir; ne cihazda ne sunucuda kaydedilir.
- **İsteğe bağlı AI içerik bildirimi:** Hatalı veya uygunsuz bir yapay zekâ
  tarifini bildirmeyi seçerseniz bildirim nedeni, isteğe bağlı yorumunuz ve
  bildirilen tarif metni kimliğinizle ilişkilendirilmeden sunucuda en fazla
  90 gün saklanır (§ 3.4).
- **Cihazınızdaki her şeyi tek dokunuşla silebilirsiniz.** Ayarlar → "Tüm
  verilerimi sil" (kimlikle ilişkisiz AI içerik bildirimleri 90 günde otomatik
  silinir; bkz. § 7).

---

## 1. Veri sorumlusu

| | |
|---|---|
| Veri sorumlusu | `[VERİ SORUMLUSU]` |
| Adres | `[ADRES]` |
| İletişim | `[E-POSTA]` |

KVKK kapsamında "veri sorumlusu", GDPR kapsamında "controller" sıfatıyla
hareket edilmektedir.

## 2. Cihazınızda kalan veriler

Aşağıdakiler **yalnızca telefonunuzda** saklanır. Sunucularımıza gönderilmez ve
bizde kopyası bulunmaz.

| Veri | Nerede | Ne kadar |
|---|---|---|
| Kaydettiğiniz tarifler | Uygulama veritabanı (Room) | Siz silene kadar |
| Tarif geçmişi | Uygulama veritabanı | **En fazla 20 kayıt**; daha eskiler otomatik düşer |
| Alışveriş listesi | Uygulama veritabanı | Siz silene kadar |
| Kiler (malzemeler ve son kullanma tarihleri) | Uygulama veritabanı | Siz silene kadar |
| Tercihleriniz: tarif dili, diyet etiketleri, alerjenler, tercih edilen mutfak | Uygulama tercihleri (DataStore) | Siz silene kadar |
| Tanıtım ekranını gördüğünüz bilgisi | Uygulama tercihleri | Siz silene kadar |

Uygulamayı kaldırdığınızda bu verilerin tamamı silinir.

## 3. Sunucularımıza gönderilen veriler

Tarif üretmek, fotoğraftaki malzemeleri tanımak, bir bağlantıdan tarif aktarmak
ve hatalı/uygunsuz bir yapay zekâ tarifini bildirmek için bazı bilgiler
sunucumuza (BFF) gönderilir. Tarif üretimi, fotoğraf tanıma ve bağlantıdan
aktarma istekleri sunucuda saklanmaz; sunucuda süreli olarak saklanan tek
kayıt, kullanıcının isteğe bağlı olarak gönderdiği yapay zekâ içerik
bildirimidir (§ 3.4 — kimlikle ilişkilendirilmez, en fazla 90 gün tutulur).

### 3.1 Tarif üretirken

Gönderilen: malzeme adları, miktarlar ve birimler; tarif dili; porsiyon sayısı;
varsa süre sınırı, alerjenleriniz, diyet etiketleriniz ve tercih ettiğiniz
mutfak.

Bu bilgiler tarifi üretmek için kullanılır ve **isteğin sonunda düşer**;
veritabanına yazılmaz.

### 3.2 Fotoğraftan malzeme tanırken

Gönderilen: fotoğrafın kendisi ve tarif dili.

Fotoğrafın işlenişi:

1. Telefonunuzda küçültülür (en uzun kenar en fazla 1280 piksel) ve JPEG olarak
   sıkıştırılır. Bu işlem **yalnızca bellekte** yapılır; dosya olarak
   kaydedilmez.
2. Şifreli bağlantı üzerinden sunucuya, oradan da yapay zekâ sağlayıcısına
   iletilir.
3. Yanıt döndüğünde bellekten düşer.

Aynı fotoğrafı arka arkaya iki kez göndermemek için uygulama, o oturum boyunca
en fazla **8 sonucu** telefonun belleğinde tutar. Bu önbellek diske yazılmaz ve
uygulamayı kapattığınızda kaybolur.

**Fotoğrafınız hiçbir aşamada kaydedilmez.** Ne cihazda, ne sunucumuzda.
Yapay zekâ sağlayıcısının saklama politikası için bölüm 5'e bakınız.

### 3.3 Bağlantıdan tarif aktarırken

Gönderilen: yapıştırdığınız **sayfa adresinin kendisi**.

Bu, bu bölümdeki diğer maddelerden bir noktada ayrılıyor ve açıkça yazmak
istiyoruz: adres sunucumuza uğruyor. Uğramasaydı sayfayı okuyamazdık.

Adresin işlenişi:

1. Sunucumuz adresi güvenlik açısından denetler (yalnızca `https`, yalnızca
   genel internete açık adresler).
2. Sayfayı **sunucumuz** indirir — telefonunuz değil. Yani ziyaret ettiğiniz
   tarif sitesi sizin IP adresinizi değil bizimkini görür.
3. Sayfadan yalnızca tarifin yapılandırılmış alanları (başlık, malzemeler,
   adımlar, süreler, porsiyon, görsel adresi) çıkarılır.
4. Sayfa metni ve adres, yanıt döndüğü anda bellekten düşer.

**Adres sunucumuzda saklanmaz.** Sunucu kayıtlarına da yazılmaz: bölüm 3.6'da
görüleceği gibi kayıtlara yalnızca istek **yolu** girer, gövdesi değil — adres
ise gövdede taşınır.

Tarifi kaydetmeyi seçerseniz kaynak adresi **telefonunuzda**, tarifin yanında
saklanır. Böylece kaydettiğiniz tarifin nereden geldiğini görebilir ve kaynağa
dönebilirsiniz. Bu kopya cihazınızdan çıkmaz (bölüm 2).

Yapay zekâ sağlayıcısına bu işlemde **hiçbir şey gönderilmez**; içe aktarma
sayfanın kendi yayımladığı veriyi okur, model kullanmaz.

### 3.4 Yapay zekâ içeriğini bildirirken

Yapay zekâ tarafından üretilen bir tarifi zararlı, uygunsuz, hatalı veya yanlış
alerjen uyarılı bularak uygulama içinden bildirdiğinizde yalnızca şu bilgiler
sunucumuza gönderilir:

- **Gönderilen:** bildirim nedeni (`HARMFUL`, `WRONG_ALLERGEN`, `INAPPROPRIATE`,
  `INCORRECT`, `OTHER`), varsa isteğe bağlı kısa açıklamanız (en fazla **500
  karakter**, aşarsa kırpılır; kişisel bilgi yazmamanız istenir), bildirdiğiniz
  yapay zekâ tarifinin metni (başlık, açıklama, tarifin malzeme adları/miktarları,
  adımlar, alerjen uyarıları) ile dil, prompt sürümü ve şema sürümü.
- **Gönderilmeyen ve saklanmayan:** buzdolabınızdaki malzeme listeniz, alerjen
  profiliniz, diyet ve mutfak tercihleriniz, Google hesap kimliğiniz, e-posta
  adresiniz, cihaz kimliğiniz ve IP adresiniz.
- **Amaç, paylaşım ve saklama süresi:** Bildirim yalnızca yapay zekâ güvenliği
  ve tarif kalitesi incelemesi amacıyla toplanır, **üçüncü taraflarla
  paylaşılmaz** ve kimliğinizle ilişkilendirilmeden sunucuda (Redis) en fazla
  **90 gün** saklanır; süre dolduğunda otomatik olarak silinir (TTL). Kayıt
  hesap veya cihaz kimliğinizle ilişkilendirilmediği için bildirim bazında
  tekil silme talebi yapılamaz.
- **Kötüye kullanım koruması:** Bildirim ucu mevcut oturum doğrulamasından geçer
  ve kurulum başına saatte en fazla **10 bildirim** kabul eder. Kimlik bilgisi
  yalnızca bu saatlik hız sınırı sayacı için geçici kullanılır; bildirim kaydına
  **yazılmaz**.

### 3.5 Kötüye kullanımı önlemek için

| Veri | Amaç | Saklama |
|---|---|---|
| Uygulama bütünlük belirteci (Google Play Integrity) | İsteğin gerçekten bu uygulamadan geldiğini doğrulamak | Doğrulama anında kullanılır, saklanmaz |
| Belirteçten türetilen **opak** cihaz kimliği | Kota takibi | Yalnızca istek sırasında; kalıcı kayıt yok |
| Erişim belirteci | Oturum doğrulaması | **Yalnızca telefon belleğinde**, 15 dakika. Diske yazılmaz |
| Kota sayacı anahtarı | Aşırı kullanımı sınırlamak | Anahtar HMAC-SHA256 ile geri döndürülemez biçime çevrilir; genel istek sayacı **60 saniyelik**, bildirim hız sınırı **1 saatlik**, yalnızca Google ile giriş ve ilgili katman etkinleştirildiğinde çalışan uzun pencereli hesap kotası ise varsayılan **24 saatlik** (yapılandırmaya göre daha uzun olabilen) pencere kadar yaşar ve kendiliğinden düşer |

Kota sayacında IP adresiniz veya cihaz kimliğiniz **düz hâliyle tutulmaz**;
yalnızca gizli bir anahtarla üretilmiş, geri çevrilemeyen bir özet tutulur ve
pencere sonunda kendiliğinden silinir.

### 3.6 Sunucu kayıtları (log)

Her istek için şunlar kaydedilir: istek kimliği, HTTP metodu, **yol** (sorgu
dizesi olmadan), yanıt kodu ve süre. İçerik bildirimlerinde bunlara ek olarak
yalnızca bildirim kimliği, nedeni, dil ve prompt/şema sürümü yazılır.

Kaydedilmeyenler: malzeme adlarınız, fotoğraflarınız, tarif içerikleri, bildirim
açıklamanız, yapay zekâya gönderilen metinler ve yapay zekâdan gelen yanıtlar.

Barındırma platformunun (Google Cloud Run / Cloud Logging) kendi istek kayıtları
IP adresi ve tarayıcı/cihaz bilgisi (user-agent) içerebilir ve sağlayıcının
saklama süresi sonunda otomatik silinir; bu kayıtlar kişiye göre aranıp silinmez.

## 4. Toplamadığımız veriler

- Ad, soyad, e-posta, telefon numarası
- Konum
- Rehber, takvim, dosya veya diğer uygulamalara ait veriler
- Reklam kimliği (uygulamada reklam yoktur)
- Analitik veya kullanım istatistikleri
- Çökme raporları

> **Çökme ve donma (ANR) hakkında bir açıklık.** Uygulama kendi içinde çökme
> raporu toplamaz; bunun için hiçbir yazılım kütüphanesi içermez. Ancak
> uygulamayı Google Play üzerinden kurduysanız, **cihazınızın işletim sistemi**
> çökme ve donma bilgisini Google'a iletebilir ve biz bu bilgiyi Play
> Console'da toplu istatistik ve teknik hata kaydı olarak görürüz. Bu veriyi
> uygulama toplamaz, biz yönlendirmeyiz ve içinde tarifleriniz, malzemeleriniz,
> fotoğraflarınız veya sizi tanımlayan bir bilgi bulunmaz. Bu aktarım
> cihazınızın Google hesap ve Play ayarlarındaki tercihlerinize tabidir.

## 5. Üçüncü taraflar

| Taraf | Ne alıyor | Neden |
|---|---|---|
| **Google — Gemini (yapay zekâ)** | Malzeme listeniz ve tercihleriniz; malzeme tanıma kullanıyorsanız fotoğraf | Tarif üretimi ve fotoğraf analizi |
| **Google — Play Integrity** | Uygulama bütünlük belirteci | İsteğin gerçek uygulamadan geldiğini doğrulamak |
| **Barındırma sağlayıcısı** | Sunucu isteklerinin taşınması | Servisin çalışması. Bölge: `[BARINDIRMA BÖLGESİ]` |

Verileriniz **satılmaz**, reklam amacıyla paylaşılmaz ve bu tablodakiler dışında
hiçbir tarafa aktarılmaz.

Yapay zekâ sağlayıcısına gönderilen veriler, sağlayıcının kendi işleme ve
saklama koşullarına tabidir. Gönderilen istekler hesabınıza değil, anonim bir
kota kimliğine bağlıdır; sağlayıcı sizi bizim üzerimizden kimliklendiremez.

## 6. Yapay zekâ kullanımı hakkında

Tarifler bir yapay zekâ modeli tarafından üretilir. Bu şu anlama gelir:

- Tarifler **hata içerebilir**; miktarlar, süreler ve pişirme sıcaklıkları her
  zaman doğru olmayabilir.
- Uygulama **tıbbi veya diyetetik tavsiye vermez**. Alerji, kronik hastalık veya
  özel beslenme durumlarında bir uzmana danışın.
- Bildirdiğiniz alerjenler için uyarı üretilmeye çalışılır, ancak bu **güvenlik
  garantisi değildir**. Malzeme etiketlerini her zaman kendiniz kontrol edin.
- Gıda güvenliği notları genel bilgidir; çiğ et, yumurta ve süt ürünlerinde
  yerel gıda güvenliği kurallarına uyun.

## 7. Verilerinizi silme

Adım adım silme talimatları ve veri saklama özeti için bağımsız silme sayfamıza
da bakabilirsiniz: [Hesap ve veri silme](hesap-silme.md).

**Uygulama içinden:** Ayarlar → **"Tüm verilerimi sil"**. Bu işlem kaydettiğiniz
tarifleri, tarif geçmişini, alışveriş listesini, kileri ve tercihlerinizi siler.
İşlem **geri alınamaz**.

**Uygulamayı kaldırarak:** Cihazdaki tüm uygulama verisi silinir.

**Sunucu tarafında:** Tariflerinizin, listelerinizin veya kilerinizin kopyası
sunucuda tutulmaz; hesap tablosu bulunmaz. İstisna: isteğe bağlı olarak
gönderdiğiniz yapay zekâ içerik bildirimleri sunucuda (Redis) en fazla **90
gün** saklanır; ancak bu kayıtlar hesap veya cihaz kimliğinizle
ilişkilendirilmediği için tekil olarak bulunup silinemez, süre sonunda otomatik
olarak silinir (§ 3.4). Google ile girişin etkin olduğu sürümlerde giriş
yaptıysanız sunucu yalnızca Google hesap kimliğinizin **tuzlanmış, geri
çevrilemez bir özetini** kısa ömürlü erişim belirtecinin içinde taşır; hiçbir
veritabanına yazılmaz. Hız sınırı ve kota sayacı kayıtları pencere sonunda
kendiliğinden düşer: genel istek hız sınırı **60 saniye**, bildirim hız sınırı
**1 saat**, yalnızca Google ile giriş ve ilgili sunucu katmanı etkinleştirildiğinde
devreye giren uzun pencereli hesap kotası ise varsayılan **24 saat**
(yapılandırmaya göre daha uzun olabilir; v1.0'da giriş kapalı olduğundan
oluşmaz).

**Hesabınızı silerek (yalnızca Google ile girişin etkin olduğu sürümlerde):**
v1.0 sürümünde Google ile giriş kapalı olduğundan Hesap bölümü uygulamada
görünmez ve cihazdaki tüm veriler yukarıdaki Ayarlar → **"Tüm verilerimi sil"**
yoluyla silinir. İsteğe bağlı Google ile giriş ileride (v1.1) etkinleştirildiğinde
Ayarlar altındaki Hesap ekranında sunulacak **"Hesabımı sil"** seçeneği bu
cihazdaki oturumunuzu kapatıp aynı yerel silmeyi yapacaktır. Google hesabınızı
silmez — o sizin ve Google'ın arasındadır.

### 7.1 Ne silinir, ne saklanır

| Veri | Nerede | Silme talebinde |
|---|---|---|
| Kayıtlı tarifler, geçmiş, alışveriş listesi, kiler | Cihaz (Room) | **Silinir** — anında ve geri alınamaz |
| Tercihler (dil, tema, diyet, alerjen, mutfak) | Cihaz (DataStore) | **Silinir** |
| Oturum içi malzeme listesi ve tarif isteği | Cihaz (bellek) | **Silinir** — kalıcı olmaması silinmemesini haklı çıkarmaz |
| Google hesap e-postası (yalnızca Google ile giriş etkinse) | Cihaz (DataStore) | **Silinir** |
| Erişim belirteci | Cihaz (yalnız bellek) | **Silinir**; zaten en çok 15 dakika yaşar |
| Kullanıcı hesabı kaydı | **Yok** | Sunucuda kullanıcı tablosu bulunmuyor; silinecek kayıt yok |
| Kota sayacı anahtarı | Sunucu (Redis) | Talep gerekmez: HMAC'lıdır; genel hız sınırı **60 saniye**, bildirim hız sınırı **1 saat**, yalnızca Google ile giriş ve ilgili katman etkinken çalışan uzun pencereli hesap kotası ise varsayılan **24 saat** (yapılandırmaya göre daha uzun olabilir) sonra kendiliğinden düşer |
| Sunucu erişim kayıtları (log) | Sunucu | İstek gövdesi loglanmaz; kayıtlarda sizi tanımlayan bir alan yoktur |
| AI içerik bildirimleri | Sunucu (Redis) | **Tekil silme yapılamaz** (hesap, cihaz kimliği veya kullanıcı girdisiyle ilişkilendirilmez); en fazla **90 gün** saklanır ve süre sonunda kendiliğinden silinir |
| Fotoğraflar | Hiçbir yerde saklanmaz | Tanıma isteği bitince bellekten düşer; silinecek bir kopya oluşmaz |

Yasal saklama yükümlülüğü nedeniyle istisna tutulan **hiçbir veri kategorisi
yoktur**; uygulamada satın alma ya da faturalama kaydı bulunmuyor. Bu değişirse
bu tablo, silme vaadinden önce güncellenir.

**Talep yoluyla:** `[E-POSTA]` adresine yazarak talepte bulunabilirsiniz.
Talepler en geç 30 gün içinde yanıtlanır.

## 8. Haklarınız

KVKK (Türkiye) ve GDPR (AB) kapsamında; verilerinize erişme, düzeltilmesini
veya silinmesini isteme, işlemenin sınırlandırılmasını talep etme, işlemeye
itiraz etme ve verilerinizin taşınmasını isteme haklarına sahipsiniz.

Giriş yapmak isteğe bağlı olduğu ve kişisel veriler cihazınızda kaldığı için bu
hakların çoğunu **doğrudan uygulama içinden** kullanabilirsiniz (bölüm 7).

Başvuru: `[E-POSTA]`. Türkiye'de Kişisel Verileri Koruma Kurumu'na, AB'de
bulunduğunuz ülkenin veri koruma otoritesine şikâyet hakkınız saklıdır.

## 9. Hukuki dayanak (GDPR)

| İşleme | Dayanak |
|---|---|
| Tarif üretimi ve malzeme tanıma | Sözleşmenin ifası (Md. 6/1-b) — talep ettiğiniz hizmetin sunulması |
| Kötüye kullanım ve kota koruması | Meşru menfaat (Md. 6/1-f) — servisin ayakta ve maliyetin sürdürülebilir kalması |
| Yapay zekâ içerik bildiriminin incelenmesi | Meşru menfaat (Md. 6/1-f) — hatalı, zararlı veya yanlış alerjen uyarılı AI çıktılarının iyileştirilmesi (kayıt kimlikle ilişkilendirilmez, en fazla 90 gün saklanır) |

## 10. Çocukların gizliliği

Uygulama 13 yaşın altındaki çocuklara yönelik değildir ve bilerek onlardan veri
toplamaz.

## 11. Güvenlik

- Tüm ağ trafiği **TLS ile şifrelenir**; şifresiz (HTTP) bağlantı uygulama
  tarafından reddedilir.
- Sunucu sertifikası **pinlenir**: sahte bir sertifikayla araya girme girişimi
  bağlantıyı keser.
- Erişim belirteçleri diske yazılmaz ve 15 dakikada geçersiz olur.
- Sunucuda hesap tablosu veya kalıcı kullanıcı profili tutulmaz; saklanan tek
  kayıt, kimlikle ilişkilendirilmeyen ve en fazla 90 gün sonra otomatik silinen
  isteğe bağlı AI içerik bildirimleridir (§ 3.4).

Hiçbir sistem tümüyle güvenli değildir; güvenlik açığı bildirimi için
[SECURITY.md](../SECURITY.md) belgesine bakınız.

## 12. İzinler

Uygulamanın kendi talep ettiği izinler şunlardır ve üçü de isteğe bağlıdır:

- **Kamera** — yalnızca malzeme fotoğrafı çekmek için. İzni vermeden
  malzemeleri elle de girebilirsiniz.
- **Bildirimler** — yalnızca pişirme sayacının geri sayımını göstermek ve süre
  dolduğunda haber vermek için. Bildirim izni verilmezse sayaç yalnız uygulama
  ekranında çalışır; başka hiçbir davranış değişmez.
- **Alarmlar ve hatırlatıcılar** (`SCHEDULE_EXACT_ALARM`) — yalnızca pişirme
  sayacının süresi dolduğunda **tam zamanında** uyarabilmek için. Bu izin
  Android 13 ve üzerinde kurulumda verilmez; siz Ayarlar'dan vermediğiniz
  sürece sayaç uyarısı kurulur ama birkaç dakika gecikebilir.

Bildirimler tümüyle cihazınızda üretilir; içeriği (tarif başlığı ve adım
numarası) cihazdan çıkmaz ve hiçbir sunucuya gönderilmez.

Ağ erişimi (internet ve ağ durumu), kullanılan kütüphaneler aracılığıyla
sağlanır.

## 13. Politikadaki değişiklikler

Bu politika, uygulamanın gerçek davranışıyla birebir tutulur. Veri akışını
değiştiren her özellik — analitik, çökme izleme, hesap, bulut senkronu veya
abonelik eklenmesi dâhil — yayımlanmadan **önce** bu belgeye işlenir ve Play
Console'daki Veri Güvenliği (Data Safety) formuyla eşitlenir.

Önemli değişikliklerde uygulama içinde bilgilendirme yapılır ve yukarıdaki
"son güncelleme" tarihi değişir.

## 14. İletişim

Gizlilikle ilgili tüm sorular ve talepler: `[E-POSTA]`
