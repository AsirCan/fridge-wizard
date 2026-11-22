# ADR-0025 — AI İçerik Bildirimi: BFF Uç Noktası, Anonim Kayıt ve Kısa Ömürlü Saklama

- Durum: Kabul edildi
- Tarih: 22 Kasım 2026
- Kapsam: Issue #235, ROADMAP §10, ADR-0006, ADR-0008, ADR-0018, ADR-0020
- Bağlam: Google Play'in yapay zekâ ile üretilen içerik (AI-Generated Content) politikası, kullanıcıların hatalı, zararlı, uygunsuz veya yanlış alerjen uyarılı bir AI çıktısını **uygulamadan çıkmadan** (in-app reporting) bildirebilmesini şart koşar. Bugüne dek uygulamada tarif düzeyinde bir bildirim yolu yoktu; yalnızca genel e-posta adresi gizlilik politikasında yer alıyordu.

## Karar 1 — Bildirim akışı BFF'te `POST /api/v1/reports` uç noktası üzerinden alınır (`202 Accepted`)

Kullanıcılar AI ile üretilen bir tarifi uygulama içinden doğrudan BFF'teki `POST /api/v1/reports` ucuna gönderir; sunucu bildirimi doğrulayıp kabul ettiğinde `202 Accepted` ve `{ "reportId", "status": "accepted" }` döner.

- Gerekçe:
  - Kullanıcı uygulamadan ayrılmadan tek akışta bildirim gönderebilir; Google Play'in in-app reporting beklentisini doğrudan karşılar.
  - Yapılandırılmış sözleşme (`reason`, `promptVersion`, `schemaVersion`, `language`, `recipe`) sayesinde bildirimler prompt/şema sürümüne göre gruplanabilir ve güvenlik/alerjen regresyonları izlenebilir.
  - Mevcut `SharedKey` / `AccessToken` kimlik doğrulaması ve Redis hız sınırlama altyapısı (kurulum başına saatte en fazla 10 bildirim ve oturumsuz istemcilerin belirteç yenileyerek sınırı aşmasını önlemek için ek olarak IP başına saatte en fazla 30 bildirim) doğrudan yeniden kullanılır.
