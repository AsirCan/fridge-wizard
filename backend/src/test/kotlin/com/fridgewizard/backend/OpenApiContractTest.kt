package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.shared.contract.ValidationCode
import org.junit.Assert.assertFalse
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
            "/api/v1/reports",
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
    }

    /**
     * `SERVICE_CAPACITY_EXHAUSTED` yalnız LLM uç noktalarından
     * (`/api/v1/recipes/generate`, `/api/v1/ingredients/recognize`) döner;
     * paylaşılan `RateLimited` yanıtına sızıp kimlik doğrulama uçlarına
     * bulaşmamalıdır (issue #232).
     */
    @Test
    fun `llm kapasite hatasi yalniz llm uc noktalarinin 429 yanitinda tanimli`() {
        val llmPaths = setOf(
            "/api/v1/recipes/generate",
            "/api/v1/ingredients/recognize",
        )
        val authRateLimitedPaths = setOf(
            "/api/v1/auth/token",
            "/api/v1/auth/nonce",
            "/api/v1/reports",
        )

        val rateLimited = yamlSection("    RateLimited:")
        assertTrue("RateLimited bileşeni RATE_LIMITED kodunu taşımalı", rateLimited.contains(ApiErrorCode.RATE_LIMITED.name))
        assertTrue("RateLimited bileşeni Retry-After taşımalı", rateLimited.contains("Retry-After"))
        assertFalse(
            "SERVICE_CAPACITY_EXHAUSTED paylaşılan RateLimited bileşenine sızmamalı",
            rateLimited.contains(ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name),
        )

        val llmRateLimited = yamlSection("    LlmRateLimited:")
        assertTrue("LlmRateLimited bileşeni RATE_LIMITED kodunu taşımalı", llmRateLimited.contains(ApiErrorCode.RATE_LIMITED.name))
        assertTrue(
            "LlmRateLimited bileşeni SERVICE_CAPACITY_EXHAUSTED kodunu taşımalı",
            llmRateLimited.contains(ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name),
        )
        assertTrue("LlmRateLimited bileşeni Retry-After taşımalı", llmRateLimited.contains("Retry-After"))

        val pathsSection = yamlSection("paths:")
        val allPaths = pathsSection.lines()
            .filter { it.startsWith("  /") && it.trimEnd().endsWith(":") }
            .map { it.trim().removeSuffix(":") }
        assertTrue("LLM uç noktaları paths altında bulunmalı", allPaths.containsAll(llmPaths))
        assertTrue("Auth uç noktaları paths altında bulunmalı", allPaths.containsAll(authRateLimitedPaths))

        for (path in allPaths) {
            val section = yamlSection("  $path:")
            if (path in llmPaths) {
                assertTrue(
                    "$path 429 yanıtı LlmRateLimited referanslamalı",
                    section.contains("\"#/components/responses/LlmRateLimited\""),
                )
                assertFalse(
                    "$path paylaşılan RateLimited yerine LlmRateLimited kullanmalı",
                    section.contains("\"#/components/responses/RateLimited\""),
                )
            } else {
                assertFalse(
                    "$path LLM dışı uç nokta olarak LlmRateLimited kullanmamalı",
                    section.contains("\"#/components/responses/LlmRateLimited\""),
                )
                assertFalse(
                    "$path LLM dışı uç nokta olarak SERVICE_CAPACITY_EXHAUSTED içermemeli",
                    section.contains(ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name),
                )
                if (path in authRateLimitedPaths) {
                    assertTrue(
                        "$path 429 yanıtı RateLimited referanslamalı",
                        section.contains("\"#/components/responses/RateLimited\""),
                    )
                }
            }
        }
    }

    /**
     * Verilen girintili YAML başlığının (`"  /api/v1/auth/token:"` gibi)
     * gövdesini, aynı veya daha az girintili sonraki anahtar satırına kadar
     * döndürür.
     */
    private fun yamlSection(headerLine: String): String {
        val lines = spec.lines()
        val startIndex = lines.indexOfFirst { it == headerLine }
        assertTrue("YAML bölümü bulunamadı: $headerLine", startIndex >= 0)
        val headerIndent = headerLine.takeWhile { it == ' ' }.length
        return lines
            .drop(startIndex + 1)
            .takeWhile { line ->
                line.isBlank() ||
                    line.trimStart().startsWith("#") ||
                    line.takeWhile { it == ' ' }.length > headerIndent
            }
            .joinToString("\n")
    }
}
