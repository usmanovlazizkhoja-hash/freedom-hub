import SwiftUI

struct HomeView: View {
    @Environment(Browser.self) private var browser
    @Environment(Library.self) private var library
    @Environment(Connection.self) private var connection
    @State private var query = ""
    @State private var isAdding = false
    @State private var clearing: Service?
    @State private var removing: Service?
    @FocusState private var isSearching: Bool
    /// Grows together with the text.
    @ScaledMetric private var folderWidth = 150.0

    private var found: [Service] { library.services.filter { $0.matches(query) } }
    private var isFiltering: Bool { !query.trimmingCharacters(in: .whitespaces).isEmpty }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 24) {
                    ConnectionBanner()
                    searchField
                    if isFiltering { results } else { favorites; studio; folders }
                }
                .padding(16)
                .frame(maxWidth: 900)
                .frame(maxWidth: .infinity)
            }
            .scrollDismissesKeyboard(.interactively)
            .screen()
            .navigationTitle("Freedom Hub")
            .toolbar {
                Button("Добавить сайт", systemImage: "plus") { isAdding = true }
            }
            .sheet(isPresented: $isAdding) { AddSiteView() }
            .questions(clearing: $clearing, removing: $removing)
            .navigationDestination(for: String.self) { FolderView(name: $0) }
        }
    }

    private var searchField: some View {
        HStack(spacing: 10) {
            Image(systemName: "magnifyingglass").foregroundStyle(Color(.quiet)).accessibilityHidden(true)
            TextField("Сервис, адрес или запрос", text: $query)
                .focused($isSearching)
                .textInputAutocapitalization(.never)
                .autocorrectionDisabled()
                .submitLabel(.go)
                .onSubmit(go)
                .accessibilityIdentifier("search")
            if !query.isEmpty {
                Button("Стереть", systemImage: "xmark.circle.fill") { query = "" }
                    .labelStyle(.iconOnly)
                    .foregroundStyle(Color(.quiet))
            }
        }
        .card()
    }

    private func go() {
        guard let page = Address.page(for: query) else { return }
        query = ""
        browser.open(page)
    }

    @ViewBuilder private var results: some View {
        VStack(alignment: .leading, spacing: 12) {
            if found.isEmpty {
                Text("В каталоге такого сервиса нет.").foregroundStyle(Color(.quiet))
            }
            ForEach(found) { ServiceRow(service: $0, clearing: $clearing, removing: $removing) }
            Button(action: go) {
                Label(Address.site(for: query) == nil ? "Искать в интернете" : "Открыть этот адрес",
                      systemImage: "arrow.up.right")
                    .frame(maxWidth: .infinity, alignment: .leading)
            }
            .card()
        }
    }

    @ViewBuilder private var favorites: some View {
        if !library.favorites.isEmpty {
            VStack(alignment: .leading, spacing: 12) {
                heading("Избранное")
                LazyVGrid(columns: [GridItem(.adaptive(minimum: 76), spacing: 12)], spacing: 18) {
                    ForEach(library.favorites) { service in
                        Button { browser.open(service) } label: {
                            VStack(spacing: 8) {
                                ServiceTile(service, size: 62)
                                Text(service.name).font(.caption).lineLimit(1).foregroundStyle(Color(.ink))
                            }
                            .frame(maxWidth: .infinity)
                        }
                        .buttonStyle(.plain)
                        .contextMenu {
                            Button("Левее", systemImage: "arrow.left") { library.moveFavorite(service, by: -1) }
                                .disabled(library.favorites.first == service)
                            Button("Правее", systemImage: "arrow.right") { library.moveFavorite(service, by: 1) }
                                .disabled(library.favorites.last == service)
                            ServiceMenu(service: service, clearing: $clearing, removing: $removing)
                        }
                    }
                }
            }
        }
    }

    /// What we have made ourselves stands apart from other people's sites.
    private var studio: some View {
        VStack(alignment: .leading, spacing: 14) {
            VStack(alignment: .leading, spacing: 2) {
                Text("Freedom Studio").font(.title3.bold()).accessibilityAddTraits(.isHeader)
                Text("Наши игры. Работают без интернета").font(.subheadline).opacity(0.85)
            }
            LazyVGrid(columns: [GridItem(.adaptive(minimum: 88), spacing: 10, alignment: .top)], spacing: 14) {
                ForEach(Game.all) { GameCard(game: $0) }
            }
        }
        .foregroundStyle(.white)
        .padding(16)
        .background(LinearGradient(colors: [Color(hex: "6D28D9"), Color(hex: "1D4ED8")], startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: .rect(cornerRadius: 22))
    }

    private var folders: some View {
        VStack(alignment: .leading, spacing: 12) {
            heading("Папки")
            LazyVGrid(columns: [GridItem(.adaptive(minimum: folderWidth), spacing: 12)], spacing: 12) {
                ForEach(library.folders) { folder in
                    NavigationLink(value: folder.name) { FolderCard(folder: folder) }
                        .buttonStyle(.plain)
                        .accessibilityIdentifier("folder-" + folder.name)
                }
            }
        }
    }

    private func heading(_ text: String) -> some View {
        Text(text).font(.title3.bold()).foregroundStyle(Color(.ink)).accessibilityAddTraits(.isHeader)
    }
}

