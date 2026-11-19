package com.fridgewizard.backend.llm

import com.fridgewizard.backend.recipe.LlmRecipeGenerator
import com.fridgewizard.backend.recognition.LlmIngredientRecognizer
import com.fridgewizard.backend.recognition.RecognitionRequest
import com.fridgewizard.backend.validation.ValidatedIngredient
import com.fridgewizard.backend.validation.ValidatedRecipeRequest
import com.fridgewizard.shared.measurement.MeasurementUnit
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.content.TextContent
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/**
 * Gemini `thinkingConfig.thinkingBudget` ortam değişkeni ayrıştırması ve
 * tel üzerindeki serileştirme sözleşmesi (issue #11).
 */
class LlmThinkingBudgetTest {

    @Test
    fun `degisken tanimli degilse veya bossa null doner`() {
        assertNull(LlmThinkingBudget.fromEnvironment(emptyMap()))
        assertNull(LlmThinkingBudget.fromEnvironment(mapOf(LlmThinkingBudget.ENV to "")))
        assertNull(LlmThinkingBudget.fromEnvironment(mapOf(LlmThinkingBudget.ENV to "   \t\n ")))
    }

    @Test
    fun `gecerli butce degerleri LlmThinkingConfig uretir`() {
        val cases = mapOf(
            "0" to 0,
            "1024" to 1024,
            "-1" to -1,
            " 512 " to 512,
            "32768" to 32768,
        )
        for ((raw, expected) in cases) {
            val config = LlmThinkingBudget.fromEnvironment(mapOf(LlmThinkingBudget.ENV to raw))
            assertEquals("Girdi '$raw' için beklenen bütçe", LlmThinkingConfig(expected), config)
        }
    }

    /**
     * Yanlış yazılmış bir bütçe sessizce yok sayılamaz (fail-closed):
     * aksi halde operatör düşünmeyi kapattığını sanırken model tam bütçeyle
     * çalışmaya devam eder.
     */
    @Test
    fun `gecersiz degerler IllegalArgumentException firlatir`() {
        val invalidInputs = listOf("abc", "1.5", "-2", "32769", "99999999999")
        for (raw in invalidInputs) {
            try {
                LlmThinkingBudget.fromEnvironment(mapOf(LlmThinkingBudget.ENV to raw))
                fail("'$raw' için IllegalArgumentException bekleniyordu")
            } catch (e: IllegalArgumentException) {
                val message = e.message.orEmpty()
                assertTrue(
                    "Hata mesajı değişken adını içermeli ('$raw'): $message",
                    message.contains(LlmThinkingBudget.ENV),
                )
                assertTrue(
                    "Hata mesajı geçerli aralığı içermeli ('$raw'): $message",
                    message.contains("-1") && message.contains("0..32768"),
                )
            }
        }
    }

    @Test
    fun `tarif isteginde thinkingConfig verildiginde govdeye yazilir verilmediginde hic bulunmaz`() = runTest {
        val capturedBodies = mutableListOf<String>()
        val client = mockJsonClient(capturedBodies) {
            """{"candidates":[{"content":{"parts":[{"text":"{\"title\":\"Omlet\",\"description\":\"Pratik\",\"servings\":2,\"prepTimeMinutes\":5,\"cookTimeMinutes\":10,\"usedIngredients\":[{\"id\":\"ing-1\",\"name\":\"yumurta\",\"quantity\":2.0,\"unit\":\"piece\"}],\"steps\":[{\"order\":1,\"text\":\"Çırpın ve pişirin.\"}]}"}]}}]}"""
        }
        val sampleRequest = ValidatedRecipeRequest(
            ingredients = listOf(ValidatedIngredient("yumurta", 2.0, MeasurementUnit.PIECE)),
            language = "tr",
            servings = 2,
            maxTimeMinutes = 20,
            dietTags = emptyList(),
            allergens = emptyList(),
            cuisine = "Türk mutfağı",
        )

        LlmRecipeGenerator(
            apiKey = "test-key",
            client = client,
            thinkingConfig = LlmThinkingConfig(0),
        ).generate(sampleRequest)

        LlmRecipeGenerator(
            apiKey = "test-key",
            client = client,
            thinkingConfig = null,
        ).generate(sampleRequest)

        assertTrue(
            "thinkingConfig verildiğinde gövdede bulunmalı: ${capturedBodies[0]}",
            capturedBodies[0].contains("\"thinkingConfig\":{\"thinkingBudget\":0}"),
        )
        assertFalse(
            "thinkingConfig verilmediğinde anahtar hiç bulunmamalı: ${capturedBodies[1]}",
            capturedBodies[1].contains("thinkingConfig"),
        )
    }

    @Test
    fun `tanima isteginde thinkingConfig verildiginde govdeye yazilir verilmediginde hic bulunmaz`() = runTest {
        val capturedBodies = mutableListOf<String>()
        val client = mockJsonClient(capturedBodies) {
            """{"candidates":[{"content":{"parts":[{"text":"{\"outcome\":\"ok\",\"candidates\":[{\"name\":\"domates\",\"confidence\":0.9}]}"}]}}]}"""
        }
        val request = RecognitionRequest(imageBase64 = "aGVsbG8td29ybGQ=", language = "tr")

        LlmIngredientRecognizer(
            apiKey = "test-key",
            client = client,
            thinkingConfig = LlmThinkingConfig(0),
        ).recognize(request)

        LlmIngredientRecognizer(
            apiKey = "test-key",
            client = client,
            thinkingConfig = null,
        ).recognize(request)

        assertTrue(
            "thinkingConfig verildiğinde gövdede bulunmalı: ${capturedBodies[0]}",
            capturedBodies[0].contains("\"thinkingConfig\":{\"thinkingBudget\":0}"),
        )
        assertFalse(
            "thinkingConfig verilmediğinde anahtar hiç bulunmamalı: ${capturedBodies[1]}",
            capturedBodies[1].contains("thinkingConfig"),
        )
    }

    private fun mockJsonClient(
        capturedBodies: MutableList<String>,
        responseJson: () -> String,
    ): HttpClient {
        val engine = MockEngine { requestData ->
            capturedBodies += (requestData.body as? TextContent)?.text.orEmpty()
            respond(
                content = responseJson(),
                status = HttpStatusCode.OK,
                headers = headersOf(HttpHeaders.ContentType, "application/json"),
            )
        }
        return HttpClient(engine) {
            install(ContentNegotiation) {
                json(LlmJson)
            }
        }
    }
}
