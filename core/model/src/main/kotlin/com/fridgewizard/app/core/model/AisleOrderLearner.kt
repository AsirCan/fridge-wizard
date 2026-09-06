package com.fridgewizard.app.core.model

/**
 * Tek bir alışveriş turunda reyonların **ilk işaretlenme** sırası (issue #155).
 *
 * Kalem değil reyon saklanıyor. Gerekçe veri yoğunluğu: yedi düğümlük bir
 * sıralama birkaç turda yakınsar, elli kalemlik bir sıralama seyrek veriyle
 * gürültüden ibaret kalırdı. Reyon düzeyi ayrıca #151'in grup yapısına
 * doğrudan oturuyor — öğrenilen şey zaten ekranda gösterilen şey.
 */
data class ShoppingTrip(val aisleIdsInOrder: List<String>)

/**
 * Kullanıcının markette yürüdüğü sırayı **işaretleme davranışından** öğrenir
 * (issue #155).
 *
 * Kullanıcı zaten her alışverişte doğru sırayı üretiyor: kalemleri yürüdüğü
 * sırayla işaretliyor. Bu sinyal #154'e kadar tamamen atılıyordu.
 *
 * ## Neden topolojik sıralama değil, puanlama
 *
 * Beklenen çözüm, ikili öncelikleri topolojik sıralamaktır. Gerçek veride bu
 * kırılgan: aynı kullanıcı bir gün sütü ekmekten önce, ertesi gün sonra
 * işaretler ve öncelik grafiği **çevrim** içerir. Topolojik sıralama çevrimi
 * keyfî bir yerden kırmak zorunda kalır; hangi kenarın kırıldığı da veriye
 * göre zıplar, yani sıra kullanıcıya sebepsiz oynak görünür.
 *
 * Bunun yerine her reyona bir **puan** veriliyor:
 *
 *     puan(a) = Σ_b ( ağırlık(a→b) − ağırlık(b→a) )
 *
 * Çelişkili kanıt kendi kendini götürür (a→b ile b→a birbirini sıfırlar),
 * çevrim bir sorun değil sadece düşük puan farkıdır ve sonuç her zaman tanımlı.
 * Yöntem seçim kuramındaki Copeland puanının ağırlıklı hâli.
 *
 * ## Eskime
 *
 * Kullanıcı market değiştirdiğinde eski sıra yanlışa döner. En yeni tur 1.0
 * ağırlık alır, her bir öncekiyle [DECAY] ile çarpılır; böylece yeni market
 * birkaç turda eskisini geçer. Ağırlık düzleştirilseydi ilk aylarda öğrenilen
 * sıra kalıcılaşır ve taşınan kullanıcı onu hiç değiştiremezdi.
 *
 * ## Veri azken hiçbir şey yapmamak
 *
 * [MIN_TRIPS] turdan azında **hiçbir şey** değiştirilmez; sıra olduğu gibi
 * döner. Yarım öğrenilmiş, rastgele görünen bir sıra kullanıcı için
 * öğrenmemekten kötüdür — özelliğin güvenilirliği ilk izlenime bağlı.
 */
object AisleOrderLearner {

    /** Bu sayıdan az turda öğrenilen sıra uygulanmaz. */
    const val MIN_TRIPS = 3

    /** Her bir eski turun ağırlık çarpanı (0..1). */
    const val DECAY = 0.7

    /** Saklanan tur üst sınırı; eskiler düşer. */
    const val MAX_TRIPS = 20

    /**
     * [rankableIds]'i öğrenilen sıraya dizer.
     *
     * [trips] **eskiden yeniye** verilir. Sonuç her koşulda [rankableIds] ile
     * aynı kümedir: eleman eklenmez, çıkarılmaz — yalnız sıra değişir.
     *
     * Eşit puanlı reyonlar [rankableIds] içindeki **mevcut** sıralarını korur.
     * Bu, "veri azken davranış mevcut sıradan ayırt edilemez" şartının
     * mekanizması: hiç kanıt yoksa tüm puanlar sıfırdır ve sıralama kimliğe
     * dönüşür.
     */
    fun learnedOrder(trips: List<ShoppingTrip>, rankableIds: List<String>): List<String> {
        if (trips.size < MIN_TRIPS || rankableIds.size < 2) return rankableIds

        val rankable = rankableIds.toSet()
        val scores = mutableMapOf<String, Double>()

        // En yeni tur en ağır: listenin sonundan başa doğru ağırlık azalır.
        trips.forEachIndexed { index, trip ->
            val weight = Math.pow(DECAY, (trips.size - 1 - index).toDouble())
            // Aynı reyon bir turda birden çok kez geçebilir (kullanıcı ileri
            // geri dolaşmış olabilir); yalnız **ilk** görülme sayılır, yoksa
            // tek bir tur kendi içinde çelişkili kanıt üretirdi.
            val seen = trip.aisleIdsInOrder.filter { it in rankable }.distinct()
            for (before in seen.indices) {
                for (after in before + 1 until seen.size) {
                    scores[seen[before]] = (scores[seen[before]] ?: 0.0) + weight
                    scores[seen[after]] = (scores[seen[after]] ?: 0.0) - weight
                }
            }
        }

        // `sortedByDescending` kararlıdır: eşit puanlılar girdi sırasını korur.
        return rankableIds.sortedByDescending { scores[it] ?: 0.0 }
    }

    /** Turu saklamaya uygun hâle getirir: bilinmeyenler atılır, tekrarlar silinir. */
    fun normalizeTrip(aisleIds: List<String>): ShoppingTrip =
        ShoppingTrip(aisleIds.distinct())

    /** Yalnız son [MAX_TRIPS] tur saklanır; eskiler düşer. */
    fun capped(trips: List<ShoppingTrip>): List<ShoppingTrip> =
        if (trips.size <= MAX_TRIPS) trips else trips.takeLast(MAX_TRIPS)
}
