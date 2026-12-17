package com.example.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import com.example.ui.SmsReaderApp
import com.example.ui.theme.SmsTableTheme

@Composable
fun AccountGate(viewModel: AccountViewModel) {
    val state by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val view = LocalView.current
    val systemDarkTheme = isSystemInDarkTheme()
    val isAuthScreen = state.screen == AccountScreen.Login ||
        state.screen == AccountScreen.Register ||
        state.screen == AccountScreen.ChangePassword
    val showLightSuspendedScreen = state.screen == AccountScreen.Suspended
    var showLogoutConfirmation by remember { mutableStateOf(false) }
    val requestLogout = { showLogoutConfirmation = true }

    SideEffect {
        val activity = context.findActivity() ?: return@SideEffect
        val insetsController = WindowCompat.getInsetsController(activity.window, view)
        val useDarkSystemBarIcons = showLightSuspendedScreen || (!isAuthScreen && !systemDarkTheme)
        insetsController.isAppearanceLightStatusBars = useDarkSystemBarIcons
        insetsController.isAppearanceLightNavigationBars = useDarkSystemBarIcons
    }

    when (state.screen) {
        AccountScreen.Loading -> CenterMessage("Loading account...")
        AccountScreen.Welcome -> WelcomeScreen(viewModel)
        AccountScreen.Login -> SmsTableTheme(darkTheme = false) { LoginScreen(viewModel, state) }
        AccountScreen.Register -> SmsTableTheme(darkTheme = false) { RegisterScreen(viewModel, state) }
        AccountScreen.ChangePassword -> SmsTableTheme(darkTheme = false) { TemporaryPasswordScreen(viewModel, state) }
        AccountScreen.Plans, AccountScreen.Expired -> PlansScreen(viewModel, state, state.screen == AccountScreen.Expired)
        AccountScreen.Suspended -> SmsTableTheme(darkTheme = false) { SuspendedScreen(state.message, requestLogout) }
        AccountScreen.Profile -> ProfileScreen(viewModel, state, requestLogout)
        AccountScreen.Authorized -> AuthorizedScreen(viewModel, state.accountCreatedAtMillis)
    }

    if (showLogoutConfirmation) {
        AlertDialog(
            onDismissRequest = { showLogoutConfirmation = false },
            title = { Text("Log out?") },
            text = { Text("Are you sure you want to log out? You’ll need to sign in again to access your account.") },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showLogoutConfirmation = false }) { Text("Cancel") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        showLogoutConfirmation = false
                        viewModel.logout()
                    }) { Text("Log out") }
                }
            },
            containerColor = MaterialTheme.colorScheme.surface
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun WelcomeScreen(viewModel: AccountViewModel) {
    Column(
        modifier = Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("Telebirr Transactions", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text("Track incoming Telebirr payments on your device.", style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(32.dp))
        Button(onClick = viewModel::showLogin, modifier = Modifier.fillMaxWidth()) { Text("Login") }
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = viewModel::showRegister) { Text("Create Account") }
    }
}

@Composable
private fun LoginScreen(viewModel: AccountViewModel, state: AccountUiState) {
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var showForgotPassword by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (showForgotPassword) {
        AlertDialog(
            onDismissRequest = { showForgotPassword = false },
            title = { Text("Forgot Password") },
            text = {
                Column {
                    Text("Contact the super admin to reset your account password securely.")
                    Spacer(Modifier.height(8.dp))
                    Text("Super admin phone: 0926862255")
                }
            },
            confirmButton = {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TextButton(onClick = { showForgotPassword = false }) { Text("Close") }
                    Spacer(Modifier.width(8.dp))
                    Button(onClick = {
                        context.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:0926862255")))
                    }) { Text("Call super admin") }
                }
            }
        )
    }

    AuthScreenFrame(
        title = "WELCOME BACK!",
        subtitle = "Sign in to manage your Telebirr transactions."
    ) {
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password or 6-digit reset code") },
            supportingText = { Text("If the super admin gave you a reset code, enter it here.") },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (!state.message.isNullOrBlank()) Text(state.message, color = MaterialTheme.colorScheme.error)
        Button(onClick = { viewModel.login(phone, password) }, enabled = !state.isLoading, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            if (state.isLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp)) else Text("Login")
        }
        TextButton(onClick = { showForgotPassword = true }) { Text("Forgot Password") }
        TextButton(onClick = viewModel::showRegister, modifier = Modifier.fillMaxWidth()) { Text("New here? Create an account") }
    }
}

