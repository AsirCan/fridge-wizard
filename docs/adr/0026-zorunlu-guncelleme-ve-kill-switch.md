# ADR-0026 — Zorunlu Güncelleme (Sürüm Alt Sınırı) ve Uç Bazlı Kill Switch

- Durum: Kabul edildi
- Tarih: 24 Kasım 2026
- Kapsam: Issue #237, ADR-0006, ADR-0008, ADR-0016, ADR-0025
- Bağlam: Yayına çıkan bir sürüm sahada aylarca kalır. Bugüne dek eski bir
  istemciyi durdurmanın ya da güncellemeye zorlamanın yolu yoktu: ne istemci
  sürümünü bildiriyordu ne de BFF sürüme bakıyordu. Pin rotasyonu (ADR-0016),
  geriye uyumsuz bir `shared/` DTO değişikliği, bir güvenlik ya da maliyet
  olayı veya yanlış alerjen uyarısı üreten bir sürüm, sahadaki istemcileri
  sessizce bozabilir ya da zarar vermeye devam ettirebilir.

  Bu kararın asıl zorluğu şudur: **v1.0 istemcisinin 426'yı ve kill switch
  yanıtını nasıl yorumladığı, o istemci sahada kaldıkça değiştirilemez.**
  Mekanizma ilk sürümde yoksa sonradan eklenemez. Bu yüzden karar Seviye 4
  Konseyi'nden (Gemini 4 Carbon + Gemini 4 Neon) geçti. İki üye de yöneticinin
  taslağında aynı iki maddeyi değiştirdi (Karar 2 ve Karar 5).

## Karar 1 — İstemci her BFF isteğine `X-App-Version: <versionCode>` ekler

Tek bir OkHttp interceptor'ı **iki** istemciye de eklenir: ana istemci ve
belirteç takası için ayrı tutulan `AuthTokenService` istemcisi. Interceptor
`AuthHeaderInterceptor`'dan önce çalışır. Değer `BuildConfig.VERSION_CODE`'dur.
`versionName` kullanılmaz.

- Gerekçe: `versionCode` Play'de monoton artan tek tamsayıdır. Karşılaştırması
  ayrıştırma gerektirmez. Auth istemcisi atlanırsa ilk açılıştaki
  `/api/v1/auth/token` çağrısı sürümsüz gider ve Karar 2 gereği reddedilir.

## Karar 2 — BFF `MIN_SUPPORTED_VERSION_CODE` ile alt sınır uygular; başlıksız istek de reddedilir

- `MIN_SUPPORTED_VERSION_CODE` yok ya da boşsa kapı **kapalıdır**. Değer
  `>= 1` tamsayı değilse sunucu başlamayı reddeder (fail-fast).
- Kapı açıkken `/health` dışındaki tüm `/api/v1/*` uçları denetlenir:
  `auth/token`, `auth/nonce` ve `auth/integrity-nonce` da dahil. Başlığın
  olmaması, boş olması, birden fazla olması, tamsayı olmaması, `<= 0` olması ya
  da tabandan küçük olması durumunda yanıt `426 Upgrade Required` ve
  `{"error":{"code":"UPGRADE_REQUIRED","message":"…"}}` olur.
- Kapı kimlik doğrulama, IP hız sınırı, hesap kotası ve LLM bütçesinden
  **önce** çalışır. Eski istemci Play Integrity çağrısı, kota ya da model
  bütçesi harcatmaz.

- Gerekçe (başlıksız istek): Taslakta başlıksız isteğe izin veriliyordu, çünkü
  kapı bir güvenlik değil uyumluluk kontrolü. Konsey iki gerekçeyle bunu
  reddetti. (a) Play Integrity belirteci sürüm doğrulamaz; başlığı silen eski
  bir APK tabanı sessizce delerdi. (b) Interceptor'ı unutulan yeni bir istemci
  yolu fark edilmeden geçerdi. Yerel geliştirme, CI ve QA'da env boş olduğu için
  kapı kapalıdır; `curl` ve TestSprite gerektiğinde başlığı kendisi ekler.
