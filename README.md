# youchat-client (KMP / Compose Multiplatform)

Cross-platform Android + iOS client for YouChat built with **Kotlin Multiplatform**, **Compose Multiplatform**, **Ktor** (REST + WebSocket), and **kotlinx.serialization**.

## Project Structure

- `composeApp/src/commonMain` — shared data models, **SQLDelight** local SQLite database (`YouChat.sq` + FTS4 CJK/English search + offline outbox queue), Ktor REST/WebSocket client, reactive app state, media & notification abstractions (`platform/MediaPlatform.kt`, `platform/Notifications.kt`), and Compose Multiplatform UI (groups, rich media bubbles, interactive avatar cropper, blacklist, forwarded history detail, notification settings).
- `composeApp/src/androidMain` — Android entry point (`MainActivity`), OkHttp engine, SQLDelight Android driver, SharedPreferences store, MediaRecorder/MediaPlayer/FileProvider media bridge, and Google FCM push integration (`platform/Notifications.android.kt`, `push/YouChatFirebaseMessagingService.kt`, notification channels & icon).
- `composeApp/src/iosMain` — iOS entry point (`MainViewController`), Darwin engine, SQLDelight Native driver (`-lsqlite3`), NSUserDefaults store, Skia image crop/thumbnail bridge, and Swift-bridged media & APNs managers (`platform/MediaPlatform.ios.kt`, `platform/Notifications.ios.kt`).
- `iosApp/` — SwiftUI Xcode host app embedding the shared `ComposeApp` framework, with `AppDelegate` implementing `UNUserNotificationCenterDelegate`, direct APNs registration, `PHPicker`/`UIDocumentPicker`/`AVAudioRecorder`/`AVAudioPlayer`/`AVPlayer` (`iOSApp.swift`), `UIBackgroundModes: remote-notification` & media usage descriptions (`Info.plist`), and `aps-environment` (`iosApp.entitlements`).

## Default Server

Points to the deployed Cloud Run backend by default (`https://youchat-im.cloud.run`; `https://youchat-server-821306830020.us-west2.run.app` also remains active). You can override it on the Login screen or inside Settings.

## Push Notifications (Android FCM & iOS APNs)

- **Client capabilities**:
  - Real-time in-app notifications when WebSocket events arrive in the background or outside the active chat, plus offline push delivery via **Google FCM** (Android) and **direct Apple APNs** (iOS).
  - Tap-to-open navigation for cold start, background resume, and switching between chats (`ChatDetail` / `FriendRequests`).
  - Automatic permission prompt on login, device token registration/re-binding on login/refresh, unregister & badge reset on logout, and foreground read-receipt clearing.
  - **Notification & Push Settings** screen (accessible from `Mine` and `Settings`): system permission state & shortcut, channel/token/server readiness status, cloud-synced switches (master enable, message preview, sound, friend request alerts), muted conversations list, and **Send Test Push**.
  - Per-conversation mute toggle in `ChatDetailScreen` top bar with muted bell indicator and dimmed unread badge in `ChatListTab`.
- **Android FCM setup**:
  - `composeApp/google-services.json` is gitignored (never committed). The Google Services Gradle plugin is applied conditionally, so local builds without `google-services.json` still compile cleanly and gracefully degrade offline push.
  - Firebase Android app `com.zzh.youchat` (`1:821306830020:android:56b4356130299eb43a6d91`) is registered on GCP project `calm-spanner-d61wv`, and CI injects `google-services.json` automatically via the `GOOGLE_SERVICES_JSON_BASE64` GitHub Secret.
- **iOS direct APNs setup**:
  - Unsigned CI builds pass `CODE_SIGN_ENTITLEMENTS=""` so unsigned IPAs compile without Apple credentials (in-app real-time notifications still work when sideloaded, while iOS requires signing for an APNs device token).
  - For real APNs delivery on iOS devices, configure both (1) Apple signing secrets with Push Notifications capability enabled in GitHub Actions and (2) the server-side `APNS_*` `.p8` key environment variables on Cloud Run (see `youchat-server/README.md`).

## Build & Run

### Android

```bash
./gradlew :composeApp:testDebugUnitTest
./gradlew :composeApp:assembleDebug
```

Open the repository root in Android Studio to run on an emulator or device. Place `google-services.json` under `composeApp/` locally if testing FCM.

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

### Optional Signing & Firebase Secrets

Firebase FCM (Android, optional; already configured for CI):
- `GOOGLE_SERVICES_JSON_BASE64` (Base64-encoded `composeApp/google-services.json`, cleaned up in `always()`)

Android release signing (all 4 required to enable):
- `ANDROID_KEYSTORE_BASE64`
- `ANDROID_KEYSTORE_PASSWORD`
- `ANDROID_KEY_ALIAS`
- `ANDROID_KEY_PASSWORD`

iOS signed IPA (all 4 required to enable; provisioning profile should include Push Notifications capability for APNs):
- `IOS_CERTIFICATE_BASE64` (`.p12` distribution/development certificate)
- `IOS_CERTIFICATE_PASSWORD`
- `IOS_PROVISIONING_PROFILE_BASE64` (`.mobileprovision` matching `com.zzh.youchat`)
- `IOS_TEAM_ID`
- `IOS_EXPORT_METHOD` (optional, defaults to `ad-hoc`, e.g. `app-store-connect` / `development`)

## Roadmap & Progress

See [`docs/ROADMAP.md`](docs/ROADMAP.md) for the full prioritized IM roadmap (P0–P4) and current completion status:

- **P0 (Security & Foundation)**: Done
- **P1 (Core IM MVP)**: Core complete (remaining: manual physical-device E2E regression; automated tests & live Cloud Run smoke checks passed)
- **P2 (Rich IM Experience)**: Done — group chat full lifecycle & `@mentions`, rich media messages (image/voice/file/video) + presigned upload + avatar cropper, recall/reply/forward/local delete/typing/read receipts, pin/clear/delete/blacklist/friend remarks & groups, offline push (FCM + APNs), and SQLDelight SQLite storage with FTS4 CJK/English search & offline outbox queue
- **P3 (Production Scale & Sync)**: Planned (Redis Pub/Sub multi-instance, multi-device sync, email verify, observability, release hardening)
- **P4 (Advanced)**: Planned (WebRTC calls, E2EE, desktop/web clients, reactions/AI bots)
