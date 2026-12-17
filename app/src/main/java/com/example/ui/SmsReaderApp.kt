package com.example.ui

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.R
import com.example.ui.components.PermissionGateScreen
import com.example.ui.components.SmsHeaderBar
import com.example.ui.components.SmsStatsAndFilterBar
import com.example.ui.components.SmsTableSection

@Composable
fun SmsReaderApp(
    minimumTransactionTimeMillis: Long? = null,
    viewModel: SmsViewModel = viewModel(
        key = "sms-reader-${minimumTransactionTimeMillis ?: "all"}",
        factory = SmsViewModel.provideFactory(
            context = LocalContext.current,
            minimumTransactionTimeMillis = minimumTransactionTimeMillis
        )
    )
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var hasAutoRequestedOnLaunch by rememberSaveable { mutableStateOf(false) }
    var showResetConfirmation by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        val activity = context.findActivity()
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_SMS)
        } ?: false
        viewModel.onPermissionEvaluated(
            granted = granted,
            shouldShowRationale = showRationale,
            fromPermissionDialog = true
        )
    }

    // Automatically evaluate permission on launch & trigger the READ_SMS prompt immediately if not yet granted
    LaunchedEffect(Unit) {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_SMS
        ) == PackageManager.PERMISSION_GRANTED
        val activity = context.findActivity()
        val showRationale = activity?.let {
            ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_SMS)
        } ?: false

        viewModel.onPermissionEvaluated(
            granted = granted,
            shouldShowRationale = showRationale,
            fromPermissionDialog = false
        )

        if (!granted && !hasAutoRequestedOnLaunch) {
            hasAutoRequestedOnLaunch = true
            permissionLauncher.launch(Manifest.permission.READ_SMS)
        }
    }

    // Re-check permission & fetch latest messages when returning from Settings or Samsung/Google Messages
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.READ_SMS
                ) == PackageManager.PERMISSION_GRANTED
                val activity = context.findActivity()
                val showRationale = activity?.let {
                    ActivityCompat.shouldShowRequestPermissionRationale(it, Manifest.permission.READ_SMS)
                } ?: false
                viewModel.onPermissionEvaluated(
                    granted = granted,
                    shouldShowRationale = showRationale,
                    fromPermissionDialog = false
                )
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    Scaffold(
        modifier = Modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets.safeDrawing,
    ) { innerPadding ->
        if (!uiState.hasSmsPermission) {
            PermissionGateScreen(
                hasPromptedBefore = uiState.hasPromptedPermission,
                shouldShowRationale = uiState.shouldShowRationale,
                onRequestPermission = {
                    permissionLauncher.launch(Manifest.permission.READ_SMS)
                },
                onOpenSettings = {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null)
                    ).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    }
                    context.startActivity(intent)
                },
                modifier = Modifier.padding(innerPadding)
            )
        } else {
            val successState = uiState.contentState as? SmsContentState.Success

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                SmsHeaderBar(
                    autoSyncActive = uiState.autoSyncActive,
                    lastSyncedMillis = successState?.lastSyncedMillis,
                    selectedLimit = uiState.selectedLimit,
                    isRefreshing = uiState.isRefreshing,
                    onLimitSelected = viewModel::onLimitSelected,
                    onRefreshClick = { viewModel.refreshMessages(showLoadingSpinner = false) }
                )

                SmsStatsAndFilterBar(
                    showingCount = successState?.totalTransactions ?: 0,
                    todayTransactionsCount = successState?.todayTransactionsCount ?: 0,
                    newTransactionsCount = uiState.newTransactionsCount,
                    searchQuery = uiState.searchQuery,
                    onSearchQueryChanged = viewModel::onSearchQueryChanged,
                    onResetNewTransactions = { showResetConfirmation = true }
                )

                SmsTableSection(
                    contentState = uiState.contentState,
                    isRefreshing = uiState.isRefreshing,
                    onRefresh = { viewModel.refreshMessages(showLoadingSpinner = false) },
                    modifier = Modifier.weight(1f)
                )
            }
        }

        if (showResetConfirmation) {
            AlertDialog(
                onDismissRequest = { showResetConfirmation = false },
                title = { Text(stringResource(R.string.reset_new_dialog_title)) },
                text = { Text(stringResource(R.string.reset_new_dialog_message)) },
                confirmButton = {
                    TextButton(
                        onClick = {
                            viewModel.resetNewTransactions()
                            showResetConfirmation = false
                        }
                    ) {
                        Text(stringResource(R.string.confirm_reset))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { showResetConfirmation = false }) {
                        Text(stringResource(R.string.cancel))
                    }
                }
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
