# Buzdolabı Sihirbazı — Görsel Tanıma ve AI Hattı İyileştirme Alanları

> **Belge Amacı:** Bu belge, mevcut görsel malzeme tanıma ve yapay zekâ altyapısının ticari, ölçeklenebilir ve gerçek kullanıcıya hazır (Product-Ready) bir ürüne dönüştürülebilmesi için gereken teknik, mimari ve ürün deneyimi iyileştirmelerini detaylandırmaktadır. Kod blokları yerine sistem mimarisi, ürün mekaniği, riskler ve çözüm yaklaşımlarına odaklanır.

---

## 1. Yönetici Özeti ve Mevcut Durum

Buzdolabı Sihirbazı'nda görselden malzeme tanıma akışı uçtan uca çalışır durumdadır. Projede kurulan temel mimari ilkeler oldukça güçlüdür:

- **BFF (Backend-for-Frontend) İzolasyonu:** İstemcide hiçbir API anahtarı tutulmaz, tüm yapay zekâ çağrıları sunucu üzerinden güvenli bir hatta yürütülür.
- **Sıfır Güven (Zero Trust) İlkesi:** Modelin çıktısı doğrudan doğru kabul edilmez; sunucu tarafında sıkı şema ve içerik denetiminden geçer.
- **Deterministik Kanonik Kimlik:** Veritabanı ve kiler eşleştirmesi modelin keyfiyetine bırakılmamış, testlerle korunan kural tabanlı bir katalog eşleştiricisine bağlanmıştır.
- **İnsan Onayı (Human-in-the-Loop):** Yapay zekâ bir karar verici değil, asistan olarak konumlandırılmış; son onay kullanıcıya bırakılmıştır.

**Ancak bu sağlam savunma zırhına rağmen, sistemin çekirdeğindeki yapay zekâ yönlendirmesi ve görsel işleme hattı henüz bir prototip/MVP aşamasındadır.** Canlı ortamda yapılan ilk testler ve mimari kayıtlar ([ADR-0019](docs/adr/0019-gorsel-tanima-stratejisi.md), [TEST_LOG.md](TEST_LOG.md)); 27,5 saniyeyi bulan gecikmeler, ölçümlenmemiş doğruluk oranları, yüksek sağlayıcı hata oranları ve cihaz üstü ön kontrol eksikliği gibi kritik darboğazları ortaya koymuştur.

Aşağıda, sistemin gerçek bir üretim ortamına taşınması için atılması gereken adımlar detaylandırılmıştır.

---

## 2. Prompt Mühendisliği ve Model Yönlendirmesi

Mevcut sistem istemi (system instruction), modele rolünü ve temel kurallarını hatırlatan genel bir çerçeve sunar. Ancak buzdolabı içi, bilgisayarlı görü (computer vision) açısından dünyanın en zorlu, gürültülü ve düzensiz sahnelerinden biridir.

### 2.1. Zero-Shot Zayıflığından Few-Shot ve Çoklu Senaryo Kılavuzluğuna Geçiş
- **Mevcut Sorun:** İstem sıfır örnekle (zero-shot) çalışmaktadır. Model; poşete sarılı maydanozu, şeffaf saklama kabındaki dünkü yemeği, yarısı kesilmiş limonu veya ambalajı ters dönmüş yoğurt kabını nasıl yorumlayacağına dair hiçbir somut referansa sahip değildir.
- **İyileştirme:** İstem içine buzdolabı ortamına özgü tipik sınır durumları (edge-cases) içeren az sayıda ama çok nitelikli örnek (few-shot prompting) eklenmelidir. Model; ambalajlı ürün ile taze ürünü, işlenmiş yemek ile çiğ malzemeyi nasıl ayırt etmesi gerektiğini örnekler üzerinden öğrenmelidir.

