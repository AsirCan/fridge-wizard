# Rollout İzleme: Metrikler, Eşikler ve Go/No-Go

> Kuruluş: 2 Eylül 2026 (issue #12, kapsam maddeleri 4–6).
> Karar gerekçesi: [ADR-0020](adr/0020-cokme-anr-izleme-araci.md).
> Sunucu tarafı ölçüm kurulumu: [backend-monitoring.md](backend-monitoring.md).
> Kanal planı ve rollout adımları: issue #17.
> Kapıların iki kademeye ayrılması: **20 Kasım 2026** konsey kararı, 2. tur,
> 3/3 (issue #238).

Bu belge tek bir soruyu cevaplamak için var: **"Sonraki rollout adımını açalım
mı?"** Cevap bir izlenime değil, aşağıdaki tabloya bakılarak verilir.

## Nereye bakılır

| Sinyal | Kaynak | Kim toplar |
|---|---|---|
| Çökme oranı, ANR oranı, crash-free users | Play Console → **Android vitals** | İşletim sistemi (SDK yok, ADR-0020) |
| Yığın izi, cihaz/sürüm kırılımı | Play Console → Android vitals → Çökmeler | İşletim sistemi |
| Uygulama başlangıç süresi | Play Console → Android vitals → Başlangıç süreleri | İşletim sistemi |
| Uptime, p95 gecikme, 5xx/429 oranı | Cloud Monitoring (log tabanlı metrik) | BFF logları |
| LLM hata oranı, onarım oranı, token maliyeti | Cloud Monitoring | `LlmCostReporter` |
| Kullanıcı puanı ve yorumlar | Play Console → Derecelendirmeler | Play |

> [!IMPORTANT]
> İki pano bilinçli olarak ayrıdır (ADR-0020 Karar 3). Birleştirilmiş bir pano,
> istemci ile sunucu arasında `requestId` dışında bir kimlik taşımayı gerektirir
> ve bu, ADR-0008'in korumaya çalıştığı şeydir. Rollout toplantısında ikisine
> **yan yana** bakılır.

## Go/No-Go tablosu

İki ayrı kapı vardır ve **karıştırılmaz**. Kapalı testten production'a geçiş
nitel ve çökme odaklıdır; production'ın kademeli açılımı hacim ve oran
eşiklerine bakar. Kapalı testte 1.000 oturum beklemek, Play'in zorunlu kapalı
test penceresini (12 testçi × 14 gün) hiç açılmayacak bir kapıya bağlamak
olurdu.

### Kapalı test → production kapısı

Her satır **evet** olmadan production yayını açılmaz. Bu aşamada ölçülen şey
hacim değil, akışın çalıştığı ve çökmediğidir (20 Kasım 2026 konsey kararı,
issue #238).

| # | Ölçüt | Eşik | Kaynak |
|---|---|---|---|
| 1 | Aktif testçi × kesintisiz süre | ≥ 12 aktif testçi × 14 gün (Play şartı) | Play Console |
| 2 | Temel akış tamamlama (fotoğraf/malzeme → tarif → kaydet) | Her testçi en az 3 kez | Testçi geri bildirimi |
| 3 | Tekrarlanabilir regresyon çökmesi/ANR imzası | 0; her imza triyajdan geçmiş | vitals, issue kaydı |
| 4 | BFF 5xx oranı | < %1 | Cloud Monitoring |
| 5 | LLM onarım oranı | < %20 | Cloud Monitoring |
| 6 | Nitel bulgular ve testçi geri bildirimleri | Kayıtlı (issue ya da `TEST_LOG.md`) | Ürün sahibi |

**2. satır neden "en az 3":** tek bir tamamlama akışın bir kez çalıştığını
gösterir; üç tekrar, aynı testçinin farklı fotoğraf/malzeme girdileriyle
akışı tekrar tekrar bitirebildiğini gösterir. Uygulamada analitik olmadığı
için (ADR-0020) sayı ölçülerek değil **testçiye sorularak** toplanır.

**3. satır "tekrarlanabilir" diyor:** tek seferlik, cihaza özgü bir çökme
triyajdan geçer ve kayda geçer; aynı imza ikinci kez görülürse kapı kapanır.
Sıfır, "hiç çökme görülmedi" değil, "triyajdan geçmiş tekrarlanabilir imza
kalmadı" demektir.

### Production kademeli açılım tablosu

Her rollout adımından **önce** doldurulur. Bir satır bile kırmızıysa adım
açılmaz. Tablo korunur; tek fark 3. satırın hangi adımlarda uygulandığıdır.

| # | Ölçüt | Eşik | Kaynak |
|---|---|---|---|
| 1 | Kullanıcı algılı çökme oranı | < %0,5 | vitals |
| 2 | Kullanıcı algılı ANR oranı | < %0,25 | vitals |
| 3 | Değerlendirme penceresindeki oturum sayısı | ≥ 1.000 — yalnız %20 ve üstü adımlarda | vitals |
| 4 | Yeni sürümde **regresyon** çökmesi | 0 | vitals, sürüm kırılımı |
| 5 | BFF 5xx oranı | < %1 | Cloud Monitoring |
| 6 | BFF 429 oranı | < %5 | Cloud Monitoring |
| 7 | `/api/v1/recipes/generate` p95 | < 15 sn (v1.0 kapısı); < 8 sn hedef/alarm | Cloud Monitoring |
| 8 | `/api/v1/ingredients/recognize` p95 | < 20 sn (ilk ölçümle doğrulanacak) | Cloud Monitoring |
| 9 | LLM onarım oranı | < %20 | Cloud Monitoring |
| 10 | Aylık harcama tahmini | Bütçenin < %90'ı | Bütçe alarmı |
| 11 | Ortalama puan (≥ 20 puan varsa) | ≥ 4,0 | Play Console |

**3. satır bir kapıdır, not değil — ama yalnız %20 ve üstünde.** %5 adımında
1.000 oturum beklemek ilk adımı tanım gereği kapatırdı. %20 ve üstünde oturum
sayısı eşiğin altındaysa karar **"veri yetersiz — adım açılmaz, pencere
uzatılır"** olur; bu bir "go" değildir. Eşiği "geçti" saymak, ölçmediğimiz bir
şeyi ölçtük sanmaktır.

**4. satır neden ayrı:** toplam oran eşiğin altında kalırken yeni sürümün
getirdiği bir çökme kaybolabilir. Kırılım sürüm koduna göre okunur; önceki
sürümde olmayan bir imza görülürse toplam oran ne olursa olsun adım açılmaz.

**7. ve 8. satır neden ayrı uçlar:** tarif üretimi ile malzeme tanıma aynı
sağlayıcıyı kullansa da maliyet ve gecikme profilleri farklı. Tek bir
birleşik p95, yavaş ucu hızlı ucun içinde gizler; her uç kendi eşiğiyle
izlenir ([backend-monitoring.md](backend-monitoring.md)).

## Eşiklerin dayanağı

> Karar: **20 Kasım 2026**, konsey 2. tur, 3/3 (issue #238).

Eşikler tahminle değil, ölçülen tek gerçek sayıyla karşılaştırılarak yazıldı.

| Uç | Son ölçüm | v1.0 kapısı | Uzun vadeli hedef | Dayanak |
|---|---:|---:|---:|---|
| `/api/v1/recipes/generate` | p95 27,5 sn (ücretsiz katman) | < 15 sn | < 8 sn | Yapılandırılmış JSON + onarım turu; 8 sn ilk sürümde ulaşılamaz |
| `/api/v1/ingredients/recognize` | henüz ölçülmedi | < 20 sn (öneri) | — | En pahalı ve en yavaş uç; eşik ilk staging ölçümüyle doğrulanır |

**15 sn nereden geliyor:** 27,5 sn'lik ölçüm ücretsiz katmanda, yapılandırılmış
JSON çıktısı ve onarım turu açıkken alındı. `LLM_THINKING_BUDGET=0` (düşünme
bütçesini kapatan yapılandırma) ve aşamalı ilerleme arayüzüyle hedef, ölçümün
yaklaşık yarısı: 15 sn. Bu bir **varsayımdır**; ilk staging ölçümü 15 sn'yi
tutmazsa eşik gizlice yükseltilmez, ölçüm ve gerekçe bu tabloya yazılır.

> [!WARNING]
> `LLM_THINKING_BUDGET` ayarı PR #229 ile 22 Kas 2026'da `develop`'a girdi;
> 15 sn kapısı, **ücretli anahtarla** `LLM_THINKING_BUDGET=0` eval ölçümü
> alınıp raporun "Rollout eşikleriyle karşılaştırma" bölümüne bakılana kadar
> **varsayımdır**.

Canlı eval raporları (`backend/build/reports/ai-eval/report.md` ve
`recognition-report.md`) p95 gecikmeyi bu eşiklerle karşılaştırır; sabitler
`RolloutLatencyThresholds` içindedir ve bu belgeyle
`RolloutLatencyThresholdsTest` üzerinden bağlıdır.

**8 sn neden kaldı:** Uzun vadeli hedef ve alarm eşiği olarak duruyor.
Kapıdan düşmesi hedefin terk edildiği anlamına gelmez; model, prompt ve soğuk
başlangıç iyileştirmeleriyle aşağı çekilir. Alarm 8 sn'de çalar, kapı 15 sn'de
kapanır — ikisi farklı işler yapar.

**Tanıma eşiği neden ölçümle doğrulanacak:** Bugün `recognize` için gerçek bir
p95 yok; 20 sn bir **öneridir** ve ölçümle değişebilir. Ölçüm yapılmadan
eşiği "kesin" saymak, issue #238'in düzelttiği hatanın aynısını başka bir uçta
tekrarlamak olurdu. Metrik ve uyarı politikası:
[backend-monitoring.md](backend-monitoring.md).

## Geri alma (rollback) tetikleyicileri

Rollout'u durdurup önceki sürüme dönmek için **tek bir satır yeter**:

| Tetikleyici | Eşik |
|---|---|
| Çökme oranı | > %1,0 (Play'in kötü davranış sınırına yaklaşma) |
| ANR oranı | > %0,47 (Play'in kötü davranış sınırı) |
| Tek bir çökme imzası | Etkilenen oturumların > %0,2'si |
| BFF 5xx oranı | > %5, 15 dakika boyunca |
| Bütçe | Aylık bütçenin %100'ü aşıldı ya da aşılacağı tahmin ediliyor |
| Veri kaybı ya da gizlilik ihlali şüphesi | Eşik yok — anında durdurulur ([SECURITY.md](../SECURITY.md), [guvenlik-mudahale-runbook.md](guvenlik-mudahale-runbook.md)) |

Play tarafında rollout durdurma "halted" durumudur; kullanıcılar geri
alınmaz, yalnız yeni dağıtım durur. Zaten güncellemiş kullanıcılar için tek
yol **düzeltilmiş yeni bir sürüm** yayınlamaktır — bu yüzden adımlar küçük
tutulur.

## Adım aralığı neden en az 24 saat

Vitals verisi gerçek zamanlı değildir; toplanması ve panoda görünmesi saatler
alır (ADR-0020, kabul edilen sınırlar). Adımlar arka arkaya açılırsa go/no-go
tablosu **bir önceki adımın verisiyle** doldurulur ve kapı hiçbir şey ölçmez.
En az 24 saat, en az bir tam kullanım döngüsü demektir.

## Vitals doğrulama koşusu

> Bu koşu ürün sahibinin Play Console hesabında yapılır; depodan tetiklenemez.

Issue #12'nin *"test sürümünde bilinçli crash raporunun uçtan uca düştüğü
doğrulanır"* kabul ölçütünün karşılığı. Amaç aracın çalıştığını **görmek**;
yayın günü ilk kez bakıp veri gelmediğini fark etmek en pahalı senaryodur.

1. Sürümü **internal testing** kanalına yükle (yerel APK ile yapılamaz —
   vitals yalnız Play'den dağıtılan yüklemeleri görür).
2. Test cihazına Play üzerinden kur.
3. Bilinçli bir çökme tetikle. Depoda böyle bir kod **yoktur ve eklenmez**:
   kullanıcının erişebileceği bir çökme düğmesi, yayınlanmış bir üründe
   düzeltilmesi gereken bir kusurdur. Bunun yerine `adb` ile:

   ```bash
   adb shell am crash com.fridgewizard.app
   ```

   ANR tarafı için cihazda uygulamayı ön planda tutup ana iş parçacığını
   kilitleyen bir senaryo gerekir; ANR doğrulaması isteğe bağlıdır, çökme
   doğrulaması yeterlidir.
4. Play Console → Android vitals → Çökmeler'de kaydın görünmesini bekle
   (saatler sürebilir).
5. Sonucu `TEST_LOG.md`'ye tarihiyle işle: görüldü / görülmedi, ne kadar sürede.

## Kontrol listesi (ürün sahibi)

- [ ] Uygulama internal testing kanalına yüklendi
- [ ] Vitals doğrulama koşusu yapıldı ve sonucu `TEST_LOG.md`'ye işlendi
- [ ] Play Console'da vitals uyarıları (çökme/ANR eşik aşımı) e-postaya açıldı
- [ ] Cloud Monitoring uyarı politikaları kuruldu
      ([backend-monitoring.md](backend-monitoring.md) kontrol listesi)
- [ ] Kapalı test → production kapısı dolduruldu (12 testçi × 14 gün,
      temel akış ×3, regresyon imzası 0)
- [ ] Production kademeli açılım tablosu ilk adım için dolduruldu
      (≥ 1.000 oturum yalnız %20 ve üstünde uygulanır)
- [ ] `generate` ve `recognize` p95 uyarı politikaları kuruldu
- [ ] Eşikler gerçek hacimle gözden geçirildi (ADR-0020 Karar 2)
