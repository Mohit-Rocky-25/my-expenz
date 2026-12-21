# My Expenz

A private personal INR expense tracker built to solve one everyday problem: spending casually without tracking anything and ending up with no idea where the money actually went.

## Problem Statement

I kept spending money on food, coffee, quick commerce, rides, subscriptions, and random UPI payments without logging any of it. Manual expense trackers and spreadsheets never worked for me because I am too lazy to type every single transaction by hand—so by the end of the month, the balance would be down and I still couldn't tell where it all disappeared.

I built **My Expenz** strictly for my own personal spending so I can stop guessing:
- Drop a bank/UPI statement or paste a batch of alerts instead of filling manual forms.
- Immediately see monthly spend, income, net cashflow, daily average, and the exact categories/merchants leaking the most money.
- Set daily, weekly, and monthly INR caps that warn me at 80% and 100% before I overspend.
- Ask plain-English questions about my own spending instead of digging through raw rows.

## What Is Inside This App

### Web Application
Single-screen mobile-first interface with dark and light themes and a pinned 4-tab footer:

- **Home**
  - Monthly INR spend total, month-over-month delta badge, cumulative spending curve, and top-category stacked bar.
  - 2×2 snapshot grid: **Entries**, **Income**, **Net Flow** (`Income − Spent`), and **Daily Avg**.
  - **Where Your Money Goes**: ranked top spending category bars with INR amounts and shares; tapping a category jumps directly into **Activity** filtered to that category.
  - Active limit alert banner when any cap hits 80% or goes over 100%.
  - Recent activity list plus a clear overview of the three data-entry paths and a clearly labeled sample-month preview.
- **Import**
  - File upload for `.csv`, `.tsv`, and `.txt` bank or UPI statements (up to 6,000 characters per batch, with explicit truncation notice if a file exceeds that size).
  - Multi-line paste input for UPI/SMS alerts with sample and OTP/XSS filter test presets.
  - **Groq AI Batch Extraction** (`/api/ai-extract-batch`) using active `openai/gpt-oss-20b` / `openai/gpt-oss-120b` models when signed in with Google and server AI credentials are configured, with automatic fallback to a strict on-device INR line parser for local vault use.
  - SHA-256 transaction fingerprinting to skip duplicates automatically.
- **Activity**
  - **Ask My Expenz AI Copilot** (`/api/ai-ask`): answers natural-language questions (top spend, limit checks, saving tips) from anonymized INR summary totals only—never raw bank text or account numbers. When signed out of Google/AI mode, it still generates an honest **Local Summary** directly from the encrypted vault data.
  - 20-day spending intensity heatmap, search box (merchant, category, ref), direction/review filter chips (`All`, `Debits`, `Credits`, `Review`), and active category filter chip with one-tap clear.
  - **Transaction Detail Sheet**: view metadata/reference/fingerprint, reassign the category inline (to fix misclassified entries), save immediately to the encrypted vault, or delete the entry.
- **Limits**
  - Daily, weekly, and monthly INR caps (overall or per category) with progress bars and remaining/over-limit amounts.
  - Optional browser notification alerts alongside in-app alerts at 80% and 100%.
- **Account, Security & Controls**
  - **AES-256-GCM encrypted local vault** stored in the browser (`Web Crypto API` + `localStorage`).
  - **Google Sign-In gate** for server-side Groq AI endpoints (with optional Local Vault unlock when keeping everything strictly on-device).
  - **Zero-XSS DOM rendering** (no `innerHTML` or inline scripts), strict Content Security Policy, HSTS, `nosniff`, and `X-Frame-Options: DENY` headers.
  - **Privacy & PII filtering**: OTP, PIN, CVV, card digits, phone numbers, account numbers, and emails are stripped before any AI call.
  - **Rate limiting** on all API endpoints.
  - **CSV export** (with spreadsheet formula-injection protection) and confirmed **Wipe Vault** reset.

### Native Android Companion (`android/`)
Browsers cannot read push notifications from other apps, so the project also includes a native Kotlin + Jetpack Compose + Material 3 Android module under `android/` containing:
- Real `NotificationListenerService` capture for allowlisted Indian payment apps (`Google Pay`, `PhonePe`, `Paytm`, `CRED`, and opt-in `WhatsApp Pay`).
- On-device Room + SQLCipher encrypted storage backed by Android Keystore, deduplication engine, analytics calculator, and CSV exporter.
- Background WorkManager sync queue against the documented multi-platform contract in `docs/API_CONTRACT.md` (no external backend is wired to it yet).
- Dark and light Compose UI screens covering onboarding, automatic tracking controls, dashboard, transactions, detail view, insights, budgets, and privacy center.

### Project Structure

```text
my-expenz/
├── index.html, styles.css, app.js, theme-init.js   # Web app UI, vault, parser, analytics & copilot
├── api/                                             # Serverless config & Groq AI proxy endpoints
├── lib/security.js                                  # Redaction, validation, auth & rate-limiting helpers
├── tests/security.test.mjs                          # Security, redaction & validation unit tests
├── android/                                         # Native Kotlin + Jetpack Compose Android module
└── docs/                                            # API contract & physical device test protocol
```

## Notice

This is a private, personal project created solely for my own expense tracking. No license or permission is granted to copy, clone, modify, redistribute, or reuse any part of this repository. All rights reserved.
