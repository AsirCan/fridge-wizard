# ADR-0004 — Localization Sertleştirme: Per-App Dil, Pseudo-Locale ve Biçimlendirme

- Durum: Kabul edildi
- Tarih: 19 Temmuz 2026
- Kapsam: Issue #27, ROADMAP §7.1.3 (M2 — Kalite ve Sertleştirme)
- Bağlam: TR/EN kaynaklar eksiksizdi; ancak uygulama dili seçimi, pseudo-locale
  denetimi ve locale duyarlı biçimlendirme kanıtlanmamıştı.

## Karar 1 — Tek dil tercihi: arayüz dili tarif dilini izler

Ayarlardaki mevcut "dil" tercihi (cihaz dili / Türkçe / English) hem tarif
üretim dilini hem uygulama arayüz dilini belirler; ayrı bir "UI dili" seçicisi
eklenmez.

- Gerekçe: iki ayrı dil seçicisi (arayüz TR + tarifler EN gibi) MVP'de gerçek
  bir ihtiyaca karşılık gelmiyor ve ayar ekranını karmaşıklaştırıyor. Tek seçim,
  kullanıcının zihinsel modeliyle örtüşür.
- `SettingsViewModel.setLanguage` DataStore'a yazdıktan sonra ana thread'de
  `AppLocaleApplier.apply` çağırır; `null` = cihaz dilini takip et
  (`LocaleListCompat.getEmptyLocaleList()`).

## Karar 2 — API 24–32 uyumluluğu: AppCompat per-app locale

`AppCompatDelegate.setApplicationLocales` tüm desteklenen API aralığında
(minSdk 24) tek kod yoluyla çalışsın diye:

- `MainActivity`, `ComponentActivity` yerine `AppCompatActivity`'den türer;
  tema `Theme.AppCompat.Light.NoActionBar` (gece varyantı dahil) tabanına geçti.
- API 33+: kalıcılığı sistem üstlenir; `android:localeConfig`
  (`res/xml/locales_config.xml`: `en`, `tr`) sistem ayarlarındaki uygulama dili
  seçimini de ilan eder.
- API 24–32: kalıcılığı AppCompat üstlenir — manifest'te
  `AppLocalesMetadataHolderService` + `autoStoreLocales=true`; seçim açılışta
  otomatik geri uygulanır.
- Dil değişimi aktiviteyi yeniden oluşturur; yeniden kurulum gerekmez.

## Karar 3 — Locale duyarlı miktar biçimlendirme

`formatQuantity` artık `Double.toString()` yerine `NumberFormat` kullanır:
ondalık ayraç locale'i izler (TR `1,5`, EN `1.5`) ve en fazla iki ondalık
basamağa yuvarlar (porsiyon ölçekleme çıktıları için üst sınır; `RecipeScaler`
zaten 0,5 hassasiyetine yuvarlıyor). Tam sayılar ondalıksız gösterilir.
Varsayılan locale parametresi per-app dil seçimini otomatik izler.

## Karar 4 — Plurals denetimi sonucu: mevcut biçim korunur

Sayı taşıyan tüm metinler etiket biçimindedir ("Servings: %1$d",
"Total time: %1$d min", "Porsiyon: %1$d"); cümle içi çoğul çekim
("4 servings" gibi) kullanılmadığından `plurals` kaynağına ihtiyaç yoktur.
TR'de sayı sonrası çoğul eki zaten kullanılmaz. Tek istisna
`settings_allergen_limit` ("up to %1$d allergens"): sayı `MAX_ALLERGENS`
sabitidir (10) ve hiçbir zaman 1 olamayacağından `plurals` gerekmez; lint'in
`PluralsCandidate` uyarısı gerekçeli `tools:ignore` ile bastırıldı. Cümle
biçimli değişken sayaç metni eklenirse `plurals` zorunlu olur (bu ADR revize
edilir).

## Karar 5 — Denetim kapıları

- `debug` build'de `isPseudoLocalesEnabled = true`: `en-XA` (taşma/kesilme) ve
  `ar-XB` (RTL smoke) koşuları cihazda yapılabilir.
- Lint: `HardcodedText`, `MissingTranslation`, `SetTextI18n` hata seviyesine
  çekildi (`app/build.gradle.kts` → `lint.error`).
- Statik tarama sonucu: Compose kodunda hard-coded görünür metin, hard-coded
  `contentDescription`, `TextAlign.Left/Right`, `AbsoluteAlignment`,
  `Arrangement.Absolute*` veya `absolutePadding/absoluteOffset` kullanımı yok;
  `android:supportsRtl="true"` zaten ilan edilmiş durumda.
