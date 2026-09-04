# Google ile Giriş — Uygulama Planı

> Kuruluş: 4 Eylül 2026 (issue #103, ROADMAP gelir modeli fazı).
> Bu belge **planı** taşır; mimari kararın kendisi ADR-0021'e yazılacaktır.
> Belge #103'ün yerine geçmez — ilerleme o issue'ya işlenir.

## Bağlam

Telefon değiştiren kullanıcı bugün her şeyini kaybediyor: tarifler, kiler ve
alışveriş listesi yalnız cihazdaki Room veritabanında (ADR-0002). Bulut senkronu
(#104) ve abonelik hak sahipliğinin cihazlar arası taşınması (#105) bir hesap
kimliği olmadan yapılamaz.

`ADR-0006 Karar 4` "zorunlu kullanıcı hesabı"nı bilinçle reddetmişti:

> **Zorunlu kullanıcı hesabı (Firebase Auth vb.):** Güçlü kimlik verir ama ürün
> "aç ve kullan" vaadine sürtünme ekler ve KVKK/Data Safety yüzeyini kişisel
> veriyle genişletir. MVP için maliyeti faydasından yüksek.

Bu gerekçe **hâlâ geçerli**. Değişen tek şey karşılığında ne aldığımız. Bu yüzden
giriş **isteğe bağlıdır**: girişsiz kullanıcı bugünkü her şeyi yapmaya devam eder
ve giriş hiçbir işlevi kilitlemez.

### Verilen ürün kararları

Aşağıdakiler 4 Eylül 2026'da ürün sahibi tarafından karara bağlandı; plan bunların
üzerine kuruludur.

| # | Karar |
|---|---|
| 1 | Kapsam yalnız **#103**. Bulut senkronu (#104) ve hesap silme (#106) ayrı işlerdir. |
| 2 | Backend ID token doğrulaması **kütüphanesiz**: JVM `java.security.Signature` + Ktor istemcisiyle JWKS. |
| 3 | Çıkışta cihazdaki veri **kalır**; çıkış yalnız belirteci ve oturum kaydını siler. |
| 4 | UI: Ayarlar'da "Hesap" bölümü + ayrı tam ekran `AccountRoute`. |
| 5 | Cihazda **e-posta saklanır** — kullanıcı hangi hesapla girdiğini görsün diye. |

## Keşifte bulunan, planı değiştiren dört şey

**1. Kimlik bazlı kota bugün fiilen çalışmıyor.** `PlayIntegrityVerifier.kt:141`
`opaqueDeviceId(integrityToken)` = bütünlük **belirtecinin** SHA-256'sı. Play
Integrity her istekte farklı belirteç döndürdüğü için `sub` her takasta değişiyor;
`device:<sub>` kota anahtarı 15 dakikada bir sıfırlanıyor. Gerçekte bağlayıcı olan
tek kota `ip:`. Google hesabı, projeye **ilk kez kalıcı bir kota kimliği**
kazandırıyor — ADR-0021'e yan fayda olarak yazılır.

**2. `AppNavigationScaffold` değişmiyor.** `AppNavigationScaffold.kt:115`
`navigationVisible = selected != null` diyor. `AccountRoute`'u
`topLevelDestinations` listesine **eklememek** gezinme çubuğunu zaten gizler —
Pantry ve Onboarding ile aynı mekanizma.

**3. `LayerDependencyTest.ALLOWED` değişmiyor.** `presentation/account/` üst düzey
paket değil. Ayrıca `presentation` katmanının androidx import etmesi yasak değil;
yasak yalnız `domain` için (`LayerDependencyTest.kt:123`). Credential Manager'ı
`presentation` altına koymanın repoda emsali var: `CameraAvailabilityChecker`,
`presentation/camera` altında bir `fun interface` olarak Context ile sağlanıyor.

**4. "Hesapsız" iddiaları hiçbir kapıya bağlı değil.** `StoreListingTest` yalnız
karakter sınırı, blok varlığı ve BMP-dışı karakter denetliyor. `store-listing.md`
(30, 68, 103, 140, 172), `privacy-policy.md` (166, 177) ve `data-safety.md` (31)
elle değiştirilmezse **sessizce yalan söylemeye başlar**. Bu deponun her kapısı tam
olarak böyle bir "yazıydı, kapı değildi" durumundan doğdu; bu yüzden yeni bir kapı
öneriliyor (bkz. Belgeler).

## Mimari

### İstemci — Activity context sorunu

`CredentialManager.getCredential()` sistem diyaloğu açar ve **Activity context**
ister. ViewModel'e Context koymak `@HiltViewModel` ile mümkün değil ve ViewModel
testlerini Robolectric'e mahkûm ederdi. Çözüm: **effect ile dışarı çık, action ile
geri gel.**

```
SignInClicked -> VM nonce'u alır -> sendEffect(LaunchGoogleSignIn(nonce))
  -> AccountScreen effect'i yakalar, rememberGoogleIdTokenRequester()'ı çağırır
  -> CredentialReceived(idToken, nonce) | CredentialFailed(reason)
  -> VM: repository.signIn(idToken, nonce)
```

`androidx.credentials` importlarının **tamamı** tek dosyada tutulur:
`presentation/account/GoogleSignInRequester.kt`. `AccountViewModel` ve
`AccountContract` Credential Manager'ı hiç görmez — ViewModel testleri saf JVM'de,
elle yazılmış fake'lerle koşar (repo MockK kullanmıyor). Durumsuz `AccountContent`
requester'ı bilmez, böylece üç ekran kapısı onu sorunsuz çizer.

**Opsiyon `GetSignInWithGoogleOption` olmalı**, `GetGoogleIdOption` değil. Ürün
kararı "kullanıcı bilinçli olarak düğmeye basıyor"; `filterByAuthorizedAccounts` ve
`setAutoSelectEnabled` bu akışta yoktur ve olmamalıdır — otomatik seçim,
kullanıcının hangi hesapla giriş yaptığını görmeden giriş yapmasıdır.

Sunucudan gelen nonce **birebir** geçilir; istemcide hash'lenmez.

### İstemci — istisna eşlemesi

`GoogleSignInRequester` istisnaları `presentation/account` içinde tanımlı bir enum'a
indirger; ViewModel yalnız enum görür.

| İstisna | Enum | UI davranışı |
|---|---|---|
| `GetCredentialCancellationException` | `CANCELLED` | **Hata gösterme**, idle'a dön — kullanıcı kendi vazgeçti |
| `NoCredentialException` | `NO_ACCOUNT` | "Bu cihazda kullanılabilir Google hesabı yok" |
| `GetCredentialProviderConfigurationException` | `PROVIDER_UNAVAILABLE` | Play Hizmetleri yok ya da eski; `IntegrityUnavailableException` ile aynı sınıf durum |
| `GetCredentialUnsupportedException` | `UNSUPPORTED` | Aynı metin ailesi, ayrı enum — QA ayırt edebilsin |
| `GetCredentialInterruptedException` | `TRANSIENT` | "Tekrar deneyin" |
| Diğer `GetCredentialException` | `UNKNOWN` | Genel metin; **ham istisna mesajı UI'a taşınmaz** |

ID token alındıktan **sonraki** hatalar mevcut `AppError` üzerinden akar; yeni bir
yol açılmaz.

### İstemci — veri katmanı

**Ayrı DataStore dosyası: `account_session`**, `user_preferences` değil. Üç neden:

1. `DataStoreUserPreferencesRepository.clear():89` `preferences.clear()` ile **tüm
   dosyayı** siliyor. Oturum aynı dosyada olsaydı "tüm verilerimi sil" onu sahibinin
   haberi olmadan silerdi ve silme akışının sahipliği belirsizleşirdi.
2. `backup_rules.xml` ve `data_extraction_rules.xml` `datastore/` dizininin
   **tamamını** buluta yedekliyor ve cihazdan cihaza aktarıyor. Oturum oraya girerse
   yeni cihazda "giriş yapılmış" görünür ama sunucuda karşılığı olmaz. Ayrı dosya,
   iki XML'e birer
   `<exclude domain="file" path="datastore/account_session.preferences_pb" />`
   satırıyla dışarıda bırakılır (allowlist içinde `exclude`, `include`'u ezer).
3. Her iki XML de "uygulama istemcide sır saklamaz" diyor; ayrı dosya bu cümlenin
   doğru kalmasını yapısal hale getirir.

Saklanan alan **yalnız e-posta**dır. Google `sub` saklanmaz (eşlemeyi sunucu tutar),
görünen ad saklanmaz, avatar saklanmaz — göstermek için görsel yükleme kütüphanesi ve
Google'a ek istek gerekirdi, bu da "üçüncü taraf isteği yok" duruşunu zayıflatırdı.
ID token ve erişim belirteci **kesinlikle** saklanmaz (ADR-0008).

### Backend — ID token doğrulama, kütüphanesiz

Emsal depoda mevcut: `AccessTokenProvider.kt:85` RS256 **imzalıyor**, JVM
kriptosuyla. Burada aynı şeyin doğrulama yönü yazılıyor.

**`security/GoogleJwks.kt`** — `GoogleJwksProvider.keyFor(kid): RSAPublicKey?`

- `n` ve `e` base64url'dir: `BigInteger(1, bytes)` -> `RSAPublicKeySpec` ->
  `KeyFactory.getInstance("RSA")`. **İşaret parametresi 1 zorunludur:**
  `BigInteger(bytes)` ilk bayt `0x80` ve üzeriyse negatif sayı üretir ve doğrulama
  sessizce hep başarısız olur.
- Yalnız `kty == "RSA"` ve varsa `alg == "RS256"`, `use == "sig"` anahtarlar alınır.
- Yanıtın `Cache-Control: max-age` değerine uyulur; yoksa varsayılan bir saat.
- Bilinmeyen `kid` -> tek seferlik yeniden çekme, ama `minRefetchInterval` (5 dk) ile
  sınırlı: rastgele `kid` üreten bir saldırgan dakikada bir Google isteğinden
  fazlasını tetikleyemez. Eşzamanlı çağrılar `Mutex` ile tek çekmede birleşir
  (`ServiceAccountTokenProvider` deseni).
- JWKS'e ulaşılamıyorsa `UPSTREAM_TIMEOUT` fırlatılır, **`INVALID` değil** —
  `PlayIntegrityVerifier.kt:60-68` gerekçesinin aynısı: ağ hatası "token sahte"
  demek değildir ve kullanıcı yanlış bilgilendirilmemelidir.

**`security/GoogleIdTokenVerifier.kt`** — doğrulama sırası, her adım zorunlu:

1. Üç parçaya böl; parça sayısı üç değilse red.
2. Header'daki `alg` **beyaz listeyle** okunur: yalnız `RS256`. `none` ve `HS256`
   doğrudan reddedilir — aksi halde klasik algoritma karıştırma saldırısı açılırdı.
3. `kid` ile açık anahtar bulunur; yoksa tek seferlik yeniden çekme.
4. `Signature.getInstance("SHA256withRSA")` ile imza doğrulanır.
5. **İmza geçtikten sonra** talepler okunur: `iss` iki geçerli değerden biri
   (`accounts.google.com`, `https://accounts.google.com`), `aud` = web client ID,
   `exp` ve `iat` (±2 dk skew), `nonce` (sabit süreli karşılaştırma,
   `MessageDigest.isEqual`), `sub` boş değil.
6. `VerifiedAccount(subject)` döner. `email`, `name`, `picture` **okunmaz bile** —
   okunmayan veri loglanamaz.

JSON ayrıştırma `kotlinx.serialization` `parseToJsonElement` ile yapılır, regex ile
değil: `AccessTokenService` kendi ürettiği üç alanlık yükü okuduğu için regex
kullanabiliyor, burada yük dışarıdan geliyor.

`azp` (Android OAuth client ID) doğrulaması **bilinçli olarak yapılmıyor**: üç ayrı
Android client ID'sini (debug, staging, release) sunucu yapılandırmasına sokmayı
gerektirirdi ve `aud` kontrolü zaten "bu token bizim projemiz için üretildi"
garantisini veriyor. Bu bir karardır, ADR-0021'e yazılır.

### Backend — nonce

**Yeni uç nokta `POST /api/v1/auth/nonce`.** Mevcut `/auth/token` yanıtına iliştirmek
yanlış olurdu: sıra ters — nonce ID token'dan **önce** gerekli, `/auth/token` ise ID
token'ı **taşıyan** istektir. Hiç takas yapmamış bir kullanıcıda iliştirilmiş nonce
hiç bulunmazdı.

**Durumsuz HMAC nonce.** Redis bu depoda isteğe bağlıdır
(`ServerConfig.quotaRedisUri` null olabilir); bellek içi bir nonce deposu, çok
örnekli dağıtımda A örneğinin verdiği nonce'u B örneğinin tanımaması demektir ve
giriş rastgele başarısız olur — teşhisi pahalı bir arıza sınıfı.

```
nonce = base64url(random16).base64url(exp).base64url(HMAC-SHA256(secret, random16||exp))
```

- Sır `AUTH_TOKEN_SECRET`'ten **alan ayrımıyla** türetilir:
  `HMAC(AUTH_TOKEN_SECRET, "fw-nonce-v1")`. Yeni zorunlu ortam değişkeni eklemez —
  her yeni env, yeni bir yanlış yapılandırma yoludur.
- TTL **iki dakika**: kullanıcının hesap seçme süresi sığar, replay penceresi dar kalır.
- Tek kullanımlık katman: `QuotaStore` (Redis) yapılandırılmışsa
  `SET fw:nonce:<özet> 1 NX PX <ttl>`; anahtar zaten varsa reddedilir. Redis yoksa bu
  katman atlanır ve **loglanır** — `buildRateLimiter` deseninin aynısı: sessizce zayıf
  çalışma yok, yüksek sesle uyarı var.
- Kota `/auth/token` gibi **kimlik doğrulamadan önce `ip:` bazında** uygulanır. Uç
  nokta yalnız `tokenIssuer != null` iken yayımlanır; `shared-key` modunda 404 döner,
  böylece `ContractParityTest` ve QA fikstürü etkilenmez.

Nonce'un gidiş-dönüş maliyeti sıfırlanabilir: nonce düğmeye basıldığında değil,
`AccountRoute` açıldığında önden çekilir ve state'te tutulur.

### Backend — belirteç iki talep taşır

Play Integrity "bu istek gerçek uygulamamızdan mı geliyor?" sorusuna, Google hesabı
"hangi hesap?" sorusuna cevap verir. İki farklı soru, ikisi de gerekli.

```kotlin
ClientIdentity(id = if (uid != null) "account:$uid" else "device:$sub", accountId = uid)
```

`uid` = `HMAC-SHA256(ACCOUNT_ID_SALT, googleSub)` kısaltılmış hex olarak taşınır. Ham
`sub`, ADR-0008 Karar 2'nin "belirteç kişisel veri taşımaz" cümlesini bozardı.
`QuotaKeyBuilder` **değişmez** — girdiyi bilmeden HMAC'liyor.

**Mevcut kodda düzeltilecek enjeksiyon yüzeyi:** `AccessToken.kt:50` yükü elle string
interpolation ile kuruyor. Bugün `deviceId` base64url olduğu için güvenli, ama `uid`
eklenince alan sayısı ikiye çıkar ve kural yazıya bağlanmalıdır: `issue()` başında
`require(Regex("[A-Za-z0-9_-]{1,64}").matches(value))`.

## PR sırası

| PR | İçerik | Bağımlılık | Tek başına merge |
|---|---|---|---|
| 1 | Bağımlılıklar + lisans kapısı + `docs/licenses.md` + ProGuard kuralı | — | Evet — kod yok; kapının ne dediği erken öğrenilir |
| 2 | `GoogleJwksProvider` + `GoogleIdTokenVerifier` + testleri (hiçbir yere bağlı değil) | — | Evet — saf ekleme |
| 3 | `AuthNonceService` + `/auth/nonce` + `TokenIssuer`/`AccessTokenService`/`ClientIdentity` + `openapi.yaml` | 2 | Evet — geriye uyumlu |
| 4 | `AccountRepository` + DataStore + `AccessTokenManager.signIn` + DI + `ClearAllUserDataUseCase` + yedekleme XML'leri | 3 | Evet — UI yok |
| 5 | `presentation/account/` üçlemesi + `GoogleSignInRequester` + TR/EN metinler + NavHost + Ayarlar + **üç ekran kapısı** + `ProcessDeathCoverageTest.EXEMPT` | 4 | **Hayır** — üç kapı aynı PR'da olmalı |
| 6 | Altın görüntüler — Actions -> Screenshot Record (Linux) | 5 | Ayrı; Windows'ta üretilemez |
| 7 | ADR-0021 + gizlilik/data-safety/store-listing + yeni kapı + `TEST_LOG.md` + `ROADMAP.md` | 5 | Evet, ama 5'ten **sonra** |
| 8 | Cihaz testi (`AccountSignInFlowTest`) | 5 | Evet |

**PR-1'in sırası kritiktir.** Önce yalnız bağımlılıklar eklenir, kod yazılmaz;
`gradlew.bat :app:assembleDebug` koşulur. aboutLibraries `strictMode = FAIL` ile ihlal
eden her `group:artifact` ve lisans anahtarını listeler; `ANDROID_SDK_LICENSED_LIBRARIES`
**çıktıdan birebir** genişletilir. Tahminle yazılan bir satır ya fazladan izin verir ya
eksik kalır; ikisi de sessizdir.

## Değişecek dosyalar

**Yeni — istemci**

- `presentation/account/AccountContract.kt`, `AccountViewModel.kt`, `AccountScreen.kt`, `GoogleSignInRequester.kt`
- `domain/repository/AccountRepository.kt`, `data/preferences/DataStoreAccountRepository.kt`
- `core/model` altında `AccountSession`
- `app/src/test/.../testing/FakeAccountRepository.kt` ve ViewModel/repository testleri
- `app/src/androidTest/.../AccountSignInFlowTest.kt`

**Yeni — backend**

- `security/GoogleJwks.kt`, `security/GoogleIdTokenVerifier.kt`, `security/AuthNonceService.kt`
- `backend/src/test/.../security/GoogleIdTokenVerifierTest.kt`, `AuthNonceServiceTest.kt`

**Değişen**

- `data/remote/auth/AccessTokenManager.kt` — `AuthTokenRequestDto`'ya iki opsiyonel alan
  ve `signIn()`. Yeni belirteç doğrudan `cached`'e yazılır (mutex altında); kimlik
  değiştiği an eski belirteç düşer, yoksa kota yanlış kovaya yazılırdı.
- `di/AuthTokenService.kt` — `@POST("api/v1/auth/nonce")`. **Nonce çağrısı
  `provideAuthApi()`'deki ayrı, interceptor'sız `OkHttpClient` üzerinden gitmelidir;**
  ana istemciye konursa belirteç almak için nonce, nonce için belirteç zinciri kurulur.
- `di/NetworkModule.kt`, `di/DataModule.kt` — `@Provides @Singleton` (repo `@Binds` kullanmıyor).
- `domain/usecase/ClearAllUserDataUseCase.kt` — kurucuya
  `private val account: AccountRepository`, gövdeye `account.clear()`.
  `UserDataDeletionCoverageTest.kt:105-106` regex'leri tam olarak bu ikisini arıyor.
- `presentation/navigation/FridgeWizardNavHost.kt` — `@Serializable data object AccountRoute`
  ve `composable<AccountRoute>`. `topLevelDestinations`'a **eklenmez**.
- `presentation/settings/SettingsContract.kt`, `SettingsScreen.kt`, `SettingsViewModel.kt` —
  "Hesap" bölümü, `accountEmail` alanı, `onNavigateToAccount` lambda'sı.
- `presentation/common/AppErrorMessages.kt` — `AccountSignInError.toMessageRes()`
  (`IngredientInputError` deseni). `AppError.toMessageRes()` **değişmez**: yeni sunucu
  kodları 403 olduğu için `AppError.Unauthorized`'a düşüyor (ADR-0008 Karar 3).
- `res/values/strings.xml` ve `res/values-tr/strings.xml` — **ikisine birden**.
- `res/xml/backup_rules.xml`, `res/xml/data_extraction_rules.xml` — `account_session` dışlaması.
- `app/build.gradle.kts` — lisans listesi ve
  `buildInput("google.web.client.id", "GOOGLE_WEB_CLIENT_ID")` (mevcut `api.url.*` deseni).
- Backend: `Routing.kt`, `contract/AuthDtos.kt`, `contract/ApiError.kt`
  (`GOOGLE_ID_TOKEN_INVALID`, `GOOGLE_NONCE_INVALID` — **403**, istemci değişikliği
  gerekmesin diye), `Application.kt` (`ServerConfig.googleWebClientId`).

## Kapılar

| Kapı | Ne ister |
|---|---|
| `ScreenGateCoverageTest` | `ScreenScreenshotTest`, `ScreenA11yTest`, `AdaptiveLayoutTest` üçüne **aynı adlı** testler: `accountSignedOut`, `accountSignedIn`, `accountSignInError`. Adaptifte `topLevel = false`, `requiredTags = ["back_button", "google_sign_in_button"]` |
| `ProcessDeathCoverageTest` | `AccountViewModel` -> `EXEMPT`, gerekçesiyle: ekranda kullanıcının yazdığı alan yok, oturum DataStore'da kalıcı. Giriş akışının ara durumu (nonce, `isSigningIn`) bilerek korunmaz: nonce'un ömrü iki dakikadır ve süreç ölümünden sonra geri yüklenen bir nonce büyük olasılıkla geçersizdir — korumak, akışı "geçersiz nonce" hatasıyla başlatmak olurdu |
| `UserDataDeletionCoverageTest` | `AccountRepository.clear()` **hem** DataStore kaydını **hem** `AccessTokenManager.clear()`'ı çağırmalı; yoksa silmeden sonra bellekte hesap bağlı belirteç 15 dakika daha yaşar |
| `OpenApiContractTest` | **Kırılacak ve kırılmalı**: uç nokta listesine `/api/v1/auth/nonce` eklenir |
| Lisans kapısı (`strictMode = FAIL`) | PR-1 |
| `DataSafetyConsistencyTest`, `PrivacyPolicyClaimsTest` | Bkz. Belgeler |
| `LayerDependencyTest`, `AppNavigationScaffold` | **Değişmiyor** (Keşif 2 ve 3) |

## Belgeler

- **`docs/adr/0021-istege-bagli-google-girisi.md`** (yeni, yedi karar): giriş isteğe
  bağlıdır · kütüphanesiz doğrulama ve `azp`'nin neden atlandığı · durumsuz HMAC nonce ·
  belirteç iki talep taşır, kota `account:` önekine geçer (Keşif 1) · cihazda yalnız
  oturum ve e-posta · çıkış veriyi silmez, "tüm verilerimi sil" oturumu da siler ·
  **#106 yayın öncesi P0 blocker**.
- **`docs/adr/0006-...md`** — Karar 4'e "ADR-0021 ile değiştirildi" notu. Karar 4
  **iptal edilmiyor**: Play Integrity hâlâ birincil istemci kimliğidir; düşen tek şey
  "uygulamada hesap kavramı yok" cümlesidir.
- **`docs/adr/0008-...md`** — Karar 2'ye `uid` talebi, Karar 5'e hesap bazlı kota
  anahtarı; "Riskler" bölümüne ID token'ın arka planda yenilenememesi.
- **`docs/gizlilik-politikasi.md`** ve **`docs/privacy-policy.md`** — yeni bölüm:
  "Google ile giriş (isteğe bağlı)" — hangi veri, nerede, ne kadar süre, nasıl silinir.
  `privacy-policy.md:166` ve `:177` yeniden yazılır, TR karşılıklarıyla.
- **`docs/data-safety.md`** — satır 31 (e-posta -> Hayır) artık yanlış; satır 92
  ("veri silme URL'si — bugün gerekli değil") -> **ZORUNLU (#106)**.
- **`docs/store-listing.md`** — beş satır. `store:short-tr` (en çok 80 karakter)
  "Reklamsız, hesapsız." -> "Reklamsız, ücretsiz."; `store:full-tr` "Hesap açmanız
  gerekmez." -> "Hesap zorunlu değil. Uygulamanın tamamı giriş yapmadan çalışır.
  İsterseniz Google hesabınızla giriş yapabilirsiniz; ad, telefon ya da konum hiçbir
  durumda istenmez."; satır 172 ADR-0021'e referans verir. Değişiklikten sonra
  `--tests "*StoreListingTest*"` ile karakter sınırı doğrulanır.
- **`docs/licenses.md`** (issue #103 için ayrı alt başlık: hangi artefaktlar, hangi
  lisans, neden kabul edildi), **`docs/api/openapi.yaml`**, **`docs/release-signing.md`**
  (SHA-1 kontrol listesi), **`docs/backend-secrets.md`**, **`TEST_LOG.md`**, **`ROADMAP.md`**.
- **Önerilen yeni kapı** (`PrivacyPolicyClaimsTest`'e ek test): kaynak kodda
  `androidx.credentials` geçiyorsa üç gizlilik belgesi "Google hesabı" bölümünü içermek
  **zorundadır** ve `store-listing.md` içinde "hesapsız" / "no account" ifadeleri
  **geçmemelidir**. Keşif 4'ün karşılığıdır; istenirse kapsam dışı bırakılabilir.

## Doğrulama

Kapıların tamamı:

```
gradlew.bat :backend:test :shared:test :app:testDebugUnitTest lintDebug
```

Release derlemesi — **zorunlu ve CI'da koşmuyor** (`CLAUDE.md` §2):

```
gradlew.bat assembleRelease
```

Credential Manager sağlayıcı sınıflarını yansımayla buluyor; R8 onları erişilemez sayıp
atabilir. Aşağıdaki kural gereksizse zararsız, eksikse **üretimde "giriş çalışmıyor ama
debug'da çalışıyor"** sınıfı bir kusur çıkar:

```
-if class androidx.credentials.CredentialManager
-keep class androidx.credentials.playservices.** { *; }
```

Consumer rules artık kütüphaneyle geliyor olabilir; sürüm notlarından doğrulanmalıdır.
Tek kesin yol, release APK'da akışı denemektir.

Cihaz testleri (nightly, merge'i bloklamaz — sonuç elle kontrol edilir):

```
gh workflow run device-tests.yml --ref feature/103-google-ile-giris
```

**Sıra tuzağı:** PR-5 yerelde yeşil görünüp CI'da `verifyRoborazziDebug`'da düşer, çünkü
altın görüntüler yok. Doğru sıra: PR-5 -> CI kırmızı -> Screenshot Record workflow
(Linux) -> PR-6. `SettingsContent` değiştiği için mevcut `settings*` altınları da yeniden
kaydedilmelidir.

**Hiçbir testin kapsamadığı, elle doğrulanacak şey:** gerçek bir Google ID token'ıyla
uçtan uca akış. Backend testleri kendi ürettiği anahtar çiftini kullanıyor; Google'ın
gerçek JWKS'i staging'de denenmeli ve `TEST_LOG.md`'ye **koşulmayan test** olarak
yazılmalıdır — `PlayIntegrityVerifier`'ın bugünkü boşluğunun aynısı (ADR-0008 "Riskler").

## Riskler ve açık kalanlar

- **#103 tek başına kullanıcıya hiçbir şey vermiyor.** Giriş yapan kullanıcı bir şey
  kazanmıyor; senkron #104'te. Bu hem mağaza incelemesinde ("neden hesabımı
  istiyorsunuz?") hem kullanıcı güveninde risktir. **Öneri: production'a #104 ya da en
  azından #106 ile birlikte çıksın**; internal ve staging kanallarında tek başına
  yaşayabilir.
- **#106 P0 blocker.** Hesap açan uygulamadan Play, uygulama içi **ve** web üzerinden
  silme yolu istiyor; `data-safety.md:92` bunu zaten önceden kaydetmiş.
- **Google ID token arka planda yenilenemez.** Yeni bir ID token Credential Manager
  çağrısı, o da Activity ve ön plan gerektirir. Hesap bağlı erişim belirteci **ilk
  yenilemede (en fazla 15 dk)** cihaz bağlı belirtece düşer. #103 kapsamında kabul
  edilebilir, çünkü sunucuda hesaba bağlı hiçbir işlev yok. Ama **#104 bu tasarımı olduğu
  gibi kullanamaz**: ya cihazda uzun ömürlü bir yenileme kimlik bilgisi (ADR-0008'in
  "belirteç yalnız bellekte" kararının gözden geçirilmesi) ya da sunucu tarafında oturum
  durumu gerekir. Karar #104'ün ADR'sine bırakılmıştır.
- **Web Client ID** — `aud` web client ID olmalıdır, Android client ID değil. İstemcide
  `BuildConfig.GOOGLE_WEB_CLIENT_ID`; tanımsızsa boş string ve `isSignInAvailable = false`
  (`USE_REMOTE_RECIPES`'in adresin varlığından türemesiyle aynı mantık: yanlış
  yapılandırılmış bir sürüm çalışma zamanında sessizce bozulmaz, özelliği kapatır).
  Backend'de `GOOGLE_WEB_CLIENT_ID` ortam değişkeni; tanımsızsa hesap yolu kapalı kalır ve
  `logger.error` ile uyarır (`buildIntegrityVerifier` deseni). Kaynak koda girmez.
- **SHA-1 kaydı üç değil dört:** debug keystore · **staging
  (`applicationIdSuffix = ".staging"` -> ayrı paket adı, ayrı OAuth client girişi gerekir;
  kolayca atlanır)** · upload key · **Play App Signing sertifikası** (ADR-0007). Sonuncusu
  unutulursa giriş **yalnız Play'den kurulan sürümde** çalışmaz ve hiçbir yerel testte
  görünmez.
- **Debug derlemesinde giriş kapalıdır.** `AUTH_MODE=shared-key` istemcisi
  `AccessTokenManager`'ı hiç kullanmıyor, backend de `shared-key` modunda `/auth/*`
  yayımlamıyor. Mock'lanmış bir giriş, çalışmayan bir şeyi çalışıyor gibi göstermek
  olurdu — repo bunu `DeterministicIngredientRecognizer` uyarısında zaten reddetti.
  Geliştirici akışı denemek için yerelde `AUTH_MODE=integrity-token` +
  `PermissiveIntegrityVerifier` ile BFF çalıştırır.
- **`uid` HMAC tuzunun rotasyonu** tüm hesap kimliklerini geçersiz kılar; #104 sunucu
  tarafında veri tutmaya başladığında bu bir migrasyon borcudur.
- **Doğrulanacak, uydurulmayacak:** `androidx.credentials:credentials` ve
  `credentials-play-services-auth` sürümleri (**aynı sürümden** gelmeli; ayrışırlarsa
  çalışma zamanında sağlayıcı bulunamaz) ve `googleid` sürümü · `googleid` artefaktının
  lisans metadata'sı (yoksa `requireLicense = true` build'i kırar) · `LocalActivity`
  varlığı (activity-compose) · ProGuard kuralının hâlâ gerekli olup olmadığı.

## Kapsamadığı

Bulut senkronu (#104), Play Billing aboneliği (#105), hesap ve veri silme (#106), plan
bazlı kota (#107). Bu plan yalnız kimliği kurar; kimliğin ne işe yarayacağı o
issue'lardadır.
