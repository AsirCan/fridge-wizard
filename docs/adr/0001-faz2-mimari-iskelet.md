# ADR-0001 — Faz 2 Mimari İskelet Kararları

- Durum: Kabul edildi (geçici kararlar işaretlendi; Karar 1 → ADR-0017)
- Tarih: 14 Temmuz 2026
- Kapsam: ROADMAP Faz 2 (bölüm 8) mimari yapı ve klasörleme

## Karar 1 — Tek modül, Clean Architecture paket sınırları

`:app` tek modül olarak kalır; katman sınırları paketlerle kurulur (ROADMAP bölüm 5'teki
"aynı sınırlar tek modül içindeki paketlerle kurulabilir" seçeneği):

```text
com.fridgewizard.app
├── core/common        → AppError, AppResult, DispatcherProvider (framework bağımsız)
├── domain/model       → Ingredient, Recipe, RecipeRequest, MeasurementUnit
├── domain/repository  → Repository arayüzleri (yalnız domain tiplerini bilir)
├── domain/usecase     → İş kuralları (Android bağımlılığı YOK)
├── data/repository    → Repository uygulamaları (Faz 2: deterministik fake)
├── di                 → AppContainer (elle DI grafiği)
├── presentation/mvi   → UiState/UiAction/UiEffect + MviViewModel temeli
├── presentation/…     → Ekran sözleşmeleri ve ViewModel'ler
└── ui/theme           → Design system başlangıcı
```

Bağımlılık yönü: `presentation → domain ← data`; domain hiçbir katmana bağımlı değildir.
Build süresi veya ekip ölçeği gerektirdiğinde aynı sınırlar modüllere taşınır.

> **Güncelleme (15 Ağustos 2026, ADR-0017):** Bu kararın "tek modül" kısmı artık
> geçerli değil. `core/common` ve `domain/model`, `:core:common` ve `:core:model`
> modüllerine çıktı; bağımlılık yönü o iki sınırda derleyici tarafından
> korunuyor. `:app` içinde kalan katmanların yönü `LayerDependencyTest` ile
> denetleniyor. Yukarıdaki paket şeması geri kalanı için hâlâ geçerlidir.

## Karar 2 — DI: geçici olarak elle kurulan AppContainer (Hilt onay bekliyor)

ROADMAP 19.3 uyarınca Hilt seçimi proje sahibi onayı gerektirir. Onaya kadar
`di/AppContainer` elle kurulmuş bağımlılık grafiği sağlar. Sınırlar Hilt modülleriyle
birebir örtüşecek şekilde tasarlandı; onay geldiğinde geçiş mekaniktir
(constructor injection zaten uygulanıyor). Testler bağımlılıkları doğrudan
constructor'dan enjekte eder; framework'e ihtiyaç yoktur.

## Karar 3 — MVI sözleşmesi

- `UiState`: ekran başına tek immutable data class.
- `UiAction`: sealed interface; kullanıcı/sistem olayları.
- `UiEffect`: `Channel(BUFFERED)` + `receiveAsFlow` ile tam-bir-kez teslim.
- `MviViewModel<S, A, E>` temel sınıfı `StateFlow` üretir; ekranlar
  `collectAsStateWithLifecycle` ile toplar.
- Loading/content/error tek state üzerinde alanlarla temsil edilir.

## Karar 4 — Hata modeli

`AppError` sealed interface'i tüm katmanlarda ortak dildir; `ValidationCode` enum'u
backend API kontratındaki 400 kodlarıyla birebir eşleşir (TestSprite koşusu №1 ile
doğrulanan kontrat). Kullanıcı metni eşlemesi yalnızca sunum katmanında yapılır
(`AppError.toMessageRes`).

## Karar 5 — Demo verisi

`FakeRecipeRepository` deterministik çıktı üretir ve QA mock backend'iyle
(`qa/mock-backend/server.mjs`) aynı kontratı paylaşır. UI geliştirmesi gerçek
API olmadan sürdürülür (ROADMAP bölüm 18). Faz 4'te gerçek backend istemcisi
aynı `RecipeRepository` arayüzünü uygulayacaktır.

## Ertelenen kararlar

- Hilt + KSP kurulumu (proje sahibi onayı sonrası).
- Room, DataStore ve ağ istemcisi somut kurulumları (Faz 2 devamı; arayüz
  sözleşmeleri hazır oldukça eklenecek).
- Navigation Compose (Faz 5).
