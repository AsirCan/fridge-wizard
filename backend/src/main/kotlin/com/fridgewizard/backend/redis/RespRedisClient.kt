package com.fridgewizard.backend.redis

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.time.Duration
import java.util.concurrent.ConcurrentLinkedDeque
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory

/**
 * RESP2 üzerinden konuşan asgari Redis istemcisi (issue #82).
 *
 * **Neden hazır istemci değil:** `:backend` bugüne kadar üç bağımlılıkla
 * (Ktor, kotlinx, logback) yaşıyor ve ADR-0006 Karar 5 modülü hosting'e özgü
 * SDK'lardan uzak tutuyor. Lettuce/Jedis, üç komut için Netty'nin ikinci bir
 * kopyasını ya da kendi bağlantı yönetimi modelini getirirdi. RESP2 kablo
 * biçimi küçüktür ve burada tamamı ~150 satır. Kararın tamamı ADR-0018 Karar 4.
 *
 * **Bloklayan I/O bilinçlidir:** komutlar [Dispatchers.IO] üzerinde koşar ve
 * soketin `SO_TIMEOUT` değeri okumayı sınırlar. Asenkron bir soket katmanı
 * (ktor-network) burada tek kazanç olarak iş parçacığı tasarrufu verirdi; kota
 * çağrısı istek başına tek ve kısa bir tur olduğu için bu kazanç ölçülebilir
 * değil, eklenen karmaşıklık ölçülebilirdi.
 *
 * Bağlantılar havuzlanır: her istekte TCP (ve TLS) el sıkışması yapmak, kota
 * kontrolünü LLM çağrısından pahalı hale getirirdi.
 */
class RespRedisClient(
    private val uri: RedisUri,
    private val connectTimeout: Duration = DEFAULT_CONNECT_TIMEOUT,
    private val readTimeout: Duration = DEFAULT_READ_TIMEOUT,
    maxConnections: Int = DEFAULT_MAX_CONNECTIONS,
) : RedisClient {

    private val permits = Semaphore(maxConnections, true)
    private val idle = ConcurrentLinkedDeque<PooledConnection>()

    @Volatile
    private var closed = false

    override suspend fun command(vararg args: String): RedisReply = withContext(Dispatchers.IO) {
        check(!closed) { "İstemci kapatıldı." }
        require(args.isNotEmpty()) { "Boş komut gönderilemez." }

        if (!permits.tryAcquire(connectTimeout.toMillis(), TimeUnit.MILLISECONDS)) {
            // Havuz tükendiyse sunucu ya da ağ yavaşlamıştır; beklemeye devam
            // etmek isteği kotanın kendisinden uzun süre tutardı.
            throw RedisUnavailableException("Redis bağlantı havuzu doldu (${uri.describe()}).")
        }

        val connection = try {
            idle.pollLast() ?: connect()
        } catch (cause: Throwable) {
            permits.release()
            throw cause
        }

        try {
            val reply = connection.send(args)
            idle.addLast(connection)
            permits.release()
            reply
        } catch (cause: RedisCommandException) {
            // Sunucu konuştu, komutu beğenmedi: bağlantı sağlam, havuzda kalır.
            idle.addLast(connection)
            permits.release()
            throw cause
        } catch (cause: Throwable) {
            // Çerçeve bozulmuş olabilir; bu bağlantı bir daha kullanılmaz.
            connection.close()
            permits.release()
            throw cause
        }
    }

    override fun close() {
        closed = true
        while (true) {
            (idle.pollLast() ?: break).close()
        }
    }

    private fun connect(): PooledConnection {
        val socket = try {
            openSocket()
        } catch (cause: IOException) {
            throw RedisUnavailableException("Redis'e bağlanılamadı (${uri.describe()}): ${cause.message}", cause)
        }
        val connection = PooledConnection(socket)
        try {
            connection.handshake(uri)
        } catch (cause: Throwable) {
            connection.close()
            throw cause
        }
        return connection
    }

    private fun openSocket(): Socket {
        val address = InetSocketAddress(uri.host, uri.port)
        if (!uri.useTls) {
            val socket = Socket()
            socket.connect(address, connectTimeout.toMillis().toInt())
            socket.tcpNoDelay = true
            socket.soTimeout = readTimeout.toMillis().toInt()
            return socket
        }

        val socket = SSLSocketFactory.getDefault().createSocket() as SSLSocket
        // Varsayılan `SSLSocket` sertifikadaki adı **doğrulamaz**; bu satır
        // olmadan TLS, aradaki herhangi bir sertifikayı kabul eder (ADR-0016'nın
        // istemci tarafında öğrenildiği ders, sunucu tarafı için de geçerli).
        socket.sslParameters = socket.sslParameters.apply {
            endpointIdentificationAlgorithm = "HTTPS"
        }
        socket.connect(address, connectTimeout.toMillis().toInt())
        socket.tcpNoDelay = true
        socket.soTimeout = readTimeout.toMillis().toInt()
        socket.startHandshake()
        return socket
    }

    companion object {
        val DEFAULT_CONNECT_TIMEOUT: Duration = Duration.ofMillis(500)

        /**
         * Kota kontrolü isteğin önünde durur: yavaş bir sayaç, her isteğe
         * doğrudan gecikme ekler. Zaman aşımı dolduğunda degrade moda düşülür
         * (ADR-0018 Karar 2), yani sınır aşımı isteği düşürmez.
         */
        val DEFAULT_READ_TIMEOUT: Duration = Duration.ofMillis(500)

        const val DEFAULT_MAX_CONNECTIONS = 8
    }
}

