# Rial Device for Android

Rial Device pairs an Android phone with a Rial payment server. It reads bank deposit SMS from the senders you select, checks them on the phone, and sends deposit events for payment matching.

This repository contains the Android source for public review and independent builds. You can inspect, build, and run tests without a Rial account. Pairing and payment matching require access to a compatible Rial server.

## Build

Install JDK 25 and the Android SDK with platform 37 and Build Tools 37.0.0. Set `JAVA_HOME` to the JDK 25 installation and `ANDROID_HOME` to the SDK. Android Studio can also set the local SDK path. Gradle dependencies are downloaded on the first build.

Windows PowerShell

```powershell
.\gradlew.bat testDebugUnitTest assembleDebug
```

Linux or macOS

```sh
chmod +x gradlew
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. Android 7.0 or later is supported. Contributors with a local Robolectric cache can pass `-PrialRobolectricDir=/path/to/cache` to enable offline test dependency resolution.

## Pair and select senders

1. In the Rial merchant panel, open **Gateways and API**, select the gateway, and open **Set up card and phone** to add the device and get its pairing code.
2. In Rial Device, scan the QR code or enter the server URL and pairing code. Release builds require HTTPS. The server must support structured deposit protocol 2.
3. Review the SMS access disclosure before continuing to Android's permission prompt. You can decline and grant access later from the dashboard. Select the bank sender used for deposits to your card or add it manually. The app starts reporting deposits once you grant access, save at least one sender, and download the bank patterns.
4. Open the dashboard to check the connection, pending events, and recent matches. You can edit the selected senders from the dashboard.

The app uses SMS permission for live delivery and local inbox catch-up. Camera access is used for QR pairing. Android notification and foreground-service permissions support ongoing device status and deposit delivery.

## Data sent to Rial

The paired server receives the selected sender identifiers and device health metadata in the heartbeat. Each accepted deposit includes the sender, amount in rials, SMS timestamp, pattern ID, and an opaque reference for retry deduplication. The app checks credentials before evaluating deposit rules. Raw SMS bodies, OTPs, balances, card numbers, and account numbers stay on the phone. The retry queue holds structured deposit events.

Rial Device source is licensed under [Apache 2.0](LICENSE). See [third-party notices](NOTICE.md) for bundled assets.
