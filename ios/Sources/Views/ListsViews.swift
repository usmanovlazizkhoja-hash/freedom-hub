import QuickLook
import SwiftUI

struct TabsView: View {
    let goHome: () -> Void
    @Environment(Browser.self) private var browser

    var body: some View {
        NavigationStack {
            List {
                ForEach(browser.tabs) { tab in
                    HStack(spacing: 14) {
                        Button { browser.select(tab) } label: {
                            HStack(spacing: 14) {
                                ServiceTile(tab.service, size: 44)
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(tab.title.isEmpty ? tab.service.name : tab.title)
                                        .font(.headline).lineLimit(1).foregroundStyle(Color(.ink))
                                    Text(Address.displayHost(tab.url))
                                        .font(.subheadline).foregroundStyle(Color(.quiet))
                                }
                                Spacer(minLength: 0)
                            }
                            .contentShape(.rect)
                        }
                        .buttonStyle(.plain)
                        Button("Закрыть", systemImage: "xmark") { browser.close(tab) }
                            .labelStyle(.iconOnly).buttonStyle(.borderless).foregroundStyle(Color(.quiet))
                            .frame(minWidth: 44, minHeight: 44)
                    }
                    .listRowBackground(Color(.surface))
                }
            }
            .overlay {
                if browser.tabs.isEmpty {
                    ContentUnavailableView {
                        Label("Вкладок пока нет", systemImage: "square.on.square")
                    } description: {
                        Text("Откройте любой сервис, и он появится здесь.")
                    } actions: {
                        Button("К сервисам", action: goHome).buttonStyle(.borderedProminent)
                    }
                }
            }
            .screen()
            .navigationTitle("Вкладки")
            .toolbar { if !browser.tabs.isEmpty { Button("Закрыть все") { browser.closeAll() } } }
        }
    }
}

struct HistoryView: View {
    @Environment(Browser.self) private var browser
    @Environment(Library.self) private var library
    @State private var query = ""
    @State private var isClearing = false

    private struct Day: Identifiable { let id: Date; var visits: [Visit] }

    private var days: [Day] {
        library.history
            .filter { query.isEmpty || $0.title.localizedCaseInsensitiveContains(query)
                || $0.url.absoluteString.localizedCaseInsensitiveContains(query) }
            .reduce(into: []) { days, visit in
                let day = Calendar.current.startOfDay(for: visit.date)
                if days.last?.id == day { days[days.count - 1].visits.append(visit) } else {
                    days.append(Day(id: day, visits: [visit]))
                }
            }
    }

    var body: some View {
        NavigationStack {
            List {
                ForEach(days) { day in
                    Section(day.id.formatted(.dateTime.day().month(.wide).locale(Locale(identifier: "ru")))) {
                        ForEach(day.visits) { visit in
                            Button { browser.open(visit.url, in: library.service(visit.serviceID)) } label: {
                                VStack(alignment: .leading, spacing: 3) {
                                    Text(visit.title).lineLimit(1).foregroundStyle(Color(.ink))
                                    Text(Address.displayHost(visit.url) + " · "
                                         + visit.date.formatted(date: .omitted, time: .shortened))
                                        .font(.caption).foregroundStyle(Color(.quiet))
                                }
                                .frame(maxWidth: .infinity, alignment: .leading).contentShape(.rect)
                            }
                            .buttonStyle(.plain)
                        }
                        .onDelete { library.removeVisits(Set($0.map { day.visits[$0].id })) }
                        .listRowBackground(Color(.surface))
                    }
                }
            }
            .overlay {
                if library.history.isEmpty {
                    ContentUnavailableView("История пуста", systemImage: "clock",
                                           description: Text("Она хранится только на этом iPhone."))
                } else if days.isEmpty {
                    ContentUnavailableView.search(text: query)
                }
            }
            .screen()
            .navigationTitle("История")
            .searchable(text: $query, prompt: "Поиск в истории")
            .toolbar { if !library.history.isEmpty { Button("Очистить") { isClearing = true } } }
            .confirmationDialog("Удалить всю историю?", isPresented: $isClearing, titleVisibility: .visible) {
                Button("Удалить", role: .destructive) { library.clearHistory() }
            }
        }
    }
}

struct DownloadsView: View {
    @Environment(Downloads.self) private var downloads
    @State private var preview: URL?

    var body: some View {
        NavigationStack {
            List {
                ForEach(downloads.items) { item in
                    HStack(spacing: 14) {
                        Image(systemName: icon(item)).font(.title2).foregroundStyle(color(item)).frame(width: 32)
                        VStack(alignment: .leading, spacing: 4) {
                            Text(item.name).lineLimit(2).foregroundStyle(Color(.ink))
                            if item.state == .running { ProgressView(value: item.fraction) }
                            Text(status(item)).font(.caption).foregroundStyle(Color(.quiet))
                        }
                        Spacer(minLength: 0)
                        if item.state == .running {
                            Button("Отменить", systemImage: "xmark") { downloads.cancel(item) }
                                .labelStyle(.iconOnly).buttonStyle(.borderless)
                        } else if item.state == .done, let file = item.file {
                            ShareLink(item: file).labelStyle(.iconOnly).buttonStyle(.borderless)
                        }
                    }
                    .contentShape(.rect)
                    .onTapGesture { if item.state == .done { preview = item.file } }
                    .swipeActions { Button("Удалить", role: .destructive) { downloads.remove(item) } }
                    .listRowBackground(Color(.surface))
                }
            }
            .overlay {
                if downloads.items.isEmpty {
                    ContentUnavailableView("Загрузок пока нет", systemImage: "arrow.down.circle",
                                           description: Text("Файлы, которые вы скачаете с сайтов, появятся здесь."))
                }
            }
            .screen()
            .navigationTitle("Загрузки")
            .quickLookPreview($preview)
        }
    }

    private func icon(_ item: DownloadItem) -> String {
        switch item.state {
        case .running: "arrow.down.circle"
        case .done: "doc.fill"
        case .failed: "exclamationmark.triangle.fill"
        case .cancelled: "xmark.circle"
        }
    }

    private func color(_ item: DownloadItem) -> Color {
        item.state == .failed ? Color(.bad) : item.state == .cancelled ? Color(.quiet) : .accentColor
    }

    private func status(_ item: DownloadItem) -> String {
        switch item.state {
        case .running: "Скачивается"
        case .done: "Готово"
        case .failed: "Не удалось скачать"
        case .cancelled: "Отменено"
        }
    }
}
