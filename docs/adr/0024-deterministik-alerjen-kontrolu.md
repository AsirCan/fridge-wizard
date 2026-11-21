# ADR-0024 — Deterministik Alerjen Kontrolü, Eşleşmede Uyarı Enjeksiyonu ve İçe Aktarma Taraması

- Durum: Kabul edildi
- Tarih: 21 Kasım 2026
- Kapsam: Issue #233 (v1.0 yayın blokçusu), #10, #150, #194, ADR-0006, ADR-0023
- Bağlam: Kullanıcı ayarlarda girdiği alerjenler için bugüne dek yalnızca LLM prompt'una güveniliyordu (`RecipeGenerator` / `LlmPromptBuilder`). Model `allergenWarnings` alanını boş döndüğünde sunucu tarif metnini kullanıcının alerjenleriyle karşılaştırmıyor, istemcideki `RecipeContent` ise uyarı listesi boşken alerjen bölümünü hiç çizmiyordu. Ayarlar ekranındaki *"Eklediğiniz alerjenler her tarifte uyarı olarak vurgulanır"* metni bu koşullarda yanlış güvence veriyordu. Ayrıca bağlantıdan içe aktarılan tarifler (#150/#194) LLM'den geçmediği için hiçbir alerjen taraması görmüyordu.

## Karar 1 — Eşleşmede tarifi reddetmek yerine `allergenWarnings`'e deterministik uyarı enjekte et

Sunucu tarafı doğrulama (`LlmResponseValidator`) tarifin başlık, açıklama, malzeme ve adımlarını kullanıcının alerjenleriyle deterministik olarak tarar; eşleşme bulunduğunda tarifi reddedip modeli yeniden çağırmak yerine `allergenWarnings` listesine istek dilinde (TR/EN) deterministik bir uyarı satırı enjekte eder.

- Gerekçe:
  - Ek LLM çağrısı, gecikme ve token maliyeti doğurmaz; mevcut tek onarım (repair) bütçesini tüketmez.
  - Kullanıcı elindeki malzemeler arasında alerjenini zaten bilerek veya yanlışlıkla göndermiş olabilir (ör. altın setteki `tr-alerjen-cakismasi` ve `en-alerjen-uyarisi` vakaları). Bu durumda reddedip yeniden üretmek yine aynı malzemeyi kullanmak zorunda kalır ya da isteği bütünüyle hataya düşürür.
  - Model kendi uyarı listesinde alerjeni atlasa (veya hatalı biçimde "içermez" yazsa) bile deterministik uyarı her zaman kullanıcıya ulaşır.
- Reddedilen seçenek(ler):
  - **(a) Tarifi reddedip bir kez yeniden üretmek:** Maliyeti ikiye katlar, gecikmeyi artırır ve ikinci model yanıtının da aynı alerjeni veya eş anlamlısını üretmeme garantisi yoktur; üstelik kullanıcının girdisinde alerjen zaten varsa yeniden üretim sorunu çözmez.
- Sonuç: Eşleşme olduğunda tarif kullanıcıya görünür biçimde kırmızı hata konteynerindeki alerjen uyarısıyla teslim edilir. `mergeWarnings` aynı kanonik alerjen grubuna (ör. `süt` ve `süt ürünleri`) düşen eşleşmeleri ve mevcut olumlu model uyarılarını grup kimliği üzerinden tekilleştirir; buna karşılık olumsuz/filtre ifadeleri (*"içermez"*, *"filtrelendi"*, *"free"*) deterministik uyarıyı bastırmaz. İstemci tarafında Ayarlar'daki vaat metni ve tarif hatırlatma metni otomatik taramanın sınırlarını dürüstçe anlatır; hiçbir zaman *"temiz / eşleşme bulunmadı"* güvencesi vermez.

## Karar 2 — Eşleştiriciyi `:shared` modülünde saf Kotlin nesnesi olarak tek kaynakta tut

`AllergenMatcher`, `:shared` modülünde (`com.fridgewizard.shared.allergen.AllergenMatcher`) saf Kotlin/JVM nesnesi olarak tanımlanır; hem `:backend` hem `:app` aynı normalizasyon ve sözlük mantığını kullanır (ADR-0006 Karar 3).

