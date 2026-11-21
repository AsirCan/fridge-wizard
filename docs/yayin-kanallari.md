# Yayın Kanalları: Internal → Closed → Üretim

> Kuruluş: 2 Eylül 2026 (issue #17, ROADMAP §13 7.5).
> İzleme eşikleri ve Go/No-Go tablosu: [rollout-izleme.md](rollout-izleme.md).
> Araç kararı: [ADR-0020](adr/0020-cokme-anr-izleme-araci.md).
> İmzalama ve sürüm artışı: [release-signing.md](release-signing.md).
> Sertifika pinleri: [pin-rotasyon-runbook.md](pin-rotasyon-runbook.md).

Bu belge **sırayı** ve **kimin neye karar verdiğini** tanımlar. "Ne kadar
iyiyiz?" sorusunun cevabı `rollout-izleme.md`'de; burada "sonraki kanala nasıl
geçilir" var.

## Kanal zinciri

```text
  git tag v1.0.0
        │
        ▼
  Release workflow ──► imzalı AAB + APK + mapping.txt (GitHub Release)
        │
        ▼  (elle yükleme — Play Console)
  Internal testing ──► pre-launch report triage
        │
        ▼
  Closed testing ────► Play'in testçi/süre şartı + beta eşikleri
        │
        ▼
  Üretim: %5 → %20 → %50 → %100   (her adım arası ≥ 24 saat)
```

> [!IMPORTANT]
> Play Console'a yükleme **otomatik değildir ve bilinçli olarak öyle
> bırakılmıştır.** `release.yml` imzalı AAB'yi üretip GitHub Release'e koyar;
> oradan Play'e taşımak bir insan kararıdır. Otomatik yükleme, bir tag
> push'unun kullanıcıya ulaşan bir sürüm başlatması demek olurdu.

## Sürüm üretme (bu depoda otomatik)

```bash
git tag v1.0.0 && git push origin v1.0.0
```

Workflow sırayla: tag ↔ `versionName` tutarlılığı → unit test → lint →
`bundleRelease assembleRelease -PrequireReleaseSigning=true` → AAB/APK imza
doğrulaması → `mapping.txt` **private** artefakt → GitHub Release.

`mapping.txt` release'e **public asset olarak eklenmez**; Play Console'a elle
yüklenir. Sebebi ve indirme yolu `release-signing.md`'de.

## 1. Internal testing

**Amaç:** dağıtım zincirinin çalıştığını görmek. Ürünün iyi olup olmadığını
değil — o sonraki kanalın işi.

| Adım | Kim |
|---|---|
| AAB'yi Play Console → Internal testing'e yükle | Ürün sahibi |
| `mapping.txt`'i aynı sürüme yükle | Ürün sahibi |
| Test cihazına Play üzerinden kur (yan yükleme değil) | Ürün sahibi |
| Vitals doğrulama koşusu ([rollout-izleme.md](rollout-izleme.md)) | Ürün sahibi |
| Pre-launch report'u incele (aşağıda) | Ürün sahibi |

**Bu kanalda ilk kez doğrulanabilecek üç şey** — hiçbiri CI'da görülemez:

1. **Sertifika pinlemesinin NSC katmanı.** Bugüne kadar yalnız OkHttp
   pinleyicisi doğrulandı; ağ güvenlik yapılandırması (NSC) katmanı gerçek
   pinlenmiş bir konak gerektiriyor ve hiç çalıştırılmadı (issue #37 devir
   notu, ADR-0016). Pinler tanımlandıktan sonra cihazda tek bir başarılı istek
   bu boşluğu kapatır.
2. **Play App Signing zinciri.** Upload key ile imzalanan AAB'nin Play
   tarafından yeniden imzalanıp kurulabildiği.
3. **Android vitals'ın gerçekten veri topladığı** (ADR-0020).

> [!WARNING]
> **Sıra önemli:** gerçek bir `API_URL_PRODUCTION` secret'ı tanımlandığı anda,
> pinler tanımlanmadan yapılan release build **yapılandırma aşamasında
> kırılır** (en az iki pin, biri çevrimdışı yedek anahtar, geçerli biçim ve
> gelecek tarihli `expiration` — ADR-0016 Karar 2). Bu bir "sessizce pinsiz
> çıkarız" riski değil, "ilk release denemesi kırmızı döner" durumudur. Pin
> üretimi go-live listesinde **AAB dağıtımından önce** yer alır.

### Pre-launch report triage

Play, internal/closed kanala yüklenen sürümü gerçek cihazlarda otomatik
gezerek rapor üretir. Dört sekme, dört farklı sahip:

| Sekme | Ne yapılır | Bloklar mı |
|---|---|---|
| **Kararlılık (crash)** | Her çökme bir issue'ya dönüşür. Yeniden üretilebilirlik aranmaz — rapor cihaz ve Android sürümünü verir | **Evet** |
| **Erişilebilirlik** | Bulgular `ScreenA11yTest`'in kapsamıyla karşılaştırılır. Kapının **görmediği** bir bulgu varsa (issue #15'te açık kalan üç madde tam olarak bu alan) önce kapıya kural eklenir, sonra düzeltilir | Kritik olan bloklar |
| **Güvenlik** | Her bulgu [SECURITY.md](../SECURITY.md) sürecine girer; **herkese açık issue açılmaz** | **Evet** |
| **Performans** | Başlangıç süresi ve render bulguları issue #13'ün ölçüm hattına eklenir | Hayır — ölçüme girer |

