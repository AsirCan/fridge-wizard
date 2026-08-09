# ADR-0011 — Hareket Dili, Azaltılmış Hareket Politikası ve Pull-to-Refresh Reddi

- Durum: Kabul edildi
- Tarih: 9 Ağustos 2026
- Kapsam: Issue #25, ROADMAP §11a D3
- Bağlam: D1–D2 ile renk, biçim ve yerleşim dili kuruldu; hareket katmanı
  eksikti. Animasyon eklerken iki şey kalıcı olarak bağlanır: (a) süre/easing
  değerlerinin nerede yaşadığı — ekranlara dağılırsa geri toplanamaz, (b)
  erişilebilirlik tercihinin nasıl uygulandığı — sonradan eklenmesi her
  animasyonu tek tek dolaşmayı gerektirir. Ayrıca issue #25 pull-to-refresh'i
  açıkça "değerlendir" olarak bırakmıştı; kararın gerekçesiyle kaydedilmesi
  gerekiyor.

## Karar 1 — Süre ve easing değerleri `MotionTokens`'da toplanır, ekranlarda sabit sayı kullanılmaz

Her animasyon süresini `MotionTokens` içindeki bir token'dan alır; easing
eğrileri de oradan gelir.

- Gerekçe: Hareket, tipografi ve renk gibi bir tasarım sistemi ekseni.
  Dağıtılmış sabitlerle "uygulama biraz yavaş hissettiriyor" geri bildirimi
  tek bir yerden karşılanamaz. Token'lar ayrıca sıralı bir anlam taşır
  (işaretleme < liste kalemi < ekran geçişi) ve bu sıra unit testle
  sabitlenmiştir.
- Reddedilen seçenek: Material 3 `MotionScheme`'i doğrudan kullanmak. Şu anki
  Compose sürümünde deneysel ve tema düzeyinde bir bağımlılık getiriyor;
  ayrıca bizim ihtiyacımız olan azaltılmış hareket kancasını sağlamıyor.
  Token'lar ileride `MotionScheme`'e taşınabilir — arayüz aynı kalır.
- Sonuç: Yeni bir animasyon eklerken token seçmek zorunludur; uygun token
  yoksa sözlüğe eklenir ve testi güncellenir.

## Karar 2 — Azaltılmış hareket tek bir `CompositionLocal`'dan okunur ve süreyi sıfırlar

Sistem animasyon ölçeği `LocalReduceMotion` ile tema seviyesinde sağlanır;
tercih açıkken animasyon süreleri 0'a düşer ya da geçiş `None` olur.

- Gerekçe: Compose'un kendisi sistem animasyon ölçeğini zaten uygular
  (`MotionDurationScale`), ama bu **sonlu** animasyonlar için geçerlidir.
  Sonsuz döngüler (shimmer) ve "animasyon varsa göster" türü ürün kararları
  kapsam dışıdır. Tek bir okunabilir kaynak olmadan bu boşluklar her ekranda
  ayrı ayrı unutulur — nitekim shimmer (issue #36) kendi kontrolünü yazmak
  zorunda kalmıştı, bu ADR onu da aynı kaynağa bağladı.
- `ContentObserver` ile canlı izlenir: kullanıcı erişilebilirlik ayarını
  değiştirdiğinde uygulamayı yeniden başlatması gerekmez.
- Reddedilen seçenek: her animasyonlu bileşenin `Settings.Global`'ı kendi
  okuması. Tekrarlı, test edilemez ve tercih değişiminde güncellenmez.
- Sonuç: Animasyon **kaldırılır, iptal edilmez** — durum değişimi aynen
  gerçekleşir. Testler `LocalReduceMotion`'ı sağlayarak bu dünyayı kurabilir;
  `WRITE_SECURE_SETTINGS` izni gerekmez.

## Karar 3 — Sekme geçişi ile yığın geçişi farklı hareketlerdir

Alt gezinme sekmeleri arasında *fade-through*; akış ekranları, detaylar ve
geri hareketinde *paralaks itme* kullanılır. Sınıflandırma rota adına bakan
saf bir fonksiyondadır.

- Gerekçe: Hareket, kullanıcının zihnindeki yapıyı anlatmalı. Sekmeler yan
  yanadır ve herhangi birine atlanabilir; aralarında yatay kaydırma sabit bir
  soldan-sağa sıra olduğunu ima ederdi. Akış ekranları ise gerçekten üste
  biner ve geri ile kapanır.
- Reddedilen seçenek: tüm geçişlerde tek bir kayma animasyonu. Uygulaması
  daha kolaydı ama sekme değişimini "yeni ekran açıldı" gibi gösteriyordu.
- Sonuç: Alt gezinmeye sekme eklenirse `topLevelRouteNames` otomatik büyür;
  eşleşmeyi `NavigationMotionTest` koruyor.

## Karar 4 — Pull-to-refresh eklenmez

Hiçbir liste ekranına pull-to-refresh jesti eklenmez.

- Gerekçe: Kayıtlı tarifler, geçmiş, alışveriş listesi ve kiler ekranlarının
  tamamı Room `Flow`'larıyla beslenir — veri yazıldığı anda listeye düşer,
  "yenilenecek" bir uzak durum yoktur. Depoların hiçbirinde `refresh()`
  benzeri bir çağrı da yoktur. Ağdan okunan tek şeyler tarif üretimi ve
  fotoğraftan tanıma; ikisi de tek seferlik istekler ve zaten açık birer
  yeniden dene düğmesi taşıyor.
- Reddedilen seçenek: yine de eklemek. Jest ya hiçbir şey yapmayacak ya da
  aynı veriyi yeniden yayımlayacaktı; ikisi de kullanıcıya "veri bayat
  olabilir" diye yanlış bir sinyal verir ve olmayan bir sorunu ima eder.
- Sonuç: Karar, uzak senkronizasyon (çok cihazlı kayıtlı liste vb.) gündeme
  geldiğinde yeniden açılır. O gün geldiğinde bu ADR yerini alan bir kayıtla
  güncellenir.

## Karar 5 — Animasyonlar yalnız `graphicsLayer` ve yerleşim düzeyinde çalışır

Animasyonlu değerler çizim/yerleşim aşamasında okunur; kare başına yeniden
bileşim tetikleyen animasyon yazılmaz.

- Gerekçe: Compose'da bir animasyon değerini bileşim gövdesinde okumak, her
  karede o alt ağacı yeniden bileştirir. Ölçek/saydamlık `graphicsLayer`'ın
  lambda biçiminde, yerleşim kaymaları `animateItem`/`AnimatedVisibility`
  içinde okunduğunda yalnız katman güncellenir.
- Sonuç: Kod incelemesinde bakılacak somut bir kural: `by animateFloatAsState`
  değerinin doğrudan `Modifier.scale(...)`'a verilmesi bu kuralın ihlalidir,
  `Modifier.graphicsLayer { scaleX = ... }` doğrusudur.
