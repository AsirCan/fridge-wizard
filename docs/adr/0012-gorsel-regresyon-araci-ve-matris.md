# ADR-0012 — Görsel Regresyon Aracı, Matris ve Durumsuz Ekran Ayrımı

- Durum: Kabul edildi
- Tarih: 9 Ağustos 2026
- Kapsam: Issue #14, ROADMAP §11a D4
- Bağlam: D1–D3 ile tasarım dili ve hareket katmanı tamamlandı, ama görsel bir
  güvence yoktu. Tasarım TR/EN × açık/koyu × normal/%200 yazı ölçeğinde
  yaşıyor; bu kombinasyonlar elle bakılamayacak kadar çok ve bir yerde bozulan
  yerleşim aylarca fark edilmeden kalabilir. Faz 5b'nin çıkış kapısı ayrıca
  proje sahibinin **ekran görüntüleri üzerinden** onay vermesini şart koşuyor.

## Karar 1 — Araç olarak Roborazzi seçildi

Ekran görüntüsü testleri Roborazzi + Robolectric ile **JVM'de** koşar; emülatör
veya fiziksel cihaz gerektirmez.

- Gerekçe: Görsel kapının değeri, merge'i **bloklayabilmesinden** gelir. Cihaz
  testleri bu depoda nightly'dir ve bilinçli olarak required check değildir
  (uzun ve ortama duyarlı). JVM'de koşan bir kapı `build-test-lint` içine
  girebiliyor; 112 görüntülük tam matris **~19 saniye** sürüyor.
- Reddedilen seçenek — **AGP'nin resmî `com.android.compose.screenshot`
  eklentisi**: hâlâ `0.0.1-alpha16`. Bir merge kapısını alpha bir araca
  bağlamak, aracın kırılmasının tüm PR'ları durdurması demek. Ayrıca yalnız
  `@Preview` işaretli bileşenleri çizebiliyor; bizim ihtiyacımız olan
  "aynı ekranı sekiz farklı yapılandırmada çiz" döngüsünü kurmuyor.
- Reddedilen seçenek — **Paparazzi**: `2.0.0-alpha05`. Aynı olgunluk itirazı.
  Ek olarak layoutlib'i AGP sürümüne bağlı geldiği için toolchain
  yükseltmelerinde Paparazzi'nin yetişmesini beklemek gerekiyor; bu depo AGP'yi
  yeni çıktığı gibi kullanıyor (şu an 9.3.1).
- Sonuç: Roborazzi 1.71.0 ve Robolectric 4.16.1 sürüm kataloğunda sabitlendi.
  Robolectric'in çizdiği Android sürümü `@Config(sdk = [34])` ile ayrıca
  sabitlenir — `compileSdk` yükseldiğinde 112 altın görüntünün kendiliğinden
  değişmemesi için. SDK yükseltmesi ayrı ve görünür bir karar olmalıdır.

## Karar 2 — Ekranlar durumsuz `Content` bileşenine ayrıldı

Her ekran iki parçadır: `XxxScreen(...)` ViewModel'i alır, etkileri bağlar ve
durumu toplar; `XxxContent(state, onAction, ...)` yalnız çizer.

- Gerekçe: Ekran görüntüsü testinin bir durumu (hata, boş liste, %200 font)
  doğrudan kurabilmesi gerekiyor. Alternatif, Hilt'i Robolectric içinde ayağa
  kaldırıp sahte repository'lerle gerçek ViewModel'i beslemekti: yavaş, kırılgan
  ve "hata durumunu çiz" gibi basit bir isteği çok katmanlı bir kuruluma
  çeviriyor.
- Yan fayda: Ayrım, ekranları önizlemeye ve ileride durum tabanlı Compose
  testlerine de açıyor. `RecognitionContent` fotoğraf seçiciyi de dışarı verir
  (`onPickPhoto`), çünkü `rememberLauncherForActivityResult` bir Activity
  sonuç kaydına bağlanır ve testte böyle bir sahip yoktur.
- Sonuç: Yeni ekranlar bu ayrımla yazılır; `Content` bileşeni `internal`dır.

## Karar 3 — Matris tam çarpım (2 × 2 × 2), kırpılmış bir alt küme değil

