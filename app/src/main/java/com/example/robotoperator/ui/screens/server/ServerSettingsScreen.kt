package com.example.robotoperator.ui.screens.server

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.prefs.BackendEnvironment
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerSettingsScreen(
    settingsStore: ServerSettingsStore,
    apiClient: ApiClient,
    canNavigateBack: Boolean,
    allowEndpointChanges: Boolean = true,
    onNavigateBack: () -> Unit,
    onSaved: () -> Unit
) {
    var selectedEnvironment by rememberSaveable { mutableStateOf(settingsStore.selectedEnvironment) }
    var urlInput by rememberSaveable {
        mutableStateOf(selectedEnvironment?.let(settingsStore::endpointFor).orEmpty())
    }
    var isTesting by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    // The addresses the backend says it answers on.
    var networkUrls by remember { mutableStateOf<List<String>?>(null) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(Unit) {
        networkUrls = runCatching {
            apiClient.getService().getNetworkInfo().urls
        }.getOrNull()
    }
    val normalizedEndpoint = selectedEnvironment?.let { environment ->
        runCatching { settingsStore.validateEndpoint(urlInput, environment) }.getOrNull()
    }
    val endpointError = when {
        selectedEnvironment == null -> "Choose an environment before configuring an endpoint."
        urlInput.isBlank() -> "Enter an HTTPS backend endpoint."
        normalizedEndpoint == null -> runCatching {
            settingsStore.validateEndpoint(urlInput, selectedEnvironment!!)
        }.exceptionOrNull()?.message ?: "Endpoint is invalid for this environment."
        else -> null
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "SERVER SETTINGS",
                        style = SmartMateType.headlineSm,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    if (canNavigateBack) {
                        IconButton(
                            onClick = onNavigateBack,
                            modifier = Modifier.testTag("back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back",
                                tint = TextPrimary
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = PureWhite,
                    titleContentColor = TextPrimary
                )
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(Spacing.screen),
            verticalArrangement = Arrangement.spacedBy(Spacing.lg)
        ) {
            Card(
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.lg),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    Text(
                        text = "ENVIRONMENT",
                        style = SmartMateType.labelMono,
                        color = TextSecondary
                    )

                    Text(
                        text = "No environment is used until you select it and save an endpoint. Production is never selected automatically.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        BackendEnvironment.entries.forEach { environment ->
                            FilterChip(
                                selected = selectedEnvironment == environment,
                                onClick = {
                                    selectedEnvironment = environment
                                    urlInput = settingsStore.endpointFor(environment).orEmpty()
                                    testResult = null
                                },
                                enabled = allowEndpointChanges,
                                label = { Text(environment.label) },
                                modifier = Modifier.testTag("environment_${environment.name.lowercase()}_chip")
                            )
                        }
                    }

                    selectedEnvironment?.let { environment ->
                        Text(
                            text = when (environment) {
                                BackendEnvironment.DEVELOPMENT -> "Use HTTP only for loopback/emulator hosts. Other Development hosts must use HTTPS."
                                BackendEnvironment.STAGING -> "Staging endpoints must use HTTPS."
                                BackendEnvironment.PRODUCTION -> "Production endpoints must use HTTPS. Saving this selection enables production access."
                            },
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                    }

                    Text(
                        text = "Backend endpoint URL",
                        style = SmartMateType.labelMd,
                        color = TextPrimary
                    )

                    OutlinedTextField(
                        value = urlInput,
                        onValueChange = {
                            urlInput = it
                            testResult = null
                        },
                        enabled = allowEndpointChanges && selectedEnvironment != null,
                        label = { Text("${selectedEnvironment?.label ?: "Backend"} endpoint") },
                        placeholder = {
                            Text(
                                if (selectedEnvironment == BackendEnvironment.DEVELOPMENT)
                                    "http://127.0.0.1:8021 or https://192.168.4.2:8021"
                                else "https://backend.example"
                            )
                        },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        shape = RoundedCornerShape(Radius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("server_url_input")
                    )

                    // Quick picks: the two demo paths, plus the addresses the
                    // backend says it answers on.
                    Text(
                        text = "QUICK PICKS",
                        style = SmartMateType.labelMono,
                        color = TextSecondary
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        listOf(
                            "USB cable" to "http://127.0.0.1:8021",
                            "Laptop on Wi-Fi" to "https://192.168.4.2:8021"
                        ).forEach { (label, url) ->
                            AssistChip(
                                onClick = {
                                    urlInput = url
                                    testResult = null
                                    selectedEnvironment = BackendEnvironment.DEVELOPMENT
                                },
                                enabled = allowEndpointChanges,
                                label = { Text(label, style = SmartMateType.labelMd) }
                            )
                        }
                    }
                    networkUrls?.let { urls ->
                        if (urls.isNotEmpty()) {
                            Text(
                                text = "This backend answers on:",
                                style = SmartMateType.bodySm,
                                color = TextSecondary
                            )
                            urls.forEach { url ->
                                TextButton(
                                    onClick = {
                                        urlInput = url
                                        testResult = null
                                        selectedEnvironment = BackendEnvironment.DEVELOPMENT
                                    },
                                    enabled = allowEndpointChanges,
                                    modifier = Modifier.testTag("network_pick_${url.hashCode()}")
                                ) {
                                    Text(url, style = SmartMateType.monoSm, color = ActionBlue)
                                }
                            }
                        }
                    }
                    Text(
                        text = "USB: run `adb reverse tcp:8021 tcp:8021`. SMART-MATE Wi-Fi: use HTTPS and a laptop certificate trusted by this phone; reserve 192.168.4.2 for the laptop or enter its actual address and matching certificate.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )

                    if (endpointError != null) {
                        Text(
                            text = endpointError,
                            color = StatusRed,
                            style = SmartMateType.bodySm
                        )
                    }

                    if (!allowEndpointChanges) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                            verticalAlignment = Alignment.Top
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = null,
                                tint = StatusAmber,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Changing the endpoint while signed in is disabled. Sign out first to switch servers.",
                                color = StatusAmber,
                                style = SmartMateType.bodySm,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            scope.launch {
                                isTesting = true
                                testResult = null
                                try {
                                    val environment = requireNotNull(selectedEnvironment)
                                    settingsStore.saveEndpoint(environment, urlInput)
                                    val started = System.currentTimeMillis()
                                    val health = apiClient.getService().checkHealth()
                                    val elapsed = System.currentTimeMillis() - started
                                    if (health.status == "ok") {
                                        testResult = Pair(true, "200 OK · FastAPI backend reachable ($elapsed ms)")
                                    } else {
                                        testResult = Pair(false, "Server status: ${health.status}")
                                    }
                                } catch (t: Throwable) {
                                    val parsed = ApiErrorParser.parse(t)
                                    testResult = Pair(false, parsed.message)
                                } finally {
                                    isTesting = false
                                }
                            }
                        },
                        enabled = allowEndpointChanges && normalizedEndpoint != null && !isTesting,
                        shape = RoundedCornerShape(Radius.md),
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("test_connection_button")
                    ) {
                        if (isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(16.dp),
                                strokeWidth = 2.dp,
                                color = ActionBlue
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Testing connection...")
                        } else {
                            Text("Test connection", color = ActionBlue)
                        }
                    }

                    testResult?.let { (success, msg) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.xs))
                                .background(if (success) StatusGreenBg else StatusRedBg)
                                .border(
                                    1.dp,
                                    if (success) StatusGreenBorder else StatusRedBorder,
                                    RoundedCornerShape(Radius.xs)
                                )
                                .padding(Spacing.md),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = if (success) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = if (success) "Success" else "Error",
                                tint = if (success) StatusGreen else StatusRed,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = msg,
                                color = if (success) StatusGreen else StatusRed,
                                style = SmartMateType.monoSm
                            )
                        }
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                OutlinedButton(
                    onClick = {
                        selectedEnvironment = null
                        urlInput = ""
                        testResult = null
                    },
                    enabled = allowEndpointChanges && !isTesting,
                    shape = RoundedCornerShape(Radius.md),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("clear_server_button")
                ) {
                    Text("Clear", style = SmartMateType.labelLg, color = ActionBlue)
                }
                Button(
                    onClick = {
                        val environment = selectedEnvironment ?: return@Button
                        settingsStore.saveEndpoint(environment, urlInput)
                        onSaved()
                    },
                    enabled = allowEndpointChanges && normalizedEndpoint != null,
                    shape = RoundedCornerShape(Radius.md),
                    colors = ButtonDefaults.buttonColors(containerColor = ActionBlue),
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 48.dp)
                        .testTag("save_server_button")
                ) {
                    Text(
                        text = "Save",
                        style = SmartMateType.labelLg
                    )
                }
            }
        }
    }
}
