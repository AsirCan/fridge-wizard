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
import com.fridgewizard.app.data.local.ShoppingListItemMapper
import com.fridgewizard.app.data.preferences.DataStoreOnboardingRepository
import com.fridgewizard.app.data.preferences.DataStoreUserPreferencesRepository
import com.fridgewizard.app.data.repository.DataStoreFeatureFlagRepository
import com.fridgewizard.app.data.repository.RoomPantryRepository
import com.fridgewizard.app.data.repository.RoomRecipeHistoryRepository
import com.fridgewizard.app.data.repository.RoomSavedRecipeRepository
import com.fridgewizard.app.data.repository.RoomShoppingListRepository
import com.fridgewizard.app.domain.repository.FeatureFlagRepository
import com.fridgewizard.app.domain.repository.OnboardingRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import kotlinx.serialization.json.Json

/** Room ve DataStore kalıcılık bağımlılıkları (ROADMAP 8.2.4). */
@Module
@InstallIn(SingletonComponent::class)
object DataModule {

    private const val USER_PREFERENCES_FILE = "user_preferences"

    @Provides
    @Singleton
    fun provideJson(): Json = Json { ignoreUnknownKeys = true }

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): FridgeWizardDatabase =
        Room.databaseBuilder(context, FridgeWizardDatabase::class.java, FridgeWizardDatabase.NAME)
            .addMigrations(
                FridgeWizardDatabase.MIGRATION_1_2,
                FridgeWizardDatabase.MIGRATION_2_3,
                FridgeWizardDatabase.MIGRATION_3_4,
                FridgeWizardDatabase.MIGRATION_4_5,
                FridgeWizardDatabase.MIGRATION_5_6,
            )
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
    @Singleton
    fun provideSavedRecipeRepository(dao: SavedRecipeDao, json: Json): SavedRecipeRepository =
        RoomSavedRecipeRepository(dao, SavedRecipeMapper(json))

    @Provides
    @Singleton
    fun provideShoppingListRepository(dao: ShoppingListDao): ShoppingListRepository =
        RoomShoppingListRepository(dao, ShoppingListItemMapper())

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

    @Provides
    @Singleton
    fun providePantryRepository(dao: PantryDao): PantryRepository =
        RoomPantryRepository(dao)

    @Provides
    @Singleton
    fun provideFeatureFlagRepository(dataStore: DataStore<Preferences>): FeatureFlagRepository =
        DataStoreFeatureFlagRepository(dataStore)

    // Tanıtım bayrağı (issue #22) tercihlerle aynı dosyada tutulur; toplu
    // silme bayrağı da temizler ve uygulama fabrika ayarına döner.
    @Provides
    @Singleton
    fun provideOnboardingRepository(dataStore: DataStore<Preferences>): OnboardingRepository =
        DataStoreOnboardingRepository(dataStore)
}
