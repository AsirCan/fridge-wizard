package com.fridgewizard.app.domain.usecase

import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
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
    private val pantry: PantryRepository,
    private val userPreferences: UserPreferencesRepository,
    private val recipeSession: RecipeSessionRepository,
    private val account: AccountRepository,
) {
    suspend operator fun invoke() {
        savedRecipes.deleteAll()
        recipeHistory.clear()
        shoppingList.clearAll()
        // Kiler, issue #18 kapandıktan sonra eklendi (issue #21) ve bu akışa
        // bağlanmadı: `PantryDao.deleteAll()` "tüm verilerimi sil" için yazılmış
        // olmasına rağmen çağrılmıyordu. Kısmi silme, Play politikasının
        // "silme talebinde ilişkili kullanıcı verisi de silinir" şartını
        // karşılamaz (issue #106).
        pantry.clearAll()
        userPreferences.clear()
        // Bellek içi tarif oturumu da kullanıcı verisidir: doğrulanmış malzeme
        // listesi, porsiyon ve süre sınırı burada duruyor (issue #106).
        // Temizlenmezse silmeden sonra tarif ekranına dönen kullanıcı, **az
        // önce sildiği** malzemelerden tarif üretebilirdi. Kalıcı olmaması
        // silinmemesini haklı çıkarmaz — kullanıcı "sil" dediği anda o veri
        // hâlâ oradadır.
        recipeSession.clear()
        // Hesap oturumu (issue #103): cihazda duran e-posta da kullanıcı
        // verisidir ve kısmi silme, Play politikasının "ilişkili kullanıcı
        // verisi de silinir" şartını karşılamaz. `clear()` ayrıca bellekteki
        // erişim belirtecini de düşürür; düşmeseydi uygulama silme sonrası
        // 15 dakika daha "o hesap" olarak konuşurdu.
        //
        // **Kullanıcıya doğru söylenmeli:** bu bir cihazdan çıkıştır; Google
        // hesabındaki veriyi silmez ve sunucudaki hesabı kapatmaz (issue #106).
        account.clear()
    }
}
