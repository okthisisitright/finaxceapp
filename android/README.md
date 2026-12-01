# Finaxce for Android

Finaxce is an Android app for tracking transactions, cash flow, monthly category budgets, and account balances. It requires Android 8.0 or newer and stores the ledger on the device.

## Install

Download the signed [Finaxce.apk](https://github.com/okthisisitright/finaxceapp/raw/refs/heads/codex/android-app/Finaxce.apk) and open it on Android. A fresh install starts with PKR selected, zero account balances, and no transactions. Installing over an earlier Finaxce release carries over the ledger you entered. Use **Settings → Export backup** in Finaxce Test and **Restore backup** in an empty production ledger to move records from the separate test app. Choose your receipt folder again after moving to production.

Open **Settings** at the bottom of Overview. Pick **Canopy**, **Daybreak**, **Afterhours**, or **Cobalt**. Switching themes returns you to the balance card at the top of Overview. You can choose a base currency before saving amounts. The eye beside Income and Expenses controls balance visibility.

## Budgets and accounts

PKR ledgers start with the six original monthly budget limits. Use **Edit** to adjust or remove a limit for the selected month. Use **New budget** at the bottom of Budgets to add a limit for an existing or new category. The highest percentages used appear first. Budget totals and Budget Pulse measure spending in categories with an active limit.

Use **Add account** at the bottom of Accounts for a bank or cash account, receivable, or payable. Receivables count as income when recorded and payables count as expenses when recorded. **Collect payment** and **Pay balance** settle those amounts through a cash account. Settlements and account transfers do not change income, expenses, or category spending.

## Home-screen widgets

Long-press a blank spot on your Android home screen and choose **Widgets**. **Quick add** opens an expense or income entry. **Budget Pulse** shows this month's budget usage and opens Budgets. Both widgets follow the selected theme and reuse its Overview artwork.

## Experimental JazzCash receipts

Open **Settings → JazzCash receipts → Choose folder** and pick the folder where you save receipt images. Watching starts with new files by default. Enable **Record previous receipts** to scan existing images too. Use **Import one image** for a one-off scan. JazzCash imports require a PKR ledger. Android 11 and newer allow picking a subfolder such as `Download/JazzCash` or `Pictures/JazzCash`. Android controls the timing of background scans. **Scan now** checks the selected folder immediately.

In **Receipt options**, add your JazzCash mobile number or its last four digits if the receipt shows sender and recipient accounts. Choose the ledger account for imports. It defaults to **Cash wallet**. With **Auto-add clear receipts** on, a successful receipt with a clear reference, amount, date, and direction becomes a ledger entry. Tap the notification to describe and categorize it. Uncertain receipts wait under **Needs attention** for confirmation. Transaction references prevent the same receipt from being added twice.

Finaxce recognizes the Jazz package purchase layout as an expense when it can verify the receipt fields. On JazzCash transfer receipts with **Transferred to** and **From** sections, your wallet number determines whether the entry is income or an expense. Use **Import one image** to retry a receipt already scanned by an older version.

Receipt text recognition runs on the device using the bundled [ML Kit text recognition model](https://developers.google.com/ml-kit/vision/text-recognition/v2/android). Finaxce stores structured import details and deduplication identifiers. The original images stay in the selected folder. Notifications omit financial amounts and wallet numbers.

## Build from source

Open the `android` directory in Android Studio with JDK 17, Android SDK Platform 35, and Build Tools 35.0.1. The Gradle wrapper pins and verifies Gradle 8.10.2. Run `./gradlew :app:assembleRelease` to build the unsigned production variant at `app/build/outputs/apk/release/app-release-unsigned.apk`.

`FinaxceDock` owns tab gestures and uses AndroidX DynamicAnimation. Activity uses RecyclerView to display long transaction histories. The native dialogs in `Panels` provide custom surfaces, and `ThemeScenes` owns the background art and theme transitions. The app respects Android’s animator setting. The fonts and their licenses are bundled in `app/src/main/assets/fonts/`.

Motion references include Emil Kowalski’s [Apple Design](https://github.com/emilkowalski/skills/blob/main/skills/apple-design/SKILL.md) and [Choreograph](https://github.com/emilkowalski/skills/blob/main/skills/choreograph/SKILL.md) skills, as well as the [Android spring animation guide](https://developer.android.com/develop/ui/views/animations/spring-animation).