Her ekran/durum sekiz kombinasyonda çizilir: TR/EN × açık/koyu × %100/%200.

- Gerekçe: Ölçüldü — tam matris 112 görüntü, ~19 saniye ve 5.2 MB. Maliyet
  kapının değerini aşmıyor, dolayısıyla ikili kapsama (pairwise, 4 koşu) gibi
  bir kısaltmaya gerek yok. Kısaltma, tasarım incelemesinde "gerçekte en sık
  görülen hâl" olan TR-açık-normal gibi kombinasyonların altını da eksiltirdi.
- Sonuç: Matris büyüdüğünde (yeni dil, yeni tema) bu karar yeniden ölçülerek
  gözden geçirilir.

## Karar 4 — Çizim yüzeyi gerçek bir telefondur (411×891dp, xhdpi)

> Bu karar bir kez değiştirildi. İlk hâli 411×**1400**dp mdpi idi; gerekçesi ve
> neden terk edildiği aşağıda, çünkü hatanın kendisi öğretici.

- **İlk karar ve gerekçesi:** Yüzey bilerek gerçek telefondan uzun tutulmuştu.
  Gerçek yükseklik verilirse altın görüntüler ekranların yalnız üst kısmını
  kapsar, katlamanın altında bozulan bir yerleşim kapıdan sessizce geçerdi.
  Regresyon kapısı açısından doğru bir tercihti.
- **Neden terk edildi:** Bu görüntüler **iki işe** birden yarıyor ve ikincisi
  gözden kaçmıştı. Faz 5b'nin çıkış kapısı proje sahibinin tasarımı *ekran
  görüntüleri üzerinden* onaylamasını şart koşuyor. 1:3,4 en-boy oranındaki,
  altı boş, mdpi'de kaba görünen görüntüler telefonda ne görüleceğini
  anlatmıyordu; proje sahibinin ilk tepkisi "bunlar neden telefondaki gibi
  değil" oldu. Onay için bakılamayan bir görüntü kümesi, kapı ne kadar kapsamlı
  olursa olsun işe yaramaz.
- **Şimdiki karar:** Pixel 5 sınıfı gerçek bir telefon — 411×891dp, xhdpi.
  Oran ve netlik telefondakiyle eşleşiyor.
