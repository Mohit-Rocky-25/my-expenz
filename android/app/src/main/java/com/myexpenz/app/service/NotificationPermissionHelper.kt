package com.myexpenz.app.service

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.myexpenz.app.domain.model.PermissionState

object NotificationPermissionHelper {

    fun isNotificationAccessGranted(context: Context): Boolean {
        val enabledPackages = NotificationManagerCompat.getEnabledListenerPackages(context)
        return context.packageName in enabledPackages
    }

    fun isExactServiceEnabled(context: Context): Boolean {
        val expected = ComponentName(context, PaymentNotificationListenerService::class.java)
            .flattenToString()
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners"
        ) ?: return false
        return flat.split(':').any { it.equals(expected, ignoreCase = true) }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(intent)
    }

    /**
     * Resolves the truthful permission state from the actual OS setting +
     * stored onboarding/pause preferences.
     */
    fun resolvePermissionState(
        isSystemGranted: Boolean,
        isPausedByUser: Boolean,
        previousState: PermissionState,
    ): PermissionState {
        return when {
            isSystemGranted && isPausedByUser -> PermissionState.PAUSED_BY_USER
            isSystemGranted -> PermissionState.GRANTED
            previousState == PermissionState.GRANTED ||
                previousState == PermissionState.PAUSED_BY_USER ||
                previousState == PermissionState.REVOKED -> PermissionState.REVOKED
            previousState == PermissionState.SETTINGS_OPENED -> PermissionState.DENIED_OR_NOT_ENABLED
            else -> previousState
        }
    }
}
