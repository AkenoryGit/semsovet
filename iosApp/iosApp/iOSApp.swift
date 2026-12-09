import SwiftUI
import UIKit
import SemsovetUI

/// «Семсовет» на iPhone (шаг 1.2): всё приложение — общие экраны Kotlin (модуль shared/ui, фреймворк SemsovetUI).
@main
struct iOSApp: App {
    @UIApplicationDelegateAdaptor(AppDelegate.self) var appDelegate

    init() {
        // Виджет «Продукты» (шаг 3.4а) и тихие пуши (шаг 1.9в) — при любом запуске, и когда пуш будит приложение
        // в фоне без окна: Kotlin пишет снимок списка и просит перерисовать виджет, вошедший просит у iPhone токен пушей.
        MainViewControllerKt.startApp(widgets: WidgetReloader())
    }

    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}

/// Тихие пуши семьи (шаг 1.9в, как в Планово): токен APNs и пуш «в семье есть новое» — в Kotlin (обмен с сервером).
final class AppDelegate: NSObject, UIApplicationDelegate {
    func application(_ application: UIApplication, didRegisterForRemoteNotificationsWithDeviceToken deviceToken: Data) {
        MainViewControllerKt.onPushToken(token: deviceToken)
    }

    func application(_ application: UIApplication, didFailToRegisterForRemoteNotificationsWithError error: Error) {
        MainViewControllerKt.onPushToken(token: nil)
    }

    func application(
        _ application: UIApplication,
        didReceiveRemoteNotification userInfo: [AnyHashable: Any],
        fetchCompletionHandler completionHandler: @escaping (UIBackgroundFetchResult) -> Void
    ) {
        MainViewControllerKt.onRemotePush { ok in
            completionHandler(ok.boolValue ? .newData : .failed)
        }
    }
}
