# Issue #1 + #7 — Güvenli üretim backend'i ve istemci ortam yapılandırması

> **İki issue birlikte anlam kazanıyor.** #1 sunucu ayağı, #7 istemci ayağı.
> Dallar üst üste: `feature/7-...` → `feature/1-...` → `develop`.

## Issue #7 — İstemci ortam yapılandırması (tamamlandı 8 Ağu 2026)

| Kapsam maddesi | Durum | Nerede |
|---|---|---|
| Ortam modeli kararı + ADR | ✅ | ADR-0010; `staging` build type (`initWith(release)`) |
| Üretim URL + `USE_REMOTE_RECIPES` geçişi | ✅ | Adres `local.properties`/env'den; bayrak adresin varlığından türüyor |
| İstemci kimlik akışı (token, `Authorization`, 401) | ✅ | `AccessTokenManager`, `AuthHeaderInterceptor`, `AccessTokenAuthenticator` |
| Certificate pinning değerlendirmesi ve **karar** | ✅ | ADR-0010 Karar 4 — bilinçli ertelendi, issue #37'ye |
| Timeout/retry bütçeleri | ✅ | read 30 sn → 60 sn (LLM çağrısı); retry bütçesi korundu |
| Cleartext release'te kapalı regresyonu | ✅ | `ManifestSecurityTest` + release APK'da ampirik doğrulandı |
| Staging'e karşı uçtan uca duman testi | ⬜ **Bloke** | BFF dağıtılmadı; staging ayağa kalkınca `assembleStaging` ile koşulacak |

**Kabul ölçütleri:**

| Ölçüt | Durum |
|---|---|
| Debug/staging/release tek yerden yönetilir | ✅ ADR-0010 |
| Release APK'da mock anahtarı / staging URL'si / sır yok | ✅ **Ampirik doğrulandı** — APK içinde `dev-mock-key` ve staging izi yok, `usesCleartextTraffic=false` |
| Gerçek backend'e karşı uçtan uca akış | ⬜ Bloke (dağıtım bekliyor) |

**Not — lisans guard'ı devreye girdi:** Play Integrity üç Google tescilli
lisans getirdi ve issue #19'da kurulan guard build'i kırdı. Değerlendirilip
**kütüphane bazında** (lisans bazında değil) izin verildi; gerekçe
`docs/licenses.md`'de. Aynı lisansla gelen yeni bir bağımlılık yine kıracak.

---

# Issue #1 — Güvenli üretim backend'i (BFF) — çalışma planı

> Bu dosya oturumlar arası **devam noktası**dır. Her faz bitince kutusu
> işaretlenir ve "Durum notu" bölümü güncellenir. Yeni oturumda önce bu dosya
> okunur, sonra `git log --oneline develop..HEAD` ile nerede kalındığı görülür.
>
> Dal: `feature/1-bff-kimlik-dogrulama` · Hedef: `develop` · Issue: #1

## Mevcut durum tespiti (8 Ağu 2026)

Issue #1'in kapsamının yaklaşık yarısı ADR-0006 ve issue #2 ile **zaten
yapılmış**. Kalanlar aşağıda.

| # | Issue #1 kapsam maddesi | Durum | Nerede |
|---|---|---|---|
| 1 | Backend teknoloji kararı + ADR | ✅ Hazır | `docs/adr/0006-*.md` |
| 2 | Endpoint'ler + kontrat paritesi | ✅ Hazır | `Routing.kt`, `ContractParityTest` |
| 3 | Kimlik doğrulama modeli | ✅ Hazır | ADR-0008; `security/AccessToken.kt`, `PlayIntegrityVerifier.kt` |
| 4 | Rate limit (429 + `Retry-After`) + quota | ✅ Hazır | `RateLimiter.kt` (IP + kimlik) |
| 5 | Secret yönetimi + rotation prosedürü | ✅ Hazır | `docs/backend-secrets.md` |
| 6 | Payload limitleri (413/415) + doğrulama | ✅ Hazır | `Routing.kt` |
| 7 | Staging + production ortamı, deploy hedefi | ✅ Hazır | ADR-0009, `backend/Dockerfile`, `backend-deploy.yml` |
| 8 | Yapılandırılmış loglama | ✅ Hazır | `RequestContext.kt`, `logback.xml` |
| 9 | Bütçe alarmı ve izleme | ✅ Hazır (kurulum ürün sahibinde) | `LlmCostReporter.kt`, `docs/backend-monitoring.md` |
| 10 | OpenAPI sözleşme dokümantasyonu | ✅ Hazır | `docs/api/openapi.yaml` + `OpenApiContractTest` |

