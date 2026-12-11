package com.example

import android.Manifest
import android.app.Application
import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.data.SmsRepository
import com.example.data.SortColumn
import com.example.data.SortDirection
import com.example.data.TelebirrTransaction
import com.example.ui.SmsContentState
import com.example.ui.SmsReaderApp
import com.example.ui.SmsViewModel
import com.example.ui.components.SmsTableSection
import com.example.ui.components.formatTableTransactionTime
import com.example.ui.theme.SmsTableTheme
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun `read app name string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Telebirr Transactions", appName)
    }

    @Test
    fun `permission gate displays when sms permission is missing`() {
        val fakeRepo = FakeSmsRepository(emptyList())
        val viewModel = SmsViewModel(repository = fakeRepo)

        composeTestRule.setContent {
            SmsTableTheme {
                SmsReaderApp(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("grant_permission_button")
            .performScrollTo()
            .assertIsDisplayed()
    }

    @Test
    fun `table renders only transaction fields`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)

        val sampleTransactions = listOf(
            TelebirrTransaction(
                smsId = 1L,
                senderName = "Abebe Kebede",
                amountMinorUnits = 200_000L,
                timestampMillis = 1_765_000_000_000L
            )
        )
        val fakeRepo = FakeSmsRepository(sampleTransactions)
        val viewModel = SmsViewModel(repository = fakeRepo)

        composeTestRule.setContent {
            SmsTableTheme {
                SmsReaderApp(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("sms_table_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("Today").assertExists()
        composeTestRule.onNodeWithText("New").assertExists()
        composeTestRule.onNodeWithText("Abebe Kebede").assertIsDisplayed()
        composeTestRule.onNodeWithText("2,000.00").assertIsDisplayed()
        composeTestRule.onNodeWithText("OLD").assertExists()
        composeTestRule.onNodeWithText("492817").assertDoesNotExist()
    }

    @Test
    fun `reset counter asks for confirmation and cancel or confirm keeps transactions`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).grantPermissions(Manifest.permission.READ_SMS)
        val fakeRepo = FakeSmsRepository(
            listOf(TelebirrTransaction(10L, "Abebe Kebede", 200_000L, 1_765_000_000_000L))
        )
        val viewModel = SmsViewModel(repository = fakeRepo)

        composeTestRule.setContent {
            SmsTableTheme {
                SmsReaderApp(viewModel = viewModel)
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("reset_new_counter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset New Transactions?").assertIsDisplayed()
        composeTestRule.onNodeWithText("Cancel").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Reset New Transactions?").assertDoesNotExist()
        composeTestRule.onNodeWithText("Abebe Kebede").assertIsDisplayed()

        composeTestRule.onNodeWithTag("reset_new_counter_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Confirm Reset").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithText("Abebe Kebede").assertIsDisplayed()
        assertEquals(0, viewModel.uiState.value.newTransactionsCount)
        assertEquals(
            false,
            (viewModel.uiState.value.contentState as com.example.ui.SmsContentState.Success)
                .allTransactions.single().isNew
        )
    }

    @Test
    fun `new transaction table row displays NEW status`() {
        val transaction = TelebirrTransaction(
            smsId = 99L,
            senderName = "Abebe Kebede",
            amountMinorUnits = 200_000L,
            timestampMillis = 1_765_000_000_000L,
            isNew = true
        )

        composeTestRule.setContent {
            SmsTableTheme {
                SmsTableSection(
                    contentState = SmsContentState.Success(
                        allTransactions = listOf(transaction),
                        filteredTransactions = listOf(transaction),
                        totalTransactions = 1,
                        todayTransactionsCount = 1,
                        lastSyncedMillis = 1_765_000_000_000L
                    ),
                    isRefreshing = false,
                    sortColumn = SortColumn.DATE,
                    sortDirection = SortDirection.DESC,
                    onRefresh = {},
                    onSortColumnClicked = {}
                )
            }
        }

        composeTestRule.onNodeWithTag("sms_table_list").assertIsDisplayed()
        composeTestRule.onNodeWithText("NEW").assertExists()
        composeTestRule.onNodeWithText(
            formatTableTransactionTime(transaction.timestampMillis)
        ).assertExists()
    }
}

class FakeSmsRepository(
    var transactions: List<TelebirrTransaction>
) : SmsRepository {
    val changeFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override suspend fun fetchTransactions(): List<TelebirrTransaction> = transactions

    override fun observeSmsChanges(): Flow<Unit> = changeFlow
}
