package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException
import org.junit.Assert.assertEquals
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
}
