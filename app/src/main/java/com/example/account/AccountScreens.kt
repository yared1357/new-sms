package com.example.account

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
    val isAuthScreen = state.screen == AccountScreen.Login || state.screen == AccountScreen.Register

    SideEffect {
        val activity = context.findActivity() ?: return@SideEffect
        val insetsController = WindowCompat.getInsetsController(activity.window, view)
        insetsController.isAppearanceLightStatusBars = !isAuthScreen && !systemDarkTheme
        insetsController.isAppearanceLightNavigationBars = !isAuthScreen && !systemDarkTheme
    }

    when (state.screen) {
        AccountScreen.Loading -> CenterMessage("Loading account...")
        AccountScreen.Welcome -> WelcomeScreen(viewModel)
        AccountScreen.Login -> SmsTableTheme(darkTheme = false) { LoginScreen(viewModel, state) }
        AccountScreen.Register -> SmsTableTheme(darkTheme = false) { RegisterScreen(viewModel, state) }
        AccountScreen.Plans, AccountScreen.Expired -> PlansScreen(viewModel, state, state.screen == AccountScreen.Expired)
        AccountScreen.Suspended -> SuspendedScreen(viewModel, state.message)
        AccountScreen.Profile -> ProfileScreen(viewModel, state)
        AccountScreen.Authorized -> AuthorizedScreen(viewModel)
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

    if (showForgotPassword) {
        AlertDialog(
            onDismissRequest = { showForgotPassword = false },
            title = { Text("Forgot Password") },
            text = { Text("Contact the administrator to reset your account password securely.") },
            confirmButton = {
                TextButton(onClick = { showForgotPassword = false }) { Text("OK") }
            }
        )
    }

    AuthScreenFrame(
        title = "Welcome back",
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
            label = { Text("Password") },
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
private fun RegisterScreen(viewModel: AccountViewModel, state: AccountUiState) {
    var fullName by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var password by remember { mutableStateOf("") }
    var confirmPassword by remember { mutableStateOf("") }
    var acceptedTerms by remember { mutableStateOf(false) }
    var showPassword by remember { mutableStateOf(false) }
    var showConfirmPassword by remember { mutableStateOf(false) }

    AuthScreenFrame(
        title = "Create your account",
        subtitle = "A few details and you are ready to get started."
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
            Text("I accept the Terms and Conditions", style = MaterialTheme.typography.bodyMedium)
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
            Surface(color = Color.White.copy(alpha = 0.16f), shape = RoundedCornerShape(6.dp)) {
                Text(
                    "TT",
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    color = Color.White,
                    style = MaterialTheme.typography.labelLarge
                )
            }
            Spacer(Modifier.height(22.dp))
            Text(title, color = Color.White, style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(6.dp))
            Text(subtitle, color = Color.White.copy(alpha = 0.86f), style = MaterialTheme.typography.bodyLarge)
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
            dismissButton = { TextButton(onClick = viewModel::logout) { Text("Logout") } }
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
        TextButton(onClick = viewModel::logout) { Text("Logout") }
    }
}

@Composable
private fun SuspendedScreen(viewModel: AccountViewModel, message: String?) {
    Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
        Text("Access Suspended", style = MaterialTheme.typography.headlineMedium)
        Spacer(Modifier.height(8.dp))
        Text(message ?: "Your account is suspended.")
        Spacer(Modifier.height(24.dp))
        TextButton(onClick = viewModel::logout) { Text("Logout") }
    }
}

@Composable
private fun ProfileScreen(viewModel: AccountViewModel, state: AccountUiState) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Profile", style = MaterialTheme.typography.headlineMedium)
        state.profile?.let { profile ->
            Text("Name: ${profile.full_name}")
            Text("Phone: ${profile.phone_number}")
            Text("Account: ${profile.account_status}")
        }
        TextButton(onClick = viewModel::refreshSession) { Text("Back") }
        TextButton(onClick = viewModel::logout) { Text("Logout") }
    }
}

@Composable
private fun AuthorizedScreen(viewModel: AccountViewModel) {
    Column(Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.End
        ) {
            TextButton(onClick = viewModel::showProfile) { Text("Profile") }
            TextButton(onClick = viewModel::logout) { Text("Logout") }
        }
        SmsReaderApp()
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
