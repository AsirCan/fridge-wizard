package com.fridgewizard.app.ui

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onChildren
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.fridgewizard.app.R
import com.fridgewizard.app.presentation.settings.OssLicensesScreen
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Guardrail testi (issue #19): OSS lisans listesi derleme sırasında
 * AboutLibraries plugin'i tarafından üretilir. İlk kurulumda Android'e özgü
 * plugin marker'ı yerine base plugin uygulandığı için üretim hiç çalışmamış,
 * `res/raw/aboutlibraries.json` oluşmamış ve ekran boş açılıyordu — üstelik
 * unit test, lint ve `assembleRelease` üçü de yeşil kalmıştı. Bu testler o
 * boşluğu kapatır: hem kaynağın gerçekten üretildiğini hem de ekranın onu
 * çizdiğini doğrular.
 */
@RunWith(AndroidJUnit4::class)
class OssLicensesScreenTest {

    @get:Rule
    val composeRule = createComposeRule()

    /**
     * JSON okuma + ayrıştırma IO'da yapıldığı için liste bir kare sonra gelir;
     * o ana kadar iskelet çizilir. Satır sayısına bakan testler bunu beklemezse
     * henüz dolmamış listeyi "boş" sanardı.
     */
    private fun awaitLoadedList() {
        composeRule.waitUntil(timeoutMillis = 10_000) {
            composeRule.onAllNodesWithTag("oss_licenses_list")
                .fetchSemanticsNodes()
                .isNotEmpty()
        }
    }

    /**
     * Plugin çıktısının varlığı: kaynak yoksa `Resources.NotFoundException`
     * atar, boşsa uzunluk kontrolünde düşer. Ekranı çizmeden, doğrudan
     * derleme çıktısına bakar.
     */
    @Test
    fun aboutLibrariesRawResourceIsGeneratedAndNotEmpty() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val json = context.resources.openRawResource(R.raw.aboutlibraries)
            .bufferedReader()
            .use { it.readText() }

        assertTrue("aboutlibraries.json boş üretilmiş", json.length > 1_000)
        assertTrue(
            "aboutlibraries.json 'libraries' anahtarını içermiyor",
            json.contains("\"libraries\""),
        )
        // Uygulamanın fiilen kullandığı bir bağımlılık listede olmalı; aksi
        // halde JSON üretilmiş ama grafiği toplamamış demektir.
        assertTrue(
            "beklenen bağımlılık (okhttp) lisans listesinde yok",
            json.contains("okhttp"),
        )
    }

    /** Ekran açıldığında liste çizilir; hata durumu görünmez. */
    @Test
    fun screenRendersLibraryListInsteadOfUnavailableState() {
        composeRule.setContent { OssLicensesScreen(onNavigateBack = {}) }
        awaitLoadedList()

        composeRule.onNodeWithTag("oss_licenses_list").assertIsDisplayed()
        composeRule.onAllNodesWithTag("oss_licenses_unavailable")
            .fetchSemanticsNodes()
            .let { assertTrue("lisans listesi yüklenememiş", it.isEmpty()) }
    }

    /**
     * Listede gerçek satırlar çizilir — boş liste sessizce geçemez.
     *
     * Belirli bir kütüphane adını aramak yerine satır sayısına bakılır:
     * LazyColumn yalnız görünen pencereyi compose ettiği için ad araması
     * listedeki sıraya ve satır yüksekliğine bağlı kalırdı. Regresyon zaten
     * "liste tamamen boş" biçiminde geliyor; satır sayısı bunu doğrudan
     * yakalar ve bağımlılık grafiği değiştikçe kırılmaz.
     */
    @Test
    fun screenRendersMultipleLibraryRows() {
        composeRule.setContent { OssLicensesScreen(onNavigateBack = {}) }
        awaitLoadedList()

        val rowCount = composeRule.onNodeWithTag("oss_licenses_list")
            .onChildren()
            .fetchSemanticsNodes()
            .size

        assertTrue(
            "lisans listesinde satır çizilmedi (bulunan: $rowCount)",
            rowCount >= 3,
        )
    }

    /** Geri düğmesi geri çağrısını tetikler (Ayarlar'a dönüş). */
    @Test
    fun backButtonInvokesCallback() {
        var navigatedBack = false
        composeRule.setContent { OssLicensesScreen(onNavigateBack = { navigatedBack = true }) }

        composeRule.onNodeWithTag("oss_licenses_back_button").performClick()

        assertTrue("geri düğmesi onNavigateBack'i çağırmadı", navigatedBack)
    }
}
