import SwiftUI
import UIKit
import UserNotifications
import AVFoundation
import AVKit
import CoreMedia
import PhotosUI
import UniformTypeIdentifiers
import ComposeApp

final class AppDelegate: NSObject,
    UIApplicationDelegate,
    UNUserNotificationCenterDelegate,
    IosNativeNotificationHost,
    IosNativeMediaHost,
    PHPickerViewControllerDelegate,
    UIDocumentPickerDelegate,
    AVAudioPlayerDelegate {

    private var activePickerMode: String = "image" // image | video
    private var audioRecorder: AVAudioRecorder?
    private var audioRecordUrl: URL?
    private var audioRecordStart: Date?
    private var audioPlayer: AVAudioPlayer?

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        IosPushBridge.shared.attachHost(host: self)
        IosMediaBridge.shared.attachHost(nativeHost: self)

        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleDidBecomeActive),
            name: UIApplication.didBecomeActiveNotification,
            object: nil
        )
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(handleDidEnterBackground),
            name: UIApplication.didEnterBackgroundNotification,
            object: nil
        )
        return true
    }

    @objc private func handleDidBecomeActive() {
        IosPushBridge.shared.onForegroundChanged(isForeground: true)
        refreshPermissionStatus()
    }

    @objc private func handleDidEnterBackground() {
        IosPushBridge.shared.onForegroundChanged(isForeground: false)
    }

    private func topViewController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes
            .compactMap { $0 as? UIWindowScene }
            .first(where: { $0.activationState == .foregroundActive })
            ?? UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        var root = scene?.windows.first(where: { $0.isKeyWindow })?.rootViewController
        while let presented = root?.presentedViewController {
            root = presented
        }
        return root
    }

    // MARK: - APNs

    func application(
        _ application: UIApplication,
        didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data
    ) {
        let tokenHex = deviceToken.map { String(format: "%02.2hhx", $0) }.joined()
        #if DEBUG
        let isSandbox = true
        #else
        let isSandbox = false
        #endif
        IosPushBridge.shared.onApnsTokenHex(tokenHex: tokenHex, isSandbox: isSandbox)
    }

    func application(
        _ application: UIApplication,
        didFailToRegisterForRemoteNotificationsWithError error: Error
    ) {
        IosPushBridge.shared.onApnsRegistrationFailed(errorMessage: error.localizedDescription)
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        willPresent notification: UNNotification,
        withCompletionHandler completionHandler: @escaping (UNNotificationPresentationOptions) -> Void
    ) {
        let userInfo = notification.request.content.userInfo
        let type = userInfo["type"] as? String
        let conversationId = userInfo["conversationId"] as? String
        let isRemote = notification.request.trigger is UNPushNotificationTrigger

        if isRemote {
            if !IosPushBridge.shared.shouldPresentRemoteInForeground(type: type, conversationId: conversationId) {
                completionHandler([])
                return
            }
            var options: UNNotificationPresentationOptions = [.banner, .list, .badge]
            if IosPushBridge.shared.shouldPlaySoundInForeground() {
                options.insert(.sound)
            }
            completionHandler(options)
        } else {
            var options: UNNotificationPresentationOptions = [.banner, .list, .badge]
            if notification.request.content.sound != nil {
                options.insert(.sound)
            }
            completionHandler(options)
        }
    }

    func userNotificationCenter(
        _ center: UNUserNotificationCenter,
        didReceive response: UNNotificationResponse,
        withCompletionHandler completionHandler: @escaping () -> Void
    ) {
        let userInfo = response.notification.request.content.userInfo
        let type = userInfo["type"] as? String
        let conversationId = userInfo["conversationId"] as? String
        let senderUid = userInfo["senderUid"] as? String
        IosPushBridge.shared.onNotificationTapped(
            type: type,
            conversationId: conversationId,
            senderUid: senderUid
        )
        completionHandler()
    }

    // MARK: - IosNativeNotificationHost

    func refreshPermissionStatus() {
        UNUserNotificationCenter.current().getNotificationSettings { settings in
            let status: String
            switch settings.authorizationStatus {
            case .authorized, .provisional, .ephemeral:
                status = "GRANTED"
            case .denied:
                status = "DENIED"
            case .notDetermined:
                status = "NOT_DETERMINED"
            @unknown default:
                status = "NOT_DETERMINED"
            }
            DispatchQueue.main.async {
                IosPushBridge.shared.onPermissionStatusChanged(status: status)
            }
        }
    }

    func requestPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .badge, .sound]) { granted, _ in
            DispatchQueue.main.async {
                if granted {
                    UIApplication.shared.registerForRemoteNotifications()
                }
                self.refreshPermissionStatus()
            }
        }
    }

    func openSystemNotificationSettings() {
        DispatchQueue.main.async {
            if let url = URL(string: UIApplication.openSettingsURLString),
               UIApplication.shared.canOpenURL(url) {
                UIApplication.shared.open(url, options: [:], completionHandler: nil)
            }
        }
    }

    func registerForRemoteNotifications() {
        DispatchQueue.main.async {
            UIApplication.shared.registerForRemoteNotifications()
        }
    }

    func showLocalNotification(
        notificationId: String,
        type: String,
        title: String,
        body: String,
        conversationId: String?,
        senderUid: String?,
        sound: Bool,
        badgeCount: Int32
    ) {
        let content = UNMutableNotificationContent()
        content.title = title.isEmpty ? "YouChat" : title
        content.body = body
        if sound {
            content.sound = .default
        }
        if badgeCount > 0 {
            content.badge = NSNumber(value: badgeCount)
        }
        var userInfo: [String: Any] = ["type": type]
        if let conversationId = conversationId, !conversationId.isEmpty {
            userInfo["conversationId"] = conversationId
            content.threadIdentifier = conversationId
        }
        if let senderUid = senderUid, !senderUid.isEmpty {
            userInfo["senderUid"] = senderUid
        }
        content.userInfo = userInfo

        let request = UNNotificationRequest(identifier: notificationId, content: content, trigger: nil)
        UNUserNotificationCenter.current().add(request, withCompletionHandler: nil)
    }

    func cancelConversationNotifications(conversationId: String) {
        let center = UNUserNotificationCenter.current()
        center.getDeliveredNotifications { notifications in
            let ids = notifications
                .filter { ($0.request.content.userInfo["conversationId"] as? String) == conversationId }
                .map { $0.request.identifier }
            if !ids.isEmpty {
                center.removeDeliveredNotifications(withIdentifiers: ids)
            }
        }
    }

    func cancelAllNotifications() {
        let center = UNUserNotificationCenter.current()
        center.removeAllDeliveredNotifications()
        center.removeAllPendingNotificationRequests()
    }

    func updateAppBadge(count: Int32) {
        DispatchQueue.main.async {
            let safeCount = max(0, Int(count))
            if #available(iOS 16.0, *) {
                UNUserNotificationCenter.current().setBadgeCount(safeCount, withCompletionHandler: nil)
            } else {
                UIApplication.shared.applicationIconBadgeNumber = safeCount
            }
        }
    }

    // MARK: - IosNativeMediaHost

    func pickImage() {
        DispatchQueue.main.async {
            guard let vc = self.topViewController() else {
                IosMediaBridge.shared.onImagePicked(data: nil, fileName: "image.jpg", mimeType: "image/jpeg", width: 0, height: 0)
                return
            }
            self.activePickerMode = "image"
            var config = PHPickerConfiguration()
            config.selectionLimit = 1
            config.filter = .images
            let picker = PHPickerViewController(configuration: config)
            picker.delegate = self
            vc.present(picker, animated: true)
        }
    }

    func pickVideo() {
        DispatchQueue.main.async {
            guard let vc = self.topViewController() else {
                IosMediaBridge.shared.onVideoPicked(data: nil, fileName: "video.mp4", mimeType: "video/mp4", durationMs: 0, thumbData: nil)
                return
            }
            self.activePickerMode = "video"
            var config = PHPickerConfiguration()
            config.selectionLimit = 1
            config.filter = .videos
            let picker = PHPickerViewController(configuration: config)
            picker.delegate = self
            vc.present(picker, animated: true)
        }
    }

    func pickFile() {
        DispatchQueue.main.async {
            guard let vc = self.topViewController() else {
                IosMediaBridge.shared.onFilePicked(data: nil, fileName: "file.bin", mimeType: "application/octet-stream")
                return
            }
            let picker = UIDocumentPickerViewController(forOpeningContentTypes: [.item], asCopy: true)
            picker.delegate = self
            picker.allowsMultipleSelection = false
            vc.present(picker, animated: true)
        }
    }

    func picker(_ picker: PHPickerViewController, didFinishPicking results: [PHPickerResult]) {
        picker.dismiss(animated: true)
        guard let provider = results.first?.itemProvider else {
            if activePickerMode == "video" {
                IosMediaBridge.shared.onVideoPicked(data: nil, fileName: "video.mp4", mimeType: "video/mp4", durationMs: 0, thumbData: nil)
            } else {
                IosMediaBridge.shared.onImagePicked(data: nil, fileName: "image.jpg", mimeType: "image/jpeg", width: 0, height: 0)
            }
            return
        }

        if activePickerMode == "video", provider.hasItemConformingToTypeIdentifier(UTType.movie.identifier) {
            provider.loadFileRepresentation(forTypeIdentifier: UTType.movie.identifier) { url, _ in
                guard let url = url, let data = try? Data(contentsOf: url) else {
                    DispatchQueue.main.async {
                        IosMediaBridge.shared.onVideoPicked(data: nil, fileName: "video.mp4", mimeType: "video/mp4", durationMs: 0, thumbData: nil)
                    }
                    return
                }
                let asset = AVURLAsset(url: url)
                let secs = CMTimeGetSeconds(asset.duration)
                let durationMs: Int64 = (secs.isFinite && secs > 0) ? Int64(secs * 1000.0) : 0
                let gen = AVAssetImageGenerator(asset: asset)
                gen.appliesPreferredTrackTransform = true
                let thumbData: Data? = (try? gen.copyCGImage(at: .zero, actualTime: nil))
                    .flatMap { UIImage(cgImage: $0).jpegData(compressionQuality: 0.75) }
                let fileName = url.lastPathComponent.isEmpty ? "video.mp4" : url.lastPathComponent
                DispatchQueue.main.async {
                    IosMediaBridge.shared.onVideoPicked(data: data, fileName: fileName, mimeType: "video/mp4", durationMs: max(0, durationMs), thumbData: thumbData)
                }
            }
        } else if provider.canLoadObject(ofClass: UIImage.self) {
            provider.loadObject(ofClass: UIImage.self) { obj, _ in
                guard let image = obj as? UIImage, let jpeg = image.jpegData(compressionQuality: 0.88) else {
                    DispatchQueue.main.async {
                        IosMediaBridge.shared.onImagePicked(data: nil, fileName: "image.jpg", mimeType: "image/jpeg", width: 0, height: 0)
                    }
                    return
                }
                let name = (provider.suggestedName ?? "image") + ".jpg"
                let w = Int32(image.size.width * image.scale)
                let h = Int32(image.size.height * image.scale)
                DispatchQueue.main.async {
                    IosMediaBridge.shared.onImagePicked(data: jpeg, fileName: name, mimeType: "image/jpeg", width: w, height: h)
                }
            }
        } else {
            IosMediaBridge.shared.onImagePicked(data: nil, fileName: "image.jpg", mimeType: "image/jpeg", width: 0, height: 0)
        }
    }

    func documentPicker(_ controller: UIDocumentPickerViewController, didPickDocumentsAt urls: [URL]) {
        guard let url = urls.first, let data = try? Data(contentsOf: url) else {
            IosMediaBridge.shared.onFilePicked(data: nil, fileName: "file.bin", mimeType: "application/octet-stream")
            return
        }
        let name = url.lastPathComponent.isEmpty ? "file.bin" : url.lastPathComponent
        let mime = UTType(filenameExtension: url.pathExtension)?.preferredMIMEType ?? "application/octet-stream"
        IosMediaBridge.shared.onFilePicked(data: data, fileName: name, mimeType: mime)
    }

    func documentPickerWasCancelled(_ controller: UIDocumentPickerViewController) {
        IosMediaBridge.shared.onFilePicked(data: nil, fileName: "file.bin", mimeType: "application/octet-stream")
    }

    func startVoiceRecording() {
        let session = AVAudioSession.sharedInstance()
        session.requestRecordPermission { granted in
            DispatchQueue.main.async {
                guard granted else {
                    IosMediaBridge.shared.onVoiceRecordingStarted(success: false, errorMessage: "麦克风权限被拒绝")
                    return
                }
                do {
                    try session.setCategory(.playAndRecord, mode: .default, options: [.defaultToSpeaker])
                    try session.setActive(true)
                    let url = FileManager.default.temporaryDirectory.appendingPathComponent("voice_\(Int(Date().timeIntervalSince1970 * 1000)).m4a")
                    let settings: [String: Any] = [
                        AVFormatIDKey: Int(kAudioFormatMPEG4AAC),
                        AVSampleRateKey: 22050,
                        AVNumberOfChannelsKey: 1,
                        AVEncoderAudioQualityKey: AVAudioQuality.medium.rawValue
                    ]
                    let recorder = try AVAudioRecorder(url: url, settings: settings)
                    recorder.record()
                    self.audioRecorder = recorder
                    self.audioRecordUrl = url
                    self.audioRecordStart = Date()
                    IosMediaBridge.shared.onVoiceRecordingStarted(success: true, errorMessage: nil)
                } catch {
                    IosMediaBridge.shared.onVoiceRecordingStarted(success: false, errorMessage: error.localizedDescription)
                }
            }
        }
    }

    func stopVoiceRecording() {
        guard let recorder = audioRecorder, let url = audioRecordUrl else {
            IosMediaBridge.shared.onVoiceRecordingStopped(data: nil, fileName: "voice.m4a", durationMs: 0)
            return
        }
        recorder.stop()
        let durationMs = Int64((Date().timeIntervalSince(audioRecordStart ?? Date())) * 1000.0)
        let data = try? Data(contentsOf: url)
        try? FileManager.default.removeItem(at: url)
        self.audioRecorder = nil
        self.audioRecordUrl = nil
        self.audioRecordStart = nil
        IosMediaBridge.shared.onVoiceRecordingStopped(data: data, fileName: url.lastPathComponent, durationMs: max(300, durationMs))
    }

    func cancelVoiceRecording() {
        audioRecorder?.stop()
        if let url = audioRecordUrl {
            try? FileManager.default.removeItem(at: url)
        }
        audioRecorder = nil
        audioRecordUrl = nil
        audioRecordStart = nil
    }

    func playAudio(id: String, url: String, headers: [String: String]) {
        stopAudio()
        guard let remoteUrl = URL(string: url) else {
            IosMediaBridge.shared.onAudioPlaybackFinished()
            return
        }
        var request = URLRequest(url: remoteUrl)
        for (k, v) in headers {
            request.setValue(v, forHTTPHeaderField: k)
        }
        URLSession.shared.dataTask(with: request) { data, _, _ in
            guard let data = data else {
                DispatchQueue.main.async {
                    IosMediaBridge.shared.onAudioPlaybackFinished()
                }
                return
            }
            DispatchQueue.main.async {
                do {
                    try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default)
                    try AVAudioSession.sharedInstance().setActive(true)
                    let player = try AVAudioPlayer(data: data)
                    player.delegate = self
                    player.play()
                    self.audioPlayer = player
                } catch {
                    IosMediaBridge.shared.onAudioPlaybackFinished()
                }
            }
        }.resume()
    }

    func stopAudio() {
        audioPlayer?.stop()
        audioPlayer = nil
    }

    func audioPlayerDidFinishPlaying(_ player: AVAudioPlayer, successfully flag: Bool) {
        audioPlayer = nil
        IosMediaBridge.shared.onAudioPlaybackFinished()
    }

    func openVideo(url: String, fileName: String) {
        DispatchQueue.main.async {
            guard let remoteUrl = URL(string: url), let vc = self.topViewController() else { return }
            let player = AVPlayer(url: remoteUrl)
            let playerVC = AVPlayerViewController()
            playerVC.player = player
            vc.present(playerVC, animated: true) {
                player.play()
            }
        }
    }

    func openFile(data: Data, fileName: String, mimeType: String) {
        DispatchQueue.main.async {
            guard let vc = self.topViewController() else { return }
            let safeName = fileName.isEmpty ? "file.bin" : fileName
            let tmpUrl = FileManager.default.temporaryDirectory.appendingPathComponent(safeName)
            do {
                try data.write(to: tmpUrl)
                let activity = UIActivityViewController(activityItems: [tmpUrl], applicationActivities: nil)
                if let popover = activity.popoverPresentationController {
                    popover.sourceView = vc.view
                    popover.sourceRect = CGRect(x: vc.view.bounds.midX, y: vc.view.bounds.midY, width: 0, height: 0)
                    popover.permittedArrowDirections = []
                }
                vc.present(activity, animated: true)
            } catch {
                // ignore
            }
        }
    }
}

@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
