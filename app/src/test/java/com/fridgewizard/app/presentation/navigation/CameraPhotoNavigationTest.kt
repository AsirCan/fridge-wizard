package com.fridgewizard.app.presentation.navigation

import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Kamera → Tanıma fotoğraf jetonu teslimatının tek seferlik olduğunu doğrular (issue #234).
 *
 * Çift dokunuş veya geçiş sırasında ikinci bir [deliverCapturedPhotoAndPop] çağrısı
 * gelirse alttaki `RecognitionRoute` yanlışlıkla yığından düşürülmemelidir.
 */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class CameraPhotoNavigationTest {

    @Test
    fun `cift teslimat cagrisinda tanima ekrani kapatilmaz ve jeton yalniz bir kez yazilir`() =
        runComposeUiTest {
            var navController: NavHostController? = null

            setContent {
                val controller = rememberNavController()
                navController = controller
                NavHost(
                    navController = controller,
                    startDestination = IngredientsRoute,
                ) {
                    composable<IngredientsRoute> {}
                    composable<RecognitionRoute> {}
                    composable<CameraRoute> {}
                }
            }
            waitForIdle()

            val controller = requireNotNull(navController)
            runOnIdle {
                controller.navigate(RecognitionRoute)
                controller.navigate(CameraRoute)
            }
            waitForIdle()

            val cameraEntryId = runOnIdle { controller.currentBackStackEntry?.id }
            assertNotNull(cameraEntryId)

            val firstResult = runOnIdle {
                controller.deliverCapturedPhotoAndPop(
                    cameraEntryId = cameraEntryId!!,
                    photoToken = "token-1",
                )
            }
            val secondResult = runOnIdle {
                controller.deliverCapturedPhotoAndPop(
                    cameraEntryId = cameraEntryId!!,
                    photoToken = "token-2",
                )
            }
            waitForIdle()

            assertTrue("ilk teslimat başarılı olmalı", firstResult)
            assertFalse("ikinci teslimat reddedilmeli", secondResult)
            assertEquals(
                "tanıma ekranı kapatılmamalı",
                RecognitionRoute::class.qualifiedName,
                runOnIdle { controller.currentDestination?.route },
            )
            assertEquals(
                "ilk jeton tanıma ekranına yazılmış olmalı",
                "token-1",
                runOnIdle {
                    controller.currentBackStackEntry?.savedStateHandle?.get<String>(KEY_CAMERA_PHOTO_TOKEN)
                },
            )
        }
}
