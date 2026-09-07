package com.fridgewizard.app.core.model

import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** İçe aktarılan malzeme satırlarının ayrıştırılması (issue #150, ADR-0023). */
class ImportedIngredientParserTest {

    @Test
    fun `miktar birim ve ad ayrilir`() {
        val parsed = ImportedIngredientParser.parse("2 su bardağı un")

        assertEquals(2.0, parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.CUP, parsed.unit)
        assertEquals("un", parsed.name)
        assertEquals("2 su bardağı un", parsed.raw)
        assertFalse(parsed.needsReview)
    }

    @Test
    fun `tek sozcuklu birimler taniniyor`() {
        val cases = mapOf(
            "1 kg domates" to (1.0 to MeasurementUnit.KILOGRAM),
            "250 g tereyağı" to (250.0 to MeasurementUnit.GRAM),
            "3 adet yumurta" to (3.0 to MeasurementUnit.PIECE),
            "2 diş sarımsak" to (2.0 to MeasurementUnit.CLOVE),
            "1 demet maydanoz" to (1.0 to MeasurementUnit.BUNCH),
            "2 tbsp olive oil" to (2.0 to MeasurementUnit.TABLESPOON),
            "1 cup flour" to (1.0 to MeasurementUnit.CUP),
        )

        cases.forEach { (line, expected) ->
            val parsed = ImportedIngredientParser.parse(line)
            assertEquals("$line miktarı", expected.first, parsed.quantity!!, 0.0001)
            assertEquals("$line birimi", expected.second, parsed.unit)
        }
    }

    /**
     * İki sözcüklü birim, tek sözcüklü adaydan **önce** denenmeli: "yemek"
     * hiçbir birimle eşleşmez ama "kaşığı" da eşleşmez; sıra ters olsaydı
     * "yemek kaşığı" hiç denenmeden ad'a düşerdi.
     */
    @Test
    fun `iki sozcuklu birimler tek sozcuklu adaydan once deneniyor`() {
        val parsed = ImportedIngredientParser.parse("3 yemek kaşığı zeytinyağı")

        assertEquals(3.0, parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.TABLESPOON, parsed.unit)
        assertEquals("zeytinyağı", parsed.name)
    }

    @Test
    fun `ondalik ayirac olarak virgul ve nokta kabul ediliyor`() {
        assertEquals(1.5, ImportedIngredientParser.parse("1,5 kg un").quantity!!, 0.0001)
        assertEquals(1.5, ImportedIngredientParser.parse("1.5 kg un").quantity!!, 0.0001)
    }

    @Test
    fun `kesirler okunuyor`() {
        assertEquals(0.5, ImportedIngredientParser.parse("1/2 çay kaşığı tuz").quantity!!, 0.0001)
        assertEquals(0.5, ImportedIngredientParser.parse("½ çay kaşığı tuz").quantity!!, 0.0001)
        assertEquals(0.75, ImportedIngredientParser.parse("¾ cup sugar").quantity!!, 0.0001)
    }

    @Test
    fun `karisik kesir hem ayri hem bitisik yazimda okunuyor`() {
        assertEquals(1.5, ImportedIngredientParser.parse("1 1/2 su bardağı süt").quantity!!, 0.0001)
        assertEquals(1.5, ImportedIngredientParser.parse("1½ su bardağı süt").quantity!!, 0.0001)

        // Birim, kesir iki sözcük tükettikten sonra da doğru bulunmalı.
        assertEquals(
            MeasurementUnit.CUP,
            ImportedIngredientParser.parse("1 1/2 su bardağı süt").unit,
        )
        assertEquals("süt", ImportedIngredientParser.parse("1 1/2 su bardağı süt").name)
    }

    /**
     * Miktarsız satır bir kusur değil: "tuz" geçerli bir malzeme satırıdır.
     * Ham satır ada düşer, hiçbir şey kaybolmaz.
     */
    @Test
    fun `miktarsiz satir oldugu gibi ada dusuyor`() {
        val parsed = ImportedIngredientParser.parse("tuz")

        assertNull(parsed.quantity)
        assertNull(parsed.unit)
        assertEquals("tuz", parsed.name)
        assertTrue(parsed.needsReview)
    }

    /**
     * Kanonik olmayan birim **uydurulmuyor**. "tutam" bir ölçü birimi ama
     * bizim tablomuzda yok; `PIECE` varsaymak kullanıcıya yanlış bir kesinlik
     * satmak olurdu.
     */
    @Test
    fun `bilinmeyen birim ada dahil ediliyor uydurulmuyor`() {
        val parsed = ImportedIngredientParser.parse("1 tutam tuz")

        assertEquals(1.0, parsed.quantity!!, 0.0001)
        assertNull("bilinmeyen birim null kalmalı", parsed.unit)
        assertEquals("tutam tuz", parsed.name)
        assertTrue(parsed.needsReview)
    }

    /**
     * Parantez içindeki ikinci ölçü ada dahil edilir. Birleştirmeye çalışmak,
     * hangi ölçünün asıl olduğuna dair bir karar gerektirirdi ve o karar
     * yanlış olduğunda kullanıcı fark edemezdi.
     */
    @Test
    fun `yalniz bastaki miktar okunuyor`() {
        val parsed = ImportedIngredientParser.parse("2 su bardağı un (250 g)")

        assertEquals(2.0, parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.CUP, parsed.unit)
        assertEquals("un (250 g)", parsed.name)
    }

    /**
     * Kök yerelde küçültme Türkçe'yi (`SU BARDAĞI` → `su bardaği`), Türkçe
     * yerelde küçültme İngilizce'yi (`PIECE` → `pıece`) bozar. İkisi de
     * denendiği için iki dil de tanınıyor.
     */
    @Test
    fun `buyuk harfli birimler iki dilde de taniniyor`() {
        assertEquals(
            MeasurementUnit.CUP,
            ImportedIngredientParser.parse("2 SU BARDAĞI UN").unit,
        )
        assertEquals(
            MeasurementUnit.PIECE,
            ImportedIngredientParser.parse("3 PIECE EGG").unit,
        )
    }

    @Test
    fun `fazla bosluklar ve bos satir sorun cikarmiyor`() {
        val parsed = ImportedIngredientParser.parse("   2    kg   domates  ")

        assertEquals(2.0, parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.KILOGRAM, parsed.unit)
        assertEquals("domates", parsed.name)

        val empty = ImportedIngredientParser.parse("   ")
        assertEquals("", empty.name)
        assertNull(empty.quantity)
    }

    /**
     * Adsız satır ("2 adet") listede boş bir satır bırakırdı; ham satır ada
     * düşüyor.
     */
    @Test
    fun `adsiz satirda ham satir ada dusuyor`() {
        val parsed = ImportedIngredientParser.parse("2 adet")

        assertEquals(2.0, parsed.quantity!!, 0.0001)
        assertEquals(MeasurementUnit.PIECE, parsed.unit)
        assertEquals("2 adet", parsed.name)
    }

    /**
     * Anlamsız girdi bir istisna değil, miktarsız bir satır. Kullanıcı
     * önizlemede düzeltir.
     */
    @Test
    fun `sifira bolme ve gecersiz sayilar satiri kaybetmiyor`() {
        listOf("1/0 kg un", "0 kg un", "-2 kg un", "abc kg un").forEach { line ->
            val parsed = ImportedIngredientParser.parse(line)
            assertNull("'$line' için miktar okunmamalıydı", parsed.quantity)
            assertEquals("'$line' ham hâliyle korunmalı", line, parsed.name)
        }
    }

    /**
     * Kapsam dışı bırakılanlar sessizce yanlış ayrıştırılmamalı — **kaybolmamalı**
     * da. Aralık ve yazıyla miktar tanınmıyor; satır ham hâliyle geçiyor.
     */
    @Test
    fun `kapsam disi bicimler yanlis ayristirilmiyor`() {
        val range = ImportedIngredientParser.parse("2-3 adet soğan")
        assertNull("aralık miktar olarak okunmamalı", range.quantity)
        assertEquals("2-3 adet soğan", range.name)

        val written = ImportedIngredientParser.parse("iki yumurta")
        assertNull(written.quantity)
        assertEquals("iki yumurta", written.name)
    }
}
