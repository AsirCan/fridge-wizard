# ADR-0015 — Adaptif Düzen: Pencere Sınıfı, Gezinme Rayı ve Büyük Ekran Kapısı

- Durum: Kabul edildi
- Tarih: 11 Ağustos 2026
- Kapsam: Issue #26, ROADMAP §11.5.3, §13 7.1
- Bağlam: MVP telefon-portrait öncelikli tasarlandı ve büyük ekran hiç
  ölçülmedi. İki somut baskı var: Play mağaza kaydı tablet ekran görüntüsü
  istiyor (issue #8) ve Play'in büyük ekran kalite beklentileri sıkılaşıyor.
  Kabul ölçütü bilinçli olarak alçakgönüllü: büyük ekranda **güzel** olmak
  değil, **bozulmamak** — hiçbir boyutta içerik kesilmez, etkileşim kaybolmaz.

## Karar 1 — Pencere sınıfı yapılandırmadan türetilir, `Activity`'den değil

`rememberAppWindowSizeClass()` `LocalConfiguration`'ı okuyup Material'ın
`WindowSizeClass.calculateFromSize` fonksiyonuna verir.

- Reddedilen seçenek — **`calculateWindowSizeClass(activity)`**: resmi yol, ama
  bir `Activity` referansı ister. Düzen kararları o an JVM'de çizilen kapıların
  (ADR-0012, ADR-0013 ve aşağıdaki Karar 5) erişemediği bir yere bağlanırdı;
  kapı üretimdeki kararı değil, kendi kurduğu bir taklidi denetlerdi.
- Reddedilen seçenek — **kendi eşiklerimizi yazmak** (600dp/840dp sabitleri):
  bir bağımlılıktan kurtarırdı ama kırılma noktalarını bizim tanımımız yapardı.
  Material değiştirdiğinde sessizce ayrışırdık.
- Sonuç: Eşikler resmi tipin, okuma yolu bizim. Robolectric niteleyicileri ile
  üretim aynı değeri verir.

## Karar 2 — ≥600dp'de alt çubuk yerine gezinme rayı

Genişlik sınıfı Compact değilse `NavigationRail`, değilse `NavigationBar`.
Karar **genişliğe** bakar, yönelime değil.

- Gerekçe: Telefon yatayda da (891dp) raya geçer ve bu istenen sonuçtur — alt
  çubuk yatayda en kıt kaynak olan **dikey** alandan 80dp yiyordu. Play'in büyük
  ekran yönergesi de ≥600dp'de rayı bekliyor.
- Ray içeriği **kaydırılabilir**: dört hedef %200 yazı ölçeğinde 411dp yüksekliğe
  (yatay telefon) sığmıyor. Sığmayanı kırpmak "etkileşim kaybolmaz" ölçütünü
  doğrudan çiğnerdi.
- Test etiketleri (`nav_home_button` …) çubukta ve rayda **aynı**. Mevcut
  instrumented testler (`NavigationTransitionTest`, `NavigationResilienceTest`)
  tabletlerde de değişmeden koşuyor; bu, etiketleri ortak tutmanın kasıtlı
  faydası.

## Karar 3 — Geniş pencerede tek kolon, `ListDetailPaneScaffold` değil

İçerik `AdaptiveContentPane` ile en fazla **840dp** genişliğinde ortalanır.
Kayıtlı tarifler için liste-detay iki panosu **ertelenmiştir**.

- Gerekçe — neden sınır: 1280dp'lik bir tablette kenardan kenara uzayan satır
  teknik olarak "kesilmemiş" olur ama okunmaz; göz satır sonundan satır başına
  dönerken yerini kaybeder. 600dp gibi daha dar bir sınır ise 10" tablette
  içeriği telefon şeridine hapsediyordu.
- Reddedilen seçenek — **liste-detay (iki pano)**: doğru hedef, ama gezinme
  yapısını (rota başına ekran) iki panolu bir modele taşımayı gerektiriyor ve
  süreç ölümü/geri davranışı kararlarını (ADR-0014) yeniden açıyor. Issue #26
  bunu zaten "ürün onayı" olarak işaretlemişti.
- **Yeniden ele alma koşulu**: tablet kurulum payı ölçülebilir hâle geldiğinde
  (issue #12 gözlemlenebilirlik) ya da mağaza tablet ekran görüntüleri tek kolonu
  yetersiz gösterdiğinde. O gün bu ADR güncellenir.
- Bugünkü sonuç Play ölçütünü karşılıyor: ray + ortalanmış tek kolon, kesilme ve
  kayıp etkileşim yok.

## Karar 4 — Her kenar boşluğunun tek bir sahibi var

`AppNavigationScaffold` içindeki `Row`, `WindowInsets.safeDrawing`'in **yatay**
kenarlarını (ve alt çubuk yokken **alt** kenarı da) uygular. Ray yalnız
**dikey** kenarları uygular; ekranlar eskisi gibi kendi üst kenarlarını yönetir.

- Bulgu 1 — **yatay**: Ekranlar bugüne kadar yalnız durum çubuğunu hesaba
  katıyordu (`contentWindowInsets = WindowInsets.statusBars` ya da `0`). Yatay
  yönelimde çentik ve yan duran 3 tuşlu gezinme çubuğu içeriğin üstüne
  biniyordu — kimse yatay yönelimi denetlemediği için görünmemişti.
- Bulgu 2 — **alt**: Alt kenarı bugüne kadar `NavigationBar` yönetiyordu. Çubuk
  yokken (akış ekranları, ve artık ray) kimse yönetmiyor; içeriğin son ögesi
  hareket çubuğunun altında kalıyordu.
- Bulgu 3 — **rayın üstü**: Ray ekranların dışında duruyor, dolayısıyla ekran
  Scaffold'larının durum çubuğu dolgusundan yararlanamaz. Kendi dikey dolgusunu
  uygulamasaydı ilk gezinme hedefi durum çubuğunun altında kalırdı.
- Neden tek sahip: `Modifier.windowInsetsPadding` uyguladığı kenarı **tüketir**,
  yani içerideki `Scaffold`'lar (ör. Tanıtım ekranı `safeDrawing` istiyor) aynı
  kenarı bir daha uygulamaz. İki bileşen aynı kenarı bağımsız uygularsa dolgu
  çiftlenir ve bunu fark etmek ancak gerçek çentikli bir cihazda mümkün olur.
- **Bu karar JVM'de doğrulanamaz**: Robolectric'te kenar boşlukları sıfırdır.
  Cihazda göz kontrolü gerekir ve `TEST_LOG.md`'ye **koşulmadı** olarak,
  nedeniyle kaydedilmiştir.

## Karar 5 — Kapı, ölçemediği kuralı taşımaz

Adaptif kapı (`AdaptiveLayoutTest`) 14 ekranı 7 pencere profilinde çizer.
Kuralların her biri, kasıtlı olarak bozuk bir düzenle **kırmızıya döndürülerek**
doğrulanır (`AdaptiveAuditSelfTest`).

- Gerekçe: Kapı ilk koşusunda 14 ekranın 13'ünde yeşildi. Yeşil bir kapı iki şey
  anlamına gelebilir — düzen sağlam ya da kapı hiçbir şey ölçmüyor. Kendi kendini
  sınayan testler ikinci ihtimali kapatıyor ve bir kural gevşetildiğinde önce
  orası kırılıyor.
- **Elenen kural — dokunma hedefi**: hiçbir kurgu ile kırmızıya döndürülemedi.
  Compose işaretçi girdisi olan her düğümün dokunma sınırını zaten 48dp'ye
  genişletiyor (ADR-0013 Karar 3'ün dayandığı davranış). Erişilebilirlik
  kapısındaki karşılığı yerinde bırakıldı; burada tekrarı yanlış bir güven
  duygusu üretirdi.
- **Düzeltilen kural — kırpılma**: "sınırı aştı mı" diye yazılmıştı ve hiç
  tetiklenmedi, çünkü `boundsInRoot` ebeveynler tarafından **zaten
  kırpılmıştır** — bir düğümün sınırı hiçbir zaman pencereyi aşmış görünmez.
  Gözlenebilir işaret tersi: **ölçülen** boyut ile **görünen** sınır arasındaki
  fark.
- Kalan kurallar: kırpılma, okunabilir genişlik (`AdaptiveContentPane`'in
  bekçisi — pano kaldırılırsa 14 ekranın 12'si kırmızıya döner), kaybolan eylem,
  ve kapının kendi ölçüm zemini (kök gerçekten pencere boyutunda mı).

## Karar 6 — Emülatör matrisi nightly'ye eklenmedi

`ciPixelTablet` ve `ciPixelFold` cihazları tanımlıdır ama `Device Tests`
nightly'si tek cihazda (`ciPixel8`) kalır; büyük ekran matrisi
`workflow_dispatch` girdisiyle elle tetiklenir.

- Gerekçe: Her ek emülatör runner'da ~7.2 GB userdata istiyor ve nightly zaten
  disk açarak koşuyor (device-tests.yml'deki runner ön koşulları). Üç emülatörlü
  bir nightly, altyapı nedeniyle kırmızıya dönmeye açık olurdu — CLAUDE.md'nin
  "nightly kırmızıysa kimse fark etmez" uyarısının tam olarak beslediği durum.
- Katlanabilirin **kapalı** hâli GMD ile taklit edilemez; o yüzey JVM
  matrisindeki dar profille (320dp, mdpi) denetleniyor.

## Sonuçlar

- Yeni ekran eklendiğinde üç kapıya da (görsel, erişilebilirlik, adaptif) bir
  test eklenir; ekran listelerinin aynı kalması gözetilir.
- Manifest tarafı `AdaptiveManifestTest` ile sabitlendi: `screenOrientation`,
  `resizeableActivity="false"` ve `maxAspectRatio` geri gelemez. Gerekirse karar
  bilinçli verilir ve bu ADR güncellenir.
- Mağaza tablet görüntüleri tek komutla üretilir
  (`recordRoborazziDebug --tests "com.fridgewizard.app.store.*"`), çıktı `build/`
  altında ve sürüm kontrolü dışındadır — altın görüntü değil, yeniden üretilebilir
  mağaza varlığıdır (issue #8 girdisi).
- Liste-detay kararı (Karar 3) ve cihazda kenar boşluğu doğrulaması (Karar 4)
  issue #26'da açık madde olarak kalır.
