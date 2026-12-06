package com.example.robotoperator.ui.screens.more

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.CancellationException
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.CreateRobotRequest
import com.example.robotoperator.data.model.CreateUserRequest
import com.example.robotoperator.data.model.GroupCreateRequest
import com.example.robotoperator.data.model.GroupResponse
import com.example.robotoperator.data.model.isAdministratorRole
import com.example.robotoperator.data.model.ProvisionedRobot
import com.example.robotoperator.data.model.RobotAccessGrant
import com.example.robotoperator.data.model.RobotStatus
import com.example.robotoperator.data.model.toRevocationPath
import com.example.robotoperator.data.model.UpdateUserRequest
import com.example.robotoperator.data.model.User
import com.example.robotoperator.ui.components.StatusBadge
import com.example.ui.theme.*
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun UsersScreen(
    apiClient: ApiClient,
    onNavigateBack: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<User>>(emptyList()) }
    var robots by remember { mutableStateOf<List<RobotStatus>>(emptyList()) }
    var isLoading by remember { mutableStateOf(false) }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var showCreateRobotDialog by remember { mutableStateOf(false) }
    var newRobotName by rememberSaveable { mutableStateOf("") }
    var isCreatingRobot by remember { mutableStateOf(false) }
    var provisionedRobot by remember { mutableStateOf<ProvisionedRobot?>(null) }

    var showCreateDialog by remember { mutableStateOf(false) }
    var newEmail by rememberSaveable { mutableStateOf("") }
    var newPassword by remember { mutableStateOf("") }
    var newName by rememberSaveable { mutableStateOf("") }
    var isCreatingUser by remember { mutableStateOf(false) }
    var createUserError by remember { mutableStateOf<String?>(null) }
    var newRole by rememberSaveable { mutableStateOf("USER") }

    // Selected user for detail view
    var selectedUser by remember { mutableStateOf<User?>(null) }
    // The design's "Revoke access" needs a confirmation before it runs.
    var revokeTarget by remember { mutableStateOf<User?>(null) }
    var revoking by remember { mutableStateOf(false) }
    var revokeError by remember { mutableStateOf<String?>(null) }
    var syncingRobotId by remember { mutableStateOf<String?>(null) }
    // The design splits this screen into the accounts, the rovers and the groups.
    var selectedTab by rememberSaveable { mutableStateOf("USERS") }

    // Groups
    var groups by remember { mutableStateOf<List<GroupResponse>>(emptyList()) }
    var showCreateGroupDialog by remember { mutableStateOf(false) }
    var newGroupName by rememberSaveable { mutableStateOf("") }
    var newGroupDescription by rememberSaveable { mutableStateOf("") }
    var groupError by remember { mutableStateOf<String?>(null) }
    var groupMemberTarget by remember { mutableStateOf<GroupResponse?>(null) }
    var groupRobotTarget by remember { mutableStateOf<GroupResponse?>(null) }
    var deleteGroupTarget by remember { mutableStateOf<GroupResponse?>(null) }

    fun loadUsers() {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            try {
                val service = apiClient.getService()
                users = service.getUsers()
                robots = service.getMyRobots()
                groups = runCatching { service.getGroups() }.getOrDefault(emptyList())
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                errorMessage = ApiErrorParser.parseErrorMessage(e)
            } finally {
                isLoading = false
            }
        }
    }

    LaunchedEffect(Unit) {
        loadUsers()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "ACCESS CONTROL",
                        style = SmartMateType.headlineSm,
                        color = TextPrimary
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("users_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                },
                actions = {
                    TextButton(
                        onClick = {
                            newEmail = ""
                            newPassword = ""
                            newName = ""
                            newRole = "USER"
                            createUserError = null
                            showCreateDialog = true
                        },
                        modifier = Modifier.testTag("add_user_action")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PersonAdd,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                            tint = ActionBlue
                        )
                        Spacer(modifier = Modifier.width(Spacing.xs))
                        Text("Add user", style = SmartMateType.labelMd, color = ActionBlue)
                    }
                    IconButton(
                        onClick = { loadUsers() },
                        enabled = !isLoading,
                        modifier = Modifier.testTag("users_refresh_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh users"
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = PureWhite)
            )
        },
        containerColor = SurfaceCanvas
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            HorizontalDivider(color = BorderHairline, thickness = 1.dp)

            if (!errorMessage.isNullOrBlank()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(Spacing.screen)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusRedBg)
                        .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                        .padding(Spacing.md)
                ) {
                    Text(
                        text = errorMessage!!,
                        color = StatusRed,
                        style = SmartMateType.monoSm
                    )
                }
            }

            // Tabs from the design: the accounts and the rovers they may use.
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(PureWhite)
                    .padding(horizontal = Spacing.screen, vertical = Spacing.sm),
                horizontalArrangement = Arrangement.spacedBy(Spacing.sm)
            ) {
                listOf("USERS" to "Users", "ROBOTS" to "Robots", "GROUPS" to "Groups").forEach { (key, label) ->
                    FilterChip(
                        selected = selectedTab == key,
                        onClick = { selectedTab = key },
                        label = { Text(label, style = SmartMateType.labelMd) },
                        shape = RoundedCornerShape(Radius.xs),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("access_tab_$key")
                    )
                }
            }

            // The design warns before any irreversible account change.
            if (selectedTab == "USERS") {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusAmberBg)
                        .border(1.dp, StatusAmberBorder, RoundedCornerShape(Radius.xs))
                        .padding(Spacing.md)
                ) {
                    Text(
                        text = "Revoking access or changing roles requires confirmation and is permanently recorded in System Events.",
                        style = SmartMateType.bodySm,
                        color = StatusAmber
                    )
                }
            }

            if (selectedTab == "ROBOTS") {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = Spacing.screen, vertical = Spacing.sm)
                    .testTag("robot_inventory_card"),
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite)
            ) {
                Column(
                    modifier = Modifier
                        .padding(Spacing.lg)
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            "REGISTERED ROBOTS",
                            style = SmartMateType.labelMono,
                            color = TextSecondary
                        )
                        TextButton(
                            onClick = {
                                newRobotName = ""
                                errorMessage = null
                                showCreateRobotDialog = true
                            },
                            modifier = Modifier.testTag("add_robot_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = ActionBlue
                            )
                            Spacer(modifier = Modifier.width(Spacing.xs))
                            Text("Add robot", style = SmartMateType.labelMd, color = ActionBlue)
                        }
                    }
                    Text(
                        "Provisioned robot records. Current connection and telemetry are shown on Dashboard.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                    if (robots.isEmpty()) {
                        Text("No robots provisioned yet.", style = SmartMateType.bodySm, color = TextSecondary)
                    } else {
                        robots.forEach { robot ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = Spacing.sm)
                                    .testTag("robot_row_${robot.id}"),
                                verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(robot.name, style = SmartMateType.titleMd, color = TextPrimary)
                                    StatusBadge(status = robot.status)
                                }
                                Text(
                                    text = robot.platform ?: "ESP32",
                                    style = SmartMateType.monoSm,
                                    color = TextSecondary
                                )
                                TextButton(
                                    onClick = {
                                        syncingRobotId = robot.id
                                        coroutineScope.launch {
                                            errorMessage = null
                                            try {
                                                val response = apiClient.getService().syncRobotRoutes(robot.id)
                                                if (!response.isSuccessful) throw retrofit2.HttpException(response)
                                                errorMessage = null
                                                loadUsers()
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                errorMessage = ApiErrorParser.parseErrorMessage(e)
                                            } finally {
                                                syncingRobotId = null
                                            }
                                        }
                                    },
                                    enabled = syncingRobotId == null,
                                    modifier = Modifier.testTag("sync_routes_${robot.id}")
                                ) {
                                    Text(
                                        text = if (syncingRobotId == robot.id) "Syncing…" else "Sync routes",
                                        style = SmartMateType.labelMd,
                                        color = ActionBlue
                                    )
                                }
                            }
                        }
                    }
                }
            }
            } else if (selectedTab == "GROUPS") {
                // The design's third tab: the groups that share rover access.
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("groups_list"),
                    contentPadding = PaddingValues(Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    item(key = "groups_header") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "GROUPS",
                                style = SmartMateType.labelMono,
                                color = TextSecondary
                            )
                            TextButton(
                                onClick = {
                                    newGroupName = ""
                                    newGroupDescription = ""
                                    groupError = null
                                    showCreateGroupDialog = true
                                },
                                modifier = Modifier.testTag("add_group_action")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Add,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                    tint = ActionBlue
                                )
                                Spacer(modifier = Modifier.width(Spacing.xs))
                                Text("Add group", style = SmartMateType.labelMd, color = ActionBlue)
                            }
                        }
                    }
                    if (groups.isEmpty()) {
                        item(key = "groups_empty") {
                            Text(
                                text = "No groups yet. A group shares one set of rovers with all of its members.",
                                style = SmartMateType.bodyMd,
                                color = TextSecondary
                            )
                        }
                    }
                    items(groups, key = { it.id }) { group ->
                        GroupCard(
                            group = group,
                            onAddMember = { groupMemberTarget = group },
                            onGrantRobot = { groupRobotTarget = group },
                            onDelete = { deleteGroupTarget = group }
                        )
                    }
                }
            } else if (isLoading && users.isEmpty() && robots.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = ActionBlue)
                }
            } else if (users.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "No users found or error loading accounts",
                            color = TextSecondary,
                            style = SmartMateType.bodyMd
                        )
                        Button(
                            onClick = { loadUsers() },
                            colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                        ) {
                            Text("Retry")
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("users_list"),
                    contentPadding = PaddingValues(Spacing.screen),
                    verticalArrangement = Arrangement.spacedBy(Spacing.sm)
                ) {
                    items(users, key = { it.id }) { user ->
                        Card(
                            shape = RoundedCornerShape(Radius.md),
                            colors = CardDefaults.cardColors(containerColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
                                .clickable { selectedUser = user }
                                .testTag("user_item_${user.id}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(Spacing.lg),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(Spacing.md)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isAdministratorRole(user.role)) ActionBlueSubtle else SurfaceSubtle),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isAdministratorRole(user.role)) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (isAdministratorRole(user.role)) ActionBlue else TextSecondary
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = user.name,
                                            style = SmartMateType.titleMd,
                                            color = TextPrimary
                                        )
                                        StatusBadge(status = user.role)
                                        StatusBadge(
                                            status = if (user.is_active) "ACTIVE" else "DEACTIVATED"
                                        )
                                    }
                                    Text(
                                        text = user.email,
                                        style = SmartMateType.bodySm,
                                        color = TextSecondary
                                    )
                                    // The design's per-user actions.
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(Spacing.sm),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        TextButton(
                                            onClick = { selectedUser = user },
                                            modifier = Modifier.testTag("change_role_${user.id}")
                                        ) {
                                            Text("Change role", style = SmartMateType.labelMd, color = ActionBlue)
                                        }
                                        TextButton(
                                            onClick = { revokeTarget = user },
                                            enabled = !revoking && user.is_active,
                                            modifier = Modifier.testTag("revoke_access_${user.id}")
                                        ) {
                                            Text(
                                                text = if (revoking) "Revoking…" else "Revoke access",
                                                style = SmartMateType.labelMd,
                                                color = if (revoking) TextTertiary else StatusRed
                                            )
                                        }
                                    }
                                }

                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Manage user",
                                    tint = TextTertiary
                                )
                            }
                        }
                    }
                }
            }
        }

        if (showCreateRobotDialog) {
            AlertDialog(
                onDismissRequest = { if (!isCreatingRobot) showCreateRobotDialog = false },
                title = { Text("Add Robot") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Creates an offline robot record and a gateway key shown once.")
                        errorMessage?.let { Text(it, color = StatusRed) }
                        OutlinedTextField(
                            value = newRobotName,
                            enabled = !isCreatingRobot,
                            onValueChange = { newRobotName = it },
                            label = { Text("Robot name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                },
                confirmButton = {
                    Button(
                        enabled = newRobotName.isNotBlank() && !isCreatingRobot,
                        onClick = {
                            if (isCreatingRobot) return@Button
                            isCreatingRobot = true
                            coroutineScope.launch {
                                errorMessage = null
                                try {
                                    provisionedRobot = apiClient.getService().createRobot(
                                        CreateRobotRequest(name = newRobotName.trim())
                                    )
                                    showCreateRobotDialog = false
                                    loadUsers()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    errorMessage = ApiErrorParser.parseErrorMessage(e)
                                } finally {
                                    isCreatingRobot = false
                                }
                            }
                        }
                    ) {
                        if (isCreatingRobot) CircularProgressIndicator(modifier = Modifier.size(16.dp))
                        else Text("Create robot")
                    }
                },
                dismissButton = {
                    TextButton(
                        enabled = !isCreatingRobot,
                        onClick = { showCreateRobotDialog = false }
                    ) { Text("Cancel") }
                }
            )
        }

        provisionedRobot?.let { robot ->
            AlertDialog(
                onDismissRequest = { provisionedRobot = null },
                title = { Text("Robot created") },
                text = {
                    Text("${robot.name} was created. Its gateway credential is managed outside the mobile app.")
                },
                confirmButton = { TextButton(onClick = { provisionedRobot = null }) { Text("Done") } }
            )
        }

        // Create User Dialog (Direct Admin Provisioning)
        if (showCreateDialog) {
            AlertDialog(
                onDismissRequest = { if (!isCreatingUser) showCreateDialog = false },
                title = { Text("Create New User") },
                text = {
                    Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        createUserError?.let { Text(it, color = StatusRed) }
                        OutlinedTextField(
                            value = newName,
                            onValueChange = { newName = it },
                            label = { Text("Full Name") },
                            singleLine = true,
                            enabled = !isCreatingUser,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newEmail,
                            onValueChange = { newEmail = it },
                            label = { Text("Email") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                            singleLine = true,
                            enabled = !isCreatingUser,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newPassword,
                            onValueChange = { newPassword = it },
                            label = { Text("Password") },
                            visualTransformation = PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                            singleLine = true,
                            enabled = !isCreatingUser,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Role:", style = SmartMateType.bodyMd)
                            listOf("USER", "ADMIN", "SUPER_ADMIN").forEach { r ->
                                FilterChip(
                                    selected = newRole == r,
                                    enabled = !isCreatingUser,
                                    onClick = { newRole = r },
                                    label = { Text(r) }
                                )
                            }
                        }
                    }
                },
                confirmButton = {
                    Button(
                        onClick = {
                            if (isCreatingUser) return@Button
                            isCreatingUser = true
                            createUserError = null
                            coroutineScope.launch {
                                try {
                                    apiClient.getService().createUser(
                                        CreateUserRequest(
                                            email = newEmail.trim(),
                                            password = newPassword,
                                            name = newName.trim(),
                                            role = newRole
                                        )
                                    )
                                    showCreateDialog = false
                                    newPassword = ""
                                    loadUsers()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    createUserError = ApiErrorParser.parseErrorMessage(e)
                                } finally { isCreatingUser = false }
                            }
                        },
                        enabled = !isCreatingUser && newName.isNotBlank() && newEmail.isNotBlank() && newPassword.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text(if (isCreatingUser) "Creating…" else "Create user")
                    }
                },
                dismissButton = {
                    TextButton(enabled = !isCreatingUser, onClick = { showCreateDialog = false }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // Per-User Detail View with Robot Access Management
        selectedUser?.let { user ->
            UserDetailDialog(
                user = user,
                apiClient = apiClient,
                onDismiss = { selectedUser = null },
                onUserUpdated = {
                    loadUsers()
                    selectedUser = null
                }
            )
        }

        // The design warns that revoking access is permanent and audited.
        revokeTarget?.let { target ->
            AlertDialog(
                onDismissRequest = { if (!revoking) revokeTarget = null },
                title = { Text("Revoke access for ${target.name}?") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        Text(
                            "This account loses its access to the rovers it was granted. The change is permanently recorded in System Events.",
                            style = SmartMateType.bodyMd
                        )
                        revokeError?.let {
                            Text(it, color = StatusRed, style = SmartMateType.bodySm)
                        }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = !revoking,
                        onClick = {
                            revoking = true
                            revokeError = null
                            coroutineScope.launch {
                                try {
                                    // "Revoke access" takes the rover grants away.
                                    // Deleting the account itself is a different,
                                    // destructive action and is not this button.
                                    val grants = apiClient.getService().getUserRobots(target.id)
                                    grants.forEach { grant ->
                                        val response = apiClient.getService().revokeRobotAccess(
                                            target.id,
                                            grant.robot_id
                                        )
                                        if (!response.isSuccessful) throw retrofit2.HttpException(response)
                                    }
                                    revokeTarget = null
                                    loadUsers()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    revokeError = ApiErrorParser.parseErrorMessage(e)
                                } finally {
                                    revoking = false
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                    ) {
                        Text(if (revoking) "Revoking…" else "Revoke access")
                    }
                },
                dismissButton = {
                    TextButton(enabled = !revoking, onClick = { revokeTarget = null }) {
                        Text("Cancel")
                    }
                }
            )
        }

        // A new group.
        if (showCreateGroupDialog) {
            AlertDialog(
                onDismissRequest = { showCreateGroupDialog = false },
                title = { Text("New group") },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        OutlinedTextField(
                            value = newGroupName,
                            onValueChange = { newGroupName = it },
                            label = { Text("Group name") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        OutlinedTextField(
                            value = newGroupDescription,
                            onValueChange = { newGroupDescription = it },
                            label = { Text("Description (optional)") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        groupError?.let { Text(it, color = StatusRed, style = SmartMateType.bodySm) }
                    }
                },
                confirmButton = {
                    Button(
                        enabled = newGroupName.isNotBlank(),
                        onClick = {
                            groupError = null
                            coroutineScope.launch {
                                try {
                                    apiClient.getService().createGroup(
                                        GroupCreateRequest(
                                            name = newGroupName.trim(),
                                            description = newGroupDescription.trim().ifBlank { null }
                                        )
                                    )
                                    showCreateGroupDialog = false
                                    newGroupName = ""
                                    newGroupDescription = ""
                                    loadUsers()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    groupError = ApiErrorParser.parseErrorMessage(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) { Text("Create group") }
                },
                dismissButton = {
                    TextButton(onClick = { showCreateGroupDialog = false }) { Text("Cancel") }
                }
            )
        }

        // Pick the operator that joins a group.
        groupMemberTarget?.let { group ->
            AlertDialog(
                onDismissRequest = { groupMemberTarget = null },
                title = { Text("Add member to ${group.name}") },
                text = {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(users, key = { it.id }) { user ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        groupMemberTarget = null
                                        coroutineScope.launch {
                                            try {
                                                apiClient.getService().addGroupMember(group.id, user.id)
                                                loadUsers()
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                groupError = ApiErrorParser.parseErrorMessage(e)
                                            }
                                        }
                                    }
                                    .padding(vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(user.name, style = SmartMateType.bodyMd, color = TextPrimary)
                                Spacer(modifier = Modifier.width(Spacing.sm))
                                StatusBadge(status = user.role)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { groupMemberTarget = null }) { Text("Close") }
                }
            )
        }

        // Pick the rover a group shares.
        groupRobotTarget?.let { group ->
            AlertDialog(
                onDismissRequest = { groupRobotTarget = null },
                title = { Text("Share a rover with ${group.name}") },
                text = {
                    LazyColumn(
                        modifier = Modifier.height(320.dp),
                        verticalArrangement = Arrangement.spacedBy(Spacing.xs)
                    ) {
                        items(robots, key = { it.id }) { robot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        groupRobotTarget = null
                                        coroutineScope.launch {
                                            try {
                                                apiClient.getService().addGroupRobot(group.id, robot.id)
                                                loadUsers()
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                groupError = ApiErrorParser.parseErrorMessage(e)
                                            }
                                        }
                                    }
                                    .padding(vertical = Spacing.sm),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(robot.name.ifBlank { robot.id.take(8) }, style = SmartMateType.bodyMd, color = TextPrimary)
                                Spacer(modifier = Modifier.width(Spacing.sm))
                                StatusBadge(status = robot.status)
                            }
                        }
                    }
                },
                confirmButton = {
                    TextButton(onClick = { groupRobotTarget = null }) { Text("Close") }
                }
            )
        }

        // Deleting a group takes its shared access away with it.
        deleteGroupTarget?.let { group ->
            AlertDialog(
                onDismissRequest = { deleteGroupTarget = null },
                title = { Text("Delete ${group.name}?") },
                text = {
                    Text(
                        "The group is removed. Its members lose the rovers it shared.",
                        style = SmartMateType.bodyMd
                    )
                },
                confirmButton = {
                    Button(
                        onClick = {
                            deleteGroupTarget = null
                            coroutineScope.launch {
                                try {
                                    apiClient.getService().deleteGroup(group.id)
                                    loadUsers()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    groupError = ApiErrorParser.parseErrorMessage(e)
                                }
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = StatusRed)
                    ) { Text("Delete") }
                },
                dismissButton = {
                    TextButton(onClick = { deleteGroupTarget = null }) { Text("Cancel") }
                }
            )
        }
    }
}

/** One group from the design's Groups tab. */
@Composable
private fun GroupCard(
    group: GroupResponse,
    onAddMember: () -> Unit,
    onGrantRobot: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(Radius.md),
        colors = CardDefaults.cardColors(containerColor = PureWhite),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
            .testTag("group_item_${group.id}")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(Spacing.lg),
            verticalArrangement = Arrangement.spacedBy(Spacing.xs)
        ) {
            Text(group.name, style = SmartMateType.titleMd, color = TextPrimary)
            if (!group.description.isNullOrBlank()) {
                Text(group.description, style = SmartMateType.bodySm, color = TextSecondary)
            }
            Text(
                text = "${group.member_count} members · ${group.robot_count} rovers",
                style = SmartMateType.monoSm,
                color = TextSecondary
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                TextButton(onClick = onAddMember, modifier = Modifier.testTag("group_add_member_${group.id}")) {
                    Text("Add member", style = SmartMateType.labelMd, color = ActionBlue)
                }
                TextButton(onClick = onGrantRobot, modifier = Modifier.testTag("group_grant_robot_${group.id}")) {
                    Text("Share rover", style = SmartMateType.labelMd, color = ActionBlue)
                }
                TextButton(onClick = onDelete, modifier = Modifier.testTag("group_delete_${group.id}")) {
                    Text("Delete", style = SmartMateType.labelMd, color = StatusRed)
                }
            }
        }
    }
}

@Composable
fun UserDetailDialog(
    user: User,
    apiClient: ApiClient,
    onDismiss: () -> Unit,
    onUserUpdated: () -> Unit
) {
    val coroutineScope = rememberCoroutineScope()
    var grantedRobots by remember { mutableStateOf<List<RobotAccessGrant>>(emptyList()) }
    var isLoadingRobots by remember { mutableStateOf(true) }
    var detailError by remember { mutableStateOf<String?>(null) }
    var robotIdToGrant by remember { mutableStateOf("") }
    var isOperating by remember { mutableStateOf(false) }
    var confirmDeactivate by remember { mutableStateOf(false) }

    fun loadUserRobots() {
        coroutineScope.launch {
            isLoadingRobots = true
            try {
                grantedRobots = apiClient.getService().getUserRobots(user.id)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                detailError = ApiErrorParser.parseErrorMessage(e)
            } finally {
                isLoadingRobots = false
            }
        }
    }

    LaunchedEffect(user.id) {
        loadUserRobots()
    }

    if (confirmDeactivate) AlertDialog(
        onDismissRequest = { if (!isOperating) confirmDeactivate = false },
        title = { Text("Deactivate ${user.name}?") },
        text = { Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("This account will no longer be active. Review the selected user before continuing.")
            detailError?.let { Text(it, color = StatusRed) }
        } },
        confirmButton = { TextButton(enabled = !isOperating, onClick = {
            if (!isOperating) {
                isOperating = true
                detailError = null
                coroutineScope.launch {
                    try {
                        val response = apiClient.getService().deleteUser(user.id)
                        if (!response.isSuccessful) throw retrofit2.HttpException(response)
                        confirmDeactivate = false
                        onUserUpdated()
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) { detailError = ApiErrorParser.parseErrorMessage(e)
                    } finally { isOperating = false }
                }
            }
        }) { Text(if (isOperating) "Deactivating…" else "Deactivate", color = StatusRed) } },
        dismissButton = { TextButton(enabled = !isOperating, onClick = { confirmDeactivate = false }) { Text("Keep account") } }
    )

    if (!confirmDeactivate) Dialog(onDismissRequest = { if (!isOperating) onDismiss() }) {
        Card(
            shape = RoundedCornerShape(Radius.md),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .border(1.dp, BorderHairline, RoundedCornerShape(Radius.md))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(Spacing.xl),
                verticalArrangement = Arrangement.spacedBy(Spacing.md)
            ) {
                // Header
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = user.name,
                            style = SmartMateType.headlineSm,
                            color = TextPrimary
                        )
                        Text(
                            text = user.email,
                            style = SmartMateType.bodySm,
                            color = TextSecondary
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(imageVector = Icons.Default.Close, contentDescription = "Close")
                    }
                }

                if (!detailError.isNullOrBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.xs))
                            .background(StatusRedBg)
                            .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                            .padding(Spacing.sm)
                    ) {
                        Text(
                            text = detailError!!,
                            color = StatusRed,
                            style = SmartMateType.monoSm
                        )
                    }
                }

                HorizontalDivider(color = BorderHairline, thickness = 1.dp)

                // Role and Status Management
                Text(
                    text = "ACCOUNT STATUS & ROLE",
                    style = SmartMateType.labelMono,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Role: ${user.role}", style = SmartMateType.bodyMd)
                    Button(
                        onClick = {
                            val newRole = if (isAdministratorRole(user.role)) "USER" else "ADMIN"
                            coroutineScope.launch {
                                isOperating = true
                                detailError = null
                                try {
                                    apiClient.getService().updateUser(
                                        user.id,
                                        UpdateUserRequest(role = newRole)
                                    )
                                    onUserUpdated()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    detailError = ApiErrorParser.parseErrorMessage(e)
                                } finally {
                                    isOperating = false
                                }
                            }
                        },
                        enabled = !isOperating,
                        shape = RoundedCornerShape(Radius.xs),
                        colors = ButtonDefaults.buttonColors(containerColor = SurfaceSubtle, contentColor = TextPrimary),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (isAdministratorRole(user.role)) "Demote to USER" else "Promote to ADMIN", style = SmartMateType.labelMd)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (user.is_active) "Status: Active" else "Status: Deactivated",
                        style = SmartMateType.bodyMd
                    )
                    OutlinedButton(
                        onClick = {
                            coroutineScope.launch {
                                isOperating = true
                                detailError = null
                                try {
                                    apiClient.getService().updateUser(
                                        user.id,
                                        UpdateUserRequest(is_active = !user.is_active)
                                    )
                                    onUserUpdated()
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    detailError = ApiErrorParser.parseErrorMessage(e)
                                } finally {
                                    isOperating = false
                                }
                            }
                        },
                        enabled = !isOperating,
                        shape = RoundedCornerShape(Radius.xs),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (user.is_active) "Deactivate" else "Activate", style = SmartMateType.labelMd)
                    }
                }

                HorizontalDivider(color = BorderHairline, thickness = 1.dp)

                // Robot Access Management Section
                Text(
                    text = "GRANTED ROBOT ACCESS",
                    style = SmartMateType.labelMono,
                    color = TextSecondary
                )

                if (isLoadingRobots) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else if (grantedRobots.isEmpty()) {
                    Text(
                        text = "No robots currently granted to this user. User cannot dispatch deliveries.",
                        style = SmartMateType.bodySm,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(Spacing.sm)) {
                        grantedRobots.forEach { robot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.xs))
                                    .background(SurfaceSubtle)
                                    .padding(Spacing.sm),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = Spacing.sm)) {
                                    Text(
                                        text = "Robot ${robot.robot_id.take(8)}",
                                        style = SmartMateType.titleMd,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "ID: ${robot.robot_id} · granted ${robot.granted_at.take(10)}",
                                        style = SmartMateType.monoSm,
                                        color = TextSecondary
                                    )
                                }
                                TextButton(
                                    onClick = {
                                        coroutineScope.launch {
                                            isOperating = true
                                            detailError = null
                                            try {
                                                val path = robot.toRevocationPath()
                                                val response = apiClient.getService().revokeRobotAccess(path.userId, path.robotId)
                                        if (!response.isSuccessful) throw retrofit2.HttpException(response)
                                                loadUserRobots()
                                            } catch (e: CancellationException) {
                                                throw e
                                            } catch (e: Exception) {
                                                detailError = ApiErrorParser.parseErrorMessage(e)
                                            } finally {
                                                isOperating = false
                                            }
                                        }
                                    },
                                    enabled = !isOperating,
                                    modifier = Modifier.testTag("revoke_robot_${robot.robot_id}"),
                                    colors = ButtonDefaults.textButtonColors(contentColor = StatusRed)
                                ) {
                                    Text("Revoke", style = SmartMateType.labelMd)
                                }
                            }
                        }
                    }
                }

                // Grant access to a robot
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedTextField(
                        value = robotIdToGrant,
                        onValueChange = { robotIdToGrant = it },
                        placeholder = { Text("Robot ID") },
                        singleLine = true,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(Radius.xs)
                    )
                    Button(
                        onClick = {
                            if (robotIdToGrant.isNotBlank()) {
                                coroutineScope.launch {
                                    isOperating = true
                                    detailError = null
                                    try {
                                        val response = apiClient.getService().grantRobotAccess(user.id, robotIdToGrant.trim())
                                        if (!response.isSuccessful) throw retrofit2.HttpException(response)
                                        robotIdToGrant = ""
                                        loadUserRobots()
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        detailError = ApiErrorParser.parseErrorMessage(e)
                                    } finally {
                                        isOperating = false
                                    }
                                }
                            }
                        },
                        enabled = robotIdToGrant.isNotBlank() && !isOperating,
                        shape = RoundedCornerShape(Radius.xs),
                        colors = ButtonDefaults.buttonColors(containerColor = ActionBlue)
                    ) {
                        Text("Grant")
                    }
                }

                HorizontalDivider(color = BorderHairline, thickness = 1.dp)

                // Delete Account
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    OutlinedButton(
                        onClick = { confirmDeactivate = true },
                        enabled = !isOperating,
                        shape = RoundedCornerShape(Radius.xs),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = StatusRed),
                        border = androidx.compose.foundation.BorderStroke(1.dp, StatusRedBorder)
                    ) {
                        Icon(imageVector = Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Deactivate user")
                    }
                }
            }
        }
    }
}
