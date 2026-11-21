package com.fridgewizard.app.presentation.camera

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.core.common.AppResult
import com.fridgewizard.app.core.common.DefaultDispatcherProvider
import com.fridgewizard.app.core.model.RecipeLanguage
import com.fridgewizard.app.data.session.InMemoryCapturedPhotoStore
import com.fridgewizard.app.data.session.InMemoryRecognitionSessionRepository
import com.fridgewizard.app.domain.model.CapturedPhoto
import com.fridgewizard.app.domain.repository.ImageEncoder
import com.fridgewizard.app.domain.repository.IngredientRecognitionRepository
import com.fridgewizard.app.presentation.navigation.CameraRoute
import com.fridgewizard.app.presentation.navigation.IngredientsRoute
import com.fridgewizard.app.presentation.navigation.KEY_CAMERA_PHOTO_TOKEN
import com.fridgewizard.app.presentation.navigation.RecognitionRoute
import com.fridgewizard.app.presentation.navigation.deliverCapturedPhotoAndPop
import com.fridgewizard.app.presentation.recognition.RecognitionAction
import com.fridgewizard.app.presentation.recognition.RecognitionViewModel
import com.fridgewizard.app.testing.FakeUserPreferencesRepository
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Kamera → tanıma fotoğraf el değiştirmesinin yaşam döngüsü (`repeatOnLifecycle`)
 * ve gezinme yığını kenar durumlarını Robolectric üzerinde doğrular (issue #234).
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CameraHandoffLifecycleTest {

    private class DrivableLifecycleOwner(
        initialState: Lifecycle.State = Lifecycle.State.STARTED,
    ) : LifecycleOwner {
        val registry = LifecycleRegistry(this).apply { currentState = initialState }
        override val lifecycle: Lifecycle get() = registry
    }

    @Test
    fun `kamera efektleri CREATED durumunda toplanmaz, yeniden STARTED olunca yeni ekrana teslim edilir`() =
        runComposeUiTest {
            val photoStore = InMemoryCapturedPhotoStore()
            val cameraViewModel = CameraViewModel(
                dispatchers = DefaultDispatcherProvider(),
                cameraAvailabilityChecker = { true },
                capturedPhotoStore = photoStore,
            )
            val oldOwner = DrivableLifecycleOwner(Lifecycle.State.STARTED)
            val newOwner = DrivableLifecycleOwner(Lifecycle.State.STARTED)
            var recreated by mutableStateOf(false)
            val oldDeliveries = mutableListOf<String>()
            val newDeliveries = mutableListOf<String>()

            setContent {
                FridgeWizardTheme {
                    if (!recreated) {
                        CompositionLocalProvider(LocalLifecycleOwner provides oldOwner) {
                            CameraScreen(
                                onNavigateBack = {},
                                onPhotoCaptured = { token ->
                                    oldDeliveries += token
                                    true
                                },
                                viewModel = cameraViewModel,
                            )
                        }
                    } else {
                        CompositionLocalProvider(LocalLifecycleOwner provides newOwner) {
                            CameraScreen(
                                onNavigateBack = {},
                                onPhotoCaptured = { token ->
                                    newDeliveries += token
                                    true
                                },
                                viewModel = cameraViewModel,
                            )
                        }
                    }
                }
            }
            waitForIdle()

            // Döndürme / arka plan: onStop + onSaveInstanceState sonrası yaşam
            // döngüsü CREATED'a düşer, eski kompozisyon henüz sökülmemiştir.
            runOnIdle { oldOwner.registry.currentState = Lifecycle.State.CREATED }
            waitForIdle()

            val jpegBytes = byteArrayOf(10, 20, 30, 40)
            runOnIdle {
                assertTrue(cameraViewModel.tryBeginCapture())
                cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes)))
            }
            waitForIdle()

            assertTrue("CREATED durumundaki eski ekran fotoğrafı teslim almamalı", oldDeliveries.isEmpty())

            // Yeni Activity STARTED olarak kurulduğunda tamponlanmış PhotoReady
            // yeni ekrana teslim edilmeli ve fotoğraf korunmuş olmalıdır.
            runOnIdle { recreated = true }
            waitForIdle()

            assertEquals("yeni ekran tek jeton teslim almalı", 1, newDeliveries.size)
            val token = newDeliveries.single()
            val stored = photoStore.consume(token)
            assertNotNull("fotoğraf tutucuda korunmuş olmalı", stored)
            assertTrue(stored!!.jpegBytes.contentEquals(byteArrayOf(10, 20, 30, 40)))
        }

    @Test
    fun `teslim basarisiz oldugunda yetim fotograf silinir ve deklansor kilitli kalmaz`() =
        runComposeUiTest {
            val photoStore = InMemoryCapturedPhotoStore()
            val cameraViewModel = CameraViewModel(
                dispatchers = DefaultDispatcherProvider(),
                cameraAvailabilityChecker = { true },
                capturedPhotoStore = photoStore,
            )
            var allowDelivery = false
            val deliveryAttempts = mutableListOf<String>()

            setContent {
                FridgeWizardTheme {
                    CameraScreen(
                        onNavigateBack = {},
                        onPhotoCaptured = { token ->
                            deliveryAttempts += token
                            allowDelivery
                        },
                        viewModel = cameraViewModel,
                    )
                }
            }
            waitForIdle()

            val failedBytes = byteArrayOf(1, 2, 3, 4)
            runOnIdle {
                assertTrue(cameraViewModel.tryBeginCapture())
                cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(failedBytes)))
            }
            waitForIdle()

            assertEquals(1, deliveryAttempts.size)
            assertNull("teslim başarısızsa fotoğraf tutucudan silinmeli", photoStore.consume(deliveryAttempts[0]))
            assertTrue("teslim başarısızsa ham baytlar sıfırlanmalı", failedBytes.all { it == 0.toByte() })
            assertTrue("teslim başarısızsa deklanşör yeniden açılmalı", runOnIdle { cameraViewModel.tryBeginCapture() })

            val succeededBytes = byteArrayOf(5, 6, 7, 8)
            allowDelivery = true
            runOnIdle {
                cameraViewModel.onAction(CameraAction.PhotoCaptured(CapturedPhoto(succeededBytes)))
            }
            waitForIdle()

            assertEquals(2, deliveryAttempts.size)
            assertFalse("teslim onaylandıktan sonra yeni çekim başlamamalı", runOnIdle { cameraViewModel.tryBeginCapture() })
            val stored = photoStore.consume(deliveryAttempts[1])
            assertNotNull(stored)
            assertTrue(stored!!.jpegBytes.contentEquals(byteArrayOf(5, 6, 7, 8)))
        }

    @Test
    fun `kamera teslimi sonrasi RecognitionRoute baslamadan yigindan duserse fotograf temizlenir`() =
        runComposeUiTest {
            val photoStore = InMemoryCapturedPhotoStore()
            var navController: NavHostController? = null
            var cameraViewModel: CameraViewModel? = null
            var deliveredToken = ""
            var recognitionCalls = 0
            val fakeRecognitionRepo = object : IngredientRecognitionRepository {
                override suspend fun recognize(
                    imageBase64: String,
                    language: RecipeLanguage,
                ) = AppResult.success(emptyList<com.fridgewizard.app.core.model.Ingredient>()).also {
                    recognitionCalls++
                }
            }

            setContent {
                FridgeWizardTheme {
                    val controller = rememberNavController()
                    navController = controller
                    NavHost(
                        navController = controller,
                        startDestination = IngredientsRoute,
                        enterTransition = { EnterTransition.None },
                        exitTransition = { ExitTransition.None },
                        popEnterTransition = { EnterTransition.None },
                        popExitTransition = { ExitTransition.None },
                    ) {
                        composable<IngredientsRoute> {}
                        composable<RecognitionRoute> { backStackEntry ->
                            val recognitionVm = ViewModelProvider(
                                backStackEntry,
                                object : ViewModelProvider.Factory {
                                    @Suppress("UNCHECKED_CAST")
                                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                        RecognitionViewModel(
                                            imageEncoder = ImageEncoder { AppResult.success("aGVsbG8=") },
                                            recognitionRepository = fakeRecognitionRepo,
                                            recognitionSession = InMemoryRecognitionSessionRepository(),
                                            userPreferences = FakeUserPreferencesRepository(),
                                            dispatchers = DefaultDispatcherProvider(),
                                            languageProvider = { RecipeLanguage.TURKISH },
                                            savedState = backStackEntry.savedStateHandle,
                                            cameraAvailabilityChecker = { true },
                                            capturedPhotoStore = photoStore,
                                        ) as T
                                },
                            )[RecognitionViewModel::class.java]
                            val capturedPhotoToken by backStackEntry.savedStateHandle
                                .getStateFlow<String?>(KEY_CAMERA_PHOTO_TOKEN, null)
                                .collectAsStateWithLifecycle()
                            LaunchedEffect(capturedPhotoToken) {
                                val token = capturedPhotoToken
                                if (token != null) {
                                    backStackEntry.savedStateHandle.remove<String>(KEY_CAMERA_PHOTO_TOKEN)
                                    recognitionVm.onAction(RecognitionAction.CapturedPhotoReady(token))
                                }
                            }
                        }
                        composable<CameraRoute> { entry ->
                            val camVm = ViewModelProvider(
                                entry,
                                object : ViewModelProvider.Factory {
                                    @Suppress("UNCHECKED_CAST")
                                    override fun <T : ViewModel> create(modelClass: Class<T>): T =
                                        CameraViewModel(
                                            dispatchers = DefaultDispatcherProvider(),
                                            cameraAvailabilityChecker = { true },
                                            capturedPhotoStore = photoStore,
                                        ) as T
                                },
                            )[CameraViewModel::class.java]
                            cameraViewModel = camVm
                            CameraScreen(
                                onNavigateBack = {
                                    if (controller.currentBackStackEntry?.id == entry.id) {
                                        controller.popBackStack()
                                    }
                                },
                                onPhotoCaptured = { token ->
                                    deliveredToken = token
                                    val delivered = controller.deliverCapturedPhotoAndPop(entry.id, token)
                                    if (delivered) {
                                        // Pop geçişi başlarken kullanıcı hızlıca ikinci kez Geri'ye
                                        // basıyor; RecognitionRoute LaunchedEffect çalışmadan
                                        // yığından düşüyor.
                                        controller.popBackStack()
                                    }
                                    delivered
                                },
                                viewModel = camVm,
                            )
                        }
                    }
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle { controller.navigate(RecognitionRoute) }
            waitForIdle()
            runOnIdle { controller.navigate(CameraRoute) }
            waitForIdle()

            val jpegBytes = byteArrayOf(50, 60, 70, 80)
            runOnIdle {
                val camVm = requireNotNull(cameraViewModel)
                assertTrue(camVm.tryBeginCapture())
                camVm.onAction(CameraAction.PhotoCaptured(CapturedPhoto(jpegBytes)))
            }
            waitForIdle()

            assertTrue("jeton teslim edilmiş olmalı", deliveredToken.isNotEmpty())
            assertEquals(
                IngredientsRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            assertEquals("tanıma başlamamış olmalı", 0, recognitionCalls)
            assertNull("yığından düşen tanıma ekranının fotoğrafı yetim kalmamalı", photoStore.consume(deliveredToken))
            assertTrue("yetim kalmaması için ham baytlar sıfırlanmalı", jpegBytes.all { it == 0.toByte() })
        }
}
