# My Expenz

A fast, private, local-first personal expense and budget tracker. Everything runs directly in the browser and persists in `localStorage` with zero backend required.

## Features

- **Income & Expense Tracking**: Add transactions with description, amount, date, and category.
- **Live Summary Cards**: Net balance, total income, total expenses, and current-month totals.
- **Monthly Budget Guardrails**: Set a monthly spend limit and track progress in real time.
- **Expense Breakdown**: Category-wise horizontal bar chart for the active month.
- **Search & Filters**: Filter by keyword, type, category, or month.
- **Multi-Currency Display**: Switch between `INR`, `USD`, `EUR`, and `GBP`.
- **CSV Export**: Download the currently filtered transactions as a `.csv` file.
- **Light & Dark Theme**: Follows system preference by default with a manual toggle.
- **Accessible & Responsive**: Keyboard-friendly dialogs, after-interaction validation, and a container-query table that stacks into cards on narrow screens.

## Quick Start

Open [index.html](index.html) directly in your browser, or run a lightweight local server:

```bash
npm start
```

Then visit `http://localhost:3000`.

## Project Structure

```text
my-expenz/
├── index.html, styles.css, app.js   # Existing local-first web expense tracker (preserved)
├── android/                         # Native Kotlin + Jetpack Compose + Material 3 Android app
│   └── app/src/main/java/com/myexpenz/app/
│       ├── domain/                  # Canonical models, allowlisted parsers, dedup, analytics, CSV
│       ├── data/                    # Room + SQLCipher + Android Keystore + outbox + backend contract
│       ├── service/                 # Real NotificationListenerService + permission helper
│       ├── sync/                    # WorkManager durable background sync worker
│       └── ui/                      # Dark (obsidian + lime) & Light (white + cobalt) Compose UI
└── docs/
    ├── API_CONTRACT.md              # Multi-platform backend sync contract (pending backend)
    └── REAL_DEVICE_TEST_PROTOCOL.md # Physical Android device validation checklist
```

## Android App Quick Start

Open `android/` in **Android Studio** (Android SDK 35, JDK 17+) to sync Gradle and run:

```bash
./gradlew testDebugUnitTest
./gradlew assembleDebug
```

See [docs/REAL_DEVICE_TEST_PROTOCOL.md](docs/REAL_DEVICE_TEST_PROTOCOL.md) for physical device testing steps and [docs/API_CONTRACT.md](docs/API_CONTRACT.md) for backend integration requirements.

## Roadmap

- Edit existing transactions inline
- Recurring bills and subscriptions
- JSON backup and restore import
- Month-over-month spending trends
