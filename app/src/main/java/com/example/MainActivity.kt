package com.example

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Surface
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.state.AuthManager
import com.example.robotoperator.state.RobotStateHolder
import com.example.robotoperator.ui.MainScaffold
import com.example.robotoperator.ui.screens.auth.LoginScreen
import com.example.robotoperator.ui.screens.auth.WelcomeScreen
import com.example.robotoperator.ui.screens.server.ServerSettingsScreen
import com.example.ui.theme.PureWhite
import com.example.ui.theme.RobotOperatorTheme

class MainActivity : ComponentActivity() {

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        offerQrLink(intent)
    }

    /** A camera/QR reader opened smartmate://verify?... : hand it to the delivery screen (validated there). */
    private fun offerQrLink(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            com.example.robotoperator.data.model.QrScanInbox.offer(intent.dataString)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        offerQrLink(intent)

        setContent {
            RobotOperatorTheme {
                Surface(
                    modifier = Modifier
                        .fillMaxSize()
                        .safeDrawingPadding(),
                    color = PureWhite
                ) {
                    OperatorAppRoot(
                        settingsStore = remember { ServerSettingsStore(applicationContext) }
                    )
                }
            }
        }
    }
}

@Composable
fun OperatorAppRoot(settingsStore: ServerSettingsStore) {
    val apiClient = remember(settingsStore) { ApiClient(settingsStore) }
    val authManager = remember(apiClient) { AuthManager(apiClient) }
    val stateHolder = remember { RobotStateHolder() }

    val isAuthenticated by authManager.isAuthenticated.collectAsState()
    var showServerSettingsOnAuth by remember { mutableStateOf(false) }
    var pendingRole by rememberSaveable { mutableStateOf<String?>(null) }
    if (isAuthenticated) {
        MainScaffold(
            settingsStore = settingsStore,
            apiClient = apiClient,
            authManager = authManager,
            stateHolder = stateHolder,
            onLoggedOut = {
                showServerSettingsOnAuth = false
                pendingRole = null
            }
        )
    } else {
        if (showServerSettingsOnAuth) {
            BackHandler {
                showServerSettingsOnAuth = false
            }
            ServerSettingsScreen(
                settingsStore = settingsStore,
                apiClient = apiClient,
                canNavigateBack = true,
                onNavigateBack = { showServerSettingsOnAuth = false },
                onSaved = {
                    showServerSettingsOnAuth = false
                }
            )
        } else if (pendingRole == null) {
            WelcomeScreen(
                settingsStore = settingsStore,
                onChooseRole = { pendingRole = it },
                onNavigateServerSettings = {
                    showServerSettingsOnAuth = true
                }
            )
        } else {
            LoginScreen(
                authManager = authManager,
                settingsStore = settingsStore,
                onNavigateServerSettings = {
                    showServerSettingsOnAuth = true
                },
                onLoginSuccess = {
                    // isAuthenticated updates automatically
                    pendingRole = null
                },
                initialRole = pendingRole,
                onBackToWelcome = { pendingRole = null }
            )
        }
    }
}
