import SwiftUI

struct SettingsView: View {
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
                    NavigationLink { NodeView() } label: { LabeledContent("Сетевой узел", value: node) }
                } header: { Text("Соединение") } footer: {
                    Text("Сейчас узел нужен только для испытаний. Без него сайты открываются напрямую, как в Safari.")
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
                    Text("Freedom Hub самостоятельное приложение. Оно не связано с Instagram, Facebook, YouTube и другими сервисами из каталога. Значки приложение берёт с самих сайтов, они принадлежат их владельцам.")
                }
                .listRowBackground(Color(.surface))
            }
            .screen()
            .navigationTitle("Настройки")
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

private struct NodeView: View {
    @Environment(Connection.self) private var connection
    @State private var enabled = false
    @State private var address = NodeAddress()
    @State private var port = ""
    @State private var key = ""
    @State private var saveFailed = false
    @State private var loaded = false

    private var filled: NodeAddress {
        var address = address
        address.host = address.host.trimmingCharacters(in: .whitespaces)
        address.user = address.user.trimmingCharacters(in: .whitespaces)
        address.port = Int(port) ?? 0
        return address
    }

    private var canSave: Bool { !enabled || (filled.isComplete && !key.isEmpty) }

    var body: some View {
        Form {
            Section {
                Toggle("Открывать сайты через узел", isOn: $enabled)
            } footer: {
                Text("Если узел не отвечает, сайты не откроются. Приложение не перейдёт на прямое соединение само. Видеозвонки на сайтах с узлом не работают: они раскрыли бы ваш настоящий адрес.")
            }
            .listRowBackground(Color(.surface))
            Section("Данные узла") {
                TextField("Адрес", text: $address.host).keyboardType(.URL)
                TextField("Порт", text: $port).keyboardType(.numberPad)
                TextField("Имя", text: $address.user)
                SecureField("Ключ", text: $key)
                Toggle("Шифровать связь с узлом", isOn: $address.encrypted)
            }
            .textInputAutocapitalization(.never).autocorrectionDisabled()
            .listRowBackground(Color(.surface))
            Section {
                Button("Сохранить") {
                    saveFailed = !connection.save(enabled: enabled, address: filled,
                                                  key: key.trimmingCharacters(in: .whitespaces))
                }
                .disabled(!canSave)
                if case .node = connection.route {
                    Button("Проверить узел") { Task { await connection.check() } }
                        .disabled(connection.nodeState == .checking)
                }
            } footer: {
                if saveFailed {
                    Text("iPhone не дал сохранить ключ. Попробуйте ещё раз.").foregroundStyle(Color(.bad))
                } else if connection.needsRestart {
                    Text("Сохранено. Чтобы изменения сработали, закройте Freedom Hub полностью и откройте снова.")
                        .foregroundStyle(Color(.caution))
                }
            }
            .listRowBackground(Color(.surface))
        }
        .screen()
        .navigationTitle("Сетевой узел")
        .onAppear {
            guard !loaded else { return }
            loaded = true
            enabled = connection.enabled
            address = connection.address
            port = String(connection.address.port)
            key = connection.key
        }
    }
}
