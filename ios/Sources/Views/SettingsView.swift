import SwiftUI

struct SettingsView: View {
    @Binding var showsServer: Bool
    @Environment(Browser.self) private var browser
    @Environment(Library.self) private var library
    @Environment(Connection.self) private var connection
    @AppStorage("theme") private var theme = Theme.dark
    @State private var isClearing = false

    var body: some View {
        NavigationStack {
            Form {
                Section("Вид") {
                    Picker("Тема", selection: $theme) { ForEach(Theme.allCases) { Text($0.title).tag($0) } }
                }
                .listRowBackground(Color(.surface))
                Section {
                    LabeledContent("Интернет", value: connection.isOnline ? "Есть" : "Нет")
                    NavigationLink { ServerView() } label: { LabeledContent("Мой сервер", value: node) }
                } header: { Text("Соединение") } footer: {
                    Text(connection.route == .direct
                        ? "Сайты открываются напрямую. Если какой-то закрыт в вашей сети, подключите свой сервер."
                        : "Сайты открываются через ваш сервер.")
                }
                .listRowBackground(Color(.surface))
                Section {
                    Label("Пароли и переписку видят только вы и сам сайт", systemImage: "lock.fill")
                    Label("У каждого сервиса отдельный вход", systemImage: "person.2.fill")
                    Label("История и файлы хранятся только на этом iPhone", systemImage: "iphone")
                    Button("Очистить всё", role: .destructive) { isClearing = true }
                } header: { Text("Приватность") } footer: {
                    if library.saveFailed {
                        Text("Не удалось сохранить изменения. Проверьте, есть ли на iPhone свободное место.")
                            .foregroundStyle(Color(.bad))
                    }
                }
                .listRowBackground(Color(.surface))
                Section {
                    LabeledContent("Версия", value: Bundle.main
                        .object(forInfoDictionaryKey: "CFBundleShortVersionString") as? String ?? "")
                } footer: {
                    Text("Freedom Hub самостоятельное приложение. Оно не связано с Instagram, Facebook, YouTube и другими сервисами из каталога. Значки приложение берёт с самих сайтов и из App Store, они принадлежат их владельцам.")
                }
                .listRowBackground(Color(.surface))
            }
            .screen()
            .navigationTitle("Настройки")
            .navigationDestination(isPresented: $showsServer) { ServerView() }
            .confirmationDialog("Очистить всё?", isPresented: $isClearing, titleVisibility: .visible) {
                Button("Очистить", role: .destructive) { Task { await browser.clearEverything() } }
            } message: {
                Text("Вы выйдете из всех сервисов, вкладки закроются, история удалится. Избранное и загрузки останутся.")
            }
        }
    }

    private var node: String {
        switch connection.route {
        case .direct: "Выключен"
        case .blocked: "Не настроен"
        case .node:
            switch connection.nodeState {
            case .works: "Работает"
            case .failed: "Не отвечает"
            case .checking, .unknown: "Проверяю"
            }
        }
    }
}
