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
    onNavigateToDemo: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    val currentUser by authManager.currentUser.collectAsState()
    var showLogoutDialog by remember { mutableStateOf(false) }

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

        // Operator Profile Card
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

                if (!isAdmin) {
                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                    Text(
                        text = if (grantedRobots.isEmpty()) "Granted Robots: None (Ask an admin to grant access)" else "Granted Robots (${grantedRobots.size}): ${grantedRobots.joinToString { it.name.ifBlank { it.id.take(6) } }}",
                        style = SmartMateType.monoSm,
                        color = if (grantedRobots.isEmpty()) StatusAmber else TextSecondary
                    )
                }
            }
        }

        // Server connection indicator
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(PureWhite, RoundedCornerShape(Radius.md))
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                .clickable { onNavigateToServerSettings() }
                .padding(Spacing.md)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                Icon(
                    imageVector = Icons.Default.Dns,
                    contentDescription = null,
                    tint = TextSecondary
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Configured server",
                        style = SmartMateType.labelMono,
                        color = TextSecondary
                    )
                    Text(
                        text = settingsStore.serverUrl,
                        style = SmartMateType.monoSm,
                        color = TextPrimary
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

        // System administration section
        Text(
            text = if (isAdmin) "SYSTEM & ADMINISTRATION" else "PREFERENCES",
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
                    MoreMenuItem(Icons.Default.PlayCircleOutline, "Viva demo", "Live backend data and test checklist", "menu_demo", onNavigateToDemo)
                    HorizontalDivider(color = BorderHairline)
                    MoreMenuItem(
                        icon = Icons.Default.ViewInAr,
                        title = "Rover 3D console",
                        subtitle = "Live 3D rover twin, manual drive and E-stop",
                        tag = "menu_rover_console",
                        onClick = onNavigateToRoverConsole
                    )
                    MoreMenuItem(Icons.Default.Place, "Destinations", "Manage the rover's saved routes", "menu_destinations", onNavigateToDestinations)
                    HorizontalDivider(color = BorderHairline)
                    MoreMenuItem(
                        icon = Icons.Default.ListAlt,
                        title = "System Events",
                        subtitle = "Audit log & system severity filters",
                        tag = "menu_events",
                        onClick = onNavigateToEvents
                    )
                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                    MoreMenuItem(
                        icon = Icons.Default.Group,
                        title = "User & Robot Access",
                        subtitle = "Account administration & robot access permissions",
                        tag = "menu_users",
                        onClick = onNavigateToUsers
                    )
                    HorizontalDivider(color = BorderHairline, thickness = 1.dp)
                }
                MoreMenuItem(
                    icon = Icons.Default.Dns,
                    title = "Server Settings",
                    subtitle = "Endpoint configuration and health check",
                    tag = "menu_server_settings",
                    onClick = onNavigateToServerSettings
                )
            }
        }

        // Account actions
        Text(
            text = "SESSION",
            style = SmartMateType.labelMono,
            color = TextSecondary,
            modifier = Modifier.padding(start = Spacing.xs, top = Spacing.xs)
        )

        Button(
            onClick = { showLogoutDialog = true },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp)
                .testTag("logout_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = PureWhite,
                contentColor = StatusRed
            ),
            shape = RoundedCornerShape(Radius.md),
            border = androidx.compose.foundation.BorderStroke(1.dp, StatusRedBorder)
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ExitToApp,
                contentDescription = null,
                modifier = Modifier.size(20.dp)
            )
            Spacer(modifier = Modifier.width(Spacing.sm))
            Text("Sign Out", style = SmartMateType.labelLg)
        }

        Spacer(modifier = Modifier.height(Spacing.lg))
        Text(
            text = "Robot Operator v1.0.0 • Internal Operations",
            style = SmartMateType.bodySm,
            color = TextTertiary,
            modifier = Modifier.align(Alignment.CenterHorizontally)
        )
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
    onClick: () -> Unit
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
            tint = TextSecondary
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = SmartMateType.titleMd,
                color = TextPrimary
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