- Gerekçe: Üretilen tarifler (sunucu) ile içe aktarılan veya istemcide yeniden taranan tarifler (istemci) arasında sözlük, Türkçe karakter normalizasyonu ve sınır vaka davranışının zamanla ayrışmasını engeller.
- Reddedilen seçenek(ler): Eşleştiriciyi yalnızca `:backend`'de yazıp istemcide kopyalamak veya içe aktarma/yeniden tarama için ek sunucu turu eklemek. Kopya bakım yükü ve davranış sapması üretir.
- Sonuç: `:shared` modülü Android bağımsızlığını korur; eşleştirici yalnızca standart JVM (`java.text.Normalizer`, `java.util.Locale`) kullanır ve `:shared:test` kapısıyla her değişiklikte doğrulanır.

## Karar 3 — İçe aktarma önizlemesinde ve tüm tarif gösterim yüzeylerinde istemci tarafı yeniden tarama yap

Bağlantıdan içe aktarılan tariflerde (#150/#194) deterministik alerjen taraması `ImportPreviewViewModel` içinde `:shared`'daki `AllergenMatcher` ile yapılır; önizlemede canlı uyarı ve eşleşmeyen alerjenler için manuel kontrol hatırlatması gösterilir, uyarılar kaydedilen `Recipe.allergenWarnings` alanına yazılır. Buna ek olarak kayıtlı, geçmiş, güncel tarif detaylarında (`RecipeContent`) ve Pişirme Modu'nun ilk adımında (`CookingModeScreen`) tarif, kullanıcının **güncel** alerjen listesine göre `RecipeAllergenScanner` üzerinden `:shared` `AllergenMatcher` ile yeniden taranır; bulunan eşleşmeler mevcut sunucu/kayıt uyarılarıyla birleştirilip grup kimliğine göre tekilleştirilir ve eşleşmeyen (ve mevcut olumlu uyarılarda kapsanmayan) diğer alerjenler için sınırlı kontrol hatırlatması her zaman görünür kalır.

- Gerekçe:
  - `POST /api/v1/recipes/import` uç noktası yalnızca bağlantıyı alır; kullanıcının alerjen profilini sunucuya taşımaz (ADR-0023 Karar 4 gizlilik sınırı ve mevcut API sözleşmesi korunur).
  - Kullanıcı `ImportPreviewScreen` üzerinde malzeme satırlarını kaydetmeden önce düzenleyebilir veya kapsam dışı bırakabilir. İstemci tarafı tarama, tam olarak kullanıcının kaydedeceği nihai satırlar (`savableLines`) üzerinden canlı çalışır; çıkarılan bir satırın uyarısı anında kalkar ve ilgili alerjen hatırlatma listesine geçer.
  - #233 öncesinde kaydedilmiş/geçmişte duran tarifler veya üretimden **sonra** Ayarlar'a yeni alerjen eklenen tarifler sunucu taramasından geçmemiş olabilir; istemcide güncel alerjen listesiyle yeniden taramak bu boşluğu kapatır ve kullanıcının *"temiz"* sanmasını engeller.
  - Pişirme Modu'na doğrudan geçildiğinde kullanıcı adım metinleriyle baş başa kalır; ilk adımın üstünde (erişilebilirlik etiketli) alerjen kartı göstermek uyarıyı pişirme başlangıcında görünür kılar ve sonraki adımlarda büyük tipografiyi aşağı itmez.
- Reddedilen seçenek(ler):
  - İçe aktarma isteğine kullanıcı alerjenlerini ekleyip sunucuda taramak (gizlilik yüzeyini büyütür ve önizleme düzenlemelerini yansıtamaz).
  - Kayıtlı/geçmiş tariflerde yalnızca saklanan `allergenWarnings` listesine güvenmek ve boşken *"otomatik eşleşme bulunmadı"* demek (hiç taranmamış tariflere yanlış güvence verir).
  - Uyarı varken hatırlatma kartını `else if` ile gizlemek (birden çok alerjeni olan kullanıcıda uyarı üretmeyen diğer alerjenleri sessizce kontrolsüz bırakır).
- Sonuç: Üretilen, kaydedilen, geçmişten açılan, içe aktarılan ve Pişirme Modu'na alınan tüm tarifler kullanıcının güncel alerjen profiline göre aynı deterministik eşleştiriciden geçer.

## Karar 4 — Serbest metin alerjen girişine uygun TR/EN eş anlamlılar sözlüğü, Türkçe ek yığılması ve sınır vakalar

Ayarlar ekranında alerjenler sabit bir liste değil serbest metin olarak girilir (`RecipeRequestLimits.MAX_ALLERGENS = 10`, en fazla 40 karakter). Bu nedenle `AllergenMatcher`:

1. **Türkçe normalizasyon ve yığılan ekler:** `Locale.forLanguageTag("tr")` ile küçük harfe çevirir, `Normalizer.Form.NFD` ile birleşik aksan işaretlerini ayırır ve `'ı' -> 'i'` eşlemesi yapar. `trWord` yardımcısı ünlü/ünsüz gövde ayrımıyla yığılan Türkçe yapım/çoğul/iyelik/hâl eklerini ve kaynaştırma harflerini (`y/s/n`, ör. *yumurtalarını*, *yumurtasını*, *yumurtaya*, *makarnasını*, *sütünde*, *sütüne*, *tereyağıyla*, *sütlüsü*) eşlerken kısa köklerdeki yanlış pozitifleri (`sut` ↔ `sutyen`, `un` ↔ `unutma`/`unutmayın`/`unvan`, `kek` ↔ `kekik`/`kekiği`/`keklik`, `beze` ↔ `bezelye`) dışarıda bırakır.
2. **Sözlük + serbest metin yedeği:** AB 14 ana alerjen grubu, yaygın süt/gluten ürün adları (*sütlaç, süttozu, dondurma, muhallebi, krem şanti, kaymak, ayran, kefir; kek, kurabiye, simit, poğaça, kadayıf, börek, yufka, bulgur, irmik, galeta*) ve kuruyemiş alt gruplarını kapsayan TR/EN kanonik gruplar tanımlar; `deniz ürünleri` / `seafood` grubu hem balıkları hem kabuklu/yumuşakça deniz ürünlerini birlikte kapsar. Sözlükte olmayan özel kullanıcı girdileri (ör. *"çilek"*, *"kivi"*) için kelime sınırlı doğrudan eşleştirme uygulanır.
3. **`yer fıstığı` ile `Antep fıstığı` / `çam fıstığı` ayrımı:** Yer fıstığı (*peanut / arachis*) botanik olarak baklagildir; Antep fıstığı (*pistachio*) ve çam fıstığı (*pine nut*) ise ağaç yemişidir. Kullanıcı `"yer fıstığı"`, `"fıstık"` veya `"peanut"` girdiğinde `Antep fıstığı`, `Şam fıstığı`, `çam fıstığı`, `dolmalık fıstık`, `pistachio` ve `pine nut` ifadeleri dışlanarak yanlış pozitif önlenir. Kullanıcı `"Antep fıstığı"` / `"pistachio"` girerse yalnızca Antep fıstığı grubu; `"ağaç yemişi"` / `"tree nuts"` girerse ağaç yemişleri (yer fıstığı hariç); `"kuruyemiş"` / `"nuts"` girerse hem yer fıstığı hem ağaç yemişleri taranır.
4. **Kelime sınırı ve bilinen dışlamalar:** Kısa ve gömülü yanlış pozitifleri (`egg` ↔ `eggplant`, `nut` ↔ `nutmeg`/`coconut`, `butter` ↔ `butternut`/`peanut butter`, `un` ↔ `uzun`/`tuzunu`/`unutma`/`unutmayın`, `soy` ↔ `soyun`/`soymak`, `ceviz` ↔ `hindistan cevizi`, `buğday` ↔ `karabuğday`, `kek` ↔ `kekik`, `beze` ↔ `bezelye`, buğdaysız unlar, vegan süt ürünleri ve `-sız/-suz`/`-free` ifadeleri) önlemek için token sınırları ve grup bazlı dışlama maskeleri kullanılır.

- Gerekçe: v1.0 için eksiksiz bir gıda taksonomisi yerine yüksek etkili, anlaşılır ve düşük yanlış-pozitifli bir deterministik güvenlik ağı gerekir.
- Reddedilen seçenek(ler): Basit `contains(ignoreCase = true)` alt dize araması (`un` / `egg` / `nut` / `soy` kelimelerinde yoğun yanlış pozitif üretir ve `İ/ı` eşleşmesini bozar) ya da tam gıda ontolojisi kurmak (v1.0 kapsamı dışı).
- Sonuç: Sözlük bilinmeyen yerel ürün markalarını veya bileşik sosların gizli içeriklerini yakalayamaz; bu sınır hem `settings_allergen_note` hem de `recipe_allergen_check_reminder` metinlerinde *"temiz"* güvencesi vermeden kullanıcıya açıkça belirtilir.
