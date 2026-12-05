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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.robotoperator.data.api.ApiClient
import com.example.robotoperator.data.api.ApiErrorParser
import com.example.robotoperator.data.model.CreateRobotRequest
import com.example.robotoperator.data.model.CreateUserRequest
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

    fun loadUsers() {
        coroutineScope.launch {
            isLoading = true
            errorMessage = null
            try {
                val service = apiClient.getService()
                users = service.getUsers()
                robots = service.getMyRobots()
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
                        text = "User & Robot Access",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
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
                    IconButton(
                        onClick = {
                            newRobotName = ""
                            errorMessage = null
                            showCreateRobotDialog = true
                        },
                        modifier = Modifier.testTag("add_robot_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = "Add robot"
                        )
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
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    newEmail = ""
                    newPassword = ""
                    newName = ""
                    newRole = "USER"
                    createUserError = null
                    showCreateDialog = true
                },
                containerColor = ActionBlue,
                contentColor = PureWhite,
                shape = RoundedCornerShape(Radius.md),
                modifier = Modifier.testTag("add_user_fab")
            ) {
                Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(imageVector = Icons.Default.Add, contentDescription = null)
                    Text("Add user", style = MaterialTheme.typography.labelLarge)
                }
            }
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
                        .padding(16.dp)
                        .clip(RoundedCornerShape(Radius.xs))
                        .background(StatusRedBg)
                        .border(1.dp, StatusRedBorder, RoundedCornerShape(Radius.xs))
                        .padding(10.dp)
                ) {
                    Text(
                        text = errorMessage!!,
                        color = StatusRed,
                        fontSize = 12.sp,
                        fontFamily = SourceCodeProFamily
                    )
                }
            }

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("robot_inventory_card"),
                shape = RoundedCornerShape(Radius.md),
                colors = CardDefaults.cardColors(containerColor = PureWhite)
            ) {
                Column(
                    modifier = Modifier
                        .padding(14.dp)
                        .heightIn(max = 240.dp)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        "ROBOT INVENTORY",
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold,
                        fontFamily = SourceCodeProFamily,
                        color = TextSecondary
                    )
                    Text(
                        "Provisioned robot records. Current connection and telemetry are shown on Dashboard.",
                        fontSize = 11.sp,
                        color = TextSecondary
                    )
                    if (robots.isEmpty()) {
                        Text("No robots provisioned yet.", fontSize = 13.sp, color = TextSecondary)
                    } else {
                        robots.forEach { robot ->
                            Column(modifier = Modifier.padding(top = 4.dp)) {
                                Text(robot.name, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary)
                                Text("ID: " + robot.id, fontSize = 11.sp, fontFamily = SourceCodeProFamily, color = TextSecondary)
                            }
                        }
                    }
                }
            }

            if (isLoading && users.isEmpty() && robots.isEmpty()) {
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
                            style = MaterialTheme.typography.bodyMedium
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
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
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
                                    .padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(CircleShape)
                                        .background(if (isAdministratorRole(user.role)) ActionBlueSubtle else Slate100),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = if (isAdministratorRole(user.role)) Icons.Default.AdminPanelSettings else Icons.Default.Person,
                                        contentDescription = null,
                                        tint = if (isAdministratorRole(user.role)) ActionBlue else Slate600
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = user.name,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 15.sp,
                                            color = TextPrimary
                                        )
                                        StatusBadge(status = user.role)
                                        if (!user.is_active) {
                                            StatusBadge(status = "DEACTIVATED")
                                        }
                                    }
                                    Text(
                                        text = user.email,
                                        color = TextSecondary,
                                        fontSize = 13.sp
                                    )
                                }

                                Icon(
                                    imageVector = Icons.Default.ChevronRight,
                                    contentDescription = "Manage user",
                                    tint = Slate400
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
                            Text("Role:", fontSize = 13.sp)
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
            shape = RoundedCornerShape(8.dp),
            colors = CardDefaults.cardColors(containerColor = PureWhite),
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 500.dp)
                .border(1.dp, BorderHairline, RoundedCornerShape(8.dp))
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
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
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = TextPrimary
                        )
                        Text(
                            text = user.email,
                            fontSize = 13.sp,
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
                            .padding(8.dp)
                    ) {
                        Text(
                            text = detailError!!,
                            color = StatusRed,
                            fontSize = 11.sp,
                            fontFamily = SourceCodeProFamily
                        )
                    }
                }

                HorizontalDivider(color = BorderHairline, thickness = 1.dp)

                // Role and Status Management
                Text(
                    text = "ACCOUNT STATUS & ROLE",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Role: ${user.role}", fontSize = 13.sp, fontWeight = FontWeight.Medium)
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
                        colors = ButtonDefaults.buttonColors(containerColor = Slate100, contentColor = Slate900),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Text(if (isAdministratorRole(user.role)) "Demote to USER" else "Promote to ADMIN", fontSize = 12.sp)
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (user.is_active) "Status: Active" else "Status: Deactivated",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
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
                        Text(if (user.is_active) "Deactivate" else "Activate", fontSize = 12.sp)
                    }
                }

                HorizontalDivider(color = BorderHairline, thickness = 1.dp)

                // Robot Access Management Section
                Text(
                    text = "GRANTED ROBOT ACCESS",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    fontFamily = SourceCodeProFamily,
                    color = TextSecondary
                )

                if (isLoadingRobots) {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    }
                } else if (grantedRobots.isEmpty()) {
                    Text(
                        text = "No robots currently granted to this user. User cannot dispatch deliveries.",
                        fontSize = 12.sp,
                        color = TextSecondary
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        grantedRobots.forEach { robot ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(Radius.xs))
                                    .background(Slate100)
                                    .padding(8.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                    Text(
                                        text = "Robot ${robot.robot_id.take(8)}",
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = "ID: ${robot.robot_id} · granted ${robot.granted_at.take(10)}",
                                        fontSize = 11.sp,
                                        fontFamily = SourceCodeProFamily,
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
                                    Text("Revoke", fontSize = 12.sp)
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
