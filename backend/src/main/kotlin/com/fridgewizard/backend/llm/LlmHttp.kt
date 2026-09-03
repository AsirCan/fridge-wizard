package com.fridgewizard.backend.llm

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import org.slf4j.LoggerFactory

/**
 * LLM sağlayıcısına giden isteklerin ortak HTTP kabuğu (issue #11).
 *
 * İki şeyi tek yerde toplar; ikisi de canlı koşuda gerçek birer kusur olarak
 * ortaya çıktı (3 Eylül 2026).
 *
 * ## 1. Hata durumu artık yutulmuyor
 *
 * Ktor'un `expectSuccess` varsayılanı `false`'tur ve bu depoda hiçbir yerde
 * açılmamıştı. Sonuç: 404, 429, 503 — hepsinin gövdesi `LlmGenerateResponse`
 * olarak çözülüyor, `candidates` null çıkıyor ve kod
 * *"LLM boş yanıt döndürdü"* diyordu.
 *
 * Yani **her HTTP hatası aynı cümleye çöküyordu.** Ölçüldü: sabitlenmiş
 * `gemini-2.5-flash` modeli yeni anahtarlara kapatılmış ve API açıkça
 * *"This model is no longer available to new users… use models/gemini-3.6-flash"*
 * diyor — bu cümle hiçbir yerde görünmüyordu. Operatör "boş yanıt" görüp
 * modeli, anahtarı ve kotayı sırayla eleyecekti.
 *
 * ## 2. API anahtarı artık URL'de taşınmıyor
 *
 * Uç nokta `…:generateContent?key=$apiKey` biçimindeydi. Sorgu dizesindeki bir
 * sır, hata mesajına ve yığın izine düşebilir — Ktor istisnaları URL'yi
 * mesajlarına koyar. Anahtar `x-goog-api-key` başlığına taşındı; Google API'si
 * ikisini de kabul ediyor, başlık ise loglara sızmıyor.
 */
object LlmHttp {

    const val API_KEY_HEADER = "x-goog-api-key"

    private val logger = LoggerFactory.getLogger(LlmHttp::class.java)

    /**
     * Yanıt başarılıysa geçer; değilse **loga** ayrıntıyı yazıp kullanıcıya
     * genel bir hata döndürür.
     *
     * Ayrımın nedeni issue #10'un kuralı: *ham sağlayıcı metni kullanıcıya
     * sızmamalı.* Sağlayıcı hata gövdesi model adı, kota bilgisi ve iç uç nokta
     * ayrıntısı taşıyabilir; bunlar operatörün işine yarar, kullanıcının değil.
     *
     * İlk yazımda durum kodu ve gövde doğrudan [ApiException] mesajına
     * konmuştu ve `LlmIngredientRecognizerTest`'in *"sunucu hatası akışı
     * çökertmez"* testi bunu **hemen yakaladı** — kapı, bu değişikliğin sınırı
     * aştığı yeri gösterdi.
     *
     * Gövde en fazla [MAX_ERROR_CHARS] karakter loglanır: sağlayıcı hata
     * gövdeleri bazen çok uzun olur ve log satırını boğar.
     */
    suspend fun ensureSuccess(response: HttpResponse, context: String) {
        if (response.status.isSuccess()) return

        val detail = runCatching { response.bodyAsText() }
            .getOrElse { "(gövde okunamadı)" }
            .take(MAX_ERROR_CHARS)

        // Ayrıntı yalnız burada. Operatörün "boş yanıt" yerine gerçek nedeni
        // gördüğü tek yer bu satır.
        logger.error("$context başarısız: HTTP {} — {}", response.status.value, detail)
        throw ApiException(ApiErrorCode.AI_GENERATION_FAILED, "$context başarısız.")
    }

    private const val MAX_ERROR_CHARS = 500
}

private fun io.ktor.http.HttpStatusCode.isSuccess(): Boolean = value in 200..299
