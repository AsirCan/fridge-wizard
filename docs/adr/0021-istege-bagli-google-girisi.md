# ADR-0021 — İsteğe Bağlı Google ile Giriş

- Durum: Kabul edildi
- Tarih: 4 Eylül 2026
- Kapsam: Issue #103
- İlişkili: ADR-0006 Karar 4 (kısmen değiştirir), ADR-0008 (genişletir), ADR-0018 Karar 4
- Bağlam: Telefon değiştiren kullanıcı bugün her şeyini kaybediyor — tarifler,
  kiler ve alışveriş listesi yalnız cihazdaki Room veritabanında (ADR-0002).
  Bulut senkronu (#104) ve abonelik hak sahipliğinin cihazlar arası taşınması
  (#105) bir hesap kimliği olmadan yapılamaz.

  ADR-0006 Karar 4 "zorunlu kullanıcı hesabı"nı bilinçle reddetmişti ve o
  gerekçe **hâlâ geçerli**: hesap, "aç ve kullan" vaadine sürtünme ekler ve
  KVKK/Data Safety yüzeyini kişisel veriyle genişletir. Değişen tek şey
  karşılığında ne aldığımız.

## Karar 1 — Giriş isteğe bağlıdır; hiçbir işlevi kilitlemez

Girişsiz kullanıcı bugünkü **tüm** akışları kullanmaya devam eder. Giriş ekranı
bir kapı değildir; Ayarlar'dan açılan bir tam ekrandır ve alt gezinmede yeri
yoktur.

- **Gerekçe:** ADR-0006 Karar 4'ün reddettiği şey *zorunlu* hesaptı. İsteğe
  bağlı giriş o gerekçeyi bozmuyor — sürtünme yalnız fayda isteyen kullanıcıya
  düşüyor.
- **Reddedilen seçenekler:**
  - **Zorunlu giriş:** ADR-0006 Karar 4'ün aynı gerekçesiyle reddedildi.
  - **Tanıtım (onboarding) son sayfasında giriş adımı:** keşfedilebilirliği
    artırırdı ama ilk açılışa sürtünme eklerdi; "aç ve kullan" vaadinin en
    kırılgan olduğu an tam orası.
  - **E-posta + parola:** parola saklama, sıfırlama akışı ve sızıntı sorumluluğu
    getirir; Google zaten cihazda oturum açmış durumda.
- **Sonuç:** `AccountUiState.signedInEmail == null` normal çalışma durumudur ve
  hiçbir yerde hata olarak ele alınmaz.

## Karar 2 — ID token doğrulaması kütüphanesiz yapılır

Google'ın ID token'ı JVM'in kendi kriptosuyla doğrulanır: JWKS Ktor istemcisiyle
çekilir, `n`/`e` çiftinden `KeyFactory` ile RSA açık anahtarı kurulur, imza
`java.security.Signature` ile doğrulanır.

- **Gerekçe:** ADR-0006 Karar 5 `:backend` modülünün hosting'e özgü bağımlılık
  taşımamasını, ADR-0008 Karar 2 ise tek algoritmalı bir doğrulama için JWT
  kütüphanesi eklenmemesini şart koşuyor. `AccessTokenProvider` zaten RS256
  **imzalıyor**; burada aynı şeyin doğrulama yönü yazıldı.
- **Reddedilen seçenekler:** `google-api-client` (hazır `GoogleIdTokenVerifier`
  ama büyük geçişli bağımlılık ağacı ve Google'a özgü bir bağımlılık),
  `nimbus-jose-jwt` (Google'a özgü değil ama yine yeni bir kripto bağımlılığı).
- **`alg` beyaz listeyle okunur.** `AccessTokenService` kendi belirtecinde
  algoritmayı hiç okumuyor çünkü tek imzalayan biziz. Burada imzalayan Google ve
  `kid` rotasyonu var, yani header okunmak **zorunda**. Beyaz liste olmadan
  `alg: none` (imzasız kabul) ve `HS256` (açık anahtarı HMAC sırrı sanma)
  saldırıları açılırdı. İkisi de testle sabitlendi.
- **`aud` = web client ID.** Kontrol edilmezse **başka bir uygulamaya verilmiş**
  token bu serviste geçerli olur. Doğrulamanın en kritik adımı budur.
- **`azp` doğrulanmıyor.** Yapmak üç ayrı Android client ID'sini (debug,
  staging, release) sunucu yapılandırmasına sokmayı gerektirirdi ve `aud`
  kontrolü zaten "bu token bizim projemiz için üretildi" garantisini veriyor.
  Bilinçli bir eksikliktir.
- **Sonuç:** Bilinmeyen `kid` yeniden çekme tetikler; rastgele `kid` üreten
  birinin servisi Google'a yönlendirilmiş bir yük üretecine çevirmemesi için
  zorunlu yeniden çekmeler arasında beş dakikalık pencere vardır.

## Karar 3 — Nonce sunucudan gelir ve durum tutmaz

`POST /api/v1/auth/nonce` HMAC ile imzalanmış bir nonce üretir; Credential
Manager onu Google'a verir, Google `nonce` talebine yazar ve sunucu takas
sırasında kendi verdiği değerle karşılaştırır.

- **Gerekçe:** Nonce olmadan, ele geçirilmiş bir ID token kalan ömrü boyunca
  (≈1 saat) tekrar tekrar sunulabilir. Nonce bu pencereyi iki dakikaya indirir.
- **Durum tutulmaması zorunlu:** Redis bu depoda isteğe bağlıdır. Bellek içi bir
  nonce deposu, çok örnekli dağıtımda A örneğinin verdiği nonce'u B örneğinin
  tanımaması demektir — giriş rastgele başarısız olur ve teşhisi pahalıdır.
- **Tek kullanımlık katman koşulludur:** Redis varsa `SET … NX PX` ile eklenir;
  yoksa atlanır ve **yüksek sesle loglanır**. ADR-0018 Karar 2'nin aynı tercihi.
- **Nonce anahtarı `AUTH_TOKEN_SECRET`'ten alan ayrımıyla türetilir**
  (`HMAC(secret, "fw-nonce-v1")`): yeni bir zorunlu ortam değişkeni, yeni bir
  yanlış yapılandırma yolu demektir.
- **Sonuç:** Giriş akışı bir ek gidiş-dönüş ödüyor. Nonce ekran açılışında ön
  yüklenmiyor: hesap ekranını yalnız e-postasını görmek ya da çıkış yapmak için
  açan kullanıcıya bedava bir ağ isteği ödetmek istemiyoruz.

## Karar 4 — Erişim belirteci iki talep taşır; kota hesaba bağlanır

`sub` bütünlükten (Play Integrity), `uid` hesaptan gelir. **İki farklı soruya
cevap verirler** — "bu gerçek uygulamamız mı" ve "hangi hesap" — bu yüzden ikisi
de taşınır ve biri diğerinin yerine geçmez. Play Integrity doğrulaması giriş
eklendikten sonra da **zorunlu** kalır.

`uid = HMAC-SHA256(ACCOUNT_ID_SALT, googleSub)`.

- **Gerekçe:** ADR-0008 Karar 2 "belirteç kişisel veri taşımaz" diyor. Google
  `sub` hesaba özgü, kalıcı ve Google tarafında geri çözülebilir bir
  tanımlayıcıdır; ham hâlde yazmak o cümleyi bozardı.
- **`ACCOUNT_ID_SALT` `AUTH_TOKEN_SECRET`'ten türetilmez** (nonce anahtarının
  aksine). Rotasyon semantikleri karşıt: `AUTH_TOKEN_SECRET` istendiği zaman
  döndürülebilir — belirteçler 15 dakika yaşıyor, en kötüsü kullanıcı bir kez
  yeniden takas yapar. `ACCOUNT_ID_SALT` ise kalıcı kimliği belirler ve döndüğü
  an tüm hesap kimlikleri değişir. İkisini aynı sırra bağlamak, rutin bir
  güvenlik işlemini sessiz bir veri kaybına çevirirdi.
- **Yan fayda — dürüst kayıt:** kimlik bazlı kota bugüne kadar fiilen
  çalışmıyordu. `PlayIntegrityVerifier` cihaz kimliğini bütünlük **belirtecinin**
  SHA-256'sından türetiyor; Play Integrity her istekte farklı belirteç
  döndürdüğü için `device:` anahtarı her takasta değişiyordu. Gerçekte bağlayıcı
  olan tek kota `ip:` idi. Google hesabı, projeye **ilk kez kalıcı bir kota
  kimliği** kazandırıyor.
- **Sonuç:** Giriş yapan kullanıcı çıkış yaparak taze bir kotaya geçebilir. Bu
  bugünkü durumdan **kötü değil** (bugün zaten herkes 15 dakikada bir taze kovaya
  geçiyor) ve `ip:` kotası her iki durumda da duruyor.

## Karar 5 — Cihazda yalnız oturum göstergesi ve e-posta saklanır

`account_session` adlı **ayrı** bir DataStore dosyasında yalnız e-posta tutulur.
Google `sub`, görünen ad ve avatar saklanmaz. Erişim belirteci ve ID token
hiçbir koşulda diske yazılmaz (ADR-0008 korunuyor).

- **Gerekçe (e-posta neden saklanıyor):** "giriş yapıldı" tek başına yetersiz
  bilgidir; birden çok Google hesabı olan kullanıcı hangi hesabı bağladığını
  göremezdi. Bu, cihazda duran ilk kişisel veridir ve gizlilik belgelerine
  yazılmıştır.
- **Ayrı dosya olmasının üç sebebi:**
  1. `UserPreferencesRepository.clear()` tüm anahtarları siliyor; oturum aynı
     dosyada olsaydı sahibinin haberi olmadan silinir ve silme akışının
     sahipliği belirsizleşirdi.
  2. `backup_rules.xml` / `data_extraction_rules.xml` `datastore/` dizininin
     tamamını yedekliyor. Oturum oraya girerse yedekten dönen cihazda "giriş
     yapılmış" görünür ama sunucuda karşılığı olmazdı. Ayrı dosya tek satırla
     dışlanabiliyor.
  3. "Uygulama istemcide sır saklamaz" cümlesi böylece yazı olmaktan çıkıp
     yapısal hâle geliyor.
- **Reddedilen seçenek:** yalnız `isSignedIn` bayrağı saklamak. Gizlilik yüzeyi
  sıfır kalırdı ama ekran, iki hesabı olan kullanıcı için dilsiz olurdu.
- **Sonuç:** Data Safety formunun "e-posta" satırı ve iki gizlilik politikası
  güncellendi.

## Karar 6 — Çıkış cihazdaki veriyi silmez; "tüm verilerimi sil" oturumu da siler

Çıkış yalnız oturum kaydını ve bellekteki erişim belirtecini temizler.
`ClearAllUserDataUseCase` ise `AccountRepository.clear()`'ı da çağırır.

- **Gerekçe:** Giriş isteğe bağlı olduğu için girişsiz kullanıcı zaten aynı
  veriye sahip; çıkışta silmek, bir kez giriş yapmış olanı girişsiz kullanıcıdan
  **daha kötü** duruma düşürürdü.
- **Belirteç de düşürülür:** düşürülmeseydi uygulama silme/çıkış sonrası 15
  dakika daha "o hesap" olarak konuşmaya devam ederdi.
- **Kullanıcıya doğru söylenir:** bu bir cihazdan çıkıştır; Google hesabındaki
  veriyi silmez ve sunucudaki hesabı kapatmaz. Bu cümle hem çıkış onay
  diyaloğunda hem hesap ekranında yazılıdır.

## Karar 7 — #106 yayın öncesi P0 blocker'dır

#103 **production kanalına** #106 (hesap ve veri silme) kapanmadan çıkmaz.
Internal ve staging kanalları serbesttir.

- **Gerekçe:** Hesap açan bir uygulamadan Play, uygulama içi **ve** web
  üzerinden hesap silme yolu istiyor; `docs/data-safety.md` bunu zaten önceden
  kaydetmişti. Data Safety formu silme URL'si olmadan doldurulamıyor.
- **Ek ürün notu:** #103 tek başına kullanıcıya görünür bir fayda sunmuyor —
  giriş yapan kullanıcı hiçbir şey kazanmıyor, senkron #104'te. Bu, hem mağaza
  incelemesinde ("neden hesabımı istiyorsunuz?") hem kullanıcı güveninde bir
  risktir. Ürün sahibinin kararı, ama kayda geçirilmiştir.

## Sonuçlar

### Olumlu

- #104 ve #105'in dayanacağı kalıcı kimlik kuruldu.
- Kota ilk kez kalıcı bir kimliğe bağlanabiliyor (Karar 4).
- Bağımlılık disiplini korundu: `:backend` hâlâ hosting'e ve Google'a özgü SDK
  taşımıyor.
- Girişsiz kullanım hiç değişmedi; geriye uyumluluk testlerle sabitlendi.

### Riskler ve açık kalanlar

- **Google ID token arka planda yenilenemez.** Yeni bir ID token Credential
  Manager çağrısı, o da Activity ve ön plan gerektirir. Hesap bağlı erişim
  belirteci **ilk yenilemede (≤15 dk)** cihaz bağlı belirtece düşer. #103
  kapsamında kabul edilebilir çünkü sunucuda hesaba bağlı hiçbir işlev yok — ama
  **#104 bu tasarımı olduğu gibi kullanamaz**: ya cihazda uzun ömürlü bir
  yenileme kimlik bilgisi (ADR-0008'in "belirteç yalnız bellekte" kararının
  gözden geçirilmesi) ya da sunucu tarafında oturum durumu gerekir. Karar
  #104'ün ADR'sine bırakılmıştır.
- **`ACCOUNT_ID_SALT` rotasyonu** tüm hesap kimliklerini geçersiz kılar; #104
  sunucuda veri tutmaya başladığında bu bir migrasyon borcudur.
- **Gerçek Google JWKS'ine karşı doğrulama yapılmadı.** Backend testleri kendi
  ürettiği anahtar çiftini kullanıyor; staging'de elle doğrulanmalıdır. ADR-0008
  "Riskler" bölümündeki Play Integrity boşluğunun aynısı.
- **Debug derlemesinde giriş kapalıdır** (`AUTH_MODE=shared-key`; sunucu
  `/auth/token` ve `/auth/nonce` yayımlamıyor). Mock'lanmış bir giriş,
  çalışmayan bir şeyi çalışıyor gibi göstermek olurdu.
- **Android OAuth client kaydı dört ayrı girdi ister:** debug keystore, staging
  (`applicationIdSuffix = ".staging"` → **ayrı paket adı**), upload key ve Play
  App Signing sertifikası (ADR-0007). Sonuncusu unutulursa giriş **yalnız
  Play'den kurulan sürümde** çalışmaz ve hiçbir yerel testte görünmez.
