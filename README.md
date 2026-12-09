# حوّل (Hawwil) — أرصدة العملاء (`CustomerBalances`)

An offline-first Arabic (RTL) Android application built with Kotlin, Jetpack Compose, Material 3, and Room for managing customer credit/debit balances, importing tabular financial reports, and sending customer notifications via WhatsApp or Direct Dual-SIM SMS.

## App Details

- **App Name:** حوّل — أرصدة العملاء (`CustomerBalances`)
- **Application ID:** `com.rasid.balances`
- **Version:** `1.0.0` (`versionCode = 1`)
- **Minimum SDK:** `26` (Android 8.0)
- **Target SDK:** `35` (Android 15)
- **Compile SDK:** `37`
- **Tech Stack:** Kotlin `2.4.21`, Android Gradle Plugin `9.1.1`, KSP `2.3.5`, Jetpack Compose, Material 3 (`1.4.0`), Room `2.7.0`, Coroutines `1.10.2`, Java `17` target compatibility.

## What the App Does

- **Customer Balance Ledger & Search:** Tracks two-sided customer balances (**عليه** / debit and **له** / credit) with clear net balances, currency selection per customer, tokenized gapped Arabic search (with Hamza normalization), long-press multi-select batch archive/delete, balance transaction history, and offset settlements (مقاصة).
- **Multi-Format File Import & Diffing:** Imports `.csv`, Excel (`.xlsx` OpenXML and `.xls` BIFF8/SpreadsheetML/HTML tables), and readable `.pdf` customer balance reports with precision localization, raw table previews, manual column mapping, diff tracking, SHA-256 duplicate detection, and rollback of the latest import batch.
- **Home Dashboard, Analytics & Image Export:** Displays live net portfolio balance (`صافي الرصيد`), Bezier trends / top balance charts, in-place quick actions, a full **Notifications & Alerts** center, and 1-tap PNG statistics image export (`الإحصائيات`).
- **WhatsApp Automation & Direct Dual-SIM SMS:** Supports WhatsApp Messenger, WhatsApp Business, and direct background SMS (`SMS_DIRECT` mode with Dual-SIM selection, live delivery tracking, detailed reports, and WhatsApp fallback), sending strictly to recipients matching the active filter.
- **Settings, Privacy & Encrypted Backup:** Configurable business name (`اسم النشاط`), default currency (`ريال يمني` / `ريال سعودي` / `دولار`), developer info, and `.rbackup` GZIP backups with SHA-256 tamper verification and optional AES-256-GCM encryption.

## Building the Project

```bash
./gradlew testDebugUnitTest assembleRelease
```

> **Note for desktop/CI builds:** `gradle.properties` includes `android.aapt2FromMavenOverride` pointing to an on-device ARM64 `aapt2` binary used in the Antigravity Android environment. Remove or comment out that line when building on macOS, Windows, or standard Linux x86_64/CI hosts.
>
> **Firebase & Signing:** This project does not use Firebase (no `google-services.json` is required), and no `.jks`/`.keystore` files or signing passwords are stored in the repository (`release` uses the local `debug` signing config by default).