@Composable
private fun TemporaryPasswordScreen(viewModel: AccountViewModel, state: AccountUiState) {
    var newPassword by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var showNewPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    AuthScreenFrame(
        title = "SET A NEW PASSWORD",
        subtitle = "Your temporary code is verified. Choose a new password to continue."
    ) {
        OutlinedTextField(
            value = newPassword,
            onValueChange = { newPassword = it },
            label = { Text("New Password") },
            supportingText = { Text("At least 4 characters") },
            visualTransformation = if (showNewPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showNewPassword = !showNewPassword }) {
                    Icon(
                        imageVector = if (showNewPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showNewPassword) "Hide password" else "Show password"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text("Confirm New Password") },
            visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                    Icon(
                        imageVector = if (showConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        if (!state.message.isNullOrBlank()) {
            Text(state.message, color = MaterialTheme.colorScheme.error)
        }
        Button(
            onClick = { viewModel.changeTemporaryPassword(newPassword, confirmPassword) },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (state.isLoading) {
                CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp))
            } else {
                Text("Change Password and Continue")
            }
        }
    }
}

@Composable
private fun RegisterScreen(viewModel: AccountViewModel, state: AccountUiState) {
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var acceptedTerms by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }
    var showTerms by remember { mutableStateOf(false) }

    if (showTerms) {
        AlertDialog(
            onDismissRequest = { showTerms = false },
            title = { Text("Terms and Conditions") },
            text = {
                Column(
                    modifier = Modifier.heightIn(max = 400.dp).verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text("By creating an account and using this app, you agree to the following:")
                    Text("• Account security: Provide accurate details and keep your password private. You are responsible for activity on your account.")
                    Text("• SMS permission: The app needs SMS access to find and display Telebirr transaction messages on your device. You can manage this permission in Android settings.")
                    Text("• Transaction information: Parsed transaction details are provided for convenience. Check your official Telebirr records if a transaction is unclear.")
                    Text("• Plans and payments: Review the plan duration and price before continuing. Payments are subject to the instructions shown during checkout.")
                    Text("• Lawful use: Use the app only with accounts and device data you are authorized to access.")
                    Text("If you do not agree, do not create an account or continue using the app.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    acceptedTerms = true
                    showTerms = false
                }) { Text("I Agree") }
            },
            dismissButton = {
                TextButton(onClick = { showTerms = false }) { Text("Close") }
            }
        )
    }

    AuthScreenFrame(
        title = "WELCOME!",
        subtitle = "Sign Up and Start Using The APP!"
    ) {
        OutlinedTextField(fullName, { fullName = it }, label = { Text("Full Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text("Phone Number") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = password,
            onValueChange = { password = it },
            label = { Text("Password") },
            supportingText = { Text("At least 4 characters") },
            visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showPassword = !showPassword }) {
                    Icon(
                        imageVector = if (showPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showPassword) "Hide password" else "Show password"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        OutlinedTextField(
            value = confirmPassword,
            onValueChange = { confirmPassword = it },
            label = { Text("Confirm Password") },
            visualTransformation = if (showConfirmPassword) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            singleLine = true,
            trailingIcon = {
                IconButton(onClick = { showConfirmPassword = !showConfirmPassword }) {
                    Icon(
                        imageVector = if (showConfirmPassword) Icons.Outlined.VisibilityOff else Icons.Outlined.Visibility,
                        contentDescription = if (showConfirmPassword) "Hide password" else "Show password"
                    )
                }
            },
            modifier = Modifier.fillMaxWidth()
        )
        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
            Checkbox(acceptedTerms, { acceptedTerms = it })
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("I accept ", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Terms and Conditions",
                    modifier = Modifier.clickable(role = Role.Button) { showTerms = true },
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
        if (!state.message.isNullOrBlank()) Text(state.message, color = MaterialTheme.colorScheme.error)
        Button(
            onClick = {
                viewModel.register(RegisterRequest(fullName, phone, password, confirmPassword, acceptedTerms))
            },
            enabled = !state.isLoading,
            modifier = Modifier.fillMaxWidth().height(52.dp)
        ) {
            if (state.isLoading) CircularProgressIndicator(modifier = Modifier.height(20.dp).width(20.dp)) else Text("Sign Up")
        }
        TextButton(onClick = viewModel::showLogin, modifier = Modifier.fillMaxWidth()) { Text("Already registered? Sign in") }
    }
}

@Composable
private fun AuthScreenFrame(
    title: String,
    subtitle: String,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(rememberScrollState())
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    MaterialTheme.colorScheme.primary,
                    RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
                )
                .statusBarsPadding()
                .padding(start = 24.dp, top = 28.dp, end = 24.dp, bottom = 52.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                    Text(
                        "TT",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                        color = Color.White,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Spacer(Modifier.weight(1f))
                Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            }
            Spacer(Modifier.height(16.dp))
            Text(
                subtitle,
                modifier = Modifier.fillMaxWidth(),
                color = Color.White.copy(alpha = 0.86f),
                style = MaterialTheme.typography.bodyLarge,
                textAlign = TextAlign.Center
            )
        }
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .offset(y = (-28).dp),
            shape = RoundedCornerShape(8.dp),
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = 3.dp
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                content = content
            )
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun PlansScreen(viewModel: AccountViewModel, state: AccountUiState, expired: Boolean) {
    if (expired) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Subscription Expired") },
            text = { Text(state.message ?: "Renew your subscription to access the SMS dashboard.") },
            confirmButton = { TextButton(onClick = viewModel::loadPlans) { Text("View Plans") } },
            dismissButton = {}
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(if (expired) "Renew Subscription" else "Subscription Plans", style = MaterialTheme.typography.headlineMedium)
        if (state.isLoading) CircularProgressIndicator()
        state.plans.forEach { plan ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plan.plan_name, style = MaterialTheme.typography.titleMedium)
                    Text("ETB ${plan.price}", style = MaterialTheme.typography.titleLarge)
                    Text(plan.description ?: "${plan.duration} day subscription")
                    Button(onClick = { viewModel.createPayment(plan.id) }, enabled = !state.isLoading, modifier = Modifier.fillMaxWidth()) {
                        Text("Continue")
                    }
                }
            }
        }
        state.pendingPayment?.let { payment ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Payment Request")
                    Text("Reference: ${payment.order_reference}")
                    Text("Amount: ETB ${payment.amount}")
                    Text(if (payment.mock) "Development mock payment - no real charge" else "Official Telebirr payment")
                    if (payment.mock) {
                        Button(onClick = { viewModel.verifyPayment(payment.order_reference) }, modifier = Modifier.fillMaxWidth()) {
                            Text("Confirm Mock Payment")
                        }
                    }
                }
            }
        }
        if (!state.message.isNullOrBlank()) Text(state.message, color = if (state.message.contains("mock", true)) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error)
    }
}

