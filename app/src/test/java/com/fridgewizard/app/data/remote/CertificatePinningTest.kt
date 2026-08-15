package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.repository.RemoteRecipeRepository
import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.RecipeLanguage
import com.fridgewizard.app.domain.model.RecipeRequest
import java.net.InetAddress
import javax.net.ssl.SSLPeerUnverifiedException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.CertificatePinner
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Sertifika pinlemesi kapısı (issue #37, ADR-0016).
 *
 * Pin uyuşmazlığı **taklit edilmiyor**: MockWebServer kendinden imzalı bir
 * sertifikayla gerçek TLS konuşuyor, istemci başka bir anahtarın pinini
 * taşıyor ve el sıkışma gerçekten düşüyor. Pinleyiciyi taklitle doğrulamak,
 * OkHttp'nin pini hangi aşamada (ve zincirin hangi ucunda) denetlediğini
 * varsaymak demek olurdu.
 *
 * Sunucu sertifikası **testin kendisine güvenilir** olarak tanıtılır: aksi
 * halde el sıkışma zaten zincir doğrulamasında düşer ve test, pinleme kapalı
 * olsa bile yeşil görünürdü. Böylece tek değişken pin kalıyor.
 */
class CertificatePinningTest {

    private lateinit var server: MockWebServer
    private lateinit var serverCertificate: HeldCertificate
    private lateinit var clientCertificates: HandshakeCertificates
    private val json = Json { ignoreUnknownKeys = true }

    @Before
    fun setUp() {
        serverCertificate = heldCertificate()
        val serverCertificates = HandshakeCertificates.Builder()
            .heldCertificate(serverCertificate)
            .build()
        clientCertificates = HandshakeCertificates.Builder()
            .addTrustedCertificate(serverCertificate.certificate)
            .build()

        server = MockWebServer()
        server.useHttps(serverCertificates.sslSocketFactory())
        server.start(InetAddress.getByName(HOST), 0)
    }

    @After
    fun tearDown() {
        server.close()
    }

    /**
     * Sertifika ve adres **IPv4 düz adresine** bağlanır, `localhost` adına
     * değil. Sebebi ilk koşuda görüldü: `localhost` iki adrese (::1 ve
     * 127.0.0.1) çözülüyor, OkHttp ilk rota düşünce ikinciyi deniyor ve dışarı
     * ilk istisnayı — bağlantı reddini — veriyor. Pin hatası bastırılmış
     * istisnaya düşüp test yanlış sebeple kırmızıya dönüyordu.
     */
    private fun heldCertificate() = HeldCertificate.Builder()
        .addSubjectAlternativeName(HOST)
        .build()

    private fun baseUrl() = "https://$HOST:${server.port}/"

    private fun pinOf(certificate: HeldCertificate) =
        CertificatePinner.pin(certificate.certificate)

    private fun client(rawPins: String): OkHttpClient = OkHttpClient.Builder()
        .sslSocketFactory(clientCertificates.sslSocketFactory(), clientCertificates.trustManager)
        .apply {
            CertificatePinningConfig.create(HOST, rawPins)?.let(::certificatePinner)
        }
        .build()

    private fun call(client: OkHttpClient) =
        client.newCall(Request.Builder().url("${baseUrl()}api/v1/recipes/generate").build()).execute()

    @Test
    fun `dogru pin ile baglanti kurulur`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))

        call(client(pinOf(serverCertificate))).use { assertEquals(200, it.code) }
    }

    /** Asıl kapı: sunucu sertifikası güvenilir ama **beklenen anahtar değil**. */
    @Test
    fun `yanlis pin baglantiyi keser`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val baskaAnahtar = pinOf(heldCertificate())

        assertThrows(SSLPeerUnverifiedException::class.java) {
            call(client(baskaAnahtar))
        }
    }

    /**
     * Yedek pin senaryosu: rotasyon sırasında istemcide iki pin bulunur,
     * bunlardan **biri** tutmalıdır. Tutmasaydı sertifika yenilendiği gün
     * uygulama kendi backend'inden kilitlenirdi.
     */
    @Test
    fun `yedek pin listesinde biri tutuyorsa baglanti kurulur`() {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val pins = "${pinOf(heldCertificate())},${pinOf(serverCertificate)}"

        call(client(pins)).use { assertEquals(200, it.code) }
    }

    /**
     * Pin uyuşmazlığı kullanıcıya ham `SSLPeerUnverifiedException` olarak değil,
     * yerelleştirilebilir bir [AppError] olarak ulaşır — ve **[AppError.Network]
     * değil**: "internet yok" demek, araya giren bir ağı sıradan bir kesinti
     * gibi gösterirdi.
     */
    @Test
    fun `pin uyusmazligi InsecureConnection hatasina eslenir`() = runTest {
        server.enqueue(MockResponse(code = 200, body = "{}"))
        val api = Retrofit.Builder()
            .baseUrl(baseUrl())
            .client(client(pinOf(heldCertificate())))
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(RecipeApiService::class.java)

        val result = RemoteRecipeRepository(api, json).generateRecipe(
            RecipeRequest(
                ingredients = listOf(Ingredient(id = "ing-1", name = "yumurta", quantity = 3.0)),
                language = RecipeLanguage.TURKISH,
                servings = 2,
            ),
        )

        assertTrue("hata bekleniyordu, sonuç: $result", result is AppResult.Failure)
        assertEquals(AppError.InsecureConnection, (result as AppResult.Failure).error)
    }

    @Test
    fun `pin yapilandirilmamissa pinleyici kurulmaz`() {
        assertNull(CertificatePinningConfig.create(host = "api.ornek.test", rawPins = ""))
        assertNull(CertificatePinningConfig.create(host = "api.ornek.test", rawPins = "  ,  "))
    }

    /** Konak boşken pin listesi dolu olsa bile pinleyici kurulmaz. */
    @Test
    fun `konak bos ise pinleyici kurulmaz`() {
        assertNull(CertificatePinningConfig.create(host = "", rawPins = pinOf(serverCertificate)))
    }

    /**
     * Bozuk pin sessizce atlanmaz. Atlanabilseydi, tek harfi düşmüş bir pinle
     * çıkılan sürüm "pinli" sanılır, gerçekte korumasız olurdu.
     */
    @Test
    fun `bozuk pin bicimi reddedilir`() {
        val bozuk = listOf(
            // Ön ek yok.
            "AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
            // Yanlış algoritma.
            "sha1/AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQE=",
            // Kısa base64 (bir karakter düşmüş).
            "sha256/AQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQEBAQ=",
            "sha256/",
        )

        bozuk.forEach { pin ->
            assertThrows(
                "biçimi bozuk pin kabul edildi: $pin",
                IllegalArgumentException::class.java,
            ) { CertificatePinningConfig.create("api.ornek.test", pin) }
        }
    }

    @Test
    fun `gecerli pin listesi pinleyiciye donusur`() {
        val pinner = CertificatePinningConfig.create(
            host = "api.ornek.test",
            rawPins = " ${pinOf(serverCertificate)} , ${pinOf(heldCertificate())} ",
        )

        assertNotNull(pinner)
        assertEquals(2, pinner!!.pins.size)
        assertTrue(
            "pinler yapılandırılan konağa yazılmalı",
            pinner.pins.all { it.pattern == "api.ornek.test" },
        )
    }

    private companion object {
        const val HOST = "127.0.0.1"
    }
}
