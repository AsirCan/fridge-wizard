package com.fridgewizard.backend

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.RecognizeResponse
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.recognition.DeterministicIngredientRecognizer
import com.fridgewizard.backend.recognition.IngredientRecognizer
import com.fridgewizard.backend.recognition.RecognitionRequest
import com.fridgewizard.backend.security.AccountQuota
import com.fridgewizard.backend.security.ClientAuthenticator
import com.fridgewizard.backend.security.ClientIdentity
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * Servis genelindeki günlük model tavanı (denetim bulgusu K6, issue #232).
 *
 * Play Integrity kalıcı bir cihaz kimliği vermediği için kişi başı kota
 * toplam maliyeti sınırlamaz: tek bir gerçek cihaz yeni belirteçlerle yeni
 * kovalar açabilir. Tavan bu yüzden **tek bir global sayaçtır** ve faturanın
 * üst sınırıdır.
 *
 * Testler gerçek model çağırmaz: `DeterministicRecipeGenerator` ve
 * `DeterministicIngredientRecognizer` birer sayaçla sarılır, böylece "istek
 * reddedildi ama model yine de çağrıldı mı?" sorusu doğrudan yanıtlanır — 429
 * görmek tek başına bunu kanıtlamaz.
 */
class LlmBudgetRouteTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val validBody = """{"ingredients":[{"name":"yumurta"}],"servings":2,"language":"tr"}"""
    private val validRecognizeBody = """{"imageBase64":"aGVsbG8=","language":"tr"}"""

    /** Boş malzeme listesi doğrulamada 400 olur; model çağrısına hiç ulaşmaz. */
    private val invalidBody = """{"ingredients":[],"servings":2,"language":"tr"}"""

    /** Çağrı sayısını dışarıya taşıyan üretici; delegasyon gerçek fikstürü korur. */
    private class CountingRecipeGenerator {
        private val delegate = DeterministicRecipeGenerator()

        private val counter = AtomicInteger()

        val calls: Int get() = counter.get()

        val generator = RecipeGenerator { request ->
            counter.incrementAndGet()
            delegate.generate(request)
        }
    }

    /** Tanıma çağrı sayısını dışarıya taşıyan tanıyıcı; delegasyon gerçek fikstürü korur. */
    private class CountingIngredientRecognizer {
        private val delegate = DeterministicIngredientRecognizer()

        private val counter = AtomicInteger()

        val calls: Int get() = counter.get()

        val recognizer: IngredientRecognizer = object : IngredientRecognizer {
            override suspend fun recognize(request: RecognitionRequest): RecognizeResponse {
                counter.incrementAndGet()
                return delegate.recognize(request)
            }
        }
    }

    private fun ApplicationTestBuilder.installBff(
        authenticator: ClientAuthenticator = SharedKeyAuthenticator("test-key"),
        recipeGenerator: RecipeGenerator = DeterministicRecipeGenerator(),
        ingredientRecognizer: IngredientRecognizer = DeterministicIngredientRecognizer(),
        rateLimiter: RateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
        // `bffModule` varsayılan olarak `ipRateLimiter = rateLimiter` atar;
        // ayrı ve cömert bir IP sınırlayıcı verilir ki çağıran hız sınırı ve
        // hesap kotası testleri gerçekte IP sınırına takılmasın.
        ipRateLimiter: RateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
        accountQuota: AccountQuota? = null,
        llmBudget: RateLimiter? = null,
    ) {
        application {
            bffModule(
                authenticator = authenticator,
                rateLimiter = rateLimiter,
                ipRateLimiter = ipRateLimiter,
                accountQuota = accountQuota,
                recipeGenerator = recipeGenerator,
                ingredientRecognizer = ingredientRecognizer,
                llmBudget = llmBudget,
            )
        }
    }

    private suspend fun ApplicationTestBuilder.generate(body: String): HttpResponse =
        client.post("/api/v1/recipes/generate") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun ApplicationTestBuilder.recognize(body: String): HttpResponse =
        client.post("/api/v1/ingredients/recognize") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(body)
        }

    private suspend fun HttpResponse.errorCode(): String =
        json.parseToJsonElement(bodyAsText()).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content

    /**
     * Tavan dolduğunda istek **model çağrısından önce** kesilmeli: aksi halde
     * 429 dönmek faturayı düşürmezdi. Hata kodu `RATE_LIMITED` değil
     * `SERVICE_CAPACITY_EXHAUSTED` olmalı ki istemci otomatik yeniden deneme
     * yapmasın (issue #232). `Retry-After` başlığı geriye uyumluluk için
     * korunur.
     */
    @Test
    fun `gunluk tavan asilinca 429 SERVICE_CAPACITY_EXHAUSTED ve Retry-After doner`() = testApplication {
        val counting = CountingRecipeGenerator()
        installBff(
            recipeGenerator = counting.generator,
            llmBudget = InMemoryRateLimiter(2, Duration.ofDays(1)),
        )

        repeat(2) { index ->
            assertEquals("${index + 1}. istek tavan içinde", HttpStatusCode.OK, generate(validBody).status)
        }

        val limited = generate(validBody)

        assertEquals("Tavan aşılınca 429 beklenir", HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(
            "Küresel tavan aşımı SERVICE_CAPACITY_EXHAUSTED kodu dönmeli",
            ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name,
            limited.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
        assertEquals("Tavan aşılınca model çağrılmamalı", 2, counting.calls)
    }

    /**
     * Tanıma uç noktası da aynı küresel günlük tavanı paylaşır ve tavan
     * dolduğunda `SERVICE_CAPACITY_EXHAUSTED` + `Retry-After` döner (issue #232).
     */
    @Test
    fun `tanima uc noktasinda gunluk tavan asilinca 429 SERVICE_CAPACITY_EXHAUSTED ve Retry-After doner`() = testApplication {
        val counting = CountingIngredientRecognizer()
        installBff(
            ingredientRecognizer = counting.recognizer,
            llmBudget = InMemoryRateLimiter(1, Duration.ofDays(1)),
        )

        assertEquals("1. tanıma isteği tavan içinde", HttpStatusCode.OK, recognize(validRecognizeBody).status)

        val limited = recognize(validRecognizeBody)

        assertEquals("Tavan aşılınca 429 beklenir", HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(
            "Tanıma uç noktasında da küresel tavan SERVICE_CAPACITY_EXHAUSTED dönmeli",
            ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name,
            limited.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
        assertEquals("Tavan aşılınca tanıyıcı çağrılmamalı", 1, counting.calls)
    }

    /**
     * Çağıran bazlı hız sınırı küresel tavandan ayrıdır: küresel tavanda ve IP
     * sınırında yer varken kullanıcı kendi hız sınırına takıldığında kod hâlâ
     * `RATE_LIMITED` kalmalıdır (issue #232).
     */
    @Test
    fun `kullanici hiz siniri asildiginda RATE_LIMITED donmeye devam eder`() = testApplication {
        val counting = CountingRecipeGenerator()
        installBff(
            recipeGenerator = counting.generator,
            rateLimiter = InMemoryRateLimiter(1, Duration.ofMinutes(1)),
            ipRateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
            llmBudget = InMemoryRateLimiter(10, Duration.ofDays(1)),
        )

        assertEquals("1. istek hız sınırı içinde", HttpStatusCode.OK, generate(validBody).status)

        val limited = generate(validBody)

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(
            "Kullanıcı hız sınırı RATE_LIMITED kodunda kalmalı",
            ApiErrorCode.RATE_LIMITED.name,
            limited.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
        assertEquals(1, counting.calls)
    }

    /**
     * Uzun pencereli hesap kotası küresel tavandan ayrıdır: küresel tavanda ve
     * kısa pencereli hız sınırlarında yer varken hesap kotası dolduğunda kod
     * hâlâ `RATE_LIMITED` kalmalıdır (issue #232).
     */
    @Test
    fun `hesap kotasi asildiginda RATE_LIMITED donmeye devam eder`() = testApplication {
        val counting = CountingRecipeGenerator()
        val accountWindow = Duration.ofDays(30)
        installBff(
            // Hesap kotası yalnız `accountId` taşıyan kimliğe işler (ADR-0022).
            authenticator = ClientAuthenticator {
                ClientIdentity(id = "account:test-user", accountId = "test-user")
            },
            recipeGenerator = counting.generator,
            rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
            ipRateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
            accountQuota = AccountQuota(
                limiter = InMemoryRateLimiter(1, accountWindow),
                limit = 1,
                window = accountWindow,
            ),
            llmBudget = InMemoryRateLimiter(10, Duration.ofDays(1)),
        )

        assertEquals("1. istek hesap kotası içinde", HttpStatusCode.OK, generate(validBody).status)

        val limited = generate(validBody)

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertEquals(
            "Hesap kotası aşımı RATE_LIMITED kodunda kalmalı",
            ApiErrorCode.RATE_LIMITED.name,
            limited.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
        assertEquals("Hesap kotası aşılınca model çağrılmamalı", 1, counting.calls)
    }

    /**
     * Tarif üretimi ve malzeme tanıma uç noktaları tek bir küresel sayacı
     * paylaşır: iki uç noktanın toplam çağrısı tavanı doldurduğunda her iki uç
     * nokta da `SERVICE_CAPACITY_EXHAUSTED` döner ve model çağrılmaz (issue #232).
     */
    @Test
    fun `tarif uretimi ve tanima ayni kuresel sayaci paylasir`() = testApplication {
        val recipeCounting = CountingRecipeGenerator()
        val recognitionCounting = CountingIngredientRecognizer()
        installBff(
            recipeGenerator = recipeCounting.generator,
            ingredientRecognizer = recognitionCounting.recognizer,
            llmBudget = InMemoryRateLimiter(2, Duration.ofDays(1)),
        )

        assertEquals("1. tarif isteği tavan içinde", HttpStatusCode.OK, generate(validBody).status)
        assertEquals("2. tanıma isteği kalan tavanı doldurur", HttpStatusCode.OK, recognize(validRecognizeBody).status)

        val limitedGenerate = generate(validBody)
        assertEquals(HttpStatusCode.TooManyRequests, limitedGenerate.status)
        assertEquals(
            "Paylaşılan tavan dolunca tarif üretimi SERVICE_CAPACITY_EXHAUSTED dönmeli",
            ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name,
            limitedGenerate.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limitedGenerate.headers["Retry-After"])

        val limitedRecognize = recognize(validRecognizeBody)
        assertEquals(HttpStatusCode.TooManyRequests, limitedRecognize.status)
        assertEquals(
            "Paylaşılan tavan dolunca tanıma da SERVICE_CAPACITY_EXHAUSTED dönmeli",
            ApiErrorCode.SERVICE_CAPACITY_EXHAUSTED.name,
            limitedRecognize.errorCode(),
        )
        assertNotNull("Retry-After başlığı olmalı", limitedRecognize.headers["Retry-After"])

        assertEquals("Tavan sonrası tarif üreticisi tekrar çağrılmamalı", 1, recipeCounting.calls)
        assertEquals("Tavan sonrası tanıyıcı tekrar çağrılmamalı", 1, recognitionCounting.calls)
    }

    /**
     * Geçersiz istek tavandan **yemez**: doğrulama tavanın önünde koşar.
     * Aksi halde bozuk istek gönderen bir istemci, harcama yapmadan servisin
     * günlük model bütçesini tüketebilirdi — reddedilen isteğin maliyeti sıfır
     * olmalı.
     */
    @Test
    fun `gecersiz istekler gunluk tavandan yemez`() = testApplication {
        val counting = CountingRecipeGenerator()
        installBff(
            recipeGenerator = counting.generator,
            llmBudget = InMemoryRateLimiter(2, Duration.ofDays(1)),
        )

        repeat(3) { index ->
            assertEquals(
                "${index + 1}. geçersiz istek 400 dönmeli",
                HttpStatusCode.BadRequest,
                generate(invalidBody).status,
            )
        }

        repeat(2) { index ->
            assertEquals(
                "geçersiz isteklerden sonra ${index + 1}. geçerli istek 200 olmalı",
                HttpStatusCode.OK,
                generate(validBody).status,
            )
        }
        assertEquals("Yalnız iki geçerli istek model çağırmalı", 2, counting.calls)
    }

    /**
     * Tavan yapılandırılmamışsa (`LLM_DAILY_REQUEST_LIMIT` yok) davranış
     * bugünküyle aynı kalır. Bu test, K6 mekanizmasının varsayılan olarak
     * mevcut kurulumları kilitlemediğini sabitler.
     */
    @Test
    fun `tavan yokken istekler sinirsiz gecer`() = testApplication {
        val counting = CountingRecipeGenerator()
        // `llmBudget` parametresi bilinçli olarak verilmiyor: varsayılan `null`.
        installBff(recipeGenerator = counting.generator)

        repeat(5) { index ->
            assertEquals(
                "${index + 1}. istek tavan yokken geçmeli",
                HttpStatusCode.OK,
                generate(validBody).status,
            )
        }
        assertEquals("Model her istekte çağrılmalı", 5, counting.calls)
    }
}
