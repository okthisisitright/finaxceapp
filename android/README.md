# Finaxce for Android

Finaxce is a native Android app for tracking transactions, cash flow, monthly category budgets, and account balances. It requires Android 8.0 or newer and stores the ledger on the device.

## Install

Download [Finaxce.apk](https://github.com/okthisisitright/finaxceapp/raw/refs/heads/codex/android-app/Finaxce.apk) and open the downloaded file on Android. The initial workspace has sample data. Use **Demo data** to remove the samples while keeping transactions and budget limits you added.

Tap the palette button to choose **Canopy**, **Daybreak**, **Afterhours**, or **Cobalt**. The selection is saved on this device. The center **+** opens the transaction editor with expense and income shortcuts. An update installed over the previous signed APK keeps your existing ledger.

The app uses Android Views and platform animation APIs. Theme colors and typography live in `Appearance.java`, dashboard visuals in `DashboardCards.java` and `HeroArt.java`, and motion timing in `Motion.java`. Bundled typefaces are Manrope and Instrument Serif. Their licenses are in `app/src/main/assets/fonts/`.

Motion follows the interaction guidance in Emil Kowalski’s [Apple Design](https://github.com/emilkowalski/skills/blob/main/skills/apple-design/SKILL.md) and [Animate](https://github.com/emilkowalski/skills/blob/main/skills/animate/SKILL.md) skills. The app checks Android’s animator setting before running custom motion.

## Build from source

Open the `android` directory in Android Studio with Android SDK Platform 35, Gradle 8.10.2, and JDK 17. Run the `app` module or build a development APK with `gradle :app:assembleDebug`. The development APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