### Kabul ölçütleri

| Ölçüt | Durum |
|---|---|
| TestSprite kontrat planı gerçek backend'e karşı yeşil | 🟡 `ContractParityTest` aynı senaryoları yerelde koşuyor ve değişmeden geçiyor. Gerçek servise karşı koşu **dağıtımdan sonra** yapılabilir. |
| APK/source/log'da üretim sırrı yok | ✅ gitleaks CI'da; ayrıca `RequestLoggingTest` API anahtarının, gövdenin ve sorgu dizesinin log'a düşmediğini sabitliyor |
| 401/403/429/413/415 ↔ istemci `AppError` eşlemesi | ✅ Yeni kodların hepsi 401/403 aralığında tutuldu; `ApiErrorMapper` **değişmedi** ve istemci testleri regresyonsuz |
| p95 gecikme + istek başı maliyet ölçülür ve raporlanır | 🟡 Yerel p95 = **6 ms** ölçüldü ve `TEST_LOG.md`'ye işlendi; maliyet `LlmCostReporter` ile her çağrıda raporlanıyor. Gerçek p95 staging'de ölçülecek (LLM + ağ + soğuk başlangıç dahil). |

---

## Fazlar

Her faz **tek başına merge edilebilir** olacak şekilde ayrıldı; oturum yarıda
kesilirse yarım iş kalmaz.

### ✅ Faz A — Kimlik doğrulama: Play Integrity + kısa ömürlü token

ADR-0006 Karar 4'ün uygulanması. Kapsam maddesi 3. **Tamamlandı 8 Ağu 2026.**

- [x] `IntegrityVerifier` arayüzü + iki uygulama:
      `PlayIntegrityVerifier` (gerçek, Google Play Integrity API) ve
      `PermissiveIntegrityVerifier` (yerel geliştirme/kontrat testi)
- [x] `POST /api/v1/auth/token` — bütünlük belirteci al, doğrula, kısa ömürlü
      token dön (`expiresInSeconds`, cihaz bazlı `subject`)
- [x] Token imzalama: HMAC-SHA256, sır `AUTH_TOKEN_SECRET` env'den; TTL
      yapılandırılabilir (varsayılan 15 dk)
- [x] `Authorization: Bearer <token>` doğrulaması korumalı rotalarda
- [x] **Geriye uyum:** `X-API-Key` yolu `AUTH_MODE=shared-key` ile açık kalır
- [x] Kota, token'daki cihaz kimliğine bağlanır (IP kotası korunur);
      `/auth/token` de kotaya tabi
- [x] Yeni hata kodları 401/403 aralığında — istemci `ApiErrorMapper`
      değişikliği gerekmiyor
- [x] ADR-0008 yazıldı
- [x] Testler: `AccessTokenServiceTest` (10), `PlayIntegrityVerifierTest` (10),
      `AuthTokenFlowTest` (9) — **110 backend testi yeşil**

**Eklenen dosyalar:** `security/AccessToken.kt`, `security/IntegrityVerifier.kt`,
`security/PlayIntegrityVerifier.kt`, `security/AccessTokenProvider.kt`,
`contract/AuthDtos.kt`, `docs/adr/0008-*.md`

