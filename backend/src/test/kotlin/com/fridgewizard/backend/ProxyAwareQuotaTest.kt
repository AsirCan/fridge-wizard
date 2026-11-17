package com.fridgewizard.backend

import com.fridgewizard.backend.recipe.DeterministicRecipeGenerator
import com.fridgewizard.backend.security.ClientAddressResolver
import com.fridgewizard.backend.security.InMemoryRateLimiter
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
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration

/**
 * Adres kotasının uçtan uca davranışı (denetim bulgusu K3).
 *
 * Birim testler [ClientAddressResolver]'ın kararını kanıtlıyor; burada asıl
 * soru rotanın o kararı **kullandığı**: iki katmanın (adres ve çağıran kotası)
 * birbirine karışmadığı, vekil arkasında iki istemcinin ayrı kovaya düştüğü ve
 * başlığa uydurulan değerlerin kovayı değiştirmediği görülüyor.
 *
 * Başlığa güvenmenin bedeli burada somut: test 3'te `DIRECT` çözücüyle üç
 * farklı `X-Forwarded-For` değeri **tek** kovaya düşüyor. Bu davranış
 * değişirse saldırgan her istekte yeni bir adres yazar ve adres kotası hiçbir
 * şey sınırlamaz.
 */
class ProxyAwareQuotaTest {

    private val minimalEnv = mapOf("FRIDGE_WIZARD_API_KEY" to "anahtar")

    private val sampleRecipeRequest =
        """{"ingredients":[{"name":"yumurta"}],"servings":2,"language":"tr"}"""

    /** Paylaşılan anahtar modunda gerçek üretim yolunu kurar; yalnız sınırlar değişir. */
    private fun ApplicationTestBuilder.installModule(
        identityMaxRequests: Int = 100,
        ipMaxRequests: Int = 100,
        resolver: ClientAddressResolver = ClientAddressResolver.DIRECT,
    ) {
        application {
            bffModule(
                authenticator = SharedKeyAuthenticator("test-key"),
                rateLimiter = InMemoryRateLimiter(identityMaxRequests, Duration.ofMinutes(1)),
                recipeGenerator = DeterministicRecipeGenerator(),
                ipRateLimiter = InMemoryRateLimiter(ipMaxRequests, Duration.ofMinutes(1)),
                clientAddressResolver = resolver,
            )
        }
    }

    private suspend fun ApplicationTestBuilder.generate(
        forwardedFor: String? = null,
    ): HttpResponse = client.post("/api/v1/recipes/generate") {
        header("X-API-Key", "test-key")
        if (forwardedFor != null) header("X-Forwarded-For", forwardedFor)
        contentType(ContentType.Application.Json)
        setBody(sampleRecipeRequest)
    }

    // --- Rota düzeyi -------------------------------------------------------

