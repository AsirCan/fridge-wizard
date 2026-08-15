package com.fridgewizard.backend.recognition

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ham model adının kanonik kimliğe eşlenmesi (issue #3).
 *
 * Buradaki her satır gerçek bir kayma senaryosudur: aynı malzemenin iki farklı
 * kimlikle kaydedilmesi, kullanıcının kilerinde iki ayrı "domates" satırı
 * demektir ve bunu ancak kullanıcı fark eder.
 */
class IngredientNormalizerTest {

    private fun tr(raw: String) = IngredientNormalizer.normalize(raw, "tr")
    private fun en(raw: String) = IngredientNormalizer.normalize(raw, "en")

    @Test
    fun `turkce ad kanonik kimlige eslenir`() {
        val result = tr("domates")!!

        assertEquals("ing-tomato", result.id)
        assertEquals("domates", result.displayName)
        assertEquals(IngredientCatalog.Category.VEGETABLE, result.category)
        assertTrue(result.isKnown)
    }

    @Test
    fun `ingilizce ad ayni kimlige eslenir`() {
        assertEquals(tr("domates")!!.id, en("tomato")!!.id)
    }

    @Test
    fun `gorunen ad istenen dilde doner`() {
        assertEquals("domates", tr("tomato")!!.displayName)
        assertEquals("tomato", en("domates")!!.displayName)
    }

    @Test
    fun `ham ad korunur`() {
        // Kullanıcı "modelin ne dediğini" görebilmeli; kanonik ad onun yerine
        // geçmez.
        assertEquals("Domatesler", tr("Domatesler")!!.rawName)
    }

    // --- büyük/küçük harf ve aksan ---

    @Test
    fun `buyuk harf ve aksan farki eslesmeyi bozmaz`() {
        val ids = listOf("DOMATES", "Domates", "domates", "dOmAtEs").map { tr(it)!!.id }

        assertEquals(setOf("ing-tomato"), ids.toSet())
    }

    /**
     * Türkçe `I`/`İ`/`ı`/`i` dörtlüsü locale'e bağlı `lowercase()` ile farklı
     * sonuç verir; katlama bu yüzden elle yazıldı. "Ispanak" ve "ıspanak" aynı
     * şeydir.
     */
    @Test
    fun `turkce noktali noktasiz i ayrimi eslesmeyi bozmaz`() {
        val ids = listOf("ıspanak", "Ispanak", "İSPANAK", "ispanak").map { tr(it)!!.id }

        assertEquals(setOf("ing-spinach"), ids.toSet())
    }

    @Test
    fun `aksansiz yazim eslesir`() {
        assertEquals("ing-carrot", tr("havuc")!!.id)
        assertEquals("ing-onion", tr("sogan")!!.id)
        assertEquals("ing-strawberry", tr("cilek")!!.id)
    }

    // --- çoğul ---

    @Test
    fun `turkce cogul eki dusurulur`() {
        assertEquals("ing-tomato", tr("domatesler")!!.id)
        assertEquals("ing-apple", tr("elmalar")!!.id)
    }

    @Test
    fun `ingilizce cogul eki dusurulur`() {
        assertEquals("ing-tomato", en("tomatoes")!!.id)
        assertEquals("ing-egg", en("eggs")!!.id)
        assertEquals("ing-olive", en("olives")!!.id)
        assertEquals("ing-cherry", en("cherries")!!.id)
    }

    /**
     * "cress" çoğul değildir; `-s` düşürülürse "cres" olur ve eşleşme kaybolur.
     */
    @Test
    fun `cift s ile biten ad cogul sayilmaz`() {
        assertEquals("ing-cress", en("cress")!!.id)
    }

    // --- niteleyiciler ---

    @Test
    fun `niteleyici dusurulerek eslesir`() {
        assertEquals("ing-tomato", tr("kırmızı domates")!!.id)
        assertEquals("ing-apple", tr("büyük yeşil elma")!!.id)
        assertEquals("ing-tomato", en("cherry tomatoes")!!.id)
    }

    @Test
    fun `miktar ve birim onekleri eslesmeyi bozmaz`() {
        assertEquals("ing-tomato", tr("2 adet domates")!!.id)
        assertEquals("ing-milk", tr("1 kutu süt")!!.id)
    }

    /**
     * Kritik: "taze soğan" ve "kuru fasulye" katalogda **kendi başlarına**
     * malzemedir. Niteleyici düşürme önce tam eşleşmeyi denemezse ikisi de
     * yanlış malzemeye düşer.
     */
    @Test
    fun `niteleyici iceren gercek malzeme adlari korunur`() {
        assertEquals("ing-spring-onion", tr("taze soğan")!!.id)
        assertEquals("ing-white-bean", tr("kuru fasulye")!!.id)
        assertEquals("ing-green-bean", tr("taze fasulye")!!.id)
    }

    /** "bal kabağı" bir kabak değildir; en uzun eşleşme önce denenmeli. */
    @Test
    fun `en uzun eslesme tercih edilir`() {
        assertEquals("ing-pumpkin", tr("bal kabağı")!!.id)
        assertEquals("ing-zucchini", tr("kabak")!!.id)
    }

    @Test
    fun `es anlamlilar ayni kimlige gider`() {
        assertEquals("ing-eggplant", en("aubergine")!!.id)
        assertEquals("ing-arugula", en("rocket")!!.id)
        assertEquals("ing-white-cheese", en("feta")!!.id)
        assertEquals("ing-cucumber", tr("hıyar")!!.id)
    }

    // --- katalog dışı ---

    @Test
    fun `katalog disi ad reddedilmez`() {
        val result = tr("dragon meyvesi")!!

        assertTrue("bilinmeyen kimlik oneki tasimali", result.id.startsWith(IngredientNormalizer.UNKNOWN_ID_PREFIX))
        assertEquals(IngredientCatalog.Category.OTHER, result.category)
        assertFalse(result.isKnown)
        assertEquals("dragon meyvesi", result.displayName)
    }

    @Test
    fun `katalog disi kimlik kararlidir`() {
        // Aynı malzeme iki farklı yazımla gelse de tek kimliğe düşmeli;
        // aksi halde bilinmeyen malzemeler kilerde çoğalır.
        assertEquals(tr("Dragon Meyvesi")!!.id, tr("dragon meyvesi")!!.id)
    }

    @Test
    fun `katalog disi kimlik katalog kimligiyle cakismaz`() {
        val unknown = tr("zzz bilinmeyen")!!
        assertTrue(unknown.id.startsWith("ing-x-"))
        assertTrue(IngredientCatalog.entries.none { it.id == unknown.id })
    }

    // --- reddedilenler ---

    @Test
    fun `bos ad reddedilir`() {
        assertNull(tr(""))
        assertNull(tr("   "))
        assertNull(tr("!!!"))
    }

    @Test
    fun `asiri uzun ad reddedilir`() {
        assertNull(tr("domates ".repeat(20)))
    }

    // --- katlama ---

    @Test
    fun `katlama noktalama ve fazla bosluk temizler`() {
        assertEquals("domates salatalik", IngredientNormalizer.fold("  Domates,   Salatalık!  "))
    }
}
