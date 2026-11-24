# Sertifika Pin Rotasyon Runbook'u

> Issue #37 · Kararlar ve reddedilen seçenekler: [ADR-0016](adr/0016-sertifika-pinning-ve-ag-guvenlik-yapilandirmasi.md)

Bu belge **acil bir gecede okunmak** için yazıldı: önce ne olduğunu anlamanı,
sonra doğru komutu kopyalamanı sağlar.

## Neyi biliyor olman gerekiyor

| Terim | Anlamı |
|---|---|
| **SPKI pini** | Sertifikanın *açık anahtarının* SHA-256 özeti. Sertifika yenilense de **anahtar aynıysa pin değişmez** — pinlemeyi ayakta tutan şey budur. |
| **Yedek pin** | Sunucuda hiç kullanılmamış, çevrimdışı saklanan bir anahtarın pini. Acil değişimde tek kurtarıcı. |
| **`expiration`** | `network_security_config.xml`'deki tarih. **Geçtikten sonra platform pinlemeyi uygulamaz** — sürüm korunuyor sanılır, korunmaz. |

Uygulamada pinleme iki katmanda çalışır (ADR-0016 Karar 1): üretilen
`network_security_config.xml` ve OkHttp `CertificatePinner`. İkisi de tek
kaynaktan beslenir; ayrı ayrı güncellenecek bir şey yoktur.

## Pin nereden geliyor?

Pinler depoda **durmaz**. Build şu sırayla okur:

1. `local.properties` → `api.pins.production` / `api.pins.production.expiration`
2. Ortam değişkeni → `API_PINS_PRODUCTION` / `API_PINS_PRODUCTION_EXPIRATION`

Staging için `production` yerine `staging`. Biçim:

```properties
api.pins.production=sha256/AAAA…=,sha256/BBBB…=
api.pins.production.expiration=2027-07-01
```

Build şunları **zorlar** (hiçbiri uyarı değil, hata):

- Adres yapılandırılmışsa pin zorunlu — pinsiz üretim derlemesi üretilemez.
- En az iki pin (biri çevrimdışı yedek), tekrar yok.
- `sha256/` + 43 karakter base64 biçimi.
- Geçerli ve **gelecekte** bir `expiration`; son 60 güne girildiğinde uyarı.

## Pin nasıl üretilir?

### A. Canlı sunucudan (yaprak ya da ara sertifika)

```bash
openssl s_client -servername api.example.com -connect api.example.com:443 -showcerts </dev/null 2>/dev/null \
  | openssl x509 -pubkey -noout \
  | openssl pkey -pubin -outform der \
  | openssl dgst -sha256 -binary \
  | openssl enc -base64
```

Çıktının başına `sha256/` ekle. Bu komut **yaprak** sertifikayı verir; ara CA
için `-showcerts` çıktısından ikinci sertifikayı ayrı bir dosyaya alıp aynı
zinciri (`openssl x509 -in ara.pem -pubkey -noout | …`) uygula.

> [!IMPORTANT]
> Cloud Run yönetilen sertifikasında **yaprağı pinleme** (ADR-0016 Karar 3):
> Google sertifikayı kendiliğinden yeniliyor ve anahtarı koruduğu garanti
> değil. Bugünkü sunum katmanında pinlenecek olan **ara CA'nın** SPKI'sidir.

### B. Çevrimdışı yedek anahtardan (henüz sunucuya konmamış)

```bash
# Yedek anahtarı üret ve GÜVENLİ bir yerde sakla (sunucuya koyma).
openssl genrsa -out yedek-anahtar.pem 4096

# Pinini al:
openssl rsa -in yedek-anahtar.pem -pubout -outform der 2>/dev/null \
  | openssl dgst -sha256 -binary \
  | openssl enc -base64
```

Yedek anahtar sunucuda **bulunmamalı**: sunucuya giren bir saldırgan iki pini
birden geçersizleştirebilirdi. Parola yöneticisi / donanım anahtarı / şifreli
çevrimdışı yedek — üçünden biri.

### Doğrulama

Pin'in gerçekten tuttuğunu göndermeden önce sına:

```bash
./gradlew :app:generateReleaseNetworkSecurityConfig
```

Üretilen dosya: `app/build/generated/res/generateReleaseNetworkSecurityConfig/xml/network_security_config.xml`.

## Planlı rotasyon (sertifika yenileniyor)

Zaman çizelgesi **sertifika değişmeden önce** başlar; sonra başlarsa kurulu
istemciler düşer.

| Ne zaman | Adım |
|---|---|
| T−90 gün | Yeni anahtarın pini yedek olarak pin listesine eklenir (artık **üç** pin: eski, yeni, çevrimdışı yedek). Sürüm yayımlanır. |
| T−60 … T−30 | Kullanıcı tabanının büyük kısmı yeni sürüme geçene kadar beklenir (Play Console → sürüm dağılımı). |
| T | Sunucu sertifikası yeni anahtara geçirilir. Trafik izlenir. |
| T+30 | Eski pin listeden düşürülür, `expiration` ileri alınır, sürüm yayımlanır. |

