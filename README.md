# RentBillBook

Native Android rental property management application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Room (offline-first local database)**, **Cloud Firestore**, **Firebase Authentication (Google Sign-In via Jetpack Credential Manager)**, **Android Keystore PIN security**, and **WorkManager background sync**.

## Architecture
- **Clean Architecture + MVVM** (`core/`, `domain/`, `data/`, `feature/`, `di/`).
- **19 Room Entities** with offline `SyncQueue` (`PENDING_SYNC`, `SYNCED`, `SYNC_FAILED`, `NEEDS_ATTENTION`) and FIFO WorkManager sync.
- **Exact Integer Paise Financial Engine (`BillingEngine.kt`)**:
  - Zero floating-point currency math (`Long` paise formatted in INR `₹`).
  - Carry-forward previous outstanding without double counting.
  - Oldest-first payment allocation with strict overpayment rejection and duplicate prevention.
  - Future-only effective-dated electricity rates (unit overrides property; historical records immutable).
  - Deterministic month-end anniversary dates (`31 Jan -> 28 Feb -> 31 Mar`).
  - Honest offline/provisional payment receipts until Cloud Firestore confirmation.
  - Security deposits tracked completely separate from monthly rent & electricity reports.
- **42 Screens** across Authentication/PIN, Dashboard, Properties, Units, Tenants, Tenancy/Move-out, Electricity Readings & Rates, Individual/Bulk Billing & PDF Preview, Payments/Receipts/Proofs/Deposits, Reports (Monthly, Yearly, Tenant-wise, Unit-wise), Notifications, Settings, Devices, Backup/Restore/Export (PDF, Excel `.xlsx`, JSON), and Localization (English, Hindi, Marathi).

## Firebase Configuration & Optional Deployment Steps
- **Provisioned automatically:** Firebase Auth (Google Sign-In) and Cloud Firestore database (`ai-studio-android-rentbill-58cfe820-0f55-4544-941b-11354e825508`) with deployed zero-trust landlord-isolated `firestore.rules`.
- **Firebase Storage (Optional for cloud file sync):** Enable Firebase Storage in Firebase Console for project `gen-lang-client-0475445709` and deploy `/storage.rules` (`firebase deploy --only storage`).
- **Cloud Functions (Optional server-side callable endpoints):** Deploy `/functions` with `cd functions && npm install && npm run deploy` on the Firebase Blaze plan.
- **Firebase Cloud Messaging:** Local Android notifications work out of the box; enable FCM in Firebase Console if server-triggered remote pushes are desired.

## Building & Testing
- Build debug APK: `gradle :app:assembleDebug`
- Run unit & Robolectric tests: `gradle :app:testDebugUnitTest`
- Build release Play Store App Bundle (AAB): `gradle :app:bundleRelease` (with `KEYSTORE_PATH`, `STORE_PASSWORD`, `KEY_PASSWORD` configured in CI/Secrets).
