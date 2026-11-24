# Mimari Karar Kayıtları (ADR)

> Süreç belgesi — issue #29. İlk dört ADR bu belge yazılmadan önce üretildi;
> biçim onlardan geriye dönük çıkarıldı, yeni ADR'ler aşağıdaki şablonu izler.

ADR, **geri alınması pahalı** bir kararın gerekçesini kararın alındığı andaki
bilgiyle dondurur. Amaç kod incelemesinden anlaşılamayan "neden böyle?"
sorusunu aylar sonra cevaplayabilmek.

## Ne zaman ADR yazılır?

Yaz:

- Katmanlar arası sınır veya modül yapısı değişiyorsa
- Bir kütüphane/çerçeve seçiliyor ya da değiştiriliyorsa (DI, kalıcılık, ağ)
- Veri modeli veya kalıcılık şeması geri dönüşü zor biçimde değişiyorsa
- Gizlilik, güvenlik veya yasal sonucu olan bir tercih yapılıyorsa
- Bir seçenek **bilerek** reddediliyorsa (reddin gerekçesi en değerli kısımdır)

Yazma:

- Hata düzeltmesi, refactor, bağımlılık sürüm yükseltmesi
- Kararı kodun kendisi zaten açıkça anlatıyorsa
- Tek bir PR'ın ötesine geçmeyen yerel tercihler

Kararsız kaldığında: karar bir yıl sonra "bunu neden yapmışız?" dedirtecekse yaz.

## Nasıl yazılır?

1. Sıradaki numarayı al (`0005`, `0006`, …) — numaralar boşluksuz ilerler.
2. `docs/adr/NNNN-kisa-slug.md` dosyasını şablonla oluştur.
3. PR'ı ilgili issue ile birlikte aç; ADR ve onu uygulayan kod aynı PR'da gider.
4. Merge sonrası aşağıdaki indekse satır ekle.

### Durum yaşam döngüsü

| Durum | Anlamı |
|---|---|
| `Önerildi` | Tartışmaya açık, henüz uygulanmadı |
| `Kabul edildi` | Yürürlükte; kod bu kararı izler |
| `Yerini aldı: ADR-NNNN` | Yeni bir ADR bu kararı değiştirdi |
| `Terk edildi` | Uygulanmadan vazgeçildi (gerekçesiyle) |

Kabul edilmiş bir ADR **düzenlenerek geçersizleştirilmez**: yeni ADR yazılır,
eskisinin durumu `Yerini aldı` olarak güncellenir ve iki kayıt birbirine
bağlanır. ADR-0002'nin ADR-0001 Karar 2'yi güncellemesi bu biçimin örneğidir.

### Şablon

```markdown
# ADR-NNNN — Kısa ve İddialı Başlık

- Durum: Önerildi | Kabul edildi | Yerini aldı: ADR-NNNN | Terk edildi
- Tarih: 26 Temmuz 2026
- Kapsam: Issue #N, ROADMAP §X.Y
- Bağlam: Kararı zorunlu kılan durum — hangi kısıt, hangi sorun, hangi kanıt.

## Karar 1 — <karar cümlesi>

Ne yapılacağı, emir kipiyle ve tek cümleyle.

- Gerekçe: neden bu seçenek.
- Reddedilen seçenek(ler): ne, neden olmadı.
- Sonuç: bu kararın getirdiği kısıt veya bakım yükü.

## Karar 2 — …
```

Birden çok bağımsız karar tek ADR'de toplanabilir (ADR-0001 ve ADR-0004 böyle);
kararlar birbirinden bağımsız olarak numaralanır ve ayrı ayrı okunabilir.

## İndeks