### 2.2. Düşünce Zinciri (Chain-of-Thought / CoT) ile Yapılandırılmış Tarama
- **Mevcut Sorun:** Modele doğrudan "fotoğraftaki yiyecekleri listele" talimatı verilmektedir. Model görseli bir bütün olarak algılamaya çalışırken derinlikteki veya küçük nesneleri atlamaktadır (ilk canlı testte poşetteki yeşillikler ve arkadaki makarnanın kaçırılması gibi).
- **İyileştirme:** Modelin çıkarım süreci insan gözünün tarama mantığına benzer bir düşünce zincirine yönlendirilmelidir:
  1. *Aşama 1 (Bölge Taraması):* Önce raf raf (üst raf, orta raf, kapak cepleri, sebzelik) ayrıştırma yap.
  2. *Aşama 2 (Metin ve Ambalaj Tespiti):* Ambalajlı ürünlerin üzerindeki Türkçe/İngilizce etiket yazılarını oku.
  3. *Aşama 3 (Açık ve Taze Gıdalar):* Poşet içindeki veya tabaktaki açık meyve, sebze ve şarküteri ürünlerini tespit et.
  4. *Aşama 4 (Sonuç Birleştirme):* Tüm bölgelerden çıkarılan adayları tekilleştir ve güven puanlarıyla listele.

### 2.3. Konumsal Eşleme (Spatial Grounding / Bounding Box)
- **Mevcut Sorun:** Model yalnızca "Domates, güven: 0.95" şeklinde düz bir metin döndürmektedir. Modelin buzdolabının neresindeki nesneye domates dediği bilinmemektedir. Yanlış bir tespitte (halüsinasyon) kullanıcının bunu görsel üzerinde kontrol etmesi ve anlamlandırması imkânsızdır.
- **İyileştirme:** Modelden her malzeme adayı için görsel üzerindeki koordinatları (2D sınırlayıcı kutu / bounding box) istenmelidir. Bu sayede kullanıcı arayüzünde fotoğrafa dokunulduğunda kutular vurgulanabilir, yapay zekânın neye dayanarak o kararı verdiği kullanıcıya görsel olarak kanıtlanabilir.

### 2.4. Hacim ve Miktar Tahmini Beklentisinin Yönetimi
- **Mevcut Sorun:** İstem, modelden görünüyorsa miktar tahmin etmesini istemektedir. Oysa 2D fotoğraftan derinlik ve ağırlık tahmini yapmak yapay zekânın en zayıf olduğu alanlardandır (örneğin yarım kavanoz salçanın dolu sanılması veya arkadaki yumurtaların sayılamaması).
- **İyileştirme:** Modelden kesin adet/gramaj istemek yerine kategorik doluluk ve yaklaşık görünürlük bilgisi talep edilmeli; kesin miktar kullanıcı onay ekranında zahmetsizce seçilebilecek pratik bir arayüze devredilmelidir.

---

## 3. Performans ve Kullanıcı Deneyimi (UX / Latency)

### 3.1. Gecikme Darboğazı (27,5 Saniye p95)
- **Mevcut Sorun:** Canlı ölçümlerde p95 yanıt süresi 27,5 saniye çıkmıştır. Projenin kendi izleme dokümanındaki 8 saniyelik alarm eşiği (`docs/backend-monitoring.md`) aslında `/api/v1/recipes/generate` için tanımlıdır; tanıma uç noktasının kendi eşiği henüz yok — bu da ayrıca kapatılması gereken bir boşluktur. Bir mobil kullanıcının kamera çekiminden sonra 25-30 saniye boyunca dönen bir yükleme simgesine (spinner) bakması, doğrudan uygulamanın terk edilmesine (churn) yol açar.
- **İyileştirme:**
  - **Akışkan Yanıt (Streaming):** Modelin tüm JSON'ı tek seferde bitirmesini beklemek yerine, tespit edilen her malzeme anında istemciye akıtılmalı (Server-Sent Events veya WebSockets); kullanıcı arayüzünde malzemeler ekrana tek tek düşerek canlı bir "keşif" hissi verilmelidir.
  - **Düşünme Bütçesi (Thinking Budget) Ayarı:** Çok aşamalı derin düşünen modeller yerine görsel tanıma için optimize edilmiş, gecikmesi düşük ve hızlı multimodal modeller tercih edilmeli veya modelin aşırı analiz süresi kısıtlanmalıdır.

