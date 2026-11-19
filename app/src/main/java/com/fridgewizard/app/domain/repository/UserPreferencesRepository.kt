package com.fridgewizard.app.domain.repository

import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.shared.contract.RecipeRequestLimits
import kotlinx.coroutines.flow.Flow

/**
 * Küçük kullanıcı tercihlerinin sözleşmesi (ROADMAP 8.2.4 — DataStore).
 * `null` dil tercihi, cihaz diline göre davranmak anlamına gelir.
 * Diyet etiketleri ve alerjenler her tarif isteğine yansıtılır (Faz 6b F1).
 */
interface UserPreferencesRepository {
    val preferredRecipeLanguage: Flow<RecipeLanguage?>
    val dietTags: Flow<Set<String>>
    val allergens: Flow<List<String>>

    /** Tercih edilen mutfak; null = tercih yok. Her tarif isteğine yansır (issue #23). */
    val preferredCuisine: Flow<String?>

    /**
     * Alışveriş listesi reyonlara göre mi gruplansın (issue #151).
     *
     * Varsayılan **açık**: gruplama özelliğin kendisidir ve kapalı başlarsa
     * kullanıcı onu hiç görmez. Düz listeye dönmek isteyen tek dokunuşla döner
     * ve tercih burada kalıcıdır.
     */
    val isShoppingGroupedByAisle: Flow<Boolean>

    /**
     * Tema tercihi; varsayılan [ThemeMode.SYSTEM] — yani kullanıcı bir şey
     * seçmediği sürece sistem temasına uyulur.
     */
    val themeMode: Flow<ThemeMode>

    /**
     * Alışveriş sırası işaretleme davranışından öğrenilsin mi (issue #155).
     *
     * Varsayılan **kapalı**. Gerekçe #154: kullanıcıya reyon sırasını elle
     * düzenleme yeni verildi; onu istatistiksel bir tahminle sessizce ezmek,
     * "kullanıcının hiç vermediği kararı vermiş gibi göstermek" olurdu.
     * Öğrenme bir öneridir, kullanıcı açar.
     */
    val isAisleOrderLearningEnabled: Flow<Boolean>

    /**
     * Varsayılan porsiyon sayısı (issue #199 — akıllı varsayılanlar).
     *
     * Varsayılan [DEFAULT_SERVINGS]: 2. Tanıtımın "Kaç kişilik pişiriyorsun?"
     * sorusu burada saklanır; tarif formu her açılışta kullanıcıya aynı soruyu
     * sormak yerine onun son kararını başlangıç değeri olarak kullanır.
     */
    val defaultServings: Flow<Int>

    /**
     * Varsayılan en uzun hazırlık süresi (dakika, issue #199).
     *
     * Varsayılan [DEFAULT_MAX_TIME_MINUTES]: 30. `null`, "süre sınırı yok"
     * anlamına gelir — tanıtımdaki "60dk+" seçeneği bu değeri yazar. `null`ı
     * sıfırdan ayırmak gerekir: sıfır "hemen hazır" gibi okunurdu, oysa
     * kullanıcı yalnızca üst sınır koymamayı seçmiştir.
     */
    val defaultMaxTimeMinutes: Flow<Int?>

    /**
     * Kiler tohumu bilgi satırı gösterilsin mi (issue #199).
     *
     * Tanıtım kilere başlangıç ürünlerini yazınca `true` olur; Kiler
     * ekranındaki bilgi satırı kapatılınca `false`a döner. Varsayılan
     * `false`: tohum yazılmadıysa ortada açıklanacak bir işlem de yoktur.
     */
    val isPantrySeedNoticePending: Flow<Boolean>

    /**
     * Kullanıcı varsayılan porsiyonu **kendisi seçti mi** (issue #200).
     *
     * [defaultServings] akışı her zaman bir değer yayar (varsayılan 2), bu
     * yüzden "seçildi" ile "varsayılanda duruyor" ayırt edilemez. Hazırlık
     * kartı yalnız gerçekten yapılmış işi saydığı için ayrı bir işaret gerekir:
     * yazma anında anahtarın **varlığı** ölçülür, okunan değer değil. #199
     * öncesi tanıtımı bitirmiş kullanıcıda anahtar yoktur ve `false` döner.
     */
    val hasChosenDefaultServings: Flow<Boolean>

    /**
     * Gerçek veriden bir kez gözlenmiş hazırlık adımlarının **mandalı**
     * (issue #200).
     *
     * Değerler [com.fridgewizard.app.core.model.KitchenReadinessStep]
     * adlarıdır; tanınmayan adlar tüketici tarafında sessizce yok sayılır.
     * Mandalın amacı kabul ölçütüdür: yüzde **asla azalmaz**. Kiler boşaltılıp
     * tarif geçmişi silinse bile bir zamanlar tamamlanmış adım tamamlanmış
     * kalır.
     *
     * Bu bir "sahte ilerleme" alanı **değildir**: yalnız gerçekten gözlenmiş
     * adımlar yazılır ([latchKitchenReadinessSteps] çağıranları bunu türetilmiş
     * kümeden alır), kullanıcıya yapmadığı iş sayılmaz.
     */
    val kitchenReadinessLatchedSteps: Flow<Set<String>>

