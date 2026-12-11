package com.example.data

import android.content.ContentResolver
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Telephony
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.withContext

interface SmsRepository {
    suspend fun fetchTransactions(): List<TelebirrTransaction>
    fun observeSmsChanges(): Flow<Unit>
}

class AndroidSmsRepository(
    private val contentResolver: ContentResolver
) : SmsRepository {

    override suspend fun fetchTransactions(): List<TelebirrTransaction> = withContext(Dispatchers.IO) {
        val projection = arrayOf(
            Telephony.Sms._ID,
            Telephony.Sms.THREAD_ID,
            Telephony.Sms.ADDRESS,
            Telephony.Sms.BODY,
            Telephony.Sms.DATE,
            Telephony.Sms.TYPE,
            Telephony.Sms.READ,
            Telephony.Sms.SERVICE_CENTER
        )

        val transactions = mutableListOf<TelebirrTransaction>()
        val sortOrder = "${Telephony.Sms.DATE} DESC"

        val cursor = contentResolver.query(
            Telephony.Sms.Inbox.CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        ) ?: throw IllegalStateException("SMS provider returned no cursor.")

        cursor.use {
            val idIdx = cursor.getColumnIndex(Telephony.Sms._ID)
            val threadIdx = cursor.getColumnIndex(Telephony.Sms.THREAD_ID)
            val addressIdx = cursor.getColumnIndex(Telephony.Sms.ADDRESS)
            val bodyIdx = cursor.getColumnIndex(Telephony.Sms.BODY)
            val dateIdx = cursor.getColumnIndex(Telephony.Sms.DATE)
            val typeIdx = cursor.getColumnIndex(Telephony.Sms.TYPE)
            val readIdx = cursor.getColumnIndex(Telephony.Sms.READ)
            val smscIdx = cursor.getColumnIndex(Telephony.Sms.SERVICE_CENTER)

            while (cursor.moveToNext()) {
                val id = if (idIdx >= 0) cursor.getLong(idIdx) else continue
                val threadId = if (threadIdx >= 0) cursor.getLong(threadIdx) else 0L
                val rawAddress = if (addressIdx >= 0) cursor.getString(addressIdx) else null
                val address = rawAddress ?: "Unknown"
                val body = if (bodyIdx >= 0) cursor.getString(bodyIdx).orEmpty() else ""
                val date = if (dateIdx >= 0) cursor.getLong(dateIdx) else 0L
                val typeCode = if (typeIdx >= 0) cursor.getInt(typeIdx) else Telephony.Sms.MESSAGE_TYPE_INBOX
                val isRead = if (readIdx >= 0) cursor.getInt(readIdx) == 1 else true
                val serviceCenter = if (smscIdx >= 0) cursor.getString(smscIdx) else null

                val message = SmsMessage(
                        id = id,
                        threadId = threadId,
                        address = address,
                        body = body,
                        timestampMillis = date,
                        type = SmsType.fromTypeCode(typeCode),
                        isRead = isRead,
                        serviceCenter = serviceCenter
                    )
                TelebirrTransactionParser.parse(message)?.let(transactions::add)
            }
        }

        transactions
    }

    override fun observeSmsChanges(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }

        contentResolver.registerContentObserver(
            Telephony.Sms.CONTENT_URI,
            true,
            observer
        )

        awaitClose {
            contentResolver.unregisterContentObserver(observer)
        }
    }
}
