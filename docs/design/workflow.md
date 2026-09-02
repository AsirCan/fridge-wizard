# Tasarımcısız Tasarım İş Akışı

> Kuruluş: 3 Eylül 2026 (issue #31, ROADMAP §11 · §11a).
> Faz 5'in temel kuralı: **onaylanmamış tasarım kararı kalıcı ürün kararı
> sayılmaz.** Bu belge o onayın nasıl alınacağını tanımlar.

Ekibin ayrı bir tasarımcısı yok. Bu belge, tasarımın da AI ile üretildiği ama
**kararın insanda kaldığı** bir akışı yazıya döküyor.

## Neyi çözüyor

D1–D2 tasarım turları doğrudan Compose üzerinde yapıldı: bir varyantı görmek
için önce onu yazmak, derlemek ve emülatörde açmak gerekiyordu. Bu, "beğenmedim"
cevabının maliyetini yapay olarak yükseltiyor — reddedilen her varyant bir
derleme kadar pahalı olduğunda, üretilen varyant sayısı düşer.

Akış bu maliyeti öne çekiyor: varyant **önce** ucuz bir yüzeyde (HTML mockup)
üretilir, karar orada verilir, Compose yalnız onaylanana yazılır.

## Ekran başına adımlar

### 1. Girdi

Ekranın amacı ve kabul ölçütü yazılır (Definition of Ready). Varsa elle çizilmiş
eskiz, ekran görüntüsü ya da ilham görseli doğrudan girdi olur — Claude her
PNG/JPG'yi okuyabiliyor.

### 2. Varyant üretimi

2–3 varyant, **gerçek TR içerikle** ve açık/koyu temada HTML mockup olarak
sunulur. Kurallar:

- Metinler `strings.xml`'den ya da gerçekçi uzunlukta olmalı. "Lorem ipsum" ya
  da "Test 1" ile üretilen mockup, %200 yazı ölçeğinde ne olacağını gizler —
  bu deponun geçmişinde tam olarak o kusur çıktı (issue #15).
- Renkler `ui/theme/Color.kt`'teki marka paletinden gelir, gözle seçilmez.
- Telefon genişliği (411dp) esas alınır; tablet/yatay düzen adaptif kapının
  (#26) işidir, mockup'ın değil.

### 3. Onay — akışın tek zorunlu insan adımı

Ürün sahibi varyant seçer ya da revizyon ister. **Onay alınmadan Compose'a
geçilmez.** Bu, Faz 5'in çıkış kapısının kendisi (ROADMAP §11).

Onayın **neyi** kapsadığı yazılır: "yerleşim onaylandı, renk sonra" geçerli bir
karardır ve sonraki turda neyin tartışmaya açık olduğunu belirler.

### 4. Uygulama

Onaylı varyant Compose'a çevrilir. Tek kural: **renk, tipografi ve spacing
yalnız tasarım sistemi token'larından gelir.**

Hard-coded bir renk değeri, gözle doğru görünse bile koyu temada ya da yüksek
kontrast modunda sessizce kırılır. Bunun ölçülmüş bir örneği var: marka yeşili
`#2E7D32` beyaz üstünde kusursuzdu (5,13:1) ama yazı rengi olarak yüzey tonu
koyulaştıkça 3,98'e düşüyordu — aynı renk, hangi kartın içine düştüğüne göre
AA'yı geçiyor ya da geçmiyordu (`ThemeColorSchemeTest`, issue #15).

### 5. Görsel doğrulama

| Kapı | Ne der | Nerede |
|---|---|---|
| Görsel (#14) | "Piksel olarak beklenen mi" | `ScreenScreenshotTest` — 112 altın görüntü, TR/EN × açık/koyu × normal/%200 |
| Erişilebilirlik (#15) | "Etiket, dokunma hedefi, durum, metin yerleşimi doğru mu" | `ScreenA11yTest` |
| Adaptif (#26) | "320dp'den 10\" tablete kadar kesilen bir şey var mı" | `AdaptiveLayoutTest` |

Üçü de aynı ekran listesini ve **aynı fikstürleri** kullanır. Yeni bir ekran
üçüne birden eklenir; ayrışırlarsa biri diğerinin görmediği bir durumu denetler
hâle gelir ve hangisinin eksik olduğu belli olmaz.

### 6. Kalıcılaştırma

Ekran görsel kapıya golden olarak girer. Tasarım **bilerek** değiştiyse altınlar
`screenshot-record` workflow'u ile yenilenir — yenileme her zaman bir insan
kararıdır, otomatik değil (ADR-0012 Karar 8).

## Araçlar

Hepsi ücretsiz katmanda. **Hiçbir tasarım aracı token'ı depoya girmez**;
`local.properties` ve MCP yapılandırması gibi repo dışında tutulur.

### Kurulum gerektirmeyenler

| Araç | Ne işe yarar |
|---|---|
| **HTML mockup** | Varyant üretiminin varsayılan yolu. Dış araç gerekmez, açık/koyu tema aynı sayfada gösterilebilir |
| **Görsel okuma** | Eskiz, ekran görüntüsü, başka uygulamadan ilham görseli — hepsi doğrudan girdi |
| **Emülatör screenshot döngüsü** | Compose'da uygula → `adb exec-out screencap -p > x.png` → görsel karşılaştırma → sapmaları kapat |
| **Roborazzi altınları** | Zaten üretilmiş 112 görüntü; mevcut bir ekranın bugünkü hâlini görmek için derleme bile gerekmez |

Son satır pratikte en çok işe yarayanı: `app/src/test/screenshots/` altındaki
altınlar, her ekranın dört varyantını (dil × tema) ve iki yazı ölçeğini
zaten içeriyor.

### Tema doğrulama

**Material Theme Builder** (<https://material-foundation.github.io/material-theme-builder/>)
marka paletinden eksiksiz M3 rol seti üretir ve Kotlin `Color.kt` export eder.
Mevcut tema onunla yeniden üretilip karşılaştırılabilir.

> [!IMPORTANT]
> Aracın çıktısı **doğrudan kopyalanmaz.** `Color.kt`'teki tonlardan en az biri
> (birincil yeşil) araç çıktısı değil, ölçülmüş bir kontrast düzeltmesidir
> (issue #15). Kopyalama o düzeltmeyi sessizce geri alır. Karşılaştırma
> sonrası `ThemeColorSchemeTest` koşulmadan tema değişikliği merge edilmez.

### Denenebilecekler (henüz kullanılmadı)

| Araç | Not |
|---|---|
| **Google Stitch** | Prompt'tan mobil UI; fikir üretimi için. Çıktı ekran görüntüsü olarak akışa girer |
| **Figma (ücretsiz) + topluluk MCP'si** | Read-only; kişisel erişim token'ı ile. Figma'nın **resmi** Dev Mode MCP'si ücretli plan ister — kullanılmayacak |
| **Penpot** | Açık kaynak Figma alternatifi; Figma kısıtlarına takılırsak geçiş yolu |
| **Excalidraw / tldraw** | Hesapsız wireframe; low-fi onay adımı için yeterli |

Token gerektiren bir araç eklenirse token `local.properties` benzeri şekilde
repo dışında tutulur ve kurulum komutu buraya not düşülür.

### Varlık lisansları

Yeni bir ikon, illüstrasyon ya da font eklenirse lisansı
[`docs/licenses.md`](../licenses.md)'e işlenir (issue #19). Bugünkü karar
korunuyor: **ek asset bağımlılığı yok** — boş durumlar emoji ve vektörle
çiziliyor.

## Akışın kapsamadığı

- **Anlam.** Kapılar "etiket var mı" der, "etiket doğru mu" demez. "Düğme 7"
  geçerli bir addır ve hiçbir işe yaramaz (ADR-0013 Karar 4).
- **Hareket.** Animasyon mockup'ta görünmez; hareket dili ayrı karar
  (ADR-0011) ve azaltılmış hareket tercihinde her süre sıfıra düşer.
- **Gerçek cihazda his.** Dokunma hedefinin 48dp olması ölçülür; parmakla
  rahat olup olmadığı ölçülmez.

## Pilot koşusu

Bu akış henüz uçtan uca bir ekranda yürütülmedi. İlk aday, tasarımı bekleyen
bir ekran olmalı — akışı zaten tasarlanmış bir ekranda denemek, adımların
gerçekten işe yaradığını göstermez. Pilot tamamlandığında sonucu ve akışta
değişen ne varsa buraya işlenir (issue #31).
