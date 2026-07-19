package com.fridgewizard.app

import android.os.Bundle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.fridgewizard.app.presentation.navigation.FridgeWizardNavHost
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import dagger.hilt.android.AndroidEntryPoint

// AppCompatActivity: uygulama içi dil seçimi (setApplicationLocales) API 33
// altında yalnızca AppCompat üzerinden çalışır.
@AndroidEntryPoint
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FridgeWizardTheme {
                FridgeWizardNavHost()
            }
        }
    }
}
