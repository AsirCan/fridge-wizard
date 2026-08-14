# Güvenlik Politikası

> Issue #20 · Kuruluş: 14 Ağustos 2026
> Olay anında izlenecek operasyonel adımlar: [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md)

Bu belge **bir açığı bulan kişi** için yazıldı: nereye bildireceğini, ne zaman
yanıt alacağını ve neyin kapsam içinde olduğunu söyler.

## Açığı nasıl bildirirsiniz

Güvenlik açıklarını **herkese açık issue, PR, tartışma veya sosyal medya
üzerinden bildirmeyin.** Herkese açık bir kayıt, düzeltme yayımlanmadan önce
açığı istismar edilebilir hâle getirir.

**Tek kanal — GitHub Private Vulnerability Reporting:**

👉 https://github.com/AsirCan/fridge-wizard/security/advisories/new

Rapor yalnız depo sahiplerine görünür. Kanal
[`.github/ISSUE_TEMPLATE/config.yml`](.github/ISSUE_TEMPLATE/config.yml)
üzerinden issue açma ekranında da gösterilir.

> [!IMPORTANT]
> **Bugünkü durum (14 Ağustos 2026): depo `private`.** GitHub'ın Private
> Vulnerability Reporting özelliği **yalnız herkese açık depolarda**
> kullanılabilir — özel depoda ayar API'si 404 döner, dolayısıyla anahtar
> henüz açılamıyor. Şu an bağlantıyı yalnız depo erişimi olanlar
> kullanabilir; dışarıdan rapor gelmesi zaten mümkün değil, çünkü bu belge de
> dışarıya görünmüyor.
>
> Bu politika **depo herkese açıldığı gün yürürlüğe girmek üzere** hazırdır;
> aşağıdaki [açılış kontrol listesine](#depo-herkese-açıldığında--açılış-kontrol-listesi)
> bakın. Beta yayını depo herkese açılmadan başlarsa, geçici kanal Play
> Console destek adresidir (issue #8, #17).

> [!NOTE]
> Bilinçli olarak **hiçbir e-posta adresi yayımlanmıyor.** Kişisel adres
> yayımlamak spam ve kişisel veri maliyeti getirir; ürün alan adı henüz
> kurulmadığı için kurumsal bir adres de yok. Bu karar **açıktır**: alan adı
> alındığında (issue #9 — gizlilik politikası URL'si ile birlikte)
> `guvenlik@<alan-adi>` ikinci kanal olarak bu bölüme eklenecektir.

### Raporda ne olsun

Aşağıdakiler ne kadar tamsa triage o kadar hızlı olur:

- Etkilenen bileşen: Android uygulaması, BFF backend, CI/build yapılandırması.
- Sürüm veya commit SHA'sı; uygulama için `versionName` + `versionCode`.
- Yeniden üretme adımları — mümkünse en küçük hâliyle.
- Gözlenen ve beklenen davranış; etkinin ne olduğu (veri sızıntısı, yetki
  yükseltme, kimlik doğrulama atlatma, hizmet kesintisi…).
- Varsa PoC, log, ekran görüntüsü. **Gerçek kişisel veri göndermeyin**;
  gerekiyorsa maskeleyin.

## Depo herkese açıldığında — açılış kontrol listesi

Bu politikanın fiilen işler hâle gelmesi için gereken, tek seferlik adımlar:

- [ ] Depo **public** yapıldıktan sonra PVR anahtarını aç — Settings →
      Security → *Private vulnerability reporting* → **Enable**, ya da:

  ```bash
  gh api -X PUT repos/AsirCan/fridge-wizard/private-vulnerability-reporting
  ```

- [ ] `https://github.com/AsirCan/fridge-wizard/security/advisories/new`
      bağlantısının, **oturum açmış ama depoya erişimi olmayan** bir hesapta
      açıldığını doğrula. Anahtar açık değilse bu sayfa 404 verir ve bildirim
      kanalı sessizce yok olur — bu yüzden varsayılmaz, denenir.
- [ ] Issue açma ekranında "Güvenlik açığı bildirimi" bağlantısının
      göründüğünü doğrula.
- [ ] Ürün alan adı alındıysa `guvenlik@<alan-adi>` adresini ikinci kanal
      olarak yukarıdaki nota işle.
- [ ] Maddeler bitince "bugünkü durum" uyarısını bu belgeden kaldır ve
      `README.md` → Güvenlik ve gizlilik kontrol listesindeki satırı güncelle.

## Ne zaman yanıt alırsınız

Proje tek geliştiricili ve henüz yayın öncesi aşamada. Taahhütler buna göre
gerçekçi tutuldu; hedeflenen değil, tutulabilecek süreler yazıldı:

| Aşama | Süre |
|---|---|
| İlk yanıt (raporun alındığının teyidi) | **72 saat** içinde |
| Triage: doğrulama, önem derecesi ve kapsam kararı | **7 gün** içinde |
| Durum güncellemesi | En az **14 günde bir**, kapanana kadar |

Düzeltme hedefleri önem derecesine bağlıdır:

| Önem | Örnek | Düzeltme hedefi |
|---|---|---|
| **Kritik** | Kimlik doğrulama atlatma, uzaktan kod çalıştırma, başka kullanıcının verisine erişim, üretim sırlarının sızması | **7 gün** içinde düzeltme; yayındaysa `hotfix/vX.Y.Z` |
| **Yüksek** | Kullanıcı verisinin yetkisiz okunması, TLS/pinleme atlatma, yetki yükseltme | **30 gün** |
| **Orta** | Sınırlı bilgi sızıntısı, kimliği doğrulanmış kullanıcının kendine zarar verebileceği kusurlar | **90 gün** |
| **Düşük** | Sertleştirme eksikleri, savunma derinliği önerileri | Backlog'a issue olarak alınır |

Süre tutulamayacaksa **süre dolmadan** haber verilir ve yeni bir tarih
verilir; sessiz kalma yoktur.

## Sorumlu ifşa

- Düzeltme yayımlanana kadar ayrıntıları paylaşmamanızı rica ediyoruz.
- Varsayılan ifşa penceresi **90 gündür**. Düzeltme daha erken yayımlanırsa
  ifşa da erken olur. 90 gün sonunda düzeltme hâlâ yoksa, ifşa etme hakkınız
  saklıdır — bunu bir tehdit olarak değil, sürecin normal işleyişi olarak
  görüyoruz.
- Düzeltme yayımlandığında bulgu bir **GitHub Security Advisory** olarak
  yayımlanır; isterseniz adınızla anılırsınız, istemezseniz anılmazsınız.
- **Ödül programı yoktur.** Para ödülü veya swag beklemeyin; teşekkür,
  advisory'de anılma ve şeffaf bir süreç sunabiliyoruz.

### Güvenli liman

İyi niyetle, bu politikaya uyarak yapılan araştırmayı **saldırı olarak
değerlendirmiyoruz** ve yasal işlem başlatmayız. Bunun için:

- Yalnız kendi hesabınıza/cihazınıza ait veriyle çalışın; başkasının verisine
  erişmeyin, indirmeyin, değiştirmeyin veya silmeyin.
- Hizmeti bozmayın: yük/DoS testi, spam, kaba kuvvet veya otomatik tarama
  yapmayın.
- Eriştiğiniz veriyi saklamayın ve üçüncü kişilerle paylaşmayın.
- Sosyal mühendislik, fiziksel saldırı ve üçüncü taraf hesaplarını hedef alan
  denemeler kapsam dışıdır ve korunmaz.

## Kapsam

### Kapsam içi

| Bileşen | Notlar |
|---|---|
| Android uygulaması (`com.fridgewizard.app`) | Yayımlanmış release derlemeleri ve bu depodaki kaynak |
| BFF backend servisi | Bu depodaki Ktor servisi ve dağıtım yapılandırması |
| Depo yapılandırması | CI workflow'ları, build script'leri, sır yönetimi, imzalama akışı |
| Bağımlılıklar | Bu projede **sömürülebilir** biçimde tezahür eden zafiyetler |

### Kapsam dışı

- Üçüncü taraf servislerin kendi altyapısı (Google Cloud, Play Store, model
  sağlayıcıları) — doğrudan sağlayıcıya bildirin.
- QA mock backend ve `dev-mock-key` — yalnız yerel, deterministik fikstür;
  üretimde çalışmaz ve gerçek sır içermez.
- Root'lu/jailbreak'li cihazda ya da fiziksel erişim + kilit açık cihazda
  ortaya çıkan bulgular. Uygulama, cihazı ele geçirmiş bir saldırgana karşı
  koruma iddia etmez.
- Kullanıcının kendi cihazındaki kendi verisine erişimi (yerel veritabanı
  içeriği). Tasarım gereği yereldir; bkz. README — Güvenlik ve gizlilik.
- Otomatik tarayıcı çıktısı olarak gönderilen, etkisi gösterilmemiş raporlar.
- İstismar senaryosu olmayan "eksik güvenlik başlığı / en iyi uygulama"
  bildirimleri — bunlar **teknik borç issue'su** olarak açılabilir.
- AI tarafından üretilen tarif içeriğinin doğruluğu veya alerjen güvenliği.
  Bu bir güvenlik açığı değil, ürün sınırıdır (README — Güvenlik ve gizlilik).

## Desteklenen sürümler

Uygulama henüz **yayın öncesi** (`1.0.0`, `versionCode 1`, Play kaydı issue #8).
Bu aşamada yalnız aşağıdakiler desteklenir:

| Dal / sürüm | Destek |
|---|---|
| `main` (yayın adayı) | ✅ Düzeltmeler buraya girer |
| `develop` (entegrasyon) | ✅ Düzeltmeler buraya girer |
| Feature/fix dalları | ❌ Yayımlanmış artefakt değil |

Play Store yayını başladığında bu tablo **yalnız en güncel yayımlanmış
sürüm** desteklenecek biçimde güncellenir: Android'de geriye dönük yama
dağıtmanın yolu yoktur, düzeltme her zaman ileri bir sürümle gelir.

## Düzeltme süreci

Kritik bir bulgu geldiğinde izlenen adımlar ayrı bir belgededir:
[`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md).
Özeti:

1. Doğrula ve önem derecesini belirle (yukarıdaki tablo).
2. **Özel** bir GitHub Security Advisory aç; düzeltme özel çatalda geliştirilir
   — kamuya açık bir dalda geliştirilen yama, yayımlanmadan önce açığı ifşa eder.
3. Yayındaki bir sürümü etkiliyorsa `hotfix/vX.Y.Z` (CONTRIBUTING.md branch
   modeli); değilse normal `fix/*` akışı.
4. Regresyon testi yaz — düzeltmeyi kilitleyen test olmadan kapatma.
5. Yayımla, advisory'yi aç, `TEST_LOG.md`'ye kaydet.

## İlgili belgeler

| Konu | Kaynak |
|---|---|
| Olay müdahale ve hotfix adımları | [`docs/guvenlik-mudahale-runbook.md`](docs/guvenlik-mudahale-runbook.md) |
| Ağ güvenliği ve sertifika pinning kararları | `docs/adr/0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md` (issue #37 / PR #98 ile geliyor) |
| Pin rotasyonu ve pin kilitlenmesi | `docs/pin-rotasyon-runbook.md` (issue #37 / PR #98 ile geliyor) |
| Sır taraması ve bağımlılık politikası | [`docs/ci-cd.md`](docs/ci-cd.md) |
| Backend sırları ve dağıtım | [`docs/backend-secrets.md`](docs/backend-secrets.md) |
| Release imzalama | [`docs/release-signing.md`](docs/release-signing.md) |
| Ürünün güvenlik ve gizlilik ilkeleri | [README — Güvenlik ve gizlilik](README.md#güvenlik-ve-gizlilik) |
