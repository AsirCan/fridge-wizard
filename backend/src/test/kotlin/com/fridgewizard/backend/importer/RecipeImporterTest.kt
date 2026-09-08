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

    // ── Yönlendirme (issue #150) ────────────────────────────────────────────

    /**
     * **Yönlendirme hedefi de guard'dan geçmeli.**
     *
     * Guard yalnız ilk adresi denetleseydi koruma tek bir `302` ile aşılırdı:
     * saldırgan kendi genel sunucusunu (`https://kotu.test/`) verir, sunucu
     * onu `http://169.254.169.254/…` (bulut meta veri servisi) adresine
     * yönlendirir ve BFF oraya kendisi gider. DNS oyunu bile gerekmez —
     * `ImportUrlGuard`'ın belgelediği TOCTOU riskinden çok daha ucuz bir yol.
     *
     * Ölçülen şey iç adrese **hiç istek yapılmadığı**; dönen sonucun ne olduğu
     * ikincil.
     */
    @Test
    fun `yonlendirme ic aga gidiyorsa istek yapilmaz`() = runTest {
        val requested = mutableListOf<String>()
        val guard = ImportUrlGuard(
            resolve = { host ->
                // Yalnız saldırganın kendi adı genel; meta veri adresi değil.
                if (host == "kotu.test") {
                    listOf(InetAddress.getByName("93.184.216.34"))
                } else {
                    listOf(InetAddress.getByName("169.254.169.254"))
                }
            },
        )
        val engine = MockEngine { request ->
            requested += request.url.toString()
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf(HttpHeaders.Location, "https://meta-veri.test/latest/meta-data/"),
            )
        }

        RecipeImporter(HttpClient(engine), guard).import("https://kotu.test/tarif")

        assertTrue(
            "Yönlendirme hedefine istek yapıldı: $requested",
            requested.none { it.contains("meta-veri.test") },
        )
    }

    /** Genel bir adrese yönlendirme izlenmeli: siteler `www`'ye yönlendiriyor. */
    @Test
    fun `genel adrese yonlendirme izlenir`() = runTest {
        var hop = 0
        val engine = MockEngine {
            hop++
            if (hop == 1) {
                respond(
                    content = "",
                    status = HttpStatusCode.MovedPermanently,
                    headers = headersOf(HttpHeaders.Location, "https://www.ornek.test/tarif"),
                )
            } else {
                respond(
                    content = recipeHtml,
                    status = HttpStatusCode.OK,
                    headers = headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"),
                )
            }
        }

        val result = RecipeImporter(HttpClient(engine), publicGuard()).import("https://ornek.test/tarif")

        assertTrue("Yönlendirme izlenmedi", result is RecipeImporter.Result.Imported)
        result as RecipeImporter.Result.Imported
        assertEquals("Mercimek çorbası", result.recipe.title)
        assertEquals(
            "Kaynak adresi **son** adres olmalı: kullanıcı gerçekten okunan sayfayı görmeli",
            "https://www.ornek.test/tarif",
            result.sourceUrl,
        )
    }

    /** Göreli `Location` başlığı yaygın; mutlaklaştırılıp yine denetlenmeli. */
    @Test
    fun `goreli yonlendirme mutlaklastirilir`() = runTest {
        var hop = 0
        val engine = MockEngine {
            hop++
            if (hop == 1) {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "/tarifler/mercimek"))
            } else {
                respond(recipeHtml, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
            }
        }

        val result = RecipeImporter(HttpClient(engine), publicGuard()).import("https://ornek.test/eski")

        assertTrue(result is RecipeImporter.Result.Imported)
        assertEquals("https://ornek.test/tarifler/mercimek", (result as RecipeImporter.Result.Imported).sourceUrl)
    }

    /**
     * Yönlendirme döngüsü sunucuyu süresiz meşgul etmemeli. Sınır sayıya
     * bakıyor, tekrar eden adrese değil: adres her seferinde değişen bir
     * döngü de aynı işi görürdü.
     */
    @Test
    fun `yonlendirme zinciri sinirli`() = runTest {
        var hops = 0
        val engine = MockEngine {
            hops++
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf(HttpHeaders.Location, "https://ornek.test/adim-$hops"),
            )
        }

        val result = RecipeImporter(HttpClient(engine), publicGuard()).import("https://ornek.test/basla")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
        assertTrue(
            "Yönlendirme zinciri sınırlanmadı: $hops istek yapıldı",
            hops <= RecipeImporter.MAX_REDIRECTS + 1,
        )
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
