package com.fridgewizard.app

import android.app.Application
import com.fridgewizard.app.presentation.common.StartupCacheCleaner
import dagger.hilt.android.HiltAndroidApp
import java.io.File
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

@HiltAndroidApp
class FridgeWizardApplication : Application() {

    private val startupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Testlerin açılış temizliğinin tamamlanmasını beklemesi için son başlatılan iş. */
    @Volatile
    internal var startupCleanupJob: Job? = null
        private set

    override fun onCreate() {
        super.onCreate()
        scheduleStartupCacheCleanup()
    }

    /**
     * Eski sürümlerden kalmış kamera artıklarını ve 24 saatten eski paylaşım
     * görsellerini ana iş parçacığını bloklamadan temizler (issue #234).
     *
     * `cacheDir` çağrısı da IO coroutine'i içinde yapılır; aksi hâlde ilk açılışta
     * `mkdirs()` ana iş parçacığında disk yazımına yol açar.
     */
    internal fun scheduleStartupCacheCleanup(
        dispatcher: CoroutineDispatcher = Dispatchers.IO,
        cacheDirProvider: () -> File = { cacheDir },
    ): Job {
        val job = startupScope.launch(dispatcher) {
            StartupCacheCleaner.clean(cacheDirProvider())
        }
        startupCleanupJob = job
        return job
    }
}
