package com.fridgewizard.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.fridgewizard.app.core.model.ThemeMode
import com.fridgewizard.app.presentation.main.MainViewModel
import com.fridgewizard.app.presentation.navigation.FridgeWizardNavHost
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import com.fridgewizard.app.ui.theme.resolvesToDarkTheme
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity: uygulama içi dil seçimi (setApplicationLocales) API 33
// altında yalnızca AppCompat üzerinden çalışır.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            // Başlangıç değeri `SYSTEM`: DataStore'dan ilk değer gelene kadar
            // sistem temasına uyulur. Sabit bir açık/koyu ile başlansaydı koyu
            // tema kullanan kullanıcı her açılışta bir kare beyaz görürdü.
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle(
                initialValue = ThemeMode.SYSTEM,
            )
            // Eşleme burada değil `resolvesToDarkTheme` içinde (issue #160):
            // aktivite kabuğu hiçbir JVM kapısında koşmadığı için buradaki
            // mantık denetimsiz kalıyordu. Kabukta mantık bırakmamak kural.
            FridgeWizardTheme(darkTheme = themeMode.resolvesToDarkTheme()) {
                FridgeWizardNavHost()
            }
        }
    }
}
