# Real-Device Validation Protocol — My Expenz Android

> **Status:** Pending physical Android device validation (no Android SDK, emulator, or physical device available in the build environment).

## Build Prerequisites
1. Install **Android Studio** (with Android SDK 35 + Build Tools + JDK 17).
2. Open `android/` in Android Studio (it will generate `gradlew` / download Gradle 8.11.1 automatically, or run `gradle wrapper` with Gradle 8.11+).
3. Run unit tests: `./gradlew testDebugUnitTest`
4. Build debug APK: `./gradlew assembleDebug`
5. Install on a physical Android 8.0+ (API 26+) device.

## Validation Matrix

| Area | Test Step | Expected Result |
|---|---|---|
| Onboarding | Fresh launch → inspect `"Let your money organize itself."` in Light & Dark | Exact disclosure copy visible; illustration tagged as illustration |
| Permission Redirect | Tap **Enable Automatic Tracking** | Opens official Android `ACTION_NOTIFICATION_LISTENER_SETTINGS` screen |
| Permission Decline | Press Back without enabling | App returns usable; status shows `Not Enabled` / `DENIED_OR_NOT_ENABLED` |
| Permission Grant | Enable **My Expenz Payment Detection** in OS Settings → return | App refreshes in `onResume` and displays `Notification Access: Granted` |
| Revocation | Disable listener in OS Settings → return | Status updates to `REVOKED`; no crash |
| Allowlist Filtering | Post a WhatsApp chat, SMS, or Instagram notification | Completely ignored; zero DB rows; zero logs |
| Google Pay | Real UPI payment (`com.google.android.apps.nbu.paisa.user`) | Captured once, categorized, shown on Home & Transactions |
| PhonePe | Real UPI payment (`com.phonepe.app`) | Captured once with `NOTIFICATION_SUCCESS` status |
| Paytm | Real UPI payment (`net.one97.paytm`) | Captured once; duplicates suppressed |
| CRED | Real card bill payment (`com.dreamplug.androidapp`) | Captured once |
| WhatsApp Pay | Default disabled; opt in and test chat vs payment | Chat ignored; payment captured |
| Pause / Resume | Tap **Pause Automatic Tracking** → make payment | Ignored immediately; existing transactions retained |
| Export & Wipe | Tap **Export Local Data** → verify CSV; tap **Delete Local Database** | Share sheet opens with escaped CSV; DB wiped cleanly |
