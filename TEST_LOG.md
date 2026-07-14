# Buzdolabı Sihirbazı — Test Günlüğü

> Bu belge; her kod, kütüphane entegrasyonu ve özellik değişikliğiyle birlikte güncellenir.  
> Son güncelleme: 14 Temmuz 2026

## Test Politikası

- İş kuralları ve dönüşümler için unit test yazılır.
- Compose ekranları ve kullanıcı etkileşimleri için UI/instrumented test yazılır.
- Kaynak, izin ve Android framework davranışları cihaz/emülatör üzerinde doğrulanır.
- Her değişiklikte önce en dar ilgili testler, ardından build ve uygun genişlikte regresyon kontrolleri çalıştırılır.
- Çalıştırılamayan testler nedeni ile birlikte açıkça kaydedilir; çalıştırılmamış test başarılı kabul edilmez.
- Coverage sonucu mevcutsa oran ve rapor yolu yazılır; henüz ölçülmüyorsa `Ölçülmedi` olarak belirtilir.

## Ortam ve Sabitlenen Sürümler

| Bileşen | Sürüm |
|---|---:|
| Android Gradle Plugin | 9.3.0 |
| Gradle Wrapper | 9.5.0 |
| JDK runtime / bytecode hedefi | Temurin 17.0.19 / Java 17 |
| Kotlin / Compose Compiler | 2.4.10 |
| Compose BOM | 2026.06.01 |
| Compile / target / minimum SDK | 37 / 37 / 24 |
| Activity Compose | 1.13.0 |
| Lifecycle | 2.11.0 |
| AndroidX Core | 1.19.0 |

## Son Durum

| Kontrol | Durum | Sonuç / Not |
|---|---|---|
| Unit test | Başarılı | `ThemeColorSchemeTest`: 3/3 geçti, 0 failure, 0 error. |
| Instrumented localization test | Derlendi / çalıştırılmadı | 2 test başarıyla test APK'sına derlendi; bağlı cihaz/emülatör yok. |
| Compose UI test | Derlendi / çalıştırılmadı | 1 test güncel Compose Test v2 API'siyle derlendi; bağlı cihaz/emülatör yok. |
| Debug build | Başarılı | `assembleDebug` tamamlandı. |
| Android test APK | Başarılı | `assembleDebugAndroidTest` tamamlandı. |
| Android Lint | Başarılı | `lintDebug`: 0 hata, 0 uyarı (`No issues found`). |
| Coverage | Başarılı | Unit-test raporu: instruction %49, line yaklaşık %58, branch %0. |

## Değişiklik ve Test Kayıtları

### 14 Temmuz 2026 — Faz 1 teknik temel

**Kapsam**

- AGP, Gradle, JDK, Kotlin/Compose Compiler ve AndroidX sürümleri doğrulandı ve sabitlendi.
- Jetpack Compose BOM, Material 3, Activity Compose, Lifecycle ve Compose test kütüphaneleri eklendi.
- İngilizce varsayılan ve Türkçe yerelleştirilmiş uygulama adı kaynakları eklendi.
- TR/EN locale yapılandırması tanımlandı.
- Nötr açık/koyu Material 3 Compose teması ve minimum uygulama kabuğu eklendi.

**Eklenen testler**

- `ThemeColorSchemeTest`: Açık/koyu nötr şemaların parlaklık ve kontrast yönünü doğrular.
- `LocalizationInstrumentedTest`: İngilizce ve Türkçe uygulama adı kaynaklarını doğrular.
- `MainActivityTest`: Etkinliğin geçerli locale'e ait uygulama adını Compose UI'da gösterdiğini doğrular.

**Çalıştırma sonuçları**

1. İlk doğrulama ortamda Java bulunmadığı için başarısız oldu (`JAVA_HOME` tanımsız).
2. Eclipse Temurin JDK 17.0.19 Windows Package Manager ile başarıyla kuruldu.
3. İlk dependency kontrolü, güncel Core/Lifecycle sürümlerinin API 37 istemesi nedeniyle başarısız oldu; `compileSdk` ve `targetSdk` 37'ye yükseltildi, Android SDK Platform 37 kuruldu.
4. İlk lint çalışması, minSdk 24'te kullanılamayan iki XML sistem çubuğu özniteliğini buldu; edge-to-edge akışına uygun biçimde kaldırıldı.
5. `testDebugUnitTest`: Başarılı — 3 test, 0 skipped, 0 failure, 0 error.
6. `assembleDebug`: Başarılı.
7. `assembleDebugAndroidTest`: Başarılı — 3 cihaz testi derlendi.
8. `lintDebug`: Başarılı — 0 hata, 0 uyarı.
9. `createDebugUnitTestCoverageReport`: Başarılı.
10. `connectedDebugAndroidTest`: Çalıştırılmadı — ADB üzerinde bağlı cihaz/emülatör yok.

Nihai doğrulama komutu:

```shell
./gradlew testDebugUnitTest assembleDebug assembleDebugAndroidTest lintDebug createDebugUnitTestCoverageReport
```

Nihai sonuç: `BUILD SUCCESSFUL`.

## Coverage Geçmişi

| Tarih | Kapsam | Line coverage | Branch coverage | Rapor |
|---|---|---:|---:|---|
| 14 Temmuz 2026 | Faz 1 tema/unit testleri | ~%58 | %0 | `app/build/reports/coverage/test/debug/index.html` |

Ek metrik: instruction coverage `%49`. Mevcut toplam oran, henüz cihazda çalıştırılamayan Activity/Compose UI yollarını da paydada içerir.

## Bilinen Test Boşlukları

- Instrumented ve Compose UI testleri çalışan bir emülatör/fiziksel cihaz gerektirir.
- Projede henüz iş kuralı bulunmadığından domain coverage ölçümü uygulanabilir değildir.
- Instrumented testler çalıştırıldığında cihaz coverage verisi ayrıca kaydedilecek ve birleşik raporlama ihtiyacı yeniden değerlendirilecektir.
