package com.fridgewizard.backend.redis

import java.io.BufferedInputStream
import java.io.InputStream
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * Süreç içi, RESP2 konuşan sahte sunucu.
 *
 * Amacı Redis'i taklit etmek değil — **tel biçimini** doğrulamak: istemcinin
 * gönderdiği baytlar gerçekten geçerli bir RESP dizisi mi, gelen çerçeveleri
 * doğru ayrıştırıyor mu, bağlantıyı yeniden kullanıyor mu. Script davranışı
 * gerçek Redis'e karşı ayrıca ölçülür.
 */
class FakeRespServer(
    private val respond: (command: List<String>) -> String?,
) : AutoCloseable {

    private val server = ServerSocket(0)
    private val worker = Thread(::acceptLoop, "fake-resp-server").apply {
        isDaemon = true
        start()
    }

    /** Sunucunun aldığı komutlar, geliş sırasıyla. */
    val received = CopyOnWriteArrayList<List<String>>()

    /** Kaç ayrı TCP bağlantısı kurulduğu; havuzun çalıştığının ölçüsü. */
    val connectionCount = AtomicInteger()

    val uri: RedisUri get() = RedisUri.parse("redis://127.0.0.1:${server.localPort}")

    override fun close() {
        runCatching { server.close() }
        worker.interrupt()
    }

    private fun acceptLoop() {
        while (!server.isClosed) {
            val socket = runCatching { server.accept() }.getOrNull() ?: return
            connectionCount.incrementAndGet()
            Thread { serve(socket) }.apply { isDaemon = true }.start()
        }
    }

    private fun serve(socket: Socket) {
        socket.use {
            val input = BufferedInputStream(socket.getInputStream())
            val output = socket.getOutputStream()
            while (true) {
                val command = runCatching { input.readCommand() }.getOrNull() ?: return
                received += command
                val reply = respond(command) ?: return
                output.write(reply.toByteArray(Charsets.UTF_8))
                output.flush()
            }
        }
    }
}

/** İstemcinin gönderdiği RESP dizisini okur; biçim bozuksa null döner. */
private fun InputStream.readCommand(): List<String>? {
    if (read() != '*'.code) return null
    val count = readLine()?.toIntOrNull() ?: return null
    return List(count) {
        if (read() != '$'.code) return null
        val length = readLine()?.toIntOrNull() ?: return null
        val bytes = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = read(bytes, offset, length - offset)
            if (read < 0) return null
            offset += read
        }
        read()
        read()
        bytes.toString(Charsets.UTF_8)
    }
}

private fun InputStream.readLine(): String? {
    val builder = StringBuilder()
    while (true) {
        val byte = read()
        if (byte < 0) return null
        if (byte == '\r'.code) {
            read()
            return builder.toString()
        }
        builder.append(byte.toChar())
    }
}
