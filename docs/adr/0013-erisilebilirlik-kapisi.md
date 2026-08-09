# ADR-0013 — Erişilebilirlik Kapısı: Semantik Ağaç Denetimi

- Durum: Kabul edildi
- Tarih: 9 Ağustos 2026
- Kapsam: Issue #15, ROADMAP §11.5.4, §4.10
- Bağlam: Erişilebilirlik bu üründe "sonradan eklenen değil, temel gereksinim"
  olarak tanımlı, ama bugüne kadar **ölçülmüyordu**. `CONTRIBUTING.md`'nin PR
  kontrol listesindeki "erişilebilirlik (TalkBack, 48dp) ele alındı" maddesi
  kimsenin doğrulamadığı bir sözdü; README'nin erişilebilirlik kutusu işaretsiz
  duruyordu. Bu arada TalkBack semantiği ekrandan ekrana elle ekleniyordu ve
  atlanan yerler ancak birileri denk gelirse fark edilebilirdi.

## Karar 1 — Denetim, semantik ağaç üzerinde ve JVM'de koşar

Kapı, ekranı Robolectric ile çizip **birleştirilmiş** (merged) semantik ağacı
yürür; ihlalleri toplayıp testi kırar. `app/src/test/.../accessibility/`.

- Gerekçe — **neden birleştirilmiş ağaç**: TalkBack'in gördüğü ağaç budur.
  Ayrık (unmerged) ağaçta alışveriş satırındaki onay kutusu ve kalem adı iki
  ayrı düğümdür ve **ikisi de kendi başına kusursuz görünür**: kutunun rolü ve
  durumu vardır, metnin içeriği vardır. Kullanıcının duyduğu şeyin eksik olduğu
  ancak birleştirilmiş ağaçta ortaya çıkıyor — kapının ilk koşusunda bulduğu
  10 ihlalin tamamı bu türdendi.
