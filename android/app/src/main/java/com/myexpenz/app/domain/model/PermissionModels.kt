package com.myexpenz.app.domain.model

enum class PermissionState {
    NOT_REQUESTED,
    EXPLANATION_SHOWN,
    SETTINGS_OPENED,
    GRANTED,
    DENIED_OR_NOT_ENABLED,
    REVOKED,
    PAUSED_BY_USER,
}

enum class SourceAvailabilityState {
    AVAILABLE,
    ENABLED,
    PERMISSION_UNAVAILABLE,
    NOT_DETECTED_YET,
    UNSUPPORTED,
    TEMPORARILY_UNAVAILABLE,
}

data class PaymentSourceStatus(
    val source: PaymentSource,
    val enabledByUser: Boolean,
    val availability: SourceAvailabilityState,
    val detectedCount: Int,
    val lastDetectedAtMillis: Long?,
)

data class TrackingSnapshot(
    val permissionState: PermissionState,
    val isSystemAccessGranted: Boolean,
    val isPausedByUser: Boolean,
    val lastDetectedAtMillis: Long?,
    val totalAutoDetected: Int,
    val sources: List<PaymentSourceStatus>,
) {
    val isActivelyTracking: Boolean
        get() = isSystemAccessGranted && !isPausedByUser

    val activeSourceCount: Int
        get() = sources.count { it.enabledByUser }
}
