package com.example

import com.example.data.SmsMessage
import com.example.data.SmsType
import com.example.data.SortColumn
import com.example.data.SortDirection
import com.example.data.TelebirrTransaction
import com.example.data.TelebirrTransactionParser
import com.example.ui.SmsContentState
import com.example.ui.SmsViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.util.Calendar

@OptIn(ExperimentalCoroutinesApi::class)
class SmsViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `parses incoming transaction from sender 127`() {
        val result = TelebirrTransactionParser.parse(sms())

        assertEquals("Yohanese Asmamaw", result?.senderName)
        assertEquals(1_000L, result?.amountMinorUnits)
        assertEquals(42L, result?.smsId)
    }

    @Test
    fun `rejects wrong sender outgoing transfer and non-transaction notices`() {
        val sample = sms()
        val transferred = sample.copy(body = "You have transferred ETB 10.00 to Yohanese Asmamaw(2519****3034)")
        val wrongSender = sample.copy(address = "1270")
        val phoneNumberSender = sample.copy(address = "+2517")
        val unrelatedNotice = sample.copy(body = "Your Telebirr balance is ETB 919.76")
        val sent = sample.copy(type = SmsType.SENT)

        listOf(transferred, wrongSender, phoneNumberSender, unrelatedNotice, sent).forEach { message ->
            assertNull(TelebirrTransactionParser.parse(message))
        }
    }

    @Test
    fun `initial existing transactions are old and observer adds new transactions once`() = runTest {
        val existing = TelebirrTransaction(42L, "Yohanese Asmamaw", 1_000L, 1_000L)
        val repo = FakeTransactionRepository(listOf(existing))
        val viewModel = SmsViewModel(repo, clock = { 9_999L }, defaultDispatcher = testDispatcher)

        viewModel.onPermissionEvaluated(granted = true, shouldShowRationale = false, fromPermissionDialog = true)
        advanceUntilIdle()

        val initialState = viewModel.uiState.value.contentState as SmsContentState.Success
        assertEquals(listOf(existing), initialState.filteredTransactions)
        assertEquals(1, initialState.totalTransactions)
        assertEquals(false, initialState.allTransactions.single().isNew)
        assertEquals(0, viewModel.uiState.value.newTransactionsCount)

        val firstIncoming = TelebirrTransaction(43L, "Abebe Kebede", 200_000L, 2_000L)
        repo.transactions = listOf(firstIncoming, existing)
        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()

        val firstState = viewModel.uiState.value.contentState as SmsContentState.Success
        assertEquals(1, viewModel.uiState.value.newTransactionsCount)
        assertTrue(firstState.allTransactions.first { it.smsId == 43L }.isNew)

        val secondIncoming = TelebirrTransaction(44L, "Meron Tesfaye", 50_000L, 3_000L)
        repo.transactions = listOf(secondIncoming, firstIncoming, existing)
        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.newTransactionsCount)

        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()
        assertEquals(2, viewModel.uiState.value.newTransactionsCount)
    }

    @Test
    fun `manual refresh does not count new IDs and reset starts a new counting period`() = runTest {
        val existing = TelebirrTransaction(1L, "Existing Sender", 100L, 1_000L)
        val manualOnly = TelebirrTransaction(2L, "Found By Refresh", 200L, 2_000L)
        val observedAfterReset = TelebirrTransaction(3L, "New After Reset", 300L, 3_000L)
        val repo = FakeTransactionRepository(listOf(existing))
        val viewModel = SmsViewModel(repo, defaultDispatcher = testDispatcher)

        viewModel.onPermissionEvaluated(granted = true, shouldShowRationale = false, fromPermissionDialog = true)
        advanceUntilIdle()

        repo.transactions = listOf(manualOnly, existing)
        viewModel.refreshMessages()
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.newTransactionsCount)
        assertTrue(
            (viewModel.uiState.value.contentState as SmsContentState.Success)
                .allTransactions.all { !it.isNew }
        )

        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.newTransactionsCount)

        val observedBeforeReset = TelebirrTransaction(4L, "Observed Sender", 400L, 4_000L)
        repo.transactions = listOf(observedBeforeReset, manualOnly, existing)
        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.newTransactionsCount)

        viewModel.resetNewTransactions()
        val resetState = viewModel.uiState.value.contentState as SmsContentState.Success
        assertEquals(0, viewModel.uiState.value.newTransactionsCount)
        assertEquals(3, resetState.allTransactions.size)
        assertTrue(resetState.allTransactions.none { it.isNew })

        repo.transactions = listOf(observedAfterReset, observedBeforeReset, manualOnly, existing)
        repo.changeFlow.tryEmit(Unit)
        advanceTimeBy(500L)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.newTransactionsCount)
        assertTrue(
            (viewModel.uiState.value.contentState as SmsContentState.Success)
                .allTransactions.first { it.smsId == observedAfterReset.smsId }.isNew
        )
    }

    @Test
    fun `new viewmodel treats all inbox transactions as old after restart`() = runTest {
        val inboxTransactions = listOf(
            TelebirrTransaction(1L, "Abebe", 100L, 100L, isNew = true),
            TelebirrTransaction(2L, "Meron", 200L, 200L, isNew = true)
        )
        val restartedViewModel = SmsViewModel(
            FakeTransactionRepository(inboxTransactions),
            defaultDispatcher = testDispatcher
        )

        restartedViewModel.onPermissionEvaluated(
            granted = true,
            shouldShowRationale = false,
            fromPermissionDialog = false
        )
        advanceUntilIdle()

        val restartedState = restartedViewModel.uiState.value.contentState as SmsContentState.Success
        assertEquals(0, restartedViewModel.uiState.value.newTransactionsCount)
        assertTrue(restartedState.allTransactions.none { it.isNew })
    }

    @Test
    fun `search sorting and limit apply only to parsed transaction records`() {
        val transactions = listOf(
            TelebirrTransaction(1L, "Zoe", 100L, 100L),
            TelebirrTransaction(2L, "Abebe", 300L, 300L),
            TelebirrTransaction(3L, "Abebe", 200L, 200L)
        )

        val result = SmsViewModel.applyFilterAndSort(
            transactions = transactions,
            query = "abebe",
            limit = 1,
            sortColumn = SortColumn.AMOUNT,
            sortDirection = SortDirection.DESC
        )

        assertEquals(listOf(300L), result.map { it.amountMinorUnits })
        assertTrue(result.all { it.senderName == "Abebe" })
    }

    @Test
    fun `today count includes only transactions within the local calendar day`() {
        val todayStart = Calendar.getInstance().apply {
            set(2026, Calendar.JUNE, 15, 0, 0, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
        val transactions = listOf(
            TelebirrTransaction(1L, "Yesterday", 100L, todayStart - 1L),
            TelebirrTransaction(2L, "Today One", 200L, todayStart),
            TelebirrTransaction(3L, "Today Two", 300L, todayStart + 60_000L),
            TelebirrTransaction(4L, "Tomorrow", 400L, todayStart + 86_400_000L)
        )

        assertEquals(
            2,
            SmsViewModel.countTransactionsToday(transactions, todayStart + 43_200_000L)
        )
    }

    private fun sms(
        address: String = "127",
        body: String = """Dear Yaredi
            |You have received ETB 10.00 from Yohanese Asmamaw(2519****3034) 100202 on 08/12/2026 21:26:15. Your transaction number is DL86B2ZQL6. Your current E-Money Account balance is ETB 919.76.
            |Thank you for using telebirr
            |Ethio telecom""".trimMargin(),
        type: SmsType = SmsType.INBOX
    ) = SmsMessage(
        id = 42L,
        threadId = 100L,
        address = address,
        body = body,
        timestampMillis = 1_765_000_000_000L,
        type = type,
        isRead = true
    )
}

private class FakeTransactionRepository(
    var transactions: List<TelebirrTransaction>
) : com.example.data.SmsRepository {
    val changeFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 4)

    override suspend fun fetchTransactions(): List<TelebirrTransaction> = transactions

    override fun observeSmsChanges(): Flow<Unit> = changeFlow
}