**Not:** `AuthTokenResponse.tokenType` alanına `@EncodeDefault` gerekti —
kotlinx.serialization varsayılan değerleri atlıyor ve alan yanıttan tamamen
düşüyordu. Global `encodeDefaults` açmak diğer DTO'ların tel biçimini
değiştirip mock fikstürüyle pariteyi bozardı.

### ✅ Faz B — Yapılandırılmış loglama + request ID

Kapsam maddesi 8. **Tamamlandı 8 Ağu 2026.**

- [x] JSON log çıktısı (logback `JsonEncoder`, yerleşik — yeni bağımlılık yok);
      yerel okunabilir çıktı için `logback-dev.xml`
- [x] `X-Request-Id` üretimi/propagasyonu, MDC, yanıt başlığı; gelen değer
      temizlenir ve 64 karakterle sınırlanır (log enjeksiyonu)
- [x] PII sızmadığını doğrulayan testler (gövde, malzeme adı, API anahtarı,
      sorgu dizesi)
- [x] `durationMs` ve `status` her satırda — Faz G.nin p95 girdisi

**Not:** Ktor `CallLogging` kaldırıldı. `mdc { }` blokları çağrı **başında**
değerlendirildiği için durum kodu ve gecikme MDC.ye boş düşüyordu; erişim satırı
artık `ResponseSent` kancasında tek yerden yazılıyor.

### ✅ Faz C — OpenAPI sözleşme dokümantasyonu

Kapsam maddesi 10.

- [x] `docs/api/openapi.yaml` — üç endpoint + auth + tüm hata kodları
- [x] Kontrat testiyle senkron kalmasını sağlayan kontrol (şema ↔ test)
- [x] README'den bağlantı

### ✅ Faz D — Secret yönetimi ve rotasyon prosedürü

Kapsam maddesi 5.

- [x] `docs/backend-secrets.md` — hangi sır nerede, kim erişir, nasıl döndürülür
- [x] Rotasyon adımları: LLM anahtarı, `AUTH_TOKEN_SECRET`, `FRIDGE_WIZARD_API_KEY`
- [x] Sızıntı durumunda müdahale sırası
- [x] `.gitignore` + gitleaks kapsamının yeni sırları içerdiğinin doğrulanması

### ✅ Faz E — Deploy hedefi kararı, staging + production

Kapsam maddesi 7. **Kullanıcı kararı ve hesabı gerekir.**

- [x] ADR-0009 — hosting seçimi (öneri: Cloud Run; gerekçe ADR-0006 Karar 5'teki
      tabloya dayanır)
- [x] `backend/Dockerfile` — dağıtılabilir imaj
- [x] `.github/workflows/backend-deploy.yml` — staging + production ayrımı
- [x] Ortam değişkeni matrisi (staging/prod) ve secret bağlama
- [x] Sağlık kontrolü + hazır-olma (readiness) davranışı

### ✅ Faz F — Bütçe alarmı ve izleme

Kapsam maddesi 9. **Kullanıcı hesabı gerekir.**

- [x] LLM çağrısı başına token sayacı ve maliyet tahmini (yapılandırılmış logda)
- [x] Bütçe alarmı kurulum prosedürü (`gcloud` komutlarıyla, belgede)
- [x] Anormal kullanım için uyarı eşiği

### ✅ Faz G — p95 gecikme ve istek başı maliyet raporu

Kabul ölçütü 4.

- [x] Yük testi betiği (`qa/` altında, bağımlılık eklemeden)
- [x] p95/p99 ölçümü ve `TEST_LOG.md`'ye rapor
- [x] İstek başı maliyet hesabı ve raporu

---

## Kullanıcının yapması gerekenler (ben yapamam)

Bu adımlar hesap/erişim gerektiriyor; kod tarafı hazır olacak, düğmeye
kullanıcı basacak.

