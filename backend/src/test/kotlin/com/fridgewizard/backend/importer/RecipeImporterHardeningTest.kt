package com.fridgewizard.backend.importer

import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.utils.io.ByteChannel
import io.ktor.utils.io.writeFully
import java.net.InetAddress
import java.nio.charset.Charset
import java.util.concurrent.atomic.AtomicLong
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancel
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * İndirmenin **gerçekten** sınırlı olması (denetim bulgusu K4, 17 Kas 2026).
 *
 * `RecipeImporterTest` gövde sınırını küçük, bellekte hazır bir gövdeyle
 * ölçüyordu ve yeşildi — ama o test sınırın **ayrıştırılan metni** kestiğini
 * gösterir, **indirmeyi** kestiğini değil. Eski kod gövdenin tamamını belleğe
 * alıp sonra ilk 2 MB'ını okuyordu; sonuç aynı görünüyordu.
 *
 * Buradaki testler gövdeyi bir üreticiden **akıtıyor** ve üreticinin kaç bayt
 * yazabildiğini sayıyor. Ölçülen şey sunucunun karşı taraftan ne kadar veri
 * çektiği.
 *
 * `runBlocking` bilinçli (`runTest` değil): üretici ve okuyucu gerçek iş
 * parçacıklarında koşuyor ve aralarındaki sıra sanal saatle değil geri
 * basınçla belirleniyor.
 */
class RecipeImporterHardeningTest {

    private val producers = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @After
    fun tearDown() {
        producers.cancel()
    }

    private val recipeHtml = """
        <html><head><script type="application/ld+json">
        {"@type":"Recipe","name":"Şakşuka",
         "recipeIngredient":["2 adet patlıcan"],
         "recipeInstructions":[{"@type":"HowToStep","text":"Kızartın."}]}
        </script></head><body></body></html>
    """.trimIndent()

    private fun publicGuard() = ImportUrlGuard(resolve = { listOf(InetAddress.getByName("93.184.216.34")) })

    private val htmlHeaders = headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8")

    /**
     * 32 MB'lık gövde, 64 KB'lık parçalarla akıtılıyor; sınır 256 KB.
     *
     * Kanal geri basınç uygular: okuyucu çekmedikçe üretici yazamaz. Eski kod
     * gövdenin tamamını çektiği için üretici 32 MB'ın hepsini yazardı; akışla
     * okuyan kod sınırda durur ve üretici birkaç tampon dolusundan öteye
     * geçemez.
     */
    @Test(timeout = 60_000)
    fun `govde siniri indirmeyi keser, yalniz ayristirilan metni degil`() = runBlocking {
        val total = 32L * 1024 * 1024
        val limit = 256 * 1024
        val produced = AtomicLong()

        val engine = MockEngine {
            val channel = ByteChannel(autoFlush = true)
            producers.launch {
                val chunk = ByteArray(64 * 1024) { ' '.code.toByte() }
                try {
                    while (produced.get() < total) {
                        channel.writeFully(chunk)
                        produced.addAndGet(chunk.size.toLong())
                    }
                } catch (_: Throwable) {
                    // Okuyucu bıraktığında kanal iptal olur; beklenen son.
                } finally {
                    channel.cancel(null)
                }
            }
            respond(channel, HttpStatusCode.OK, htmlHeaders)
        }

        val result = RecipeImporter(HttpClient(engine), publicGuard(), maxBytes = limit)
            .import("https://ornek.test/dev")

        assertEquals(RecipeImporter.Result.NoRecipe, result)
        // Üreticinin yetişmesi için kısa bir pay: eski kodda sayaç 32 MB'a
        // koşardı, yenisinde yerinde sayar.
        delay(500)
        assertTrue(
            "sunucu karşı taraftan ${produced.get()} bayt çekti; sınır $limit bayttı",
            produced.get() < 8L * 1024 * 1024,
        )
    }