@Composable
private fun SuspendedScreen(message: String?, onLogoutRequested: () -> Unit) {
    Column(
        modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(20.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    "Access Suspended",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    message ?: "Your account is suspended.",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = onLogoutRequested) { Text("Logout") }
            }
        }
    }
}

@Composable
private fun ProfileScreen(viewModel: AccountViewModel, state: AccountUiState, onLogoutRequested: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            "MY PROFILE",
            modifier = Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground
        )
        Spacer(Modifier.height(20.dp))

        Card(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            colors = androidx.compose.material3.CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.surface
            ),
            elevation = androidx.compose.material3.CardDefaults.cardElevation(defaultElevation = 5.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                state.profile?.let { profile ->
                    val initials = profile.full_name.trim()
                        .split(Regex("\\s+"))
                        .filter(String::isNotBlank)
                        .take(2)
                        .joinToString("") { it.take(1).uppercase() }
                        .ifBlank { "U" }

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Text(
                            initials,
                            modifier = Modifier.padding(horizontal = 22.dp, vertical = 16.dp),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            style = MaterialTheme.typography.headlineMedium
                        )
                    }
                    Text(
                        profile.full_name,
                        color = MaterialTheme.colorScheme.onSurface,
                        style = MaterialTheme.typography.titleLarge
                    )

                    Surface(
                        shape = RoundedCornerShape(50),
                        color = if (profile.account_status.equals("active", ignoreCase = true)) {
                            MaterialTheme.colorScheme.tertiaryContainer
                        } else {
                            MaterialTheme.colorScheme.errorContainer
                        }
                    ) {
                        Text(
                            "●  ${profile.account_status.replaceFirstChar { it.uppercase() }} account",
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                            color = if (profile.account_status.equals("active", ignoreCase = true)) {
                                MaterialTheme.colorScheme.onTertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.onErrorContainer
                            },
                            style = MaterialTheme.typography.labelLarge
                        )
                    }

                    ProfileInfoItem(label = "PHONE NUMBER", value = profile.phone_number)
                    ProfileInfoItem(label = "ACCOUNT ID", value = "#${profile.id}")
                } ?: run {
                    if (state.isLoading) {
                        CircularProgressIndicator()
                    } else {
                        Text(
                            state.message ?: "Profile details are unavailable.",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyLarge
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::refreshSession,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Back")
                    }
                    Button(
                        onClick = onLogoutRequested,
                        modifier = Modifier.weight(1f),
                        colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        )
                    ) {
                        Text("Log out")
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileInfoItem(label: String, value: String) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                label,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.labelSmall
            )
            Text(
                value,
                color = MaterialTheme.colorScheme.onSurface,
                style = MaterialTheme.typography.bodyLarge
            )
        }
    }
}

@Composable
private fun AuthorizedScreen(viewModel: AccountViewModel, accountCreatedAtMillis: Long?) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Button(
                onClick = viewModel::showProfile,
                modifier = Modifier.height(48.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 18.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = null,
                    modifier = Modifier.padding(end = 8.dp)
                )
                Text("Profile", style = MaterialTheme.typography.labelLarge)
            }
        }
        SmsReaderApp(minimumTransactionTimeMillis = accountCreatedAtMillis)
    }
}

@Composable
private fun CenterMessage(message: String) {
    Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        if (message == "Loading account...") CircularProgressIndicator()
        Spacer(Modifier.height(12.dp))
        Text(message)
    }
}