### 3.2. Yavaş Bağlantılarda Görsel Yükleme Süresi
- **Mevcut Sorun:** İstemci tarafında 1280px ve %85 JPEG sıkıştırması olsa da, 3G veya zayıf 4G çeken ortamlarda (özellikle mutfakların kör noktalarında) fotoğrafın sunucuya yüklenmesi ek gecikme yaratmaktadır.
- **İyileştirme:** Yükleme işlemi istemcide aşamalı olarak başlatılmalı (kullanıcı deklanşöre bastığı anda ön yükleme), görsel kalitesi ile modelin tanıma eşiği arasındaki en verimli sıkıştırma dengesi deneysel olarak tespit edilmelidir.

---

## 4. Altyapı, Maliyet ve Sağlayıcı Güvenilirliği (SLA)

### 4.1. Ücretsiz Katman Açmazı ve Kota Yönetimi
- **Mevcut Sorun:** Testlerde karşılaşılan HTTP 429 hataları, projenin günlük 20 istek sınırı olan ücretsiz sağlayıcı katmanında bulunduğunu göstermektedir. Görsel token'ları metin token'larına göre belirgin şekilde pahalıdır.
- **İyileştirme:** Sistemin kurumsal/ücretli faturalandırma katmanına geçirilmesi, kullanıcı başına günlük adil kullanım kotalarının (ADR-0018 Redis sayacı) dinamik olarak izlenmesi ve bütçe aşım alarmlarının kurulması zorunludur.

### 4.2. Sağlayıcı Kararsızlığı ve Kesinti Dayanıklılığı (HTTP 503)
- **Mevcut Sorun:** Canlı denemelerde 5 çağrının 4'ü sağlayıcı yoğunluğu nedeniyle geçici arıza (HTTP 503) vermiştir. Yeniden deneme (retry) mekanizması eklenmiş olsa da tek bir sağlayıcıya (Gemini) göbekten bağlı olmak servis sürekliliği açısından risklidir.
- **İyileştirme:** Çoklu sağlayıcı (Multi-provider Fallback) mimarisi kurulmalıdır. Birincil model yanıt vermediğinde veya kota aşıldığında istek şeffaf biçimde ikincil bir modele veya sağlayıcıya yönlendirilebilmelidir.

---

## 5. Cihaz Üstü Ön Filtreleme (On-Device Gatekeeper)

ADR-0019 Karar 5'te mimari olarak kabul edilen ancak henüz kodlanmayan cihaz üstü ML Kit katmanı, sistemin hem maliyetini hem de hızını kurtaracak en kritik parçadır.

### 5.1. Gereksiz ve Hatalı Çekimlerin Engellenmesi
- **Mevcut Durum:** Kullanıcı yanlışlıkla parmağını, boş bir duvarı, oturma odasını veya evcil hayvanını çektiğinde fotoğraf doğrudan buluta gönderilmekte, gereksiz gidiş-dönüş süresi yaşanmakta ve pahalı model token'ı harcanmaktadır.
- **İyileştirme:** Cihazda çevrimdışı ve sıfır maliyetle çalışan ML Kit Image Labeling katmanı devreye alınmalıdır. Fotoğrafta asgari düzeyde yiyecek, ambalaj veya mutfak eşyası tespit edilemiyorsa, istek henüz telefondayken nazik bir uyarıyla ("Fotoğrafta yiyecek tespit edilemedi, lütfen buzdolabınızı daha yakından çekin") durdurulmalıdır.

### 5.2. Hibrit Tanıma (Barkod ve Ambalaj Metni)
- **İyileştirme:** Buzdolabındaki süt kutusu, peynir paketi veya sos şişelerinin barkodları cihaz üstü ML Kit Barcode Scanning ile anında okunabilir. Barkod okunabildiğinde ürün kimliği LLM tahminine değil doğrudan katalog eşleşmesine dayanır. Bunun iki sınırı var ve ölçülmeden büyütülmemeli: buzdolabındaki ambalajların çoğu kameraya dönük değildir, ve okunan barkodun karşılığı yerel katalogda yoksa kazanç sıfırdır. Yani bu bir kapsam artışı değil, kapsandığı yerde kesinlik artışıdır.

---

