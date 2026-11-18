package com.fridgewizard.app.core.model

/**
 * "Mutfağın hazırlığı" kartının adımları (issue #200).
 *
 * **Sıra anlamlıdır:** [KitchenReadiness.nextStep] tamamlanmamış ilk adımı bu
 * sıraya göre seçer. Sıra, kullanıcının uygulamayı keşfetme yolculuğunu
 * izler — önce tanıtım, sonra kiler, sonra tarif… Enum'a yeni bir adım
 * eklemek, kartın "sırada" metnini de değiştirir; bu yüzden liste sonuna
 * eklenir, araya değil.
 */
enum class KitchenReadinessStep {
    ONBOARDING,
    PANTRY,
    SERVINGS,
    FIRST_RECIPE,
    FIRST_SAVE,
    DIET_PREFERENCES,
    SHOPPING_LIST,
    COOKING_MODE,
}

/**
 * Hazırlık adımlarının gerçek verilerden okunan anlık görüntüsü.
 *
 * Ayrı bir "ilerleme yüzdesi" alanı **yoktur**: sayaç, kullanıcının gerçekten
 * yaptığı işten ([deriveKitchenReadinessSteps]) türetilir. Issue #200'ün
 * kapsam notu da bunu istiyor — sahte ilerleme alanı tutulmaz.
 */
data class KitchenReadinessSnapshot(
    val hasCompletedOnboarding: Boolean,
    val pantryItemCount: Int,
    val hasChosenDefaultServings: Boolean,
    val recipeHistoryCount: Int,
    val savedRecipeCount: Int,
    val hasDietOrAllergenPreference: Boolean,
    val shoppingListItemCount: Int,
)

/**
 * Kartın o anki hâli (issue #200).
 *
 * Yüzde **asla sıfırdan başlamaz**: 8 adımın ilki tanıtım bitince zaten
 * tamamlanmıştır ve kullanıcıya "%0" göstermek, başlamış bir işi yok saymak
 * olurdu. [FLOOR_PERCENT] bu tabanı taşır.
 */
data class KitchenReadiness(
    val completedSteps: Set<KitchenReadinessStep>,
) {
    val completedCount: Int get() = completedSteps.size

    val remainingCount: Int get() = TOTAL_STEPS - completedCount

    /**
     * Yüzde, **tamsayı bölmeyle aşağı yuvarlanır** (3/8 → 37, 6/8 → 75).
     *
     * Yuvarlama yukarı yapılsaydı 7/8 "%88" görünürdü; aşağı yuvarlama
     * kartın "%100" demesini yalnızca gerçekten 8/8 olunca mümkün kılar.
     * Taban ([FLOOR_PERCENT]) 0 adımda bile sıfır olmayan bir yüzde verir.
     */
    val percent: Int get() = maxOf(FLOOR_PERCENT, completedCount * 100 / TOTAL_STEPS)

    /** Enum sırasına göre ilk tamamlanmamış adım; hepsi bittiyse `null`. */
    val nextStep: KitchenReadinessStep?
        get() = KitchenReadinessStep.entries.firstOrNull { it !in completedSteps }

    val isComplete: Boolean get() = completedCount == TOTAL_STEPS

    /** %75 ve sonrası: kartın dilini "son adımlar"a çevirdiği eşik. */
    val isFinalStretch: Boolean get() = percent >= FINAL_STRETCH_PERCENT && !isComplete

    companion object {
        /** Adım sayısı enum'dan türer; elle 8 yazılsaydı yeni adımda kayardı. */
        val TOTAL_STEPS: Int = KitchenReadinessStep.entries.size

        /**
         * Yüzde tabanı: `100 / 8 = 12`. Hiçbir adım tamamlanmamış olsa bile
         * çubuk sıfırdan başlamaz (issue #200 kabul ölçütü).
         */
        val FLOOR_PERCENT: Int = 100 / TOTAL_STEPS

        /** "Son adımlar" dilinin başladığı yüzde (issue #200). */
        const val FINAL_STRETCH_PERCENT = 75
    }
}

/**
 * Gerçek verilerden tamamlanmış adımları türetir (issue #200).
 *
 * Saf fonksiyon: depolara gitmez, yalnız aldığı anlık görüntüyü yorumlar.
 * Böylece kural tek yerde durur ve birim testi altyapı gerektirmez.
 *
 * [KitchenReadinessStep.COOKING_MODE] **bilinçli olarak türetilmez**: "Pişirme
 * Modu'nu dene" adımının kalıcı bir veri kaynağı yok, ekranın açılmış olması
 * da kayıt bırakmıyor. Bu adım yalnız olay kaydıyla gelir
 * (`MarkKitchenReadinessStepUseCase`; `:app` katmanında yaşar).
 */
fun deriveKitchenReadinessSteps(
    snapshot: KitchenReadinessSnapshot,
): Set<KitchenReadinessStep> = buildSet {
    if (snapshot.hasCompletedOnboarding) add(KitchenReadinessStep.ONBOARDING)
    if (snapshot.pantryItemCount > 0) add(KitchenReadinessStep.PANTRY)
    if (snapshot.hasChosenDefaultServings) add(KitchenReadinessStep.SERVINGS)
    if (snapshot.recipeHistoryCount > 0) add(KitchenReadinessStep.FIRST_RECIPE)
    if (snapshot.savedRecipeCount > 0) add(KitchenReadinessStep.FIRST_SAVE)
    if (snapshot.hasDietOrAllergenPreference) add(KitchenReadinessStep.DIET_PREFERENCES)
    if (snapshot.shoppingListItemCount > 0) add(KitchenReadinessStep.SHOPPING_LIST)
}
