# ADR-0019 — Görsel Tanıma: Sunucu Tarafı Multimodal Model, Kural Tabanlı Kanonikleştirme ve Cihaz Üstü Ön Kapı

- Durum: Kabul edildi (cihaz üstü katman ayrı issue'da uygulanacak)
- Tarih: 15 Ağustos 2026
- Kapsam: Issue #3, ROADMAP §9.3.3 / §9.3.4
- İlişkili: [ADR-0006](0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md) Karar 1 ve 4 ·
  [ADR-0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) ·
  [ADR-0018](0018-paylasilan-kota-sayaci.md) (kota, tanıma maliyetini de sınırlar)

## Bağlam

Tanıma akışı (Photo Picker → ön işleme → aday doğrulama → devir) uçtan uca
çalışıyordu ama **tanımanın kendisi sahteydi**: `/api/v1/ingredients/recognize`
görsele hiç bakmadan sabit dört aday döndürüyordu (domates, yumurta, süt,
maydanoz). Ürünün ana vaadi — "buzdolabına bak, ne var gör" — kod tarafında
mevcut değildi.

Sahtelik gizli de değildi: fikstür `Routing.kt` içine gömülüydü ve tek tanıma
yoluydu. Yani yalnız "eksik" değil, **yanlış yerde** duruyordu.

## Karar 1 — Malzeme tanıma sunucu tarafında, multimodal bir modelle yapılır

Görsel, BFF üzerinden multimodal modele (varsayılan `gemini-3.6-flash`; 3 Eylül 2026'da `gemini-2.5-flash` yeni anahtarlara kapatıldığı için değişti, `LLM_MODEL` ile ezilebilir) gönderilir;
Structured Outputs (`recognition-v1`) ile sabit biçimde yanıt istenir.

### Gerekçe

- **Anahtar istemcide olamaz** (ADR-0006 Karar 1/4). APK'ya gömülen her sır
  çıkarılabilir ve tanıma çağrısı doğrudan para harcar.
- **Kota tek yerde uygulanabilir.** ADR-0018'in paylaşılan sayacı hem tarif hem
  tanıma çağrılarını aynı bütçe altında tutuyor; istemci tarafı bir model bunu
  imkânsız kılardı.
- **Prompt ve şema sürümlenebilir.** Kalite düşüşünün model değişiminden mi
  prompt değişiminden mi geldiği ancak sunucu tarafında ayırt edilebilir
  (issue #11).

### Reddedilen seçenekler

- **Yalnız cihaz üstü ML Kit etiketleme.** Ücretsiz ve çevrimdışı çalışır ama
  ürettiği etiketler jeneriktir ("Food", "Fruit", "Produce"). Kullanıcının
  ihtiyacı "meyve" değil "elma, 3 adet".
- **Kendi görüntü modelimizi eğitmek.** Etiketli buzdolabı veri seti, eğitim ve
  barındırma maliyeti; tek kişilik bir ekipte orantısız.
- **İstemci tarafında doğrudan Gemini çağrısı.** Anahtar sızar, kota
  uygulanamaz, prompt sürümlenemez. Değerlendirilmedi bile.

## Karar 2 — Kanonik malzeme kimliği modelden istenmez, kural tabanlı üretilir

Model yalnız **ad** ve **güven skoru** döndürür. `ing-tomato` gibi kanonik
kimlik `IngredientNormalizer` tarafından, elle bakılan bir katalog üzerinden
üretilir.

### Gerekçe

Kimliği modele bıraksaydık, model onu kararlılıkla tekrar etmezdi. Kullanıcının
kilerindeki kayıtlar model sürümü değiştiğinde sessizce kayar; "domates" iki
farklı kimlikle iki ayrı satıra dönerdi ve bunu ancak kullanıcı fark ederdi.

Kimlik, kullanıcının cihazındaki veriye yazılan **kalıcı** bir değerdir. Kalıcı
bir değeri olasılıksal bir sistemden almak, geri alınması pahalı bir karardır.

Kural tabanlı normalizasyon ayrıca test edilebilir: "domatesler", "Domates",
"kırmızı domates", "tomatoes" ve "Tomato" tek kimliğe düşer ve bu, 21 testle
bağlıdır.

### Katalogda olmayan malzeme reddedilmez

Bilinmeyen ad `ing-x-` önekli türetilmiş bir kimlikle geçer ve kullanıcı
doğrulamasına düşer. Katalog eksikliği, gerçekten buzdolabında duran bir şeyi
görünmez yapmamalı; katalog bir filtre değil, bir eşleme tablosudur.

## Karar 3 — Boş sonuç bir hata değildir; nedeni sözleşmede taşınır

`RecognizeResponse` yeni bir alan taşır: `outcome` ∈ `ok` · `no-food` ·
`unclear`.

Boş aday listesi tek başına anlamsızdır — kullanıcı "buzdolabım mı boş?" ile
"fotoğrafım mı kötü?" arasında kalır. İki durum farklı **eylem** gerektirir:
biri "başka bir fotoğraf çek", diğeri "yaklaş ve ışığı artır".

İstemci bu alanı `AppError.NoFoodInImage` ve `AppError.RecognitionUnclear`
hatalarına eşler; ikisi de mevcut hata yüzeyinde, yerelleştirilmiş metinle
gösterilir.

**Model "ok" dese bile aday üretilmediyse sunucu `ok` döndürmez.** İki sinyal
çeliştiğinde gerçekte ne olduğu kazanır.

## Karar 4 — Model çıktısı doğrulanır; ham metin yanıta girmez

Structured Outputs alan adlarını garanti eder, **değerlerin anlamlı olduğunu
değil**. `RecognitionResponseValidator` şunları karşılar: aralık dışı güven
skoru, aynı malzemenin tekrarı, boş/aşırı uzun ad, tanınmayan birim, absürt
miktar, şişirilmiş liste.

Ayrıca ad, yanıta girmeden önce `ContentGuard`'dan geçer. Gerekçe issue #10 ile
aynı ama yüzey yeni: **görsel de kontrol edilemeyen bir girdidir.** Buzdolabı
kapağına yapıştırılmış bir not, paket üzerindeki metin ya da kasten
yerleştirilmiş bir kağıt modele talimat gibi okunabilir ve model onu "malzeme
adı" olarak geri yankılayabilir. Sistem talimatı görüntüdeki metnin **veri**
olduğunu açıkça söylüyor; doğrulayıcı ikinci savunma hattı.

## Karar 5 — Cihaz üstü ML Kit katmanı bir **ön kapı** olarak eklenir, tanıyıcı olarak değil

ROADMAP §9.3.3'ün öngördüğü hibrit yapı şu iş bölümüyle kurulur:

| Katman | İş | Neden orada |
|---|---|---|
| ML Kit (cihaz) | "Bu fotoğrafta yiyecek var mı?" ön kapısı; barkod ve paket metni (OCR) | Ücretsiz, çevrimdışı, gecikmesiz. Duvar fotoğrafı için ücretli çağrı yapılmaz |
| Multimodal model (sunucu) | Malzemenin ne olduğu, miktarı, güven skoru | Jenerik etiket değil, ürüne dönük yanıt |

**Bu ADR'de karar verildi, uygulaması ayrı issue'da.** Nedeni dürüstçe:
cihaz üstü katman emülatör/cihaz testi gerektiriyor ve APK boyutuna dokunuyor;
sunucu tarafındaki sahteliği düzeltmekle aynı PR'a sıkıştırmak, ikisini de
yüzeysel bırakırdı.

Barkodun ayrıca ürün adı çözümlemesi (barkod → ürün) bir veri kaynağı gerektirir
ve o kendi kararıdır; bu ADR yalnız barkodun **okunmasını** kapsıyor.

## Sonuçlar

### Olumlu

- Ürünün ana vaadi kod tarafında gerçek: servis fotoğrafa bakıyor.
- Kanonik kimlik deterministik ve testli; kiler eşleştirmesi model sürümüne
  bağımlı değil.
- Boş sonuç kullanıcıya ne yapacağını söylüyor.
- Fikstür yolu korundu: LLM anahtarı olmayan ortamlarda servis ayakta kalıyor
  ve **yüksek sesle uyarıyor** (sessizce sahte çalışmıyor).

### Bedel

- **Her tanıma bir model çağrısı.** Görsel token'ları metinden pahalıdır.
  Karşı önlemler: istemci ön işlemesi (≤1280px, %85 JPEG — ROADMAP §9.3.2),
  oturum içi görsel önbelleği (aynı fotoğraf iki kez ücret ödemez), onarım
  isteğinde görselin tekrar gönderilmemesi ve ADR-0018'in kotası.
- **Doğruluk henüz ölçülmedi.** Aşağıya bakın.

### Açık kalanlar

- **Canlı model çağrısı hiç koşulmadı.** LLM anahtarı yok; tüm doğrulama
  MockEngine ile yapıldı (issue #2'nin `LlmRecipeGenerator`'ı da aynı yoldan
  yazılmıştı). Gerçek modelin ne döndürdüğü anahtarla ölçülecek.
- **Düşük güven eşiği (0,6) gerçek skor dağılımıyla doğrulanmadı.** Bugünkü
  değer istemciden devralındı; etiketli görsel seti ve gerçek çağrılar
  gerektiriyor (issue #3'ün açık maddesi, issue #11 ile koordineli).
- **Precision/recall raporu yok.** Aynı ön koşullar.
- Cihaz üstü ML Kit katmanı (Karar 5) ayrı issue'da.

## Yan bulgu — bu ADR'nin dışında ama aynı PR'da düzeltildi

`LlmGenerationConfig.responseMimeType` bir **varsayılan değerdi** ve
kotlinx.serialization varsayılana eşit alanları kodlamaz. Yani
`responseMimeType: "application/json"` tel üzerine **hiç yazılmıyordu**; Gemini
ise `responseSchema`'yı ancak mime türü verildiğinde zorunlu kılıyor. Yapısal
çıktı istenmiş gibi görünüp istenmiyordu.

Tarif akışında fark edilmemişti çünkü doğrulayıcı ve onarım (issue #2) hatayı
yutuyordu: model yine çoğunlukla JSON döndürdüğü için sonuç "çalışıyor"
görünüyordu. Aynı tuzak `RecognizeResponse.outcome` alanında da vardı ve
sözleşmede `required` duran bir alan yanıtta eksik kalıyordu.

Ders: **`@Serializable` bir sınıfta varsayılan değer, "her zaman gönderilir"
demek değildir.** Sözleşmede zorunlu olan alan varsayılan taşımamalı.
