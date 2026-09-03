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

Cloud Monitoring'de bu metrik üzerinden `ALIGN_PERCENTILE_95` ile p95 grafiği
kurulur. ADR-0009'da kabul edilen soğuk başlangıç riski buradan izlenir:
p95 hedefi tutmazsa `min-instances` artırılır.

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
| p95 (`/api/v1/recipes/generate`) | > 8 sn | Model veya soğuk başlangıç sorunu |

## Kontrol listesi (ürün sahibi)

- [ ] Cloud projesi oluşturuldu, faturalandırma bağlandı
- [ ] Bütçe + 4 eşik alarmı kuruldu, e-posta kanalı doğrulandı
- [ ] Log tabanlı metrikler oluşturuldu (`llm_estimated_cost_usd`,
      `llm_repair_rate`, `bff_request_duration_ms`)
- [ ] p95 ve 5xx için uyarı politikaları tanımlandı
- [ ] `LLM_PRICE_INPUT_PER_MTOK` / `LLM_PRICE_OUTPUT_PER_MTOK` güncel fiyat
      tablosuna göre ayarlandı
- [ ] Staging'de gerçek p95 ölçüldü ve `TEST_LOG.md`'ye işlendi
- [ ] Kota sayacı Redis'i sağlandı; `/health` → `quotaMode: shared`
      ([backend-quota.md](backend-quota.md))
