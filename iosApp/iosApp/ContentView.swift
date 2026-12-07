import SwiftUI
import UIKit
import SemsovetUI

/// Окно UIKit с экранами Compose Multiplatform.
struct ComposeView: UIViewControllerRepresentable {
    func makeUIViewController(context: Context) -> UIViewController {
        MainViewControllerKt.MainViewController()
    }

    func updateUIViewController(_ uiViewController: UIViewController, context: Context) {}
}

/// Экраны — на весь экран, под полосой состояния и полоской жестов: отступы считает оболочка Compose.
struct ContentView: View {
    var body: some View {
        ComposeView().ignoresSafeArea(.all)
    }
}
