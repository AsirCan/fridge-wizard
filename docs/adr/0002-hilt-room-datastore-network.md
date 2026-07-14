# ADR-0002 — DI, Kalıcılık ve Ağ Katmanı Kararları

- Durum: Kabul edildi
- Tarih: 14 Temmuz 2026
- Kapsam: ROADMAP Faz 2 (8.2.3, 8.2.4) — ADR-0001 Karar 2'yi günceller
- Onay: Proje sahibi Hilt geçişini onayladı (14 Temmuz 2026)

## Karar 1 — Hilt + KSP (ADR-0001 Karar 2'nin yerine geçer)

Proje sahibi onayıyla elle kurulan `AppContainer` kaldırıldı; Hilt 2.60.1 + KSP 2.3.10
kuruldu. Domain sınıfları framework bağımsız kalması için `@Inject` almaz; use-case'ler
modüllerde `@Provides` ile kurulur. ViewModel'ler `@HiltViewModel` kullanır.

## Karar 2 — Room 2.8.4

- `saved_recipes` tablosu: sorgulanan alanlar normalize sütun, liste alanları JSON sütunu
  (Faz 2 sadeleştirmesi; listeler yalnız gösterim amaçlıdır, sorgulanmaz).
- Şemalar `app/schemas/` altında sürüm kontrolündedir (Faz 7 migration testleri için).
- `SavedRecipeRepository` domain sözleşmesi; `RoomSavedRecipeRepository` uygulaması.

## Karar 3 — DataStore Preferences 1.2.1

- Küçük tercihlere ayrılmıştır; ilk anahtar: tercih edilen tarif dili (`null` = cihaz dili).
- `UserPreferencesRepository` domain sözleşmesi; JVM'de gerçek DataStore ile test edilir.

## Karar 4 — Retrofit 3 + OkHttp 5 + kotlinx-serialization

- DTO'lar backend API kontratıyla birebir (TestSprite koşusu №1 ile doğrulanan kontrat);
  `ignoreUnknownKeys` ile geriye dönük uyumlu.
- `RemoteRecipeRepository` HTTP/taşıma hatalarını `AppError`'a eşler:
  400→`Validation(code)`, 401/403→`Unauthorized`, 429→`RateLimited(Retry-After)`,
  timeout→`Timeout`, IO→`Network`, bozuk gövde/bilinmeyen dil→`InvalidResponse`.
- Davranış MockWebServer (mockwebserver3) testleriyle doğrulanır.
- Debug base URL `http://10.0.2.2:8090/` (QA mock backend, yalnız debug'da cleartext izni);
  release URL'i Faz 4 backend kararıyla kesinleşecek.
- **Varsayılan `RecipeRepository` bağlaması hâlâ `FakeRecipeRepository`'dir**; cihazda mock
  backend çalıştırma zorunluluğu olmadan geliştirme sürer. Faz 4'te bağlama
  `RemoteRecipeRepository`'ye çevrilir (tek satır, `AppModule.provideRecipeRepository`).

## Güvenlik notu

API anahtarı istemcide tutulmaz (ROADMAP ilke 4); kimlik doğrulama başlığı Faz 4 güvenli
backend tasarımıyla (kısa ömürlü token) eklenecektir. QA mock'unun `dev-mock-key` değeri
yalnızca yerel geliştirme fikstürüdür.
