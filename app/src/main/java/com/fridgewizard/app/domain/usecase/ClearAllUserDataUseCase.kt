package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository

/**
 * Tüm yerel kullanıcı verisini tek işlemde siler (issue #18): kayıtlı tarifler,
 * üretim geçmişi, alışveriş listesi ve DataStore tercihleri. Gizlilik
 * politikasının "verinizi silebilirsiniz" taahhüdünün uygulama karşılığıdır
 * (ROADMAP §13 7.3).
 *
 * Depolar sıralı temizlenir; bir depo hata verirse istisna çağırana iletilir
 * (kısmi silme durumu MVI tarafında ele alınır). Tüm depolar Flow tabanlı
 * olduğundan silme sonrası ekranlar süreç yeniden başlatılmadan boş duruma döner.
 */
class ClearAllUserDataUseCase(
    private val savedRecipes: SavedRecipeRepository,
    private val recipeHistory: RecipeHistoryRepository,
    private val shoppingList: ShoppingListRepository,
    private val userPreferences: UserPreferencesRepository,
) {
    suspend operator fun invoke() {
        savedRecipes.deleteAll()
        recipeHistory.clear()
        shoppingList.clearAll()
        userPreferences.clear()
    }
}
