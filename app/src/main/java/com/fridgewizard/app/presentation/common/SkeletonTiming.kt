package com.fridgewizard.app.presentation.common

/**
 * İskelet ekranların titreşim (flicker) politikası (issue #36).
 *
 * İki eşik: yükleme [APPEAR_DELAY_MILLIS] içinde biterse iskelet **hiç**
 * gösterilmez (Room'dan gelen anlık listelerde bugünkü spinner yanıp
 * sönmesini de bitirir); iskelet bir kez göründüyse en az [MIN_VISIBLE_MILLIS]
 * ekranda kalır, aksi halde göz kırpması gibi algılanır.
 *
 * Saf aritmetik burada durur: Compose tarafı yalnız bu değerleri bekler,
 * böylece politika gerçek saat olmadan test edilir.
 */
object SkeletonTiming {
    /** Bu süreden kısa yüklemelerde iskelet hiç çizilmez. */
    const val APPEAR_DELAY_MILLIS = 300L

    /** İskelet göründüyse en az bu kadar kalır. */
    const val MIN_VISIBLE_MILLIS = 500L

    /**
     * İskelet [visibleSinceMillis] anında göründüyse, [nowMillis] itibarıyla
     * kapanmadan önce daha ne kadar kalmalı? Süre dolduysa `0`.
     *
     * Üst sınır kırpması bilinçlidir: kare saati geriye giderse (test saati,
     * cihaz saati değişimi) iskelet sonsuza dek asılı kalmaz.
     */
    fun remainingVisibleMillis(visibleSinceMillis: Long, nowMillis: Long): Long {
        val elapsed = nowMillis - visibleSinceMillis
        return (MIN_VISIBLE_MILLIS - elapsed).coerceIn(0L, MIN_VISIBLE_MILLIS)
    }
}
