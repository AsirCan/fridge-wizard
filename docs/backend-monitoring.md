# Backend İzleme, Bütçe Alarmı ve Performans Ölçümü

> Kuruluş: 8 Ağustos 2026 (issue #1, kapsam maddesi 9 + kabul ölçütü 4).
> İlgili: [ADR-0009](adr/0009-backend-dagitim-hedefi.md),
> [backend-secrets.md](backend-secrets.md).

## Neyi ölçüyoruz

Servis her isteğe ve her LLM çağrısına karşılık **yapılandırılmış log satırı**
yazar. Alanlar `logback.xml`'in JSON çıktısında ayrı anahtarlar olarak çıkar.

| Alan | Kaynak | Ne için |
|---|---|---|
| `requestId` | `RequestContext` | İstemci/sunucu log eşleştirmesi |
| `method`, `path`, `status` | `RequestContext` | Hata oranı, uç nokta dağılımı |
| `durationMs` | `RequestContext` | **p95/p99 gecikme** |
| `llmTotalTokens` | `LlmCostReporter` | Token tüketimi |
| `llmEstimatedCostUsd` | `LlmCostReporter` | **İstek başı maliyet** |
| `llmAttempt` | `LlmCostReporter` | Onarım oranı (maliyeti ikiye katlar) |
| `llmSucceeded` | `LlmCostReporter` | Model başarısızlık oranı |
| `recognitionOutcome` | `RecognitionOutcomeReporter` | **Cihaz üstü ön kapının değeri** (issue #108) |
| `recognitionCandidates` | `RecognitionOutcomeReporter` | Aday sayısı dağılımı |

### Neden `/metrics` uç noktası yok

Cloud Run'da servis boşta sıfıra ölçeklenir (ADR-0009). Çekme temelli bir
toplayıcı, örnek yokken veri alamaz; elde kalan da yalnız o örneğin ömrüne ait
sayaçlar olurdu. Log satırı ise her çağrıda yazılır, örnek ölse de kalır ve
log tabanlı metriğe dönüştürülebilir.

> [!IMPORTANT]
> Loglanan alanların hiçbiri kişisel veri içermez. Gövde, görsel, malzeme adı,
> sorgu dizesi ve ham prompt **loglanmaz**; bu `RequestLoggingTest` ile
> sabitlenmiştir.

## Bütçe alarmı kurulumu

> Bu adımlar ürün sahibinin Google Cloud hesabında yapılır.

Gemini doğrudan para harcayan tek bileşendir; alarm önce oraya kurulur.

```bash
# Değişkenler
PROJECT_ID="fridge-wizard"
BILLING_ACCOUNT="XXXXXX-XXXXXX-XXXXXX"

# 1) Bildirim kanalı (e-posta)
gcloud alpha monitoring channels create \
  --display-name="Fridge Wizard bütçe uyarısı" \
  --type=email \
  --channel-labels=email_address=asircan001@gmail.com \
  --project="$PROJECT_ID"

# 2) Aylık bütçe + eşik alarmları
#    %50 ve %90 uyarı, %100 ve tahmini %100 kritik.
gcloud billing budgets create \
  --billing-account="$BILLING_ACCOUNT" \
  --display-name="Fridge Wizard aylık" \
  --budget-amount=20USD \
  --threshold-rule=percent=0.5 \
  --threshold-rule=percent=0.9 \
  --threshold-rule=percent=1.0 \
  --threshold-rule=percent=1.0,basis=forecasted-spend
```

**Neden 20 USD:** kullanıcısı olmayan bir uygulamada bu tutar aşılıyorsa ya
kota delinmiştir ya da bir döngü LLM'i sürekli çağırıyordur. Alarm bir gider
tahmini değil, **anormallik dedektörü**; kullanıcı sayısı arttıkça yükseltilir.

### Log tabanlı maliyet metriği

```bash
gcloud logging metrics create llm_estimated_cost_usd \
  --description="LLM çağrısı başına tahmini maliyet (USD)" \
  --log-filter='jsonPayload.llmEstimatedCostUsd!=""' \
  --value-extractor='EXTRACT(jsonPayload.llmEstimatedCostUsd)' \
  --project="$PROJECT_ID"

# Onarım oranı: yükselmesi maliyeti ikiye katlar (issue #2 repair/retry akışı)
gcloud logging metrics create llm_repair_rate \
  --description="Onarım denemesi gerektiren LLM çağrıları" \
  --log-filter='jsonPayload.llmAttempt="2"' \
  --project="$PROJECT_ID"
```

### Tanıma sonucu dağılımı — ön kapı kararının girdisi

```bash
gcloud logging metrics create recognition_no_food \
  --description="Gıda içermeyen fotoğraf oranı (cihaz üstü ön kapının üst sınırı)" \
  --log-filter='jsonPayload.recognitionOutcome="no-food"' \
  --project="$PROJECT_ID"

gcloud logging metrics create recognition_total \
  --description="Toplam tanıma çağrısı" \
  --log-filter='jsonPayload.recognitionOutcome!=""' \
  --project="$PROJECT_ID"
```

**Bu iki sayaç issue #108'in kabul ölçütünü besliyor.** Issue, cihaz üstü ML Kit
ön kapısının *"değeri ölçülmeden kabul edilmemeli"* diyor: kaç çağrı gerçekten
engellenirdi? Oran düşükse eklenen APK boyutu ve karmaşıklık kendini ödemiyor
demektir ve **katmanı hiç eklememek de geçerli bir sonuçtur.**

> [!IMPORTANT]
> Oran yalnız `no-food` üzerinden okunur. `unclear` fotoğrafta gıda **vardır**,
> yalnız ayırt edilememiştir (bulanık, karanlık, uzak); cihaz üstü bir ön kapı
> onu keserse kullanıcının gerçek isteğini reddeder. `no-food + unclear`
> toplamı, ön kapının değerini olduğundan büyük gösterir.

Karar için pratik bir okuma: `recognition_no_food / recognition_total` oranı
**anlamlı bir kullanıcı hacminde** ölçülür. Oran düşükse ön kapı, engellediği
çağrıdan daha pahalıdır.

### p95 gecikme metriği

```bash
gcloud logging metrics create bff_request_duration_ms \
  --description="İstek gecikmesi (ms)" \
  --log-filter='jsonPayload.durationMs!="" AND jsonPayload.path=~"^/api/v1/"' \
  --value-extractor='EXTRACT(jsonPayload.durationMs)' \
  --project="$PROJECT_ID"
```

Birleşik metrik tüm uçları tek bir p95'te toplar ve **yavaş ucu hızlı ucun
içinde gizler**. Kapı eşiği uç bazında verildiği için iki uç ayrıca ölçülür
(20 Kasım 2026 konsey kararı, issue #238):

```bash
gcloud logging metrics create bff_generate_duration_ms \
  --description="Tarif üretme ucu gecikmesi (ms)" \
  --log-filter='jsonPayload.durationMs!="" AND jsonPayload.path="/api/v1/recipes/generate"' \
  --value-extractor='EXTRACT(jsonPayload.durationMs)' \
  --project="$PROJECT_ID"

gcloud logging metrics create bff_recognize_duration_ms \
  --description="Malzeme tanıma ucu gecikmesi (ms)" \
  --log-filter='jsonPayload.durationMs!="" AND jsonPayload.path="/api/v1/ingredients/recognize"' \
  --value-extractor='EXTRACT(jsonPayload.durationMs)' \
  --project="$PROJECT_ID"
```

Cloud Monitoring'de her metrik üzerinden `ALIGN_PERCENTILE_95` ile p95 grafiği
kurulur. ADR-0009'da kabul edilen soğuk başlangıç riski buradan izlenir: p95
hedefi tutmazsa `min-instances` artırılır.

### Uç bazlı p95 eşikleri

| Uç | v1.0 kapısı | Alarm / uzun vadeli hedef | Dayanak |
|---|---:|---:|---|
| `/api/v1/recipes/generate` | < 15 sn | < 8 sn | Son ölçüm p95 27,5 sn (ücretsiz katman, yapılandırılmış JSON + onarım turu). 15 sn, `LLM_THINKING_BUDGET=0` ve aşamalı ilerleme arayüzü varsayımıyla ölçümün yaklaşık yarısı |
| `/api/v1/ingredients/recognize` | < 20 sn (öneri) | — | En pahalı ve en yavaş uç; bugün gerçek p95 yok. Eşik ilk staging ölçümüyle doğrulanır, ölçüm yoksa "kesin" sayılmaz |

Canlı eval raporları (`backend/build/reports/ai-eval/report.md` ve
`recognition-report.md`) p95 gecikmeyi bu eşiklerle karşılaştırır; sabitler
`RolloutLatencyThresholds` içindedir ve `docs/rollout-izleme.md` ile
`RolloutLatencyThresholdsTest` üzerinden bağlıdır.

> [!WARNING]
> `LLM_THINKING_BUDGET` ayarı PR #229 ile 22 Kas 2026'da `develop`'a girdi;
> 15 sn kapısı, **ücretli anahtarla** `LLM_THINKING_BUDGET=0` eval ölçümü
> alınıp raporun "Rollout eşikleriyle karşılaştırma" bölümüne bakılana kadar
> **varsayımdır**.

**`recognize` uyarı politikası:** 1 saatlik pencerede `ALIGN_PERCENTILE_95`
ile okunur; p95 **30 dakika boyunca** 20 sn üstünde kalırsa uyarı üretilir.
Politika iki ayrı sorunu ayırır:

1. **Soğuk başlangıç** — uyarı yalnız trafiğin ilk dakikalarında çalıyorsa
   `min-instances` artırılır (ADR-0009).
2. **Sürekli yavaşlık** — uyarı pencere boyunca sürüyorsa görsel boyutu,
   model ve tanıma prompt'u gözden geçirilir; ikinci ardışık pencerede de
   aşılırsa rollout kapısı **kırmızıdır**, eşik yükseltilmez.

Eşik ölçümle revize edilirse yeni sayı, ölçüm tarihi ve gerekçesi bu tabloya
yazılır. Sessizce değiştirilmiş bir eşik, hiç eşik olmamasıyla aynıdır.

### Zaman aşımı bütçesi (issue #232)

İstemci OkHttp (`60 sn`), Cloud Run (`--timeout 60s`) ve BFF → Gemini çağrıları
aynı zincirde hizalanmıştır (`LlmTimeoutBudget`):

| Halka | Değer | Amaç |
|---|---:|---|
| Cloud Run / OkHttp istek sınırı | 60 sn | Üst sınır |
| Toplam LLM son tarihi (`TOTAL_REQUEST_DEADLINE_MILLIS`) | 50 sn | İlk çağrı + 5xx yeniden denemeleri + onarım turu toplamı; 504 yanıtı için 10 sn pay |
| Tek deneme üst sınırı (`SINGLE_ATTEMPT_MAX_TIMEOUT_MILLIS`) | 30 sn | Eski p95'in (27,5 sn) altında kalmadan takılı çağrıyı keser; her deneme `min(30 sn, kalan)` |
| Yeni deneme/onarım asgari kalan süresi | 5 sn | Yetmiyorsa yeni çağrı başlamaz, `UPSTREAM_TIMEOUT` (504) döner |

Değerler zincir hizalamasına dayanır (eski ölçüm p95 27,5 sn, `n=8`, 1 başarılı
vaka; 19 Kasım koşusunda 13/13 hata); issue #11'deki ücretli eval ölçümüyle
yeniden ayarlanacaktır.

## Yerel performans ölçümü

`qa/load-test.sh` bağımlılık gerektirmez (yalnız `curl`); servisi yerelde
ayağa kaldırıp p50/p95/p99 hesaplar.

```bash
# 1. Servisi başlat (deterministik üretici — LLM anahtarı verilmez)
AUTH_MODE=shared-key FRIDGE_WIZARD_API_KEY=yerel-test-anahtari \
  ./gradlew :backend:run

# 2. Başka bir kabukta
./qa/load-test.sh
```

Ölçüm sonuçları `TEST_LOG.md`'ye işlenir.

> [!NOTE]
> Yerel ölçüm **ağ ve soğuk başlangıç içermez**; alt sınırı verir. Gerçek p95
> staging'de, Cloud Run üzerinde ölçülmelidir (issue #1 kabul ölçütü). Yerel
> sayı, uygulama kodunun kendi payını gösterir ve regresyon yakalamak için
> yeterlidir.

## Uyarı eşikleri

| Sinyal | Eşik | Anlamı |
|---|---|---|
| Aylık harcama | %50 / %90 / %100 | Bütçe anormalliği |
| `llm_repair_rate` | > %20 | Prompt veya şema bozulmuş; maliyet ikiye katlanıyor |
| 5xx oranı | > %1 | Servis hatası |
| 429 oranı | > %5 | Kota çok dar ya da saldırı altında |
| `/health` → `quotaMode` | `shared` dışında bir değer | Kota örnek başına uygulanıyor; yatay ölçeklemede etkin kota örnek sayısıyla çarpılır (issue #82, [backend-quota.md](backend-quota.md)) |
| p95 (`/api/v1/recipes/generate`) | > 15 sn kapı, > 8 sn alarm | Kapı: model + soğuk başlangıç v1.0 için kabul edilemez. Alarm: uzun vadeli hedef aşıldı |
| p95 (`/api/v1/ingredients/recognize`) | > 20 sn, 30 dakika | Tanıma yavaş; soğuk başlangıç mı sürekli mi ayrılır (yukarıdaki politika) |

## Kontrol listesi (ürün sahibi)

- [ ] Cloud projesi oluşturuldu, faturalandırma bağlandı
- [ ] Bütçe + 4 eşik alarmı kuruldu, e-posta kanalı doğrulandı
- [ ] Log tabanlı metrikler oluşturuldu (`llm_estimated_cost_usd`,
      `llm_repair_rate`, `bff_request_duration_ms`,
      `bff_generate_duration_ms`, `bff_recognize_duration_ms`)
- [ ] p95 ve 5xx için uyarı politikaları tanımlandı (`generate` 8/15 sn,
      `recognize` 20 sn)
- [ ] `LLM_PRICE_INPUT_PER_MTOK` / `LLM_PRICE_OUTPUT_PER_MTOK` güncel fiyat
      tablosuna göre ayarlandı
- [ ] Staging'de gerçek p95 ölçüldü ve `TEST_LOG.md`'ye işlendi
- [ ] Kota sayacı Redis'i sağlandı; `/health` → `quotaMode: shared`
      ([backend-quota.md](backend-quota.md))
