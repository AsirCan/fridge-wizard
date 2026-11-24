package com.fridgewizard.app.di

import android.content.Context
import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.core.common.DefaultDispatcherProvider
import com.fridgewizard.app.core.common.DispatcherProvider
import com.fridgewizard.app.core.common.EpochClock
import com.fridgewizard.app.core.common.IdGenerator
import com.fridgewizard.app.core.common.SystemEpochClock
import com.fridgewizard.app.core.common.UuidIdGenerator
import com.fridgewizard.app.data.image.AndroidImageEncoder
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.repository.FakeRecipeRepository
import com.fridgewizard.app.data.repository.RemoteRecipeRepository
import com.fridgewizard.app.data.repository.ResilientRecipeRepository
import com.fridgewizard.app.data.session.InMemoryCapturedPhotoStore
import com.fridgewizard.app.data.session.InMemoryRecipeSessionRepository
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.domain.repository.CapturedPhotoStore
import com.fridgewizard.app.domain.repository.CookingTimerNotifier
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.AccountRepository
import com.fridgewizard.app.domain.repository.PantryRepository
import com.fridgewizard.app.domain.repository.RecipeRepository
import com.fridgewizard.app.domain.repository.RecipeHistoryRepository
import com.fridgewizard.app.domain.repository.RecipeSessionRepository
import com.fridgewizard.app.presentation.cooking.notification.AndroidCookingTimerNotifier
import com.fridgewizard.app.domain.repository.RecognitionSessionRepository
import com.fridgewizard.app.presentation.settings.PrivacyPolicyUrlProvider
import com.fridgewizard.app.domain.repository.SavedRecipeRepository
import com.fridgewizard.app.domain.repository.ShoppingListRepository
import com.fridgewizard.app.domain.repository.UserPreferencesRepository
import com.fridgewizard.app.domain.usecase.ClearAllUserDataUseCase
import com.fridgewizard.app.domain.usecase.GenerateRecipeUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import com.fridgewizard.app.presentation.account.GoogleSignInAvailability
import com.fridgewizard.app.presentation.common.AppCompatLocaleApplier
import com.fridgewizard.app.presentation.common.AppLocaleApplier
import com.fridgewizard.app.presentation.common.DeviceRecipeLanguageProvider
import com.fridgewizard.app.presentation.common.RecipeLanguageProvider
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Uygulama geneli bağımlılıklar. Domain sınıfları framework
 * bağımsız kaldığı için use-case'ler @Inject yerine @Provides ile kurulur.
 *
 * RecipeRepository seçimi build tipine bağlıdır: debug, kontratı gerçek
 * HTTP üzerinden doğrulamak için Remote + dayanıklılık dekoratörü kullanır;
 * release, Faz 4 gerçek backend kararına kadar deterministik fake'te kalır.
 */
