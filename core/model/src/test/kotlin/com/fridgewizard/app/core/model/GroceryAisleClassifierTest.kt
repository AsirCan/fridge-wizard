package com.fridgewizard.app.core.model

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Reyon sözlüğünün kuralları (issue #151).
 *
 * Testler tek tek malzeme saymaz — sözlük büyüdükçe böyle bir liste yalnız
 * kendini tekrar ederdi. Denetlenen şey **kuralların kendisi**: ifadenin
 * kelimeyi yenmesi, baş adın sonda olması, Türkçe çekim ve katlama.
 */
class GroceryAisleClassifierTest {

    @Test
    fun `bilinen malzeme kendi reyonuna dusr`() {
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("domates"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("süt"))
        assertEquals(GroceryAisle.BAKERY, GroceryAisleClassifier.classify("ekmek"))
        assertEquals(GroceryAisle.MEAT_FISH, GroceryAisleClassifier.classify("tavuk"))
        assertEquals(GroceryAisle.DRY_GOODS, GroceryAisleClassifier.classify("pirinç"))
        assertEquals(GroceryAisle.SPICES_SAUCES, GroceryAisleClassifier.classify("karabiber"))
    }

    @Test
    fun `bilinmeyen malzeme diger reyonuna dusr`() {
        assertEquals(GroceryAisle.OTHER, GroceryAisleClassifier.classify("bulaşık süngeri"))
        assertEquals(GroceryAisle.OTHER, GroceryAisleClassifier.classify(""))
        assertEquals(GroceryAisle.OTHER, GroceryAisleClassifier.classify("   "))
    }

    /**
     * Katlama arama ekranıyla aynı kuralı kullanır: aksansız yazan kullanıcı da
     * doğru reyonu görür, yoksa "sut" [GroceryAisle.OTHER]'a düşerdi.
     */
    @Test
    fun `aksansiz ve buyuk harfli yazim ayni reyonu verir`() {
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("SUT"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("Süt"))
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("ISPANAK"))
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("ıspanak"))
    }

    /** Türkçe ek alan biçimler ön ek kuralıyla köke bağlanır. */
    @Test
    fun `cekimli bicimler kokleriyle ayni reyona dusr`() {
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("domatesi"))
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("patatesler"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("peyniri"))
    }

    /** Ünsüz yumuşaması ön ekle görülmez; biçimler sözlükte ayrıca yazılı. */
    @Test
    fun `unsuz yumusamasi olan bicimler de eslesir`() {
        assertEquals(GroceryAisle.MEAT_FISH, GroceryAisleClassifier.classify("ton balığı"))
        assertEquals(GroceryAisle.BAKERY, GroceryAisleClassifier.classify("tost ekmeği"))
    }

    /**
     * Tamlamanın baş adı sondadır: "domates salçası" bir salçadır. Kural
     * soldan sağa işleseydi ilk kelime kazanır ve salça manava düşerdi.
     */
    @Test
    fun `bas ad sonda oldugu icin son kelime kazanir`() {
        assertEquals(GroceryAisle.SPICES_SAUCES, GroceryAisleClassifier.classify("domates salçası"))
        assertEquals(GroceryAisle.MEAT_FISH, GroceryAisleClassifier.classify("dana kıyma"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("keçi peyniri"))
    }

    /** Çok kelimeli ifade, içindeki tek kelimelik anahtarı yener. */
    @Test
    fun `ifade tek kelimelik anahtari yener`() {
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("taze fasulye"))
        assertEquals(GroceryAisle.DRY_GOODS, GroceryAisleClassifier.classify("kuru fasulye"))
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("mısır"))
        assertEquals(GroceryAisle.DRY_GOODS, GroceryAisleClassifier.classify("mısır gevreği"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("zeytin"))
        assertEquals(GroceryAisle.SPICES_SAUCES, GroceryAisleClassifier.classify("zeytin yağı"))
    }

    /** Miktar ve parantez gibi ekler ayraçtır, eşleşmeyi bozmaz. */
    @Test
    fun `miktar ve noktalama eslesmeyi bozmaz`() {
        assertEquals(GroceryAisle.MEAT_FISH, GroceryAisleClassifier.classify("2 kg kıyma"))
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("biber (kırmızı)"))
    }

    /** İngilizce adlar da eşleşir: tarifler kullanıcının diline göre gelir. */
    @Test
    fun `ingilizce adlar da eslesir`() {
        assertEquals(GroceryAisle.PRODUCE, GroceryAisleClassifier.classify("tomato"))
        assertEquals(GroceryAisle.DAIRY_DELI, GroceryAisleClassifier.classify("cheddar cheese"))
        assertEquals(GroceryAisle.SPICES_SAUCES, GroceryAisleClassifier.classify("olive oil"))
        assertEquals(GroceryAisle.DRY_GOODS, GroceryAisleClassifier.classify("brown rice"))
    }

    /**
     * `ShoppingListItem.aisle` kullanıcı kararını sözlüğün önüne alır — özelliğin
     * tamamı buna dayanıyor: sözlük yanılabilir, kullanıcı düzeltir.
     */
    @Test
    fun `kullanici karari sozlugun onune gecer`() {
        val item = ShoppingListItem(
            id = "shp-1",
            name = "domates",
            quantity = null,
            unit = null,
            addedAtEpochMillis = 0L,
        )

        assertEquals(GroceryAisle.PRODUCE.name, item.rawAisleId)
        assertEquals(
            GroceryAisle.OTHER.name,
            item.copy(aisleOverrideId = GroceryAisle.OTHER.name).rawAisleId,
        )
    }

    /**
     * Silinmiş bir reyona işaret eden **yetim** geçersiz kılma sessizce
     * düşürülür ve reyon sözlükten yeniden türetilir (issue #154).
     *
     * Kural olmasaydı kalem, ekranda hiç çizilmeyen bir gruba düşerdi — yani
     * kullanıcı için listeden **kaybolurdu**. Silme akışı bu kayıtları zaten
     * temizliyor; bu, o temizlik atlanırsa diye duran ikinci savunma.
     */
    @Test
    fun `silinmis reyona bagli kalem sozluge geri duser`() {
        val known = GroceryAisle.entries.map { it.name }.toSet()
        val item = ShoppingListItem(
            id = "shp-1",
            name = "domates",
            quantity = null,
            unit = null,
            addedAtEpochMillis = 0L,
            aisleOverrideId = "custom-silinmis",
        )

        assertEquals("custom-silinmis", item.rawAisleId)
        assertEquals(GroceryAisle.PRODUCE.name, item.resolveAisleId(known))
    }

    /** Var olan bir kullanıcı reyonuna bağlıysa karar korunur. */
    @Test
    fun `var olan kullanici reyonu korunur`() {
        val known = GroceryAisle.entries.map { it.name }.toSet() + "custom-dondurulmus"
        val item = ShoppingListItem(
            id = "shp-1",
            name = "domates",
            quantity = null,
            unit = null,
            addedAtEpochMillis = 0L,
            aisleOverrideId = "custom-dondurulmus",
        )

        assertEquals("custom-dondurulmus", item.resolveAisleId(known))
    }
}
