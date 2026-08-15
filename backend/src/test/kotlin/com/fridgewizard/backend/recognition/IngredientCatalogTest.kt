package com.fridgewizard.backend.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Katalog bütünlüğü (issue #3).
 *
 * Katalog elle bakılan bir veri tablosu; buradaki kurallar gözden kaçan bir
 * satırın sessizce yanlış eşleşme üretmesini engelliyor. Kanonik kimlik
 * kullanıcının cihazındaki kilere ve kayıtlı tariflere yazılıyor — yanlış bir
 * satır sonradan düzeltilemez, yalnız taşınabilir.
 */
class IngredientCatalogTest {

    @Test
    fun `kimlikler benzersizdir`() {
        val duplicates = IngredientCatalog.entries
            .groupingBy { it.id }
            .eachCount()
            .filterValues { it > 1 }

        assertTrue("yinelenen kimlik: $duplicates", duplicates.isEmpty())
    }

    @Test
    fun `kimlikler ing oneki tasir`() {
        val invalid = IngredientCatalog.entries.filterNot { it.id.startsWith("ing-") }

        assertTrue("gecersiz kimlik bicimi: ${invalid.map { it.id }}", invalid.isEmpty())
    }

    /**
     * `ing-x-` bilinmeyen malzemelere ayrılmış. Katalogda bu önekle bir kimlik
     * olursa gerçek bir malzeme "bilinmeyen" gibi görünür.
     */
    @Test
    fun `kimlikler bilinmeyen onekiyle cakismaz`() {
        val clashing = IngredientCatalog.entries.filter { it.id.startsWith(IngredientNormalizer.UNKNOWN_ID_PREFIX) }

        assertTrue("ayrilmis onekle cakisan kimlik: ${clashing.map { it.id }}", clashing.isEmpty())
    }

    @Test
    fun `adlar bos degildir`() {
        val empty = IngredientCatalog.entries.filter { it.turkish.isBlank() || it.english.isBlank() }

        assertTrue("bos ad: ${empty.map { it.id }}", empty.isEmpty())
    }

    /**
     * İki farklı malzemenin aynı ada katlanması, ikisinden birinin hiçbir zaman
     * eşleşmemesi demektir. [IngredientNormalizer] bunu açılışta reddediyor;
     * bu test aynı kuralı okunur bir hata mesajıyla tekrarlıyor.
     */
    @Test
    fun `takma adlar tek bir kanonik kimlige gider`() {
        val byFolded = mutableMapOf<String, String>()
        val clashes = mutableListOf<String>()

        IngredientCatalog.entries.forEach { entry ->
            (listOf(entry.turkish, entry.english) + entry.aliases).forEach { alias ->
                val folded = IngredientNormalizer.fold(alias)
                val existing = byFolded.put(folded, entry.id)
                if (existing != null && existing != entry.id) {
                    clashes += "'$alias' -> $existing / ${entry.id}"
                }
            }
        }

        assertTrue("cakisan takma ad: $clashes", clashes.isEmpty())
    }

    @Test
    fun `kategori tel degerleri kararlidir`() {
        // İstemci bu değerlere göre gruplar ve ikon seçer; değişmesi sessiz bir
        // UI regresyonu üretir.
        assertEquals("vegetable", IngredientCatalog.Category.VEGETABLE.wireValue)
        assertEquals("dairy-eggs", IngredientCatalog.Category.DAIRY_EGGS.wireValue)
        assertEquals("meat-fish", IngredientCatalog.Category.MEAT_FISH.wireValue)
    }

    @Test
    fun `bilinmeyen kategori degeri other a duser`() {
        assertEquals(IngredientCatalog.Category.OTHER, IngredientCatalog.Category.fromWire("uydurma"))
        assertEquals(IngredientCatalog.Category.OTHER, IngredientCatalog.Category.fromWire(null))
        assertEquals(IngredientCatalog.Category.VEGETABLE, IngredientCatalog.Category.fromWire(" VEGETABLE "))
    }

    @Test
    fun `katalog anlamli bir kapsam tasir`() {
        // Sayı bir hedef değil, boş/bozuk bir kataloğa karşı alt sınır.
        assertTrue("katalog beklenenden kucuk: ${IngredientCatalog.entries.size}", IngredientCatalog.entries.size >= 100)
    }

    @Test
    fun `her kategoride en az bir malzeme var`() {
        val used = IngredientCatalog.entries.mapTo(mutableSetOf()) { it.category }
        val unused = IngredientCatalog.Category.entries.toSet() - used - IngredientCatalog.Category.OTHER

        // OTHER hariç: o, katalog dışı malzemelerin varsayılanı.
        assertTrue("kullanilmayan kategori: $unused", unused.isEmpty())
    }
}