- **Kabul edilen bedel:** Katlamanın altında kalan içerik (uzun tarif ekranının
  alt yarısı gibi) kapının görüş alanı dışında. Tasarım kararlarının ezici
  çoğunluğu katlamanın üstünde yaşıyor; kaydırmalı içeriğin tamamını kapsamak
  ayrı bir iş (issue #28).
- **Boyut:** 112 görüntü 5,2 MB yerine 9,0 MB. Görüntülerin bakılabilir olması
  buna değer.
- **Ders:** Bir artefakt hem makineye hem insana hizmet ediyorsa, yalnız
  makineye göre optimize etmek insanın işini sessizce bozar.

## Karar 5 — Ekran görüntüleri azaltılmış hareket modunda alınır

Yakalama sırasında `LocalReduceMotion` her zaman `true` sağlanır.

- Gerekçe: Hareket katmanı (ADR-0011) girişte soluklaşan boş durumlar ve liste
  kalemleri getirdi. Kare rastgele bir anda yakalansaydı altın görüntüler
  titrek olurdu. Azaltılmış hareket her animasyonu 0 ms'ye indirdiği için
  yakalanan kare **oturmuş son hâldir**.
- Yan fayda: Erişilebilirlik varyantının kendisi de böylece her PR'da çizilip
  doğrulanmış oluyor.

## Karar 6 — Kapı ayrı bir CI adımıdır, `testDebugUnitTest` yeterli sayılmaz

CI'da `:app:verifyRoborazziDebug` ayrı bir adım olarak koşar.

- Gerekçe: **Ölçüldü ve doğrulandı**: Roborazzi bayrakları olmadan
  `captureRoboImage` hiçbir şey yapmaz. Yani ekran görüntüsü testleri düz
  `testDebugUnitTest` koşusunda **yeşil görünür ama hiçbir şeyi doğrulamaz**.
  Bu, deponun daha önce de yaşadığı "yeşil CI doğrulandı demek değildir"
  tuzağının (CLAUDE.md) tam olarak aynısı.
- Sonuç: Kapı kaldırılırsa testler sessizce anlamsızlaşır; bu yüzden adımın
  varlığı `docs/ci-cd.md`'de ve bu ADR'de kayıtlıdır. Fark görselleri
  (`*_compare.png`) hata durumunda artefakt olarak yüklenir — görsel bir hatayı
  log satırından anlamak mümkün değildir.

## Karar 8 — Altın görüntüler yalnız Linux'ta (CI'da) üretilir

Altınlar `workflow_dispatch` ile tetiklenen `Screenshot Record` workflow'unda,
`ubuntu-latest` üzerinde kaydedilir ve dala commit'lenir. Geliştiricinin kendi
makinesinde kaydettiği altınlar kabul edilmez.

- Gerekçe — **ölçüldü**: Windows'ta kaydedilen 112 altının tamamı Ubuntu
  runner'daki kapıda düştü. Fark görselleri (`*_compare.png`) incelendiğinde
  yerleşim, boyut ve renklerin **birebir aynı** olduğu, farkın yalnız metin
  taban çizgilerindeki birkaç yüz pikselde — glif kenar yumuşatmasının
  platforma göre farklı rasterize edilmesinde — olduğu görüldü. Yani gerçek bir
  görsel fark değil, platform gürültüsü.
- Reddedilen seçenek — **karşılaştırma toleransı (`changeThreshold`)
  tanımlamak**: Gürültü ~575.000 pikselin birkaç yüzü, yani binde birin altı.
  Ama bir kelimelik gerçek metin değişikliği de aynı büyüklükte
  (≈450 piksel). Gürültüyü yutacak bir tolerans, yakalanması gereken metin
  değişikliğini de yutardı. Varyansı **tolere etmek** yerine **ortadan
  kaldırmak** doğru olan.
- Bedeli kabul edildi: Windows/macOS'taki geliştirici altınları yerelde
  yenileyemiyor, CI'dan bir tur atması gerekiyor. Karşılığında kapı
  deterministik.
- Yerelde `verifyRoborazziDebug` koşmak yine de faydalıdır ama **yanıltıcıdır**:
  platform farkı yüzünden kırmızı görünebilir. Yerel koşunun anlamı "hiç
  koşmuyor mu" kontrolüdür; gerçek yargı CI'dadır.
- Not: Runner imajı zamanla değişirse altınlar toplu olarak kayabilir. Bu
  bilinen bir bakım maliyeti; yenileme workflow'u tam olarak bunun için var.

## Karar 7 — Unit test JVM'inin varsayılan yereli `en-US`'e sabitlendi

`tasks.withType<Test>` içinde `-Duser.language=en -Duser.country=US`.

- Gerekçe: Robolectric başlangıçta Conscrypt sağlayıcısını kuruyor; Conscrypt
  `os.name`'i yerel ayar vermeden küçültüyor. Türkçe yerelde `"Windows"` →
  `"wındows"` (noktasız ı) olup native kütüphane bulunamıyor ve ekran görüntüsü
  testleri **hiç başlayamıyor**. Bu yalnız Windows + Türkçe birleşiminde
  patlar; Linux'ta `"linux"` içinde büyük I olmadığı için CI bunu hiç
  göstermezdi.
- Yan fayda: Testler bugüne kadar geliştiricinin makine yereliyle koşuyordu
  (Windows'ta `tr-TR`, CI'da `en`). Aynı testin iki yerde farklı yerel ayarla
  koşması sessiz bir tutarsızlıktı; artık ikisi de aynı.
- Sonuç: Türkçeye duyarlı kod yerel ayardan **bağımsız** olmalı ve testi açık
  yerel ayarla yazılmalıdır (`SearchText` bunu `Locale.ROOT` ile yapıyor).
  Sabitleme, yerel ayara bağlı hataları testten gizler — nitekim bu çalışmada
  `lowercase()`'in yerel ayarsız çağrıldığı altı yer bulundu ve ayrı bir iş
  olarak kaydedildi.
