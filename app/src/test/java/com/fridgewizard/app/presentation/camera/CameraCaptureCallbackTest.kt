package com.fridgewizard.app.presentation.camera

import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import com.fridgewizard.app.core.common.AppError
import com.fridgewizard.app.domain.model.CapturedPhoto
import java.lang.reflect.Proxy
import java.util.concurrent.Executor
import java.util.concurrent.Executors
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [createInMemoryCaptureCallback] yaşam döngüsü, döndürme ve iş parçacığı
 * testleri (issue #234).
 */
class CameraCaptureCallbackTest {

    private fun fakeImageProxy(closed: AtomicBoolean): ImageProxy =
        Proxy.newProxyInstance(
            ImageProxy::class.java.classLoader,
            arrayOf(ImageProxy::class.java),
        ) { _, method, _ ->
            when (method.name) {
                "close" -> {
                    closed.set(true)
                    null
                }
                else -> null
            }
        } as ImageProxy

    @Test
    fun `onCaptureSuccess JPEG kopyasini arka plan yurutucusunde yapar sonucu mainExecutor'da teslim eder`() {
        val backgroundExecutor = Executors.newSingleThreadExecutor()
        val mainTasks = mutableListOf<Runnable>()
        val mainExecutor = Executor { runnable -> mainTasks += runnable }
        val extractorThread = AtomicReference<Thread?>(null)
        val delivered = AtomicReference<CapturedPhoto?>(null)
        val done = CountDownLatch(1)
        val callerThread = Thread.currentThread()
        val closed = AtomicBoolean(false)

        val callback = createInMemoryCaptureCallback(
            mainExecutor = mainExecutor,
            isActive = { true },
            onCaptured = { photo -> delivered.set(photo) },
            onCancelled = {},
            onError = {},
            extractor = { image ->
                extractorThread.set(Thread.currentThread())
                image.close()
                CapturedPhoto(byteArrayOf(10, 20, 30), rotationDegrees = 90)
            },
        )

        try {
            backgroundExecutor.execute {
                callback.onCaptureSuccess(fakeImageProxy(closed))
                done.countDown()
            }
            assertTrue("arka plan kopyası zamanında bitmeli", done.await(5, TimeUnit.SECONDS))
            assertTrue("ImageProxy kapatılmalı", closed.get())
            assertNotNull(extractorThread.get())
            assertNotEquals(
                "JPEG kopyası çağıran (ana) iş parçacığında yapılmamalı",
                callerThread,
                extractorThread.get(),
            )
            assertNull("mainExecutor çalışmadan önce teslimat olmamalı", delivered.get())

            mainTasks.forEach(Runnable::run)

            assertNotNull("sonuç mainExecutor üzerinde teslim edilmeli", delivered.get())
            assertTrue(delivered.get()!!.jpegBytes.contentEquals(byteArrayOf(10, 20, 30)))
        } finally {
            backgroundExecutor.shutdownNow()
        }
    }

    @Test
    fun `dondurme sirasinda ERROR_CAMERA_CLOSED geldiginde onCancelled cagirilir hata gosterilmez`() {
        val directExecutor = Executor { it.run() }
        var cancelledCount = 0
        var lastError: AppError? = null

        val callback = createInMemoryCaptureCallback(
            mainExecutor = directExecutor,
            isActive = { true },
            onCaptured = {},
            onCancelled = { cancelledCount++ },
            onError = { lastError = it },
        )

        callback.onError(ImageCaptureException(ImageCapture.ERROR_CAMERA_CLOSED, "closed", null))

        assertEquals("kamera kapanmasında onCancelled çağrılmalı", 1, cancelledCount)
        assertNull("kamera kapanmasında hata gösterilmemeli", lastError)

        callback.onError(ImageCaptureException(ImageCapture.ERROR_CAPTURE_FAILED, "failed", null))
        assertEquals(AppError.ImageUnreadable, lastError)
    }

    @Test
    fun `ViewModel temizlendiginde gelen sonuc ImageProxy'yi kapatir veya tamponu sifirlar`() {
        val closedBeforeExtract = AtomicBoolean(false)
        var capturedCount = 0
        val callbackInactiveBeforeExtract = createInMemoryCaptureCallback(
            mainExecutor = Executor { it.run() },
            isActive = { false },
            onCaptured = { capturedCount++ },
            onCancelled = {},
            onError = {},
            extractor = { error("pasif durumda extractor çağrılmamalı") },
        )

        callbackInactiveBeforeExtract.onCaptureSuccess(fakeImageProxy(closedBeforeExtract))

        assertTrue("pasif durumda ImageProxy doğrudan kapatılmalı", closedBeforeExtract.get())
        assertEquals(0, capturedCount)

        // Kopya bittikten sonra ama mainExecutor teslimatından önce ViewModel temizlenirse tampon sıfırlanmalı.
        val active = AtomicBoolean(true)
        val pendingMainTasks = mutableListOf<Runnable>()
        val rawBytes = byteArrayOf(5, 6, 7)
        val closedDuringExtract = AtomicBoolean(false)
        val callbackDeactivatedBeforeDelivery = createInMemoryCaptureCallback(
            mainExecutor = Executor { pendingMainTasks += it },
            isActive = active::get,
            onCaptured = { capturedCount++ },
            onCancelled = {},
            onError = {},
            extractor = { image ->
                image.close()
                CapturedPhoto(rawBytes)
            },
        )

        callbackDeactivatedBeforeDelivery.onCaptureSuccess(fakeImageProxy(closedDuringExtract))
        active.set(false)
        pendingMainTasks.forEach(Runnable::run)

        assertTrue(closedDuringExtract.get())
        assertEquals("pasifleşmiş ViewModel'e teslimat yapılmamalı", 0, capturedCount)
        assertTrue("teslim edilmeyen tampon sıfırlanmalı", rawBytes.all { it == 0.toByte() })
    }
}
