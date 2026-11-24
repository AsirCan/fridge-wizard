# Güvenlik Olayı Müdahale ve Hotfix Runbook'u

> Issue #20 · Politika ve bildirim kanalı: [`SECURITY.md`](../SECURITY.md) ·
> ROADMAP §13 7.6 "kritik güvenlik sorunları için acil düzeltme prosedürü"

Bu belge **olay sırasında** okunmak için yazıldı. Sıra önemlidir: önce
yayılmayı durdur, sonra düzelt, en sonda anlat.

## 0. Önce hangi runbook?

| Belirti | Belge |
|---|---|
| Bir sır sızdı (API anahtarı, token secret, servis hesabı) | [`backend-secrets.md` § Sızıntı durumunda müdahale sırası](backend-secrets.md#sızıntı-durumunda-müdahale-sırası) |
| Kullanıcılar "güvenli bağlantı doğrulanamadı" görüyor | [`pin-rotasyon-runbook.md` § Acil durum](pin-rotasyon-runbook.md#acil-durum-pin-kilitlenmesi) |
| Upload keystore kaybı/sızıntısı | [`release-signing.md`](release-signing.md) |
| Bunların dışında bir güvenlik açığı raporu | **bu belge** |

## 1. Triage — ilk 72 saat

`SECURITY.md`'deki SLA burada tutulur: **72 saat içinde ilk yanıt, 7 gün
içinde triage.** Raporu aldığınızda sırayla:

1. **Teyit gönder.** Advisory'ye tek satır yeter: "Alındı, inceliyorum."
   Sessizlik, iyi niyetli bir araştırmacıyı kamuya ifşaya iten şeydir.
2. **Yeniden üret.** Üretemiyorsanız kapatmayın; eksik bilgiyi sorun.
3. **Önem derecesini ver** ([`SECURITY.md` § Ne zaman yanıt alırsınız](../SECURITY.md#ne-zaman-yanıt-alırsınız)).
   Kararsızsanız **bir üst dereceyi seçin** — fazla acele etmenin maliyeti,
   geç kalmanın maliyetinden küçüktür.
4. **Kapsamı belirle.** Bu sorunun cevabı bütün planı değiştirir:

| Açık nerede? | Düzeltme süresi | Neden |
|---|---|---|
| **Backend** (BFF, yapılandırma, sır) | **Dakikalar** | Yeniden dağıtım bizim elimizde |
| **İstemci** (Android uygulaması) | **Günler** | Play incelemesi + kullanıcıların güncellemesi; geri alma yok |

> [!IMPORTANT]
> Bir açık hem istemcide hem backend'de kapatılabiliyorsa **önce backend'de
> kapat.** Sunucu tarafı doğrulama dakikalar içinde tüm kullanıcıyı korur;
> istemci yaması yalnız güncelleyenleri korur ve eski sürümler aylarca sahada
> kalır.

## 2. Yayılmayı durdur (containment)

Düzeltmeden **önce** yapılacaklar — hangileri geçerliyse:

- [ ] Sır sızıntısı varsa iptal/rotasyon: [`backend-secrets.md`](backend-secrets.md).
      Para harcanan sır (`LLM_API_KEY`) her zaman ilk sırada.
- [ ] Devam eden bir istismar varsa backend'de ilgili uç noktayı kapat ya da
      sıkı hız sınırına al (issue #82 ile bağlantılı). Uç kapatma
      `DISABLED_FEATURES` kill switch'iyle yapılır (aşağıda, ADR-0026).
- [ ] Sorun belirli istemci sürümlerindeyse o sürümleri **zorunlu
      güncellemeye al** (aşağıda, ADR-0026).

### Bir ucu geçici olarak kapat (kill switch)

Prompt-injection, maliyet açığı ya da yanlış AI çıktısı tek bir uçla
sınırlıysa önce o ucu kapat. Kapalı uç istemcide "Bu özellik geçici olarak
kullanılamıyor" mesajı gösterir. Kayıtlı tarifler ve alışveriş listesi
çalışmaya devam eder.

| Özellik adı | Uç |
|---|---|
| `recipes_generate` | `POST /api/v1/recipes/generate` |
| `recipes_import` | `POST /api/v1/recipes/import` |
| `ingredients_recognize` | `POST /api/v1/ingredients/recognize` |
| `reports` | `POST /api/v1/reports` |

```bash
# Örnek: tarif üretimini ve tanımayı kapat (virgülle, boşluksuz)
gh variable set DISABLED_FEATURES_PROD --body "recipes_generate,ingredients_recognize"
gh workflow run backend-deploy.yml -f environment=production
```

- `reports` tek başına **kapatılamaz**. AI çıktısı üretilirken bildirim yolu
  açık kalmalı (Play politikası, ADR-0025). Sunucu bu yapılandırmayla
  başlamayı reddeder. Aynı şey bilinmeyen bir ad için de geçerli: dağıtım
  yeni revizyonu açamaz ve eski revizyon trafikte kalır. Dağıtım loguna bak.
- Geri açmak için değişkeni boşalt (`--body ""`) ve dağıtımı yeniden koş.
- Kapalı uç 503 döner. Cloud Run 5xx alarmı tetiklenirse logda
  `FEATURE_DISABLED` satırlarını olaydan ayır.

### Eski sürümleri zorunlu güncellemeye al

Taban, altındaki her sürüme `426 UPGRADE_REQUIRED` döndürür. İstemci
"Güncelleme gerekli" ekranını gösterir ve Play güncellemesine yönlendirir.
Çevrimdışı özellikler açık kalır.

1. Düzeltmeyi içeren sürümün `versionCode`'unu not et
   (`app/build.gradle.kts`).
2. **Bu sürüm Play'de %100 yayılıma ulaşmadan tabanı yükseltme.** Aksi
   halde kullanıcı göremediği bir sürüme yönlendirilir ve güncelleme ekranında
   takılı kalır. Güvenlik hotfix'inde aşamalı rollout zaten atlanıyor (§ 4).
3. Önce staging'de dene:

   ```bash
   gh variable set MIN_SUPPORTED_VERSION_CODE_STAGING --body "<versionCode>"
   gh workflow run backend-deploy.yml -f environment=staging
   ```

   Eski bir staging APK'sıyla güncelleme ekranının açıldığını, yeni
   APK'nın normal çalıştığını doğrula.
4. Production:

   ```bash
   gh variable set MIN_SUPPORTED_VERSION_CODE_PROD --body "<versionCode>"
   gh workflow run backend-deploy.yml -f environment=production
   ```

5. Doğrula. Başlıksız istek de 426 almalı, `/health` 200 dönmeli:

   ```bash
   curl -s -o /dev/null -w '%{http_code}\n' -X POST https://<bff>/api/v1/auth/token \
     -H 'X-App-Version: 1'          # beklenen: 426
   curl -s -o /dev/null -w '%{http_code}\n' https://<bff>/health   # beklenen: 200
   ```

- **Geri alma:** Yanlış taban verdiysen değişkeni eski değerine ya da boşa
  çek ve dağıtımı yeniden koş. İstemci durumu diske yazmadığı için kullanıcı bir
  sonraki açılışta ya da "Tekrar dene" ile kendiliğinden kurtulur (ADR-0026
  Karar 5).
- Taban yalnız yukarı gider. Düşürmek yalnız yanlış yükseltmeyi geri almak
  içindir.
- [ ] Play'de aşamalı rollout sürüyorsa **rollout'u durdur** (Play Console →
      Release → Halt rollout). Bu, yayılmayı durdurur ama **kurulu sürümü
      geri almaz** — Android'de geri alma yoktur, düzeltme her zaman ileri
      bir sürümdür.
- [ ] Kanıtı topla: log, istek örneği, etki penceresi (ilk ve son gözlem
      zamanı). Sonra döneceğiniz zaman bu veri artık üretilmiyor olacak.

## 3. Düzeltmeyi geliştir — kapalı kapı ardında

Kamuya açık bir dalda geliştirilen yama, yayımlanmadan **önce** açığı ifşa
eder: commit mesajı, diff ve testin adı birlikte istismarı tarif eder.

1. GitHub → **Security → Advisories → New draft security advisory**
   (rapor PVR'den geldiyse advisory zaten vardır).
2. Advisory içinden **"Start a temporary private fork"**. Yama orada
   geliştirilir; CI özel çatalda da koşar.
3. **Regresyon testi yaz.** Düzeltmeyi kilitleyen bir test olmadan kapatma —
   aynı açık aynı yerden ikinci kez girer. Test, hangi kapıya ait olduğuna
   göre yerleştirilir (`CONTRIBUTING.md` § kapılar).
4. Yamayı özel çataldan **advisory üzerinden merge et.**

Commit mesajı yayımlanana kadar nötr tutulur: `fix(security): giriş
doğrulaması sertleştirildi` yeterlidir; ayrıntı advisory'de durur.

## 4. Yayımla

### Yayında olmayan sürüm (bugünkü durum)

Uygulama henüz yayın öncesi. Düzeltme normal akıştan gider: `fix/*` dalı →
`develop` PR'ı. Ek bir şey gerekmez.

### Yayındaki bir sürümü etkiliyorsa — hotfix

`CONTRIBUTING.md` branch modeli: hotfix **`main`'den** açılır, `main` **ve**
`develop`'a döner. Sıra:

```bash
git checkout main && git pull
git checkout -b hotfix/v1.0.1
```

- [ ] `app/build.gradle.kts`: `versionCode`'u artır (Play zorunluluğu, monoton)
      ve `versionName`'i PATCH artır (`1.0.0` → `1.0.1`).
- [ ] Yamayı uygula + regresyon testi.
- [ ] `gradlew.bat testDebugUnitTest` ve `gradlew.bat lintDebug` yeşil.
- [ ] **`gradlew.bat assembleRelease`** — CI bunu koşmaz; R8 kırılmaları
      yalnız burada görünür (CLAUDE.md).
- [ ] PR → `main`, merge, sonra etiket:

```bash
git tag v1.0.1 && git push origin v1.0.1
```

  Etiket `Release` workflow'unu tetikler: tag ↔ `versionName` tutarlılığı,
  testler, imzalı AAB + APK, imza doğrulaması, GitHub Release
  ([`ci-cd.md` § Release workflow'u](ci-cd.md#release-workflowu)).
- [ ] AAB'yi Play Console'a yükle. **Güvenlik hotfix'inde aşamalı rollout
      yapma** — %100'e çık; aşamalı rollout, açığın sahada kalma süresini
      uzatır.
- [ ] Play incelemesi hızlandırılamaz. Kritik bir açıkta beklerken 2. adımdaki
      sunucu taraflı önlem yerinde kalmalı.
- [ ] `main` → `develop` merge (hotfix her iki dala da döner).
- [ ] `r8-mapping-v1.0.1` artefaktını indirip Play Console'a yükle
      ([`release-signing.md`](release-signing.md)).

## 5. İfşa

- [ ] Düzeltme **yayımlandıktan sonra** advisory'yi yayımla: etki, etkilenen
      sürümler, düzeltildiği sürüm, geçici çözüm (varsa).
- [ ] Raporlayana haber ver; anılmak isteyip istemediğini sor
      ([`SECURITY.md` § Sorumlu ifşa](../SECURITY.md#sorumlu-ifşa)).
- [ ] Kullanıcı verisi etkilendiyse bildirim yükümlülüğünü değerlendir
      (KVKK / GDPR) — issue #9 gizlilik politikası süreciyle birlikte.
- [ ] CVE gerekiyorsa GitHub advisory üzerinden talep et.

## 6. Olay sonrası — atlanan adım budur

- [ ] `TEST_LOG.md`'ye tarihli kayıt: ne oldu, etki penceresi, hangi testin
      eklendiği. Kayıtsız olay, ikinci kez olduğunda "ilk kez" sanılır.
- [ ] Mimari bir karar değiştiyse ADR yaz/güncelle (`docs/adr/`).
- [ ] Kalıcı iyileştirme için issue aç — müdahale sırasında alınan geçici
      önlemler (kapatılan uç nokta, sıkılan limit) issue'suz kalmaz.
- [ ] Tek soruyu cevapla: **"Bunu hangi kapı yakalamalıydı?"** Cevap "hiçbiri"
      ise eksik olan kapıyı tanımlayın; "şu kapı ama koşmuyordu" ise CLAUDE.md
      § "Yeşil CI doğrulandı demek değildir" bölümüne bakın.

## Sürede kalınamıyorsa

`SECURITY.md` süre taahhüdü veriyor ve tek geliştiricili bir projede bu her
zaman tutulamayabilir. Kural basit: **süre dolmadan haber ver.** Yeni bir
tarih ver ve nedenini yaz. Kaçırılan tarihin maliyeti, sessizliğin maliyeti
yanında küçüktür — sessizlik, raporlayanı kamuya ifşaya iter ve süreç orada
biter.
