import AppIntents
import SwiftUI
import WidgetKit

/// Виджет «Продукты» на iPhone (шаг 3.4а, 03-shopping п. 3.5): что нужно купить плитками Кумачом.
/// Данные — снимок, который приложение пишет в общую папку группы приложений (Kotlin: `IosWidget`).
/// С iOS 17 нажатие по плитке отмечает товар «куплено» (id дописывается в `widget/bought`, приложение отправит
/// отметку семье при открытии); на iOS 16 нажатие открывает «Покупки».
@main
struct ProductsWidgetBundle: WidgetBundle {
    var body: some Widget {
        ProductsWidget()
    }
}

struct ProductsWidget: Widget {
    var body: some WidgetConfiguration {
        StaticConfiguration(kind: WidgetFiles.kind, provider: Provider()) { entry in
            ProductsView(entry: entry)
        }
        .configurationDisplayName("Продукты")
        .description("Что нужно купить. Нажатие по товару — куплено.")
        .supportedFamilies([.systemSmall, .systemMedium, .systemLarge])
    }
}

/// Снимок от приложения: `ShopWidgetData` в shared/core (поле signedIn пропускается, когда оно true).
struct Snapshot: Decodable {
    struct Item: Decodable, Hashable {
        let id: String
        let name: String
    }

    let title: String
    let items: [Item]
    let signedIn: Bool?
}

enum WidgetFiles {
    static let kind = "Products"
    static let group = "group.com.akenory.semsovet"
    static let shop = URL(string: "semsovet://shop")!

    private static var dir: URL? {
        FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: group)?.appendingPathComponent("widget", isDirectory: true)
    }

    /// Снимок без того, что уже отмечено в виджете, но ещё не отправлено приложением.
    static func load() -> Snapshot? {
        guard let dir = dir,
              let data = try? Data(contentsOf: dir.appendingPathComponent("products.json")),
              let snapshot = try? JSONDecoder().decode(Snapshot.self, from: data) else { return nil }
        let marked = (try? String(contentsOf: dir.appendingPathComponent("bought"), encoding: .utf8)) ?? ""
        let bought = Set(marked.split(separator: "\n").map { String($0) })
        return Snapshot(title: snapshot.title, items: snapshot.items.filter { !bought.contains($0.id) }, signedIn: snapshot.signedIn)
    }

    static func markBought(_ id: String) {
        guard let dir = dir else { return }
        try? FileManager.default.createDirectory(at: dir, withIntermediateDirectories: true)
        let file = dir.appendingPathComponent("bought")
        let line = Data((id + "\n").utf8)
        if let handle = try? FileHandle(forWritingTo: file) {
            handle.seekToEndOfFile()
            handle.write(line)
            try? handle.close()
        } else {
            try? line.write(to: file)
        }
    }
}

@available(iOS 17.0, *)
struct MarkBought: AppIntent {
    static var title: LocalizedStringResource = "Куплено"

    @Parameter(title: "Товар")
    var item: String

    init() {}

    init(item: String) {
        self.item = item
    }

    func perform() async throws -> some IntentResult {
        WidgetFiles.markBought(item)
        return .result()
    }
}

struct Entry: TimelineEntry {
    let date: Date
    let snapshot: Snapshot?
}

struct Provider: TimelineProvider {
    private static let sample = Snapshot(
        title: "Продукты",
        items: ["Молоко", "Хлеб", "Яйца", "Сыр", "Яблоки", "Кофе"].map { Snapshot.Item(id: $0, name: $0) },
        signedIn: true
    )

    func placeholder(in context: Context) -> Entry {
        Entry(date: Date(), snapshot: Self.sample)
    }

    func getSnapshot(in context: Context, completion: @escaping (Entry) -> Void) {
        completion(Entry(date: Date(), snapshot: context.isPreview ? Self.sample : WidgetFiles.load()))
    }

    /// Новый снимок приходит от приложения (`WidgetCenter.reloadTimelines`), сам виджет не обновляется.
    func getTimeline(in context: Context, completion: @escaping (Timeline<Entry>) -> Void) {
        completion(Timeline(entries: [Entry(date: Date(), snapshot: WidgetFiles.load())], policy: .never))
    }
}

/// Цвета дизайн-системы (docs/design/system/tokens.json): светлая и тёмная тема.
struct Palette {
    let paper: Color
    let ink: Color
    let muted: Color
    let kumach: Color
    let onKumach: Color