- Reddedilen seçenek: Başlıksız isteğe izin vermek (yukarıdaki gerekçe).

## Karar 3 — Kill switch özellik adıyla çalışır, 503 + `FEATURE_DISABLED` döner, `Retry-After` göndermez

- `DISABLED_FEATURES`: virgülle ayrılmış özellik adları. Adlar: `recipes_generate`,
  `recipes_import`, `ingredients_recognize`, `reports`. Yol değil ad kullanılır,
  çünkü yol değişse de sözleşme bozulmaz. Bilinmeyen ad fail-fast'e yol açar.
- `reports` yalnız `recipes_generate` **ve** `ingredients_recognize` de
  kapalıysa kapatılabilir. AI çıktısı üretilirken bildirim yolunu kapatmak
  Play AI içerik politikasına aykırıdır (ADR-0025). Bu kurala uymayan
  yapılandırma fail-fast'e yol açar.
- Kapalı uç `503` ve `{"error":{"code":"FEATURE_DISABLED",…}}` döner.
  `Retry-After` gönderilmez. Kontrol, sürüm kapısından sonra, kimlik doğrulama
  ve kotadan önce yapılır.
- Erken 426/503'ten önce istek gövdesi ucun **kendi** gövde sınırına kadar ve
  süre sınırıyla boşaltılır. Aksi halde büyük bir fotoğraf yüklemesinde sunucu
  soketi kapatır, istemci 426'yı hiç göremez ve "Bağlantı yok" gösterir.

- Gerekçe: 403, `ApiErrorMapper`'da `Unauthorized`'a düşer ve kullanıcıyı
  yanlış yönlendirir. 503 HTTP semantiğine uyar. İstemci 5xx'te yeniden
  denemez; `Retry-After` olmadığı için OkHttp'nin kendi tekrarı da tetiklenmez.
- Bilinen sınır: Bellekte belirteç yokken kapalı bir uca gidilirse istemci önce
  belirteç takası yapar (Play Integrity harcanır), 503'ü ikinci istekte alır.
  Sunucu kapısı BFF kotasını ve LLM bütçesini korur.
- Bilinen sınır: 503'ler Cloud Run 5xx alarmlarına girer. Ret satırı
  `FEATURE_DISABLED` olarak ayrıca loglanır; alarm kurulurken bu ayrım
  gözetilir.

## Karar 4 — İstemci 426'yı her yolda tanır; auth yolu dahil

`426` + `UPGRADE_REQUIRED` → `AppError.UpdateRequired`; `503` + `FEATURE_DISABLED`
→ `AppError.FeatureTemporarilyUnavailable`. Eşleme yalnız `ApiErrorMapper`'da
değil, belirteç takası (`TokenExchangeException` → `TransportErrors`) ve Google
ile giriş yolunda da yapılır. `fetchIntegrityNonceOrNull` 426'yı yutmaz.
`ResilientRecipeRepository` iki durumda da yeniden denemez.

- Yalnız `426` + `UPGRADE_REQUIRED` `UpdateRequired` olur. Kodsuz ya da farklı
  kodlu 426, `AppError.Unknown` olarak kalır: Bir ara vekilden gelebilir ve
  kullanıcıyı mağazaya yönlendirmek için yeterli kanıt değildir. Interceptor ve
  hata eşleyiciler aynı kuralı uygular.
- Otomatik yeniden deneme yoktur. Ekranlardaki **kullanıcının başlattığı**
  yeniden deneme/gönder düğmesi ise her iki hatada da açık kalır. Taban geri
  çekildikten ya da kill switch kalktıktan sonra kullanıcı takılı kalmamalı.
  Hâlâ eski sürümdeyse yeni deneme 426 alır ve güncelleme ekranı yeniden açılır.
  Sunucu kapısı O(1) olduğundan bunun bir maliyeti yoktur. (Çapraz-aile
  review bulgusu: ilk uygulamada düğmeler gizleniyordu ve kullanıcı kalıcı
  olarak takılıyordu.)

