# My Expenz Backend API Contract (Pending External Backend)

The existing `my-expenz` repository currently contains only a local-first web application and the new native Android client under `android/`. No backend service exists yet.

Until a real authenticated backend is deployed, the Android app uses `UnconfiguredBackendClient` and persists all records securely in an encrypted local SQLCipher/Room database without fabricating server acknowledgements.

## Required Endpoints

All endpoints must require HTTPS/TLS and user-scoped authentication (`Authorization: Bearer <token>`).

### 1. Upsert Transaction (Idempotent)
`PUT /v1/transactions/{idempotencyKey}`

```json
{
  "id": "uuid",
  "idempotencyKey": "txn_<sha256>",
  "amountMinor": 124050,
  "currency": "INR",
  "merchant": "Blue Tokai Coffee",
  "direction": "DEBIT",
  "status": "NOTIFICATION_SUCCESS",
  "category": "FOOD_AND_DINING",
  "sourcePackage": "com.google.android.apps.nbu.paisa.user",
  "transactionRef": "412345678901",
  "occurredAtMillis": 1766140200000,
  "provenance": "NOTIFICATION_DERIVED"
}
```

- **Important:** Do **not** accept or store raw notification text by default.
- Return `200 OK` or `201 Created` with `{ "serverAckId": "..." }`.

### 2. Delete Transaction (Idempotent)
`DELETE /v1/transactions/{transactionId}`
Header: `Idempotency-Key: txn_<sha256>`

### 3. Sync History / Reconciliation
`GET /v1/transactions?since=<epochMillis>`

### 4. Budgets & Preferences
- `GET /v1/budgets?month=YYYY-MM`
- `PUT /v1/budgets/{month}/{category}`
- `DELETE /v1/account/data` (full GDPR/DPDP-compliant wipe)
