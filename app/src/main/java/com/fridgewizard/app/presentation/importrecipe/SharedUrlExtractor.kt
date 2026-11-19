package com.fridgewizard.app.presentation.importrecipe

import java.net.URI
import java.net.URISyntaxException
import java.util.Locale

/**
 * Diğer uygulamalardan `Intent.ACTION_SEND` (`text/plain`) ile paylaşılan düz
 * metin içinden ilk geçerli HTTP/HTTPS tarif bağlantısını ayıklar (issue #195).
 *
 * Tarayıcılar ve tarif uygulamaları paylaşım menüsünde çoğu zaman yalnız adresi
 * değil, sayfa başlığını ve tanıtım metnini de aynı dizgede gönderir
 * (`"Şu tarife bak https://ornek.com/tarif/1 — Uygulama ile paylaşıldı"`). Bu
 * yardımcı, metni boşluklara göre parçalayıp her parçadaki ilk `http://` veya
 * `https://` şemasından itibaren cümle noktalama işaretlerinden arındırarak
 * adres alanına ön-doldurulacak adayı bulur.
 *
 * ## Güvenlik sınırı ve kapsam
 *
 * - **Bu süzgeç yalnız kullanıcı deneyimi içindir; güvenlik kararı sunucudaki
 *   `ImportUrlGuard`'dadır (ADR-0023 Karar 2).** İstemci burada yalnız metin
 *   alanına yazılacak makul bir `http`/`https` adresi seçer. Özel IP
 *   aralıklarının (SSRF), HTTPS/443 zorunluluğunun ve DNS sonrası kontrollerin
 *   uygulanması tamamen BFF uç noktasının sorumluluğundadır.
 * - **`Intent.EXTRA_SUBJECT` bilinçli olarak taranmaz.** Paylaşım niyetlerinde
 *   `EXTRA_SUBJECT` sayfa veya ileti başlığıdır; asıl bağlantı `EXTRA_TEXT`
 *   içinde gelir. Başlığı taramak ilgisiz metinleri aday hâline getirir.
 * - **Taranan metin ilk [MAX_SCAN_LENGTH] (8192) karakterle sınırlıdır.**
 *   `ACTION_SEND` ile başka bir uygulamadan gelen metnin boyutu denetimimiz
 *   dışındadır; kullanıcı arayüzü iş parçacığında uzun bir belgenin tamamını
 *   taramamak için makul bir tavan uygulanır. Metin bu sınırda kesildiyse ve
 *   son parça kesme sınırına kadar uzanıyorsa (sınırda bölünmüş olabileceği
 *   için) o parça aday sayılmaz ve atılır.
 * - **Kendi geri izlemeli (backtracking) düzenli ifadesi yoktur.** Karmaşık URL
 *   regex'leri patolojik girdilerde üstel geri izlemeye (ReDoS) yol açabildiği
 *   için ayıklama doğrusal karakter taraması ve [URI] ayrıştırmasıyla yapılır.
 */
object SharedUrlExtractor {

    /**
     * Paylaşılan metinde taranacak en fazla karakter sayısı.
     *
     * Normal bir paylaşım iletisi birkaç yüz karakteri geçmez; 8 KiB üst sınırı
     * yanlışlıkla paylaşılan çok uzun metinlerin ana iş parçacığını
     * oyalamasını önler.
     */
    internal const val MAX_SCAN_LENGTH = 8192

    /**
     * Kabul edilen en uzun adres boyutu.
     *
     * Pratik tarayıcı/sunucu sınırlarıyla uyumludur ve rota argümanı ile
     * `SavedStateHandle` (Binder işlem bütçesi, ADR-0014 Karar 3) içinde aşırı
     * büyük dizgelerin taşınmasını engeller.
     */
    internal const val MAX_URL_LENGTH = 2048

    private const val TRAILING_PUNCTUATION = ".,;:!?'\"»>“”‘’…。、，！？；：（"

