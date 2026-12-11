package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.account.AccountGate
import com.example.account.AccountRepository
import com.example.account.AccountViewModel
import com.example.ui.theme.SmsTableTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            SmsTableTheme {
                val repository = AccountRepository(
                    context = applicationContext,
                    baseUrl = BuildConfig.API_BASE_URL
                )
                val accountViewModel: AccountViewModel = viewModel(
                    factory = AccountViewModel.provideFactory(repository)
                )
                AccountGate(accountViewModel)
            }
        }
    }
}
