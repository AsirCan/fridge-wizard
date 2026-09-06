package com.fridgewizard.app.screenshot

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.LocalReduceMotion
import com.github.takahirom.roborazzi.captureRoboImage
import java.util.Locale
import org.robolectric.RuntimeEnvironment

/**
 * Görsel regresyon matrisi (issue #14, ADR-0012).
 *
 * Tasarım dili üç eksende bozulabiliyor ve üçü de elle bakılamayacak kadar
 * çok kombinasyon üretiyor:
 *
 * | Eksen | Neyi yakalar |
 * |---|---|
 * | Dil (TR/EN) | Türkçe dizeler daha uzun; taşma ve kırpılma önce burada çıkar |
 * | Tema (açık/koyu) | Kontrast ve renk rolü hataları |
 * | Yazı ölçeği (%100/%200) | Erişilebilirlik ayarında bozulan yerleşimler |
 *
 * Altın görüntüler `app/src/test/screenshots/` altında sürüm kontrolünde
 * tutulur; kayıt ve doğrulama komutları CONTRIBUTING.md'de.
 */
internal object ScreenshotMatrix {
    /** Sürüm kontrolündeki altın görüntülerin kökü (modül dizinine göre). */
    const val GOLDEN_DIR = "src/test/screenshots"

    /**
     * Çizim yüzeyi: gerçek bir telefon (Pixel 5 sınıfı, 411×891dp, xhdpi).
     *
     * Bu görüntüler iki işe birden yarıyor ve ikisi farklı şeyler istiyor:
     * regresyon kapısı **her şeyi** görmek ister, proje sahibi ise Faz 5b
     * çıkış kapısında tasarımı bunlara bakarak onaylar ve **telefonda ne
     * göreceğini** görmek ister.
     *
     * Önce birincisi için 1400dp'lik uzun bir tuval seçilmişti; sonuç, kimsenin
     * telefonla ilişkilendiremediği, altı boş, uzatılmış görüntülerdi. Onay
     * için bakılamayan bir görüntü kümesi, kapı ne kadar kapsamlı olursa olsun
     * işe yaramıyor — bu yüzden gerçekçi orana dönüldü.
     *
     * Bedeli açık: katlamanın altında kalan içerik (uzun tarif ekranının alt
     * yarısı gibi) bu görüntülerin dışında kalıyor.
     *
     * O boşluk artık kapatıldı ama **bu oranı bozmadan** (issue #161): uzun
     * kaydırmalı ekranlar için [captureFullHeightScreenshot] ile ayrıca tam
     * yükseklikte bir altın üretiliyor. İki artefakt, iki iş — telefon
     * oranındakiler tasarım onayı için, tam yükseklikteki yalnız regresyon
     * kapısı için. Tek bir görüntüyle ikisini birden yapma denemesi tam da
     * yukarıda anlatılan sonucu vermişti.
     *
     * xhdpi: mdpi'de metin telefondakine göre kaba görünüyordu. Dört kat piksel
     * depoya yansıyor ama görüntülerin bakılabilir olması buna değer.
     */
    const val DEVICE_QUALIFIERS = "w411dp-h891dp-xhdpi"

    /**
     * Tam yükseklik yakalamasının tuvali: aynı genişlik, kaydırmalı içeriğin
     * tamamının sığmasına yetecek yükseklik (issue #161).
     *
     * Genişlik **bilerek** telefonunkiyle aynı: değişseydi yerleşim de değişir
     * ve görüntü, kullanıcının gördüğü ekranın alt yarısı olmaktan çıkardı.
     * Yoğunluk mdpi: bu görüntü onay için değil kapı için, dört kat piksel
     * depoya bedava girmiyor.
     */
    const val FULL_HEIGHT_QUALIFIERS = "w411dp-h2400dp-mdpi"

    /**
     * Erişilebilirlik ayarlarındaki en büyük kademe. %200, Android'in
     * sunduğu en uç değer — arada bir yerde bozulan yerleşim burada da bozulur.
     */
    const val LARGE_FONT_SCALE = 2f

    val ALL: List<ScreenshotVariant> = ScreenshotLanguage.entries.flatMap { language ->
        listOf(false, true).flatMap { darkTheme ->
            listOf(1f, LARGE_FONT_SCALE).map { fontScale ->
                ScreenshotVariant(language, darkTheme, fontScale)
            }
        }
    }
}

/** Kaynak niteleyicisi ile dosya adı eki birlikte tutulur. */
internal enum class ScreenshotLanguage(
    val qualifier: String,
    val tag: String,
    val locale: Locale,
) {
    TURKISH("tr-rTR", "tr", Locale.forLanguageTag("tr-TR")),
    ENGLISH("en-rUS", "en", Locale.US),
}

internal data class ScreenshotVariant(
    val language: ScreenshotLanguage,
    val darkTheme: Boolean,
    val fontScale: Float,
) {
    /** Altın dosya adının eki: `..._tr_dark_xl.png`. */
    val suffix: String = buildString {
        append(language.tag)
        append(if (darkTheme) "_dark" else "_light")
        append(if (fontScale > 1f) "_xl" else "_normal")
    }
}