    /** "Mutfağın hazırlığı" kartı kullanıcı tarafından gizlendi mi (issue #200). */
    val isKitchenReadinessCardDismissed: Flow<Boolean>

    /**
     * İlk tarif kaydedildikten sonra Google ile giriş teklifi gösterildi mi (issue #201).
     *
     * Teklif gösterildiği anda kalıcı olarak `true` yapılır ("Şimdi değil"
     * kalıcıdır, süreç ölümünde veya sonraki tariflerde tekrar sorulmaz).
     * "Tüm verilerimi sil" ([clear]) ile sıfırlanır.
     */
    val signInOfferShown: Flow<Boolean>

    /**
     * Tarif teslim ekranındaki kayıtsız tarif bilgi şeridinin "Gerek yok" ile
     * kalıcı olarak kapatıldığı tarif kimlikleri kümesi (issue #203).
     *
     * Karar tarife özel ve kalıcıdır: uygulama yeniden açılsa da aynı tarifte
     * şerit bir daha gösterilmez. "Tüm verilerimi sil" ([clear]) ile sıfırlanır.
     */
    val dismissedUnsavedRecipeIds: Flow<Set<String>>

    /**
     * Bulut senkronizasyonu açıkken (#104) gösterilen yedekleme çerçevesi
     * sayfasının kullanıcı tarafından kapatılıp kapatılmadığı (issue #203).
     *
     * Tekrarlayan hatırlatma yapılmaması için bir kez kapatıldığında kalıcıdır;
     * "Tüm verilerimi sil" ([clear]) ile sıfırlanır.
     */
    val isBackupPromptDismissed: Flow<Boolean>

    suspend fun setPreferredRecipeLanguage(language: RecipeLanguage?)
    suspend fun setDietTags(tags: Set<String>)
    suspend fun setAllergens(allergens: List<String>)
    suspend fun setPreferredCuisine(cuisine: String?)
    suspend fun setShoppingGroupedByAisle(grouped: Boolean)
    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setAisleOrderLearningEnabled(enabled: Boolean)

    /**
     * Porsiyonu kaydeder; değer [RecipeRequestLimits.SERVINGS_RANGE] içine
     * sıkıştırılır (issue #199).
     *
     * Sınırlama burada, yazma anında yapılır: arayüz zaten aralık dışına
     * çıkmıyor, ama tercih başka bir yoldan (ör. gelecekteki içe aktarma)
     * yazılırsa tarif isteği doğrulamada reddedilmemeli.
     */
    suspend fun setDefaultServings(servings: Int)

    /** Süre sınırını kaydeder; `null` = süre sınırı yok (issue #199). */
    suspend fun setDefaultMaxTimeMinutes(minutes: Int?)

    /** Kiler tohumu bilgi satırının bekleyip beklemediğini kaydeder (issue #199). */
    suspend fun setPantrySeedNoticePending(pending: Boolean)

    /**
     * Adımları mevcut mandalla **birleştirerek** yazar (issue #200).
     *
     * Tek `edit` bloğunda yapılır: oku-değiştir-yaz iki ayrı işlem olsaydı eş
     * zamanlı iki çağrı birbirinin adımını ezebilirdi.
     */
    suspend fun latchKitchenReadinessSteps(steps: Set<String>)

    /** Kartın gizlenme tercihini kaydeder (issue #200). */
    suspend fun setKitchenReadinessCardDismissed(dismissed: Boolean)

    /** Giriş teklifinin gösterildiğini kalıcı olarak işaretler (issue #201). */
    suspend fun markSignInOfferShown()

    /** Belirtilen [recipeId] için kayıtsız tarif bilgi şeridini kalıcı olarak kapatır (issue #203). */
    suspend fun dismissUnsavedRecipeNotice(recipeId: String)

    /** Yedekleme çerçevesi teklifinin kapatıldığını kalıcı olarak işaretler (issue #203). */
    suspend fun markBackupPromptDismissed()

    /**
     * Tüm tercihleri varsayılana döndürür ("tüm verilerimi sil" akışı — issue #18).
     * Hazırlık mandalı, kartın gizlenme durumu, giriş teklifi ve kayıptan
     * kaçınma bildirim tercihleri de bu kapsamdadır (issue #200, #201, #203).
     */
    suspend fun clear()

    companion object {
        /** Tanıtımda sorulmadıysa tarif isteğinin başlangıç porsiyonu (issue #199). */
        const val DEFAULT_SERVINGS = 2

        /** Tanıtımda sorulmadıysa başlangıç süre sınırı (issue #199). */
        const val DEFAULT_MAX_TIME_MINUTES = 30
    }
}
