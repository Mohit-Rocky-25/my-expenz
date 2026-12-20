package com.myexpenz.app

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myexpenz.app.ui.navigation.MyExpenzNavHost
import com.myexpenz.app.ui.state.MainViewModel
import com.myexpenz.app.ui.theme.MyExpenzTheme

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            MyExpenzTheme(themePreference = uiState.preferences.themePreference) {
                if (uiState.isReady) {
                    MyExpenzNavHost(
                        uiState = uiState,
                        viewModel = viewModel,
                        onShareCsv = { csvContent -> shareCsv(csvContent) },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        // Always refresh the genuine Android notification listener status on foreground return
        viewModel.refreshPermissionStatus()
    }

    private fun shareCsv(csvContent: String) {
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/csv"
            putExtra(Intent.EXTRA_SUBJECT, "My Expenz Transactions Export")
            putExtra(Intent.EXTRA_TEXT, csvContent)
        }
        startActivity(Intent.createChooser(shareIntent, "Export My Expenz CSV"))
    }
}
