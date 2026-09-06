# Play Veri Güvenliği Formu — Cevaplar ve Dayanakları

> Kuruluş: 3 Eylül 2026 (issue #8).
> Gizlilik politikası: [gizlilik-politikasi.md](gizlilik-politikasi.md) ·
> [privacy-policy.md](privacy-policy.md).
> Silme akışı: issue #106. Çökme izleme kararı: [ADR-0020](adr/0020-cokme-anr-izleme-araci.md).

Bu belge formun **bugünkü** doğru cevaplarını, her biri hangi koda dayandığıyla
birlikte tutar. Amaç tek: form doldurulurken hiçbir satır hatırlanarak
cevaplanmasın.

> [!CAUTION]
> **Yanlış beyan edilmiş bir Veri Güvenliği formu, düzeltilmesi uygulama
> incelemesine takılan bir hatadır.** Form ile uygulamanın gerçek davranışı
> arasındaki her fark, Play tarafında politika ihlali sayılır.

## Özet cevap

**Uygulama kullanıcı verisi toplamıyor ve paylaşmıyor.**

Bu cümle bugün doğrudur ve üç yerde birden denetlenir: gizlilik politikası
metni, `PrivacyPolicyClaimsTest` ve bu belge.

## Veri türü tablosu

Play formu her veri türü için üç soru sorar: *toplanıyor mu, paylaşılıyor mu,
zorunlu mu.*

| Play veri türü | Toplanıyor? | Dayanak |
|---|---|---|
| Ad, telefon, adres | **Hayır** | İstenmiyor; manifest'te ilgili izin yok |
| E-posta | **Toplanmıyor, ama cihazda saklanıyor** | Google ile giriş **isteğe bağlıdır** (issue #103, ADR-0021). Giriş yapılırsa hesabın e-postası, hangi hesapla girildiği görünsün diye cihazdaki ayrı bir DataStore dosyasında tutulur. **Sunucuya gönderilmez ve yedeklenmez** (`backup_rules.xml` / `data_extraction_rules.xml` bu dosyayı dışlıyor). Giriş yapılmazsa hiç yazılmaz; "tüm verilerimi sil" ve çıkış siler |
| Konum (yaklaşık/kesin) | **Hayır** | Konum izni beyan edilmiyor; `PrivacyPolicyClaimsTest` beyan edilen izin listesini (CAMERA, POST_NOTIFICATIONS, SCHEDULE_EXACT_ALARM) sabitliyor — listeye bir şey eklenirse kapı kırmızıya döner |
| Kişiler, takvim, SMS, telefon kaydı | **Hayır** | İlgili izinlerin hiçbiri yok |
| Fotoğraflar ve videolar | **Hayır** — işleniyor ama toplanmıyor | Aşağıda ayrı bölüm |
| Uygulama içi arama geçmişi | **Hayır** | Arama sorgusu yalnız bellekte; loglanmıyor (`RequestContext` MDC alanları: requestId/method/path/status/durationMs) |
| Kurulu uygulamalar, cihaz kimliği, reklam kimliği | **Hayır** | Reklam SDK'sı yok; cihaz kimliği yalnız **opak** biçimde (Play Integrity belirtecinin SHA-256'sı) sunucuya gidiyor ve kalıcı saklanmıyor |
| Satın alma geçmişi | **Hayır** | Uygulama içi satın alma yok (#105 ile gelecek) |
| Çökme günlükleri, tanılama | **Hayır** — uygulama toplamıyor | Aşağıda ayrı bölüm |
| Sağlık ve fitness | **Hayır** | Beslenme tercihi kullanıcı tarafından girilir ve **cihazda kalır**; sunucuya yalnız tarif üretimi anında gider, saklanmaz |

## Ayrı açıklama gereken dört kalem

### 1. Fotoğraf — "işleniyor" ile "toplanıyor" farkı

Kullanıcı bir fotoğraf seçtiğinde ya da çektiğinde görsel:

- cihazda en uzun kenarı **1280 piksele** indirilir (`AndroidImageEncoder.MAX_DIMENSION_PX`),
- tanıma isteğiyle birlikte sunucuya gönderilir,
- yanıt döndükten sonra **diske hiç yazılmadan** bellekten düşer.

Play'in tanımında **"toplama"**, verinin uygulamanın sunucusuna gönderilip
**saklanmasıdır**. Buradaki kullanım geçici işlemedir ve Play'in kendi
istisnası kapsamındadır: veri yalnız kullanıcının istediği işlemi
gerçekleştirmek için, o işlem süresince kullanılıyor.

> [!NOTE]
> Bu istisnaya güvenilerek "hayır" denmiyor; ayrıca **beyan ediliyor**.
> Uygulamanın gizlilik politikası § 3.2 fotoğrafın saklanmadığını açıkça yazar
> ve uygulama içinde tanıma ekranında da aynı cümle görünür ("Fotoğraf yalnızca
> bu analiz için kullanılır ve saklanmaz").

### 2. Çökme günlükleri — işletim sistemi topluyor, uygulama değil

Uygulamada çökme izleme SDK'sı **yok** (ADR-0020). Play üzerinden kurulumda
işletim sistemi çökme ve ANR bilgisini Google'a iletir ve biz onu Play
Console'da toplu istatistik olarak görürüz.

**Form açısından:** bu veriyi uygulama toplamıyor, dolayısıyla "Çökme
günlükleri" **hayır** olarak işaretlenir. Android vitals, Play'in kendi
altyapısıdır ve uygulamanın veri toplaması olarak beyan edilmez.

Bu ayrım gizlilik politikasının § 4'ünde kullanıcıya da açıklandı — teknik
olarak doğru ama eksik bir cümlenin yanıltıcı olmaması için.

### 3. Malzemeler ve tarif tercihleri — sunucuya gidiyor, saklanmıyor

Tarif üretiminde malzeme listesi, porsiyon, süre sınırı, diyet tercihi ve
alerjen bilgisi sunucuya gider. Sunucu bunları **kalıcı olarak saklamaz**:
backend'de kullanıcı tablosu yoktur, Redis yalnız kota sayacı tutar ve o da
60 saniyelik pencerede HMAC'lı bir anahtardır (ADR-0018).

Log satırlarına gövde yazılmaz; bu `RequestLoggingTest` ile sabitlenmiştir.

**Form açısından:** "Uygulama etkinliği" altında toplanan bir veri yok.

### 4. Bildirim ve alarm izinleri — veri toplamıyor (issue #164)

Pişirme sayacı, uygulama kapalıyken de süre dolduğunda haber verebilsin diye
iki izin daha beyan ediliyor. **İkisi de Play formunda hiçbir veri türünü
"toplanıyor" yapmıyor:** bildirim içeriği (tarif başlığı ve adım numarası)
tümüyle cihazda üretiliyor, cihazdan çıkmıyor, hiçbir sunucuya gitmiyor ve
kalıcı olarak da saklanmıyor.

| İzin | Ne için | Verilmezse |
|---|---|---|
| `POST_NOTIFICATIONS` | Geri sayımı gösteren sessiz bildirim + süre sonu uyarısı | Sayaç yalnız uygulama ekranında çalışır; başka hiçbir davranış değişmez |
| `SCHEDULE_EXACT_ALARM` | Uyarının **tam zamanında** çalması | Uyarı yine kurulur, ama derin Doze'da birkaç dakika gecikebilir |

**`USE_EXACT_ALARM` bilerek beyan edilmiyor.** O izin kurulumda otomatik
veriliyor ama Play politikası onu çekirdek işlevi alarm/takvim olan
uygulamalara kısıtlıyor; bir tarif uygulamasının pişirme sayacı o tanıma
girmiyor ve beyan edilmesi politika ihlali riski taşırdı. Beyan edilen
`SCHEDULE_EXACT_ALARM` ise kullanıcının Ayarlar'dan verdiği, Play tarafında
kısıtlı olmayan izindir.

## Güvenlik uygulamaları bölümü

| Soru | Cevap | Dayanak |
|---|---|---|
| Veri aktarımda şifreleniyor mu? | **Evet** | Yalnız `https://` adres kabul edilir; cleartext release'te kapalı; sertifika pinlemesi (ADR-0016) |
| Kullanıcı verisinin silinmesini isteyebilir mi? | **Evet** — uygulama içinden | Ayarlar → "Tüm verilerimi sil"; `UserDataDeletionCoverageTest` her deponun silme akışında çağrıldığını denetliyor |
| Veri silme URL'si | **ZORUNLU — henüz yok (issue #106)** | #103 ile isteğe bağlı Google girişi eklendi; Play, hesap açan uygulamalardan uygulama içi **ve** web üzerinden silme yolu istiyor. Uygulama içi ayak var (Ayarlar → "Tüm verilerimi sil" + çıkış), **web ayağı yok**. ADR-0021 Karar 7: #106 kapanmadan production kanalına çıkılmaz |
| Bağımsız güvenlik denetimi | Hayır | Yapılmadı; beyan edilmeyecek |

## Hesap, senkron ve abonelik geldiğinde ne değişir

> [!IMPORTANT]
> Aşağıdakiler **bugünün cevabı değildir.** #103, #104 ve #105 yayına
> girdiğinde bu formun yeniden doldurulması gerekir; bugünkü "veri toplanmıyor"
> beyanı o gün **geçersiz** olur.

| Alan | Yeni durum |
|---|---|
| Kişisel bilgi | e-posta ve hesap kimliği **toplanır** (#103) |
| Uygulama etkinliği | senkronlanan tarif, kiler ve liste **toplanır** (#104) |
| Satın alma geçmişi | abonelik durumu **toplanır** (#105) |
| Veri paylaşımı | Play Billing tarafında Google ile ilişkilendirme |
| Durağan halde şifreleme | Sunucuda düz metin mi, uçtan uca mı — **#104'te ADR'ye bağlanacak**; karar verilmeden form doldurulamaz |
| **Silme URL'si** | **Zorunlu olur** — Play, hesap açan uygulamalarda uygulama içi *ve* web üzerinden silme yolu istiyor (issue #106) |
| İki kullanım kipi | Girişsiz kullanıcıda veri cihazda kalıyor; form bunu ayırt edebiliyorsa ayrılmalı |

## Play Console'a girme adımları

> Kaynak: [Play Console yardımı — Provide information for Google Play's Data
> safety section](https://support.google.com/googleplay/android-developer/answer/10787469).
> Console'un bölüm adları zaman zaman değişiyor; **cevaplar** yukarıdaki
> tablolardan, **yol** oradan okunur.

### Önce: bugün form bitirilemez

İki iş açık ve ikisi de doğrudan formun içine giriyor. Adımlara geçmeden
durumlarını kontrol edin (`gh issue view 9`, `gh issue view 106`):

| Tıkanma | Etkisi |
|---|---|
| **#9** — gizlilik politikasının herkese açık URL'si | Politika URL'si, *"veri toplamıyorum"* diyen uygulamalar için bile **formu tamamlamanın ön koşulu**. Depoda politika iki dilde markdown olarak var, yayımlanmış URL yok. |
| **#106** — web üzerinden veri silme | Yukarıdaki güvenlik tablosunda "ZORUNLU — henüz yok" diye işaretli. Formun kendi silme sorusu uygulama içi yolla cevaplanabiliyor; Play'in **hesap silme** gereksinimi ise ayrıca web ayağı istiyor ve ADR-0021 Karar 7 production'ı ona bağlıyor. |

Yani: #9 kapanmadan form **gönderilemez**, #106 kapanmadan **production'a
çıkılmaz**. İkisi de bu belgeyi değil, formun dışındaki işi bekletiyor.

### 1. Navigasyon

Play Console → uygulamayı seç → sol menü **App content** → "Data safety" →
**Start**.

### 2. Overview

Bilgilendirme ekranı; cevaplanacak bir şey yok.

### 3. Data collection and security

| Console sorusu | Cevap | Nereden |
|---|---|---|
| Uygulama gerekli veri türlerinden herhangi birini topluyor veya paylaşıyor mu? | **Hayır** | § Özet cevap |
| Toplanan veri aktarımda şifreleniyor mu? | **Evet** | § Güvenlik uygulamaları bölümü |
| Kullanıcı verisinin silinmesini talep edebiliyor mu? | **Evet** (uygulama içi) | § Güvenlik uygulamaları bölümü |

### 4. Data types

Önceki adımda "Hayır" dendiği için Console bu adımı atlar. Atlamazsa
§ Veri türü tablosundaki **her satır "Hayır"** işaretlenir.

Formu doldururken en kolay yanlış yapılan üç satır bunlar ve üçünün de doğru
cevabı **Hayır**. Gerekçeleri § Ayrı açıklama gereken dört kalem'de:

| Satır | Neden "Hayır" |
|---|---|
| **E-posta** | Giriş yapılırsa cihazda saklanıyor ama **cihazdan çıkmıyor**. Play'in "toplama" tanımı sunucuya gönderilip saklanmak. |
| **Fotoğraflar** | Sunucuya gidiyor ama diske hiç yazılmadan bellekten düşüyor — Play'in geçici işleme istisnası. |
| **Çökme günlükleri** | Uygulamada SDK yok (ADR-0020). Android vitals Play'in kendi altyapısı, uygulamanın veri toplaması değil. |

### 5. Data usage and handling

Toplama beyan edilmediği için içerik çıkmaz.

### 6. Store listing preview

Kullanıcıya görünecek metni **okuyun**. Beklenen cümle: uygulamanın veri
toplamadığı ve paylaşmadığı. Bu adımda § Kontrol listesindeki çapraz okuma
yapılır: form ↔ gizlilik politikası ↔ uygulamanın gerçek davranışı ↔
[store-listing.md](store-listing.md).

### 7. Submit

Gönderdikten sonra § Hesap, senkron ve abonelik geldiğinde ne değişir
bölümünü okuyun: bu beyan **bugünün** cevabıdır ve #103/#104/#105 yayına
girdiğinde geçersizleşir.

> [!NOTE]
> Buraya bilinçli olarak **satır sayısı yazılmadı** ("şu tabloda 10 satır var"
> gibi). Elle tutulan sayılar bu depoda iki kez eskidi — en son 6 Eylül
> 2026'da cihaz testi sayısı iki tur geride kalmıştı (bkz. `TEST_LOG.md`).
> Sayı yerine tabloya bakılır.

## Kontrol listesi (ürün sahibi)

Adımların kendisi § Play Console'a girme adımları'nda; bu liste **bitti mi**
sorusunun cevabı.

Önce iki tıkanma:

- [ ] **#9 kapandı** — gizlilik politikasının herkese açık URL'si var
      (bu olmadan form gönderilemez)
- [ ] **#106 kapandı** — web üzerinden veri silme yolu var
      (bu olmadan production'a çıkılmaz; ADR-0021 Karar 7)

Sonra form:

- [ ] Form yukarıdaki tablolara göre dolduruldu
- [ ] Gizlilik politikası URL'si girildi (#9)
- [ ] Form ↔ gizlilik politikası ↔ uygulamanın gerçek davranışı çapraz okundu
- [ ] Uygulama içi feragat metinleri ile mağaza metni tutarlı
      ([store-listing.md](store-listing.md))
- [ ] #103/#104/#105 yayına girdiğinde form **yeniden** dolduruldu
