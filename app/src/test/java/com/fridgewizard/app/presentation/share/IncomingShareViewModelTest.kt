package com.fridgewizard.app.presentation.share

import androidx.lifecycle.SavedStateHandle
import com.fridgewizard.app.testing.afterProcessDeath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Bekleyen gelen paylaşım ViewModel birim testleri (issue #195, ADR-0014 Karar 1, 3 ve 7).
 *
 * Saf JVM'de koşar; `afterProcessDeath()` yardımcısıyla `SavedStateHandle`'a
 * yazılan her değerin Bundle'a sığan ilkel tipler olduğu da denetlenir.
 */
class IncomingShareViewModelTest {

    @Test
    fun `baslangicta bekleyen paylasim null`() {
        val viewModel = IncomingShareViewModel(SavedStateHandle())

        assertNull(viewModel.pendingShare.value)
    }

    @Test
    fun `submit sonrasi StateFlow bekleyen paylasimi yayar`() {
        val viewModel = IncomingShareViewModel(SavedStateHandle())
        val share = IncomingShare(sharedUrl = "https://ornek.com/tarif/1")

        viewModel.submit(share)

        assertEquals(share, viewModel.pendingShare.value)
    }

    @Test
    fun `consume bekleyen paylasimi temizler`() {
        val viewModel = IncomingShareViewModel(SavedStateHandle())
        viewModel.submit(IncomingShare(sharedUrl = "https://ornek.com/tarif/1"))

        viewModel.consume()

        assertNull(viewModel.pendingShare.value)
    }

    @Test
    fun `SavedStateHandle ile yeniden yaratilinca tuketilmemis adresli paylasim korunur`() {
        val handle = SavedStateHandle()
        val first = IncomingShareViewModel(handle)
        val share = IncomingShare(sharedUrl = "https://ornek.com/tarif/1")
        first.submit(share)

        val restored = IncomingShareViewModel(handle.afterProcessDeath())

        assertEquals(share, restored.pendingShare.value)
    }

    @Test
    fun `SavedStateHandle ile yeniden yaratilinca tuketilmemis adressiz paylasim korunur`() {
        val handle = SavedStateHandle()
        val first = IncomingShareViewModel(handle)
        val share = IncomingShare(sharedUrl = null)
        first.submit(share)

        val restored = IncomingShareViewModel(handle.afterProcessDeath())

        assertEquals(share, restored.pendingShare.value)
        assertTrue(restored.pendingShare.value!!.sharedWithoutUrl)
    }

    @Test
    fun `tuketilmis paylasim SavedStateHandle ile yeniden yaratilinca geri gelmez`() {
        val handle = SavedStateHandle()
        val first = IncomingShareViewModel(handle)
        first.submit(IncomingShare(sharedUrl = "https://ornek.com/tarif/1"))
        first.consume()

        val recreatedSameHandle = IncomingShareViewModel(handle)
        val restoredAfterDeath = IncomingShareViewModel(handle.afterProcessDeath())

        assertNull(recreatedSameHandle.pendingShare.value)
        assertNull(restoredAfterDeath.pendingShare.value)
    }

    @Test
    fun `ikinci submit tuketilmemis birinciyi ezer ve eski adres sizmaz`() {
        val handle = SavedStateHandle()
        val viewModel = IncomingShareViewModel(handle)
        val firstShare = IncomingShare(sharedUrl = "https://ornek.com/bir")
        val secondShare = IncomingShare(sharedUrl = "https://ornek.com/iki")

        viewModel.submit(firstShare)
        viewModel.submit(secondShare)
        assertEquals(secondShare, viewModel.pendingShare.value)

        // İkinci paylaşım adressiz olduğunda önceki adresin SavedStateHandle'da
        // kalmadığı süreç ölümü taklidiyle doğrulanır.
        val withoutUrl = IncomingShare(sharedUrl = null)
        viewModel.submit(withoutUrl)
        assertEquals(withoutUrl, viewModel.pendingShare.value)

        val restored = IncomingShareViewModel(handle.afterProcessDeath())
        assertEquals(withoutUrl, restored.pendingShare.value)
        assertNull(restored.pendingShare.value?.sharedUrl)
    }

    @Test
    fun `tuketimden sonra ayni adresle yeni paylasim yeniden kabul edilir`() {
        val viewModel = IncomingShareViewModel(SavedStateHandle())
        val share = IncomingShare(sharedUrl = "https://ornek.com/tarif/ayni")

        viewModel.submit(share)
        viewModel.consume()
        assertNull(viewModel.pendingShare.value)

        viewModel.submit(share)
        assertEquals(share, viewModel.pendingShare.value)
    }
}
