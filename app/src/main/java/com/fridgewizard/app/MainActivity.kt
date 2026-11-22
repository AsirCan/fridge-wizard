package com.fridgewizard.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.presentation.main.MainViewModel
import com.fridgewizard.app.presentation.navigation.AppStartViewModel
import com.fridgewizard.app.presentation.navigation.FridgeWizardNavHost
import com.fridgewizard.app.presentation.share.IncomingShareParser
import com.fridgewizard.app.presentation.share.IncomingShareViewModel
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.resolvesToDarkTheme
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity: uygulama içi dil seçimi (setApplicationLocales) API 33
// altında yalnızca AppCompat üzerinden çalışır.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()
    private val appStartViewModel: AppStartViewModel by viewModels()
    private val incomingShareViewModel: IncomingShareViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        // Sistem açılış ekranı super.onCreate öncesinde kurulur; böylece
        // postSplashScreenTheme ana temaya temiz geçiş yapar (issue #239).
        val splashScreen = installSplashScreen()
        super.onCreate(savedInstanceState)
        // Başlangıç hedefi okunurken (AppStartState.LOADING) açılış ekranı
        // kompozisyon dışında, ana iş parçacığını bloklamadan tutulur.
        val startViewModel = appStartViewModel
        splashScreen.setKeepOnScreenCondition(startViewModel::shouldKeepSplashOnScreen)
        enableEdgeToEdge()
        // Gelen ACTION_SEND paylaşımının ayrıştırılması ve süreç ölümü/geçmiş
        // elemesi saf `IncomingShareParser` içinde yapılır (ADR-0014 Karar 7, #195).
        dispatchIncomingShare(intent, isRestoredInstance = savedInstanceState != null)
        setContent {
            // Başlangıç değeri `SYSTEM`: DataStore'dan ilk değer gelene kadar
            // sistem temasına uyulur. Sabit bir açık/koyu ile başlansaydı koyu
            // tema kullanan kullanıcı her açılışta bir kare beyaz görürdü.
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            val pendingShare by incomingShareViewModel.pendingShare.collectAsStateWithLifecycle()
            // Eşleme burada değil `resolvesToDarkTheme` içinde (issue #160):
            // aktivite kabuğu hiçbir JVM kapısında koşmadığı için buradaki
            // mantık denetimsiz kalıyordu. Kabukta mantık bırakmamak kural.
            FridgeWizardTheme(darkTheme = themeMode.resolvesToDarkTheme()) {
                FridgeWizardNavHost(
                    appStartViewModel = startViewModel,
                    pendingShare = pendingShare,
                    onConsumePendingShare = incomingShareViewModel::consume,
                )
            }
        }
    }

    /**
     * `singleTask` örneği açıkken gelen yeni paylaşım niyetlerini yakalar
     * (ADR-0014 Karar 7, #195). `setIntent(intent)` ile aktivitenin güncel
     * niyeti yenilenir.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        dispatchIncomingShare(intent, isRestoredInstance = false)
    }

    private fun dispatchIncomingShare(intent: Intent?, isRestoredInstance: Boolean) {
        IncomingShareParser.parse(
            action = intent?.action,
            mimeType = intent?.type,
            sharedText = intent.readSharedTextOrNull(),
            flags = intent?.flags ?: 0,
            isRestoredInstance = isRestoredInstance,
        )?.let(incomingShareViewModel::submit)
    }

    /**
     * Dışa açık (`exported="true"`) aktiviteye gelen niyetin ekstraları
     * güvenilmez girdidir: bozuk veya kötü niyetli ekstralar
     * (`BadParcelableException`, `RuntimeException`) `onCreate`/`onNewIntent`
     * içinde uygulamayı çökertmemeli. Hata durumunda `null` dönülür ve karar
     * ("adres yok" paylaşımı) yine [IncomingShareParser]'da verilir.
     */
    private fun Intent?.readSharedTextOrNull(): CharSequence? =
        runCatching { this?.getCharSequenceExtra(Intent.EXTRA_TEXT) }.getOrNull()
}
