package com.example.robotoperator.ui.screens.auth

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.state.AuthManager
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.StatusRed
import com.example.ui.theme.StatusRedBg
import com.example.ui.theme.StatusRedBorder
import com.example.ui.theme.SurfaceCanvas
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * Sign-in screen for a chosen portal.
 *
 * [initialRole] selects the portal directly (from [WelcomeScreen]). When it is null the screen
 * shows the role cards inline, which keeps the screen self-contained for previews and tests.
 * The role is only a portal choice; [AuthManager] still checks the server-assigned role.
 */
@Composable
fun LoginScreen(
    authManager: AuthManager,
    settingsStore: ServerSettingsStore,
    onNavigateServerSettings: () -> Unit,
    onLoginSuccess: () -> Unit,
    initialRole: String? = null,
    onBackToWelcome: (() -> Unit)? = null
) {
    var selectedRole by rememberSaveable(initialRole) { mutableStateOf(initialRole) }
    var registering by rememberSaveable { mutableStateOf(false) }
    var email by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var validationError by remember { mutableStateOf<String?>(null) }
    val authError by authManager.authError.collectAsState()
    val scope = rememberCoroutineScope()
    val isAdmin = selectedRole == "ADMIN"
    // The design's footer states the backend's state, so it is probed rather
    // than assumed: "ONLINE" only when the health endpoint answers.
    var backendOnline by remember { mutableStateOf(false) }
    LaunchedEffect(settingsStore.serverUrl) {
        backendOnline = false
        if (!settingsStore.isConfigured) return@LaunchedEffect
        backendOnline = runCatching {
            ApiClient(settingsStore).getService().checkHealth().status == "ok"
        }.getOrDefault(false)
    }

    fun chooseRole(role: String?) {
        if (loading) return
        selectedRole = role
        registering = false
        email = ""
        name = ""
        password = ""
        showPassword = false
        validationError = null
        authManager.clearError()
    }

    fun leavePortal() {
        if (loading) return
        val back = onBackToWelcome
        if (back != null) back() else chooseRole(null)
    }

    fun submit() {
        val role = selectedRole ?: return
        if (loading) return
        validationError = when {
            !settingsStore.isConfigured -> "Your organization’s connection has not been set up. Ask your administrator to open Connection settings."
            email.isBlank() || !android.util.Patterns.EMAIL_ADDRESS.matcher(email.trim()).matches() -> "Enter a valid email address."
            password.isBlank() -> "Enter your password."
            registering && name.isBlank() -> "Enter your full name."
            registering && password.length < 6 -> "Use at least 6 characters for your password."
            else -> null
        }
        if (validationError != null) return
        loading = true
        scope.launch {
            try {
                val success = if (registering && role == "USER") {
                    authManager.register(name, email, password)
                } else {
                    authManager.login(email, password, expectedRole = role)
                }
                if (success) onLoginSuccess()
            } finally { loading = false }
        }
    }

    BackHandler(enabled = selectedRole != null) { leavePortal() }

    Surface(modifier = Modifier.fillMaxSize(), color = SurfaceCanvas) {
        Column(modifier = Modifier.fillMaxSize().imePadding()) {
            // Top app bar
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = Spacing.xs, vertical = Spacing.xs)
                        .heightIn(min = 56.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { leavePortal() },
                        enabled = !loading,
                        modifier = Modifier.testTag("login_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back to role selection",
                            tint = TextPrimary
                        )
                    }
                    Text(
                        text = "AUTHENTICATION",
                        style = SmartMateType.labelMono,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(
                        onClick = onNavigateServerSettings,
                        enabled = !loading,
                        modifier = Modifier.testTag("server_settings_link")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = "Server settings",
                            tint = TextSecondary
                        )
                    }
                }
                HorizontalDivider(color = BorderHairline)
            }

            // Content
            Box(modifier = Modifier.weight(1f)) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = Spacing.lg, vertical = Spacing.xl),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 460.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
                    ) {
                        if (selectedRole == null) {
                            PortalChoice(
                                onChooseRole = { chooseRole(it) }
                            )
                        } else {
                            PortalForm(
                                isAdmin = isAdmin,
                                registering = registering,
                                name = name,
                                onNameChange = { name = it },
                                email = email,
                                onEmailChange = { email = it; validationError = null; authManager.clearError() },
                                password = password,
                                onPasswordChange = { password = it; validationError = null; authManager.clearError() },
                                showPassword = showPassword,
                                onTogglePassword = { showPassword = !showPassword },
                                loading = loading,
                                error = validationError ?: authError,
                                heading = if (isAdmin) "Sign in to SMART-MATE" else if (registering) "Create your user account" else "Sign in to your deliveries",
                                eyebrow = if (isAdmin) "ADMIN SIGN IN" else if (registering) "CREATE ACCOUNT" else "USER SIGN IN",
                                description = if (isAdmin) {
                                    "Credentials are verified by the FastAPI backend. Role permissions are assigned server-side."
                                } else {
                                    "View deliveries assigned to you and confirm receipt using the rover code."
                                },
                                onSubmit = { submit() },
                                onToggleRegistering = {
                                    registering = !registering
                                    password = ""
                                    validationError = null
                                    authManager.clearError()
                                },
                                onChangeAccountType = { leavePortal() },
                                // The design's admin screen links to the user
                                // registration, so the account is created there.
                                onSwitchToUserRegistration = {
                                    selectedRole = "USER"
                                    registering = true
                                    password = ""
                                    validationError = null
                                    authManager.clearError()
                                }
                            )
                        }
                    }
                }
            }

            // Backend connection footer
            Column {
                HorizontalDivider(color = BorderHairline)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(PureWhite)
                        .padding(horizontal = Spacing.lg, vertical = Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BACKEND",
                            style = SmartMateType.labelMono,
                            color = TextSecondary
                        )
                        Text(
                            text = settingsStore.serverUrl.ifBlank { "Not configured" },
                            style = SmartMateType.monoSm,
                            color = TextPrimary,
                            maxLines = 1
                        )
                    }
                    StatusBadge(
                        status = when {
                            !settingsStore.isConfigured -> "NOT SET"
                            backendOnline -> "ONLINE"
                            else -> "OFFLINE"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PortalChoice(
    onChooseRole: (String) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.md)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text("SELECT OPERATOR FLOW", style = SmartMateType.labelMono, color = TextSecondary)
            Text(
                "Welcome. Choose how you use the app.",
                style = SmartMateType.headlineMd,
                color = TextPrimary
            )
            Text(
                "Use your account to access the tools meant for you.",
                style = SmartMateType.bodySm,
                color = TextSecondary
            )
        }
        PortalCard(
            title = "User",
            body = "View your deliveries and confirm package receipt.",
            icon = Icons.Default.Person,
            testTag = "choose_user_login",
            onClick = { onChooseRole("USER") }
        )
        PortalCard(
            title = "Admin",
            body = "Manage robots, maps, destinations, deliveries and accounts.",
            icon = Icons.Default.AdminPanelSettings,
            testTag = "choose_admin_login",
            onClick = { onChooseRole("ADMIN") }
        )
    }
}

