# Finaxce for Android

Finaxce is an Android app for tracking transactions, cash flow, monthly category budgets, and account balances. It requires Android 8.0 or newer and stores the ledger on the device.

## Install

Download [Finaxce.apk](https://github.com/okthisisitright/finaxceapp/raw/refs/heads/codex/android-app/Finaxce.apk) and open it on Android. Install the update over the previous signed APK to keep your transactions, budgets, and theme.

Tap the eye beside Income and Expenses to reveal the Overview balance and monthly totals. Amounts use Pakistani rupees (PKR). The update keeps the numeric value of every saved amount. Change the reporting period in **Budgets** to update both screens. Drag the tab pill across the dock to switch screens, or tap the center **+** to add an expense or income. Tap the palette button to select **Canopy**, **Daybreak**, **Afterhours**, **Cobalt**, **???**, or **Grid Legends**. Use **Demo data** to remove sample entries and preserve the records and budget limits you added.

## Home-screen widgets

Long-press a blank spot on your Android home screen and choose **Widgets**. Add **Quick add** for separate Expense and Income buttons, or add **Budget pulse** to see this month's budget usage and open Budgets. Budget pulse shows a percentage on the home screen. Both widgets follow the current app theme. **???** and **Grid Legends** show their portraits and racing photography on the home screen. **Canopy**, **Daybreak**, **Afterhours**, and **Cobalt** share the artwork renderer used by their balance cards.

The two illustrated themes bundle finished compositions and decode them off the UI thread. **???** uses the supplied portrait collection across a taller balance card, full-width illustrated tab headers, and artwork farther down the ledger screens. [Artwork credits and photo licenses](app/src/main/assets/theme-art/credits.md)

## Experimental JazzCash receipts

Open **Accounts → JazzCash receipts → Choose folder** and pick the folder where you save receipt images. Watching starts with new images. Use **Import one image** for an older receipt or a one-off scan. Android 11 and newer allow picking a subfolder such as `Download/JazzCash` or `Pictures/JazzCash`. Android controls the timing of background scans. **Scan now** checks the selected folder immediately.

In **Receipt options**, add your JazzCash mobile number or its last four digits if the receipt shows sender and recipient accounts. Choose the ledger account for imports. It defaults to **Cash wallet**. With **Auto-add clear receipts** on, a successful receipt with a clear reference, amount, date, and direction becomes a ledger entry. Tap the notification to describe and categorize it. Uncertain receipts wait under **Needs attention** for confirmation. Transaction references prevent the same receipt from being added twice.

Finaxce recognizes the Jazz package purchase layout as an expense when it can verify the receipt fields. On JazzCash transfer receipts with **Transferred to** and **From** sections, your wallet number determines whether the entry is income or an expense. Use **Import one image** to retry a receipt already scanned by an older version.

Receipt text recognition runs on the device using the bundled [ML Kit text recognition model](https://developers.google.com/ml-kit/vision/text-recognition/v2/android). Finaxce stores structured import details and deduplication identifiers. The original images stay in the selected folder. Notifications omit financial amounts and wallet numbers.

## Build from source

Open the `android` directory in Android Studio with JDK 17, Android SDK Platform 35, and Build Tools 35.0.1. The Gradle wrapper pins and verifies Gradle 8.10.2. Run `./gradlew :app:assembleDebug` to build a development APK at `app/build/outputs/apk/debug/app-debug.apk`.

`FinaxceDock` owns tab gestures and uses AndroidX DynamicAnimation. Activity uses RecyclerView to display long transaction histories. The native dialogs in `Panels` provide custom surfaces, and `ThemeScenes` owns the background art and theme transitions. The app respects Android’s animator setting. The fonts and their licenses are bundled in `app/src/main/assets/fonts/`.

Motion references include Emil Kowalski’s [Apple Design](https://github.com/emilkowalski/skills/blob/main/skills/apple-design/SKILL.md) and [Choreograph](https://github.com/emilkowalski/skills/blob/main/skills/choreograph/SKILL.md) skills, as well as the [Android spring animation guide](https://developer.android.com/develop/ui/views/animations/spring-animation).
