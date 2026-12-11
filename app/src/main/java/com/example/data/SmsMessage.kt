package com.example.data

import android.provider.Telephony

enum class SmsType(val code: Int) {
    INBOX(Telephony.Sms.MESSAGE_TYPE_INBOX),
    SENT(Telephony.Sms.MESSAGE_TYPE_SENT),
    DRAFT(Telephony.Sms.MESSAGE_TYPE_DRAFT),
    OUTBOX(Telephony.Sms.MESSAGE_TYPE_OUTBOX),
    OTHER(-1);

    companion object {
        fun fromTypeCode(code: Int): SmsType = when (code) {
            Telephony.Sms.MESSAGE_TYPE_INBOX -> INBOX
            Telephony.Sms.MESSAGE_TYPE_SENT -> SENT
            Telephony.Sms.MESSAGE_TYPE_DRAFT -> DRAFT
            Telephony.Sms.MESSAGE_TYPE_OUTBOX -> OUTBOX
            else -> OTHER
        }
    }
}

data class SmsMessage(
    val id: Long,
    val threadId: Long,
    val address: String,
    val body: String,
    val timestampMillis: Long,
    val type: SmsType,
    val isRead: Boolean,
    val serviceCenter: String? = null
)

enum class SortColumn {
    INDEX,
    SENDER,
    AMOUNT,
    DATE,
    TIME,
    STATUS
}

enum class SortDirection {
    ASC,
    DESC;

    fun toggled(): SortDirection = if (this == DESC) ASC else DESC
}

data class TelebirrTransaction(
    val smsId: Long,
    val senderName: String,
    val amountMinorUnits: Long,
    val timestampMillis: Long,
    val isNew: Boolean = false
)