/**
 * [content]'i matrisin her kombinasyonunda çizip altın görüntüyle karşılaştırır
 * (ya da `record` modunda yazar).
 *
 * **Animasyonlar bilinçli olarak kapatılır** (`LocalReduceMotion = true`).
 * Hareket katmanı (issue #25) girişte soluklaşan boş durumlar ve liste
 * kalemleri getirdi; kare rastgele bir anda yakalansaydı altın görüntüler
 * titrek olurdu. Azaltılmış hareket her animasyonu 0 ms'ye indirdiği için
 * yakalanan kare **oturmuş son hâldir** — hem deterministik, hem de
 * erişilebilirlik varyantının kendisi doğrulanmış olur.
 */
internal fun captureScreenshotMatrix(
    name: String,
    content: @Composable () -> Unit,
) {
    // Test JVM'inin varsayılan yereli `en-US`'e sabitli (ADR-0012 Karar 7).
    // Kaynak niteleyicisi dizeleri Türkçeye çevirse de `DateUtils` gibi
    // platform biçimlendiricileri **varsayılan yereli** okur; sabitleme
    // olmasaydı Türkçe altınlarda tarihler İngilizce çıkardı ve kapı orada
    // zayıf kalırdı. Varsayılan burada varyantla eşitlenir, sonunda geri alınır.
    //
    // Conscrypt açısından güvenli: o, Robolectric başlarken bir kez yükleniyor,
    // buradaki değişiklik ondan sonra gerçekleşiyor.
    val originalLocale = Locale.getDefault()
    try {
        ScreenshotMatrix.ALL.forEach { variant ->
            Locale.setDefault(variant.language.locale)

            // Ekran boyutu ve dil birlikte verilir: `+` öneki yalnız belirtilen
            // eksenleri değiştirir, geri kalan yapılandırma korunur.
            //
            // Sıra Android'in niteleyici sırasıdır ve zorunludur: dil, ölçüler,
            // yoğunluk. Karıştırılırsa Robolectric ayrıştıramaz.
            RuntimeEnvironment.setQualifiers(
                "+${variant.language.qualifier}-${ScreenshotMatrix.DEVICE_QUALIFIERS}",
            )

            captureRoboImage("${ScreenshotMatrix.GOLDEN_DIR}/${name}_${variant.suffix}.png") {
                val density = LocalDensity.current
                CompositionLocalProvider(
                    LocalDensity provides Density(density.density, variant.fontScale),
                ) {
                    FridgeWizardTheme(darkTheme = variant.darkTheme) {
                        // Tema `LocalReduceMotion`'ı sistemden okuyup sağladığı
                        // için geçersiz kılma **içeride** yapılmalı.
                        CompositionLocalProvider(LocalReduceMotion provides true) {
                            content()
                        }
                    }
                }
            }
        }
    } finally {
        Locale.setDefault(originalLocale)
    }
}

/**
 * Kaydırmalı uzun ekranın **tamamını** tek karede yakalar (issue #161).
 *
 * Neden ayrı bir fonksiyon ve ayrı bir dosya adı: telefon oranındaki altınlar
 * proje sahibinin tasarımı onaylarken baktığı artefakt ve o oranın korunması
 * bilinçli bir karar (bkz. [ScreenshotMatrix.DEVICE_QUALIFIERS]). Bu yakalama
 * ise **yalnız kapı için**; onay sırasında ona bakılması beklenmez, adındaki
 * `_full` eki de bunu söyler.
 *
 * **Tek varyant**, çünkü katlama altındaki *yerleşim* eksenleri (dil, yazı
 * ölçeği, genişlik) zaten erişilebilirlik ve adaptif kapılarla korunuyor —
 * o kapılar `verticalScroll` içindeki tüm düğümleri besteleyip denetliyor,
 * onlarda katlama altı diye bir kör nokta yok (ölçüldü: TEST_LOG 6 Eylül
 * 2026). Buranın eklediği şey **görsel sürüklenme** ve o dilden bağımsız.
 * Matrisin tamamı burada da koşsaydı depoya sekiz kat ağır ikili dosya
 * girerdi, karşılığında ölçülebilir bir kazanç olmadan.
 */
internal fun captureFullHeightScreenshot(
    name: String,
    content: @Composable () -> Unit,
) {
    val originalLocale = Locale.getDefault()
    try {
        Locale.setDefault(ScreenshotLanguage.TURKISH.locale)
        RuntimeEnvironment.setQualifiers(
            "+${ScreenshotLanguage.TURKISH.qualifier}-${ScreenshotMatrix.FULL_HEIGHT_QUALIFIERS}",
        )

        captureRoboImage("${ScreenshotMatrix.GOLDEN_DIR}/${name}_full.png") {
            FridgeWizardTheme(darkTheme = false) {
                CompositionLocalProvider(LocalReduceMotion provides true) {
                    content()
                }
            }
        }
    } finally {
        Locale.setDefault(originalLocale)
    }
}
