package com.fridgewizard.app.di

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.preferencesDataStoreFile
import androidx.room.Room
import com.fridgewizard.app.data.local.FridgeWizardDatabase
import com.fridgewizard.app.data.local.PantryDao
import com.fridgewizard.app.data.local.RecipeHistoryDao
import com.fridgewizard.app.data.local.RecipeHistoryMapper
import com.fridgewizard.app.data.local.SavedRecipeDao
import com.fridgewizard.app.data.local.SavedRecipeMapper
import com.fridgewizard.app.data.local.ShoppingListDao
import com.fridgewizard.app.data.local.GroceryAisleDao
import com.fridgewizard.app.data.local.GroceryAisleMapper
import com.fridgewizard.app.data.local.ShoppingListItemMapper
import com.fridgewizard.app.data.preferences.DataStoreOnboardingRepository
import com.fridgewizard.app.data.preferences.DataStoreAisleOrderLearningRepository
import com.fridgewizard.app.data.preferences.DataStoreUserPreferencesRepository
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AndroidCredentialStateCleaner
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.data.remote.auth.CredentialStateCleaner
import com.fridgewizard.app.data.repository.DataStoreFeatureFlagRepository
import com.fridgewizard.app.data.repository.DefaultAccountRepository
import com.fridgewizard.app.data.repository.RoomPantryRepository
import com.fridgewizard.app.data.repository.RoomRecipeHistoryRepository
import com.fridgewizard.app.data.repository.RoomSavedRecipeRepository
import com.fridgewizard.app.data.repository.RoomShoppingAisleRepository
import com.fridgewizard.app.data.repository.RoomShoppingListRepository
import com.fridgewizard.app.data.repository.UnavailableRecipeQuotaRepository
import com.fridgewizard.app.data.repository.UnavailableSubscriptionCatalogRepository
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.RecipeQuotaRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.AisleOrderLearningRepository
import com.fridgewizard.app.domain.repository.ShoppingAisleRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.SubscriptionCatalogRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Qualifier
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/** Room ve DataStore kalıcılık bağımlılıkları (ROADMAP 8.2.4). */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    private const val USER_PREFERENCES_FILE = "user_preferences"

    /** Yedeklemeden dışlanır; bkz. res/xml/backup_rules.xml (issue #103). */
    private const val ACCOUNT_SESSION_FILE = "account_session"

    @Provides
    @Singleton
    fun provideJson(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FridgeWizardDatabase =
        Room.databaseBuilder(context, FridgeWizardDatabase::class.java, FridgeWizardDatabase.NAME)
            .addMigrations(*FridgeWizardDatabase.ALL_MIGRATIONS)
            .build()

    @Provides
    fun provideSavedRecipeDao(database: FridgeWizardDatabase): SavedRecipeDao =
        database.savedRecipeDao()

    @Provides
    fun provideShoppingListDao(database: FridgeWizardDatabase): ShoppingListDao =
        database.shoppingListDao()

    @Provides
    fun provideRecipeHistoryDao(database: FridgeWizardDatabase): RecipeHistoryDao =
        database.recipeHistoryDao()

    @Provides
    fun providePantryDao(database: FridgeWizardDatabase): PantryDao =
        database.pantryDao()

    @Provides
    fun provideGroceryAisleDao(database: FridgeWizardDatabase): GroceryAisleDao =
        database.groceryAisleDao()

    @Provides
    @Singleton
    fun provideSavedRecipeRepository(dao: SavedRecipeDao, json: Json): SavedRecipeRepository =
        RoomSavedRecipeRepository(dao, SavedRecipeMapper(json))

    @Provides
    @Singleton
    fun provideShoppingListRepository(dao: ShoppingListDao): ShoppingListRepository =
        RoomShoppingListRepository(dao, ShoppingListItemMapper())

    @Provides
    @Singleton
    fun provideShoppingAisleRepository(dao: GroceryAisleDao): ShoppingAisleRepository =
        RoomShoppingAisleRepository(dao, GroceryAisleMapper())

    @Provides
    @Singleton
    fun provideRecipeHistoryRepository(dao: RecipeHistoryDao, json: Json): RecipeHistoryRepository =
        RoomRecipeHistoryRepository(dao, RecipeHistoryMapper(json))

    @Provides
    @Singleton
    fun providePreferencesDataStore(@ApplicationContext context: Context): DataStore<Preferences> =
        PreferenceDataStoreFactory.create(
            produceFile = { context.preferencesDataStoreFile(USER_PREFERENCES_FILE) },
        )

    @Provides
    @Singleton
    fun provideUserPreferencesRepository(dataStore: DataStore<Preferences>): UserPreferencesRepository =
        DataStoreUserPreferencesRepository(dataStore)

    /**
     * Öğrenilen alışveriş sırası (issue #155) tercihlerle **aynı** DataStore
     * dosyasında tutulur: `UserPreferencesRepository.clear()` tüm anahtarları
     * sildiği için "tüm verilerimi sil" akışı (#18, #106) bu davranışsal veriyi
     * ayrı bir adım gerektirmeden kapsıyor. Ayrı bir depoda olsaydı o akışa
     * elle eklenmesi gerekir ve eklenmesi unutulabilirdi — kilerde tam olarak
     * bu olmuştu (TEST_LOG, 30 Ağustos 2026).
     */
    @Provides
    @Singleton
    fun provideAisleOrderLearningRepository(
        dataStore: DataStore<Preferences>,
    ): AisleOrderLearningRepository = DataStoreAisleOrderLearningRepository(dataStore)

    @Provides
    @Singleton
    fun providePantryRepository(dao: PantryDao): PantryRepository =
        RoomPantryRepository(dao)

    @Provides
    @Singleton
    fun provideFeatureFlagRepository(dataStore: DataStore<Preferences>): FeatureFlagRepository =
        DataStoreFeatureFlagRepository(dataStore)

    /**
     * Kota ve abonelik kataloğu #107 / #105 gelene kadar yer tutucudur
     * (issue #204). Yükseltme yüzeyi bayrak kapalı olduğu için bu sahte
     * değerler hiçbir kullanıcıya görünmez; gerçek sağlayıcılar geldiğinde
     * yalnız bu bağlar değişir.
     */
    @Provides
    @Singleton
    fun provideRecipeQuotaRepository(): RecipeQuotaRepository =
        UnavailableRecipeQuotaRepository()

    @Provides
    @Singleton
    fun provideSubscriptionCatalogRepository(): SubscriptionCatalogRepository =
        UnavailableSubscriptionCatalogRepository()

    // Tanıtım bayrağı (issue #22) tercihlerle aynı dosyada tutulur; toplu
    // silme bayrağı da temizler ve uygulama fabrika ayarına döner.
    @Provides
    @Singleton
    fun provideOnboardingRepository(dataStore: DataStore<Preferences>): OnboardingRepository =
        DataStoreOnboardingRepository(dataStore)

    /**
     * Hesap oturumu **ayrı bir dosyada** tutulur (issue #103, ADR-0021).
     *
     * `user_preferences`'e konsaydı üç şey bozulurdu:
     *
     * 1. `DataStoreUserPreferencesRepository.clear()` tüm anahtarları siliyor;
     *    oturum da sahibinin haberi olmadan silinir ve silme akışının
     *    sahipliği belirsizleşirdi.
     * 2. `backup_rules.xml` / `data_extraction_rules.xml` `datastore/` dizininin
     *    tamamını yedekliyor. Oturum oraya girerse yeni cihazda "giriş
     *    yapılmış" görünür, sunucuda karşılığı olmazdı. Ayrı dosya tek satırla
     *    dışlanabiliyor.
     * 3. "Uygulama istemcide sır saklamaz" cümlesi yalnız yazı olarak kalırdı;
     *    ayrı dosya onu yapısal hâle getiriyor.
     */
    @Provides
    @Singleton
    @AccountSessionStore
    fun provideAccountSessionDataStore(
        @ApplicationContext context: Context,
    ): DataStore<Preferences> = PreferenceDataStoreFactory.create(
        produceFile = { context.preferencesDataStoreFile(ACCOUNT_SESSION_FILE) },
    )

    @Provides
    @Singleton
    fun provideAccountRepository(
        @AccountSessionStore dataStore: DataStore<Preferences>,
        tokenManager: AccessTokenManager,
        nonceApi: AuthNonceApi,
        credentialStateCleaner: CredentialStateCleaner,
    ): AccountRepository =
        DefaultAccountRepository(dataStore, tokenManager, nonceApi, credentialStateCleaner)

    /**
     * Çıkışta sağlayıcı tarafındaki hatırlamayı temizler (issue #103).
     * Uygulama context'i yeterli: bu çağrı arayüz göstermiyor.
     */
    @Provides
    @Singleton
    fun provideCredentialStateCleaner(
        @ApplicationContext context: Context,
    ): CredentialStateCleaner = AndroidCredentialStateCleaner(context)
}

/** Hesap oturumu DataStore'unu kullanıcı tercihlerinden ayırır (issue #103). */
@Qualifier
@Retention(AnnotationRetention.BINARY)
annotation class AccountSessionStore
