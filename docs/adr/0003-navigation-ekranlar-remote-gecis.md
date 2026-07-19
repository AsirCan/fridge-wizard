# ADR-0003 — Navigasyon, Ekran Seti ve Debug Remote Geçişi

- Durum: Kabul edildi
- Tarih: 16 Temmuz 2026
- Kapsam: ROADMAP Faz 5 çekirdeği (11.5.2), Faz 4 istemci dayanıklılığı (10.4), Faz 2 oturum durumu
- Bağlam: Proje sahibi 16 Temmuz 2026'da geliştirme ve test yönetimini uçtan uca
  QA/dev asistanına devretti (production-ready hedefi). Ekran tasarımları nötr
  Material 3 ile kuruldu; ürün sahibi görsel yönde değişiklik isterse ekranlar
  bileşen bazında revize edilebilir.

## Karar 1 — Navigation Compose ve type-safe rotalar

- `androidx.navigation:navigation-compose` 2.9.8 + `androidx.hilt:hilt-navigation-compose` 1.4.0.
- Rotalar `@Serializable` type-safe nesnelerdir: `IngredientsRoute` (başlangıç),
  `RecipesRoute`, `SavedRecipesRoute`, `SavedRecipeDetailRoute(recipeId)`, `SettingsRoute`.
- Route'a yalnız kimlik taşınır (ROADMAP 11.5.2); tarif isteği girdisi gibi büyük
  nesneler `RecipeSessionRepository` (bellek içi, singleton) üzerinden taşınır.

## Karar 2 — Ekranlar arası oturum durumu

`PendingRecipeInput` (malzemeler + porsiyon + azami süre), `InMemoryRecipeSessionRepository`
içinde yaşar. Dil tercihi kasıtlı olarak burada tutulmaz; üretim anında
`UserPreferencesRepository` (DataStore) → cihaz dili önceliğiyle çözülür. Böylece
ayarlardan dil değişimi bir sonraki üretimde anında etkili olur.

## Karar 3 — Kaydedilmiş tarif detayı Room listesinden seçilir

Detay ekranı ayrı bir `getById` sorgusu yerine gözlemlenen listeden kimlikle seçim yapar.
Gerekçe: liste zaten Room'dan akıyor (tek doğruluk kaynağı), kayıt sayısı MVP ölçeğinde
küçük, silinen tarif detayda "bulunamadı" durumuna otomatik düşüyor. Liste büyürse
(sayfalama ihtiyacı) DAO'ya `getById` eklenerek bu karar revize edilir.

## Karar 4 — Debug build Remote repository'ye geçti (ADR-0002 Karar 4 güncellemesi)

- `BuildConfig.USE_REMOTE_RECIPES`: debug `true`, release `false`.
- Debug: `ResilientRecipeRepository(RemoteRecipeRepository)` → QA mock backend
  (`10.0.2.2:8090`) ile gerçek HTTP; kontrat sapmaları geliştirme sırasında görünür olur.
- Release: gerçek backend, üretim URL'i ve kimlik doğrulama Faz 4 kararına kadar
  deterministik `FakeRecipeRepository`'de kalır (yanıltıcı yarı-canlı davranış olmaz).
- `X-API-Key` başlığı yalnız `BuildConfig.QA_MOCK_API_KEY` boş değilken eklenir;
  bu anahtar (`dev-mock-key`) bilerek açık bir QA fikstür anahtarıdır, üretim sırrı değildir.

## Karar 5 — Dayanıklılık dekoratörü (ROADMAP 10.4)

`ResilientRecipeRepository`:

- Geçici hatalarda (`Network`, `Timeout`, `InvalidResponse`) **en fazla bir** yeniden
  deneme; 500 ms taban + ≤250 ms jitter, 2 sn tavan.
- `RateLimited(retryAfterSeconds)`: değer bekleme bütçesi (≤2 sn) içindeyse `Retry-After`'a
  uyularak tek deneme; uzunsa kullanıcı bloke edilmeden hata yüzeye çıkarılır
  (UI geri sayım/mesaj gösterebilir).
- Kalıcı hatalarda (`Validation`, `Unauthorized`, `Unknown`) deneme yapılmaz.
- Davranış 12 unit testle sabitlenmiştir (`ResilientRecipeRepositoryTest`).

## Sonuçlar

- Kullanıcı akışı uçtan uca çalışır: malzeme girişi → tarif üretimi → kaydetme →
  kayıtlı listesi/detayı → ayarlar (tarif dili).
- Instrumented e2e testi (Sprint 7) mock backend çalışırken gerçek HTTP yolunu da doğrular.
- Faz 4 gerçek backend geldiğinde değişiklik yüzeyi: `API_BASE_URL` (release),
  kimlik doğrulama interceptor'ı ve `USE_REMOTE_RECIPES=true` (release).
