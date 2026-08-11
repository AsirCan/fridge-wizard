package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.domain.model.Ingredient
import com.fridgewizard.app.domain.model.IngredientSource
import com.fridgewizard.app.domain.model.PendingRecipeInput
import com.fridgewizard.shared.contract.RecipeRequestLimits
import com.fridgewizard.shared.measurement.MeasurementUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Kayıtlı durumun tel biçimi (issue #16, ADR-0014).
 *
 * Buradaki testlerin ortak derdi tek: kayıtlı durum **güvenilmez girdidir**.
 * Kullanıcı uygulamaya haftalar sonra dönebilir, arada sürüm yükselmiş
 * olabilir; okunamayan bir Bundle kullanıcıyı açılışta çöken bir uygulamaya
 * değil, boş bir forma düşürmelidir.
 */
class SavedStateCodecTest {

    @Test
    fun `malzeme listesi tum alanlariyla gidip geri gelir`() {
        val ingredients = listOf(
            Ingredient(
                id = "ing-1",
                name = "domates",
                quantity = 2.5,
                unit = MeasurementUnit.KILOGRAM,
                source = IngredientSource.IMAGE,
                confidence = 0.42,
                userVerified = false,
            ),
            Ingredient(id = "ing-2", name = "tuz"),
        )

        val restored = SavedStateCodec.decodeIngredients(SavedStateCodec.encodeIngredients(ingredients))

        assertEquals(ingredients, restored)
    }

    @Test
    fun `tarif girdisi gidip geri gelir`() {
        val input = PendingRecipeInput(
            ingredients = listOf(Ingredient(id = "ing-1", name = "yumurta", quantity = 3.0, unit = MeasurementUnit.PIECE)),
            servings = 4,
            maxTimeMinutes = 45,
        )

        assertEquals(input, SavedStateCodec.decodePendingInput(SavedStateCodec.encodePendingInput(input)))
    }

    @Test
    fun `bozuk kayit cokme yerine bos deger dondurur`() {
        assertEquals(emptyList<Ingredient>(), SavedStateCodec.decodeIngredients("{bu json degil"))
        assertEquals(emptyList<Ingredient>(), SavedStateCodec.decodeIngredients(""))
        assertEquals(emptyList<Ingredient>(), SavedStateCodec.decodeIngredients(null))
        assertNull(SavedStateCodec.decodePendingInput("{bu json degil"))
        assertNull(SavedStateCodec.decodePendingInput(null))
        assertEquals(emptySet<String>(), SavedStateCodec.decodeStringSet("[eksik"))
    }

    /**
     * Enum sabiti yeniden adlandırılırsa, eski Bundle'ı okuyan yeni sürüm
     * çökmemeli. Birim çözülemezse "birimsiz" kalır — kullanıcı miktarı görür
     * ve düzeltebilir; çöken bir uygulamada düzeltecek bir şey yoktur.
     */
    @Test
    fun `taninmayan enum adi varsayilana duser`() {
        val raw = """[{"id":"ing-1","name":"domates","unit":"PARSEK","source":"KUANTUM"}]"""

        val restored = SavedStateCodec.decodeIngredients(raw).single()

        assertNull(restored.unit)
        assertEquals(IngredientSource.USER, restored.source)
        assertEquals("domates", restored.name)
    }

    /** Eski sürümden gelen fazladan alan yeni sürümü kırmamalı. */
    @Test
    fun `bilinmeyen alan yok sayilir`() {
        val raw = """[{"id":"ing-1","name":"domates","gelecekteki_alan":true}]"""

        assertEquals("domates", SavedStateCodec.decodeIngredients(raw).single().name)
    }

    /**
     * Bundle bütçesi. Süreç sınırından geçen durumun tamamı ~1 MB'lık ortak bir
     * Binder işlemine sığmak zorundadır; aşılırsa uygulama
     * `TransactionTooLargeException` ile **çöker** ve bu, yalnız listesini uç
     * noktaya kadar doldurmuş kullanıcıda görülür. En kötü hâl burada ölçülür:
     * kontratın izin verdiği en çok malzeme, en uzun adlarla.
     */
    @Test
    fun `en kotu durumda kayit boyutu butcede kalir`() {
        val worstCase = (1..RecipeRequestLimits.MAX_INGREDIENTS).map { index ->
            Ingredient(
                id = "ingredient-uuid-$index",
                name = "x".repeat(RecipeRequestLimits.MAX_INGREDIENT_NAME_LENGTH),
                quantity = 1234.5678,
                unit = MeasurementUnit.TABLESPOON,
                source = IngredientSource.IMAGE,
                confidence = 0.123456,
                userVerified = false,
            )
        }

        val sizeBytes = SavedStateCodec.encodeIngredients(worstCase).toByteArray().size

        assertTrue(
            "Kayıtlı malzeme listesi $sizeBytes bayt — bütçe $SIZE_BUDGET_BYTES bayt. " +
                "Alan eklendiyse ADR-0014 Karar 3 gözden geçirilmeli.",
            sizeBytes <= SIZE_BUDGET_BYTES,
        )
    }

    private companion object {
        /**
         * Binder sınırının çok altında, bilinçli olarak dar bir bütçe: ekranın
         * kendi kayıtlı durumu, aynı işlemi paylaşan pencere/görünüm hiyerarşisi
         * durumunun yanında **küçük** kalmalı.
         */
        const val SIZE_BUDGET_BYTES = 32 * 1024
    }
}
