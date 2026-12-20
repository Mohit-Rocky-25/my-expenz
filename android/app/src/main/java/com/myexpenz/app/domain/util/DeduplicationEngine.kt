package com.myexpenz.app.domain.util

import com.myexpenz.app.domain.model.TransactionDirection
import com.myexpenz.app.domain.parser.ParsedTransactionCandidate
import java.security.MessageDigest
import java.util.Locale

/**
 * Generates stable event IDs, transaction fingerprints, and idempotency keys
 * to prevent duplicate transactions when Android re-posts or updates notifications.
 */
object DeduplicationEngine {

    private const val TWO_MINUTES_BUCKET_MS = 120_000L

    fun fingerprintFor(candidate: ParsedTransactionCandidate): String {
        val normalizedMerchant = candidate.merchant
            .lowercase(Locale.ROOT)
            .replace(Regex("""[^a-z0-9]"""), "")

        val base = if (!candidate.transactionRef.isNullOrBlank()) {
            // Exact reference-based fingerprint (immune to notification timestamp drift)
            listOf(
                candidate.source.packageName,
                candidate.direction.name,
                candidate.currency,
                candidate.amountMinor.toString(),
                candidate.transactionRef.uppercase(Locale.ROOT),
            ).joinToString("|")
        } else {
            // 2-minute bucketed fallback fingerprint for reposted/updated notifications
            val timeBucket = candidate.occurredAtMillis / TWO_MINUTES_BUCKET_MS
            listOf(
                candidate.source.packageName,
                candidate.direction.name,
                candidate.currency,
                candidate.amountMinor.toString(),
                normalizedMerchant,
                timeBucket.toString(),
            ).joinToString("|")
        }
        return sha256Hex(base)
    }

    fun eventIdFor(
        packageName: String,
        notificationKey: String,
        fingerprint: String,
    ): String = sha256Hex("$packageName|$notificationKey|$fingerprint").take(32)

    fun idempotencyKeyFor(fingerprint: String): String = "txn_$fingerprint"

    fun manualFingerprint(
        amountMinor: Long,
        currency: String,
        merchant: String,
        direction: TransactionDirection,
        occurredAtMillis: Long,
    ): String {
        val normalized = merchant.lowercase(Locale.ROOT).replace(Regex("""[^a-z0-9]"""), "")
        return sha256Hex("manual|${direction.name}|$currency|$amountMinor|$normalized|$occurredAtMillis")
    }

    private fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.toByteArray(Charsets.UTF_8))
        return buildString(digest.size * 2) {
            for (b in digest) {
                val i = b.toInt() and 0xFF
                append("0123456789abcdef"[i ushr 4])
                append("0123456789abcdef"[i and 0x0F])
            }
        }
    }
}
