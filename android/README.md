# Finaxce for Android

Finaxce is a native Android app for tracking transactions, cash flow, monthly category budgets, and account balances. It requires Android 8.0 or newer and stores the ledger on the device.

## Install

Download [Finaxce.apk](https://github.com/okthisisitright/finaxceapp/raw/refs/heads/codex/android-app/Finaxce.apk) and open the downloaded file on Android. The initial workspace has sample data. Use **Demo data** to remove the samples while keeping transactions and budget limits you added.

## Build from source

Open the `android` directory in Android Studio with Android SDK Platform 35, Gradle 8.10.2, and JDK 17. Run the `app` module or build a development APK with `gradle :app:assembleDebug`. The development APK is written to `app/build/outputs/apk/debug/app-debug.apk`.
