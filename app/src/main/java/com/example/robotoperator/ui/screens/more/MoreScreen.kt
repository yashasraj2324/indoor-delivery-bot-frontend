package com.example.robotoperator.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForwardIos
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Place
import androidx.compose.material.icons.filled.Videocam
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.ListAlt
import androidx.compose.material.icons.filled.LocalShipping
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.model.isAdministratorRole
import androidx.compose.ui.unit.dp
import com.example.robotoperator.data.prefs.ServerSettingsStore
import com.example.robotoperator.state.AuthManager
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@Composable
fun MoreScreen(
    authManager: AuthManager,
    settingsStore: ServerSettingsStore,
    onNavigateToEvents: () -> Unit,
    onNavigateToUsers: () -> Unit,
    onNavigateToServerSettings: () -> Unit,
    onLoggedOut: () -> Unit,
    onNavigateToRoverConsole: () -> Unit,
    onNavigateToDestinations: () -> Unit,
    onNavigateToDemo: () -> Unit,
    onNavigateToDeliveries: () -> Unit = {}
) {
    val coroutineScope = rememberCoroutineScope()
    val currentUser by authManager.currentUser.collectAsState()
    var showLogoutDialog by remember { mutableStateOf(false) }
    // The design's footer badge states the backend's state, so it is probed.
    var backendOnline by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        backendOnline = runCatching {
            ApiClient(settingsStore).getService().checkHealth().status == "ok"
        }.getOrDefault(false)
    }

    // Access grants can be changed by an admin while a USER session is open.
    // Refresh when this screen becomes active so the user does not need to log out.
    LaunchedEffect(currentUser?.id, currentUser?.role) {
        if (currentUser?.role == "USER") {
            authManager.refreshGrantedRobots()
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(SurfaceCanvas)
            .verticalScroll(rememberScrollState())
            .padding(Spacing.screen),
        verticalArrangement = Arrangement.spacedBy(Spacing.lg)
    ) {
        val isAdmin = isAdministratorRole(currentUser?.role)
        val grantedRobots by authManager.grantedRobots.collectAsState()

        // The design's header: the screen title and the signed-in role.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "MORE",
                style = SmartMateType.headlineSm,
                color = TextPrimary
            )
            StatusBadge(status = currentUser?.role ?: "USER")
        }

        // The design shows the signed-in person on the user view only.
        if (!isAdmin) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PureWhite, RoundedCornerShape(Radius.md))
                    .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                    .padding(Spacing.lg)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(ActionBlueSubtle),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Person,
                                contentDescription = null,
                                tint = ActionBlue
                            )
                        }

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                        ) {
                            Text(
                                text = currentUser?.name ?: "Operator",
                                style = SmartMateType.headlineSm,
                                color = TextPrimary
                            )
                            Text(
                                text = currentUser?.email ?: "operator@local",
                                style = SmartMateType.bodySm,
                                color = TextSecondary
                            )
                        }

                        StatusBadge(status = currentUser?.role ?: "USER")
                    }

                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                    Text(
                        text = if (grantedRobots.isEmpty()) "Granted Robots: None (Ask an admin to grant access)" else "Granted Robots (${grantedRobots.size}): ${grantedRobots.joinToString { it.name.ifBlank { it.id.take(6) } }}",
                        style = SmartMateType.monoSm,
                        color = if (grantedRobots.isEmpty()) StatusAmber else TextSecondary
                    )
                }
            }
        }

        // System administration section
        Text(
            text = if (isAdmin) "OPERATIONS & TOOLS" else "ACCOUNT & CONNECTION",
            style = SmartMateType.labelMono,
            color = TextSecondary,
            modifier = Modifier.padding(start = Spacing.xs, top = Spacing.xs)
        )

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(PureWhite, RoundedCornerShape(Radius.md))
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
        ) {
            Column {
                if (isAdmin) {
                    MoreMenuItem(Icons.Default.PlayCircleOutline, "Viva Demo", "End-to-end verification checklist", "menu_demo", onNavigateToDemo)
                    HorizontalDivider(color = BorderHairline)
                    MoreMenuItem(
                        icon = Icons.Default.ViewInAr,
                        title = "Rover 3D Console",
                        subtitle = "Live map, manual drive, and route record",
                        tag = "menu_rover_console",
                        onClick = onNavigateToRoverConsole
                    )
                    HorizontalDivider(color = BorderHairline)
                    MoreMenuItem(Icons.Default.Place, "Destinations", "Saved route slots 0–4 and markers", "menu_destinations", onNavigateToDestinations)
                    HorizontalDivider(color = BorderHairline)
                    MoreMenuItem(
                        icon = Icons.Default.ListAlt,
                        title = "System Events",
                        subtitle = "Audit logs, warnings, and errors",
                        tag = "menu_events",
                        onClick = onNavigateToEvents
                    )
                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                    MoreMenuItem(
                        icon = Icons.Default.Group,
                        title = "User & Robot Access",
                        subtitle = "Roles, registered rovers, and groups",
                        tag = "menu_users",
                        onClick = onNavigateToUsers
                    )
                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                } else {
                    MoreMenuItem(
                        icon = Icons.Default.LocalShipping,
                        title = "Deliveries",
                        subtitle = "Your assigned deliveries & receipts",
                        tag = "menu_deliveries",
                        onClick = onNavigateToDeliveries
                    )
                    HorizontalDivider(color = BorderHairline)
                }
                MoreMenuItem(
                    icon = Icons.Default.Dns,
                    title = "Server Settings",
                    subtitle = if (isAdmin) "Backend endpoint and environment" else "View backend endpoint status",
                    tag = "menu_server_settings",
                    onClick = onNavigateToServerSettings
                )
                HorizontalDivider(color = BorderHairline)
                MoreMenuItem(
                    icon = Icons.AutoMirrored.Filled.ExitToApp,
                    title = "Sign out",
                    subtitle = "End this operator session",
                    tag = "logout_button",
                    titleColor = StatusRed,
                    onClick = { showLogoutDialog = true }
                )
            }
        }

        Spacer(modifier = Modifier.height(Spacing.lg))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "SMART-MATE Operator v1.4.0",
                style = SmartMateType.monoSm,
                color = TextTertiary
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            // The badge states the backend's state, so it is probed.
            StatusBadge(status = if (backendOnline) "ONLINE" else "OFFLINE")
        }

        // The design's note about what the user role sees; it is an admin note.
        if (isAdmin) {
            Text(
                text = "User role shows Deliveries & Server Settings only.",
                style = SmartMateType.bodySm,
                color = TextTertiary,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }

    if (showLogoutDialog) {
        AlertDialog(
            onDismissRequest = { showLogoutDialog = false },
            title = { Text("Sign Out", style = SmartMateType.headlineSm) },
            text = { Text("Are you sure you want to end your operator session?") },
            confirmButton = {
                Button(
                    onClick = {
                        showLogoutDialog = false
                        coroutineScope.launch {
                            authManager.logout()
                            onLoggedOut()
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StatusRed),
                    shape = RoundedCornerShape(Radius.md)
                ) {
                    Text("Sign Out")
                }
            },
            dismissButton = {
                OutlinedButton(
                    onClick = { showLogoutDialog = false },
                    shape = RoundedCornerShape(Radius.md)
                ) {
                    Text("Cancel")
                }
            },
            shape = RoundedCornerShape(Radius.md),
            containerColor = PureWhite
        )
    }
}

@Composable
private fun MoreMenuItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit,
    titleColor: androidx.compose.ui.graphics.Color = TextPrimary
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(tag)
            .padding(Spacing.lg),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(Spacing.md)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (titleColor == TextPrimary) TextSecondary else titleColor
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = SmartMateType.labelLg,
                color = titleColor
            )
            Text(
                text = subtitle,
                style = SmartMateType.bodySm,
                color = TextSecondary
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.ArrowForwardIos,
            contentDescription = null,
            modifier = Modifier.size(16.dp),
            tint = TextTertiary
        )
    }
}
