package com.myexpenz.app.domain.util

import com.myexpenz.app.domain.model.MoneyTransaction
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object CsvExporter {
    private val formatter = DateTimeFormatter.ISO_OFFSET_DATE_TIME

    fun export(
        transactions: List<MoneyTransaction>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val header = listOf(
            "id",
            "occurred_at",
            "direction",
            "amount",
            "currency",
            "merchant",
            "category",
            "status",
            "provenance",
            "source_app",
            "transaction_ref",
            "sync_state",
        ).joinToString(",")

        val rows = transactions.map { tx ->
            val ts = Instant.ofEpochMilli(tx.occurredAtMillis).atZone(zoneId).format(formatter)
            val amountStr = String.format(Locale.ROOT, "%.2f", tx.amountMajor)
            listOf(
                tx.id,
                ts,
                tx.direction.name,
                amountStr,
                tx.currency,
                tx.merchant,
                tx.category.displayName,
                tx.status.name,
                tx.provenance.name,
                tx.sourceAppName,
                tx.transactionRef.orEmpty(),
                tx.syncState.name,
            ).joinToString(",") { escape(it) }
        }

        return (listOf(header) + rows).joinToString("\r\n")
    }

    private fun escape(value: String): String {
        val needsQuotes = value.any { it == ',' || it == '"' || it == '\n' || it == '\r' }
        return if (needsQuotes) "\"${value.replace("\"", "\"\"")}\"" else value
    }
}
