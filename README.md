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

## GitHub Actions CI & Rolling Release (APK & IPA)

The workflow [`.github/workflows/build-client.yml`](.github/workflows/build-client.yml) runs on pushes to `main` (ignoring `README*.md` and `docs/**`), tags matching `v*`, pull requests to `main`, and manual `workflow_dispatch` triggers.

### Rolling `latest` Release (Auto-Overwrite)

Every `main` push (or manual dispatch) builds both Android APK and iOS IPA, force-updates the `latest` tag, uploads the new files directly (no zip wrapper) to the rolling [`latest` GitHub Release](../../releases/tag/latest), removes superseded `.apk`/`.ipa` assets, and updates release notes with direct download links and SHA-256 checksums.

- **Android APKs** (`ubuntu-latest`, also saved as 30-day backup artifact `youchat-android-apk`):
  - `YouChat-<prefix>-android-debug.apk` (installable directly on Android devices)
  - `YouChat-<prefix>-android-release-unsigned.apk` (or signed `*-android-release.apk` when signing secrets are configured)
- **iOS IPA** (`macos-15` default, selectable via `workflow_dispatch`, also saved as 30-day backup artifact `youchat-ios-ipa`):
  - `YouChat-<prefix>-ios-unsigned.ipa` (default zero-secret build; install with Sideloadly, AltStore, or SideStore)
  - `YouChat-<prefix>-ios-signed.ipa` (when Apple signing secrets are configured)

Pushing a `v*` tag creates/updates a versioned GitHub Release prefixed with the tag name (and marks it as Latest so the rolling `latest` Release won't supersede formal releases).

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

## Roadmap & Progress

See [`docs/ROADMAP.md`](docs/ROADMAP.md) for the full prioritized IM roadmap (P0–P4) and current completion status:

- **P0 (Security & Foundation)**: Done
- **P1 (Core IM MVP)**: Core complete (remaining: CI icon optimization, pushing `youchat-server`, device E2E test)
- **P2 (Rich IM Experience)**: Planned (group chat, media messages, recall/reply/forward, push notifications, SQLite)
- **P3 (Production Scale & Sync)**: Planned (Redis Pub/Sub multi-instance, multi-device sync, email verify, observability, release hardening)
- **P4 (Advanced)**: Planned (WebRTC calls, E2EE, desktop/web clients, reactions/AI bots)


