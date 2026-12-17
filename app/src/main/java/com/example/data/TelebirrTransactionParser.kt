package com.example.data

import java.math.BigDecimal
import java.math.RoundingMode

object TelebirrTransactionParser {
    private val receivedPhrase = Regex("You have received", RegexOption.IGNORE_CASE)
    private val transferredPhrase = Regex("You have transferred", RegexOption.IGNORE_CASE)
    private val transactionDetails = Regex(
        "You have received\\s+ETB\\s+([\\d,]+(?:\\.\\d{1,2})?)\\s+from\\s+(.+?)\\s*\\(",
        RegexOption.IGNORE_CASE
    )

    fun parse(message: SmsMessage): TelebirrTransaction? {
        if (message.type != SmsType.INBOX || message.address != "127") return null
        if (!receivedPhrase.containsMatchIn(message.body) || transferredPhrase.containsMatchIn(message.body)) {
            return null
        }

        val details = transactionDetails.find(message.body) ?: return null
        val amountMinorUnits = runCatching {
            BigDecimal(details.groupValues[1].replace(",", ""))
                .setScale(2, RoundingMode.UNNECESSARY)
                .movePointRight(2)
                .longValueExact()
        }.getOrNull() ?: return null
        val senderName = details.groupValues[2].trim().takeIf(String::isNotEmpty) ?: return null
        return TelebirrTransaction(
            smsId = message.id,
            senderName = senderName,
            amountMinorUnits = amountMinorUnits,
            timestampMillis = message.timestampMillis
        )
    }
}