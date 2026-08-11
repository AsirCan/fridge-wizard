package com.fridgewizard.app

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Geri davranışının manifest tarafındaki guard'ı (issue #16, ADR-0014).
 *
 * `enableOnBackInvokedCallback` tek satırlık bir onaydır ve kaybolduğunda
 * hiçbir test kırılmaz: uygulama çalışmaya devam eder, yalnız Android 13+
 * cihazlarda geri hareketinin önizleme animasyonu sessizce kaybolur. Bu tür
 * "sessizce geri alınabilen" kararlar metin düzeyinde sabitlenir.
 */
class NavigationManifestTest {

    private val manifest: String by lazy {
        val file = File("src/main/AndroidManifest.xml")
        assertTrue("manifest bulunamadı: ${file.absolutePath}", file.exists())
        file.readText()
    }

    @Test
    fun `predictive back opt-in manifestte acik`() {
        assertTrue(
            "Uygulama predictive back'e katılmalı (ADR-0014 Karar 5).",
            manifest.contains("""android:enableOnBackInvokedCallback="true""""),
        )
    }

    /**
     * Opt-in'in ön koşulu: geri davranışının tamamı `OnBackPressedDispatcher`
     * üzerinden akmalı. `onBackPressed()` ezmesi bayrakla birlikte **hiç
     * çağrılmaz** hâle gelir; ezme geri gelirse davranış sessizce ölür.
     */
    @Test
    fun `onBackPressed ezmesi yok`() {
        val overrides = File("src/main/java")
            .walkTopDown()
            .filter { it.isFile && it.extension == "kt" }
            .filter { it.readText().contains("override fun onBackPressed(") }
            .map { it.name }
            .toList()

        assertTrue(
            "onBackPressed() ezmesi bulundu: $overrides. enableOnBackInvokedCallback " +
                "açıkken bu metot çağrılmaz; geri davranışı OnBackPressedCallback'e taşınmalı.",
            overrides.isEmpty(),
        )
    }

    /** Bir hedefin `<intent-filter>`'ı yok: deep link MVP'de bilinçli olarak dışarıda (ADR-0014 Karar 6). */
    @Test
    fun `launcher disinda intent filter yok`() {
        val filterCount = Regex("<intent-filter").findAll(manifest).count()
        assertTrue(
            "Manifeste yeni bir intent-filter eklenmiş. Deep link kararı ADR-0014 " +
                "Karar 6'da ertelendi; açılacaksa o karar güncellenmeli ve geri yığını " +
                "sentezleme davranışı test edilmeli.",
            filterCount == 1,
        )
        assertFalse(
            "Manifeste <data> (deep link) girdisi eklenmiş; ADR-0014 Karar 6 güncellenmeli.",
            manifest.contains("<data "),
        )
    }
}