@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    /** `NetworkModule` ile aynı sabit; `BuildConfig.AUTH_MODE` değerine karşılık gelir. */
    private const val AUTH_MODE_SHARED_KEY = "shared-key"

    @Provides
    @Singleton
    fun provideDispatcherProvider(): DispatcherProvider = DefaultDispatcherProvider()

    @Provides
    @Singleton
    fun provideRecipeRepository(
        api: RecipeApiService,
        errorMapper: ApiErrorMapper,
        idGenerator: IdGenerator,
    ): RecipeRepository =
        if (BuildConfig.USE_REMOTE_RECIPES) {
            // Debug: QA mock backend'e gerçek HTTP + tek kontrollü retry (ROADMAP 10.4).
            ResilientRecipeRepository(RemoteRecipeRepository(api, errorMapper, idGenerator))
        } else {
            // Release, gerçek backend kararı (Faz 4) verilene kadar deterministik fake kullanır.
            FakeRecipeRepository(idGenerator = idGenerator)
        }

    @Provides
    @Singleton
    fun provideIdGenerator(): IdGenerator = UuidIdGenerator()

    @Provides
    @Singleton
    fun provideEpochClock(): EpochClock = SystemEpochClock()

    @Provides
    @Singleton
    fun provideRecipeSessionRepository(): RecipeSessionRepository = InMemoryRecipeSessionRepository()

    @Provides
    @Singleton
    fun provideRecognitionSessionRepository(): RecognitionSessionRepository =
        InMemoryRecognitionSessionRepository()

    @Provides
    @Singleton
    fun provideCapturedPhotoStore(): CapturedPhotoStore = InMemoryCapturedPhotoStore()

    @Provides
    @Singleton
    fun provideImageEncoder(@ApplicationContext context: Context): ImageEncoder =
        AndroidImageEncoder(context)

    @Provides
    fun provideGenerateRecipeUseCase(repository: RecipeRepository): GenerateRecipeUseCase =
        GenerateRecipeUseCase(repository)

    @Provides
    fun provideClearAllUserDataUseCase(
        savedRecipes: SavedRecipeRepository,
        recipeHistory: RecipeHistoryRepository,
        shoppingList: ShoppingListRepository,
        pantry: PantryRepository,
        userPreferences: UserPreferencesRepository,
        recipeSession: RecipeSessionRepository,
        account: AccountRepository,
    ): ClearAllUserDataUseCase =
        ClearAllUserDataUseCase(
            savedRecipes,
            recipeHistory,
            shoppingList,
            pantry,
            userPreferences,
            recipeSession,
            account,
        )

    @Provides
    fun provideRecipeLanguageProvider(impl: DeviceRecipeLanguageProvider): RecipeLanguageProvider = impl

    @Provides
    fun provideAppLocaleApplier(impl: AppCompatLocaleApplier): AppLocaleApplier = impl

    /**
     * Google ile giriş iki koşula birden bağlıdır (issue #103, ADR-0021).
     *
     * 1. `GOOGLE_WEB_CLIENT_ID` tanımlı olmalı — yoksa `aud` doğrulaması
     *    yapılamaz. Yanlış yapılandırılmış bir sürüm çalışma zamanında sessizce
     *    bozulmaz, yeteneği kapatır (`USE_REMOTE_RECIPES` ile aynı mantık).
     * 2. `AUTH_MODE` **`shared-key` olmamalı**. Debug derlemesi QA mock
     *    fikstürüne `X-API-Key` ile bağlanıyor; o modda `AccessTokenManager` hiç
     *    kurulmuyor ve sunucu `/auth/token` ile `/auth/nonce` yayımlamıyor.
     *    Yalnız client ID'ye baksaydık debug'da çalışmayan bir düğme görünürdü —
     *    ve bu, `DeterministicIngredientRecognizer` uyarısında zaten reddedilen
     *    "çalışmayan bir şeyi çalışıyor gibi göstermek" hatasının aynısı olurdu.
     *
     * İkinci koşulun **tek istisnası** `GOOGLE_SIGN_IN_DEV_OVERRIDE`: yalnız
     * debug varyantında ve yalnız `local.properties`'te `google.signin.dev=true`
     * yazılıysa `true` olur. Amacı yüzeyi yerelde gözden geçirilebilir kılmak;
     * ilk hâlinde ekranı görmenin tek yolu kaynağı elle yamalamaktı ve bu,
     * yanlışlıkla commit'lenmeye açık bir alışkanlıktı. Anahtar açıkken düğme
     * görünür ama **çalışmaz** — nonce çağrısı 404 döner ve hata yolu gösterilir.
     */
    @Provides
    fun provideGoogleSignInAvailability(): GoogleSignInAvailability =
        GoogleSignInAvailability {
            BuildConfig.GOOGLE_WEB_CLIENT_ID.isNotBlank() &&
                (
                    BuildConfig.AUTH_MODE != AUTH_MODE_SHARED_KEY ||
                        BuildConfig.GOOGLE_SIGN_IN_DEV_OVERRIDE
                    )
        }

    @Provides
    fun provideCameraAvailabilityChecker(@ApplicationContext context: android.content.Context): com.fridgewizard.app.presentation.camera.CameraAvailabilityChecker =
        com.fridgewizard.app.presentation.camera.CameraAvailabilityChecker {
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_CAMERA_ANY)
        }

    /**
     * Pişirme sayacının bildirim ve alarm yüzü (issue #164).
     *
     * `data` katmanında **değil**: bildirim metni kullanıcıya görünen metindir
     * ve `R`'yi okur; katman haritası `data`nın kök paketi görmesine izin
     * vermiyor (ADR-0017) ve haklı — veri katmanı kullanıcı metni üretmemeli.
     * Bu yüzden `presentation` altında, kamera uygunluk denetleyicisiyle
     * aynı gerekçeyle.
     *
     * Uygulama context'i yeterli: hiçbir çağrısı arayüz göstermiyor ve alarm
     * uygulamanın ömrünü aşıyor.
     */
    @Provides
    @Singleton
    fun provideCookingTimerNotifier(
        @ApplicationContext context: Context,
    ): CookingTimerNotifier = AndroidCookingTimerNotifier(context)

    /**
     * Gizlilik politikası adresi (issue #9).
     *
     * Yer tutucu (`https://privacy.invalid/`) burada **null'a çevriliyor**:
     * "yapılandırılmadı" durumunun tek temsili null olsun ki ekran tarafında
     * ikinci bir karşılaştırma kuralı doğmasın.
     */
    @Provides
    @Singleton
    fun providePrivacyPolicyUrlProvider(): PrivacyPolicyUrlProvider =
        PrivacyPolicyUrlProvider {
            BuildConfig.PRIVACY_POLICY_URL.takeIf { it.startsWith("https://") && !it.contains(".invalid") }
        }
}
