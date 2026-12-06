# CustomerBalances — أرصدة العملاء

An offline-first Arabic (RTL) Android application built with Kotlin, Jetpack Compose, Miuix, and Room for managing customer credit/debit balances, importing tabular financial reports, and automating customer balance notifications via WhatsApp.

## App Details

- **App Name:** أرصدة العملاء (`CustomerBalances`)
- **Application ID:** `com.rasid.balances`
- **Version:** `1.0.0` (`versionCode = 1`)
- **Minimum SDK:** `26` (Android 8.0)
- **Target SDK:** `35` (Android 15)
- **Compile SDK:** `37`
- **Tech Stack:** Kotlin `2.4.21`, Android Gradle Plugin `9.1.1`, KSP `2.3.5`, Jetpack Compose, Miuix `0.9.4`, Room `2.7.0`, Coroutines `1.10.2`, Java `17` target compatibility.

## What the App Does

- **Customer Balance Ledger:** Tracks two-sided customer balances (**عليه** / debit and **له** / credit) and computes clear net balances, alongside balance transaction history, offset settlements (مقاصة), temporal communication/activity records, customer archiving, and guarded deletion.
- **Multi-Format File Import & Diffing:** Imports `.csv`, Excel (`.xlsx` OpenXML and `.xls` BIFF8/SpreadsheetML/HTML tables), and readable `.pdf` customer balance reports. Supports raw table previews, manual column mapping, original row numbers, selective row exclusion, unreadable-row diagnostics, SHA-256 file duplicate detection, atomic Room transactions, and safe rollback of the latest import batch.
- **Contact Phone Matching & Phone History:** Matches customers missing phone numbers against Android contacts (`READ_CONTACTS`) with name normalization, duplicate-phone guards, and phone-change audit tracking.
- **WhatsApp Messaging Automation:** Supports both official WhatsApp (`com.whatsapp`) and WhatsApp Business (`com.whatsapp.w4b`) via an Accessibility Service and floating overlay controls, with customizable message templates (including debit/credit-specific templates and `[عليه]`, `[له]`, `[الصافي]` placeholders) and test-number sending.
- **Statistics & Backup/Restore:** Provides balance analytics/trend visualization and full database/settings backup & restore (`.rbackup` GZIP archive with SHA-256 verification and optional password encryption).

## Building the Project

```bash
./gradlew testDebugUnitTest assembleDebug
```

> **Note for desktop/CI builds:** `gradle.properties` includes `android.aapt2FromMavenOverride` pointing to an on-device ARM64 `aapt2` binary used in the Antigravity Android environment. Remove or comment out that line when building on macOS, Windows, or standard Linux x86_64/CI hosts.
>
> **Firebase & Signing:** This project does not use Firebase (no `google-services.json` is required), and no `.jks`/`.keystore` files or signing passwords are stored in the repository (`release` uses the local `debug` signing config by default).