- Reddedilen seçenek(ler):
  - **(b) E-posta taslağı (`mailto:` / `ACTION_SENDTO`):** Kullanıcıyı harici bir e-posta uygulamasına yönlendirdiği için "uygulamadan çıkmadan" beklentisini zayıf karşılar, e-posta istemcisi kurulu olmayan cihazlarda çalışmaz, kullanıcının kişisel e-posta adresini geliştiriciye ifşa ederek veri minimizasyonu ilkesini bozar ve yapılandırılmış şema (`reason`, `promptVersion`, `schemaVersion`) garanti edilemez.
  - **Üçüncü taraf geri bildirim/izleme SDK'sı veya Cloud Firestore:** ADR-0006 Karar 5 (hosting'e özgü SDK yok) ve ADR-0020 (SDK'sız gizlilik duruşu) ile çelişir.
- Sonuç: `:shared` modülüne ortak `ReportReason` enum'u, `ReportRequestLimits` sabitleri (ve ortak `stripControlChars` yardımcısı) ile `INVALID_REPORT_REASON` / `INVALID_REPORT_PAYLOAD` doğrulama kodları eklendi; `:backend` ve `:app` aynı tel sözleşmesini paylaşır. İstemci `promptVersion` ve `schemaVersion` değerlerini yanıtın `ai` nesnesinden okur ve geçmiş (`RecipeHistoryEntity` / JSON payload) üzerinden korur; `SavedRecipeEntity` Room şeması değiştirilmediği için kalıcı kaydedilmiş tarifler üzerinden yapılan bildirimlerde sürüm alanlarının `"unknown"` yer tutucusuna düşmesi kabul edilir.

## Karar 2 — Yalnız AI çıktısı ve bildirim metaverisi alınır; kullanıcı kimliği ve kullanıcı girdisi gönderilmez/saklanmaz

`ReportRequest` gövdesi yalnızca `reason`, isteğe bağlı `comment` (en fazla 500 karakter, kontrol karakterlerinden temizlenip kırpılır), `promptVersion`, `schemaVersion`, `language` ve bildirilen tarif metnini (`recipe`: `title`, `description`, tarifin kendi `ingredients` listesi, `steps`, `allergenWarnings`) taşır. Kullanıcının buzdolabı malzemeleri (girdi listesi), alerjen profili, diyet/mutfak tercihleri, `ClientIdentity` (`id`, `accountId` / `sub`) ve IP adresi **gönderilmez ve saklanmaz**.

- Gerekçe:
  - Bildirimin amacı hatalı AI çıktısını ve prompt sürümünü incelemektir; kullanıcının kimliği veya kişisel profili bu amaç için gerekli değildir.
  - Kimlik doğrulama ve saatlik kötüye kullanım sınırları (`report:<identity.id>` için saatte 10, ek olarak `report-ip:ip:<adres>` için saatte 30; her ikisi de `QuotaKeyBuilder` ile HMAC-SHA256 özetli Redis sayacı) yalnızca istek anında uygulanır; `ClientIdentity` ve IP adresi bildirim kaydına ve deposuna hiç geçirilmez.
  - Böylece kayıt kullanıcıyla ilişkilendirilmez; KVKK/GDPR ve kimlik verisi yüzeyi gereksiz yere büyümez. (Not: Play Veri Güvenliği'nde toplama istisnaları yalnızca geçici işleme ve uçtan uca şifrelemedir; anonimleştirme istisnası yalnızca paylaşım içindir. 90 gün saklanan bildirim kaydı bu nedenle `docs/data-safety.md`'de **Uygulama etkinliği → Diğer kullanıcı tarafından oluşturulan içerik** olarak — toplanıyor: Evet, paylaşılıyor: Hayır, isteğe bağlı: Evet, geçici işleme: Hayır — beyan edilir.)
- Reddedilen seçenek(ler):
  - `accountId` veya cihaz kimliğini bildirim kaydına eklemek (gereksiz kişisel veri toplama ve silme talebi yüzeyi doğurur).
  - Kullanıcının orijinal tarif isteğini (buzdolabı malzemeleri + alerjen/diyet profili) bildirime iliştirmek (kullanıcı girdisi ile AI çıktısı arasındaki gizlilik sınırını deler).
- Sonuç: `ReportRequestDto` / `ReportRequest` alan listesi `PrivacyPolicyClaimsTest` ile beyaz listeye bağlanır; `ContentReportRouteTest` ise `subject`/kimlik ve fazladan enjekte edilen kullanıcı girdilerinin saklanan kayda ve loglara düşmediğini sabitler.

## Karar 3 — Kısa ömürlü saklama: Mevcut `RedisClient` ile 90 gün TTL'li kayıt ve zaman dizini, Redis yoksa bellek içi yedek

Bildirimler yeni bir veritabanı veya SDK eklemeden mevcut RESP2 `RedisClient` (`QUOTA_REDIS_URL`) üzerinde `fw:report:<reportId>` anahtarıyla `SET ... EX 7776000` (90 gün TTL) olarak saklanır ve kronolojik erişim için `fw:reports:index` sıralı kümesine (`ZADD` + süresi dolanları `ZREMRANGEBYSCORE` ile temizleme + `EXPIRE 7776000`) işlenir. Uygulama loglarına yalnızca kişisel veri içermeyen metaveri (`contentReportId`, `contentReportReason`, `contentReportLanguage`, `contentReportPromptVersion`, `contentReportSchemaVersion`) yazılır; `comment` ve `recipe` metni loglanmaz.

- Gerekçe:
  - ADR-0018 ile üretimde zaten zorunlu olan Redis deposu yeniden kullanılır; sıfır yeni bağımlılık, sıfır ek barındırma maliyeti.
  - `EX 7776000` (90 gün) süresi dolduğunda kayıtların insan müdahalesi olmadan otomatik silinmesini garanti eder.
  - `comment` ve tarif metninin Cloud Run erişim/uygulama loglarına yazılmaması, gizlilik politikası § 3.6'nın ("tarif içerikleri loglanmaz") ve `RequestLoggingTest`'in bütünlüğünü korur.
  - Redis'in tanımlı olmadığı yerel/test ortamlarında veya geçici Redis kesintisinde ADR-0018 Karar 2 ile aynı kalıp izlenir: sınırlı `InMemoryContentReportStore` (en fazla 500 kayıt) devreye girer, kullanıcı isteği 500'e düşmez ve durum yüksek sesle loglanır.
- Reddedilen seçenek(ler):
  - **Tam bildirim gövdesini yalnızca yapılandırılmış loga yazmak:** Gizlilik politikasındaki "tarif içerikleri loglanmaz" taahhüdüyle çelişir ve log saklama süresi yönetiminin Cloud Logging yapılandırmasına dağılmasına yol açar.
  - **Yeni bir SQL/NoSQL veritabanı eklemek:** v1.0 kapsamı için gereksiz altyapı ve bakım maliyeti.
- Sonuç:
  - Bildirimler `QUOTA_REDIS_URL` örneğini paylaştığından yoğun bellek baskısında Redis `maxmemory-policy` tahliyesi eski kayıtları 90 günden önce düşürebilir; v1.0 triyaj kuyruğu için bu kabul edilir. Bildirim hacmi büyürse ayrı bir Redis örneğine geçiş `ContentReportStore` arayüzü arkasında izoledir.
  - **Proje sahibinin bildirimleri okuması:** En yeni 20 bildirimi listelemek ve içeriklerini görmek için tek komut:

    ```bash
    redis-cli --tls -u "$QUOTA_REDIS_URL" ZREVRANGE fw:reports:index 0 19 \
      | xargs -r -I{} redis-cli --tls -u "$QUOTA_REDIS_URL" GET "fw:report:{}"
    ```

    (TLS kullanmayan yerel Redis için `--tls` bayrağı çıkarılır; tek bir kaydı okumak için `redis-cli -u "$QUOTA_REDIS_URL" GET "fw:report:<reportId>"` yeterlidir.)

## Karar 4 — Bildirim eylemi yalnız AI ile üretilen tariflerde görünür; içe aktarılan tariflerde gizlenir

"Bu tarifi bildir" eylemi yalnızca yapay zekâ tarafından üretilen tariflerin gösterildiği ekranlarda (`RecipesScreen`, `HistoryRecipeDetailScreen` ve `sourceUrl == null` olan `SavedRecipeDetailScreen`) sunulur. Web bağlantısından içe aktarılan tariflerde (`ImportPreviewScreen` ve `sourceUrl != null` olan kayıtlı tarifler) eylem gösterilmez.

- Gerekçe:
  - İçe aktarılan tariflerin içeriği yapay zekâ tarafından üretilmemiştir; içerik ve sorumluluk kullanıcının kendi seçtiği harici web sitesine aittir.
  - Google Play'in AI-Generated Content politikası yapay zekâ çıktılarının bildirilmesini hedefler; harici site tariflerinin aynı bildirim kuyruğuna düşmesi prompt/şema regresyon verisini kirletir ve kullanıcıya yanlış beklenti (harici bir web sitesini düzenleyebileceğimiz izlenimi) verir.
- Reddedilen seçenek(ler):
  - **Tüm tarif detaylarında ayrım yapmadan bildirim düğmesi göstermek:** İçe aktarılan içerik için sunucuya anlamsız bildirimler üretir ve kullanıcıyı yanıltır.
- Sonuç: `SavedRecipe.sourceUrl == null` koşulu AI kökeninin istemci tarafındaki tek ayrım noktasıdır; ek kalıcı veritabanı sütunu veya Room migration gerektirmez.