    init(dark: Bool) {
        paper = dark ? Color(red: 0x1A / 255, green: 0x18 / 255, blue: 0x16 / 255) : Color(red: 0xF6 / 255, green: 0xF1 / 255, blue: 0xE7 / 255)
        ink = dark ? Color(red: 0xF3 / 255, green: 0xEC / 255, blue: 0xE0 / 255) : Color(red: 0x22 / 255, green: 0x20 / 255, blue: 0x1C / 255)
        muted = dark ? Color(red: 0xB5 / 255, green: 0xAB / 255, blue: 0x9C / 255) : Color(red: 0x69 / 255, green: 0x62 / 255, blue: 0x59 / 255)
        kumach = dark ? Color(red: 0xCC / 255, green: 0x3A / 255, blue: 0x30 / 255) : Color(red: 0xC8 / 255, green: 0x34 / 255, blue: 0x2B / 255)
        onKumach = dark ? Color.white : Color(red: 0xFF / 255, green: 0xFD / 255, blue: 0xF8 / 255)
    }
}

struct ProductsView: View {
    let entry: Entry
    @Environment(\.widgetFamily) private var family
    @Environment(\.colorScheme) private var scheme

    private var columns: Int { family == .systemSmall ? 2 : 3 }
    private var rows: Int { family == .systemLarge ? 4 : 2 }

    var body: some View {
        let palette = Palette(dark: scheme == .dark)
        VStack(alignment: .leading, spacing: 8) {
            header(palette)
            content(palette)
            Spacer(minLength: 0)
        }
        .widgetURL(WidgetFiles.shop)
        .widgetBackground(palette.paper)
    }

    private func header(_ palette: Palette) -> some View {
        let snapshot = entry.snapshot
        let count = snapshot?.items.count ?? 0
        let title = (snapshot?.title ?? "Продукты") + (count > 0 ? " · \(count)" : "")
        return HStack(spacing: 8) {
            Text(title)
                .font(.system(size: 16, weight: .bold))
                .foregroundColor(palette.ink)
                .lineLimit(1)
            Spacer(minLength: 0)
            if family != .systemSmall {
                Link(destination: WidgetFiles.shop) {
                    Image(systemName: "plus")
                        .font(.system(size: 16, weight: .bold))
                        .foregroundColor(palette.onKumach)
                        .frame(width: 32, height: 32)
                        .background(Circle().fill(palette.kumach))
                }
            }
        }
    }

    @ViewBuilder
    private func content(_ palette: Palette) -> some View {
        if let snapshot = entry.snapshot, snapshot.signedIn ?? true {
            if snapshot.items.isEmpty {
                note("Всё куплено", palette)
            } else {
                let shown = Array(snapshot.items.prefix(columns * rows))
                VStack(spacing: 6) {
                    ForEach(0..<((shown.count + columns - 1) / columns), id: \.self) { row in
                        HStack(spacing: 6) {
                            ForEach(0..<columns, id: \.self) { column in
                                let index = row * columns + column
                                if index < shown.count {
                                    tile(shown[index], palette)
                                } else {
                                    Color.clear.frame(maxWidth: .infinity)
                                }
                            }
                        }
                    }
                }
                if snapshot.items.count > shown.count {
                    note("и ещё \(snapshot.items.count - shown.count)", palette)
                }
            }
        } else {
            note("Войдите в Семсовет", palette)
        }
    }

    @ViewBuilder
    private func tile(_ item: Snapshot.Item, _ palette: Palette) -> some View {
        let label = Text(item.name)
            .font(.system(size: 14, weight: .medium))
            .foregroundColor(palette.onKumach)
            .multilineTextAlignment(.center)
            .lineLimit(2)
            .minimumScaleFactor(0.85)
            .padding(.horizontal, 4)
            .frame(maxWidth: .infinity, minHeight: 44, maxHeight: .infinity)
            .background(RoundedRectangle(cornerRadius: 12, style: .continuous).fill(palette.kumach))
        if #available(iOS 17.0, *) {
            Button(intent: MarkBought(item: item.id)) { label }
                .buttonStyle(.plain)
        } else {
            Link(destination: WidgetFiles.shop) { label }
        }
    }

    private func note(_ text: String, _ palette: Palette) -> some View {
        Text(text)
            .font(.system(size: 14))
            .foregroundColor(palette.muted)
    }
}

extension View {
    /// iOS 17 требует фон виджета через `containerBackground`, на iOS 16 — обычный фон.
    @ViewBuilder
    func widgetBackground(_ color: Color) -> some View {
        if #available(iOS 17.0, *) {
            containerBackground(color, for: .widget)
        } else {
            padding().background(color)
        }
    }
}
