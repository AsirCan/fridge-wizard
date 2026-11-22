package com.fridgewizard.app.presentation.common

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.R
import com.fridgewizard.app.core.model.Cuisines
import com.fridgewizard.app.core.model.RecipeIngredient
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * Paylaşım kartındaki mutfak pili ve malzeme satırının yerelleştirmesi (issue #239).
 *
 * Kart Canvas ile çizildiği için metinler semantik ağacına düşmez; bu yüzden
 * test edilen şey metni üreten saf fonksiyonların kendisidir.
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34], qualifiers = "tr")
class RecipeCardBitmapGeneratorLocaleTest {

    /** Qualifier değişiminden sonra güncel yapılandırmayı taşıyan kaynaklar. */
    private fun resources(qualifiers: String): Resources {
        RuntimeEnvironment.setQualifiers(qualifiers)
        return ApplicationProvider.getApplicationContext<android.content.Context>().resources
    }

    private fun ingredient(
        name: String = "Zeytinyağı",
        quantity: Double?,
        unit: MeasurementUnit?,
    ) = RecipeIngredient(id = "ing-1", name = name, quantity = quantity, unit = unit)

    @Test
    fun `TR locale miktari virgullu ve birimi kaynaktan yazar`() {
        val res = resources("tr")
        val text = RecipeCardBitmapGenerator.formatIngredient(
            res,
            ingredient(name = "Zeytinyağı", quantity = 1.5, unit = MeasurementUnit.TABLESPOON),
        )

        assertEquals("Zeytinyağı — 1,5 yemek kaşığı", text)
        assertFalse("Ham enum adı ekrana sızmamalı", text.contains("tablespoon", ignoreCase = true))
        assertFalse("Ondalık ayırıcı TR'de virgüldür", text.contains("1.5"))
    }

    @Test
    fun `EN locale miktari noktali ve birimi kaynaktan yazar`() {
        val res = resources("en")
        val text = RecipeCardBitmapGenerator.formatIngredient(
            res,
            ingredient(name = "Olive oil", quantity = 1.5, unit = MeasurementUnit.TABLESPOON),
        )

        assertEquals("Olive oil — 1.5 tbsp", text)
        assertFalse("Ham enum adı ekrana sızmamalı", text.contains("tablespoon", ignoreCase = true))

        val pieceText = RecipeCardBitmapGenerator.formatIngredient(
            res,
            ingredient(name = "Egg", quantity = 2.0, unit = MeasurementUnit.PIECE),
        )
        assertEquals("Egg — 2 piece", pieceText)
    }

    @Test
    fun `tam sayi miktarda ondalik gosterilmez`() {
        val res = resources("tr")
        val text = RecipeCardBitmapGenerator.formatIngredient(
            res,
            ingredient(name = "Yumurta", quantity = 2.0, unit = MeasurementUnit.PIECE),
        )

        assertTrue("2.0 → 2 olmalı, çıktı: $text", text.endsWith(" — 2 adet"))
        assertFalse(text.contains("2,0"))
        assertFalse(text.contains("2.0"))
    }

    @Test
    fun `birim yoksa yalnizca miktar yazilir`() {
        val res = resources("tr")
        val text = RecipeCardBitmapGenerator.formatIngredient(
            res,
            ingredient(name = "Tuz", quantity = 1.5, unit = null),
        )

        assertEquals("Tuz — 1,5", text)
    }

    @Test
    fun `mutfak pili kanonik anahtar yerine yerellesmis etiketi kullanir`() {
        val trRes = resources("tr")
        assertEquals(
            "🍳 Türk",
            RecipeCardBitmapGenerator.cuisinePill(trRes, Cuisines.TURKISH),
        )
        assertFalse(
            RecipeCardBitmapGenerator.cuisinePill(trRes, Cuisines.TURKISH)
                .contains(Cuisines.TURKISH, ignoreCase = true),
        )

        val enRes = resources("en")
        assertEquals(
            "🍳 Turkish",
            RecipeCardBitmapGenerator.cuisinePill(enRes, Cuisines.TURKISH),
        )
    }

    @Test
    fun `bilinmeyen mutfak degeri aynen gosterilir`() {
        val res = resources("tr")
        assertEquals("🍳 fusion", RecipeCardBitmapGenerator.cuisinePill(res, "fusion"))
    }

    @Test
    fun `cuisineLabelRes bilinen degerleri kaynaklara esler ve bilinmeyende null doner`() {
        assertEquals(R.string.cuisine_turkish, cuisineLabelRes(Cuisines.TURKISH))
        assertEquals(R.string.cuisine_italian, cuisineLabelRes(Cuisines.ITALIAN))
        assertEquals(R.string.cuisine_black_sea, cuisineLabelRes(Cuisines.BLACK_SEA))
        assertEquals(R.string.cuisine_south_african, cuisineLabelRes(Cuisines.SOUTH_AFRICAN))
        assertNull(cuisineLabelRes("fusion"))
        assertNull(cuisineLabelRes(""))
    }
}
