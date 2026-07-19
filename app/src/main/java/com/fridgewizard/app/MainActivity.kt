package com.fridgewizard.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.fridgewizard.app.presentation.navigation.FridgeWizardNavHost
import com.fridgewizard.app.ui.theme.FridgeWizardTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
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