- Gerekçe — **neden JVM**: Kapının değeri merge'i bloklayabilmesinden gelir.
  Cihaz testleri bu depoda nightly ve bilinçli olarak required check değil
  (ADR-0012 Karar 1'deki aynı muhakeme). JVM'de koşan kapı `build-test-lint`
  içine giriyor; 14 ekran × 2 yazı ölçeği birkaç saniyede bitiyor.
- Yan fayda: Görsel kapının fikstürleri (`ScreenshotFixtures`) ve durumsuz
  `Content` ayrımı (ADR-0012 Karar 2) olduğu gibi kullanılabildi. İki kapı aynı
  ekranları aynı veriyle çiziyor — ayrışsalardı biri diğerinin görmediği bir
  durumu denetler hâle gelir ve hangisinin eksik olduğu belli olmazdı.

## Karar 2 — Espresso `AccessibilityChecks` yerine kendi kural kümemiz

- Reddedilen seçenek — **`AccessibilityChecks.enable()`** (espresso-accessibility,
  ATF): olgun ve kapsamlı, ama **instrumented** testte koşar. Bu depoda o
  testler nightly ve merge'i bloklamıyor; kapıyı oraya koymak, korumak
  istediğimiz şeyi korumayan bir kapı demekti. Ayrıca ATF'nin kontrast denetimi
  ekran görüntüsü pikselleri üzerinden çalışır ve renk geçişli/şeffaf zeminlerde
  yanlış pozitif üretmesiyle bilinir.
- Reddedilen seçenek — **Accessibility Scanner** (elle, cihazda): tarama başına
  bir insan gerektirir, sürüm kontrolüne girmez, regresyonu yakalamaz. Kapının
  yerine değil, **yanına** durur (bkz. Karar 4).
- Sonuç: Üç kural elle yazıldı ve gerekçesiyle belgelendi:

  | Kural | Ne arar | Dayanak |
  |---|---|---|
  | Etiket | Etkileşimli her düğümün boş olmayan erişilebilir adı var mı | WCAG 4.1.2 |
  | Dokunma hedefi | Dokunma sınırı ≥ 48dp mi | Material erişilebilirlik |
  | Durum | Açılır/seçilir düğüm rolünü taşıyor mu | WCAG 4.1.2 |

## Karar 3 — Ölçülen şey görsel boyut değil, dokunma sınırı

Hedef denetimi `SemanticsNode.touchBoundsInRoot` üzerinden yapılır.

- Gerekçe: Ölçüldü ve fark ettirdi. Porsiyon −/+ düğmeleri kodda
  `.size(44.dp)` — 48dp eşiğinin görünür biçimde altında. Kaynak koda bakıp
  "kusur" demek kolaydı; kapı ölçtüğünde **geçtiler**, çünkü M3'ün
  `minimumInteractiveComponentSize`'ı dokunma sınırını 48dp'ye genişletiyor.
  Görsel boyutu ölçen bir kural burada gereksiz bir tasarım değişikliği
  dayatacaktı.
- Sonuç: Kural, kullanıcının parmağının isabet ettiği alanı ölçer; tasarımcının
  çizdiği kutuyu değil.

## Karar 4 — Kapı, elle denetimin yerine geçmez

Kapının **ölçemediği** şeyler açıkça yazılıdır ve issue #15 bunlar için açık
kalır:

- **Anlam.** "Düğme 7" geçerli bir addır ve hiçbir işe yaramaz. Kapı adın var
  olduğunu görür, yerinde olduğunu değil.
- **Odak sırası.** Ağaçtaki sıra ile ekranda gezinme sırası çoğu zaman örtüşür
  ama "mantıklı mı" sorusunun cevabı yürümekle bulunur.
- **Gerçek TalkBack davranışı.** Kapı semantiği denetler, ekran okuyucuyu değil.

Bu üçü için TalkBack ile uçtan uca yürüyüş ve Accessibility Scanner taraması
gerekir; ikisi de gerçek cihaz + insan ister. `TEST_LOG.md`'de **koşulmadı**
olarak, nedeniyle kayıtlıdır (test politikası: çalıştırılmamış test başarılı
sayılmaz).

## Karar 5 — Kontrast, piksel değil palet üzerinden denetlenir

Kontrast oranları `ThemeColorSchemeTest` içinde renk rollerinden hesaplanır
(WCAG 2.1 formülü), ekran görüntüsü piksellerinden okunmaz.

- Gerekçe: Palet tek kaynaktır; bir rol çifti bozuksa o rolü kullanan **her**
  bileşende bozuktur. Piksel örneklemek aynı hatayı ekran sayısı kadar tekrar
  bulur ve gölge, geçiş, şeffaflık yüzünden gürültü üretir.
- Bulgu: Denetim, marka yeşilinin (`#2E7D32`) yazı rengi olarak yüzey tonu
  koyulaştıkça AA'nın altına düştüğünü gösterdi (`surface` 4,90 →
  `surfaceContainerHighest` 3,98). Ton `#2A6E2E` yapıldı; artık en kötü hâlde
  4,84. Bu görünür bir marka değişikliğidir ve proje sahibinin kararıyla
  yapılmıştır (112 altın görüntü yenilendi).
- **Belgelenmiş istisna:** `outlineVariant` ↔ `surface` (1,62 / 2,00) denetim
  dışıdır. M3'te ayraç (divider) rengidir, bir kontrolü tanımlamaz, dolayısıyla
  WCAG 1.4.11 kapsamına girmez. Ayraçları 3:1'e çıkarmak sayfayı bölen çizgileri
  metin kadar baskın yapardı. İstisna testin içinde, gerekçesiyle yazılıdır —
  sessizce atlanmış bir kontrol olarak değil.

## Sonuçlar

- Yeni ekran eklendiğinde `ScreenA11yTest`'e de bir test eklenir; görsel kapıyla
  aynı listede kalması gözetilir.
- Kapı kırmızıysa varsayılan davranış **kodu düzeltmektir**. İstisna gerekiyorsa
  tek tek ve gerekçesiyle eklenir; kural kümesini daraltmak kapıyı anlamsızlaştırır.
- Elle kalan denetimler (TalkBack, Scanner) issue #15'te açık maddedir.
