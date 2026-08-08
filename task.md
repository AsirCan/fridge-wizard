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
| 3 | **Kimlik doğrulama modeli** | ⬜ Eksik | Statik `X-API-Key` var; ADR-0006 Karar 4'ün Play Integrity + kısa ömürlü token modeli uygulanmadı |
| 4 | Rate limit (429 + `Retry-After`) + quota | ✅ Hazır | `RateLimiter.kt` (IP + kimlik) |
| 5 | **Secret yönetimi + rotation prosedürü** | ⬜ Eksik | Env var okuma var, rotasyon belgesi yok |
| 6 | Payload limitleri (413/415) + doğrulama | ✅ Hazır | `Routing.kt` |
| 7 | **Staging + production ortamı, deploy hedefi** | ⬜ Eksik | ADR-0006 Karar 5 bilinçli olarak ertelenmiş |
| 8 | **Yapılandırılmış loglama** | ⬜ Eksik | Düz metin format, request ID yok |
| 9 | **Bütçe alarmı ve izleme** | ⬜ Eksik | — |
| 10 | **OpenAPI sözleşme dokümantasyonu** | ⬜ Eksik | — |

### Kabul ölçütleri

| Ölçüt | Durum |
|---|---|
| TestSprite kontrat planı gerçek backend'e karşı yeşil | ⬜ `ContractParityTest` var; TestSprite koşusu tekrarlanmalı |
| APK/source/log'da üretim sırrı yok | ✅ gitleaks CI'da; yeni sırlar da kapsama alınacak |
| 401/403/429/413/415 ↔ istemci `AppError` eşlemesi | ⬜ Doğrulanacak (`ApiErrorMapper.kt`) |
| p95 gecikme + istek başı maliyet ölçülür ve raporlanır | ⬜ Eksik |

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

### ⬜ Faz B — Yapılandırılmış loglama + request ID

Kapsam maddesi 8.

- [ ] JSON log çıktısı (logback encoder), ortam değişkeniyle düz metne dönüş
- [ ] `X-Request-Id` üretimi/propagasyonu, MDC'ye yazılması, yanıt header'ı
- [ ] PII sızmadığını doğrulayan test (gövde, görsel, malzeme adı, prompt yok)
- [ ] Gecikme (ms) ve durum kodu her satırda — Faz G'nin p95 girdisi

### ⬜ Faz C — OpenAPI sözleşme dokümantasyonu

Kapsam maddesi 10.

- [ ] `docs/api/openapi.yaml` — üç endpoint + auth + tüm hata kodları
- [ ] Kontrat testiyle senkron kalmasını sağlayan kontrol (şema ↔ test)
- [ ] README'den bağlantı

### ⬜ Faz D — Secret yönetimi ve rotasyon prosedürü

Kapsam maddesi 5.

- [ ] `docs/backend-secrets.md` — hangi sır nerede, kim erişir, nasıl döndürülür
- [ ] Rotasyon adımları: LLM anahtarı, `AUTH_TOKEN_SECRET`, `FRIDGE_WIZARD_API_KEY`
- [ ] Sızıntı durumunda müdahale sırası
- [ ] `.gitignore` + gitleaks kapsamının yeni sırları içerdiğinin doğrulanması

### ⬜ Faz E — Deploy hedefi kararı, staging + production

Kapsam maddesi 7. **Kullanıcı kararı ve hesabı gerekir.**

- [ ] ADR-0009 — hosting seçimi (öneri: Cloud Run; gerekçe ADR-0006 Karar 5'teki
      tabloya dayanır)
- [ ] `backend/Dockerfile` — dağıtılabilir imaj
- [ ] `.github/workflows/backend-deploy.yml` — staging + production ayrımı
- [ ] Ortam değişkeni matrisi (staging/prod) ve secret bağlama
- [ ] Sağlık kontrolü + hazır-olma (readiness) davranışı

### ⬜ Faz F — Bütçe alarmı ve izleme

Kapsam maddesi 9. **Kullanıcı hesabı gerekir.**

- [ ] LLM çağrısı başına token sayacı ve maliyet tahmini (yapılandırılmış logda)
- [ ] Bütçe alarmı kurulum prosedürü (`gcloud` komutlarıyla, belgede)
- [ ] Anormal kullanım için uyarı eşiği

### ⬜ Faz G — p95 gecikme ve istek başı maliyet raporu

Kabul ölçütü 4.

- [ ] Yük testi betiği (`qa/` altında, bağımlılık eklemeden)
- [ ] p95/p99 ölçümü ve `TEST_LOG.md`'ye rapor
- [ ] İstek başı maliyet hesabı ve raporu

---

## Kullanıcının yapması gerekenler (ben yapamam)

Bu adımlar hesap/erişim gerektiriyor; kod tarafı hazır olacak, düğmeye
kullanıcı basacak.

| Konu | Ne gerekiyor | Hangi faz |
|---|---|---|
| Play Integrity | Play Console → uygulama → Integrity API etkinleştirme; Google Cloud projesi ve servis hesabı | A (gerçek doğrulayıcı), E |
| Hosting | Bulut sağlayıcı hesabı + ödeme yöntemi; proje/servis oluşturma | E |
| LLM anahtarı | Üretim Gemini anahtarı ve kota ayarı | E |
| Bütçe alarmı | Cloud Billing bütçesi + bildirim kanalı | F |

---

## Durum notu

**Son güncelleme:** 8 Ağustos 2026 — **Faz A tamamlandı**, 110 backend testi yeşil.

**Şu an nerede:** Faz B — yapılandırılmış loglama + request ID.

**Sonraki adım:** JSON log çıktısı (logback encoder), `X-Request-Id`
üretimi/propagasyonu ve MDC'ye yazılması, gecikme (ms) alanı, PII sızmadığını
doğrulayan test.

**Bilinen riskler / kararlar:**
- Play Integrity'nin gerçek doğrulayıcısı Google API çağrısı yapar; kullanıcının
  hesabı olmadan uçtan uca koşulamaz. Bu yüzden doğrulayıcı **arayüz** olarak
  soyutlanıp yerel/test uygulaması ile birlikte gelecek; gerçek uygulama
  yapılandırmayla devreye girecek ve testleri sahte doğrulayıcıyla koşulacak.
- `X-API-Key` yolu **silinmeyecek**: QA mock fikstürü ve TestSprite kontrat
  planı ona bağlı (ADR-0006 Karar 1'in parite yükümlülüğü).
- Hosting kararı (Faz E) ADR-0006 Karar 5'i kapatır; para taahhüdü içerdiği
  için kullanıcı onayı alınacak.
