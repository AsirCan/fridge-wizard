package com.fridgewizard.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Reyon modelinin kuralları (issue #154). */
class ShoppingAisleTest {

    private fun custom(name: String = "Dondurulmuş", ordering: Int = 10) = ShoppingAisle(
        id = ShoppingAisle.CUSTOM_ID_PREFIX + "dondurulmus",
        builtIn = null,
        customName = name,
        ordering = ordering,
    )

    /**
     * Yerleşik reyonun kimliği enum adının **aynısıdır**. Bu eşitlik #151'de
     * yazılmış `aisleOverride` değerlerinin veri göçü olmadan geçerli
     * kalmasını sağlıyor; kırılırsa yükseltmede sessiz veri kaybı olur.
     */
    @Test
    fun `yerlesik reyon kimligi enum adiyla ayni`() {
        val defaults = ShoppingAisle.defaults()

        assertEquals(GroceryAisle.entries.map { it.name }, defaults.map { it.id })
        assertEquals(GroceryAisle.entries.toList(), defaults.map { it.builtIn })
    }

    /** Kullanıcı reyonunun kimliği hiçbir enum adına benzemez. */
    @Test
    fun `kullanici reyonu kimligi enum adiyla cakismaz`() {
        val enumNames = GroceryAisle.entries.map { it.name }.toSet()

        assertFalse(custom().id in enumNames)
        assertTrue(custom().id.startsWith(ShoppingAisle.CUSTOM_ID_PREFIX))
    }

    @Test
    fun `yerlesik reyon silinemez kullanici reyonu silinebilir`() {
        val produce = ShoppingAisle.defaults().first { it.builtIn == GroceryAisle.PRODUCE }

        assertFalse(produce.isDeletable)
        assertTrue(produce.isBuiltIn)
        assertTrue(custom().isDeletable)
        assertFalse(custom().isBuiltIn)
    }

    /**
     * "Diğer" `ordering` ne olursa olsun sona iner. Sıralamayı yalnız
     * `ordering`'e bırakmak, onun yerini veriye bağlamak olurdu.
     */
    @Test
    fun `diger reyonu ordering ne olursa olsun sonda`() {
        val other = ShoppingAisle.defaults().first { it.builtIn == GroceryAisle.OTHER }
        val shuffled = listOf(
            other.copy(ordering = -100),
            custom(ordering = 5),
            ShoppingAisle.defaults().first { it.builtIn == GroceryAisle.PRODUCE }.copy(ordering = 3),
        )

        assertEquals(other.id, shuffled.inDisplayOrder().last().id)
    }

    @Test
    fun `diger reyonu tasinamaz digerleri tasinabilir`() {
        val other = ShoppingAisle.defaults().first { it.builtIn == GroceryAisle.OTHER }

        assertTrue(other.isCatchAll)
        assertFalse(other.isMovable)
        assertTrue(custom().isMovable)
    }

    /**
     * "Varsayılan adı kullan" yalnız yerleşik **ve** yeniden adlandırılmış
     * reyonda anlamlı.
     *
     * Kural burada test ediliyor çünkü ekranda edilemiyor: adlandırma
     * diyaloğundaki metin alanı Robolectric'te bileşimi boşa düşürmüyor
     * (TEST_LOG 5 Eylül 2026). Ekran yalnız bu bayrağı okur.
     */
    @Test
    fun `varsayilana donme yalniz adlandirilmis yerlesikte sunulur`() {
        val produce = ShoppingAisle.defaults().first { it.builtIn == GroceryAisle.PRODUCE }

        assertFalse("adı varsayılan olan yerleşikte sunulmaz", produce.canResetName)
        assertTrue(
            "adlandırılmış yerleşikte sunulur",
            produce.copy(customName = "Sebze-Meyve").canResetName,
        )
        assertFalse("kullanıcı reyonunun varsayılanı yoktur", custom().canResetName)
    }

    @Test
    fun `goruntuleme sirasi ordering sonra kimlik`() {
        val a = custom(ordering = 2).copy(id = "custom-a")
        val b = custom(ordering = 1).copy(id = "custom-b")
        val c = custom(ordering = 1).copy(id = "custom-c")

        assertEquals(
            listOf("custom-b", "custom-c", "custom-a"),
            listOf(a, b, c).inDisplayOrder().map { it.id },
        )
    }
}