## 6. Kalite Güvencesi ve Ölçümleme (Evaluation Pipeline)

Mevcut test altyapısı birim testler, mimari kapılar ve sahte motorlar (MockEngine) açısından son derece zengindir. Ancak işin "yapay zekâ kalitesi" tarafında çok büyük bir boşluk bulunmaktadır.

### 6.1. Etiketli Altın Veri Seti (Golden Dataset) Eksikliği
- **Mevcut Durum:** TEST_LOG dokümanında da dürüstçe ifade edildiği üzere: *"Bu bir duman testi, doğruluk ölçümü değil. Tek fotoğraf precision/recall vermez."* Modelin gerçekte ne kadar başarılı olduğu bilinmemektedir.
- **İyileştirme:**
  - Farklı buzdolabı tiplerini (kalabalık, düzenli, derin dondurucu, yetersiz ışıklı, tek raflı) temsil eden en az 50–100 adet gerçek fotoğraftan oluşan etiketli bir veri kümesi oluşturulmalıdır.
  - Bu fotoğraflarda hangi malzemelerin gerçekten bulunduğu insan gözüyle etiketlenmeli (ground truth); her model veya prompt değişikliğinde bu set otomatik çalıştırılarak Kesinlik (Precision) ve Duyarlılık (Recall) metrikleri raporlanmalıdır.

### 6.2. Regresyon Kapısı (Prompt/Model Regression)
- **İyileştirme:** Prompt metninde yapılan tek bir kelimelik değişikliğin veya Google'ın model sürümünü güncellemesinin genel tanıma başarısını düşürüp düşürmediği CI/CD hattında otomatik olarak denetlenmelidir. Belirlenen başarı eşiğinin (örneğin en az %85 F1 skoru) altına düşen değişiklikler derleme kapısından geçirilmemelidir.

---

## 7. Kullanıcı Doğrulama Arayüzü (Human-in-the-Loop Zenginleştirmesi)

Yapay zekânın mükemmel olamayacağı bir doğa kanunudur; bu açığı kapatacak olan şey akıllı ve sürtünmesiz bir kullanıcı arayüzüdür.

### 7.1. Güven Skoruna Göre Kademeli Gruplama
- **Mevcut Durum:** Adaylar kullanıcıya tek bir uzun liste olarak sunulmaktadır.
- **İyileştirme:** Arayüzde malzemeler modelin güven skoruna göre ikiye ayrılmalıdır:
  - *Kesin Görünenler (Güven ≥ 0.85):* Kullanıcıya onaylanmış olarak sunulur, tek dokunuşla gerekirse çıkarılır.
  - *Emin Olunamayanlar (0.60 ≤ Güven < 0.85):* Kullanıcının önüne soru işaretiyle ve görsel odaklama ile gelir ("Bunu peynir olarak gördük, doğru mu?").

### 7.2. Sürtünmesiz Düzeltme Mekanizmaları
- **İyileştirme:** Yanlış tanınan bir ürünü düzeltmek veya kaçırılan bir ürünü eklemek için tam klavye araması yerine; tek dokunuşla kategori bazlı sık kullanılan malzeme önerileri, hızlı kaydırma hareketleri (swipe-to-delete) ve sesli ekleme ("ayrıca iki adet limon var") gibi pratik girdi kanalları eklenmelidir.

---

## 8. Önceliklendirilmiş Eylem Planı (Yol Haritası Özeti)

Üretim olgunluğuna ulaşmak için önerilen uygulama sırası:

> **Önce açık issue'lara bakıldı** (`gh issue list`, 3 Eyl 2026). Aşağıdaki
> maddelerin üçü **zaten açık bir issue'dur**; bu belge onların yerine geçmez,
> içlerine yorum olarak işlenir. Yeni issue yalnız "issue yok" yazan satırlar
> için açılır — kopya issue tartışmayı ikiye böler (bkz. `CLAUDE.md` § İş akışı).

