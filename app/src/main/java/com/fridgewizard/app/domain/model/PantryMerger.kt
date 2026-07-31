package com.fridgewizard.app.domain.model

/**
 * Kiler kalemlerinin doğrulanmış malzeme listesine katılması (issue #21).
 *
 * Kural: kullanıcının ekranda gördüğü malzeme **her zaman kazanır**. Kilerde
 * de bulunan bir malzeme zaten listedeyse kilerden ikinci bir kopya eklenmez;
 * kullanıcının girdiği miktar/birim korunur. Aksi halde kullanıcı "2 domates"
 * yazdığında kilerdeki kayıt onu sessizce değiştirebilirdi.
 *
 * Mükerrer denetimi [ingredientNameKey] üzerinden yapılır — alışveriş listesi
 * birleştirmesiyle **aynı** anahtar; iki yerde farklı normalizasyon olması,
 * aynı malzemenin bir akışta birleşip diğerinde birleşmemesi demek olurdu.
 */
object PantryMerger {

    /**
     * [ingredients] listesine, orada bulunmayan [pantryItems] kalemlerini
     * [IngredientSource.PANTRY] kaynağıyla ekler.
     *
     * Kilerden gelenler sona eklenir: kullanıcının kendi girdiği malzemelerin
     * ekrandaki sırası bozulmaz.
     */
    fun merge(ingredients: List<Ingredient>, pantryItems: List<PantryItem>): List<Ingredient> {
        if (pantryItems.isEmpty()) return ingredients
        val existingNames = ingredients.map { ingredientNameKey(it.name) }.toSet()
        val additions = pantryItems
            .filter { ingredientNameKey(it.name) !in existingNames }
            // Kilerin kendi içinde de mükerrer olabilir (farklı SKT'li iki "un").
            .distinctBy { ingredientNameKey(it.name) }
            .map { pantryItem ->
                Ingredient(
                    id = "pantry-${pantryItem.id}",
                    name = pantryItem.name,
                    quantity = pantryItem.quantity,
                    unit = pantryItem.unit,
                    source = IngredientSource.PANTRY,
                    // Kiler kaydı kullanıcının kendi girdisidir; doğrulama istemez.
                    userVerified = true,
                )
            }
        return ingredients + additions
    }
}