    /**
     * `Ş` (`0xC5 0x9E`), okuma tamponunun 16 KB sınırına **tam ortadan**
     * denk getiriliyor: ilk baytı ilk parçanın son baytı, ikincisi ikinci
     * parçanın ilk baytı. Parça başına çözme iki yarımı da `U+FFFD`'ye
     * çevirirdi.
     *
     * Sınır sabit 16 KB çünkü eski kod gövdeyi önce tamamen belleğe alıyordu
     * ve parçalar yalnız `RecipeImporter`'ın okuma tamponunun boyutunda
     * bölünüyordu; küçük bir fikstür o sınıra hiç denk gelmez ve kusuru
     * göremezdi (negatif doğrulamada görüldü). Tampon boyutu değişirse bu test
     * kırmızıya dönmez, yalnız ayırt ediciliğini kaybeder.
     */
    @Test(timeout = 30_000)
    fun `okuma tamponu sinirina dusen turkce harf bozulmaz`() = runBlocking {
        val chunk = 16 * 1024
        val head = "<html><head><!--"
        val tail = """--><script type="application/ld+json">""" +
            """{"@type":"Recipe","name":"Şakşuka","recipeIngredient":["2 adet patlıcan"],""" +
            """"recipeInstructions":[{"@type":"HowToStep","text":"Kızartın."}]}</script></head></html>"""
        val bytesBeforeS = (head + tail.substringBefore('Ş')).toByteArray(Charsets.UTF_8).size
        val html = head + " ".repeat(chunk - 1 - bytesBeforeS) + tail
        val bytes = html.toByteArray(Charsets.UTF_8)
        assertEquals("Ş'nin ilk baytı tampon sınırının hemen önünde olmalı", 0xC5.toByte(), bytes[chunk - 1])
        assertEquals(0x9E.toByte(), bytes[chunk])

        val engine = MockEngine { respond(bytes, HttpStatusCode.OK, htmlHeaders) }

        val result = RecipeImporter(HttpClient(engine), publicGuard()).import("https://ornek.test/sakSuka")

        assertTrue("tarif okunmalıydı: $result", result is RecipeImporter.Result.Imported)
        result as RecipeImporter.Result.Imported
        assertEquals("Şakşuka", result.recipe.title)
        assertEquals(listOf("2 adet patlıcan"), result.recipe.ingredients)
    }

    /** Eski Türkçe siteler `windows-1254` yayımlayabiliyor. */
    @Test
    fun `yanit basligindaki karakter kumesi kullanilir`() = runBlocking {
        val cp1254 = Charset.forName("windows-1254")
        val engine = MockEngine {
            respond(
                recipeHtml.toByteArray(cp1254),
                HttpStatusCode.OK,
                headersOf(HttpHeaders.ContentType, "text/html; charset=windows-1254"),
            )
        }

        val result = RecipeImporter(HttpClient(engine), publicGuard()).import("https://ornek.test/eski")

        result as RecipeImporter.Result.Imported
        assertEquals("Şakşuka", result.recipe.title)
    }

    /**
     * Adım sınırı tek başına yetmez: her biri sınırın altında kalan altı
     * yönlendirme tek isteği bir dakika tutabilirdi. Saat ileri alındığında
     * ikinci adıma **hiç başlanmamalı**.
     */
    @Test
    fun `toplam sure butcesi doldugunda sonraki adima baslanmaz`() = runBlocking {
        var requests = 0
        val engine = MockEngine {
            requests++
            respond(
                content = "",
                status = HttpStatusCode.Found,
                headers = headersOf(HttpHeaders.Location, "https://ornek.test/adim-$requests"),
            )
        }
        // Her okuma saati 15 sn ileri alır: bütçe (20 sn) ikinci adımdan önce dolar.
        var now = 0L
        val clock = { now.also { now += 15_000_000_000L } }

        val result = RecipeImporter(HttpClient(engine), publicGuard(), nanoTime = clock)
            .import("https://ornek.test/baslangic")

        assertEquals(RecipeImporter.Result.Unreachable(RecipeImporter.Result.Reason.SITE_ERROR), result)
        assertEquals("yalnız ilk adım istenmeliydi", 1, requests)
    }

    /**
     * Çağıranın iptali "site hatası"na çevrilmemeli. Eski kod indirmeyi
     * `runCatching` ile sarıyordu; o `CancellationException`'ı da yutar ve
     * iptal edilmiş bir istek sıradan bir sonuçla dönmeye çalışırdı.
     */
    @Test(timeout = 30_000)
    fun `cagiranin iptali yutulmaz`() = runBlocking {
        val requestStarted = CompletableDeferred<Unit>()
        val engine = MockEngine {
            requestStarted.complete(Unit)
            awaitCancellation()
        }
        val importer = RecipeImporter(HttpClient(engine), publicGuard())
        val outcome = CompletableDeferred<Result<RecipeImporter.Result>>()

        val job = launch(Dispatchers.Default) {
            outcome.complete(runCatching { importer.import("https://ornek.test/yavas") })
        }
        requestStarted.await()
        job.cancelAndJoin()

        val failure = outcome.await().exceptionOrNull()
        assertTrue("iptal yukarı taşınmalıydı: ${outcome.await()}", failure is CancellationException)
    }
}
