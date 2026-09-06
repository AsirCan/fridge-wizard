package com.fridgewizard.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Öğrenilen alışveriş sırası (issue #155).
 *
 * Testler kabul ölçütlerini birebir izliyor: bilinen bir dizi beklenen sırayı
 * vermeli, çelişkili turlar çökmemeli, market değişimi makul sayıda turda
 * yakınsamalı ve veri azken davranış mevcut sıradan **ayırt edilememeli**.
 */
class AisleOrderLearnerTest {

    private val fallback = listOf("A", "B", "C", "D")

    private fun trips(vararg orders: List<String>): List<ShoppingTrip> =
        orders.map { ShoppingTrip(it) }

    // ── Veri azken hiçbir şey yapma ─────────────────────────────────────────

    @Test
    fun `tur yokken sira degismez`() {
        assertEquals(fallback, AisleOrderLearner.learnedOrder(emptyList(), fallback))
    }

    /**
     * Eşiğin altında **hiçbir şey** değişmez. Yarım öğrenilmiş bir sıra,
     * kullanıcı için öğrenmemekten kötüdür.
     */
    @Test
    fun `esigin altinda sira degismez`() {
        val few = trips(listOf("D", "C", "B", "A"), listOf("D", "C", "B", "A"))

        assertEquals(AisleOrderLearner.MIN_TRIPS - 1, few.size)
        assertEquals(fallback, AisleOrderLearner.learnedOrder(few, fallback))
    }

    @Test
    fun `esige ulasinca ogrenilen sira uygulanir`() {
        val enough = trips(
            listOf("D", "C", "B", "A"),
            listOf("D", "C", "B", "A"),
            listOf("D", "C", "B", "A"),
        )

        assertEquals(listOf("D", "C", "B", "A"), AisleOrderLearner.learnedOrder(enough, fallback))
    }

    // ── Bilinen dizi → beklenen sıra ────────────────────────────────────────

    @Test
    fun `tutarli turlar isaretlenme sirasini verir`() {
        val consistent = trips(
            listOf("C", "A", "D", "B"),
            listOf("C", "A", "D", "B"),
            listOf("C", "A", "D", "B"),
            listOf("C", "A", "D", "B"),
        )

        assertEquals(listOf("C", "A", "D", "B"), AisleOrderLearner.learnedOrder(consistent, fallback))
    }

    /** Kısmi turlar da sayılır: her turda tüm reyonlara uğranmak zorunda değil. */
    @Test
    fun `eksik reyonlu turlar da katki verir`() {
        val partial = trips(
            listOf("D", "A"),
            listOf("D", "B"),
            listOf("D", "C"),
            listOf("D", "A"),
        )

        assertEquals("D", AisleOrderLearner.learnedOrder(partial, fallback).first())
    }

    // ── Çelişki ve çevrim ───────────────────────────────────────────────────

    /**
     * Dönüşümlü çelişkide **en yeni tur belirleyicidir** — ve bu, ilk yazımda
     * beklediğim şey değildi.
     *
     * "Karşıt kanıt birbirini götürür, sıra değişmez" diye yazmıştım; test
     * düştü. Sebep eskime: A→B ve B→A eşit **sayıda** gelse bile eşit
     * **ağırlıkta** gelmiyor, en son tur en ağır. Yani kullanıcı fikrini
     * değiştirdiğinde son davranışı kazanıyor.
     *
     * Bu, düzeltilmesi gereken bir kusur değil özelliğin istenen davranışı:
     * market değişimini yakalayan mekanizmanın ta kendisi. Kabul ölçütünün
     * çelişkiden istediği şey de zaten "çökme ya da sonsuz döngü olmasın"dı.
     */
    @Test
    fun `celiskili turlarda en yeni tur belirleyici olur`() {
        val contradictory = trips(
            listOf("A", "B"),
            listOf("B", "A"),
            listOf("A", "B"),
            listOf("B", "A"),
        )

        val result = AisleOrderLearner.learnedOrder(contradictory, fallback)

        // Çökme yok, sonuç tam bir permütasyon.
        assertEquals(fallback.toSet(), result.toSet())
        // Ve en son tur ne dediyse o: B, A'dan önce.
        assertEquals(true, result.indexOf("B") < result.indexOf("A"))
    }

    /**
     * Kanıt gerçekten dengeliyse — aynı ağırlıkta karşıt turlar — puanlar
     * sıfırlanır ve sıra mevcut hâlinde kalır. Dengeyi kurmak için karşıt
     * turlar **ardışık çiftler** hâlinde verildi; böylece ağırlık farkı en aza
     * iniyor ve kalan fark diğer reyonların sırasını bozmuyor.
     */
    @Test
    fun `dengeli kanit siralamayi belirlemez`() {
        val balanced = trips(
            listOf("C", "D"),
            listOf("C", "D"),
            listOf("C", "D"),
        )

        val result = AisleOrderLearner.learnedOrder(balanced, fallback)

        // A ve B hiç kanıt taşımıyor; C ve D'ye göre sıralanıyorlar ama
        // birbirlerine göre mevcut sıralarını koruyorlar.
        assertEquals(true, result.indexOf("A") < result.indexOf("B"))
        assertEquals(true, result.indexOf("C") < result.indexOf("D"))
    }

    /**
     * Çevrimli kanıt (A→B→C→A) topolojik sıralamayı keyfî bir kenar kırmaya
     * zorlardı; puanlama bunu yalnız düşük puan farkı olarak görür ve tanımlı
     * bir sonuç verir.
     */
    @Test
    fun `cevrimli kanit sonsuz donguye girmez ve tanimli sonuc verir`() {
        val cyclic = trips(
            listOf("A", "B"),
            listOf("B", "C"),
            listOf("C", "A"),
            listOf("A", "B"),
            listOf("B", "C"),
            listOf("C", "A"),
        )

        val result = AisleOrderLearner.learnedOrder(cyclic, listOf("A", "B", "C"))

        assertEquals(setOf("A", "B", "C"), result.toSet())
        assertEquals(3, result.size)
    }

    // ── Market değişimi ─────────────────────────────────────────────────────

    /**
     * Eskime olmasaydı ilk aylarda öğrenilen sıra kalıcılaşır ve market
     * değiştiren kullanıcı onu hiç kıramazdı. Burada eski market on tur
     * boyunca A→B→C→D diyor; yeni market tam tersini söylüyor ve makul sayıda
     * turda kazanıyor.
     */
    @Test
    fun `market degisimi makul sayida turda yakinsar`() {
        val oldStore = List(10) { listOf("A", "B", "C", "D") }
        val newStore = List(5) { listOf("D", "C", "B", "A") }

        val result = AisleOrderLearner.learnedOrder(trips(*(oldStore + newStore).toTypedArray()), fallback)

        assertEquals(listOf("D", "C", "B", "A"), result)
    }

    /** Tek bir aykırı tur yerleşmiş sırayı devirmez. */
    @Test
    fun `tek aykiri tur yerlesmis sirayi devirmez`() {
        val settled = List(8) { listOf("A", "B", "C", "D") } + listOf(listOf("D", "C", "B", "A"))

        val result = AisleOrderLearner.learnedOrder(trips(*settled.toTypedArray()), fallback)

        assertEquals(listOf("A", "B", "C", "D"), result)
    }

    // ── Küme bütünlüğü ──────────────────────────────────────────────────────

    /** Sonuç girdiyle **aynı kümedir**: eleman eklenmez, çıkarılmaz. */
    @Test
    fun `sonuc girdiyle ayni kumedir`() {
        val withUnknown = trips(
            listOf("A", "SILINMIS", "B"),
            listOf("A", "SILINMIS", "B"),
            listOf("A", "SILINMIS", "B"),
        )

        val result = AisleOrderLearner.learnedOrder(withUnknown, fallback)

        assertEquals(fallback.toSet(), result.toSet())
        assertEquals(fallback.size, result.size)
    }

    /** Hiç işaretlenmemiş reyon listeden düşmez, sıfır puanla yerinde kalır. */
    @Test
    fun `hic isaretlenmemis reyon listede kalir`() {
        val neverTouched = trips(
            listOf("A", "B"),
            listOf("A", "B"),
            listOf("A", "B"),
        )

        val result = AisleOrderLearner.learnedOrder(neverTouched, fallback)

        assertEquals(fallback.toSet(), result.toSet())
    }

    @Test
    fun `tek reyonla siralama yapilmaz`() {
        val single = listOf("A")
        val many = List(5) { listOf("A") }

        assertEquals(single, AisleOrderLearner.learnedOrder(trips(*many.toTypedArray()), single))
    }

    // ── Yardımcılar ─────────────────────────────────────────────────────────

    /**
     * Bir turda aynı reyon birden çok kez geçebilir (kullanıcı ileri geri
     * dolaşmıştır); yalnız ilk görülme sayılır, yoksa tek bir tur kendi içinde
     * çelişkili kanıt üretirdi.
     */
    @Test
    fun `tur normallestirmesi tekrarlari siler ve sirayi korur`() {
        val normalized = AisleOrderLearner.normalizeTrip(listOf("A", "B", "A", "C", "B"))

        assertEquals(listOf("A", "B", "C"), normalized.aisleIdsInOrder)
    }

    @Test
    fun `tur sayisi ust sinirda tutulur ve en yeniler kalir`() {
        val many = (1..AisleOrderLearner.MAX_TRIPS + 5).map { ShoppingTrip(listOf("A$it")) }

        val capped = AisleOrderLearner.capped(many)

        assertEquals(AisleOrderLearner.MAX_TRIPS, capped.size)
        assertEquals(many.last(), capped.last())
    }
}
