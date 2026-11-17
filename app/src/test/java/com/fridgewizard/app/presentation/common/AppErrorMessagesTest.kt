package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.ingredients.IngredientInputError
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Hata ve birim etiketi eşlemeleri (ROADMAP 8.2.1). Eşlemeler `when` ile
 * tükettiği için eksik dal derlenmez; testin koruduğu şey **kopyala-yapıştır
 * sonucu aynı metne düşen** dallardır: kullanıcı o durumda yanlış hata görür.
 */
class AppErrorMessagesTest {

    private val allErrors: List<AppError> = ValidationCode.entries.map { AppError.Validation(it) } + listOf(
        AppError.Network,
        AppError.InsecureConnection,
        AppError.Timeout,
        AppError.RateLimited(retryAfterSeconds = 30),
        AppError.Unauthorized,
        AppError.InvalidResponse,
        AppError.ContentBlocked,
        AppError.ImageUnreadable,
        AppError.CameraUnavailable,
        AppError.Unknown(),
    )

    @Test
    fun `her hata bir kaynak kimligine eslenir`() {
        allErrors.forEach { error ->
            assertNotEquals("eşlenmemiş hata: $error", 0, error.toMessageRes())
        }
    }

    @Test
    fun `injection guardrail hatasi kendi mesajini alir`() {
        val suspicious = AppError.Validation(ValidationCode.SUSPICIOUS_INGREDIENT_NAME).toMessageRes()

        assertEquals(R.string.error_suspicious_ingredient, suspicious)
        assertNotEquals(
            "şüpheli ad hatası genel doğrulama mesajından ayrışmalı",
            AppError.Validation(ValidationCode.EMPTY_INGREDIENTS).toMessageRes(),
            suspicious,
        )
    }

    @Test
    fun `diger dogrulama kodlari genel dogrulama mesajini paylasir`() {
        val generic = ValidationCode.entries
            // İçe aktarma adresi kendi metnini taşır: genel metin "malzemeleri
            // kontrol edin" diyordu ve bağlantı ekranında yanlış yönlendiriyordu.
            .filterNot { it == ValidationCode.SUSPICIOUS_INGREDIENT_NAME || it == ValidationCode.INVALID_IMPORT_URL }
            .map { AppError.Validation(it).toMessageRes() }
            .distinct()

        assertEquals(listOf(R.string.error_validation), generic)
    }

    @Test
    fun `dogrulama disi hatalar ayri mesajlar kullanir`() {
        val messages = allErrors.filterNot { it is AppError.Validation }.map { it.toMessageRes() }

        assertEquals("hata mesajları birbirinden ayrışmalı", messages.size, messages.distinct().size)
    }

    @Test
    fun `her form girdi hatasi ayri mesaja eslenir`() {
        val messages = IngredientInputError.entries.map { it.toMessageRes() }

        assertTrue("eşlenmemiş girdi hatası var", messages.none { it == 0 })
        assertEquals("girdi hatası mesajları birbirinden ayrışmalı", messages.size, messages.distinct().size)
    }

    @Test
    fun `her olcu birimi ayri etikete eslenir`() {
        val labels = MeasurementUnit.entries.map { it.toLabelRes() }

        assertTrue("eşlenmemiş birim var", labels.none { it == 0 })
        assertEquals("birim etiketleri birbirinden ayrışmalı", labels.size, labels.distinct().size)
    }
}
