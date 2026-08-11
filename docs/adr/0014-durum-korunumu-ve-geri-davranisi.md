# ADR-0014 — Süreç Ölümünde Durum Korunumu ve Geri Davranışı

- Durum: Kabul edildi
- Tarih: 11 Ağustos 2026
- Kapsam: Issue #16, ROADMAP §11.5.2, §13 7.1
- Bağlam: Faz 5'in kabul ölçütü "geri davranışı ve process recreation
  senaryoları veri kaybetmez" diyordu, ama ölçen bir şey yoktu. Denetim tek tek
  baktığında durum şuydu: **hiçbir ViewModel `SavedStateHandle` kullanmıyordu.**
  Sistem uygulamayı arka planda öldürdüğünde kullanıcının tek tek yazdığı
  malzeme listesi, tanıma sonucu ve üretilmiş tarif — hepsi sessizce yok
  oluyordu. Bu kayıp rotasyonda görünmez (ViewModel yapılandırma değişikliğini
  sağ atlatır); yalnız süreç öldüğünde, yani geliştiricinin en az baktığı ama
  kullanıcının en sık yaşadığı durumda ortaya çıkar.

## Karar 1 — Korunacak durum ViewModel'in `SavedStateHandle`'ında tutulur

Süreç ölümünden sağ çıkması gereken her alan `SavedStateHandle`'a yazılır;
kaydetme **tek noktadan**, `MviViewModel.onStateChanged` kancasından geçer.

- Gerekçe — neden tek nokta: Alternatif, her aksiyon dalında ayrı ayrı
  kaydetmekti. O kurguda yeni bir aksiyon eklerken kaydetmeyi unutmak sessiz bir
  veri kaybı üretir ve yalnız süreç öldüğünde görünür; elle yakalanması pahalı,
  regresyona fazlasıyla açık bir hata sınıfı. Kanca, durumun yayınlandığı tek
  yere bağlı olduğu için unutulamaz.
- Reddedilen seçenek — **`setSavedStateProvider`** (yalnız sistem kaydederken
  serileştirir, daha tasarruflu): JVM'de Bundle üretmeyi gerektirir ve bu
  depodaki ViewModel testleri saf JVM'de koşuyor. Kapının değeri
  `build-test-lint` içinde koşabilmesinden geliyor (ADR-0012'deki aynı
  muhakeme); Robolectric'e taşımak testleri yavaşlatır, kazanç ise ölçülebilir
  değil (liste yalnız ekleme/silmede yeniden serileştiriliyor).
- Sonuç: Yeni bir MVI ekranı eklendiğinde "bu ekranın hangi alanı süreç
  ölümünden sağ çıkmalı?" sorusu açıkça cevaplanır; cevap "hiçbiri" ise kanca
  ezilmez.

## Karar 2 — Ne korunmayacağı da açıkça yazılır

Üç alan bilinçli olarak **korunmaz**: `isProcessing`/`isLoading`, `error` ve
form doğrulama hataları (`inputError`).

- Gerekçe — **`isProcessing`**: Süreçle birlikte uçan iş de öldü. `true` geri
  yüklenseydi ekran, hiçbir zaman bitmeyecek bir iskeletle açılırdı; kullanıcının
  bundan kaçış yolu yok. "Korunan durum" ile "doğru durum" aynı şey değildir.
- Gerekçe — **hatalar**: Geçmiş bir denemenin hatası, dönüşte kullanıcının o an
  yaptığı bir şeyin sonucu gibi görünür. Yapmadığı hatayı ona göstermek,
  bilgiyi kaybetmekten kötüdür.
- Sonuç: Kayıtlı durum, ekranın **anlamlı bir başlangıç noktası** olacak şekilde
  seçilir; tam bir enstantane olarak değil.

## Karar 3 — Handle'a yalnız Bundle'a sığan ilkel tipler yazılır

Liste ve nesne taşıyan alanlar `SavedStateCodec` içindeki **vekil** (surrogate)
modellere serileştirilip tek bir `String` olarak saklanır. Domain modelleri
serileştirme anotasyonu taşımaz.

- Gerekçe — **katman**: Tel biçimi zaten `data/remote/dto` altında ayrı tutuluyor
  (ADR-0001); domain'e ikinci bir serileştirme sorumluluğu eklemek o sınırı
  bulanıklaştırırdı.
- Gerekçe — **bütçe**: Vekil model, saklanan alanların **bilinçli seçilmiş**
  olmasını sağlar. Domain modeline yarın bir alan eklenirse Bundle sessizce
  büyümez. Süreç sınırından geçen durumun tamamı ~1 MB'lık ortak bir Binder
  işlemine sığmak zorundadır; aşılırsa uygulama `TransactionTooLargeException`
  ile çöker ve bu, yalnız listesini uç noktaya kadar doldurmuş kullanıcıda
  görülür. En kötü hâl (`MAX_INGREDIENTS` kalem, en uzun adlarla) testte 32 KB
  bütçesine karşı ölçülüyor.
