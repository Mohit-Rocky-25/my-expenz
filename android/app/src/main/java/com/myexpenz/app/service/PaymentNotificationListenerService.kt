package com.myexpenz.app.service

import android.app.Notification
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import com.myexpenz.app.MyExpenzApp
import com.myexpenz.app.domain.model.PaymentSource
import com.myexpenz.app.domain.parser.ParseResult
import com.myexpenz.app.domain.parser.ParserRegistry
import com.myexpenz.app.domain.parser.RawNotificationSnapshot
import com.myexpenz.app.sync.TransactionSyncWorker
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Real Android NotificationListenerService for My Expenz.
 *
 * Security & privacy invariants enforced in code:
 * 1. First step checks the originating package against the explicit
 *    [PaymentSource.allowlistedPackages] set BEFORE reading extras.
 * 2. Unrelated packages are returned from immediately — never parsed, never
 *    stored, never uploaded, never logged.
 * 3. Respects the user's Pause toggle and per-source enablement immediately.
 * 4. Raw notification text is discarded as soon as parsing finishes.
 * 5. Zero logging of notification payloads or transaction details.
 */
class PaymentNotificationListenerService : NotificationListenerService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val parserRegistry = ParserRegistry()

    override fun onNotificationPosted(sbn: StatusBarNotification?) {
        val posted = sbn ?: return
        val packageName = posted.packageName ?: return
        if (posted.isOngoing) return

        val app = application as? MyExpenzApp ?: return

        // Fast-path check for built-in allowlist (zero DB hit for obvious non-payment apps unless custom-added).
        val isBuiltIn = parserRegistry.isBuiltInAllowlisted(packageName)

        serviceScope.launch {
            try {
                // Respect user's global pause switch immediately.
                val prefs = app.trackingPreferences.getSnapshot()
                if (prefs.isTrackingPaused) return@launch

                val customApps = app.database.customAppDao().getAll()
                val enabledCustomMap = customApps.filter { it.enabledByUser }.associateBy { it.packageName }

                // Strict allowlist gate — ignore if neither built-in nor user-added.
                if (!isBuiltIn && packageName !in enabledCustomMap) return@launch

                val enabledSources = app.expenseRepository.getEnabledSources()
                if (isBuiltIn) {
                    val source = PaymentSource.fromPackage(packageName) ?: return@launch
                    if (source !in enabledSources) return@launch
                }

                // Read minimal notification text fields only after allowlist + user check.
                val extras = posted.notification?.extras ?: return@launch
                val snapshot = RawNotificationSnapshot(
                    packageName = packageName,
                    notificationKey = posted.key.orEmpty(),
                    postTimeMillis = posted.postTime.takeIf { it > 0L } ?: System.currentTimeMillis(),
                    title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString(),
                    text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString(),
                    bigText = extras.getCharSequence(Notification.EXTRA_BIG_TEXT)?.toString(),
                    subText = extras.getCharSequence(Notification.EXTRA_SUB_TEXT)?.toString(),
                )

                when (val result = parserRegistry.parseIfAllowed(snapshot, enabledSources, enabledCustomMap.keys)) {
                    is ParseResult.Matched -> {
                        val customApp = enabledCustomMap[packageName]
                        app.expenseRepository.ingestDetectedTransaction(
                            candidate = result.candidate,
                            notificationKey = snapshot.notificationKey,
                        )
                        if (customApp != null) {
                            app.database.customAppDao().recordDetection(packageName, System.currentTimeMillis())
                        }
                        TransactionSyncWorker.enqueue(applicationContext)
                    }
                    is ParseResult.Ambiguous,
                    is ParseResult.Ignored,
                    -> Unit
                }
            } catch (_: Exception) {
                // Malformed notification payloads must never crash the listener.
            }
        }
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }
}