/** Havuzdaki tek bir bağlantı; RESP çerçeveleme burada. */
private class PooledConnection(private val socket: Socket) {
    private val output: OutputStream = BufferedOutputStream(socket.getOutputStream())
    private val input: InputStream = BufferedInputStream(socket.getInputStream())

    fun handshake(uri: RedisUri) {
        if (uri.password != null) {
            val reply = if (uri.username != null) {
                send(arrayOf("AUTH", uri.username, uri.password))
            } else {
                send(arrayOf("AUTH", uri.password))
            }
            check(reply is RedisReply.Text) { "AUTH yanıtı beklenmedik: $reply" }
        }
        if (uri.database != 0) {
            send(arrayOf("SELECT", uri.database.toString()))
        }
    }

    fun send(args: Array<out String>): RedisReply {
        try {
            writeCommand(args)
            return readReply()
        } catch (cause: SocketTimeoutException) {
            throw RedisUnavailableException("Redis yanıt vermedi (zaman aşımı).", cause)
        } catch (cause: IOException) {
            throw RedisUnavailableException("Redis bağlantısı koptu: ${cause.message}", cause)
        }
    }

    fun close() {
        runCatching { socket.close() }
    }

    private fun writeCommand(args: Array<out String>) {
        output.write('*'.code)
        output.writeAscii(args.size.toString())
        output.writeCrLf()
        for (arg in args) {
            val bytes = arg.toByteArray(Charsets.UTF_8)
            output.write('$'.code)
            output.writeAscii(bytes.size.toString())
            output.writeCrLf()
            output.write(bytes)
            output.writeCrLf()
        }
        output.flush()
    }

    private fun readReply(): RedisReply {
        val marker = input.read()
        if (marker < 0) throw RedisUnavailableException("Redis bağlantısı yanıt gelmeden kapandı.")
        return when (marker.toChar()) {
            '+' -> RedisReply.Text(input.readRespLine())
            '-' -> throw RedisCommandException(input.readRespLine())
            ':' -> RedisReply.Number(input.readRespLine().toLongOrThrow())
            '$' -> readBulk()
            '*' -> readArray()
            else -> throw RedisCommandException("Bilinmeyen RESP işaretçisi: '${marker.toChar()}'")
        }
    }

    private fun readBulk(): RedisReply {
        val length = input.readRespLine().toLongOrThrow()
        if (length < 0) return RedisReply.Text(null)
        val bytes = ByteArray(length.toInt())
        var read = 0
        while (read < bytes.size) {
            val count = input.read(bytes, read, bytes.size - read)
            if (count < 0) throw RedisUnavailableException("Bulk yanıt yarıda kesildi.")
            read += count
        }
        // Gövdeyi izleyen CRLF.
        input.read()
        input.read()
        return RedisReply.Text(bytes.toString(Charsets.UTF_8))
    }

    private fun readArray(): RedisReply {
        val count = input.readRespLine().toLongOrThrow()
        if (count < 0) return RedisReply.Items(emptyList())
        return RedisReply.Items(List(count.toInt()) { readReply() })
    }
}

private fun OutputStream.writeAscii(value: String) = write(value.toByteArray(Charsets.US_ASCII))

private fun OutputStream.writeCrLf() {
    write('\r'.code)
    write('\n'.code)
}

private fun String.toLongOrThrow(): Long =
    toLongOrNull() ?: throw RedisCommandException("RESP sayı alanı ayrıştırılamadı: '$this'")

/** CRLF'e kadar okur; çerçeve sınırı budur. */
private fun InputStream.readRespLine(): String {
    val buffer = ByteArrayOutputStream(32)
    while (true) {
        val byte = read()
        if (byte < 0) throw RedisUnavailableException("Redis bağlantısı satır ortasında kapandı.")
        if (byte == '\r'.code) {
            if (read() != '\n'.code) throw RedisCommandException("Bozuk RESP çerçevesi: CR sonrası LF yok.")
            return buffer.toString(Charsets.UTF_8)
        }
        buffer.write(byte)
    }
}