| Öncelik | Faz / Konu | Issue | Beklenen Kazanım |
|---|---|---|---|
| **P0** | **Altın Test Seti ve Ölçümleme** | **#11** (açık) — TR/EN altın test seti ve regresyon kapısı; #3 ile bağlantılı | Kalitenin ilk kez sayısallaştırılması, kör uçuşun bitmesi. |
| **P0** | **Sağlayıcı / Kota / SLA Yönetimi** | **#107** (açık) — ücretsiz katman ve plan bazlı kota | HTTP 503 ve 429 kesintilerinin son bulması, bütçe kontrolü. |
| **P1** | **Gecikme İyileştirmesi ve Streaming** | issue yok | 27 saniyelik kör beklemenin ortadan kaldırılması, canlı UX. **Önce §8.1'deki takasa bakın.** |
| **P1** | **Cihaz Üstü Ön Kapı (ML Kit)** | **#108** (açık) — ADR-0019 Karar 5 | Gereksiz çekimlerin cihazda elenmesi. Maliyet kazancı **ölçülmedi**; #108 zaten "ön kapının değeri ölçülemiyordu" başlığıyla açık — önce ölçüm, sonra hedef. |
| **P2** | **Few-Shot ve CoT Prompt Zenginleştirmesi** | issue yok (#11'in kapsamına girebilir) | Karmaşık buzdolaplarında kaçırılan malzemelerin yakalanması. **Önce §8.1'deki takasa bakın.** **Kısmen yapıldı (4 Eyl 2026, istem v1.1):** tarama sırası, sınır durumları ve miktar daraltması eklendi; şema değişmedi. Gerçek few-shot (örnek fotoğraf çiftleri) ve görünür CoT **yapılmadı** — ikisi de şema/lisans gerektiriyor, gerekçe `TEST_LOG.md`'de. **Kazanç ölçülmedi:** #11 kurulana kadar ölçülemez. |
| **P2** | **Spatial Grounding (Kutularla Gösterme)** | issue yok | Yanılsamaların (hallucination) kullanıcı tarafından anında fark edilmesi ve güven inşası. |
| **P3** | **Doğrulama Ekranı Mikro-Etkileşimleri** | issue yok | İnsan onay adımının zahmetsiz ve eğlenceli hale getirilmesi. |

### 8.1. Bu belgenin kendi içindeki iki çatışma

Yukarıdaki maddeler bağımsız değil; ikisi birbirini geri alır. Sıraya
girmeden önce karar verilmesi gereken iki takas var.

**1. Prompt zenginleştirmesi ↔ gecikme.** §2.1–2.3 (few-shot örnekleri,
düşünce zinciri, sınırlayıcı kutular) hem girdi hem çıktı token'ını ve modelin
düşünme süresini artırır. §3.1'in hedefi ise p95'i 27,5 saniyeden aşağı
çekmek. İkisi aynı anda P1/P2'ye konulamaz: ya önce gecikme bütçesi belirlenir
ve prompt o bütçeye sığdırılır, ya da doğruluk uğruna gecikme hedefi bilinçli
olarak gevşetilir. Belgenin ilk hâli ikisini de "iyileştirme" diye yan yana
koyuyordu; bu bir plan değil, iki dilek.

**2. Streaming ↔ sıfır güven kapısı.** §3.1'in akışkan yanıt önerisi
ADR-0019 Karar 4 ile çakışır: sunucu, modelin **tam** çıktısını şemaya karşı
doğrulamadan istemciye hiçbir şey vermez, ham metin yanıta hiç girmez. Malzeme
malzeme akıtmak ya bu kapıyı deler ya da kapının parça bazlı yeniden
tasarlanmasını gerektirir (her parçanın kendi başına doğrulanabilir olması).
Bu, UX cilası değil bir **mimari karardır** ve yeni bir ADR ister.

Ek olarak: prompt'ta yapılan her değişiklik
`RecognitionSchema.PROMPT_VERSION`'ı artırmak zorundadır — sürüm yanıtla
birlikte loglanır ve kalite düşüşünün modelden mi prompt'tan mı geldiğini
ayırt eden tek şey odur (issue #11). Few-shot ve bounding box eklemek ayrıca
yanıt şemasını ve `RecognitionResponseValidator`'ı değiştirir; ikisi de
issue #11'in regresyon kapısı kurulmadan yapılırsa etkisi ölçülemez.