    /**
     * [sharedText] içindeki ilk geçerli `http://` veya `https://` adresini
     * döndürür; uygun bir aday yoksa `null` döner.
     */
    fun extract(sharedText: CharSequence?): String? {
        if (sharedText == null || sharedText.isEmpty()) return null

        val wasTruncated = sharedText.length > MAX_SCAN_LENGTH
        val bounded = if (wasTruncated) {
            sharedText.subSequence(0, MAX_SCAN_LENGTH)
        } else {
            sharedText
        }

        for (rawToken in tokenizeByWhitespace(bounded, wasTruncated)) {
            val schemeIndex = findFirstHttpSchemeIndex(rawToken)
            if (schemeIndex == -1) continue

            val fromScheme = rawToken.substring(schemeIndex)
            val candidate = trimTrailingPunctuation(fromScheme)
            if (candidate.length > MAX_URL_LENGTH) continue

            if (isValidHttpUri(candidate)) {
                return candidate
            }
        }
        return null
    }

    private fun tokenizeByWhitespace(
        text: CharSequence,
        wasTruncated: Boolean,
    ): Sequence<String> = sequence {
        var start = -1
        for (i in 0 until text.length) {
            if (text[i].isWhitespace()) {
                if (start != -1) {
                    yield(text.substring(start, i))
                    start = -1
                }
            } else if (start == -1) {
                start = i
            }
        }
        if (start != -1 && !wasTruncated) {
            yield(text.substring(start, text.length))
        }
    }

    private fun findFirstHttpSchemeIndex(token: String): Int {
        val httpsIndex = token.indexOf("https://", ignoreCase = true)
        val httpIndex = token.indexOf("http://", ignoreCase = true)
        return when {
            httpsIndex == -1 -> httpIndex
            httpIndex == -1 -> httpsIndex
            else -> minOf(httpsIndex, httpIndex)
        }
    }

    /**
     * Cümle sonu noktalama işaretlerini (ASCII ve Unicode tırnak/noktalama
     * karakterleri) ve **eşleşmeyen** kapanış parantezlerini (`)`, `]`, `}`,
     * `）`) sondan kırpar.
     *
     * Şema öncesindeki önek (açılış parantezi dahil) daha önce atıldığı için
     * `(https://x.com/a)` veya `[tarif](https://x.com/a)` adayında sondaki `)`
     * eşleşmeyen durumuna düşer ve temizlenir; buna karşın
     * `https://en.wikipedia.org/wiki/Foo_(bar)` içindeki `(` korunduğundan
     * sondaki `)` eşleşir ve adresin parçası olarak kalır.
     */
    private fun trimTrailingPunctuation(input: String): String {
        var end = input.length
        while (end > 0) {
            val last = input[end - 1]
            val shouldTrim = when {
                last in TRAILING_PUNCTUATION -> true
                last == ')' -> countChar(input, '(', end) < countChar(input, ')', end)
                last == ']' -> countChar(input, '[', end) < countChar(input, ']', end)
                last == '}' -> countChar(input, '{', end) < countChar(input, '}', end)
                last == '）' -> countChar(input, '（', end) < countChar(input, '）', end)
                else -> false
            }
            if (shouldTrim) {
                end--
            } else {
                break
            }
        }
        return input.substring(0, end)
    }

    private fun countChar(text: String, target: Char, endExclusive: Int): Int {
        var count = 0
        for (i in 0 until endExclusive) {
            if (text[i] == target) count++
        }
        return count
    }

    private fun isValidHttpUri(candidate: String): Boolean {
        val uri = try {
            URI(candidate)
        } catch (_: URISyntaxException) {
            return false
        }

        val scheme = uri.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        if (uri.rawUserInfo != null || uri.userInfo != null) return false
        if (uri.rawAuthority?.contains('@') == true) return false
        if (uri.host.isNullOrBlank()) return false

        return true
    }
}
