import UIKit
import UniformTypeIdentifiers

/// «Поделиться → Семсовет» (шаг 2.8а): ссылку, текст или картинки из Safari, Ozon, WB, «Фото» кладём в папку `share`
/// общей папки группы приложений и открываем приложение по `semsovet://share` — там шторка «В мой список»
/// (Kotlin: `IosShares`). Своих экранов здесь нет. Не открылось приложение — короткое «Готово»: присланное
/// заберётся, когда человек сам откроет «Семсовет».
final class ShareViewController: UIViewController {
    private let group = "group.com.akenory.semsovet"
    private let link = URL(string: "semsovet://share")!
    private let maxPhotos = 5
    private var started = false

    override func viewDidLoad() {
        super.viewDidLoad()
        view.backgroundColor = .clear
    }

    override func viewDidAppear(_ animated: Bool) {
        super.viewDidAppear(animated)
        guard !started else { return }
        started = true
        Task { @MainActor in
            let (text, images) = await collect()
            guard save(text: text, images: images) else {
                return done(title: "Не получилось", message: "Откройте «Семсовет» и добавьте желание в нём.")
            }
            openApp { opened in
                if opened {
                    self.extensionContext?.completeRequest(returningItems: nil)
                } else {
                    self.done(title: "Готово", message: "Откройте «Семсовет» — желание ждёт в шторке «В мой список».")
                }
            }
        }
    }

    /// Текст и ссылки — одной строкой, как на Android («Наушники Sony https://…»); картинки — до пяти.
    private func collect() async -> (String, [Data]) {
        let providers = (extensionContext?.inputItems as? [NSExtensionItem] ?? []).flatMap { $0.attachments ?? [] }
        var texts: [String] = []
        var images: [Data] = []
        for provider in providers {
            if provider.hasItemConformingToTypeIdentifier(UTType.image.identifier) {
                guard images.count < maxPhotos else { continue }
                let item = try? await provider.loadItem(forTypeIdentifier: UTType.image.identifier)
                if let url = item as? URL, let data = try? Data(contentsOf: url) {
                    images.append(data)
                } else if let image = item as? UIImage, let data = image.jpegData(compressionQuality: 0.9) {
                    images.append(data)
                } else if let data = item as? Data {
                    images.append(data)
                }
            } else if provider.hasItemConformingToTypeIdentifier(UTType.url.identifier) {
                let item = try? await provider.loadItem(forTypeIdentifier: UTType.url.identifier)
                if let url = item as? URL, !url.isFileURL {
                    texts.append(url.absoluteString)
                }
            } else if provider.hasItemConformingToTypeIdentifier(UTType.plainText.identifier) {
                let item = try? await provider.loadItem(forTypeIdentifier: UTType.plainText.identifier)
                if let text = item as? String {
                    texts.append(text)
                }
            }
        }
        // Ozon и WB присылают и текст со ссылкой, и саму ссылку — одну и ту же ссылку дважды не пишем.
        var unique: [String] = []
        for text in texts.map({ $0.trimmingCharacters(in: .whitespacesAndNewlines) }) where !text.isEmpty {
            if !unique.contains(where: { $0.contains(text) }) {
                unique.removeAll { text.contains($0) }
                unique.append(text)
            }
        }
        return (unique.joined(separator: " "), images)
    }

    /// Собрать во временной папке и одним переносом положить в `share`: приложение не увидит половину.
    private func save(text: String, images: [Data]) -> Bool {
        guard !text.isEmpty || !images.isEmpty,
              let root = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group) else { return false }
        let files = FileManager.default
        let inbox = root.appendingPathComponent("share")
        let temp = root.appendingPathComponent("share-\(UUID().uuidString)")
        do {
            try files.createDirectory(at: temp, withIntermediateDirectories: true)
            if !text.isEmpty {
                try Data(text.utf8).write(to: temp.appendingPathComponent("text.txt"))
            }
            for (index, data) in images.enumerated() {
                try data.write(to: temp.appendingPathComponent("photo-\(index)"))
            }
            try? files.removeItem(at: inbox)
            try files.moveItem(at: temp, to: inbox)
            return true
        } catch {
            try? files.removeItem(at: temp)
            return false
        }
    }

    /// Расширению «Поделиться» Apple не даёт `UIApplication.shared`; открыть приложение можно через объект
    /// приложения в цепочке ответчиков. Метод зовём по имени: так он собирается и в расширении.
    private func openApp(_ done: @escaping (Bool) -> Void) {
        var responder: UIResponder? = self
        let selector = NSSelectorFromString("openURL:options:completionHandler:")
        while let current = responder {
            if let app = current as? UIApplication, app.responds(to: selector) {
                typealias Open = @convention(c) (AnyObject, Selector, NSURL, NSDictionary, (@convention(block) (Bool) -> Void)?) -> Void
                let open = unsafeBitCast(app.method(for: selector), to: Open.self)
                let finished: @convention(block) (Bool) -> Void = { opened in DispatchQueue.main.async { done(opened) } }
                open(app, selector, link as NSURL, NSDictionary(), finished)
                return
            }
            responder = current.next
        }
        done(false)
    }

    private func done(title: String, message: String) {
        let alert = UIAlertController(title: title, message: message, preferredStyle: .alert)
        alert.addAction(UIAlertAction(title: "Хорошо", style: .default) { _ in
            self.extensionContext?.completeRequest(returningItems: nil)
        })
        present(alert, animated: true)
    }
}