@Composable
private fun PortalCard(
    title: String,
    body: String,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(Radius.md)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(PureWhite)
            .border(1.dp, BorderHairline, shape)
            .clickable(onClick = onClick)
            .padding(Spacing.lg)
            .testTag(testTag),
        horizontalArrangement = Arrangement.spacedBy(Spacing.md),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(Radius.sm))
                .background(SurfaceSubtle)
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.sm)),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(22.dp))
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(title, style = SmartMateType.headlineSm, color = TextPrimary)
            Text(body, style = SmartMateType.bodyMd, color = TextSecondary)
            Text("Continue as ${title.lowercase()}", style = SmartMateType.labelMd, color = ActionBlue)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = OutlineStrong,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun PortalForm(
    isAdmin: Boolean,
    registering: Boolean,
    name: String,
    onNameChange: (String) -> Unit,
    email: String,
    onEmailChange: (String) -> Unit,
    password: String,
    onPasswordChange: (String) -> Unit,
    showPassword: Boolean,
    onTogglePassword: () -> Unit,
    loading: Boolean,
    error: String?,
    heading: String,
    eyebrow: String,
    description: String,
    onSubmit: () -> Unit,
    onToggleRegistering: () -> Unit,
    onChangeAccountType: () -> Unit,
    onSwitchToUserRegistration: () -> Unit = {}
) {
    Column(verticalArrangement = Arrangement.spacedBy(Spacing.lg)) {
        Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
            Text(eyebrow, style = SmartMateType.labelMono, color = ActionBlue)
            Text(
                text = heading,
                style = SmartMateType.headlineMd,
                color = TextPrimary,
                modifier = Modifier.testTag("auth_heading")
            )
            Text(description, style = SmartMateType.bodySm, color = TextSecondary)
        }

        val fieldShape = RoundedCornerShape(Radius.sm)
        val fieldColors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = ActionBlue,
            unfocusedBorderColor = OutlineStrong,
            focusedContainerColor = PureWhite,
            unfocusedContainerColor = PureWhite,
            cursorColor = ActionBlue
        )

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.md))
                .background(PureWhite)
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.md)
        ) {
            if (registering && !isAdmin) {
                OutlinedTextField(
                    value = name,
                    onValueChange = onNameChange,
                    label = { Text("Full name") },
                    enabled = !loading,
                    singleLine = true,
                    shape = fieldShape,
                    colors = fieldColors,
                    modifier = Modifier.fillMaxWidth().testTag("register_name_input")
                )
            }
            OutlinedTextField(
                value = email,
                onValueChange = onEmailChange,
                label = { Text("Email") },
                placeholder = { Text("operator@lab.edu") },
                enabled = !loading,
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next),
                modifier = Modifier.fillMaxWidth().testTag("login_email_input")
            )
            OutlinedTextField(
                value = password,
                onValueChange = onPasswordChange,
                label = { Text("Password") },
                enabled = !loading,
                singleLine = true,
                shape = fieldShape,
                colors = fieldColors,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = onTogglePassword) {
                        Icon(
                            if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = if (showPassword) "Hide password" else "Show password"
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier.fillMaxWidth().testTag("login_password_input")
            )

            error?.let {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.sm))
                        .background(StatusRedBg)
                        .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.sm))
                        .padding(Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.Error,
                        contentDescription = null,
                        tint = StatusRed,
                        modifier = Modifier.size(18.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.xs)) {
                        Text(
                            text = "Invalid credentials or insufficient role",
                            style = SmartMateType.labelMd,
                            color = StatusRed
                        )
                        Text(
                            text = it,
                            style = SmartMateType.bodySm,
                            color = StatusRed,
                            modifier = Modifier.testTag("auth_error")
                        )
                        if (isAdmin) {
                            Text(
                                text = "Check your email and password, or sign in via the User flow.",
                                style = SmartMateType.bodySm,
                                color = StatusRed
                            )
                        }
                    }
                }
            }

            Button(
                onClick = onSubmit,
                enabled = !loading,
                shape = RoundedCornerShape(Radius.sm),
                colors = ButtonDefaults.buttonColors(containerColor = ActionBlue, contentColor = PureWhite),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("sign_in_button")
            ) {
                if (loading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp,
                        color = PureWhite
                    )
                } else {
                    Text(
                        text = if (registering) "Create account" else "Sign in",
                        style = SmartMateType.labelLg
                    )
                }
            }

            HorizontalDivider(color = BorderHairline)

            if (!isAdmin) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (registering) "Already registered?" else "New lab member?",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    TextButton(onClick = onToggleRegistering, enabled = !loading) {
                        Text(
                            text = if (registering) "Already registered? Sign in" else "Create account",
                            style = SmartMateType.labelMd,
                            color = ActionBlue
                        )
                    }
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Using User flow?",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    TextButton(
                        onClick = onSwitchToUserRegistration,
                        enabled = !loading
                    ) {
                        Text(
                            text = "Create account",
                            style = SmartMateType.labelMd,
                            color = ActionBlue
                        )
                    }
                }
            }
        }

        TextButton(
            onClick = onChangeAccountType,
            enabled = !loading,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Change account type", style = SmartMateType.labelMd, color = ActionBlue)
        }
    }
}
