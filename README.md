# Money Tracker

Android app that reads the CIMB Clicks **Transaction History (.xls)** and shows spending per month and per category.

## Install / update
Open **Releases → Latest build** on your phone and download `MoneyTracker.apk`. Every push to `main` rebuilds it.
New builds install over the old one and keep your data (all builds are signed with the same key in `app/debug.keystore`).

## How it works
- **Import**: `+` button, or open/share an `.xls` with the app. A transaction already in the app (same date, details, amount and balance) is skipped, so overlapping exports are safe.
- **Add by hand**: the *Money out* button adds a payment that isn't in the bank file (amount, name, date, category; date starts as today). Tap it in the list to edit or delete it. It doesn't change *Money left*, which is the bank's balance.
- **Sorting**: built-in rules handle known merchants (Setel, Shopee, Cyberport parking, …). Anything unknown goes into a one-tap queue; your choice is remembered for that payee and applied to its other transactions. *⋮ → Remembered categories* lets you change a payee's category (every transaction from it, old ones included, follows), forget it, or tap the coloured dot to change that category's colour.
- **Categories**: tap **New category** in any category picker to make your own with a name and colour. *⋮ → Categories & colours* lets you recolour any category and rename or delete your own (deleting sends its transactions back to the sorting queue).
- **Monthly view**: a Money out / Money in switch for the per-month bars and the category donut; money out / money in / money left (bank balance after the month's last transaction); transaction list (always shows both).
- **Refunds**: a money-in marked *Refund* is linked to the purchase it gave back (same amount, or same payee, found automatically; otherwise you pick it). The pair cancels out: a full refund removes both from the charts, a partial one lowers the purchase. Tap the refund to change or remove the link. Tap any transaction to change its category.

Data is stored only on the phone (`money.json` in the app's private storage).

## Code
- `core/XlsReader.java`: dependency-free reader for Excel 97-2003 (BIFF8) files.
- `core/CimbStatement.java`: finds the Date / Transaction Details / Money In / Money Out / Balance columns, extracts payee names.
- `core/Categorizer.java`: built-in keyword rules.
- `Data.kt`: storage, de-duplication, learning. `Screens.kt`: UI (Jetpack Compose).