- Sonuç: Çözme (decode) hiçbir koşulda istisna fırlatmaz. Kayıtlı durum, sürüm
  yükseltmesinden veya bozuk bir Bundle'dan gelebilen **güvenilmez girdidir**;
  okunamayan durum kullanıcıyı açılışta çöken bir uygulamaya değil boş forma
  düşürmelidir. Tanınmayan enum adı varsayılana düşer, bilinmeyen alan yok
  sayılır.
- Testin kendisi de bu kuralı denetler: `afterProcessDeath()` yardımcısı
  kopyaladığı her değerin ilkel olduğunu doğrular. Aksi halde yardımcı kendi
  kendini kandırırdı — handle'a doğrudan bir `List<Ingredient>` konsaydı testten
  geçerdi, gerçek süreç ölümü ise onu taşımazdı.

## Karar 4 — Üretilmiş tarif yeniden istenmez, geçmişten okunur

Tarif ekranı süreç ölümünden sonra tarifi **kimliğiyle** geçmişten geri okur;
yeni bir üretim isteği yapmaz.

- Gerekçe: Her başarılı üretim zaten Room destekli geçmişe yazılıyor — kalıcı
  kopya elde var. Yeniden üretmek hem para hem saniyeler harcar, üstelik AI aynı
  girdiye **başka** bir tarif dönebildiği için kullanıcı okuduğu tarifi
  kaybederdi: "veri kaybı yok" ölçütünü teknik olarak sağlayıp fiilen ihlal eden
  bir çözüm olurdu.
- Reddedilen seçenek — tarifin tamamını Bundle'a serileştirmek: Karar 3'teki
  bütçeyi gereksiz yere yer, üstelik ikinci bir kalıcılık biçimi doğururdu.
- Sonuç: Geçmiş en iyi çabadır (kayıt hatası tarif akışını bozmaz) ve kullanıcı
  geçmişi temizlemiş olabilir. Tarif bulunamazsa tek dürüst davranış yeniden
  üretmektir; bunun için üretim girdisinin bir kopyası ekranın kayıtlı durumunda
  tutulur — oturum deposu bellek içidir (ADR-0003) ve süreçle birlikte ölür.

## Karar 5 — Predictive back açılır

`android:enableOnBackInvokedCallback="true"`.

- Gerekçe: Uygulamada `onBackPressed()` ezmesi yok; geri davranışının tamamı
  Navigation Compose ve `OnBackPressedDispatcher` üzerinden akıyor. Opt-in
  davranışı değiştirmez, yalnız Android 13+ cihazlarda sistemin önizleme
  animasyonunu mümkün kılar.
- Sonuç: Ezmenin geri gelmemesi guard'a bağlandı (`NavigationManifestTest`).
  Bayrak açıkken `onBackPressed()` **hiç çağrılmaz**; birisi onu eklerse geri
  davranışı sessizce ölürdü.

## Karar 6 — Deep link MVP'de yok; karar ertelendi

Uygulamada launcher dışında `<intent-filter>` bulunmaz.

- Gerekçe: Akla gelen tek kullanım "paylaşılan tarif bağlantısı"ydı ve bugün
  açılacak bir hedefi yok — tarifler cihazda, kullanıcının kendi Room
  veritabanında duruyor; herkese açık bir tarif kaynağı mevcut değil. Bağlantıyı
  açan ikinci bir cihazda gösterilecek şey olmazdı.
- Sonuç: Deep link, tarif paylaşımının sunucu tarafı (herkese açık, kimliğe
  bağlı olmayan tarif kaynağı) geldiğinde yeniden ele alınır. O gün geri yığını
  sentezleme davranışı da test edilmelidir. Manifest'e izinsiz bir
  `<intent-filter>` girmesi teste bağlandı ki bu karar sessizce aşılamasın.

## Sonuçlar

- Yeni ekran eklendiğinde: hangi alanların süreç ölümünden sağ çıkması gerektiği
  kararlaştırılır, korunanlar `onStateChanged` kancasıyla yazılır ve ekranın
  ViewModel testine bir `afterProcessDeath()` senaryosu eklenir.
- Kayıtlı duruma yazılan her yeni alan Karar 3'ün bütçesini etkiler; liste
  taşıyan bir alan ekleniyorsa `SavedStateCodecTest`'teki en kötü durum ölçümü
  gözden geçirilir.
- Kapının **ölçmediği** şey gerçek süreç ölümüdür: "Don't keep activities" ve
  arka planda öldürme senaryoları cihazda, elle taranır ve `TEST_LOG.md`'ye
  kaydedilir. Issue #16 bu madde için açık kalır.