/// The first icons of a folder, its name and how much is inside.
private struct FolderCard: View {
    let folder: Folder

    var body: some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(spacing: 6) { ForEach(folder.services.prefix(4)) { ServiceTile($0, size: 30) } }
            VStack(alignment: .leading, spacing: 2) {
                Text(folder.name).font(.headline).lineLimit(1).minimumScaleFactor(0.8).foregroundStyle(Color(.ink))
                Text("Сервисов: \(folder.services.count)").font(.caption).foregroundStyle(Color(.quiet))
            }
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(.rect)
        .card()
        .accessibilityElement(children: .combine)
    }
}

private struct FolderView: View {
    let name: String
    @Environment(Library.self) private var library
    @State private var clearing: Service?
    @State private var removing: Service?

    var body: some View {
        ScrollView {
            LazyVStack(spacing: 12) {
                let services = library.folders.first { $0.name == name }?.services ?? []
                if services.isEmpty { Text("Здесь пока пусто.").foregroundStyle(Color(.quiet)) }
                ForEach(services) { ServiceRow(service: $0, clearing: $clearing, removing: $removing) }
            }
            .padding(16)
            .frame(maxWidth: 900)
            .frame(maxWidth: .infinity)
        }
        .screen()
        .navigationTitle(name)
        .questions(clearing: $clearing, removing: $removing)
    }
}

private struct ServiceRow: View {
    let service: Service
    @Binding var clearing: Service?
    @Binding var removing: Service?
    @Environment(Browser.self) private var browser

    var body: some View {
        HStack(spacing: 14) {
            Button { browser.open(service) } label: {
                HStack(spacing: 14) {
                    ServiceTile(service)
                    VStack(alignment: .leading, spacing: 3) {
                        Text(service.name).font(.headline).foregroundStyle(Color(.ink))
                        Text(service.summary).font(.subheadline).foregroundStyle(Color(.quiet))
                        if service.status == .limited {
                            Text(service.status.title).font(.caption).foregroundStyle(Color(.caution))
                        }
                    }
                    Spacer(minLength: 0)
                }
                .contentShape(.rect)
            }
            .buttonStyle(.plain)
            .accessibilityIdentifier("open-" + service.id)
            Menu { ServiceMenu(service: service, clearing: $clearing, removing: $removing) } label: {
                Image(systemName: "ellipsis").frame(width: 40, height: 44).foregroundStyle(Color(.quiet))
            }
            .accessibilityLabel("Действия: \(service.name)")
        }
        .card()
    }
}

private struct ServiceMenu: View {
    let service: Service
    @Binding var clearing: Service?
    @Binding var removing: Service?
    @Environment(Library.self) private var library

