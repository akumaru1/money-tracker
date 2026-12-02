# Money Tracker

Android app that reads the CIMB Clicks **Transaction History (.xls)** and shows spending per month and per category.

## Install / update
Open **Releases → Latest build** on your phone and download `MoneyTracker.apk`. Every push to `main` rebuilds it.
New builds install over the old one and keep your data (all builds are signed with the same key in `app/debug.keystore`).

## How it works
- **Import**: `+` button, or open/share an `.xls` with the app. A transaction already in the app (same date, details, amount and balance) is skipped, so overlapping exports are safe.
- **Sorting**: built-in rules handle known merchants (Setel, Shopee, Cyberport parking, …). Anything unknown goes into a one-tap queue; your choice is remembered for that payee and applied to its other transactions.
- **Monthly view**: spending per month, spent / received / money left (bank balance after the month's last transaction), category donut, transaction list. Tap any transaction to change its category.

Data is stored only on the phone (`money.json` in the app's private storage).

## Code
- `core/XlsReader.java`: dependency-free reader for Excel 97-2003 (BIFF8) files.
- `core/CimbStatement.java`: finds the Date / Transaction Details / Money In / Money Out / Balance columns, extracts payee names.
- `core/Categorizer.java`: built-in keyword rules.
- `Data.kt`: storage, de-duplication, learning. `Screens.kt`: UI (Jetpack Compose).
