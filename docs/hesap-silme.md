# Buzdolabı Sihirbazı — Hesap ve Veri Silme

**Son güncelleme:** `[TARİH]`
**English version:** [account-deletion.md](account-deletion.md)
**Gizlilik politikası:** [gizlilik-politikasi.md](gizlilik-politikasi.md)

> **Doldurulacak alanlar:** `[VERİ SORUMLUSU]`, `[E-POSTA]`, `[TARİH]`. Bu
> alanlar doldurulmadan sayfa yayımlanmamalıdır.

---

## Uygulama ve geliştirici bilgileri

| | |
|---|---|
| Uygulama | **Buzdolabı Sihirbazı** |
| Geliştirici / Veri sorumlusu | `[VERİ SORUMLUSU]` |
| İletişim | `[E-POSTA]` |

## Özet

Buzdolabı Sihirbazı'nın bu sürümünde (**v1.0**) kullanıcı hesabı oluşturulmaz
(Google ile giriş kapalıdır) ve sunucularımızda kullanıcı hesabı tablosu
bulunmaz. Kaydettiğiniz tarifler, tarif geçmişi, alışveriş listesi, kiler ve
tercihleriniz yalnızca telefonunuzda saklanır.

## Verilerinizi nasıl silebilirsiniz

### 1. Uygulama içinden (anında ve geri alınamaz)

1. **Buzdolabı Sihirbazı** uygulamasını açın.
2. Alt gezinmeden **Ayarlar** sekmesine gidin.
3. Sayfanın altındaki **Verileri yönet** bölümünde **"Tüm verilerimi sil"**
   düğmesine dokunun.
4. Açılan onay penceresinde **"Her şeyi sil"** seçeneğini onaylayın.

Bu işlem cihazınızdaki tüm kullanıcı verilerini (kayıtlı tarifler, tarif
geçmişi, alışveriş listesi, kiler, tercihler, oturum içi malzeme listesi ve
bellekteki erişim belirteci) anında ve geri alınamaz biçimde siler.

### 2. Uygulamayı kaldırarak

Cihazınızın ayarlarından veya ana ekrandan **Buzdolabı Sihirbazı**
uygulamasını kaldırdığınızda cihazdaki tüm uygulama verisi silinir. Android
cihaz yedeklemesi açıksa cihazınızın Google yedekleme ayarlarından uygulama
yedeğini ayrıca yönetebilirsiniz.

### 3. Uygulamayı kaldırdıysanız e-posta ile talep

Uygulamayı zaten kaldırdıysanız ve sunucu tarafında adınıza tutulmuş bir veri
olup olmadığını teyit etmek ya da silme talebinde bulunmak isterseniz
`[E-POSTA]` adresine konu satırında **"Buzdolabı Sihirbazı — Veri Silme
Talebi"** yazarak ulaşabilirsiniz.

- **Ne olur:** Sunucularımızda hesabınıza, e-posta adresinize veya cihazınıza
  bağlı bir kullanıcı kaydı tutulmadığı için sunucu tarafında sizin adınıza
  bulunup silinecek bir hesap veya kullanıcı verisi yoktur.
- **Yanıt süresi:** Talebiniz, sunucuda kişiye bağlı kayıt bulunmadığının
  teyidiyle birlikte **en geç 30 gün içinde** yanıtlanır.
- **İstisna:** Uygulama içinden isteğe bağlı olarak gönderilmiş yapay zekâ
  içerik bildirimleri kullanıcı veya cihaz kimliğiyle ilişkilendirilmeden
  saklandığı için tekil olarak bulunup silinemez; en fazla **90 gün** içinde
  otomatik olarak silinir.

## Ne silinir, ne saklanır ve ne kadar

| Veri | Konum | Silme ve saklama durumu |
|---|---|---|
| Kayıtlı tarifler, tarif geçmişi (en fazla 20 kayıt), alışveriş listesi, kiler | Cihaz (Room veritabanı) | **Anında silinir** — **"Tüm verilerimi sil"** ile veya uygulamayı kaldırınca geri alınamaz biçimde silinir |
| Tercihler (dil, tema, diyet, alerjenler, mutfak, mutfak varsayılanları, tanıtım durumu, reyon ayarları ve öğrenilen reyon sırası) | Cihaz (DataStore) | **Anında silinir** — **"Tüm verilerimi sil"** ile veya uygulamayı kaldırınca silinir |
| Oturum içi malzeme listesi / tarif isteği ve erişim belirteci | Cihaz (yalnızca bellek) | **Anında silinir** — diske yazılmaz; erişim belirteci zaten en fazla **15 dakika** yaşar |
| Fotoğraflar (malzeme tanıma) | Hiçbir yerde saklanmaz | Yalnızca o analiz süresince bellekte işlenir, yanıt döndüğünde bellekten düşer; silinecek kopya oluşmaz |
| Kullanıcı hesabı kaydı | **Yok** | Sunucuda kullanıcı hesabı tablosu bulunmaz; silinecek bir kayıt yoktur |
| İsteğe bağlı yapay zekâ içerik bildirimleri | Sunucu (Redis) | **Tekil olarak silinemez.** Hesap, cihaz kimliği, IP adresi veya buzdolabı listenizle ilişkilendirilmez; yalnızca yapay zekâ güvenliği ve kalite incelemesi için en fazla **90 gün** saklanır ve süre sonunda otomatik silinir |
| Hız sınırı ve kota sayaçları | Sunucu (Redis, HMAC-SHA256 özetli) | **Otomatik silinir (talep gerekmez).** Genel istek hız sınırı (IP ve cihaz/oturum) **60 saniye**, yapay zekâ içerik bildirimi hız sınırı (kurulum ve IP) **1 saat** sonunda kendiliğinden düşer. Yalnızca Google ile giriş ve ilgili sunucu katmanı etkinleştirildiğinde devreye giren uzun pencereli hesap kotası (varsayılan **24 saat**; yapılandırmaya göre daha uzun olabilir) v1.0'da giriş kapalı olduğundan oluşmaz |
| Sunucu erişim kayıtları (loglar) | Sunucu | Uygulamanın kendi log satırlarında (istek kimliği, metot, sorgu dizesiz yol, yanıt kodu, süre; bildirimlerde kimliksiz metaveri) kullanıcıyı tanımlayan alan yoktur; barındırma platformunun (Google Cloud Run / Cloud Logging) kendi istek kayıtları IP adresi ve tarayıcı/cihaz bilgisi (user-agent) içerebilir ve sağlayıcının saklama süresi sonunda otomatik silinir; bu kayıtlar kişiye göre aranıp silinmez |

Uygulamada satın alma veya faturalama kaydı bulunmadığından yasal saklama
yükümlülüğü nedeniyle istisna tutulan bir kullanıcı verisi yoktur.

## Gelecek sürüm hakkında

İsteğe bağlı Google ile giriş ileride (**v1.1**) etkinleştirildiğinde, uygulama
içi hesap silme seçeneği (**"Hesabımı sil"**) Ayarlar altındaki Hesap ekranına
eklenecek ve bu sayfa yayın öncesinde güncellenecektir.

## İletişim

Veri silme ve gizlilikle ilgili tüm talepleriniz için: `[E-POSTA]`.
Ayrıntılı veri işleme açıklaması için [Gizlilik Politikası](gizlilik-politikasi.md)
belgesine bakabilirsiniz.
