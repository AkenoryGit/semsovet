import AVFoundation
import SwiftUI
import UIKit
import VisionKit
import WidgetKit
import SemsovetUI

/// Окно UIKit с экранами Compose Multiplatform. Камеру для QR-кодов даёт Swift: VisionKit из Kotlin не виден.
struct ComposeView: UIViewControllerRepresentable {
    let scanner: QrCamera

    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController(scanner: scanner)
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// Экраны — на весь экран, под полосой состояния и полоской жестов: отступы считает оболочка Compose.
/// Ссылка semsovet://i/<код> со страницы приглашения (шаг 1.8б) уходит в Kotlin — приложение разберёт её само.
/// Обмен с сервером (шаг 1.9а) — пока приложение на экране: `scenePhase` включает и выключает его в Kotlin.
/// semsovet://share — «Поделиться» (2.8а), semsovet://shop — виджет «Продукты» (3.4а): их тоже разбирает Kotlin.
struct ContentView: View {
    private let scanner = QrCamera()
    @Environment(\.scenePhase) private var scenePhase

    init() {
        // Виджет «Продукты» (шаг 3.4а): Kotlin пишет снимок списка и просит перерисовать виджет (повторный вызов не страшен).
        MainViewControllerKt.watchWidget(reload: WidgetReloader())
    }

    var body: some View {
        ComposeView(scanner: scanner)
            .ignoresSafeArea(.all)
            .onOpenURL { url in MainViewControllerKt.openLink(url: url.absoluteString) }
            .onAppear { MainViewControllerKt.appActive(active: true) }
            .onChange(of: scenePhase) { phase in MainViewControllerKt.appActive(active: phase == .active) }
    }
}

/// Перерисовать виджет «Продукты»: `WidgetCenter` из Kotlin не виден.
final class WidgetReloader: NSObject, WidgetReload {
    func reload() {
        WidgetCenter.shared.reloadTimelines(ofKind: "Products")
    }
}

/// «Войти по QR-коду» и «Сканировать QR-код» (шаг 1.8б): камера VisionKit поверх приложения. Нашла QR-код —
/// закрывается и отдаёт текст; закрыть без кода — смахнуть вниз.
final class QrCamera: NSObject, QrScanner, DataScannerViewControllerDelegate {
    private var result: QrResult?

    func scan(result: QrResult) {
        guard DataScannerViewController.isSupported else {
            result.failed(message: "Этот iPhone не сканирует QR-коды в приложениях. Попросите прислать ссылку и вставьте её вместо QR-кода.")
            return
        }
        AVCaptureDevice.requestAccess(for: .video) { granted in
            DispatchQueue.main.async {
                guard granted, DataScannerViewController.isAvailable else {
                    result.failed(message: "Нет доступа к камере. Разрешите его: Настройки → Семсовет → Камера.")
                    return
                }
                self.present(result)
            }
        }
    }

    private func present(_ result: QrResult) {
        guard let top = Self.topController() else { return }
        self.result = result
        let camera = DataScannerViewController(
            recognizedDataTypes: [.barcode(symbologies: [.qr])],
            qualityLevel: .balanced,
            isHighlightingEnabled: true
        )
        camera.delegate = self
        top.present(camera, animated: true) { try? camera.startScanning() }
    }

    func dataScanner(_ dataScanner: DataScannerViewController, didAdd addedItems: [RecognizedItem], allItems: [RecognizedItem]) {
        for item in addedItems {
            if case .barcode(let code) = item, let text = code.payloadStringValue {
                dataScanner.stopScanning()
                dataScanner.dismiss(animated: true)
                result?.found(text: text)
                result = nil
                return
            }
        }
    }

    private static func topController() -> UIViewController? {
        let scene = UIApplication.shared.connectedScenes.compactMap { $0 as? UIWindowScene }.first
        var top = scene?.windows.first { $0.isKeyWindow }?.rootViewController
        while let presented = top?.presentedViewController { top = presented }
        return top
    }
}
