package com.fridgewizard.app.presentation.common

import com.fridgewizard.app.core.model.RecipeLanguage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RecipePlateTest {

    @Test
    fun `her kategori Turkce ve Ingilizce orneklerde dogru eslenir`() {
        val cases = listOf(
            Triple("Mercimek çorbası", RecipeLanguage.TURKISH, RecipePlate.SOUP),
            Triple("Roasted tomato soup", RecipeLanguage.ENGLISH, RecipePlate.SOUP),
            Triple("Çikolatalı kek", RecipeLanguage.TURKISH, RecipePlate.DESSERT),
            Triple("Fırın sütlaç", RecipeLanguage.TURKISH, RecipePlate.DESSERT),
            Triple("Vanilyalı muhallebi", RecipeLanguage.TURKISH, RecipePlate.DESSERT),
            Triple("Tarçınlı kurabiye", RecipeLanguage.TURKISH, RecipePlate.DESSERT),
            Triple("Sütlü tatlı", RecipeLanguage.TURKISH, RecipePlate.DESSERT),
            Triple("Chocolate cake", RecipeLanguage.ENGLISH, RecipePlate.DESSERT),
            Triple("Oatmeal cookie", RecipeLanguage.ENGLISH, RecipePlate.DESSERT),
            Triple("Rice pudding", RecipeLanguage.ENGLISH, RecipePlate.DESSERT),
            Triple("Berry dessert", RecipeLanguage.ENGLISH, RecipePlate.DESSERT),
            Triple("Çoban salatası", RecipeLanguage.TURKISH, RecipePlate.SALAD),
            Triple("Mediterranean salad", RecipeLanguage.ENGLISH, RecipePlate.SALAD),
            Triple("Fesleğenli makarna", RecipeLanguage.TURKISH, RecipePlate.PASTA),
            Triple("Cevizli erişte", RecipeLanguage.TURKISH, RecipePlate.PASTA),
            Triple("Kayseri mantısı", RecipeLanguage.TURKISH, RecipePlate.PASTA),
            Triple("Spaghetti marinara", RecipeLanguage.ENGLISH, RecipePlate.PASTA),
            Triple("Stir-fry noodles", RecipeLanguage.ENGLISH, RecipePlate.PASTA),
            Triple("Şehriyeli pilav", RecipeLanguage.TURKISH, RecipePlate.RICE),
            Triple("Sebzeli bulgur pilavı", RecipeLanguage.TURKISH, RecipePlate.RICE),
            Triple("Mushroom risotto", RecipeLanguage.ENGLISH, RecipePlate.RICE),
            Triple("Vegetable fried rice", RecipeLanguage.ENGLISH, RecipePlate.RICE),
            Triple("Acılı menemen", RecipeLanguage.TURKISH, RecipePlate.EGG),
            Triple("Peynirli omlet", RecipeLanguage.TURKISH, RecipePlate.EGG),
            Triple("Yumurtalı ıspanak", RecipeLanguage.TURKISH, RecipePlate.EGG),
            Triple("Scrambled eggs", RecipeLanguage.ENGLISH, RecipePlate.EGG),
            Triple("Cheese omelet", RecipeLanguage.ENGLISH, RecipePlate.EGG),
            Triple("Spinach frittata", RecipeLanguage.ENGLISH, RecipePlate.EGG),
            Triple("Spicy shakshuka", RecipeLanguage.ENGLISH, RecipePlate.EGG),
            Triple("Zeytinyağlı enginar", RecipeLanguage.TURKISH, RecipePlate.VEGETABLE),
            Triple("Taze fasulye", RecipeLanguage.TURKISH, RecipePlate.VEGETABLE),
            Triple("Etli bamya", RecipeLanguage.TURKISH, RecipePlate.VEGETABLE),
            Triple("Biber dolması", RecipeLanguage.TURKISH, RecipePlate.VEGETABLE),
            Triple("Yaprak sarma", RecipeLanguage.TURKISH, RecipePlate.VEGETABLE),
            Triple("Roasted vegetables", RecipeLanguage.ENGLISH, RecipePlate.VEGETABLE),
            Triple("White beans in tomato sauce", RecipeLanguage.ENGLISH, RecipePlate.VEGETABLE),
            Triple("Sebzeli güveç", RecipeLanguage.TURKISH, RecipePlate.STEW),
            Triple("Dana yahni", RecipeLanguage.TURKISH, RecipePlate.STEW),
            Triple("Saç kavurma", RecipeLanguage.TURKISH, RecipePlate.STEW),
            Triple("Tencere kebabı", RecipeLanguage.TURKISH, RecipePlate.STEW),
            Triple("Beef stew", RecipeLanguage.ENGLISH, RecipePlate.STEW),
            Triple("Potato casserole", RecipeLanguage.ENGLISH, RecipePlate.STEW),
            Triple("Chickpea curry", RecipeLanguage.ENGLISH, RecipePlate.STEW),
        )

        cases.forEach { (title, language, expected) ->
            assertEquals(
                "Başlık '$title' ($language) için beklenen $expected",
                expected,
                recipePlateFor(title = title, language = language, stableKey = "key-1"),
            )
        }
    }

    @Test
    fun `pasta kelimesi Turkcede DESSERT Ingilizcede PASTA doner`() {
        assertEquals(
            RecipePlate.DESSERT,
            recipePlateFor("Çilekli pasta", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.PASTA,
            recipePlateFor("Creamy garlic pasta", RecipeLanguage.ENGLISH, "rcp-1"),
        )
    }

    @Test
    fun `Turkce buyuk kucuk harf ve I-i donusumleri dogru calisir`() {
        assertEquals(
            RecipePlate.SOUP,
            recipePlateFor("MERCİMEK ÇORBASI", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.EGG,
            recipePlateFor("ISPANAKLI YUMURTALI KAVURMA", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.RICE,
            recipePlateFor("PİRİNÇ PİLAVI", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SOUP,
            recipePlateFor("ÇORBA", RecipeLanguage.TURKISH, "rcp-1"),
        )
    }

    @Test
    fun `oncelik sirasi belirsiz basliklarda dogru kategoriyi secer`() {
        assertEquals(
            RecipePlate.SOUP,
            recipePlateFor("Domates çorbası", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SOUP,
            recipePlateFor("Erişteli çorba", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.DESSERT,
            recipePlateFor("Pirinçli sütlaç tatlısı", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SALAD,
            recipePlateFor("Yumurtalı salata", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SALAD,
            recipePlateFor("Makarna salatası", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.PASTA,
            recipePlateFor("Yumurtalı erişte", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.RICE,
            recipePlateFor("Yumurtalı pilav", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.EGG,
            recipePlateFor("Sebzeli menemen", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.VEGETABLE,
            recipePlateFor("Fasulye güveci", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.STEW,
            recipePlateFor("Kekikli tavuk güveç", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.STEW,
            recipePlateFor("Eggplant stew", RecipeLanguage.ENGLISH, "rcp-1"),
        )
    }

    @Test
    fun `eslesmeyen basliklarda ayni stableKey deterministiktir ve yalniz STEW veya VEGETABLE doner`() {
        val unmatchedTitle = "Izgara levrek"
        val allowed = setOf(RecipePlate.STEW, RecipePlate.VEGETABLE)

        val keys = (0 until 50).map { "recipe-id-$it" } + listOf("", "a", "rcp-min-int")
        val results = keys.map { key ->
            val first = recipePlateFor(unmatchedTitle, RecipeLanguage.TURKISH, key)
            val second = recipePlateFor(unmatchedTitle, RecipeLanguage.TURKISH, key)
            assertEquals("Anahtar '$key' için sonuç kararlı olmalı", first, second)
            assertTrue("Eşleşmeyen sonuç yalnız STEW/VEGETABLE olmalı: $first", first in allowed)
            first
        }.toSet()

        assertEquals("Farklı anahtarlarla her iki yedek tabak da üretilmeli", allowed, results)
    }

    @Test
    fun `salatalik iceren ama salata gecmeyen basliklar SALAD donmez`() {
        val nonSalads = listOf(
            "Salatalıklı yoğurt",
            "Salatalık turşusu",
            "Salatalığı bol cacık",
        )
        nonSalads.forEach { title ->
            val plate = recipePlateFor(title, RecipeLanguage.TURKISH, "rcp-1")
            assertNotEquals("Başlık '$title' SALAD olmamalı", RecipePlate.SALAD, plate)
        }

        assertEquals(
            RecipePlate.SALAD,
            recipePlateFor("Salatalık salatası", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SALAD,
            recipePlateFor("Salatalıklı çoban salatası", RecipeLanguage.TURKISH, "rcp-1"),
        )
    }

    @Test
    fun `tatli sifat tamlamalarinda DESSERT donmez gercek tatlilarda DESSERT doner`() {
        val savoryTitles = listOf(
            "Tatlı patates püresi",
            "Acı tatlı soslu tavuk",
            "Tatlı ekşi soslu tavuk",
            "Taze kekiği soslu tavuk",
            "Keşkek",
        )
        savoryTitles.forEach { title ->
            val plate = recipePlateFor(title, RecipeLanguage.TURKISH, "rcp-1")
            assertNotEquals("Başlık '$title' DESSERT olmamalı", RecipePlate.DESSERT, plate)
        }

        assertEquals(
            RecipePlate.VEGETABLE,
            recipePlateFor("Tatlı biber dolması", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SALAD,
            recipePlateFor("Tatlı patates salatası", RecipeLanguage.TURKISH, "rcp-1"),
        )

        val dessertTitles = listOf(
            "Ayva tatlısı",
            "Fırında kabak tatlısı (cevizli)",
            "Sütlü tatlı",
            "Haşhaşlı revani",
            "Fıstıklı baklava",
            "İrmik helvası",
            "Çikolatalı puding",
        )
        dessertTitles.forEach { title ->
            assertEquals(
                "Başlık '$title' DESSERT olmalı",
                RecipePlate.DESSERT,
                recipePlateFor(title, RecipeLanguage.TURKISH, "rcp-1"),
            )
        }
    }

    @Test
    fun `Ingilizce kelimeler kelime siniriyla eslenir Turkce ek toleransi bozulmaz`() {
        val falsePositiveRice = listOf(
            "Low price dinner",
            "Licorice glazed chicken",
        )
        falsePositiveRice.forEach { title ->
            val plate = recipePlateFor(title, RecipeLanguage.ENGLISH, "rcp-1")
            assertNotEquals("Başlık '$title' RICE olmamalı", RecipePlate.RICE, plate)
        }

        assertEquals(
            RecipePlate.RICE,
            recipePlateFor("Garlic rice bowl", RecipeLanguage.ENGLISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.SOUP,
            recipePlateFor("Domates çorbası", RecipeLanguage.TURKISH, "rcp-1"),
        )
        assertEquals(
            RecipePlate.RICE,
            recipePlateFor("Şehriyeli pirinç pilavı", RecipeLanguage.TURKISH, "rcp-1"),
        )
    }
}
