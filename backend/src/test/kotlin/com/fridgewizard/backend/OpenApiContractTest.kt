package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.shared.contract.ValidationCode
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * OpenAPI sözleşmesi ile kod arasındaki senkronizasyon (issue #1, kapsam
 * maddesi 10).
 *
 * Belge elle tutuluyor; bu test onu başıboş bırakmıyor. Kod tarafına yeni bir
 * hata kodu ya da uç nokta eklenip belgeye işlenmezse test kırılır. Aksi halde
 * `openapi.yaml` sessizce eskir ve "sözleşme dokümantasyonu var" iddiası
 * gerçeği yansıtmaz hale gelirdi.
 *
 * Bilinçli olarak YAML ayrıştırıcısı kullanılmıyor: yeni bir test bağımlılığı
 * eklemeden metin içinde varlık kontrolü, bu testin yakalaması gereken hatayı
 * (unutulan kod) zaten yakalıyor.
 */
class OpenApiContractTest {

    private val spec: String by lazy {
        val file = File("../docs/api/openapi.yaml")
        assertTrue("OpenAPI belgesi bulunamadı: ${file.absolutePath}", file.exists())
        file.readText()
    }

    @Test
    fun `tum api hata kodlari belgede gecer`() {
        val missing = ApiErrorCode.entries.map { it.name }.filterNot { spec.contains(it) }

        assertTrue(
            "Bu hata kodları openapi.yaml'da yok: $missing\n" +
                "Kod eklendiyse sözleşme belgesi de güncellenmeli.",
            missing.isEmpty(),
        )
    }

    @Test
    fun `dogrulama kodlari sozlesmede referanslanir`() {
        // Doğrulama kodları `:shared` modülünde tanımlı (ADR-0006 Karar 3);
        // belge tek tek saymak yerine kaynağa işaret eder.
        assertTrue(
            "openapi.yaml doğrulama kodlarının kaynağına (`ValidationCode`) işaret etmeli",
            spec.contains("ValidationCode"),
        )
        assertTrue("ValidationCode enum'ı boş olmamalı", ValidationCode.entries.isNotEmpty())
    }

    @Test
    fun `tum uc noktalar belgede tanimli`() {
        val endpoints = listOf(
            "/health",
            "/api/v1/auth/token",
            "/api/v1/auth/nonce",
            "/api/v1/recipes/generate",
            "/api/v1/ingredients/recognize",
        )

        val missing = endpoints.filterNot { spec.contains("$it:") }

        assertTrue("Bu uç noktalar openapi.yaml'da yok: $missing", missing.isEmpty())
    }

    @Test
    fun `iki kimlik dogrulama semasi da belgede`() {
        assertTrue("SharedKey şeması eksik", spec.contains("SharedKey"))
        assertTrue("AccessToken şeması eksik", spec.contains("AccessToken"))
        assertTrue("X-API-Key başlığı belgede olmalı", spec.contains("X-API-Key"))
    }

    /**
     * Gizlilik beyanları sözleşmenin parçası: görselin saklanmadığı ve
     * `Retry-After` başlığı tel üzerinde vaat ediliyor.
     */
    @Test
    fun `gizlilik ve kota beyanlari belgede`() {
        assertTrue("imageRetention beyanı eksik", spec.contains("not-stored"))
        assertTrue("Retry-After başlığı belgelenmeli", spec.contains("Retry-After"))
        assertTrue(
            "Küresel servis kapasitesi hata kodu belgelenmeli",
            spec.contains(ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name),
        )
    }
}