| ADR | Başlık | Durum | Tarih |
|---|---|---|---|
| [0001](0001-faz2-mimari-iskelet.md) | Faz 2 Mimari İskelet Kararları | Kabul edildi (Karar 1 → ADR-0017, Karar 2 → ADR-0002) | 14 Temmuz 2026 |
| [0002](0002-hilt-room-datastore-network.md) | DI, Kalıcılık ve Ağ Katmanı Kararları | Kabul edildi | 14 Temmuz 2026 |
| [0003](0003-navigation-ekranlar-remote-gecis.md) | Navigasyon, Ekran Seti ve Debug Remote Geçişi | Kabul edildi | 16 Temmuz 2026 |
| [0004](0004-localization-sertlestirme.md) | Localization Sertleştirme: Per-App Dil, Pseudo-Locale ve Biçimlendirme | Kabul edildi | 19 Temmuz 2026 |
| [0005](0005-fiyat-karsilastirma-saglayici-ve-feature-flag.md) | Fiyat Karşılaştırma Yasal Veri Sağlayıcı Seçimi ve Feature Flag Mimarisi | Kabul edildi | 31 Temmuz 2026 |
| [0006](0006-uretim-backend-teknolojisi-ve-paylasilan-modul.md) | Üretim Backend'i: Ktor, Monorepo Yerleşimi, Paylaşılan Modül ve Kimlik Doğrulama Modeli | Kabul edildi | 31 Temmuz 2026 |
| [0007](0007-release-signing-play-app-signing.md) | Release Signing Yapılandırması ve Play App Signing Yöntemi | Kabul edildi | 8 Ağustos 2026 |
| [0008](0008-kimlik-dogrulama-modu-ve-kisa-omurlu-belirtec.md) | Kimlik Doğrulama Modu ve Kısa Ömürlü Erişim Belirteci (ADR-0006 Karar 4'ün uygulaması) | Kabul edildi | 8 Ağustos 2026 |
| [0009](0009-backend-dagitim-hedefi.md) | Backend Dağıtım Hedefi: Google Cloud Run (ADR-0006 Karar 5'i kapatır) | Kabul edildi | 8 Ağustos 2026 |
| [0010](0010-istemci-ortam-modeli-ve-kimlik-akisi.md) | İstemci Ortam Modeli, Kimlik Akışı ve Certificate Pinning Kararı | Kabul edildi (Karar 4 → ADR-0016) | 8 Ağustos 2026 |
| [0011](0011-hareket-dili-ve-azaltilmis-hareket.md) | Hareket Dili, Azaltılmış Hareket Politikası ve Pull-to-Refresh Reddi | Kabul edildi | 9 Ağustos 2026 |
| [0012](0012-gorsel-regresyon-araci-ve-matris.md) | Görsel Regresyon Aracı, Matris ve Durumsuz Ekran Ayrımı | Kabul edildi | 9 Ağustos 2026 |
| [0013](0013-erisilebilirlik-kapisi.md) | Erişilebilirlik Kapısı: Semantik Ağaç Denetimi | Kabul edildi | 9 Ağustos 2026 |
| [0014](0014-durum-korunumu-ve-geri-davranisi.md) | Süreç Ölümünde Durum Korunumu, Geri Davranışı ve Gelen Paylaşım (`ACTION_SEND`) | Kabul edildi (Karar 7 eklendi: #195) | 11 Ağustos 2026 |
| [0015](0015-adaptif-duzen-ve-buyuk-ekran.md) | Adaptif Düzen: Pencere Sınıfı, Gezinme Rayı ve Büyük Ekran Kapısı | Kabul edildi | 11 Ağustos 2026 |
| [0016](0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md) | Sertifika Pinning: İki Katman, Build Girdisi Olarak Pinler ve Rotasyon Disiplini (ADR-0010 Karar 4'ü kapatır) | Kabul edildi | 12 Ağustos 2026 |
| [0017](0017-kademeli-modulerlesme-ve-convention-pluginleri.md) | Kademeli Modülerleşme: `build-logic` Convention Plugin'leri ve İlk Çekirdek Modüller (ADR-0001 Karar 1'i günceller) | Kabul edildi | 15 Ağustos 2026 |
| [0018](0018-paylasilan-kota-sayaci.md) | Kota Sayacı Paylaşılan Bir Depoya Taşınır (ADR-0009'un `max-instances` notunu kapatır) | Kabul edildi | 15 Ağustos 2026 |
| [0019](0019-gorsel-tanima-stratejisi.md) | Görsel Tanıma: Sunucu Tarafı Multimodal Model, Kural Tabanlı Kanonikleştirme ve Cihaz Üstü Ön Kapı | Kabul edildi | 15 Ağustos 2026 |
| [0020](0020-cokme-anr-izleme-araci.md) | Çökme/ANR İzleme SDK'sız Yapılır: Play Console Vitals, Rıza Gerekmemesi ve Yeniden Değerlendirme Koşulu | Kabul edildi | 2 Eylül 2026 |
| [0021](0021-istege-bagli-google-girisi.md) | İsteğe Bağlı Google ile Giriş: Kütüphanesiz ID Token Doğrulaması, Durumsuz Nonce ve Hesap Bağlı Kota | Kabul edildi | 4 Eylül 2026 |
| [0022](0022-uzun-pencereli-kota-hesaba-baglanir.md) | Uzun Pencereli Kota Yalnız Hesap Bağlı Kimliğe Uygulanır (ADR-0018'i genişletir; #107'nin ön koşulu) | Kabul edildi | 4 Eylül 2026 |
| [0023](0023-baglantidan-tarif-ayristirma-yeri.md) | Bağlantıdan Tarif Ayrıştırma BFF'te Yapılır, İstemcide Değil (#150'nin ön koşulu) | Kabul edildi | 7 Eylül 2026 |
| [0024](0024-deterministik-alerjen-kontrolu.md) | Deterministik Alerjen Kontrolü, Eşleşmede Uyarı Enjeksiyonu ve İçe Aktarma Taraması (#233) | Kabul edildi | 21 Kasım 2026 |
| [0025](0025-ai-icerik-bildirimi.md) | AI İçerik Bildirimi: BFF Uç Noktası, Anonim Kayıt ve Kısa Ömürlü Saklama (#235) | Kabul edildi | 22 Kasım 2026 |
| [0026](0026-zorunlu-guncelleme-ve-kill-switch.md) | Zorunlu Güncelleme (Sürüm Alt Sınırı) ve Uç Bazlı Kill Switch (#237) | Kabul edildi | 24 Kasım 2026 |

İlgili süreç belgeleri: [CONTRIBUTING.md](../../CONTRIBUTING.md) ·
[docs/ci-cd.md](../ci-cd.md) · [ROADMAP §18](../../ROADMAP.md)
