import SwiftUI
import UIKit
import UserNotifications
import ComposeApp

final class AppDelegate: NSObject, UIApplicationDelegate, UNUserNotificationCenterDelegate, IosNativeNotificationHost {

    func application(
        _ application: UIApplication,
        didFinishLaunchingWithOptions launchOptions: [UIApplication.LaunchOptionsKey: Any]? = nil
    ) -> Bool {
        UNUserNotificationCenter.current().delegate = self
        IosPushBridge.shared.attachHost(host: self)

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
