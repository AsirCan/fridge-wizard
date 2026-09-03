package com.fridgewizard.backend.llm

import com.fridgewizard.backend.contract.ApiErrorCode
import com.fridgewizard.backend.contract.ApiException
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.delay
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
 *
 * ## 3. Geçici sağlayıcı arızası artık yeniden deneniyor
 *
 * Ölçüldü (3 Eylül 2026, gerçek bir buzdolabı fotoğrafıyla): tanıma çağrısı
 * **beş denemenin dördünde HTTP 503** aldı. Kodda hiçbir yeniden deneme yoktu;
 * kullanıcı "tara"ya bastığında sağlayıcı o an yoğunsa doğrudan hata ekranı
 * görüyordu — üstelik elindeki fotoğraf ve isteği kusursuzken. Yeniden deneme
 * [postJson] ile geldi.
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

    /**
     * LLM'e JSON gövdeli bir istek yollar; geçici arızada [MAX_ATTEMPTS]'e kadar
     * yeniden dener, son yanıtı [ensureSuccess]'ten geçirir.
     *
     * ### Hangi durum kodu yeniden deneniyor
     *
     * Yalnız [RETRYABLE_STATUSES] — sağlayıcı tarafındaki *geçici* arızalar.
     * **429 kasten dışarıda:** bu depoda görülen 429 günlük kota aşımıydı ve
     * kota saniyeler içinde açılmaz. Onu yeniden denemek kullanıcıyı aynı hataya
     * doğru bekletmekten başka bir şey yapmaz.
     *
     * ### Gecikme neden `delay`
     *
     * `kotlinx.coroutines.delay`, `runTest`'in sanal zamanında anında geçer;
     * testler gerçek 1,5 saniye beklemez ama üretimde bekleme gerçektir.
     * Enjekte edilecek bir saate gerek kalmıyor.
     */
    suspend fun postJson(
        client: HttpClient,
        url: String,
        apiKey: String,
        body: Any,
        context: String,
    ): HttpResponse {
        var attempt = 1
        while (true) {
            val response = client.post(url) {
                header(API_KEY_HEADER, apiKey)
                contentType(ContentType.Application.Json)
                setBody(body)
            }

            val status = response.status.value
            if (status !in RETRYABLE_STATUSES || attempt >= MAX_ATTEMPTS) {
                ensureSuccess(response, context)
                return response
            }

            val wait = BACKOFF_MILLIS * attempt
            logger.warn(
                "$context geçici arıza (HTTP {}); {} ms sonra yeniden denenecek ({}/{})",
                status, wait, attempt, MAX_ATTEMPTS,
            )
            delay(wait)
            attempt++
        }
    }

    private const val MAX_ERROR_CHARS = 500

    /** İlk istek dahil toplam deneme sayısı. */
    private const val MAX_ATTEMPTS = 3

    /** Bekleme doğrusal büyür: 500 ms, sonra 1000 ms. */
    private const val BACKOFF_MILLIS = 500L

    /** Sağlayıcı tarafındaki geçici arızalar. 429'un neden yok olduğu [postJson]'da. */
    private val RETRYABLE_STATUSES = setOf(500, 502, 503, 504)
}

private fun io.ktor.http.HttpStatusCode.isSuccess(): Boolean = value in 200..299
