# ADR-0005 — Fiyat Karşılaştırma Yasal Veri Sağlayıcı Seçimi ve Feature Flag Mimarisi

- Durum: Kabul edildi
- Tarih: 31 Temmuz 2026
- Kapsam: Issue #24, ROADMAP §12 (Faz 6), §16 Risk Kaydı

## Bağlam

Buzdolabı Sihirbazı'nın Faz 6 (Market Fiyat Karşılaştırma) hedefleri arasında, alışveriş listesindeki eksik malzemelerin yerel marketlerdeki fiyatlarını karşılaştırmak yer almaktadır. Ancak ROADMAP §12.6.1 uyarınca, "yasal ve sürdürülebilir bir veri sağlayıcısı bulunmadan teknik entegrasyon başlamaz" kuralı dondurulmuştur. Risk kaydında (§16) "Market verisi için yasal/teknik sağlayıcı bulunamaması" Yüksek/Yüksek risk kategorisindedir.

Türkiye pazarındaki zincir marketler (Migros, CarrefourSA, A101, BİM, Şok vb.) ve fiyat karşılaştırma platformları incelendiğinde:
1. Kamuya açık, ücretsiz veya üçüncü taraf mobil uygulamalara izin verilen resmi bir geliştirici API'si bulunmamaktadır.
2. Ürün görseli, marka adı ve anlık fiyat verilerini izinsiz çekmek (web/app scraping), Hizmet Kullanım Şartları'na, FSEK, KVKK ve TCK §243-244 maddelerine aykırılık teşkil etmekte ve mağaza yayınını (Play Store Data Safety / telif) riske atmaktadır.
3. Fiyatların mağaza/şube bazlı değişebilmesi nedeniyle hassas konum izni ihtiyacı doğmakta, bu da kullanıcı gizliliği ve veri bütçesi açısından ek yük oluşturmaktadır.

## Karar 1 — MVP fiyatsız (fiyat karşılaştırma kapalı) olarak yayınlanacaktır

Üretimde gösterilen her fiyat verisinin yasal dayanağının belgelenmesi zorunludur. Uygun yasal/lisanslı sağlayıcı bulunamadığı için MVP sürümü fiyatsız olarak yayınlanacaktır.

- Gerekçe: Yasal dayanağı olmayan veri kullanımı telif ve yaptırım riski doğurur. Alışveriş listesi (Room kalıcılığı, miktar birleştirme, tamamlandı işaretleme) fiyat karşılaştırması olmadan da tek başına tam işlevseldir ve bağımsız değer üretir.
- Reddedilen seçenekler:
  - İzinsiz web/app scraping (Yasal riskler ve kırılganlık nedeniyle kesinlikle reddedildi).
  - Sahte (mock) veya güncel olmayan fiyat verilerini kullanıcıya gerçekmiş gibi sunmak (Kullanıcı güvenini zedeleyeceği için reddedildi).
- Sonuç: MVP'de fiyat karşılaştırma kartları gösterilmez; konum izni (`ACCESS_FINE_LOCATION`) istenmez.

## Karar 2 — Fiyat karşılaştırma özelliği dinamik `FeatureFlagRepository` arkasında tutulacaktır

Gelecekte resmi bir B2B/lisanslı veri sağlayıcısı ile anlaşma sağlandığında veya pilot bölgede dinamik deneme yapılmak istendiğinde mimarinin hazır olması için `FeatureFlagRepository` kurulacaktır.

- Gerekçe: Feature flag varsayılan olarak `false` değerini döner. Sağlayıcı kesintisinde veya bayrak kapalıyken alışveriş listesi ve tarif akışları 100% izolasyonla çalışmaya devam eder.
- Reddedilen seçenekler:
  - Fiyat karşılaştırma modülünü kod tabanından tamamen silmek (İleride sağlayıcı bulunduğunda sıfırdan mimari kurmayı gerektireceği için reddedildi).
  - Sert-kodlu `if (false)` kontrolleri kullanmak (RemoteConfig veya test senaryolarında bayrak değiştirmeyi engellediği için reddedildi).
- Sonuç: `FeatureFlagRepository` sözleşmesi ve geleceğe yönelik `MarketPrice` / `NormalizedUnitPrice` (`₺/kg`, `₺/L`) veri modelleri domain katmanında dondurulmuştur.
