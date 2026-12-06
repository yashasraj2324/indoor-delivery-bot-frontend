package com.example.robotoperator.ui.screens.auth

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Icon
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.ActionBlue
import com.example.ui.theme.ActionBlueSubtle
import com.example.ui.theme.BorderHairline
import com.example.ui.theme.OutlineStrong
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Radius
import com.example.ui.theme.SmartMateType
import com.example.ui.theme.Spacing
import com.example.ui.theme.SurfaceCanvas
import com.example.ui.theme.SurfaceSubtle
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

/**
 * Entry screen: choose the operator flow before signing in.
 *
 * The role chosen here is only a portal choice. The backend still verifies the account and
 * assigns the real role on sign-in, which the notice on the screen states explicitly.
 */
@Composable
fun WelcomeScreen(
    settingsStore: ServerSettingsStore,
    onChooseRole: (String) -> Unit,
    onNavigateServerSettings: () -> Unit,
    modifier: Modifier = Modifier
) {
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

    Surface(modifier = modifier.fillMaxSize(), color = SurfaceCanvas) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = Spacing.lg, vertical = Spacing.xl)
                .testTag("welcome_screen"),
            verticalArrangement = Arrangement.spacedBy(Spacing.xl)
        ) {
            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(Spacing.md),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(RoundedCornerShape(Radius.md))
                            .background(PureWhite)
                            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.SmartToy,
                            contentDescription = null,
                            tint = TextPrimary,
                            modifier = Modifier.size(26.dp)
                        )
                    }
                    Column {
                        Text("SMART-MATE", style = SmartMateType.headlineMd, color = TextPrimary)
                        Text(
                            "Indoor Delivery Rover — Operator Console",
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                    }
                }

                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(Spacing.md)
                ) {
                    HorizontalDivider(color = BorderHairline)
                    Text(
                        text = "SELECT OPERATOR FLOW",
                        style = SmartMateType.labelMono,
                        color = TextSecondary
                    )
                }
            }

            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                RoleCard(
                    title = "User",
                    body = "View your own deliveries and confirm receipt.",
                    icon = Icons.Default.Person,
                    iconTint = TextPrimary,
                    iconBackground = SurfaceSubtle,
                    testTag = "welcome_choose_user",
                    onClick = { onChooseRole("USER") }
                )
                RoleCard(
                    title = "Admin",
                    body = "Operate rover, routes, users, events, and server settings.",
                    icon = Icons.Default.AdminPanelSettings,
                    iconTint = ActionBlue,
                    iconBackground = ActionBlueSubtle,
                    testTag = "welcome_choose_admin",
                    onClick = { onChooseRole("ADMIN") }
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.md))
                        .background(PureWhite)
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .padding(Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Icon(
                        imageVector = Icons.Default.Info,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Choosing Admin does not grant admin rights. The FastAPI backend verifies your account and assigns your role on sign-in.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                }
            }

            Spacer(modifier = Modifier.height(Spacing.xs))

            Column(
                modifier = Modifier.widthIn(max = 460.dp),
                verticalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(Radius.md))
                        .background(PureWhite)
                        .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                        .padding(Spacing.md),
                    horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "BACKEND ENDPOINT",
                            style = SmartMateType.labelMono,
                            color = TextSecondary
                        )
                        Text(
                            text = settingsStore.serverUrl.ifBlank { "Not configured" },
                            style = SmartMateType.monoSm,
                            color = TextPrimary
                        )
                    }
                    // The design shows the backend's state; it is probed, not assumed.
                    StatusBadge(
                        status = when {
                            !settingsStore.isConfigured -> "NOT SET"
                            backendOnline -> "ONLINE"
                            else -> "OFFLINE"
                        }
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(
                        onClick = onNavigateServerSettings,
                        modifier = Modifier.testTag("welcome_server_settings")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Tune,
                            contentDescription = null,
                            tint = ActionBlue,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = "Connection settings",
                            style = SmartMateType.labelLg,
                            color = ActionBlue,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(start = Spacing.xs)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun RoleCard(
    title: String,
    body: String,
    icon: ImageVector,
    iconTint: androidx.compose.ui.graphics.Color,
    iconBackground: androidx.compose.ui.graphics.Color,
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
                .background(iconBackground)
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.sm)),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(22.dp)
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(title, style = SmartMateType.headlineSm, color = TextPrimary)
            Text(body, style = SmartMateType.bodyMd, color = TextSecondary)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = OutlineStrong,
            modifier = Modifier.size(20.dp)
        )
    }
}
