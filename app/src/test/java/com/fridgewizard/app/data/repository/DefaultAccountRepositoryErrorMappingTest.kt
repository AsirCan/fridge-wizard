package com.fridgewizard.app.data.repository

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.data.remote.auth.AuthNonceResponseDto
import com.fridgewizard.app.data.remote.auth.AuthTokenResponseDto
import com.fridgewizard.app.testing.InMemoryPreferencesDataStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.SerializationException
import okhttp3.Headers.Companion.headersOf
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException

/**
 * Hesap deposunun uzak hata eşlemesi.
 *
 * `issueNonce`/`signIn` auth servisine **interceptor'sız** gider, yani
 * `HttpException` (403, 429) ve `SerializationException` buraya ham gelir —
 * `AuthInterceptors`'ın `asTransportFailure` hunisinden geçmeden. Bu sınıf o
 * iki kaynağın da ortak [AppError] modeline eşlendiğini sabitler; eskiden
 * hepsi `Unknown` oluyordu ve kullanıcı 429'da "biraz bekle" yerine
 * "bilinmeyen hata" görüyordu.
 *
 * İptal ayrıca test edilir: `CancellationException` bir hata değildir,
 * yutulursa üst koroutinin iptali kaybolur.
 */
class DefaultAccountRepositoryErrorMappingTest {

    private fun repository(
        nonce: suspend () -> AuthNonceResponseDto,
    ): DefaultAccountRepository {
        val tokenManager = AccessTokenManager(
            integrityTokenProvider = { "butunluk-belirteci" },
            authApi = {
                AuthTokenResponseDto(accessToken = "erisim-belirteci", expiresInSeconds = 900)
            },
        )
        return DefaultAccountRepository(
            InMemoryPreferencesDataStore(),
            tokenManager,
            AuthNonceApi { nonce() },
            credentialStateCleaner = {},
        )
    }

    /**
     * Ham OkHttp yanıtı üzerinden `HttpException` kurar: `Retry-After`
     * başlığı ancak böyle taşınabilir (Retrofit'in `Response.error` kısayolu
     * başlıksız yanıt üretir). Aynı yardımcı `AuthInterceptorsFailureTest`
     * içinde de var; oradan import edilemiyor çünkü `private`.
     */
    private fun httpFailure(code: Int, retryAfter: String? = null): HttpException {
        val headers = if (retryAfter == null) headersOf() else headersOf("Retry-After", retryAfter)
        val raw = Response.Builder()
            .request(Request.Builder().url("http://localhost/api/v1/auth/nonce").build())
            .protocol(Protocol.HTTP_1_1)
            .code(code)
            .message("hata")
            .headers(headers)
            .build()
        return HttpException(
            retrofit2.Response.error<Any>(
                """{"error":{"code":"X","message":"x"}}""".toResponseBody(),
                raw,
            ),
        )
    }

    @Test
    fun `nonce 429 donerse bekleme suresiyle eslenir`() = runTest {
        val result = repository { throw httpFailure(429) }.issueNonce()

        assertEquals(AppResult.failure(AppError.RateLimited(null)), result)
    }

    /**
     * 403 bütünlük reddidir (root'lu cihaz, emülatör, tanınmayan imza):
     * kullanıcıya ağ hatası değil "yetkisiz" denmeli.
     */
    @Test
    fun `nonce 403 donerse yetkisiz olarak eslenir`() = runTest {
        val result = repository { throw httpFailure(403) }.issueNonce()

        assertEquals(AppResult.failure(AppError.Unauthorized), result)
    }

    /** Gövde JSON değilse (ör. araya giren ağ geçidinin HTML sayfası). */
    @Test
    fun `nonce yaniti cozumlenemezse gecersiz yanit olarak eslenir`() = runTest {
        val result = repository { throw SerializationException("x") }.issueNonce()

        assertEquals(AppResult.failure(AppError.InvalidResponse), result)
    }

    /**
     * İptal `AppResult.failure`'a çevrilmemeli: çağıran ekranı kapatmışken
     * kullanıcıya hata göstermek yanlış olurdu ve yutulan iptal, yapısal
     * eşzamanlılığı bozardı.
     */
    @Test
    fun `nonce iptal edilirse istisna yutulmaz`() = runTest {
        val thrown = runCatching {
            repository { throw CancellationException("iptal") }.issueNonce()
        }.exceptionOrNull()

        assertTrue("CancellationException bekleniyordu: $thrown", thrown is CancellationException)
    }

    /** Sunucunun bildirdiği bekleme süresi kaybolmamalı. */
    @Test
    fun `nonce 429 retry after basligi tasinir`() = runTest {
        val result = repository { throw httpFailure(429, retryAfter = "7") }.issueNonce()

        assertEquals(AppResult.failure(AppError.RateLimited(7)), result)
    }
}
