package com.myexpenz.app.domain.model

enum class TransactionDirection {
    DEBIT,
    CREDIT,
}

enum class TransactionStatus {
    DETECTED,
    NOTIFICATION_SUCCESS,
    BANK_CONFIRMED,
    PENDING,
    FAILED,
    REFUNDED,
    REVERSED,
    UNVERIFIED,
}

enum class RecordProvenance {
    NOTIFICATION_DERIVED,
    MANUAL_ENTRY,
    CSV_IMPORT,
    RECEIPT_IMPORT,
    BANK_STATEMENT,
}

enum class SourceCategory(val label: String) {
    UPI_APP("UPI & Wallets"),
    BANK_APP("Banking"),
    MESSAGING_PAY("Messaging Pay"),
    CUSTOM("Custom App"),
}

/**
 * Built-in directory of verified Android UPI, wallet, and banking applications.
 * All UPI & Banking sources auto-activate the moment Android Notification Access
 * is granted — users do NOT need to manually toggle each app.
 *
 * Messaging apps that mix chats and payments (e.g. WhatsApp) stay opt-in with
 * a strict payment-phrase guard.
 */
enum class PaymentSource(
    val packageName: String,
    val displayName: String,
    val shortCode: String,
    val category: SourceCategory,
    val enabledByDefault: Boolean,
    val requiresStrictPaymentGuard: Boolean,
    val validationNote: String,
) {
    GOOGLE_PAY(
        packageName = "com.google.android.apps.nbu.paisa.user",
        displayName = "Google Pay",
        shortCode = "GP",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = false,
        validationNote = "Verified package ID; fixture-tested parser; device validation pending."
    ),
    PHONEPE(
        packageName = "com.phonepe.app",
        displayName = "PhonePe",
        shortCode = "PP",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = false,
        validationNote = "Verified package ID; fixture-tested parser; device validation pending."
    ),
    PAYTM(
        packageName = "net.one97.paytm",
        displayName = "Paytm",
        shortCode = "PM",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = false,
        validationNote = "Verified package ID; fixture-tested parser; device validation pending."
    ),
    CRED(
        packageName = "com.dreamplug.androidapp",
        displayName = "CRED",
        shortCode = "CR",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = false,
        validationNote = "Verified package ID; fixture-tested parser; device validation pending."
    ),
    BHIM(
        packageName = "in.org.npci.upiapp",
        displayName = "BHIM UPI",
        shortCode = "BH",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified via NPCI/Juspay listing; uses universal payment parser."
    ),
    AMAZON_PAY(
        packageName = "in.amazon.mShop.android.shopping",
        displayName = "Amazon Pay",
        shortCode = "AZ",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; strict payment guard ignores delivery/promo alerts."
    ),
    MOBIKWIK(
        packageName = "com.mobikwik_new",
        displayName = "MobiKwik",
        shortCode = "MK",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal payment parser."
    ),
    FREECHARGE(
        packageName = "com.freecharge.android",
        displayName = "Freecharge",
        shortCode = "FC",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal payment parser."
    ),
    AIRTEL_THANKS(
        packageName = "com.myairtelapp",
        displayName = "Airtel Thanks",
        shortCode = "AT",
        category = SourceCategory.UPI_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; strict guard skips telecom plan promos."
    ),
    HDFC_BANK(
        packageName = "com.snapwork.hdfc",
        displayName = "HDFC Bank",
        shortCode = "HD",
        category = SourceCategory.BANK_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal bank alert parser."
    ),
    ICICI_IMOBILE(
        packageName = "com.csam.icici.bank.imobile",
        displayName = "ICICI iMobile",
        shortCode = "IC",
        category = SourceCategory.BANK_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal bank alert parser."
    ),
    SBI_YONO(
        packageName = "com.sbi.lotusintouch",
        displayName = "SBI YONO",
        shortCode = "SB",
        category = SourceCategory.BANK_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal bank alert parser."
    ),
    AXIS_MOBILE(
        packageName = "com.axis.mobile",
        displayName = "Axis Mobile",
        shortCode = "AX",
        category = SourceCategory.BANK_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified package ID; uses universal bank alert parser."
    ),
    KOTAK_BANK(
        packageName = "com.msf.kbank.mobile",
        displayName = "Kotak Bank",
        shortCode = "KT",
        category = SourceCategory.BANK_APP,
        enabledByDefault = true,
        requiresStrictPaymentGuard = true,
        validationNote = "Verified legacy Kotak package ID; users can add newer versions via Add App."
    ),
    WHATSAPP_PAY(
        packageName = "com.whatsapp",
        displayName = "WhatsApp Pay",
        shortCode = "WA",
        category = SourceCategory.MESSAGING_PAY,
        enabledByDefault = false,
        requiresStrictPaymentGuard = true,
        validationNote = "Opt-in only. Discards all regular chat notifications immediately in memory."
    );

    companion object {
        private val byPackage = entries.associateBy { it.packageName }

        fun fromPackage(packageName: String): PaymentSource? = byPackage[packageName]

        val allowlistedPackages: Set<String> = byPackage.keys
    }
}

/**
 * User-added custom payment/banking application outside the built-in directory.
 */
data class CustomPaymentApp(
    val packageName: String,
    val displayName: String,
    val enabledByUser: Boolean = true,
    val detectedCount: Int = 0,
    val lastDetectedAtMillis: Long? = null,
)

enum class ExpenseCategory(val displayName: String) {
    FOOD_AND_DINING("Food & Dining"),
    GROCERIES("Groceries"),
    SHOPPING("Shopping"),
    TRANSPORT("Transport"),
    BILLS_AND_UTILITIES("Bills & Utilities"),
    HOUSING_AND_RENT("Housing & Rent"),
    HEALTH("Health"),
    ENTERTAINMENT("Entertainment"),
    EDUCATION("Education"),
    TRANSFERS("Transfers"),
    INCOME("Income"),
    REFUND("Refund"),
    OTHER("Other");

    companion object {
        fun fromDisplayName(name: String): ExpenseCategory =
            entries.firstOrNull { it.displayName.equals(name, ignoreCase = true) } ?: OTHER
    }
}

data class MoneyTransaction(
    val id: String,
    val eventId: String,
    val fingerprint: String,
    val idempotencyKey: String,
    val amountMinor: Long,
    val currency: String,
    val merchant: String,
    val merchantResolved: Boolean,
    val direction: TransactionDirection,
    val status: TransactionStatus,
    val category: ExpenseCategory,
    val source: PaymentSource?,
    val sourceAppName: String,
    val transactionRef: String?,
    val occurredAtMillis: Long,
    val detectedAtMillis: Long,
    val parserConfidence: Float,
    val needsReview: Boolean,
    val provenance: RecordProvenance,
    val syncState: SyncState,
    val note: String? = null,
) {
    val amountMajor: Double
        get() = amountMinor / 100.0

    val isNotificationDerived: Boolean
        get() = provenance == RecordProvenance.NOTIFICATION_DERIVED
}
