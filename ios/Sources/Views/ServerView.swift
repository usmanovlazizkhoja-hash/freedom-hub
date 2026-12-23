import SwiftUI

/// Settings of the person's own server.
struct ServerView: View {
    @Environment(Connection.self) private var connection
    @State private var pasteFailed = false
    @State private var saveFailed = false

    private var isSet: Bool { connection.address.isComplete && !connection.key.isEmpty }

    var body: some View {
        Form {
            Section {
                if isSet {
                    LabeledContent("Адрес", value: connection.address.host)
                    Toggle("Открывать сайты через сервер", isOn: Binding(
                        get: { connection.enabled },
                        set: { saveFailed = !connection.save(enabled: $0, address: connection.address, key: connection.key) }))
                    if case .node = connection.route, !connection.needsRestart {
                        Button("Проверить сервер") { Task { await connection.check() } }
                            .disabled(connection.nodeState == .checking)
                    }
                }
                Button(isSet ? "Вставить другой код" : "Вставить код") {
                    connection.offered = UIPasteboard.general.string.flatMap(ServerCode.init)
                    pasteFailed = connection.offered == nil
                }
            } footer: {
                VStack(alignment: .leading, spacing: 8) {
                    if pasteFailed {
                        Text("В буфере нет кода сервера. Скопируйте его целиком: он начинается с freedomhub://")
                            .foregroundStyle(Color(.bad))
                    }
                    if saveFailed { SaveFailed() }
                    Text(isSet
                        ? "Пока сервер включён, сайты открываются только через него. Если он не ответит, приложение не перейдёт на прямое соединение само. Видеозвонки на сайтах при этом не работают: они раскрыли бы ваш настоящий адрес."
                        : "Свой сервер в другой стране открывает сайты, закрытые в вашей сети. Код подключения даёт страница «Мой сервер»: наведите на неё камеру или скопируйте код и вставьте его здесь.")
                }
            }
            .listRowBackground(Color(.surface))
            if connection.needsRestart {
                Section { CloseButton() } footer: {
                    Text("Сохранено. Изменения сработают, когда вы закроете Freedom Hub и откроете снова.")
                        .foregroundStyle(Color(.caution))
                }
                .listRowBackground(Color(.surface))
            }
            Section {
                NavigationLink("Вписать вручную") { ServerDetailsView() }
            }
            .listRowBackground(Color(.surface))
        }
        .screen()
        .navigationTitle("Мой сервер")
    }
}

private struct SaveFailed: View {
    var body: some View {
        Text("iPhone не дал сохранить ключ. Попробуйте ещё раз.").foregroundStyle(Color(.bad))
    }
}

/// The route is chosen when the app starts, and iOS lets an app only close itself, not start again.
private struct CloseButton: View {
    @Environment(Library.self) private var library

    var body: some View {
        Button("Закрыть Freedom Hub") {
            library.flush()
            exit(0)
        }
    }
}

/// Asks before a server from a link or a code is used: its owner sees which sites are opened.
struct ConnectView: View {
    let code: ServerCode
    @Environment(Connection.self) private var connection
    @Environment(Library.self) private var library
    @Environment(\.dismiss) private var dismiss
    @State private var step = Step.asking

    private enum Step { case asking, checking, failed, notSaved, connected }

    var body: some View {
        VStack(spacing: 16) {
            Image(systemName: step == .connected ? "checkmark.shield.fill" : "shield.fill")
                .font(.system(size: 48))
                .foregroundStyle(step == .connected ? Color(.good) : Color.accentColor)
                .accessibilityHidden(true)
            Text(title).font(.title2.bold())
            Text(text).foregroundStyle(Color(.quiet))
            Spacer(minLength: 0)
            if step == .connected {
                Button {
                    library.flush()
                    exit(0)
                } label: { Text("Закрыть Freedom Hub").frame(maxWidth: .infinity) }
                    .buttonStyle(.borderedProminent)
                Button("Позже") { dismiss() }
            } else {
                Button {
                    step = .checking
                    Task {
                        switch await connection.connect(code) {
                        case .connected: step = .connected
                        case .silent: step = .failed
                        case .notSaved: step = .notSaved
                        }
                    }
                } label: {
                    HStack(spacing: 8) {
                        if step == .checking { ProgressView() }
                        Text(step == .checking ? "Проверяю" : step == .asking ? "Подключить" : "Попробовать ещё раз")
                    }
                    .frame(maxWidth: .infinity)
                }
                .buttonStyle(.borderedProminent)
                .disabled(step == .checking)
                Button("Отмена") { dismiss() }
            }
        }
        .controlSize(.large)
        .multilineTextAlignment(.center)
        .padding(24)
        .padding(.top, 12)
        .frame(maxWidth: 480)
        .presentationDetents([.medium, .large])
        .presentationBackground(Color(.surface))
    }

    private var title: String {
        switch step {
        case .asking, .checking: "Подключить сервер?"
        case .failed: "Сервер пока не отвечает"
        case .notSaved: "Не удалось сохранить ключ"
        case .connected: "Сервер подключён"
        }
    }

    private var text: String {
        switch step {
        case .asking, .checking:
            "Адрес: \(code.address.host)\n\nВсе сайты будут открываться через него. Подключайте только свой сервер: его владелец видит, какие сайты вы открываете."
        case .failed:
            "Новому серверу нужно примерно 10 минут, чтобы всё установить. Проверьте интернет и попробуйте ещё раз. Пока ничего не изменилось."
        case .notSaved:
            "Сервер отвечает, но iPhone не дал сохранить ключ. Разблокируйте телефон и попробуйте ещё раз."
        case .connected:
            "Закройте Freedom Hub и откройте его снова. После этого сайты пойдут через сервер."
        }
    }
}

private struct ServerDetailsView: View {
    @Environment(Connection.self) private var connection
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

    var body: some View {
        Form {
            Section {
                TextField("Адрес", text: $address.host).keyboardType(.URL)
                TextField("Порт", text: $port).keyboardType(.numberPad)
                TextField("Имя", text: $address.user)
                SecureField("Ключ", text: $key)
                Toggle("Шифровать связь с сервером", isOn: $address.encrypted)
            }
            .textInputAutocapitalization(.never).autocorrectionDisabled()
            .listRowBackground(Color(.surface))
            Section {
                Button("Сохранить и включить") {
                    saveFailed = !connection.save(enabled: true, address: filled,
                                                  key: key.trimmingCharacters(in: .whitespaces))
                }
                .disabled(!filled.isComplete || key.isEmpty)
                if connection.needsRestart { CloseButton() }
            } footer: {
                if saveFailed { SaveFailed() } else if connection.needsRestart {
                    Text("Сохранено. Закройте Freedom Hub и откройте снова.").foregroundStyle(Color(.caution))
                }
            }
            .listRowBackground(Color(.surface))
        }
        .screen()
        .navigationTitle("Вручную")
        .onAppear {
            guard !loaded else { return }
            loaded = true
            address = connection.address
            port = String(connection.address.port)
            key = connection.key
        }
    }
}
