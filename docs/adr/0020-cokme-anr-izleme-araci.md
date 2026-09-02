# ADR-0020 — Çökme/ANR İzleme SDK'sız Yapılır: Play Console Vitals, Rıza Gerekmemesi ve Yeniden Değerlendirme Koşulu

- Durum: Kabul edildi
- Tarih: 2 Eylül 2026
- Kapsam: Issue #12, ROADMAP §13 7.6 · §17 · §19.8
- İlişkili: [ADR-0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md)
  (kişisel veri toplanmaması) ·
  [ADR-0019](0019-gorsel-tanima-stratejisi.md) Karar 6 (görselin dışarı
  çıkmaması) · [docs/backend-monitoring.md](../backend-monitoring.md)
  (sunucu tarafı gözlemlenebilirlik) ·
  [docs/gizlilik-politikasi.md](../gizlilik-politikasi.md) § 3, § 6

## Bağlam

Aşamalı rollout (issue #17) crash-free users ve ANR oranı izlenmeden
yönetilemez: "yayına devam edelim mi" sorusunun cevabı bir sayıya bağlıdır.
Bugün böyle bir sayı yok.

Araç seçimi sıradan bir kütüphane tercihi değil. Uygulamanın bugünkü gizlilik
duruşu ölçülebilir bir taahhüt hâline gelmiş durumda ve üç yerde yazılı:

| Yer | Ne diyor |
|---|---|
| `docs/gizlilik-politikasi.md` § 6 | "Reklam yok, analitik yok, çökme izleme SDK'sı yok" |
| `PrivacyPolicyClaimsTest` | `app/build.gradle.kts` içinde crashlytics/sentry/bugsnag/… adı geçerse test kırmızıya döner |
| Play Veri Güvenliği formu (#8) | Bugünkü hâliyle "veri toplanmıyor" beyanı |

Yani bir çökme SDK'sı eklemek üç belgeyi birden değiştirir ve uygulamanın
konumlandırmasını ("Gizlilik varsayılandır") gevşetir. Karar bu maliyetle
birlikte alınmalı.

## Karar 1 — Yayın için çökme/ANR izleme **Play Console vitals** ile yapılır; uygulamaya SDK eklenmez

Android vitals, uygulama Play üzerinden dağıtıldığı sürece **hiçbir kod
gerektirmeden** çalışır: veriyi işletim sistemi toplar, Play Console'da
crash rate, ANR rate, crash-free users, ANR-free users ve yığın izleri olarak
sunar.

### Gerekçe

**Rıza sorusu ortadan kalkar.** Vitals verisini uygulama değil işletim sistemi
toplar ve Google'a **cihaz sahibinin Play ayarlarındaki tercihi** üzerinden
gider. Uygulamanın kendi topladığı bir veri olmadığı için Veri Güvenliği
formunda beyan edilecek yeni bir veri türü doğmaz ve onboarding'e bir rıza
adımı eklemek gerekmez. Bir rıza adımı eklemek kulağa "daha etik" gelir ama
pratikte kullanıcıya, uygulamanın toplamadığı bir veri için soru sormak olurdu.

**Kişisel veri sızma yüzeyi sıfırdır.** Issue #12'nin *"kişisel veri, görsel,
ham prompt ve tarif içeriği asla rapora girmez"* kuralı, SDK varken bir
**disiplin** meselesidir: özel anahtar/değer alanları, breadcrumb'lar,
`setCustomKey` çağrıları ve otomatik yakalanan log satırları her biri ayrı bir
kaçak yoludur ve her yeni ekranda yeniden gözden geçirilmesi gerekir. SDK
yokken aynı kural **yapısal** olarak sağlanır: rapora girecek bir kanal yoktur.
Bu, tek bir testle korunabilen bir garantidir (bkz. Karar 4).

**Kapsam yeterli.** İzlenmesi kararlaştırılan sinyaller — crash rate, ANR rate,
etkilenen kullanıcı oranı, sürüm ve cihaz kırılımı, yığın izi — vitals'ın
sunduğu kümenin içinde. Eksik olan şeyler (gerçek zamanlı uyarı, özel olay
kırılımı, kullanıcı oturumu yeniden oynatma) bu ürünün bugünkü aşamasında
karar değiştirecek bilgiler değil.

**Maliyet ve boyut sıfır.** Crashlytics, Firebase SDK'sını ve dolaylı olarak
Google Play Services bağımlılıklarını getirir; APK boyutu ve ilk açılış
maliyeti issue #13'ün ölçmeye çalıştığı sayıları doğrudan etkiler.

### Reddedilen seçenekler

- **Firebase Crashlytics.** En yaygın seçenek ve teknik olarak iyi. Ama bir
  Firebase projesi, `google-services.json` (depoya girmeyen ama derlemeye giren
  bir yapılandırma), Google Analytics'e dolaylı bağ ve Veri Güvenliği formunda
  yeni bir "Uygulama etkinliği / Çökme günlükleri" beyanı demek. Verinin
  Google'a gitmesi zaten vitals'ta da oluyor — yani gizlilik açısından kazanılan
  şey yok, kaybedilen şey "SDK yok" cümlesi. Ayrıca ADR-0006 Karar 5'in
  sunucuda koyduğu "hosting'e özgü SDK yok" ilkesinin istemci karşılığı burada
  gevşerdi.
- **Sentry.** Kendi kendine barındırılabilir olması gerçek bir avantaj:
  veri Google'a değil bize gider. Ama o zaman **biz veri sorumlusu oluruz** —
  saklama süresi, silme talebi (#106), erişim yetkisi ve barındırma bölgesi
  (#9 § 9) bizim yükümüz olur. Bugün sunucuda hiç kalıcı kullanıcı verisi yok
  (ADR-0008); ilk kalıcı kişisel veriyi bir çökme aracının getirmesi, ürünün
  gizlilik duruşuna ödenecek en pahalı fiyat olurdu. Barındırılan Sentry ise
  Crashlytics'in dezavantajlarını üçüncü bir tarafla tekrar eder.
- **Kendi çökme uç noktamız** (`ApplicationExitInfo` + BFF'e gönderim).
  Android 11+ `getHistoricalProcessExitReasons()` ile son çıkış nedenini
  (çökme, ANR, düşük bellek) verir ve bu, SDK'sız bir "kendi vitals'ımız"
  kurmak için yeterli görünür. Reddedildi: yığın izi olmadan sayı tek başına
  yol göstermez, yığın izi göndermek ise az önce reddedilen kişisel veri
  yüzeyini geri getirir — üstelik bu kez saklama ve silme yükümlülüğüyle.
  Vitals aynı veriyi zaten daha iyi topluyor.

## Karar 2 — Eşikler Play'in "kötü davranış" sınırlarının **yarısı** olarak hedeflenir; go/no-go bu sayıya bağlanır

| Sinyal | Play'in kötü davranış eşiği | Bu ürünün hedefi |
|---|---:|---:|
| Kullanıcı algılı çökme oranı | %1,09 | **< %0,5** |
| Kullanıcı algılı ANR oranı | %0,47 | **< %0,25** |

### Gerekçe

Play'in eşiği bir **ceza sınırıdır**: aşıldığında mağaza görünürlüğü düşer.
Hedefi oraya koymak, "cezalandırılmadığımız sürece iyiyiz" demektir. Yarısı,
ceza sınırına çarpmadan önce bir sürüm boyunca fark etmeye yer bırakır.

Sayılar **mutlak eşik değil, kapı**: rollout'un her adımında karşılanmıyorsa
sonraki adım açılmaz (issue #17). Kapalı testte gerçek hacim oluştuğunda
gözden geçirilir — 50 kullanıcılı bir testte tek bir çökme oranı %2 yapar ve
bu sayı hiçbir şey söylemez. Bu yüzden eşik **en az 1.000 oturum**lu bir
pencerede değerlendirilir; altındaki pencerede karar "veri yetersiz"dir,
"geçti" değil.

## Karar 3 — Backend gözlemlenebilirliği ayrı kalır ve `docs/backend-monitoring.md` tek kaynaktır

İstemci sinyalleri (çökme, ANR, başlangıç süresi) Play Console'dan; sunucu
sinyalleri (uptime, p95 gecikme, 5xx/429 oranı, LLM hata oranı, token maliyeti)
Cloud Logging tabanlı metriklerden okunur. İkisi birleştirilmez.

### Gerekçe

Birleştirilmiş bir pano tek bir yerde toplanan veri demektir ve o veriyi
toplayan kanal, kaçınılmaz olarak istemciden sunucuya bir kimlik taşır. Ayrı
tutmak, `requestId` dışında istemci ile sunucu arasında hiçbir bağ kurulmaması
ilkesini (ADR-0008) korur. İki panoya bakmak, bir kimliği taşımaktan ucuzdur.

Rollout kararında ikisi **el ile** yan yana konur; ölçütler
[docs/rollout-izleme.md](../rollout-izleme.md)'de.

## Karar 4 — "SDK yok" bir niyet değil, bir kapıdır ve kapı tüm derleme dosyalarını tarar

`PrivacyPolicyClaimsTest` yalnız `app/build.gradle.kts` dosyasına bakıyordu.
Bir izleme kütüphanesi `gradle/libs.versions.toml`'a ya da başka bir modülün
derleme dosyasına eklendiğinde kapı **sessiz kalırdı**. Tarama tüm Gradle
derleme dosyalarını ve sürüm kataloğunu kapsayacak biçimde genişletildi.

### Gerekçe

Bu ADR'nin bütün gerekçesi "SDK yok" cümlesinin doğru kalmasına dayanıyor.
Cümleyi koruyan kapının kendi kör noktası varsa, karar bir sonraki bağımlılık
eklemesinde sessizce geçersizleşir. Kapının ısırdığı ölçüldü: sürüm kataloğuna
geçici olarak bir Crashlytics satırı eklendiğinde test kırmızıya döndü
(TEST_LOG, 2 Eylül 2026).

## Karar 5 — Karar üç koşuldan biri gerçekleşirse yeniden açılır

1. **Vitals yığın izleri yetmiyorsa.** Bir çökme vitals'ta görülüp
   çoğaltılamıyorsa ve kırılım (cihaz, sürüm, Android sürümü) sebebi
   göstermiyorsa, teşhis için daha zengin bir araç gerekir.
2. **Play dışı dağıtım geldiğinde.** Vitals yalnız Play üzerinden dağıtılan
   yüklemeleri kapsar. Başka bir kanal (ör. doğrudan APK) açılırsa o kanal
   tamamen kör olur.
3. **Hesap ve senkron yayına girdiğinde** (#103, #104). O noktada sunucuda
   kalıcı kullanıcı verisi zaten olacak; "ilk kalıcı kişisel veriyi çökme
   aracı getirmesin" gerekçesi ağırlığını kaybeder ve denge yeniden ölçülür.

Yeniden açıldığında bu ADR değiştirilmez; yerine geçen yeni bir ADR yazılır ve
bu belge `Yerini aldı` durumuna geçer.

## Sonuçlar

**Kazanılan**

- Gizlilik politikasının § 6'sı, Veri Güvenliği formunun "veri toplanmıyor"
  beyanı ve onboarding'in rıza adımsızlığı olduğu gibi kalır.
- Rollout kapısı için sayı **bugün** vardır; bir entegrasyon işi beklemez.
- APK boyutuna ve açılış süresine (issue #13) sıfır etki.

**Kabul edilen sınırlar**

- **Gerçek zamanlı uyarı yok.** Vitals verisi saatlik toplanır; bir çökme
  dalgası anında bildirim olarak gelmez. Rollout adımları bu yüzden en az
  24 saat aralıklı planlanır (issue #17).
- **Play dışı yükleme kör.** Bugün başka kanal yok; olduğunda Karar 5 devreye
  girer.
- **Özel olay kırılımı yok.** "Şu ekranda şu akışta çöküyor" bilgisi yalnız
  yığın izinden çıkarılır; breadcrumb yoktur.
- **Debug/test derlemeleri kapsam dışı.** Vitals yalnız Play'den dağıtılan
  sürümleri görür; yerel çökmeler logcat'ten okunur.

**Doğrulanması ürün sahibine kalan tek madde:** issue #12'nin *"test sürümünde
bilinçli crash raporunun uçtan uca düştüğü doğrulanır"* ölçütü. Play Console
vitals'ta bir kaydın görünmesi için uygulamanın **internal testing** kanalından
yüklenmiş olması ve çökmenin gerçek bir cihazda oluşması gerekir; ikisi de bu
depodan tetiklenemez. Adımlar [docs/rollout-izleme.md](../rollout-izleme.md)
§ "Vitals doğrulama koşusu"nda.
