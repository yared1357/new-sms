package com.example.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AccountCircle
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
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

    BackHandler(enabled = state.screen == AccountScreen.Profile) {
        viewModel.closeProfile()
    }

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
        AccountScreen.Plans, AccountScreen.Expired -> PlansScreen(
            viewModel,
            state,
            state.screen == AccountScreen.Expired,
            requestLogout
        )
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
private fun PlansScreen(
    viewModel: AccountViewModel,
    state: AccountUiState,
    expired: Boolean,
    onLogoutRequested: () -> Unit
) {
    val clipboardManager = LocalClipboardManager.current
    var selectedRenewalPlan by remember { mutableStateOf<PlanData?>(null) }
    var showRenewalConfirmation by remember { mutableStateOf(false) }
    var paymentNumberCopied by remember { mutableStateOf(false) }

    androidx.compose.runtime.LaunchedEffect(expired) {
        if (expired) {
            if (state.plans.isEmpty()) viewModel.loadPackageOptions()
            viewModel.loadLatestPackageRequest()
        }
    }

    if (showRenewalConfirmation && selectedRenewalPlan != null) {
        val plan = selectedRenewalPlan!!
        AlertDialog(
            onDismissRequest = { showRenewalConfirmation = false },
            title = { Text("Send package request?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${plan.duration} ${if (plan.duration == 1) "Day" else "Days"} = ETB ${plan.price}")
                    Text("Request ${plan.plan_name} from the administrator?")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRenewalConfirmation = false
                    selectedRenewalPlan = null
                    viewModel.requestPackage(plan)
                }) { Text("Send request") }
            },
            dismissButton = {
                TextButton(onClick = { showRenewalConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    state.packageRequestResult?.let { requestResult ->
        AlertDialog(
            onDismissRequest = viewModel::clearPackageRequestResult,
            title = { Text(if (state.packageRequestSucceeded) "Request sent" else "Package request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(requestResult)
                    state.submittedPackage?.takeIf { state.packageRequestSucceeded }?.let { submittedPackage ->
                        Text("Telebirr payment number", style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("0926862255", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = {
                                clipboardManager.setText(AnnotatedString("0926862255"))
                                paymentNumberCopied = true
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Telebirr number")
                            }
                            if (paymentNumberCopied) Text("Copied", style = MaterialTheme.typography.labelMedium)
                        }
                        Text("Amount: ETB ${submittedPackage.price}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearPackageRequestResult) { Text("OK") }
            }
        )
    }

    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (expired) "Renew Subscription" else "Subscription Plans",
                modifier = Modifier.weight(1f),
                style = MaterialTheme.typography.headlineMedium
            )
            if (expired) {
                Button(
                    onClick = onLogoutRequested,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                ) {
                    Text("Log out")
                }
            }
        }
        if (expired) {
            Text(
                "Your subscription has expired. Renew a package to restore access.",
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyLarge
            )
            state.subscription?.let { subscription ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = androidx.compose.material3.CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                ) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("CURRENT PACKAGE", style = MaterialTheme.typography.labelLarge)
                        Text(subscription.plan_name, style = MaterialTheme.typography.titleLarge)
                        if (subscription.duration > 0) {
                            Text("${subscription.duration} ${if (subscription.duration == 1) "day" else "days"}")
                        }
                        if (subscription.price.isNotBlank()) {
                            Text("ETB ${subscription.price}", style = MaterialTheme.typography.titleMedium)
                        }
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.errorContainer
                        ) {
                            Text(
                                "Expired",
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                color = MaterialTheme.colorScheme.onErrorContainer,
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        Text("Expired on ${subscription.expiry_date}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            Text("Available renewal packages", style = MaterialTheme.typography.titleLarge)
            state.latestPackageRequest?.let { request ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Latest request: ${request.status.replaceFirstChar { it.uppercase() }}")
                    TextButton(
                        onClick = viewModel::loadLatestPackageRequest,
                        enabled = !state.isRefreshingPackageStatus
                    ) {
                        Text(if (state.isRefreshingPackageStatus) "Checking..." else "Refresh")
                    }
                }
            }
        }
        if (state.isLoading) CircularProgressIndicator()
        state.plans.forEach { plan ->
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(plan.plan_name, style = MaterialTheme.typography.titleMedium)
                    Text("ETB ${plan.price}", style = MaterialTheme.typography.titleLarge)
                    Text(plan.description ?: "${plan.duration} day subscription")
                    Button(
                        onClick = {
                            if (expired) {
                                selectedRenewalPlan = plan
                                showRenewalConfirmation = true
                            } else {
                                viewModel.createPayment(plan.id)
                            }
                        },
                        enabled = !state.isLoading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (expired) "Request this package" else "Continue")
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
    var deviceNowMillis by remember { mutableStateOf(System.currentTimeMillis()) }
    val expiryAtMillis = state.subscription?.expiry_at_millis ?: 0L

    androidx.compose.runtime.LaunchedEffect(expiryAtMillis) {
        while (expiryAtMillis > 0L) {
            deviceNowMillis = System.currentTimeMillis()
            kotlinx.coroutines.delay(60_000L)
        }
    }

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

                state.subscription?.let { subscription ->
                    val remainingMillis = expiryAtMillis - deviceNowMillis
                    val isApprovedAndActive = subscription.status.equals("active", ignoreCase = true) && remainingMillis > 0L
                    val expiryLabel = java.text.DateFormat.getDateTimeInstance(
                        java.text.DateFormat.MEDIUM,
                        java.text.DateFormat.SHORT
                    ).format(java.util.Date(expiryAtMillis))

                    Text(
                        "SUBSCRIPTION",
                        modifier = Modifier.fillMaxWidth(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge
                    )
                    ProfileInfoItem(label = "PACKAGE", value = subscription.plan_name)
                    ProfileInfoItem(
                        label = "STATUS",
                        value = when {
                            isApprovedAndActive -> "Approved"
                            remainingMillis <= 0L -> "Expired"
                            else -> subscription.status.replaceFirstChar { it.uppercase() }
                        }
                    )
                    ProfileInfoItem(label = "EXPIRES ON", value = expiryLabel)
                    ProfileInfoItem(
                        label = "TIME REMAINING",
                        value = formatRemainingSubscriptionTime(expiryAtMillis, deviceNowMillis)
                    )
                }

                Text(
                    "PACKAGE REQUEST",
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.labelLarge
                )
                state.latestPackageRequest?.let { request ->
                    ProfileInfoItem(
                        label = "PACKAGE",
                        value = "${request.plan_name} · ${request.duration} ${if (request.duration == 1) "Day" else "Days"} = ETB ${request.price}"
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = if (request.status.equals("approved", ignoreCase = true)) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            }
                        ) {
                            Text(
                                request.status.replaceFirstChar { it.uppercase() },
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                color = if (request.status.equals("approved", ignoreCase = true)) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                },
                                style = MaterialTheme.typography.labelLarge
                            )
                        }
                        TextButton(
                            onClick = viewModel::loadLatestPackageRequest,
                            enabled = !state.isRefreshingPackageStatus
                        ) {
                            Text(if (state.isRefreshingPackageStatus) "Checking..." else "Refresh status")
                        }
                    }
                } ?: Text(
                    "No package request yet.",
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    OutlinedButton(
                        onClick = viewModel::closeProfile,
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
    val state by viewModel.uiState.collectAsState()
    val clipboardManager = LocalClipboardManager.current
    var packageMenuExpanded by remember { mutableStateOf(false) }
    var selectedPlan by remember { mutableStateOf<PlanData?>(null) }
    var showRequestConfirmation by remember { mutableStateOf(false) }
    var paymentNumberCopied by remember { mutableStateOf(false) }

    if (showRequestConfirmation && selectedPlan != null) {
        val plan = selectedPlan!!
        AlertDialog(
            onDismissRequest = { showRequestConfirmation = false },
            title = { Text("Send package request?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("${plan.plan_name}: ${plan.duration} ${if (plan.duration == 1) "Day" else "Days"} = ETB ${plan.price}")
                    Text("After sending the request, pay with Telebirr to 0926862255. Your package stays pending until the administrator approves it.")
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showRequestConfirmation = false
                    selectedPlan = null
                    viewModel.requestPackage(plan)
                }) { Text("Confirm") }
            },
            dismissButton = {
                TextButton(onClick = { showRequestConfirmation = false }) { Text("Cancel") }
            }
        )
    }

    state.packageRequestResult?.let { requestResult ->
        AlertDialog(
            onDismissRequest = viewModel::clearPackageRequestResult,
            title = { Text(if (state.packageRequestSucceeded) "Request sent" else "Package request") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(requestResult)
                    state.submittedPackage?.takeIf { state.packageRequestSucceeded }?.let { submittedPackage ->
                        Text("Telebirr payment number", style = MaterialTheme.typography.labelLarge)
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("0926862255", style = MaterialTheme.typography.titleMedium)
                            IconButton(onClick = {
                                clipboardManager.setText(AnnotatedString("0926862255"))
                                paymentNumberCopied = true
                            }) {
                                Icon(Icons.Outlined.ContentCopy, contentDescription = "Copy Telebirr number")
                            }
                            if (paymentNumberCopied) Text("Copied", style = MaterialTheme.typography.labelMedium)
                        }
                        Text("Amount: ETB ${submittedPackage.price}")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = viewModel::clearPackageRequestResult) { Text("OK") }
            }
        )
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                androidx.compose.foundation.layout.Box {
                    Button(
                        onClick = {
                            packageMenuExpanded = true
                            if (state.plans.isEmpty()) viewModel.loadPackageOptions()
                        },
                        enabled = !state.isLoading,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) { Text("Package") }
                    DropdownMenu(
                        expanded = packageMenuExpanded,
                        onDismissRequest = { packageMenuExpanded = false }
                    ) {
                        if (state.plans.isEmpty()) {
                            DropdownMenuItem(
                                text = { Text(if (state.isLoading) "Loading packages..." else "No active packages") },
                                onClick = { packageMenuExpanded = false },
                                enabled = false
                            )
                        } else {
                            state.plans.forEach { plan ->
                                DropdownMenuItem(
                                    text = {
                                        Column {
                                            Text("${plan.duration} ${if (plan.duration == 1) "Day" else "Days"} = ETB ${plan.price}")
                                            Text(plan.plan_name, style = MaterialTheme.typography.labelSmall)
                                        }
                                    },
                                    onClick = {
                                        selectedPlan = plan
                                        packageMenuExpanded = false
                                    }
                                )
                            }
                        }
                    }
                }
                if (selectedPlan != null) {
                    OutlinedButton(
                        onClick = { showRequestConfirmation = true },
                        enabled = !state.isLoading,
                        modifier = Modifier.widthIn(max = 170.dp)
                        ) {
                            Text(
                                text = "Request ${selectedPlan?.plan_name.orEmpty()}",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                }
            }
            IconButton(
                onClick = viewModel::showProfile,
                modifier = Modifier.height(48.dp).width(48.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.AccountCircle,
                    contentDescription = "Profile",
                    modifier = Modifier.fillMaxSize(.8f),
                    tint = MaterialTheme.colorScheme.primary
                )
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

private fun formatRemainingSubscriptionTime(expiryAtMillis: Long, nowMillis: Long): String {
    val remainingMillis = expiryAtMillis - nowMillis
    if (remainingMillis <= 0L) return "Expired"

    val remainingMinutes = (remainingMillis + 59_999L) / 60_000L
    val days = remainingMinutes / (24 * 60)
    val hours = (remainingMinutes % (24 * 60)) / 60
    val minutes = remainingMinutes % 60
    return when {
        days > 0 -> "$days days, $hours hours remaining"
        hours > 0 -> "$hours hours, $minutes minutes remaining"
        else -> "$minutes minutes remaining"
    }
}
