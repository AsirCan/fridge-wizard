package com.fridgewizard.backend.importer

import com.fridgewizard.backend.bffModule
import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.InMemoryRateLimiter
import com.fridgewizard.backend.security.SharedKeyAuthenticator
import com.fridgewizard.shared.contract.ValidationCode
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.contentType
import io.ktor.http.headersOf
import io.ktor.server.testing.ApplicationTestBuilder
import io.ktor.server.testing.testApplication
import java.net.InetAddress
import java.time.Duration
import java.time.Instant
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * İçe aktarma uç noktasının kontrat kapısı (issue #150, ADR-0023).
 *
 * `RecipeImporterTest` zinciri, bu test **uç noktayı** ölçüyor: kota
 * uygulanıyor mu, hangi durum ve doğrulama kodu dönüyor, uç nokta
 * yapılandırılmamışken hiç var mı.
 */
class RecipeImportRouteTest {

    private val json = Json { ignoreUnknownKeys = true }
    private val now = Instant.parse("2026-09-07T00:00:00Z")

    private val recipeHtml = """
        <script type="application/ld+json">
        {"@type":"Recipe","name":"Mercimek çorbası",
         "recipeIngredient":["1 su bardağı mercimek"],
         "recipeInstructions":[{"@type":"HowToStep","text":"Kaynatın."}]}
        </script>
    """.trimIndent()

    private fun importer(
        body: String = recipeHtml,
        resolvesTo: String = "93.184.216.34",
    ): RecipeImporter {
        val engine = MockEngine {
            respond(body, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
        }
        return RecipeImporter(
            HttpClient(engine),
            ImportUrlGuard(resolve = { listOf(InetAddress.getByName(resolvesTo)) }),
        )
    }

    private fun ApplicationTestBuilder.install(
        recipeImporter: RecipeImporter? = importer(),
        maxRequests: Int = 100,
    ) {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(maxRequests, Duration.ofMinutes(1)) { now },
                recipeGenerator = DeterministicRecipeGenerator(),
                recipeImporter = recipeImporter,
            )
        }
    }

    private suspend fun ApplicationTestBuilder.importRequest(url: String?): HttpResponse =
        client.post("/api/v1/recipes/import") {
            header("X-API-Key", "test-key")
            contentType(ContentType.Application.Json)
            setBody(if (url == null) "{}" else """{"url":"$url"}""")
        }

    private suspend fun HttpResponse.errorCode(): String =
        json.parseToJsonElement(bodyAsText()).jsonObject["error"]!!.jsonObject["code"]!!.jsonPrimitive.content

    @Test
    fun `gecerli adres tarifi ve kaynak baglantisini doner`() = testApplication {
        install()

        val response = importRequest("https://ornek.test/tarif")

        assertEquals(HttpStatusCode.OK, response.status)
        val body = json.parseToJsonElement(response.bodyAsText()).jsonObject
        assertEquals("Mercimek çorbası", body["title"]!!.jsonPrimitive.content)
        assertEquals("https://ornek.test/tarif", body["sourceUrl"]!!.jsonPrimitive.content)
        assertEquals(1, body["steps"]!!.jsonArray.size)
    }

    @Test
    fun `url alani zorunlu`() = testApplication {
        install()

        val response = importRequest(null)

        assertEquals(HttpStatusCode.BadRequest, response.status)
        assertEquals(ValidationCode.INVALID_IMPORT_URL.name, response.errorCode())
    }

    /**
     * Reddin nedeni tek kodla dönüyor: biçimsiz adres ile iç ağa işaret eden
     * adres **aynı** cevabı alıyor. Ayırmak, saldırgana tarayıcı geri
     * bildirimi vermek olurdu (ADR-0023 Karar 2).
     */
    @Test
    fun `bicimsiz ve ic ag adresleri ayni kodu doner`() = testApplication {
        install(importer(resolvesTo = "127.0.0.1"))

        val internal = importRequest("https://ic-servis.test/")
        assertEquals(HttpStatusCode.BadRequest, internal.status)
        assertEquals(ValidationCode.INVALID_IMPORT_URL.name, internal.errorCode())

        val malformed = importRequest("tarif sayfasi")
        assertEquals(HttpStatusCode.BadRequest, malformed.status)
        assertEquals(ValidationCode.INVALID_IMPORT_URL.name, malformed.errorCode())
    }

    @Test
    fun `tarif verisi olmayan sayfa 422 doner`() = testApplication {
        install(importer(body = "<html><body>Tarif yok</body></html>"))

        val response = importRequest("https://ornek.test/yazi")

        assertEquals(HttpStatusCode.UnprocessableEntity, response.status)
        assertEquals(ValidationCode.NO_RECIPE_FOUND.name, response.errorCode())
    }

    /**
     * Bu uç nokta dışarıya istek yapan **tek** uç nokta; kotasız bırakılsaydı
     * sunucu, isteyenin isteğini taşıyan bir vekile dönerdi.
     */
    @Test
    fun `kota uc noktaya uygulaniyor`() = testApplication {
        install(maxRequests = 1)

        assertEquals(HttpStatusCode.OK, importRequest("https://ornek.test/tarif").status)
        assertEquals(HttpStatusCode.TooManyRequests, importRequest("https://ornek.test/tarif").status)
    }

    /**
     * Yapılandırılmamış dağıtımda sayfa indirme yeteneği açık durmamalı;
     * varsayılanın `null` olması bunun için.
     */
    @Test
    fun `importer yokken uc nokta yayimlanmaz`() = testApplication {
        install(recipeImporter = null)

        val response = importRequest("https://ornek.test/tarif")

        assertTrue(
            "Beklenen 404/405, gelen: ${response.status}",
            response.status == HttpStatusCode.NotFound || response.status == HttpStatusCode.MethodNotAllowed,
        )
    }
}
