package com.fridgewizard.app.core.model

import kotlin.math.roundToInt

/**
 * Adım metninde geçen ilk süreyi bulur (issue #149).
 *
 * Pişirme modundaki geri sayım sayacı buradan besleniyor: kullanıcı "35 dakika
 * pişirin" yazan adımda sayacı elle kurmak zorunda kalmasın diye süre metinden
 * okunuyor. Ayrıştırıcı **saf Kotlin** ve `:core:model`'de: mutfak
 * gerçekliğine dair kararları (aralıkta hangi uç, kaç saate kadar makul)
 * tek yerde tutmak, aynı kuralın ileride paylaşım metnine ya da bildirime de
 * uygulanabilmesi demek.
 *
 * ## Verilen kararlar
 *
 * - **Aralıkta alt sınır.** "35-40 dakika pişirin" için sayaç 35'e kurulur.
 *   Üst sınır seçilseydi sayaç, yemeğin çoktan hazır olabileceği bir anda
 *   susardı; alt sınır kullanıcıyı **kontrol etmeye** çağırır ve fazla
 *   pişirmenin geri dönüşü yoktur.
 * - **İlk süre.** Bir adımda birden çok süre geçebilir ("5 dakika soteleyin,
 *   sonra 20 dakika kısık ateşte pişirin"). Sayaç adımın ilk işine kurulur;
 *   kullanıcı ikinciye geldiğinde sayacı elle yeniden başlatır. Alternatif —
 *   sürelerin toplamı — yanlış olurdu: iki iş arka arkaya değil, araya
 *   kullanıcının işi giriyor.
 * - **Saat + dakika bitişikse toplanır.** "1 saat 30 dakika" 90 dakikadır;
 *   yalnız ilk eşleşme alınsaydı sayaç 60 dakikaya kurulurdu. Bitişiklik
 *   [MAX_COMBINE_GAP] karakterle sınırlı ki uzak iki süre yanlışlıkla
 *   toplanmasın.
 * - **Üst sınır [MAX_SECONDS].** Mayalanma/marinasyon adımları günlerce
 *   sürebiliyor; bir günü aşan bir süre için ekranda geri sayım tutmak
 *   anlamsız (ve ekranı açık tutan bir modda zararlı). O adımlarda sayaç hiç
 *   önerilmez.
 *
 * ## Kapsamadığı
 *
 * Yazıyla verilen süreler ("yarım saat", "half an hour") ve "gece boyu" gibi
 * belirsiz ifadeler tanınmaz — sayaç yalnız **önerilmez**, yanlış kurulmaz.
 * Bulunamayan süre bir kusur değil, sayacın o adımda gösterilmemesidir.
 */
object StepDurationParser {

    /** Bir günü aşan süreler için geri sayım önerilmez. */
    const val MAX_SECONDS: Int = 24 * 60 * 60

    /**
     * "1 saat 30 dakika"nın tek süre sayılması için iki eşleşme arasındaki en
     * çok karakter. Boşluk, "ve" ve virgül sığar; bir cümlecik sığmaz.
     */
    private const val MAX_COMBINE_GAP = 6

    private enum class StepTimeUnit(val seconds: Int) {
        SECOND(1),
        MINUTE(60),
        HOUR(3600),
    }

    /**
     * Sayı (ondalık ayracı hem `,` hem `.`), isteğe bağlı aralık üst sınırı ve
     * birim. Türkçe birimler çekim eki alabildiği için (`dakikada`,
     * `saatlik`, `saniyeliğine`) sondaki harfler serbest bırakıldı; İngilizce
     * kısaltmalar ise kelime sınırıyla kapatıldı ki "min" bir kelimenin
     * başında yakalanmasın.
     */
    private val DURATION = Regex(
        """(\d{1,4}(?:[.,]\d{1,2})?)\s*(?:[-–—]\s*\d{1,4}(?:[.,]\d{1,2})?\s*)?""" +
            """(saniye\p{L}*|saat\p{L}*|dakika\p{L}*|sn\b|dk\b|""" +
            """seconds?\b|secs?\b|minutes?\b|mins?\b|hours?\b|hrs?\b)""",
        RegexOption.IGNORE_CASE,
    )

    /**
     * [text]'teki ilk süreyi saniye olarak döndürür; süre yoksa `null`.
     *
     * Dönen değer her zaman pozitiftir: "0 dakika bekletin" gibi bir metin
     * sayaç kurmaz.
     */
    fun parseSeconds(text: String): Int? {
        val matches = DURATION.findAll(text).toList()
        val first = matches.firstOrNull() ?: return null
        var total = first.seconds() ?: return null

        // Saat + dakika ("1 saat 30 dakika") tek süredir. Yalnız bu yönde:
        // "30 dakika 1 saat" diye yazan bir tarif yok, ters sıra bir yazım
        // hatasıdır ve toplanması sonucu daha da yanlış yapardı.
        val second = matches.getOrNull(1)
        if (first.unit() == StepTimeUnit.HOUR && second != null && second.unit() == StepTimeUnit.MINUTE &&
            second.range.first - first.range.last <= MAX_COMBINE_GAP
        ) {
            total += second.seconds() ?: 0
        }

        return total.takeIf { it in 1..MAX_SECONDS }
    }

    private fun MatchResult.unit(): StepTimeUnit? {
        val token = groupValues[2].lowercase()
        return when {
            token.startsWith("saniye") || token.startsWith("sn") ||
                token.startsWith("second") || token.startsWith("sec") -> StepTimeUnit.SECOND
            token.startsWith("dakika") || token.startsWith("dk") ||
                token.startsWith("minute") || token.startsWith("min") -> StepTimeUnit.MINUTE
            token.startsWith("saat") || token.startsWith("hour") || token.startsWith("hr") -> StepTimeUnit.HOUR
            else -> null
        }
    }

    private fun MatchResult.seconds(): Int? {
        val amount = groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
        val unit = unit() ?: return null
        return (amount * unit.seconds).roundToInt()
    }
}
