package com.fridgewizard.app.di

import android.content.Context
import com.fridgewizard.app.BuildConfig
import com.fridgewizard.app.data.remote.ApiErrorMapper
import com.fridgewizard.app.data.remote.AppVersionInterceptor
import com.fridgewizard.app.data.remote.CertificatePinningConfig
import com.fridgewizard.app.data.remote.RecipeApiService
import com.fridgewizard.app.data.remote.auth.AccessTokenAuthenticator
import com.fridgewizard.app.data.remote.auth.AccessTokenManager
import com.fridgewizard.app.data.remote.auth.AuthApi
import com.fridgewizard.app.data.remote.auth.AuthHeaderInterceptor
import com.fridgewizard.app.data.remote.auth.AuthNonceApi
import com.fridgewizard.app.data.remote.auth.IntegrityNonceApi
import com.fridgewizard.app.data.remote.auth.IntegrityTokenProvider
import com.fridgewizard.app.data.remote.auth.PlayIntegrityTokenProvider
import com.fridgewizard.app.data.repository.RemoteIngredientRecognitionRepository
import com.fridgewizard.app.data.repository.RemoteRecipeImportRepository
import com.fridgewizard.app.data.repository.RemoteRecipeReportRepository
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.domain.repository.RecipeImportRepository
import com.fridgewizard.app.domain.repository.RecipeReportRepository
import com.fridgewizard.app.domain.update.UpdateRequiredState
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Singleton
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory

/**
 * Ağ katmanı (ROADMAP 8.2.4, issue #7 / ADR-0010).
 *
 * Kimlik doğrulama modu derleme zamanında sabitlenir (`BuildConfig.AUTH_MODE`):
 *
 * - `shared-key` — debug. QA mock fikstürünün `X-API-Key` sözleşmesi.
 * - `integrity-token` — staging ve release. Play Integrity belirteci BFF'in
 *   kısa ömürlü erişim belirteciyle takas edilir (ADR-0008).
 *
 * İki mod aynı anda **etkin olamaz**: `when` üzerinden tek yol kurulur.
 * Üretim APK'sında paylaşılan anahtar kodu hiç çalışmaz ve `QA_MOCK_API_KEY`
 * boş olduğu için R8 o dalı zaten eler.
 */
@Module
@InstallIn(SingletonComponent::class)
object NetworkModule {

    /** Kimlik doğrulama modu sabitleri; `BuildConfig.AUTH_MODE` ile eşleşir. */
    private const val AUTH_MODE_SHARED_KEY = "shared-key"

    /**
     * Tarif üretimi LLM çağrısı içerir ve saniyeler sürer (issue #1 ölçümü:
     * uygulama kodu ~6 ms, süreye model hâkim). Okuma zaman aşımı bu yüzden
     * cömert; bağlanma zaman aşımı ise dar tutuldu — ulaşılamayan sunucuda
     * kullanıcıyı 60 saniye bekletmenin faydası yok.
     */
    private const val CONNECT_TIMEOUT_SECONDS = 15L
    private const val READ_TIMEOUT_SECONDS = 60L
    private const val WRITE_TIMEOUT_SECONDS = 30L

    /** Belirteç takasının (ve nonce çağrısının) uçtan uca en uzun süresi. */
    private const val AUTH_CALL_TIMEOUT_SECONDS = 20L

    @Provides
    @Singleton
    fun provideIntegrityTokenProvider(
        @ApplicationContext context: Context,
    ): IntegrityTokenProvider = PlayIntegrityTokenProvider(
        context = context,
        // Play dışı kurulumda zorunlu; Play kurulumunda 0 kalır ve verilmez.
        cloudProjectNumber = BuildConfig.GOOGLE_CLOUD_PROJECT_NUMBER.takeIf { it > 0L },
    )

    /**
     * Ortak sürüm başlığı ve 426 algılama interceptor'ı (issue #237).
     *
     * Hem ana istemciye hem [AuthTokenService] istemcisine kimlik doğrulama
     * interceptor'ından **önce** bağlanır.
     */
    @Provides
    @Singleton
    fun provideAppVersionInterceptor(
        updateRequiredState: UpdateRequiredState,
        json: Json,
    ): AppVersionInterceptor = AppVersionInterceptor(
        versionCode = BuildConfig.VERSION_CODE,
        updateRequiredState = updateRequiredState,
        json = json,
    )

    /**
     * Belirteç takas istemcisi.
     *
     * Ayrı `OkHttpClient`: takas çağrısı `AuthHeaderInterceptor`'dan geçmemeli,
     * yoksa belirteç almak için belirteç gerekirdi. Interceptor yolu ayrıca
     * atlıyor ama iki istemci bunu yapısal hale getiriyor.
     *
     * [AppVersionInterceptor] buraya da eklenir (issue #237): sunucu sürüm
     * kapısını `/api/v1/auth` altındaki uçlar dahil tüm uçlarda uygular.
     */
    @Provides
    @Singleton
    fun provideAuthTokenService(
        json: Json,
        appVersionInterceptor: AppVersionInterceptor,
    ): AuthTokenService {
        val client = buildAuthOkHttpClient(appVersionInterceptor)
        return Retrofit.Builder()
            .baseUrl(BuildConfig.API_BASE_URL)
            .client(client)
            .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
            .build()
            .create(AuthTokenService::class.java)
    }

