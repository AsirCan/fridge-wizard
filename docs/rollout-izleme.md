# Rollout İzleme: Metrikler, Eşikler ve Go/No-Go

> Kuruluş: 2 Eylül 2026 (issue #12, kapsam maddeleri 4–6).
> Karar gerekçesi: [ADR-0020](adr/0020-cokme-anr-izleme-araci.md).
> Sunucu tarafı ölçüm kurulumu: [backend-monitoring.md](backend-monitoring.md).
> Kanal planı ve rollout adımları: issue #17.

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

Her rollout adımından **önce** doldurulur. Bir satır bile kırmızıysa adım
açılmaz.

| # | Ölçüt | Eşik | Kaynak |
|---|---|---:|---|
| 1 | Kullanıcı algılı çökme oranı | < %0,5 | vitals |
| 2 | Kullanıcı algılı ANR oranı | < %0,25 | vitals |
| 3 | Değerlendirme penceresindeki oturum sayısı | ≥ 1.000 | vitals |
| 4 | Yeni sürümde **regresyon** çökmesi | 0 | vitals, sürüm kırılımı |
| 5 | BFF 5xx oranı | < %1 | Cloud Monitoring |
| 6 | BFF 429 oranı | < %5 | Cloud Monitoring |
| 7 | `/api/v1/recipes/generate` p95 | < 8 sn | Cloud Monitoring |
| 8 | LLM onarım oranı | < %20 | Cloud Monitoring |
| 9 | Aylık harcama tahmini | Bütçenin < %90'ı | Bütçe alarmı |
| 10 | Ortalama puan (≥ 20 puan varsa) | ≥ 4,0 | Play Console |

**3. satır bir kapıdır, not değil.** 50 kullanıcılı bir testte tek bir çökme
oranı %2 yapar; o pencerede "geçti" de "kaldı" da anlamsızdır. Oturum sayısı
eşiğin altındaysa karar **"veri yetersiz — adım açılmaz, pencere uzatılır"**
olur. Eşiği "geçti" saymak, ölçmediğimiz bir şeyi ölçtük sanmaktır.

**4. satır neden ayrı:** toplam oran eşiğin altında kalırken yeni sürümün
getirdiği bir çökme kaybolabilir. Kırılım sürüm koduna göre okunur; önceki
sürümde olmayan bir imza görülürse toplam oran ne olursa olsun adım açılmaz.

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
- [ ] Go/No-Go tablosu ilk kapalı test penceresi için dolduruldu
- [ ] Eşikler gerçek hacimle gözden geçirildi (ADR-0020 Karar 2)
