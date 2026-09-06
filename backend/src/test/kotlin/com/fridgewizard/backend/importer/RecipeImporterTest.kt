package com.fridgewizard.backend.importer

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import java.net.InetAddress
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * İndirme + ayrıştırma zincirinin kapısı (issue #150, ADR-0023).
 *
 * `JsonLdRecipeParserTest` ayrıştırmanın kendisini, `ImportUrlGuardTest`
 * korumaları ölçüyor. Burada denetlenen şey **sıra ve sınırlar**: guard
 * indirmeden önce mi çalışıyor, gövde sınırı gerçekten kesiyor mu, HTML
 * olmayan yanıt boşuna okunuyor mu.
 */
class RecipeImporterTest {

    private val recipeHtml = """
        <html><head><script type="application/ld+json">
        {"@type":"Recipe","name":"Mercimek çorbası",
         "recipeIngredient":["1 su bardağı mercimek"],
         "recipeInstructions":[{"@type":"HowToStep","text":"Kaynatın."}]}
        </script></head><body></body></html>
    """.trimIndent()

    /** Guard'ın gerçek DNS'e gitmemesi için: her ad genel bir adrese çözülür. */
    private fun publicGuard() = ImportUrlGuard(resolve = { listOf(InetAddress.getByName("93.184.216.34")) })

    private fun importer(
        body: String = recipeHtml,
        contentType: String = "text/html; charset=utf-8",
        status: HttpStatusCode = HttpStatusCode.OK,
        guard: ImportUrlGuard = publicGuard(),
        maxBytes: Int = RecipeImporter.MAX_PAGE_BYTES,
        onRequest: (() -> Unit)? = null,
    ): RecipeImporter {
        val engine = MockEngine {
            onRequest?.invoke()
            respond(body, status, headersOf(HttpHeaders.ContentType, contentType))
        }
        return RecipeImporter(HttpClient(engine), guard, maxBytes)
    }

    @Test
    fun `gecerli sayfadan tarif okunur`() = runTest {
        val result = importer().import("https://ornek.test/tarif")

        assertTrue(result is RecipeImporter.Result.Imported)
        result as RecipeImporter.Result.Imported
        assertEquals("Mercimek çorbası", result.recipe.title)
        assertEquals("https://ornek.test/tarif", result.sourceUrl)
    }

    /**
     * Sıra bozulursa korumanın tamamı anlamsızlaşır: guard indirmeden **sonra**
     * çalışsaydı istek çoktan gitmiş olurdu. Ölçülen şey isteğin hiç
     * yapılmadığı.
     */
    @Test
    fun `reddedilen adres icin istek hic yapilmaz`() = runTest {
        var requested = false
        val blocking = ImportUrlGuard(resolve = { listOf(InetAddress.getByName("127.0.0.1")) })

        val result = importer(guard = blocking, onRequest = { requested = true })
            .import("https://ic-servis.test/")

        assertEquals(RecipeImporter.Result.RejectedUrl, result)
        assertTrue("Guard reddetmesine rağmen istek yapıldı", !requested)
    }

    @Test
    fun `tarif verisi olmayan sayfa NoRecipe doner`() = runTest {
        val result = importer(body = "<html><body>Tarif yok</body></html>")
            .import("https://ornek.test/yazi")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
    }

    /** Adımsız tarif kullanıcıya boş bir kart göstermek olurdu. */
    @Test
    fun `kullanilamaz tarif NoRecipe doner`() = runTest {
        val body = """
            <script type="application/ld+json">
            {"@type":"Recipe","name":"Yalnız ad"}
            </script>
        """.trimIndent()

        assertEquals(RecipeImporter.Result.NoRecipe, importer(body = body).import("https://ornek.test/"))
    }

    @Test
    fun `HTML olmayan icerik okunmaz`() = runTest {
        val result = importer(body = recipeHtml, contentType = "application/pdf")
            .import("https://ornek.test/tarif.pdf")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
    }

    /**
     * Sınır `Content-Length`'e güvenmiyor: başlık yalancı olabilir ya da hiç
     * gelmeyebilir. Burada JSON-LD bloğu sınırın **ötesinde** kalıyor ve
     * okunmadığı için tarif bulunamıyor — yani kesme gerçekten oluyor.
     */
    @Test
    fun `govde siniri asildiginda okuma kesilir`() = runTest {
        val padding = " ".repeat(4096)
        val result = importer(body = padding + recipeHtml, maxBytes = 1024)
            .import("https://ornek.test/buyuk")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
    }

    @Test
    fun `ag hatasi cokme uretmez`() = runTest {
        val engine = MockEngine { throw java.io.IOException("bağlantı koptu") }
        val importer = RecipeImporter(HttpClient(engine), publicGuard())

        assertEquals(RecipeImporter.Result.NoRecipe, importer.import("https://ornek.test/"))
    }

    @Test
    fun `sunucu hatasi cokme uretmez`() = runTest {
        val result = importer(body = "", status = HttpStatusCode.InternalServerError)
            .import("https://ornek.test/")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
    }
}