    internal fun buildAuthOkHttpClient(
        appVersionInterceptor: AppVersionInterceptor,
    ): OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        .readTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        // Takas, asıl isteğin interceptor'ı içinde ve `AccessTokenManager`
        // kilidi altında koşar: bu çağrı ne kadar sürerse bekleyen bütün
        // istekler o kadar bekler. Tek tek zaman aşımları (bağlan + oku)
        // toplamı sınırlamıyor; `callTimeout` sınırlıyor.
        .callTimeout(AUTH_CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
        // Bütünlük belirteci de aynı konağa gider: pinleme burada
        // atlanırsa MITM, takas çağrısını dinleyebilirdi (issue #37).
        .applyCertificatePinning()
        .addInterceptor(appVersionInterceptor)
        .build()

    @Provides
    @Singleton
    fun provideAuthApi(service: AuthTokenService): AuthApi =
        AuthApi { request -> service.exchange(request) }

    /**
     * Nonce çağrısı da **aynı interceptor'sız istemciden** gider (issue #103):
     * ana istemciye bağlansaydı nonce almak için önce belirteç takası
     * tetiklenirdi.
     */
    @Provides
    @Singleton
    fun provideAuthNonceApi(service: AuthTokenService): AuthNonceApi =
        AuthNonceApi { service.nonce() }

    /**
     * Bütünlük nonce çağrısı da **aynı interceptor'sız istemciden** gider
     * (denetim bulgusu K6): ana istemciye bağlansaydı belirteç yenileme
     * kilidi altında kendini çağırırdı.
     */
    @Provides
    @Singleton
    fun provideIntegrityNonceApi(service: AuthTokenService): IntegrityNonceApi =
        IntegrityNonceApi { service.integrityNonce() }

    @Provides
    @Singleton
    fun provideAccessTokenManager(
        integrityTokenProvider: IntegrityTokenProvider,
        authApi: AuthApi,
        integrityNonceApi: IntegrityNonceApi,
    ): AccessTokenManager = AccessTokenManager(
        integrityTokenProvider = integrityTokenProvider,
        authApi = authApi,
        integrityNonceApi = integrityNonceApi,
    )

    @Provides
    @Singleton
    fun provideOkHttpClient(
        tokenManager: AccessTokenManager,
        appVersionInterceptor: AppVersionInterceptor,
    ): OkHttpClient = buildMainOkHttpClient(
        tokenManager = tokenManager,
        appVersionInterceptor = appVersionInterceptor,
    )

    internal fun buildMainOkHttpClient(
        tokenManager: AccessTokenManager,
        appVersionInterceptor: AppVersionInterceptor,
        authMode: String = BuildConfig.AUTH_MODE,
        qaMockApiKey: String = BuildConfig.QA_MOCK_API_KEY,
    ): OkHttpClient =
        OkHttpClient.Builder()
            .connectTimeout(CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .writeTimeout(WRITE_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .applyCertificatePinning()
            // Sürüm başlığı kimlik doğrulamadan (ve QA shared-key'den) ÖNCE
            // eklenir (issue #237).
            .addInterceptor(appVersionInterceptor)
            .apply {
                if (authMode == AUTH_MODE_SHARED_KEY) {
                    // Yalnız QA mock fikstürü için; release/staging'te bu dala
                    // hiç girilmez ve anahtar zaten boştur.
                    if (qaMockApiKey.isNotEmpty()) {
                        addInterceptor { chain ->
                            chain.proceed(
                                chain.request().newBuilder()
                                    .header("X-API-Key", qaMockApiKey)
                                    .build(),
                            )
                        }
                    }
                } else {
                    addInterceptor(AuthHeaderInterceptor(tokenManager))
                    // 401'de bir kez yenile ve tekrarla: 15 dakikalık belirteç
                    // ömründe süre dolması normal akışın parçası.
                    authenticator(AccessTokenAuthenticator(tokenManager))
                }
            }
            .build()

    @Provides
    @Singleton
    fun provideRetrofit(client: OkHttpClient, json: Json): Retrofit = Retrofit.Builder()
        .baseUrl(BuildConfig.API_BASE_URL)
        .client(client)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()

    @Provides
    @Singleton
    fun provideRecipeApiService(retrofit: Retrofit): RecipeApiService =
        retrofit.create(RecipeApiService::class.java)

    @Provides
    @Singleton
    fun provideApiErrorMapper(json: Json): ApiErrorMapper = ApiErrorMapper(json)

    @Provides
    @Singleton
    fun provideIngredientRecognitionRepository(
        api: RecipeApiService,
        errorMapper: ApiErrorMapper,
    ): IngredientRecognitionRepository = RemoteIngredientRecognitionRepository(api, errorMapper)

    /**
     * Bağlantıdan tarif içe aktarma (issue #150, ADR-0023).
     *
     * Bağlanması, özelliğin **açık olduğu** anlamına gelmiyor: uç nokta
     * sunucuda varsayılan olarak kapalı ve kapalıyken 404 dönüyor. Yani bu
     * satır bir anahtar değil, yalnız istemci tarafındaki yol.
     */
    @Provides
    @Singleton
    fun provideRecipeImportRepository(
        api: RecipeApiService,
        errorMapper: ApiErrorMapper,
    ): RecipeImportRepository = RemoteRecipeImportRepository(api, errorMapper)

    /** AI içerik bildirimi (issue #235, ADR-0025). */
    @Provides
    @Singleton
    fun provideRecipeReportRepository(
        api: RecipeApiService,
        errorMapper: ApiErrorMapper,
    ): RecipeReportRepository = RemoteRecipeReportRepository(api, errorMapper)

    /**
     * Sertifika pinlemesi (issue #37). Pin yapılandırılmamış derlemelerde —
     * debug QA mock'u ve adressiz release yer tutucusu — hiçbir şey eklemez,
     * yani geliştirme akışı ve mevcut testler etkilenmez.
     */
    private fun OkHttpClient.Builder.applyCertificatePinning(): OkHttpClient.Builder = apply {
        CertificatePinningConfig.create(BuildConfig.API_PIN_HOST, BuildConfig.API_PINS)
            ?.let(::certificatePinner)
    }
}
