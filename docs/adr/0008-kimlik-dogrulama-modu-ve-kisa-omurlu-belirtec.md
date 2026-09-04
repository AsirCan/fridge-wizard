# ADR-0008 — Kimlik Doğrulama Modu ve Kısa Ömürlü Erişim Belirteci

- Durum: Kabul edildi
- Tarih: 8 Ağustos 2026
- Kapsam: Issue #1 (Faz 4 — güvenli üretim backend'i)
- İlişkili: ADR-0006 Karar 4 (bu ADR onun **uygulamasıdır**)

## Bağlam

ADR-0006 Karar 4 kimlik doğrulama **modelini** seçti: istemci Play Integrity
belirtecini sunar, BFF doğrulayıp kısa ömürlü kendi belirtecini üretir. Karar
alındı ama uygulanmadı; servis hâlâ yalnız `X-API-Key` ile çalışıyordu.

Uygulamayı geciktiren gerçek kısıt şuydu: QA mock fikstürü ve TestSprite kontrat
planı `X-API-Key` sözleşmesine bağlı (ADR-0006 Karar 1'in parite yükümlülüğü) ve
Play Integrity'nin gerçek doğrulaması Google Cloud servis hesabı gerektiriyor —
ikisi de bugün elimizde olmayan bir hesaba bağlı.

## Karar 1 — İki mod, yapılandırmayla seçilir

`AUTH_MODE` ortam değişkeni iki değer alır:

| Mod | Kimlik | Kullanım |
|---|---|---|
| `shared-key` (varsayılan) | `X-API-Key` | Yerel geliştirme, QA fikstürü, TestSprite kontrat planı |
| `integrity-token` | `Authorization: Bearer` | **Üretim** |

- **Gerekçe:** Tek moda geçmek ya mevcut kontrat testlerini kırardı ya da
  üretimde paylaşılan anahtarı geçerli bırakırdı. Mod ayrımı ikisini de önler.
- **Modlar birbirine sızmaz:** `integrity-token` modunda `X-API-Key`
  **kabul edilmez**. Aksi halde paylaşılan anahtar üretimde de geçerli olur ve
  modun tüm gerekçesi boşa çıkardı. Bu bir testle sabitlenmiştir
  (`AuthTokenFlowTest.uretim modunda paylasilan anahtar kabul edilmez`).
- **Yanlış yapılandırma açılışta kırar:** modun gerektirdiği sır yoksa servis
  başlamaz. Sessizce korumasız çalışmak, çökmekten daha kötüdür.

## Karar 2 — Erişim belirteci kütüphanesiz, HMAC-SHA256 ile üretilir

Belirteç JWT'nin kompakt hâlidir; imzalama ve doğrulama JVM'in kendi kripto
API'siyle yapılır (`javax.crypto.Mac`).

- **Gerekçe:** Doğrulanan tek bir algoritma ve üç alanlık bir yük için JWT
  kütüphanesi, denetlenmesi gereken bağımlılık yüzeyini büyütmekten başka bir
  şey yapmazdı.
- **Algoritma header'dan okunmaz, sabit kabul edilir.** JWT kütüphanelerinin
  klasik zafiyet sınıfı olan `alg: none` ve algoritma karıştırma bu yüzden
  burada mümkün değildir; header değiştirilirse imza doğrulaması düşer
  (test: `header degisikligi imzayi gecersiz kilar`).
- **Sır en az 32 karakter** olmak zorundadır; kısa sır HMAC'i kaba kuvvete
  açık bırakırdı.
- **Varsayılan ömür 15 dakika.** Çalınan belirtecin işe yarama penceresini
  daraltır; `AUTH_TOKEN_TTL_SECONDS` ile ayarlanır.
- Belirteç kişisel veri taşımaz: `sub` bütünlük doğrulamasından türeyen opak
  bir kimlik, `iat`/`exp` zaman damgalarıdır.
- **(4 Eyl 2026 — ADR-0021 Karar 4 ile genişletildi.)** Google ile giriş
  yapılmışsa yük dördüncü bir talep taşır: `uid`. Bu **ham Google `sub` değil**,
  `HMAC-SHA256(ACCOUNT_ID_SALT, sub)` türevidir — yukarıdaki "kişisel veri
  taşımaz" cümlesi böylece korunuyor. Giriş yapılmamışsa alan yüke hiç yazılmaz
  ve davranış aynen eskisi gibidir. Yük elle kurulduğu için talep değerlerine
  `[A-Za-z0-9_-]{1,64}` deseni **zorunlu** kılındı; alan sayısı ikiye çıkınca
  "değerler zaten base64url" varsayımı kural hâline getirilmeliydi.

## Karar 3 — Yeni hata kodları 401/403 aralığında tutulur

`MISSING_AUTH_TOKEN` (401), `EXPIRED_AUTH_TOKEN` (401),
`INVALID_AUTH_TOKEN` (403), `INTEGRITY_VERIFICATION_FAILED` (403).

- **Gerekçe:** İstemcinin `ApiErrorMapper`'ı 401 ve 403'ü `AppError.Unauthorized`
  olarak eşliyor. Kodları bu aralıkta tutmak, yeni akışın **istemci değişikliği
  gerektirmeden** çalışması demek. Süre dolmasının ayrı kodu olması, istemcinin
  ileride "sessizce yenile" davranışını eklemesini mümkün kılar.
- Ağ hatası bütünlük reddi **sayılmaz**: Play Integrity'ye ulaşılamazsa
  `UPSTREAM_TIMEOUT` döner. "Cihazın sahte" demek ile "Google'a ulaşamadım"
  demek aynı şey değildir; kullanıcı yanlış bilgilendirilmemeli.

## Karar 4 — Bütünlük doğrulayıcısı soyutlanır; gerçek uygulama yapılandırmayla gelir

`IntegrityVerifier` arayüzünün iki uygulaması vardır:

- `PermissiveIntegrityVerifier` — bütünlüğü **doğrulamaz**, belirteçten kararlı
  bir cihaz kimliği türetir. Yerel geliştirme ve testler içindir.
- `PlayIntegrityVerifier` — gerçek Google Play Integrity API çağrısı. Paket adı
  eşleşmesi, yeniden oynatma penceresi (10 dk), `PLAY_RECOGNIZED` ve
  `MEETS_DEVICE_INTEGRITY` kararlarının üçünü de zorunlu kılar.

- **Gerekçe:** Gerçek doğrulama Google Cloud servis hesabı gerektiriyor ve o
  hesap henüz yok. Soyutlama, karar mantığının hesap olmadan test edilmesini
  sağlıyor: `PlayIntegrityVerifierTest` API sözleşmesini MockEngine ile taklit
  edip paket uyuşmazlığı, eski belirteç, başarısız kararlar ve ağ hatası
  yollarının hepsini koşuyor.
- **Servis hesabı yoksa izin veren doğrulayıcıya düşülür ve bu `ERROR`
  seviyesinde loglanır.** Sessizce düşmek, üretimde bütünlük doğrulaması
  olmadığını gizlerdi. Ayakta kalma tercihi bilinçlidir (staging'e ilk kurulum
  kırılmasın), ama hangi modda olunduğu logdan okunur.
- **Google istemci kütüphanesi eklenmedi:** ADR-0006 Karar 5, modülün hosting'e
  özgü bağımlılık taşımamasını şart koşuyor. Servis hesabı OAuth2 akışı
  (RS256 imzalı iddia belirteci → token takası) JVM kriptosu ve modülün zaten
  kullandığı Ktor istemcisiyle yazıldı.

## Karar 5 — Kota, cihaz kimliğine bağlanır; adres kotası korunur

`/api/v1/auth/token` uç noktası da kotaya tabidir.

- **Gerekçe:** Bu uç nokta korumasız olsaydı, Play Integrity kotası (ve
  dolayısıyla faturası) sınırsız zorlanabilirdi. Adres kotası kimlik
  doğrulamadan **önce** uygulanır — ADR-0006'daki gerekçenin aynısı.
- Play Integrity kararı kalıcı bir cihaz tanımlayıcısı içermez (bilinçli bir
  gizlilik tasarımıdır). Kota anahtarı belirteçten türetilen opak bir özettir;
  asıl koruma erişim belirtecinin kısa ömrü ve adres başına sınırdır.

## Sonuçlar

### Olumlu

- ADR-0006 Karar 4 artık uygulanmış durumda; üretim profili paylaşılan anahtar
  kullanmıyor.
- Mevcut kontrat paritesi korunuyor: QA fikstürü ve TestSprite planı
  `shared-key` modunda değişmeden koşuyor.
- Karar mantığı Google hesabı olmadan test edilebiliyor (110 backend testi).

### Riskler ve açık kalanlar

- **Gerçek Play Integrity çağrısı canlı API'ye karşı koşulmadı.** Servis hesabı
  oluşturulduğunda staging'de uçtan uca doğrulanmalıdır (issue #1, Faz E).
- **(4 Eyl 2026)** Aynı boşluk Google ID token doğrulaması için de geçerli:
  testler kendi ürettiği RSA anahtar çiftini kullanıyor, Google'ın gerçek
  JWKS'ine karşı hiç koşulmadı (ADR-0021).
- **(4 Eyl 2026)** Karar 3'ün "belirteç bellekte tutulur, diske yazılmaz"
  tercihi #103 ile bir sınıra dayandı: Google ID token'ı **arka planda
  yenilenemez** (Credential Manager Activity ve ön plan ister), yani hesap bağlı
  belirteç ilk yenilemede cihaz bağlı belirtece düşer. #103'te zararsız çünkü
  sunucuda hesaba bağlı işlev yok; **#104 bu tasarımı olduğu gibi kullanamaz** ve
  bu kararı yeniden değerlendirmek zorunda kalacak.
- İstemci ayağı (Play Integrity belirteci alma ve `Authorization` başlığı
  gönderme) **issue #7 kapsamındadır**; bu ADR yalnız sunucu ayağını kapsar.
- Kota hâlâ bellek içidir ve tek örneğe özgüdür (ADR-0006 Karar 4'ün notu
  geçerliliğini koruyor); yatay ölçeklemede paylaşılan sayaca taşınmalıdır.