    var body: some View {
        Button(library.isFavorite(service) ? "Убрать из избранного" : "В избранное",
               systemImage: library.isFavorite(service) ? "star.slash" : "star") { library.toggleFavorite(service) }
        Button("Выйти и очистить данные", systemImage: "rectangle.portrait.and.arrow.right", role: .destructive) {
            clearing = service
        }
        if let note = service.note { Section(note) {} }
        if service.category == Service.ownCategory {
            Button("Удалить сайт", systemImage: "trash", role: .destructive) { removing = service }
        }
    }
}

/// The questions before something that cannot be taken back.
private struct ServiceQuestions: ViewModifier {
    @Binding var clearing: Service?
    @Binding var removing: Service?
    @Environment(Browser.self) private var browser

    func body(content: Content) -> some View {
        content
            .confirmationDialog("Выйти из «\(clearing?.name ?? "")»?", isPresented: .init(
                get: { clearing != nil }, set: { if !$0 { clearing = nil } }), titleVisibility: .visible,
                presenting: clearing) { service in
                Button("Выйти и очистить", role: .destructive) { Task { await browser.clear(service) } }
            } message: { _ in
                Text("Вход и сохранённые данные этого сайта удалятся. Другие сервисы не изменятся.")
            }
            .confirmationDialog("Удалить «\(removing?.name ?? "")»?", isPresented: .init(
                get: { removing != nil }, set: { if !$0 { removing = nil } }), titleVisibility: .visible,
                presenting: removing) { service in
                Button("Удалить", role: .destructive) { Task { await browser.remove(service) } }
            } message: { _ in
                Text("Удалятся сам сайт из каталога, вход на нём и его история.")
            }
    }
}

private extension View {
    func questions(clearing: Binding<Service?>, removing: Binding<Service?>) -> some View {
        modifier(ServiceQuestions(clearing: clearing, removing: removing))
    }
}

struct ConnectionBanner: View {
    @Environment(Connection.self) private var connection

    var body: some View {
        if !connection.isOnline {
            line("Нет интернета", "wifi.slash", Color(.bad))
        } else if connection.route == .blocked {
            line("Сервер включён, но не настроен. Сайты не откроются.", "exclamationmark.triangle.fill", Color(.bad))
        } else if case .node = connection.route {
            switch connection.nodeState {
            case .works: line("Мой сервер работает", "checkmark.shield.fill", Color(.good))
            case .failed: line("Сервер не отвечает. Сайты не откроются.", "exclamationmark.triangle.fill", Color(.bad))
            case .checking, .unknown: line("Проверяю сервер", "shield", Color(.quiet))
            }
        }
    }

    private func line(_ text: String, _ icon: String, _ color: Color) -> some View {
        Label { Text(text).foregroundStyle(Color(.ink)) } icon: { Image(systemName: icon).foregroundStyle(color) }
            .font(.subheadline)
            .frame(maxWidth: .infinity, alignment: .leading)
            .card()
    }
}

struct AddSiteView: View {
    @Environment(Library.self) private var library
    @Environment(\.dismiss) private var dismiss
    @State private var address = ""
    @State private var name = ""

    var body: some View {
        NavigationStack {
            Form {
                Section {
                    TextField("Адрес, например site.com", text: $address)
                        .keyboardType(.URL).textInputAutocapitalization(.never).autocorrectionDisabled()
                    TextField("Название (не обязательно)", text: $name)
                } footer: {
                    Text(!address.isEmpty && Address.site(for: address) == nil
                         ? "Такой адрес не подойдёт. Проверьте, нет ли лишних пробелов."
                         : "У сайта будет свой отдельный вход.")
                }
            }
            .screen()
            .navigationTitle("Новый сайт")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) { Button("Отмена") { dismiss() } }
                ToolbarItem(placement: .confirmationAction) {
                    Button("Добавить") {
                        guard let url = Address.site(for: address) else { return }
                        _ = library.addOwn(name: name, url: url)
                        dismiss()
                    }
                    .disabled(Address.site(for: address) == nil)
                }
            }
        }
        .presentationDetents([.medium, .large])
    }
}
