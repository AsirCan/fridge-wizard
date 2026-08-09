# ADR-0010 — İstemci Ortam Modeli, Kimlik Akışı ve Certificate Pinning Kararı

- Durum: Kabul edildi
- Tarih: 8 Ağustos 2026
- Kapsam: Issue #7 (Faz 4/7 — üretim ortam yapılandırması)
- İlişkili: [ADR-0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md)
  (sunucu ayağı), [ADR-0009](0009-backend-dagitim-hedefi.md) (dağıtım hedefi)

## Bağlam

Release build'de API adresi `https://api.invalid/` yer tutucusuydu ve
`USE_REMOTE_RECIPES=false` ile deterministik fake repository kullanılıyordu.
BFF hazır olduğuna göre (issue #1) istemcinin üç ortamı ayırt etmesi ve
üretimde gerçek kimlik doğrulamayla bağlanması gerekiyor.

## Karar 1 — Üçüncü ortam **build type** olarak eklenir, flavor olarak değil

`staging` build type'ı `initWith(release)` ile release'ten türetilir;
`applicationIdSuffix = ".staging"` ile aynı cihaza yan yana kurulabilir.

- **Gerekçe:** Staging'in görevi üretimin provası olmak. `initWith(release)`
  sayesinde R8, kaynak küçültme ve cleartext kapalılığı staging'de de geçerli
  — üretimde ilk kez karşılaşılan bir R8 kırılması olmaz. Bu tam olarak
  CLAUDE.md'deki "yeşil CI doğrulandı demek değildir" dersinin karşılığı.
- **Reddedilen: product flavor.** Varyant matrisini ikiye katlardı
  (`debugStaging`, `releaseStaging`…) ve depoda zaten GMD, coverage ve lint
  varyant başına koşuyor. Ortamlar arasında **kod farkı yok**, yalnız
  yapılandırma farkı var; flavor'ın çözdüğü sorun burada mevcut değil.
- **Reddedilen: çalışma zamanı ortam seçici.** Kullanıcıya görünen bir ortam
  anahtarı, üretim APK'sının staging'e bağlanmasını mümkün kılardı.

## Karar 2 — Ortam adresleri kaynak kodda tutulmaz

`API_BASE_URL`, `local.properties` (`api.url.staging` / `api.url.production`)
ya da ortam değişkeninden (`API_URL_STAGING` / `API_URL_PRODUCTION`) okunur.

- **Gerekçe:** Issue #7'nin kabul ölçütü açık: "Release APK/AAB içinde mock
  anahtarı, staging URL'si veya sır bulunmaz." Adresi kaynağa yazmak, üretim
  altyapısını sürüm kontrolüne sokar. CI bunları secret olarak enjekte eder.
- **Fail-closed davranış:** adres tanımlı değilse `https://api.invalid/` yer
  tutucusu kalır **ve** `USE_REMOTE_RECIPES` otomatik `false` olur. Bayrak
  artık elle çevrilmiyor, adresin varlığından türüyor — "URL'yi unuttum ama
  bayrağı açtım" hatası yapısal olarak imkânsız.
- `http://` bir adres yapılandırılırsa **build kırılır**. Cleartext release'te
  kapalı; çalışma zamanında anlaşılmaz bir bağlantı hatası yerine derlemede
  net bir mesaj verilir.
- Yer tutucu olarak geçersiz TLD (`.invalid`) bilinçli: yanlışlıkla ağa çıkan
  bir build çözünürlükte düşer, gerçek bir adrese sessizce bağlanmaz.

## Karar 3 — Kimlik doğrulama modu derleme zamanında sabitlenir

`BuildConfig.AUTH_MODE`: debug'da `shared-key`, staging ve release'te
`integrity-token`. `NetworkModule` tek bir `when` ile tek yol kurar.

- **Gerekçe:** İki yolun aynı anda etkin olması, üretimde paylaşılan anahtarın
  da geçerli olması demekti — ADR-0008 Karar 1'in istemci tarafındaki
  karşılığı. `QA_MOCK_API_KEY` release'te boş olduğu için R8 o dalı zaten eler.
- **Belirteç bellekte tutulur, diske yazılmaz.** Ömrü 15 dakika; kalıcı hale
  getirmek çalınabilir bir sırrı uygulama ömründen uzun yaşatmak olurdu ve
  kazancı yalnız açılışta bir ağ çağrısını atlamak.
- **401'de bir kez yenilenir ve istek tekrarlanır.** 15 dakikalık ömürde süre
  dolması normal akışın parçası; kullanıcının bunu hata olarak görmesi
  gerekmez. Tek denemeyle sınırlı: yenilenmiş belirteç de reddediliyorsa sorun
  belirteçte değildir (yanlış imza, bütünlük reddi, saat kayması) ve tekrar
  denemek yalnız kota harcar.
- **Bütünlük kanıtı alınamazsa istek başlıksız gider** ve sunucu 401 döner.
  İsteği hiç göndermemek kullanıcıya "ağ hatası" gibi görünürdü ve gerçek
  sebebi gizlerdi. Play Services'ın olmaması "sahte istemci" demek değildir.

## Karar 4 — Certificate pinning **şimdi uygulanmaz**; issue #37'ye bırakılır

Değerlendirildi ve bilinçli olarak ertelendi.

- **Fayda:** Pinning, saldırganın güvenilen bir CA'dan sertifika alarak
  araya girmesini engeller. Bizim tehdit modelimizde kazanç sınırlı: BFF'e
  giden trafik kişisel veri taşımıyor (malzeme adları ve tarif metni) ve
  gerçek sır olan LLM anahtarı zaten istemcide değil.
- **Risk:** Pin rotasyonu yanlış yönetilirse **kurulu tüm istemciler ağa
  çıkamaz** ve düzeltme ancak mağaza güncellemesiyle gelir. Sertifika
  yenilemesi otomatik olan bir barındırmada (Cloud Run yönetilen sertifika —
  ADR-0009) bu risk gerçek ve tekrarlayan.
- **Ön koşul:** Pin, dağıtılmış servisin sertifika zincirinden alınır. Servis
  henüz dağıtılmadı; bugün alınacak bir pin yanlış olurdu.
- **Sonuç:** Servis dağıtıldıktan ve sertifika/yenileme davranışı gözlendikten
  sonra, issue #37'nin kapsamında (SPKI pin-set + yedek pin + rotasyon
  runbook'u) ele alınır. Yedek pin ve runbook olmadan pinning eklemek,
  eklememekten daha risklidir.

## Karar 5 — Zaman aşımı bütçeleri LLM çağrısına göre ayarlanır

| Ayar | Önce | Sonra | Gerekçe |
|---|---:|---:|---|
| connect | 15 sn | 15 sn | Değişmedi; ulaşılamayan sunucuda uzun bekleme faydasız |
| read | 30 sn | **60 sn** | Tarif üretimi LLM çağrısı içeriyor; 30 sn sınırda kalıyordu |
| write | 30 sn | 30 sn | Görsel yüklemesi için yeterli |

Issue #1'in ölçümü uygulama kodunun p95'inin ~6 ms olduğunu gösterdi; süreye
tamamen model çağrısı hâkim. Mevcut `ResilientRecipeRepository` retry bütçesi
(500 ms taban, 2 sn tavan, tek deneme) korundu: LLM çağrısı pahalı olduğundan
agresif retry hem maliyeti hem kotayı boşa harcar.

## Sonuçlar

### Olumlu

- Üç ortam tek yerden ve açık biçimde yönetiliyor; ortamlar arasında kod farkı
  yok.
- Yanlış yapılandırmayla üretime çıkmak yapısal olarak zor: adres yoksa fake
  repository, `http://` ise build hatası, yanlış mod ise tek yol kurulmuyor.
- Cleartext ve sabit adres regresyonları `ManifestSecurityTest` ile sabitlendi.

### Açık kalanlar

- **Uçtan uca duman testi yapılmadı:** BFF henüz dağıtılmadı (ADR-0009 sağlama
  adımları `task.md`'de). Staging ayağa kalktığında `assembleStaging` ile
  gerçek akış doğrulanmalı — issue #7'nin son kabul ölçütü orada kapanır.
- **Play Integrity gerçek cihazda denenmedi:** emülatörde ve Play dışı
  kurulumda bütünlük kanıtı alınamaz; bu beklenen davranıştır ve akış
  başlıksız istek → 401 yoluna düşer.
- Google'ın tescilli SDK lisansları lisans denetimine eklendi; gerekçe
  `docs/licenses.md`'de.
