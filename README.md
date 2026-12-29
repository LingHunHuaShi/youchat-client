# youchat-client (KMP / Compose Multiplatform)

Cross-platform Android + iOS client for YouChat built with **Kotlin Multiplatform**, **Compose Multiplatform**, **Ktor** (REST + WebSocket), and **kotlinx.serialization**.

## Project Structure

- `composeApp/src/commonMain` — shared data models, local cache, Ktor REST/WebSocket client, reactive app state, and Compose Multiplatform UI.
- `composeApp/src/androidMain` — Android entry point (`MainActivity`), OkHttp engine, SharedPreferences store, Bitmap decoder.
- `composeApp/src/iosMain` — iOS entry point (`MainViewController`), Darwin engine, NSUserDefaults store, Skia image decoder.
- `iosApp/` — SwiftUI Xcode host app embedding the shared `ComposeApp` framework.

## Default Server

Points to the deployed Cloud Run backend by default (`https://youchat-im.cloud.run`; `https://youchat-server-821306830020.us-west2.run.app` also remains active). You can override it on the Login screen or inside Settings.

## Build & Run

### Android

```bash
./gradlew :composeApp:testDebugUnitTest
./gradlew :composeApp:assembleDebug
```

Open the repository root in Android Studio to run on an emulator or device.

### iOS (requires macOS + Xcode)

Open `iosApp/iosApp.xcodeproj` in Xcode and run on an iOS Simulator or device. Xcode runs `:composeApp:embedAndSignAppleFrameworkForXcode` automatically during the build.

## GitHub Actions CI (APK & IPA)

The workflow [`.github/workflows/build-client.yml`](.github/workflows/build-client.yml) runs on pushes to `main`, tags matching `v*`, pull requests to `main`, and manual `workflow_dispatch` triggers.

### Artifacts

- `youchat-android-apk` (`ubuntu-latest`):
  - `YouChat-android-debug.apk` (installable directly on Android devices)
  - `YouChat-android-release-unsigned.apk` (or signed `YouChat-android-release.apk` when signing secrets are configured)
- `youchat-ios-ipa` (`macos-15`):
  - `YouChat-ios-unsigned.ipa` (default zero-secret build; sideload/re-sign with AltStore, Sideloadly, or Xcode)
  - `YouChat-ios-signed.ipa` (when Apple signing secrets are configured)

Pushing a `v*` tag automatically creates a GitHub Release attaching both APK and IPA artifacts.

### Optional Signing Secrets

Android release signing (all 4 required to enable):
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

iOS signed IPA (all 4 required to enable):
- `IOS_CERTIFICATE_BASE64` (`.p12` distribution/development certificate)
- `IOS_CERTIFICATE_PASSWORD`
- `IOS_PROVISIONING_PROFILE_BASE64` (`.mobileprovision` matching `com.zzh.youchat`)
- `IOS_TEAM_ID`
- `IOS_EXPORT_METHOD` (optional, defaults to `ad-hoc`, e.g. `app-store-connect` / `development`)

