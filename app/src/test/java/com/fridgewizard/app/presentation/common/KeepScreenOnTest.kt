package com.fridgewizard.app.presentation.common

import android.view.View
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Ekranı açık tutma bayrağının kapısı (issue #149).
 *
 * Bu, ekran kapılarının (görsel/erişilebilirlik/adaptif) göremediği bir şey:
 * bayrağın kendisi çizilen bir düğüm değil, bir yan etki. Kaçırılması da
 * sessiz — kullanıcı yalnız pilinden anlar.
 *
 * Denetlenen üç şey issue #149'un kabul ölçütünün birebir karşılığı:
 * bayrak ekran öndeyken **açık**, uygulama arka plana alındığında ve ekrandan
 * çıkıldığında **kapalı**.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class KeepScreenOnTest {

    /**
     * Yaşam döngüsünü testin sürebilmesi için kendi sahibimiz veriliyor:
     * `runComposeUiTest`'in sahibi zaten STARTED doğar ve arka plana
     * alınamaz — oysa denetlenmesi gereken tam olarak o geçiş.
     */
    private class DrivableLifecycleOwner : LifecycleOwner {
        val registry = LifecycleRegistry(this)
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `ekran ondeyken bayrak acik, arka planda kapali`() = runComposeUiTest {
        val owner = DrivableLifecycleOwner()
        var view: View? = null

        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                view = LocalView.current
                KeepScreenOn()
            }
        }

        runOnIdle { owner.registry.currentState = Lifecycle.State.STARTED }
        waitForIdle()
        assertTrue("Pişirme modu öndeyken ekran açık tutulmalı", view!!.keepScreenOn)

        runOnIdle { owner.registry.currentState = Lifecycle.State.CREATED }
        waitForIdle()
        assertFalse("Arka plana alınınca bayrak derhal temizlenmeli", view!!.keepScreenOn)
    }

    @Test
    fun `besteden cikinca bayrak temizlenir`() = runComposeUiTest {
        val owner = DrivableLifecycleOwner()
        var view: View? = null
        var visible by mutableStateOf(true)

        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                view = LocalView.current
                if (visible) KeepScreenOn()
            }
        }

        runOnIdle { owner.registry.currentState = Lifecycle.State.STARTED }
        waitForIdle()
        assertTrue(view!!.keepScreenOn)

        // Ekrandan çıkış: bileşen besteden düşer.
        visible = false
        waitForIdle()
        assertFalse("Ekrandan çıkıldığında bayrak temizlenmeli", view!!.keepScreenOn)
    }

    @Test
    fun `kapali verilirse bayrak hic kurulmaz`() = runComposeUiTest {
        val owner = DrivableLifecycleOwner()
        var view: View? = null

        setContent {
            CompositionLocalProvider(LocalLifecycleOwner provides owner) {
                view = LocalView.current
                KeepScreenOn(enabled = false)
            }
        }

        runOnIdle { owner.registry.currentState = Lifecycle.State.STARTED }
        waitForIdle()

        assertFalse(view!!.keepScreenOn)
    }
}
