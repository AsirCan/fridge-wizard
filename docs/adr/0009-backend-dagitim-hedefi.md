# ADR-0009 — Backend Dağıtım Hedefi: Google Cloud Run

- Durum: Kabul edildi (sağlama/provisioning ürün sahibi tarafından yapılacak)
- Tarih: 8 Ağustos 2026
- Kapsam: Issue #1 kapsam maddesi 7 (staging + production ortamları)
- İlişkili: ADR-0006 Karar 5 — bu ADR o kararı **kapatır**

## Bağlam

ADR-0006 Karar 5 hosting seçimini bilinçli olarak erteledi: "hosting seçimi
para taahhüdü ve p95 gecikme ölçümü gerektiriyor; ikisi de servis çalışır hale
gelmeden anlamlı değil."

Servis artık çalışıyor: üç uç nokta, iki kimlik doğrulama modu, kota, payload
sınırları, yapılandırılmış loglama ve 123 test. Erteleme gerekçesi ortadan
kalktı.

## Karar — Google Cloud Run

`:backend` Cloud Run üzerinde, iki ayrı serviste dağıtılır:
`fridge-wizard-bff-staging` ve `fridge-wizard-bff`.

### Gerekçe

ADR-0006 Karar 5'teki karşılaştırma tablosu hâlâ geçerli; belirleyici olan üç
madde:

1. **Gemini ile aynı faturalandırma ve IAM.** LLM anahtarı, servis hesabı ve
   bütçe alarmı tek projede toplanır. Ayrı sağlayıcı seçmek, issue #1'in bütçe
   alarmı maddesini iki ayrı konsola bölerdi.
2. **Sıfıra ölçeklenir.** Trafik yokken maliyet yok. Tek kişilik bir projede
   ve henüz kullanıcısı olmayan bir uygulamada, sabit aylık ücret ödemek
   erken taahhüttür.
3. **Play Integrity zaten Google tarafında.** Servis hesabı, kota ve denetim
   günlükleri aynı projede olur.

### Reddedilen seçenekler

- **Fly.io / Railway:** Deploy daha basit ve soğuk başlangıç sorunu yok. Ancak
  Gemini ve Play Integrity için ayrı kimlik/kota yönetimi gerekir ve sıfıra
  ölçeklenmediği için boşta maliyet doğar. Basitlik kazancı, ikinci bir konsol
  ve sabit ücret karşılığında alınmıyor.
- **Kendi VPS'i:** İşletim, TLS, yama ve izleme yükü tek kişilik ekipte
  orantısız. ADR-0006'daki değerlendirme değişmedi.

### Kabul edilen risk: soğuk başlangıç

ADR-0006 tablosu bunu Cloud Run'ın eksisi olarak işaretlemişti ve haklıydı:
JVM açılışı soğuk başlangıcı büyütür. Kabul ediliyor çünkü:

- Tarif üretimi zaten saniyeler süren bir LLM çağrısı içeriyor; soğuk
  başlangıç, kullanıcının algıladığı toplam sürenin küçük bir payı.
- `min-instances=0` (staging) ve `min-instances=1` (production) ile ödünleşim
  ayarlanabilir. Production'da bir örneği sıcak tutmanın maliyeti öngörülebilir.
- Gerçek etki **ölçülecek**: p95 gecikme raporu issue #1'in kabul ölçütüdür
  (Faz G). Ölçüm hedefi tutmazsa `min-instances` artırılır ya da bu karar
  ölçümle birlikte yeniden değerlendirilir.

## Ortam matrisi

| Değişken | staging | production |
|---|---|---|
| `AUTH_MODE` | `integrity-token` | `integrity-token` |
| `AUTH_TOKEN_SECRET` | secret (ayrı) | secret (ayrı) |
| `AUTH_TOKEN_TTL_SECONDS` | `900` | `900` |
| `ANDROID_PACKAGE_NAME` | `com.fridgewizard.app` | `com.fridgewizard.app` |
| `GOOGLE_SERVICE_ACCOUNT_*` | secret | secret |
| `LLM_API_KEY` | secret (ayrı, düşük kota) | secret (ayrı) |
| `RATE_LIMIT_REQUESTS` | `30` | `30` |
| `min-instances` | `0` | `1` |
| `max-instances` | `2` | `10` |

**Sırlar ortamlar arasında paylaşılmaz.** Staging sırrı sızarsa production
etkilenmemeli; ayrıca staging'de düşük kotalı LLM anahtarı kullanmak, bir yük
testi kazasının faturayı patlatmasını engeller.

`max-instances` bilinçli olarak düşük: kota bellek içi ve örneğe özgü olduğu
için (ADR-0006 Karar 4'ün notu) çok sayıda örnek, etkin kotayı örnek sayısıyla
çarpar. Yatay ölçekleme gerektiğinde kota paylaşılan bir sayaca taşınmalıdır.

> **Güncelleme (15 Ağustos 2026, issue #82):** kota paylaşılan sayaca taşındı —
> [ADR-0018](0018-paylasilan-kota-sayaci.md). Sayaç yapılandırıldığında bu tavan
> artık bir kota güvencesi değil, yalnız kapasite/maliyet ayarıdır ve trafikle
> büyütülebilir. Sayaç **yapılandırılmadığında** dağıtım tavanı 1'e indirir
> (ADR-0018 Karar 5).

## Sonuçlar

### Olumlu

- ADR-0006 Karar 5 kapandı; `:backend` hâlâ hosting'e özgü SDK içermiyor
  (kısıt korundu — dağıtım yalnız konteyner ve ortam değişkeniyle yapılıyor).
- Bütçe alarmı, LLM kotası ve Play Integrity tek projede.
- Staging ve production tam ayrık: ayrı servis, ayrı sır, ayrı kota.

### Açık kalanlar

- **Sağlama yapılmadı.** Cloud proje, servis hesabı, Artifact Registry ve
  bütçe alarmı ürün sahibinin hesabında oluşturulacak; adımlar
  `docs/backend-deploy.md` içinde.
- p95 gecikme ölçümü soğuk başlangıç varsayımını doğrulamalı (Faz G).
- ~~Kota yatay ölçeklemede paylaşılan sayaca taşınmalı~~ → ADR-0018 (15 Ağustos
  2026). Geriye Redis sağlayıcısının seçilip sağlanması kaldı;
  `docs/backend-quota.md`.
