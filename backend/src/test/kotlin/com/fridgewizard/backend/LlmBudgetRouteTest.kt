package com.fridgewizard.backend

import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.recipe.RecipeGenerator
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.RateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.http.ContentType
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import java.time.Duration
import java.util.concurrent.atomic.AtomicInteger

/**
 * Servis genelindeki günlük model tavanı (denetim bulgusu K6).
 *
 * Play Integrity kalıcı bir cihaz kimliği vermediği için kişi başı kota
 * toplam maliyeti sınırlamaz: tek bir gerçek cihaz yeni belirteçlerle yeni
 * kovalar açabilir. Tavan bu yüzden **tek bir global sayaçtır** ve faturanın
 * üst sınırıdır.
 *
 * Testler gerçek model çağırmaz: `DeterministicRecipeGenerator` bir sayaçla
 * sarılır, böylece "istek reddedildi ama model yine de çağrıldı mı?" sorusu
 * doğrudan yanıtlanır — 429 görmek tek başına bunu kanıtlamaz.
 */
class LlmBudgetRouteTest {

    private val validBody = """{"ingredients":[{"name":"yumurta"}],"servings":2,"language":"tr"}"""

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

    private fun ApplicationTestBuilder.installBff(
        recipeGenerator: RecipeGenerator,
        llmBudget: RateLimiter? = null,
    ) {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(100, Duration.ofMinutes(1)),
                recipeGenerator = recipeGenerator,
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

    /**
     * Tavan dolduğunda istek **model çağrısından önce** kesilmeli: aksi halde
     * 429 dönmek faturayı düşürmezdi. `Retry-After` başlığı istemcinin ne
     * zaman yeniden deneyeceğini bilmesi için zorunlu (kontrat).
     */
    @Test
    fun `gunluk tavan asilinca 429 ve Retry-After doner`() = testApplication {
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
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
        assertEquals("Tavan aşılınca model çağrılmamalı", 2, counting.calls)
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