Her adımda `TEST_LOG.md`'ye tarih ve pin sayısı yazılır.

## Eski pinli sürümleri zorunlu güncellemeye al

Pin listesi değişen her rotasyonda eski pinli istemcileri **kilitlenme olmadan
önce** sahadan çek. Mekanizma ADR-0026'da tanımlı: BFF,
`MIN_SUPPORTED_VERSION_CODE` altındaki sürümlere `426` döner, istemci
"Güncelleme gerekli" ekranını açar.

> [!IMPORTANT]
> Bu yalnız **önleyicidir.** Pin gerçekten kilitlendiğinde eski istemci BFF'e
> TLS el sıkışmasında bile ulaşamaz, yani 426'yı da göremez. Taban, eski pin
> hâlâ geçerliyken yükseltilmelidir.

1. Yeni pin listesini içeren sürümü yayımla ve notunu al: `versionCode`.
2. Sürüm Play'de **%100 yayılıma** ulaşana kadar bekle.
3. Tabanı bu `versionCode`'a çek: önce staging, sonra production
   ([`guvenlik-mudahale-runbook.md` § Eski sürümleri zorunlu güncellemeye al](guvenlik-mudahale-runbook.md#eski-sürümleri-zorunlu-güncellemeye-al)).
4. Ancak bundan sonra sunucuda sertifikayı/ara CA'yı yeni anahtara geçir.
   Eski pinli istemciler bu noktada zaten güncelleme ekranına yönlenmiş olur.

Planlı rotasyonda pin listesi değişmiyorsa (yalnız yaprak sertifika yenilenip
aynı ara CA kullanılıyorsa) bu adım gerekmez.

## Acil durum: pin kilitlenmesi

**Belirti:** Kullanıcılar "Sunucuyla güvenli bağlantı doğrulanamadı" görüyor;
sunucu ayakta ve tarayıcıdan erişilebiliyor.

**İlk teşhis — hangi ihtimal?**

```bash
# Sunucunun ŞU ANDAKİ pini nedir?
openssl s_client -servername api.example.com -connect api.example.com:443 </dev/null 2>/dev/null \
  | openssl x509 -pubkey -noout | openssl pkey -pubin -outform der \
  | openssl dgst -sha256 -binary | openssl enc -base64
```

| Sonuç | Anlamı | Yapılacak |
|---|---|---|
| Pin, yayımlanmış listedeki **yedekle** eşleşiyor | Rotasyon beklenenden erken oldu; istemci hâlâ bağlanabiliyor olmalı | Sorun başka yerde; ağ/DNS'e bak |
| Pin listede **yok** | Gerçek kilitlenme | Aşağıdaki kurtarma |
| Pin listede yok **ve** sertifikayı beklenmedik bir CA vermiş | Olası MITM | Kurtarma **yapma**; önce olayı incele |

**Kurtarma (gerçek kilitlenme):**

1. **Sunucuyu geri al.** En hızlı yol istemciyi güncellemek değil, sunucuyu
   pinlenen anahtara döndürmektir — dakikalar sürer, mağaza güncellemesi
   günler.
2. Geri alınamıyorsa: yeni pini ekleyip hotfix sürümü çıkar
   (`hotfix/vX.Y.Z`, CONTRIBUTING.md), Play'de **aşamalı rollout'u atla** ve
   %100'e çık.
3. Son çare — `expiration`'ı geçmişe çekmek platform pinlemesini kapatır ama
   **OkHttp katmanını kapatmaz** (ADR-0016 Karar 1). Yani bu tek başına
   kurtarmaz; ancak yeni pinle birlikte köprü olarak kullanılabilir.
4. Olay sonrası: `TEST_LOG.md`'ye kayıt, ADR-0016'ya gerekiyorsa güncelleme.

> [!WARNING]
> Kilitlenmeyi "pinlemeyi kaldırarak" çözme refleksine dikkat: pinsiz bir
> hotfix, gerçek bir MITM olayında saldırganın istediği sonucu verir.

## Go-live kontrol listesi (issue #7 / #8 ile)

- [ ] Sunum katmanı kararı: Cloud Run yönetilen sertifika mı, HTTPS yük
      dengeleyici + kendi sertifikamız mı (ADR-0016 Karar 3).
- [ ] Pin üretildi (yaprak değil, karara göre ara CA ya da kendi anahtarımız).
- [ ] Çevrimdışı yedek anahtar üretildi ve sunucuya **konmadı**.
- [ ] `API_PINS_PRODUCTION` ve `API_PINS_PRODUCTION_EXPIRATION` GitHub secret'ı
      olarak tanımlandı ve `release.yml`'deki build adımına eklendi
      (`API_URL_PRODUCTION` ile birlikte).
- [ ] `gradlew.bat assembleRelease` yerelde geçti (R8 + pin doğrulaması).
- [ ] Staging'de gerçek cihazla uçtan uca bir istek yapıldı.
- [ ] `expiration` takvime işlendi; T−90 hatırlatıcısı kuruldu.
