# ADR-0017 — Kademeli Modülerleşme: `build-logic` Convention Plugin'leri ve İlk Çekirdek Modüller

- Durum: Kabul edildi
- Tarih: 15 Ağustos 2026
- Kapsam: Issue #35, ROADMAP §5, ADR-0001 Karar 1'i günceller
- Bağlam: Uygulama tek `:app` modülünde ve Clean Architecture sınırları yalnız
  paket düzeniyle korunuyor. Somut açık: `presentation` katmanından `data`
  katmanına yazılan bir `import` satırı **hiçbir şey kırmıyor** — ihlal ancak
  code review'da yakalanabiliyor, yani unutulabiliyor. ADR-0001 Karar 1 bunu
  bilinçli seçmişti ("ölçüm sonucu modülerleştirme"); bu ADR o ölçümü yapıp
  kararı ilk iki modül için günceller.

## Karar 1 — Derleme mantığı ayrı bir build'e taşınır (`build-logic`)

SDK seviyeleri, JDK uyumluluğu, lint sertleştirmesi ve test JVM yereli
`build-logic` içindeki convention plugin'lerinde tanımlanır; modüller bunları
tek satırla uygular.

- Gerekçe: Aynı ayarların modül başına kopyalanması, ayarların **ayrışmasıyla**
  sonuçlanır ve fark ancak çalışma zamanında görülür (iki modül farklı `minSdk`
  ile derlenirse hata o API'yi çağıran cihazda çıkar). `build-logic` ayrı bir
  build'dir çünkü kök build yapılandırılmadan **önce** derlenmiş olması gerekir;
  bu yüzden `pluginManagement { includeBuild("build-logic") }`.
- Sürümler kök `gradle/libs.versions.toml`'dan okunur; `build-logic` kendi sürüm
  listesini tutmaz. Aksi halde AGP/Kotlin sürümü iki yerde yaşar ve Dependabot
  yalnız birini görür.
- AGP ve Kotlin Gradle plugin'i `compileOnly` derlenir: plugin'lerin kendisi kök
  build'in classpath'inden gelir (kökteki `plugins { … apply false }` bloğu).
  `implementation` olsaydı ikinci bir AGP kopyası classpath'e girerdi.
- Reddedilen seçenek — **`buildSrc`**: aynı işi görür ama `buildSrc`'deki her
  değişiklik **tüm** build'i geçersiz kılar; composite build'de yalnız
  plugin'lerin kendisi yeniden derlenir.

## Karar 2 — Convention plugin, ikinci kullanıcısı olmadan yazılmaz

Bugün iki plugin var: `fridgewizard.android.application` (`:app`) ve
`fridgewizard.jvm.library` (`:shared`, `:core:model`, `:core:common`).
Issue #35'in önerdiği `android.library`, `android.library.compose` ve `hilt`
plugin'leri **yazılmadı**.

- Gerekçe: Bu üçünün bugün tek bir kullanıcısı bile yok — Android kütüphane
  modülü henüz mevcut değil. Kullanılmayan bir convention plugin, bakımı olan
  ama denenmemiş koddur: ilk gerçek kullanıcısı geldiğinde yazıldığı varsayımlar
  tutmaz ve yine düzenlenir.
- Sonuç: `:core:designsystem` ya da başka bir Android kütüphane modülü
  açıldığında `fridgewizard.android.library` o PR'da yazılır.

## Karar 3 — Plugin "ortak olan"ı taşır, "buraya özel olan"ı gizlemez

`app/build.gradle.kts`'te imzalama, build type'lar, sertifika pin yapılandırması
(ADR-0016), yönetilen cihazlar ve OSS lisans denetimi **kalır**; yalnız her
Android modülünde aynı olacak ayarlar plugin'e taşındı.

- Gerekçe: Convention plugin'in klasik kötüye kullanımı, tek modülün ayarlarını
  "temizlik" adına görünmez bir dosyaya taşımaktır. `:app`'in imzalama akışını
  okumak için `build-logic`'e gitmek gerekseydi, dosya kısalırdı ama karar
  gizlenirdi.
- Sonuç: `app/build.gradle.kts` 813 → 782 satır. Kazanç satır sayısı değil,
  **ayarın sahibinin belirli olması**: `minSdk` artık tek bir yerde.

## Karar 4 — İlk ayrılan modüller `:core:model` ve `:core:common`; paket adı modül yolunu yansıtır

`domain/model` → `:core:model` (paket `com.fridgewizard.app.core.model`),
`core/common` → `:core:common` (paket değişmedi).

- Gerekçe — neden bu ikisi: İkisi de Android'den **zaten** bağımsızdı; taşımanın
  ürün kodunda hiçbir davranış değişikliği gerektirmediği tek sınır burasıydı
  (ROADMAP §5'in "önce çekirdek" şeması).
- Gerekçe — neden paket de değişti: Modül yolu ile paket adı ayrışırsa katman
  kuralları iki farklı ada göre yazılır ve `:core:model` modülünde yaşayan
  `domain.model` paketi hem kapıyı hem okuyanı yanıltır. Adlandırma ROADMAP §5
  ile hizalı.
- **Taşımanın ortaya çıkardığı iki gerçek bulgu** — ikisi de tek modüldeyken
  görünemezdi:
  1. `ingredientNameKey` `internal`'dı ve `PantryViewModel` ona aynı modülde
     olduğu için erişiyordu. Modül sınırından sonra erişim derleme hatası verdi:
     anahtar aslında **modülün genel API'siydi**. `internal` bırakılsaydı çağıran
     kendi normalizasyonunu yazardı ve kiler ile alışveriş listesi aynı malzemeyi
     farklı eşleştirirdi.
  2. `GenerateRecipeUseCase`, `RecipeRequest`'in nullable alanlarını akıllı
     dönüştürüyordu (`request.cuisine != null && request.cuisine.isBlank()`).
     Kotlin başka modülün genel API özelliğini akıllı dönüştürmez; doğrulama
     kuralları aynı kalacak biçimde yerel değişkenlere alındı.
- Sonuç: `:core:model` ve `:core:common` `:app`'i **göremez**. "Model UI'ya
  bağlanmasın" kuralı artık bir konvansiyon değil, derleyici garantisi.

## Karar 5 — Test fikstürü modülle birlikte yayımlanır (`java-test-fixtures`)

`sampleRecipe` `:core:model`'in `testFixtures` kaynak setine taşındı; `:app`
testleri `testImplementation(testFixtures(project(":core:model")))` ile okur.

- Gerekçe: Fikstür sekiz test dosyası tarafından kullanılıyor ve çoğu `:app`'te
  kaldı. Alternatif iki kopyaydı; iki kopya zamanla ayrışır ve "aynı örnek
  tarif" iki modülde farklı şey olur.
- Sonuç: ROADMAP §5'teki `:core:testing` modülünün ilk somut adımı. Fikstür
  büyüdüğünde kendi modülüne çıkarılabilir; bugün ayrı bir modül maliyeti
  ödemeye değecek kadar büyük değil.

## Karar 6 — "Android bağımsız" bir yorum değil, build kuralıdır

`fridgewizard.jvm.library` uygulanmış bir modüle Android plugin'i uygulanırsa
build yapılandırma aşamasında, gerekçesiyle birlikte kırılır.

- Gerekçe: ADR-0006 Karar 2 `:shared`'in saf Kotlin kalmasını şart koşuyordu ama
  kuralın tek bekçisi bir yorum satırıydı. Tek bir `com.android.library` satırı
  sessizce eklenebilirdi.
- **Kuralın dürüst sınırı**: Android plugin'i **önce** uygulanırsa hata mesajı
  bizimdir. Ters sırada AGP 9 ile Kotlin'in `kotlin` uzantı çakışması bizim
  kancamızdan önce patlar; build yine kırılır ama mesaj AGP'nindir. İki sıra da
  elle denenerek doğrulandı.

## Karar 7 — `:app` içinde kalan katmanlar kural testiyle korunur, kalıcı çözüm derleyicidir

`LayerDependencyTest` (`:app` JVM testi) `src/main/java` altındaki her dosyanın
`import` satırlarını katman haritasına göre denetler.

- Kapsanan kurallar: `domain` hiçbir katmanı, `data` yalnız `domain`'i,
  `presentation` `domain` + `ui`'yı görebilir; `di` bileşim kökü olduğu için
  hepsini görür. Kayıtsız bir üst düzey paket eklenmesi de kırmızıya döner —
  aksi halde yeni bir `feature/` paketi kuralsız bir katman olurdu.
- Ek kural: `domain` katmanı Android'e bağlanamaz. Bugün **tek** istisnası var ve
  listede gerekçesiyle yazılı: `androidx.paging.PagingData` (issue #34). Bu bağ,
  `domain`'i bugün saf Kotlin modülüne taşınamaz kılan tek şeydir.
- Kapı üç kurgu ihlalle (presentation → data, kayıtsız paket, domain → Android)
  elle kırdırılarak doğrulandı; ayrıca ayrıştırıcısını sınayan bir testi var —
  bir kural testinin sessiz ölüm biçimi, hiçbir şey görmeyen bir ayrıştırıcıyla
  yeşil kalmaktır.
- **Kapının göremediği şey**: `import` satırı olmadan tam nitelikli kullanım.
  Kotlin'de neredeyse hiç yazılmaz; Konsist ve ArchUnit'in kaynak modu da aynı
  sınırla çalışır.
- Reddedilen seçenek — **Konsist/ArchUnit**: issue'nun önerisiydi. Kural sayısı
  bugün beş; bir bağımlılık, lisans denetimi girdisi (issue #19) ve öğrenilecek
  bir DSL, beş kural için ödenecek fiyattan pahalı. Kural sayısı modül başına
  büyüdüğünde yeniden değerlendirilir.

## Karar 7b — CI'ın hangi modülleri koştuğu da bir kapıdır

`CiTestCoverageTest`, `settings.gradle.kts`'teki her modülün
`pr-validation.yml` unit test adımında anıldığını doğrular.

- Gerekçe: Bu ADR'nin uygulanması sırasında **gerçekleşti**. Workflow test
  görevlerini modül modül sayıyor (`test` görevi Android modülünde bütün
  varyantları koşacağı için toptan çağrılamıyor); `:core:model` ve
  `:core:common` ayrıldığında 58 test listenin dışında kaldı. Testler yerelde
  yeşildi, CI onları hiç görmüyordu ve pipeline yeşil kalıyordu — CLAUDE.md'nin
  "yeşil CI doğrulandı demek değildir" uyarısının tam olarak beslendiği durum.
- Sonuç: Liste hâlâ elle tutuluyor ama elle **hatırlanmıyor**. Listeden bir
  modül düşürülerek kapının kırmızıya döndüğü doğrulandı.

## Karar 8 — Gerekçe sınırdır, hız değil; ölçüm bunun destekleyicisi değil sınırlayıcısıdır

Ölçüm, iki ağaçta **aynı protokolle** yapıldı: daemon durduruldu, yapılandırma
önbelleği silindi, `clean` sonrası koşuldu (Windows 11, aynı makine).

| Ölçüm | Önce (`develop`) | Sonra | Fark |
|---|---:|---:|---:|
| Temiz `assembleDebug` | 214,9 sn | 167,5 sn | −%22 |
| Artımlı — `presentation`'a yorum satırı, 1. koşu | 15,1 sn | 13,3 sn | −%12 |
| … 2. koşu | 10,2 sn | 9,4 sn | −%8 |
| … 3. koşu | 9,7 sn | 7,7 sn | −%21 |

- Yön tutarlı ve modüler ağaç her ölçümde daha hızlı; ama her hücre **tek bir
  koşudur**. Artımlı üçlünün kendi içindeki düşüş (15,1 → 10,2 → 9,7) daemon
  ısınmasının tek başına ~%35'lik bir etki yarattığını gösteriyor: bu gürültü
  düzeyinde, %8–22'lik bir farkı yapı değişikliğine güvenle bağlamak mümkün
  değil.
- **Atılan ilk ölçüm turu.** İlk karşılaştırmada temiz build 60,8 → 27,1 sn
  görünüyordu. Kaynağı yapı değil, önbeleti: taban koşusu yapılandırma
  önbelleğini **saklıyordu** (`stored`), sonraki koşu **yeniden kullanıyordu**
  (`reused`). Loglar bunu açıkça yazıyordu; tablo eşitlenmiş koşuda yeniden
  alındı.
- Sonuç: Bu ADR'nin gerekçesi **sınırdır**. Ölçüm yalnız "gözle görülür bir
  yavaşlama yok" der; hız iddiası, kod tabanı büyüdüğünde tekrarlanan bir
  ölçümle savunulmalıdır. Bugün hız gerekçesiyle satılırsa, sonraki modül adımı
  gösteremediği bir sözü devralır.

## Sonraki modül adayları

Sıra, "taşıması bugün en ucuz olan" ilkesine göre:

1. **`:domain`** — `usecase` + `repository` arayüzleri. Ön koşul: `PagingData`
   bağının çözülmesi (kendi sayfalama soyutlamamız ya da arayüzün `Flow`
   döndürmesi). Bu bağ çözülmeden taşıma, Android bağımlılığını saf Kotlin
   modülüne taşımak demek olur.
2. **`:core:designsystem`** — `ui/theme`. `fridgewizard.android.library` +
   Compose convention plugin'ini gerektirir (Karar 2).
3. **`:core:database`, `:core:network`** — Room şemaları ve KSP yapılandırması
   birlikte taşınmalı; Room şema dosyalarının yolu (`app/schemas`) migration
   testlerine bağlı, taşıma o testleri de ilgilendirir.
4. **`:feature:*`** — ancak yukarıdakiler bittikten sonra anlamlı.

Her adım kendi PR'ında ve kendi ölçümüyle gelir; bu ADR o adımların ortak
gerekçesidir, hepsinin peşin onayı değildir.