- Gerekçe: Konsey'in bulduğu kritik boşluk: soğuk açılışta ilk ağ çağrısı
  `/auth/token`'dur. Burada 426 `TokenExchangeException(426)` olarak
  `ApiErrorMapper`'ı atlıyor ve `AppError.Unknown`'a düşüyordu. Yani eski istemci
  tam da en sık görülecek senaryoda güncelleme ekranı yerine genel hata
  görecekti.

## Karar 5 — "Güncelleme gerekli" durumu yalnız bellekte tutulur

426 alındığında süreç genelindeki `UpdateRequiredState` tetiklenir. NavHost
bunu gözleyip "Güncelleme gerekli" ekranını açar. Durum diske/DataStore'a
**yazılmaz**. Soğuk açılışta ve ekrandaki "Tekrar dene" ile sıfırlanır;
sonraki ağ isteği durumu yeniden denetler.

- Ekran engelleyici ama naziktir. Play In-App Updates `IMMEDIATE` akışını
  dener. Kullanılamazsa `market://`, o da yoksa `https://play.google.com`
  mağaza sayfasını açar (paket adındaki `.staging` soneki atılır). Kullanıcı
  iptal ederse akış kendiliğinden yeniden başlamaz. Akışın sonucu yapılandırma
  değişikliğinden (döndürme) sağ çıkan bir yolla alınır. Alt gezinme görünür
  kalır (onboarding tamamlanmamışsa gizlenir). Kayıtlı tarifler, alışveriş
  listesi, kiler ve pişirme modu çevrimdışı kullanılabilir.
- Güncelleme ekranı hiçbir sekmenin kaydedilmiş yığın durumuna girmez. Ekrandan
  çıkan her yol onu önce yığından atar. Aksi halde sekmeye dönüşte
  `restoreState` ekranı geri getirirdi.
- Gerekçe: Taslakta durum `versionCode` ile birlikte kalıcı yazılıyordu.
  Konsey bunu reddetti. Taban yanlışlıkla yükseltilip sunucuda geri çekildiğinde,
  Play'de daha yüksek bir sürüm yoksa kalıcı bayrak tüm kurulumları yeni sürüm
  çıkana dek kilitlerdi. Üstelik `datastore/` yedeğe dahil olduğu için bayrak
  cihaz değişiminde de taşınırdı. Sunucu kapısı O(1) olduğundan her soğuk
  açılışta yeniden denetlemenin maliyeti ihmal edilebilir.
- Reddedilen seçenek: DataStore'da kalıcı bayrak (yukarıdaki gerekçe).

## Sonuçlar

- Taban yalnız yeni sürüm Play'de **%100 yayılıma ulaştıktan sonra**
  yükseltilir. Aksi halde güncelleme ekranı kullanıcıyı henüz göremediği bir
  sürüme yönlendirir. Prosedür: [`guvenlik-mudahale-runbook.md`](../guvenlik-mudahale-runbook.md)
  § 2 ve [`pin-rotasyon-runbook.md`](../pin-rotasyon-runbook.md).
- Mekanizma **ağa çıkabilen** istemci için çalışır. Gerçek bir pin
  kilitlenmesinde eski istemci BFF'e ulaşamaz, 426'yı da göremez. Pin rotasyonunda
  taban önleyici olarak kullanılır: yeni pinli sürüm yayılınca, eski pin hâlâ
  geçerliyken taban yükseltilir.
- İki değişken de sır değildir. GitHub `vars` üzerinden `env.json`'a girer
  (`*_PROD` / `*_STAGING`, production staging'e düşmez).
  `BackendDeployEnvContractTest` bunu kapsar.
- QA mock backend `X-Debug-Simulate` ile 426 ve 503 senaryolarını üretebilir.
