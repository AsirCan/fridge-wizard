package com.fridgewizard.app.adaptive

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * Büyük ekran davranışının manifest tarafındaki guard'ı (issue #26, ADR-0015).
 *
 * Bu üç öznitelik uygulamayı **sessizce** telefon kutusuna hapseder: kod
 * derlenir, testler geçer, `AdaptiveLayoutTest` yeşil kalır — çünkü kapı
 * pencereyi kendisi kuruyor. Kullanıcı tarafında sonuç, tablette siyah
 * kenarlarla çalışan ya da hiç döndürülemeyen bir uygulamadır ve Play'in
 * büyük ekran kalite kontrolünden düşer.
 *
 * Bugün üçü de yok; testin işi bunların **geri gelmesini** engellemek.
 * Kısıtlamak bir gün gerekirse karar bilinçli olsun ve ADR-0015'e yazılsın.
 */
class AdaptiveManifestTest {

    private val manifest: String by lazy { File("src/main/AndroidManifest.xml").readText() }

    /** Yönelim kilidi: yatayda tüm düzen kararları devre dışı kalırdı. */
    @Test
    fun `yonelim kilidi yok`() {
        assertFalse(
            "Manifeste android:screenOrientation eklenmiş. Yönelim kilidi büyük ekran " +
                "kalite yönergesini çiğner ve adaptif düzeni anlamsızlaştırır (ADR-0015).",
            manifest.contains("android:screenOrientation"),
        )
    }

    /**
     * `resizeableActivity="false"`: uygulama çoklu pencerede ve katlanabilirin
     * açılıp kapanmasında yeniden boyutlanmaz; sistem uyumluluk modu uygular.
     */
    @Test
    fun `yeniden boyutlanma kapatilmamis`() {
        assertFalse(
            "Manifeste android:resizeableActivity=\"false\" eklenmiş; çoklu pencere ve " +
                "katlanabilir geçişlerinde uyumluluk moduna düşer (ADR-0015).",
            manifest.replace(" ", "").contains("android:resizeableActivity=\"false\""),
        )
    }

    /** En-boy oranı tavanı: uzun ekranlarda mektup kutusu (letterbox) üretir. */
    @Test
    fun `en boy orani tavani yok`() {
        assertFalse(
            "Manifeste maxAspectRatio eklenmiş; uzun ve geniş ekranlarda mektup kutusu " +
                "oluşur (ADR-0015).",
            manifest.contains("maxAspectRatio"),
        )
    }
}
