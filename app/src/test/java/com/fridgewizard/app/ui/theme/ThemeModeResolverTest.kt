package com.fridgewizard.app.ui.theme

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.model.ThemeMode
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Tema tercihinin koyu/açık kararına çevrilmesi (issue #160).
 *
 * Bu eşleme #157'de `MainActivity` içindeydi ve orada hiçbir JVM kapısında
 * koşmuyordu: üç ekran kapısı da ekranların **durumsuz gövdesini** çiziyor,
 * aktivite kabuğunu hiç kurmuyor. Tercihin işe yaradığı tek yer denetimsizdi.
 *
 * Altı durumun tamamı burada: üç mod × sistem koyu/açık. `night` /`notnight`
 * niteleyicileri `isSystemInDarkTheme()`'in okuduğu yapılandırmayı sürüyor.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class ThemeModeResolverTest {

    private fun resolve(mode: ThemeMode, systemQualifier: String): Boolean {
        var resolved: Boolean? = null
        runComposeUiTest {
            RuntimeEnvironment.setQualifiers("+$systemQualifier")
            setContent { resolved = mode.resolvesToDarkTheme() }
        }
        return requireNotNull(resolved) { "bileşim koşmadı" }
    }

    // ── SYSTEM: sistem ayarını izler ────────────────────────────────────────

    @Test
    fun `sistem modu sistem koyuyken koyu verir`() {
        assertEquals(true, resolve(ThemeMode.SYSTEM, "night"))
    }

    @Test
    fun `sistem modu sistem aciktayken acik verir`() {
        assertEquals(false, resolve(ThemeMode.SYSTEM, "notnight"))
    }

    // ── LIGHT / DARK: sistem ayarını ezer ───────────────────────────────────

    /**
     * Özelliğin **tüm amacı** bu: telefonu koyu temada tutan kullanıcı bu
     * uygulamayı açık görebilmeli. Bu test düşerse tercih hiçbir işe yaramıyor
     * demektir.
     */
    @Test
    fun `acik tema sistem koyu olsa bile acik kalir`() {
        assertEquals(false, resolve(ThemeMode.LIGHT, "night"))
    }

    @Test
    fun `acik tema sistem acikken de acik kalir`() {
        assertEquals(false, resolve(ThemeMode.LIGHT, "notnight"))
    }

    @Test
    fun `koyu tema sistem acik olsa bile koyu kalir`() {
        assertEquals(true, resolve(ThemeMode.DARK, "notnight"))
    }

    @Test
    fun `koyu tema sistem koyuyken de koyu kalir`() {
        assertEquals(true, resolve(ThemeMode.DARK, "night"))
    }

    /**
     * Kapının kendi kör noktası: `night`/`notnight` niteleyicisi gerçekten
     * işliyor mu? İşlemeseydi `SYSTEM` iki testte de aynı değeri döndürür ve
     * ikisinden biri sessizce anlamsızlaşırdı.
     */
    @Test
    fun `niteleyici gercekten sistem ayarini degistiriyor`() {
        assertEquals(
            "night ile notnight aynı sonucu veriyorsa niteleyici işlemiyor",
            true,
            resolve(ThemeMode.SYSTEM, "night") != resolve(ThemeMode.SYSTEM, "notnight"),
        )
    }
}