| Konu | Ne gerekiyor | Hangi faz |
|---|---|---|
| Play Integrity | Play Console → uygulama → Integrity API etkinleştirme; Google Cloud projesi ve servis hesabı | A (gerçek doğrulayıcı), E |
| Hosting | Bulut sağlayıcı hesabı + ödeme yöntemi; proje/servis oluşturma | E |
| Kota sayacı Redis'i | Redis örneği (Memorystore ya da yönetilen bir sağlayıcı) + `QUOTA_REDIS_URL` / `QUOTA_KEY_SALT` secret'ları. Sağlanmadıkça dağıtım `max-instances=1` ile çıkar (ADR-0018, `docs/backend-quota.md`) | E |
| LLM anahtarı | Üretim Gemini anahtarı ve kota ayarı | E |
| Bütçe alarmı | Cloud Billing bütçesi + bildirim kanalı | F |

---

## Durum notu

**Son güncelleme:** 8 Ağustos 2026 — **A–G fazlarının tamamı kod ve belge
tarafında bitti.** 130 backend testi yeşil; istemci tarafı regresyonsuz.

**Şu an nerede:** Kod işi bitti. Kalan tek şey **sağlama (provisioning)** —
Google Cloud hesabında yapılacak ve benim erişimim yok.

### Kalan iş: ürün sahibi tarafından yapılacaklar

Sırayla; her adım bir öncekine bağlı.

1. **Google Cloud projesi** oluştur, faturalandırmayı bağla.
2. **Play Integrity API**'yi etkinleştir (Play Console → uygulama → Integrity).
3. **Servis hesabı** oluştur, `playintegrity` kapsamı ver, JSON anahtar indir.
4. **Artifact Registry** deposu aç (`fridge-wizard`).
5. **Workload Identity Federation** kur (GitHub Actions → GCP; uzun ömürlü
   anahtar secret'ta tutulmasın).
6. **GitHub secrets**'ı doldur — liste `.github/workflows/backend-deploy.yml`
   başında.
7. **Bütçe alarmı** kur — `gcloud` komutları `docs/backend-monitoring.md`'de.
8. `workflow_dispatch` ile **staging'e dağıt**; iki smoke test otomatik koşar.
9. **Staging'de gerçek p95'i ölç** (`BASE_URL=... ./qa/load-test.sh`) ve
   `TEST_LOG.md`'ye işle — issue #1'in son kabul ölçütü orada kapanır.
10. Play Integrity'nin canlı API ile ilk temasını staging'de doğrula.

**Bilinen riskler / açık kalanlar:**
- **Gerçek Play Integrity çağrısı canlı API'ye karşı koşulmadı.** Karar
  mantığının tamamı MockEngine ile test edildi; Google'ın gerçek yanıt
  biçimiyle ilk temas staging'de olacak.
- **Dockerfile imajı derlenmedi** (Docker Desktop çalışmıyordu). Dayandığı
  `installDist` çıktısı doğrulandı; imaj ilk deploy koşusunda sınanacak.
- ~~**Kota bellek içi ve örneğe özgü.**~~ **Çözüldü (15 Ağustos 2026, issue
  #82):** sayaç Redis'e taşındı, ADR-0018. Geriye yalnız **sağlama** kaldı:
  bir Redis örneği ve `QUOTA_REDIS_URL` / `QUOTA_KEY_SALT` secret'ları.
  Bunlar tanımlanana kadar dağıtım bilinçli olarak `max-instances=1` ile
  çıkar — paylaşılan sayaç yoksa yatay ölçekleme kotayı çarpar.
- **İstemci ayağı issue #7'de:** uygulamanın Play Integrity belirteci alıp
  `Authorization: Bearer` göndermesi bu issue'nun kapsamı dışında. Bugün
  istemci hâlâ `X-API-Key` gönderiyor; `integrity-token` moduna geçiş
  #7 tamamlanmadan yapılamaz.
- Soğuk başlangıç riski ADR-0009'da kabul edildi; p95 ölçümü tutmazsa
  `min-instances` artırılır.
