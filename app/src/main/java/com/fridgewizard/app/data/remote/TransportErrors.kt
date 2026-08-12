package com.fridgewizard.app.data.remote

import com.fridgewizard.app.core.common.AppError
import java.io.IOException
import java.net.SocketTimeoutException
import javax.net.ssl.SSLHandshakeException
import javax.net.ssl.SSLPeerUnverifiedException

/**
 * Taşıma katmanı istisnalarını ortak [AppError] modeline eşler (ROADMAP 10.4).
 *
 * Tek yerde tutulur: iki uzak repository de aynı sınıflandırmayı kullanmalı,
 * yoksa aynı ağ olayı tarif ekranında başka, tanıma ekranında başka görünürdü.
 *
 * TLS ayrımı (issue #37): [SSLPeerUnverifiedException] pin uyuşmazlığında,
 * konak adı eşleşmediğinde ve zincir doğrulanamadığında; [SSLHandshakeException]
 * el sıkışma tamamlanamadığında gelir. Üçü de "bağlantı yok" değil, "bu
 * bağlantıya güvenilmiyor" demektir. Daha geniş bir `SSLException` yakalaması
 * bilinçli olarak yapılmadı: sıradan bağlantı kopmaları da o sınıfa düşüp
 * kullanıcıya güvenlik uyarısı gibi görünürdü.
 */
fun IOException.toAppError(): AppError = when (this) {
    is SSLPeerUnverifiedException, is SSLHandshakeException -> AppError.InsecureConnection
    is SocketTimeoutException -> AppError.Timeout
    else -> AppError.Network
}
