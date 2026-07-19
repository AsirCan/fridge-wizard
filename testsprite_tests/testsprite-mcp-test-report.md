# TestSprite AI Testing Report (MCP) — Koşu №2 (Konsolide)

---

## 1️⃣ Document Metadata

- **Project Name:** BuzdolabiSihirbazi
- **Date:** 2026-07-16
- **Prepared by:** TestSprite AI + QA/dev asistanı (konsolide analiz)
- **Test surface:** QA contract mock backend `qa/mock-backend/server.mjs` (Node 26, port 8090) — Faz 4 API kontratının deterministik temsili
- **Scope:** Koşu №1'deki 10 kontrat senaryosu (regresyon) + 3 yeni senaryo (TR birim normalizasyonu, timeout simülasyonu, bozuk AI yanıtı)
- **Alt koşular:** ①13 test (tam plan) → ②5 test (başarısızların yeniden koşusu, sunucu düzeltmeleri sonrası) → ③1 test (TC009 final)

---

## 2️⃣ Requirement Validation Summary

### Requirement R1 — Servis sağlığı ve yönlendirme

| Test | Sonuç | Analiz |
|---|---|---|
| TC001 gethealthendpoint | ✅ Passed | `/health` 200 + servis kimliği + şema sürümü; kimlik doğrulamasız erişilebilir. |
| TC010 contenttype/method | ✅ Passed (②) | 415/400/405/404 kodları doğru. ①'deki başarısızlık tünel proxy kopmasıydı; sunucu düzeltmesi sonrası geçti. |

### Requirement R2 — Tarif üretim kontratı

| Test | Sonuç | Analiz |
|---|---|---|
| TC002 valid request | ✅ Passed | Şema bütünlüğü, TR/EN lokalizasyon, `totalTimeMinutes = prep + cook`. |
| TC003 400 doğrulama kodları | ✅ Passed | 8 ayrı `ValidationCode` birebir. |
| TC011 **TR birim normalizasyonu (YENİ)** | ✅ Passed | `bardak`, `yemek kaşığı`, `diş`, `adet`… kabul; yanıt her zaman kanonik birim; `kutu` → 400 UNKNOWN_UNIT. Koşu №1'in ana QA bulgusu kapatıldı. |
| TC012 **timeout simülasyonu (YENİ)** | ✅ Passed (②) | `X-Debug-Simulate: timeout` → ~2 sn bekletme + 504 UPSTREAM_TIMEOUT (süre `X-Debug-Simulate-Timeout-Ms` ile ayarlanabilir). |
| TC013 **bozuk AI yanıtı (YENİ)** | ✅ Passed (②) | `X-Debug-Simulate: malformed-response` → 200 + sözdizimi bozuk JSON; istemcinin `InvalidResponse` eşlemesini test etmeye hazır. |

### Requirement R3 — Malzeme tanıma kontratı

| Test | Sonuç | Analiz |
|---|---|---|
| TC006 valid image | ✅ Passed | Güven skorları + `lowConfidence` bayrağı + `imageRetention: not-stored`. |
| TC007 MISSING_IMAGE / INVALID_BASE64 | ✅ Passed (②) | Boş/geçersiz base64 → doğru 400 kodları. ①'deki hata tünel tıkanmasıydı. |
| TC009 4MB → 413 | ⚠️ **Bulutta geçemedi — yerelde doğrulandı** | Üç denemede de tünel (proxy.tun.testsprite.com) ~5,6–6MB upload'ı taşıyamadı (send/read timeout). Kontrat davranışı yerelde iki bağımsız çalıştırmada kanıtlandı: 6MB gövde → `413 {"error":{"code":"PAYLOAD_TOO_LARGE"...}}` okunabilir yanıt. Ayrıntı: Key Gaps №2. |

### Requirement R4 — Güvenlik: kimlik doğrulama ve hız sınırı

| Test | Sonuç | Analiz |
|---|---|---|
| TC004 recipes auth | ✅ Passed | 401 MISSING_API_KEY / 403 INVALID_API_KEY. |
| TC008 recognize auth | ✅ Passed | Aynı kurallar tanıma ucunda. |
| TC005 rate limit | ✅ Passed | Deterministik 429 + `Retry-After: 30`. |

---

## 3️⃣ Coverage & Matching Metrics

- **Bulut sonucu:** 12/13 geçti (%92,3)
- **Etkin kontrat kapsaması:** 13/13 — TC009 davranışı yerel doğrulamayla kanıtlı (tünel bant genişliği kısıtı, kontrat hatası değil)
- **Koşu №1 → №2 regresyonu:** Önceki 10 senaryonun tamamı korunuyor; №1'in QA bulgusu (TR birimleri) bu koşuda test edilip kapatıldı.

| Requirement | Toplam | ✅ Bulut | ⚠️ Yerel doğrulama |
|---|---:|---:|---:|
| R1 Sağlık/yönlendirme | 2 | 2 | 0 |
| R2 Tarif üretimi | 5 | 5 | 0 |
| R3 Malzeme tanıma | 3 | 2 | 1 (TC009) |
| R4 Güvenlik | 3 | 3 | 0 |

---

## 4️⃣ Key Gaps / Risks

1. **[Kapatıldı — koşu içinde bulunan gerçek sunucu hatası]** Mock, akış limiti aşımında `req.destroy()` çağırıyordu; istemci upload bitmeden bağlantı koptuğu için 413 yanıtı okunamıyordu ("Connection aborted"). Düzeltme: oversized gövde **drain** edilip okunabilir 413 dönülüyor (nginx davranışı). Bu bulgu Faz 4 gerçek backend'i için de tasarım gereksinimi olarak not edildi: ingress katmanı büyük gövdeleri bağlantıyı koparmadan reddetmeli.
2. **[Altyapı kısıtı]** TestSprite tünel proxy'si çok-MB gövdeleri güvenilir taşıyamıyor (①'de 12 sn'lik bekletmeler tüneli tıkadı — simülasyon süresi 2 sn'ye indirildi; ③'te saf bant genişliği yetmedi). Büyük payload senaryoları bundan sonra yerel koşuda doğrulanacak; TestSprite planında TC009 "yerel doğrulama" etiketiyle tutuluyor.
3. **[Açık risk — Faz 4]** Bu koşu kontratı doğrular; gerçek Gemini entegrasyonu, gerçek rate limiter ve prompt-injection guardrail'leri gerçek backend geldiğinde aynı planla yeniden koşulmalı.
4. **Kredi kullanımı:** Koşu №2 toplam 19 test yürütmesi (13+5+1); Starter plan bakiyesi yeterli (~494 kalan).

---

**Dashboard bağlantıları:** her testin satırındaki görselleştirme linkleri `tmp/raw_report.md` geçmiş sürümlerinde ve TestSprite panosunda mevcuttur.