**Bir bulgu "kabul edildi" olarak kapatılabilir**, ama sessizce değil: gerekçe
`TEST_LOG.md`'ye yazılır. Bu, deponun *"çalıştırılmamış test başarılı kabul
edilmez"* kuralının rapor karşılığıdır.

## 2. Closed testing

**Amaç:** ürünü tanımayan insanların elinde ölçmek.

> [!NOTE]
> Play'in kişisel geliştirici hesapları için testçi sayısı ve süre şartları
> (12 testçi / 14 gün benzeri) **değişiyor**. Yayın tarihinde Play Console'daki
> güncel gereksinim doğrulanır; buraya bir sayı yazmak, yanlış bir sayıyı
> dondurmak olurdu.

Çıkış koşulu = [rollout-izleme.md](rollout-izleme.md) § **"Kapalı test →
production kapısı"** tablosunun tamamı yeşil. Bu tablo nitel ve çökme
odaklıdır: 12 aktif testçi × 14 kesintisiz gün, her testçinin temel akışı en az
3 kez tamamlaması, triyajdan geçmiş tekrarlanabilir regresyon imzası
bırakmaması.

> [!IMPORTANT]
> **1.000 oturum şartı burada değil.** O eşik production'ın kademeli açılım
> tablosunda ve yalnız **%20 ve üstü** adımlarda uygulanır. Kapalı testte
> 1.000 oturum beklemek, Play'in 12 testçi × 14 günlük penceresini hiç
> açılmayacak bir kapıya bağlamak olurdu (20 Kasım 2026 konsey kararı,
> issue #238).

Ek olarak bu kanalda ölçülebilen tek şey **temel akış tamamlama oranı**:
malzeme ekleme → tarif üretimi → kaydetme. Uygulamada analitik olmadığı için
(ADR-0020) bu sayı **testçilere sorularak** toplanır, ölçülerek değil. Sınır
budur ve kabul edilmiştir; sayı yerine "kaç testçi akışı tamamlayamadı ve
nerede takıldı" yazılır.

## 3. Üretim: aşamalı dağıtım

| Adım | Bekleme | Kapı |
|---|---|---|
| %5 | ≥ 24 saat | [Production kademeli açılım tablosu](rollout-izleme.md#production-kademeli-açılım-tablosu) (3. satır uygulanmaz) |
| %20 | ≥ 24 saat | Aynı tablo + oturum sayısı ≥ 1.000 |
| %50 | ≥ 24 saat | Aynı tablo + oturum sayısı ≥ 1.000 |
| %100 | — | Aynı tablo + oturum sayısı ≥ 1.000 |

Oturum sayısı %20'nin altında bir kapı değildir: o adımda 1.000 oturum
beklemek ilk adımı tanım gereği kapatırdı. %20 ve üstünde eşiğin altında
kalınırsa karar **"veri yetersiz — pencere uzatılır"** olur, "go" değil.

**24 saat gerçek bir kısıttır, ihtiyat değil.** Vitals verisi gerçek zamanlı
değil; adımlar arka arkaya açılırsa tablo bir önceki adımın verisiyle doldurulur
ve kapı hiçbir şey ölçmez (ADR-0020, kabul edilen sınırlar).

### Durdurma ve geri dönüş

Tetikleyiciler [rollout-izleme.md](rollout-izleme.md) § "Geri alma
tetikleyicileri"nde. İşleyiş:

1. **Rollout'u durdur** (Play Console → "Halt rollout"). Yeni dağıtım durur;
   **zaten güncellemiş kullanıcılar geri alınmaz.**
2. **Feature flag'i kapat** — sorun bayrak arkasındaki bir özellikteyse
   (`price comparison` #24 gibi) sürüm beklemeden kapanır.
3. **Sunucu tarafı geri alma** — sorun BFF'teyse önceki Cloud Run revizyonuna
   dönülür; istemci sürümü hiç değişmez ve bu **en hızlı yoldur**.
4. **Düzeltilmiş yeni sürüm** — istemci kodundaki bir sorun için tek gerçek
   çözüm. Play'de "önceki sürüme dön" diye bir şey yoktur.

3. sıranın 4'ten önce gelmesi tesadüf değil: istemci sürümü kullanıcıya
saatler-günler içinde ulaşır, sunucu revizyonu dakikalar içinde.

## Go/No-Go karar şablonu

Her kanal geçişinde doldurulur ve **yazılı** olarak saklanır (issue yorumu ya
da `TEST_LOG.md` kaydı — sözlü onay sayılmaz). İki kapı ayrı doldurulur:
kapalı test → production geçişi ve her production yüzdesi.

```markdown
## Go/No-Go — <sürüm> → Closed testing → Production
Tarih: <tarih>   ·   Karar veren: <ad>

### Ölçümler (rollout-izleme.md "Kapalı test → production kapısı")
| # | Ölçüt | Eşik | Ölçülen | Durum |
|---|---|---|---|---|
| 1 | Aktif testçi × süre | ≥ 12 × 14 gün | | |
| 2 | Temel akış tamamlama | Her testçi ≥ 3 | | |
| 3 | Regresyon çökmesi/ANR imzası | 0, triyajdan geçmiş | | |
| 4 | BFF 5xx | < %1 | | |
| 5 | LLM onarım oranı | < %20 | | |
| 6 | Nitel bulgular | Kayıtlı | | |

### Karar
- [ ] GO — production %5 adımı açılır
- [ ] NO-GO — gerekçe:
- [ ] VERİ YETERSİZ — kapalı test penceresi uzatılır, yeni tarih:
```

```markdown
## Go/No-Go — <sürüm> → <%5 / %20 / %50 / %100>
Tarih: <tarih>   ·   Karar veren: <ad>

### Ölçümler (rollout-izleme.md "Production kademeli açılım tablosu")
| # | Ölçüt | Eşik | Ölçülen | Durum |
|---|---|---|---|---|
| 1 | Çökme oranı | < %0,5 | | |
| 2 | ANR oranı | < %0,25 | | |
| 3 | Oturum sayısı | ≥ 1.000 (yalnız %20+) | | |
| 4 | Regresyon çökmesi | 0 | | |
| 5 | BFF 5xx | < %1 | | |
| 6 | BFF 429 | < %5 | | |
| 7 | p95 (tarif üretimi) | < 15 sn kapı / < 8 sn alarm | | |
| 8 | p95 (malzeme tanıma) | < 20 sn | | |
| 9 | LLM onarım oranı | < %20 | | |
| 10 | Bütçe | < %90 | | |
| 11 | Ortalama puan | ≥ 4,0 | | |

### Açık bulgular
| Kaynak | Bulgu | Karar (düzelt / kabul et) | Gerekçe |
|---|---|---|---|

### Karar
- [ ] GO — sonraki adım açılır
- [ ] NO-GO — gerekçe:
- [ ] VERİ YETERSİZ — pencere uzatılır, yeni değerlendirme tarihi:
```

Üçüncü seçenek bilinçli olarak var: *"veri yetersiz"* bir GO değildir ve NO-GO
gibi de kaydedilmemelidir — ölçemediğimiz bir şeyi "kaldı" diye yazmak da
"geçti" diye yazmak kadar yanlış olur.

## Go-live kontrol listesi (ürün sahibi)

Sırası bağlayıcıdır.

- [ ] Play Console geliştirici hesabı ve uygulama kaydı hazır (#8)
- [ ] Gizlilik politikası herkese açık URL'de yayında (#9)
- [ ] Hesap/veri silme URL'si yayında (#106) — hesap açılabiliyorsa **zorunlu**
- [ ] Data Safety formu gerçek veri akışıyla tutarlı doldurulmuş (#8)
- [ ] Store listing, ikon, feature graphic, TR/EN ekran görüntüleri yüklü (#8)
- [ ] Content rating anketi ve ads declaration ("reklam yok") tamamlandı (#8)
- [ ] Backend üretime dağıtıldı; `/health` → `quotaMode: shared`
      ([backend-quota.md](backend-quota.md))
- [ ] Bütçe alarmı ve log tabanlı metrikler kuruldu
      ([backend-monitoring.md](backend-monitoring.md))
- [ ] **Sertifika pinleri üretildi** ve `API_PINS_PRODUCTION` /
      `API_PINS_PRODUCTION_EXPIRATION` secret'ları tanımlandı
      ([pin-rotasyon-runbook.md](pin-rotasyon-runbook.md)) — `API_URL_PRODUCTION`
      **bundan sonra** tanımlanır
- [ ] `v*` tag'i atıldı, release workflow yeşil, AAB imzası doğrulandı
- [ ] AAB + `mapping.txt` Internal testing'e yüklendi
- [ ] Vitals doğrulama koşusu yapıldı ([rollout-izleme.md](rollout-izleme.md))
- [ ] Pre-launch report triage tamamlandı; kabul edilen bulgular
      `TEST_LOG.md`'ye gerekçesiyle yazıldı
- [ ] Closed testing Play'in **güncel** testçi/süre şartını karşıladı
- [ ] Kapalı test → production kapısı yeşil
      ([rollout-izleme.md](rollout-izleme.md) § "Kapalı test → production kapısı")
- [ ] Go/No-Go şablonu dolduruldu ve yazılı onay alındı
