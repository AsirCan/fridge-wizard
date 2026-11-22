package com.fridgewizard.app.presentation.common

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.fridgewizard.app.FridgeWizardApplication
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.StandardTestDispatcher
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * Uygulama açılışında önbellek dizinindeki geçici görsel artıklarının
 * temizlendiğini Robolectric üzerinde doğrular (issue #234).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [34])
class StartupCacheCleanerTest {

    private lateinit var context: Context
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cacheDir = context.cacheDir
        // Önceki testlerden kalan dosyaları temizle.
        cacheDir.listFiles().orEmpty().forEach { it.deleteRecursively() }
    }

    @Test
    fun `eski surumden kalmis capture dosyalari temizlenir ilgisiz dosyalar korunur`() {
        val oldCapture1 = File(cacheDir, "capture_20260101_120000.jpg").apply { writeBytes(byteArrayOf(1, 2)) }
        val oldCapture2 = File(cacheDir, "capture_20261120_091500.jpg").apply { writeBytes(byteArrayOf(3, 4)) }
        val unrelatedFile = File(cacheDir, "other_cache.tmp").apply { writeText("keep") }

        StartupCacheCleaner.clean(cacheDir)

        assertFalse("capture_1 silinmeli", oldCapture1.exists())
        assertFalse("capture_2 silinmeli", oldCapture2.exists())
        assertTrue("ilgisiz önbellek dosyası korunmalı", unrelatedFile.exists())
    }

    @Test
    fun `share_images icinde 24 saatten eski dosyalar silinir yeni olusturulan korunur`() {
        val nowMillis = 1_800_000_000_000L
        val shareDir = File(cacheDir, StartupCacheCleaner.SHARE_IMAGES_DIR).apply { mkdirs() }
        val expiredFile = File(shareDir, "recipe_old.jpg").apply {
            writeBytes(byteArrayOf(1))
            assertTrue(setLastModified(nowMillis - StartupCacheCleaner.SHARE_IMAGE_MAX_AGE_MILLIS - 60_000L))
        }
        val boundaryExpiredFile = File(shareDir, "recipe_exact_24h.jpg").apply {
            writeBytes(byteArrayOf(2))
            assertTrue(setLastModified(nowMillis - StartupCacheCleaner.SHARE_IMAGE_MAX_AGE_MILLIS))
        }
        val freshFile = File(shareDir, "recipe_fresh.jpg").apply {
            writeBytes(byteArrayOf(3))
            assertTrue(setLastModified(nowMillis - 60_000L))
        }

        StartupCacheCleaner.clean(cacheDir = cacheDir, nowMillis = nowMillis)

        assertFalse("24 saatten eski paylaşım görseli silinmeli", expiredFile.exists())
        assertFalse("tam 24 saatlik paylaşım görseli silinmeli", boundaryExpiredFile.exists())
        assertTrue(
            "yeni oluşturulan paylaşım görseli intent'in okuyabilmesi için korunmalı",
            freshFile.exists(),
        )
    }

    @Test
    fun `share_images dizini yoksa temizlik hata vermez`() {
        val captureFile = File(cacheDir, "capture_legacy.jpg").apply { writeBytes(byteArrayOf(9)) }
        val shareDir = File(cacheDir, StartupCacheCleaner.SHARE_IMAGES_DIR)
        assertFalse(shareDir.exists())

        StartupCacheCleaner.clean(cacheDir)

        assertFalse(captureFile.exists())
    }

    @Test
    fun `FridgeWizardApplication acilista cache temizligini calistirir`() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<FridgeWizardApplication>()
        // Application.onCreate() başlangıçta temizliği zamanlamış olmalı.
        val initialJob = app.startupCleanupJob
        assertNotNull("onCreate açılış temizliği işini başlatmalı", initialJob)
        initialJob?.join()

        val legacyCapture = File(app.cacheDir, "capture_20250901_080000.jpg").apply {
            writeBytes(byteArrayOf(7, 8))
        }
        val shareDir = File(app.cacheDir, StartupCacheCleaner.SHARE_IMAGES_DIR).apply { mkdirs() }
        val staleShare = File(shareDir, "recipe_stale.jpg").apply {
            writeBytes(byteArrayOf(5))
            assertTrue(
                setLastModified(
                    System.currentTimeMillis() - StartupCacheCleaner.SHARE_IMAGE_MAX_AGE_MILLIS - 3_600_000L,
                ),
            )
        }
        val recentShare = File(shareDir, "recipe_recent.jpg").apply {
            writeBytes(byteArrayOf(6))
            assertTrue(setLastModified(System.currentTimeMillis()))
        }

        app.scheduleStartupCacheCleanup().join()

        assertFalse("açılış temizliği capture_* dosyasını silmeli", legacyCapture.exists())
        assertFalse("açılış temizliği eski paylaşım görselini silmeli", staleShare.exists())
        assertTrue("açılış temizliği yeni paylaşım görselini korumalı", recentShare.exists())
    }

    @Test
    fun `scheduleStartupCacheCleanup cacheDir erisimini ana is parcaciginda degil IO dispatcher'da yapar`() =
        runBlocking {
            val app = ApplicationProvider.getApplicationContext<FridgeWizardApplication>()
            val pausedDispatcher = StandardTestDispatcher()
            val accessedSynchronously = AtomicBoolean(false)

            val pausedJob = app.scheduleStartupCacheCleanup(
                dispatcher = pausedDispatcher,
                cacheDirProvider = {
                    accessedSynchronously.set(true)
                    app.cacheDir
                },
            )
            assertFalse(
                "cacheDir scheduleStartupCacheCleanup çağrısı sırasında senkron okunmamalı",
                accessedSynchronously.get(),
            )
            pausedDispatcher.scheduler.advanceUntilIdle()
            pausedJob.join()
            assertTrue("cacheDir verilen dispatcher'da okunmalı", accessedSynchronously.get())

            val accessedThread = AtomicReference<Thread?>(null)
            app.scheduleStartupCacheCleanup(
                dispatcher = Dispatchers.IO,
                cacheDirProvider = {
                    accessedThread.set(Thread.currentThread())
                    app.cacheDir
                },
            ).join()
            assertNotNull(accessedThread.get())
            assertNotEquals(
                "cacheDir erişimi ana iş parçacığında yapılmamalı",
                Looper.getMainLooper().thread,
                accessedThread.get(),
            )
        }
}