    /**
     * Vekil arkasındaki iki gerçek istemci tek kovayı paylaşmamalı: kova
     * paylaşılırsa birinin seli diğerini de 429'a düşürür ve kota yanlış kişiyi
     * cezalandırır.
     */
    @Test
    fun `vekil arkasinda iki istemci ayri adres kovasina duser`() = testApplication {
        installModule(identityMaxRequests = 100, ipMaxRequests = 2, resolver = ClientAddressResolver(1))

        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.TooManyRequests, generate("203.0.113.1").status)
        assertEquals("Başka adres kendi kovasında başlamalı", HttpStatusCode.OK, generate("203.0.113.2").status)
    }

    /**
     * İstemci listenin başına istediğini yazabilir; kotayı bundan kaçırmak
     * mümkün olmamalı. Güvenilen değer sondaki — yani bizim vekilin eklediği —
     * değerdir.
     */
    @Test
    fun `uydurulan onek adres kovasindan kacmaz`() = testApplication {
        installModule(identityMaxRequests = 100, ipMaxRequests = 2, resolver = ClientAddressResolver(1))

        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(
            "Uydurulan 9.9.9.9 yeni kova açmamalıydı",
            HttpStatusCode.TooManyRequests,
            generate("9.9.9.9, 203.0.113.1").status,
        )
    }

    /**
     * Vekilsiz dağıtımda başlık yok sayılmalı. Sayılmazsa tek bir istemci her
     * istekte başka bir adres yazarak adres kotasını tamamen atlar.
     */
    @Test
    fun `guvenilen vekil yoksa baslik yok sayilir`() = testApplication {
        installModule(identityMaxRequests = 100, ipMaxRequests = 2, resolver = ClientAddressResolver.DIRECT)

        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.OK, generate("203.0.113.2").status)
        assertEquals(
            "Üç başlıkta üç adres olsa da hepsi test motorunun eşini paylaşır",
            HttpStatusCode.TooManyRequests,
            generate("203.0.113.3").status,
        )
    }

    /**
     * İki katman bilinçli olarak bağımsız: adres kotası geniş (NAT arkasındaki
     * yüzlerce kullanıcı tek adresi paylaşır), çağıran kotası dardır. Burada
     * adres kotası bol olduğu hâlde paylaşılan anahtar tek kimlik sayıldığı için
     * üçüncü istek 429 almalı.
     */
    @Test
    fun `adres ve kimlik katmanlari birbirinden bagimsizdir`() = testApplication {
        installModule(identityMaxRequests = 2, ipMaxRequests = 100, resolver = ClientAddressResolver(1))

        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.OK, generate("203.0.113.2").status)
        assertEquals(
            "Üç farklı adres olsa da anahtar tek kimlik; çağıran kotası ikinci istekte dolmalı",
            HttpStatusCode.TooManyRequests,
            generate("203.0.113.3").status,
        )
    }

    /**
     * 429 tek başına yeterli değil: istemci ne zaman tekrar deneyeceğini
     * bilmezse ya hemen tekrar dener (seli büyütür) ya da çok geç döner.
     */
    @Test
    fun `adres kotasi 429 ile birlikte Retry-After dondurur`() = testApplication {
        installModule(identityMaxRequests = 100, ipMaxRequests = 2, resolver = ClientAddressResolver(1))

        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        assertEquals(HttpStatusCode.OK, generate("203.0.113.1").status)
        val limited = generate("203.0.113.1")

        assertEquals(HttpStatusCode.TooManyRequests, limited.status)
        assertNotNull("Retry-After başlığı olmalı", limited.headers["Retry-After"])
    }

    // --- Yapılandırma ------------------------------------------------------

    /**
     * Vekil sayısı verilmezse başlık okunmaz; bu yerel geliştirme ve testler
     * için doğru varsayılandır. Adres kotası ise **kapalı değil**, çağıran
     * kotasının on katıdır: yoksa dağıtımda tek adres seli sınırsız kalırdı.
     */
    @Test
    fun `vekil ve adres kotasi varsayilanlarina duser`() {
        val defaults = ServerConfig.fromEnvironment(minimalEnv)

        assertEquals(0, defaults.trustedProxyHops)
        assertEquals(ServerConfig.DEFAULT_IP_RATE_LIMIT_REQUESTS, defaults.ipRateLimitRequests)

        val configured = ServerConfig.fromEnvironment(
            minimalEnv + mapOf("TRUSTED_PROXY_HOPS" to "1", "IP_RATE_LIMIT_REQUESTS" to "500"),
        )

        assertEquals(1, configured.trustedProxyHops)
        assertEquals(500, configured.ipRateLimitRequests)
    }

    /**
     * İkisi de güvenlik ayarı; yazım hatası sessizce varsayılana düşerse
     * servis ya tek kovaya geri döner ya da adres kotası hiç uygulanmaz — ve
     * bunu yalnız 429 şikâyetleri (ya da fatura) söyler. `ACCOUNT_QUOTA_*` ile
     * aynı katı ayrıştırma bilinçli.
     */
    @Test
    fun `gecersiz vekil ve adres kotasi degerleri sessizce yoksayilmaz`() {
        listOf(
            "TRUSTED_PROXY_HOPS" to "bir",
            "TRUSTED_PROXY_HOPS" to "-1",
            "TRUSTED_PROXY_HOPS" to "6",
            "IP_RATE_LIMIT_REQUESTS" to "0",
            "IP_RATE_LIMIT_REQUESTS" to "x",
        ).forEach { (key, value) ->
            val error = runCatching {
                ServerConfig.fromEnvironment(minimalEnv + (key to value))
            }.exceptionOrNull()

            assertTrue(
                "'$key=$value' için IllegalStateException beklenir, gelen: $error",
                error is IllegalStateException,
            )
            assertTrue(
                "hata mesajı değişkeni adlandırmalı: ${error?.message}",
                error?.message?.contains(key) == true,
            )
        }
    }
}
