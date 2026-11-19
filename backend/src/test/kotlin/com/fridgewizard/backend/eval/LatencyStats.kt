package com.fridgewizard.backend.eval

/**
 * Değerlendirme koşularında kanonik gecikme yüzdeliği (percentile) hesabı (issue #11).
 *
 * **Neden tamsayı en-yakın-sıra (nearest-rank) ve neden eski formüller değiştirildi:**
 * - Önceki `((n - 1) * 95) / 100` tam sayı bölmesi küçük örneklem boylarında
 *   aşağı yuvarlayarak kuyruk gecikmesini gizliyordu: örneğin `n = 8` vakalık
 *   altın sette indeks `((8 - 1) * 95) / 100 = 6` çıkıyor, yani en yavaş (8.)
 *   vaka yerine 7. vakayı p95 diye raporluyordu.
 * - Kayan noktalı `ceil(p / 100.0 * n)` ise IEEE 754 temsil hatası nedeniyle
 *   tam bölünen sınırları yukarı taşır: örneğin `p = 7, n = 100` için
 *   `7 / 100.0 * 100 = 7.000000000000001` olduğundan `ceil` 8. elemanı verir.
 * - Tamsayı tavan bölmesi `(n * p + 99) / 100 - 1` (0 tabanlı indeks) hem
 *   küçük örneklemde kuyruk gecikmesini korur (`n = 8, p = 95` → 8. eleman;
 *   `n = 20, p = 95` → 19. eleman) hem de `n = 100, p = 7` için tam olarak
 *   7. elemanı (indeks 6) döndürür.
 */
object LatencyStats {

    /**
     * Verilen gecikme listesinden [p]. yüzdelik değeri tamsayı en-yakın-sıra
     * (nearest-rank) yöntemiyle (`(n * p + 99) / 100 - 1`) döndürür.
     * Boş listede `0L` döner.
     */
    fun percentile(values: List<Long>, p: Int): Long {
        require(p in 1..100) { "Yüzdelik 1..100 aralığında olmalı: $p" }
        if (values.isEmpty()) return 0L
        val sorted = values.sorted()
        val index = ((sorted.size * p + 99) / 100 - 1)
            .coerceIn(0, sorted.lastIndex)
        return sorted[index]
    }
}
