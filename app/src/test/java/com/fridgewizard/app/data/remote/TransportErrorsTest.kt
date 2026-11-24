package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.data.remote.auth.TokenExchangeException
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Taşıma istisnası → [AppError] sınıflandırması (issue #37).
 *
 * TLS doğrulama hatasının çevrimdışılıktan ayrı tutulması bir görüntü tercihi
 * değil: ikisi aynı kovaya düşerse hem kullanıcı yanlış yönlendirilir ("interneti
 * kontrol edin"), hem de MITM sinyali sıradan kesinti gürültüsünün içinde
 * kaybolur.
 */
class TransportErrorsTest {

    @Test
    fun `pin ve zincir dogrulama hatalari guvensiz baglanti sayilir`() {
        assertEquals(
            AppError.InsecureConnection,
            SSLPeerUnverifiedException("Certificate pinning failure!").toAppError(),
        )
        assertEquals(
            AppError.InsecureConnection,
            SSLHandshakeException("chain not trusted").toAppError(),
        )
    }

    @Test
    fun `zaman asimi ayri hatadir`() {
        assertEquals(AppError.Timeout, SocketTimeoutException("timeout").toAppError())
    }

    /**
     * Sıradan bağlantı kopmaları TLS sınıfına düşse bile güvenlik uyarısına
     * dönüşmemeli: kullanıcıya "bağlantınız doğrulanamadı" demek, gerçekte
     * yalnız hattın koptuğu durumda yanlış alarmdır.
     */
    @Test
    fun `diger tasima hatalari ag hatasi olarak kalir`() {
        assertEquals(AppError.Network, SSLException("connection reset").toAppError())
        assertEquals(AppError.Network, UnknownHostException("api.ornek.test").toAppError())
        assertEquals(AppError.Network, IOException("kapandı").toAppError())
    }

    @Test
    fun `belirtec takasi 426 UPGRADE_REQUIRED yaniti Unknown degil UpdateRequired olur`() {
        val error = TokenExchangeException(
            httpStatus = 426,
            retryAfterSeconds = null,
            cause = IllegalStateException("426"),
            errorCode = "UPGRADE_REQUIRED",
        )

        assertEquals(AppError.UpdateRequired, error.toAppError())
    }

    @Test
    fun `belirtec takasi kodsuz veya farkli kodlu 426 yaniti ara vekil korumasi icin Unknown olur`() {
        val codeless426 = TokenExchangeException(
            httpStatus = 426,
            retryAfterSeconds = null,
            cause = IllegalStateException("426"),
            errorCode = null,
        )
        val otherCode426 = TokenExchangeException(
            httpStatus = 426,
            retryAfterSeconds = null,
            cause = IllegalStateException("426"),
            errorCode = "OTHER_CODE",
        )

        assertTrue(codeless426.toAppError() is AppError.Unknown)
        assertTrue(otherCode426.toAppError() is AppError.Unknown)
    }

    @Test
    fun `belirtec takasi 503 FEATURE_DISABLED FeatureTemporarilyUnavailable olur`() {
        val featureDisabled = TokenExchangeException(
            httpStatus = 503,
            retryAfterSeconds = null,
            cause = IllegalStateException("503"),
            errorCode = "FEATURE_DISABLED",
        )
        val plain503 = TokenExchangeException(
            httpStatus = 503,
            retryAfterSeconds = null,
            cause = IllegalStateException("503"),
            errorCode = null,
        )

        assertEquals(AppError.FeatureTemporarilyUnavailable, featureDisabled.toAppError())
        assertTrue(plain503.toAppError() is AppError.Unknown)
    }
}
