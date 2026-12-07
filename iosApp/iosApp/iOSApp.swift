import SwiftUI
import SemsovetUI

/// «Семсовет» на iPhone (шаг 1.2): всё приложение — общие экраны Kotlin (модуль shared/ui, фреймворк SemsovetUI).
/// Вход, обмен и уведомления добавят шаги 1.7–1.9.
@main
struct iOSApp: App {
    var body: some Scene {
        WindowGroup {
            ContentView()
        }
    }
}
