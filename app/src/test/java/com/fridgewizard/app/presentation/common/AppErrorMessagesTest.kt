package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.R
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.presentation.ingredients.IngredientInputError
import com.fridgewizard.shared.contract.ValidationCode
import com.fridgewizard.shared.measurement.MeasurementUnit
import java.io.File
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
        AppError.ServiceCapacityExhausted,
        AppError.Unauthorized,
        AppError.InvalidResponse,
        AppError.PayloadTooLarge,
        AppError.ContentBlocked,
        AppError.ImageUnreadable,
        AppError.CameraUnavailable,
        AppError.UpdateRequired,
        AppError.FeatureTemporarilyUnavailable,
        AppError.Unknown(),
    )

    @Test
    fun `kuresel servis kapasitesi hatasi hiz sinirindan ayri mesaja ve TR EN kaynaklara sahiptir`() {
        val capacityRes = AppError.ServiceCapacityExhausted.toMessageRes()
        val rateLimitedRes = AppError.RateLimited(retryAfterSeconds = 30).toMessageRes()

        assertEquals(R.string.error_service_capacity_exhausted, capacityRes)
        assertNotEquals("küresel kapasite mesajı hız sınırı mesajından ayrışmalı", rateLimitedRes, capacityRes)

        val enStrings = File("src/main/res/values/strings.xml").readText()
        val trStrings = File("src/main/res/values-tr/strings.xml").readText()
        val entryPattern = Regex("""<string\s+name="error_service_capacity_exhausted"\s*>([^<]+)</string>""")

        val enMatch = entryPattern.find(enStrings)
        val trMatch = entryPattern.find(trStrings)
        assertTrue("EN strings.xml içinde error_service_capacity_exhausted tanımlı olmalı", enMatch != null)
        assertTrue("TR strings.xml içinde error_service_capacity_exhausted tanımlı olmalı", trMatch != null)
        assertTrue("EN mesaj metni boş olmamalı", enMatch!!.groupValues[1].isNotBlank())
        assertTrue("TR mesaj metni boş olmamalı", trMatch!!.groupValues[1].isNotBlank())
    }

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

    @Test
    fun `413 PayloadTooLarge hatasi kendi mesajina ve TR EN kaynaklara sahiptir`() {
        val res = AppError.PayloadTooLarge.toMessageRes()

        assertEquals(R.string.error_payload_too_large, res)
        assertNotEquals(
            "413 mesajı genel bilinmeyen hata mesajından ayrışmalı",
            R.string.error_unknown,
            res,
        )

        val enStrings = File("src/main/res/values/strings.xml").readText()
        val trStrings = File("src/main/res/values-tr/strings.xml").readText()
        val entryPattern = Regex("""<string\s+name="error_payload_too_large"\s*>([^<]+)</string>""")

        val enMatch = entryPattern.find(enStrings)
        val trMatch = entryPattern.find(trStrings)
        assertTrue("EN strings.xml içinde error_payload_too_large tanımlı olmalı", enMatch != null)
        assertTrue("TR strings.xml içinde error_payload_too_large tanımlı olmalı", trMatch != null)
        assertTrue("EN mesaj metni boş olmamalı", enMatch!!.groupValues[1].isNotBlank())
        assertTrue("TR mesaj metni boş olmamalı", trMatch!!.groupValues[1].isNotBlank())
    }

    @Test
    fun `bildirim akisi hatalari toReportMessageRes ile kendi mesajlarina eslenir`() {
        assertEquals(
            R.string.report_error_rate_limited,
            AppError.RateLimited(retryAfterSeconds = 60).toReportMessageRes(),
        )
        assertEquals(
            R.string.error_invalid_report,
            AppError.Validation(ValidationCode.INVALID_REPORT_REASON).toReportMessageRes(),
        )
        assertEquals(
            R.string.error_invalid_report,
            AppError.Validation(ValidationCode.INVALID_REPORT_PAYLOAD).toReportMessageRes(),
        )
        assertEquals(
            R.string.error_payload_too_large,
            AppError.PayloadTooLarge.toReportMessageRes(),
        )
        assertEquals(
            R.string.error_network,
            AppError.Network.toReportMessageRes(),
        )
        assertEquals(
            R.string.error_feature_temporarily_unavailable,
            AppError.FeatureTemporarilyUnavailable.toReportMessageRes(),
        )
    }

    @Test
    fun `zorunlu guncelleme ve kill switch hatalari kendi mesajlarina ve TR EN kaynaklara sahiptir`() {
        assertEquals(R.string.error_update_required, AppError.UpdateRequired.toMessageRes())
        assertEquals(
            R.string.error_feature_temporarily_unavailable,
            AppError.FeatureTemporarilyUnavailable.toMessageRes(),
        )

        val enStrings = File("src/main/res/values/strings.xml").readText()
        val trStrings = File("src/main/res/values-tr/strings.xml").readText()
        listOf(
            "error_update_required",
            "error_feature_temporarily_unavailable",
            "update_required_title",
            "update_required_description",
            "update_required_offline_note",
            "update_required_update_button",
            "update_required_saved_button",
            "update_required_retry_button",
        ).forEach { key ->
            val pattern = Regex("""<string\s+name="$key"\s*>([^<]+)</string>""")
            val enMatch = pattern.find(enStrings)
            val trMatch = pattern.find(trStrings)
            assertTrue("EN strings.xml içinde $key tanımlı olmalı", enMatch != null)
            assertTrue("TR strings.xml içinde $key tanımlı olmalı", trMatch != null)
            assertTrue("EN $key boş olmamalı", enMatch!!.groupValues[1].isNotBlank())
            assertTrue("TR $key boş olmamalı", trMatch!!.groupValues[1].isNotBlank())
        }
    }
}
