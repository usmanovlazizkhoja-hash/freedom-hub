import XCTest

/// Walks through the app like a person and saves pictures of the screens.
final class ScreensTests: XCTestCase {
    private let app = XCUIApplication()

    override func setUp() { continueAfterFailure = false }

    private func picture(_ name: String) {
        let shot = XCUIScreen.main.screenshot()
        if let folder = ProcessInfo.processInfo.environment["HUB_SCREENS"] {
            try? shot.pngRepresentation.write(to: URL(filePath: folder).appending(path: name + ".png"))
        }
        let attachment = XCTAttachment(screenshot: shot)
        attachment.name = name
        attachment.lifetime = .keepAlways
        add(attachment)
    }

    override func tearDown() {
        guard let run = testRun, run.failureCount + run.unexpectedExceptionCount > 0 else { return }
        picture("failure-" + name.filter(\.isLetter))
        print(app.debugDescription)
    }

    func testTabsAndSignInsSurviveRestart() throws {
        guard let port = ProcessInfo.processInfo.environment["HUB_SITE_PORT"] else { throw XCTSkip("no test site") }
        app.launch()
        let search = app.textFields["search"]
        XCTAssertTrue(search.waitForExistence(timeout: 20))
        search.tap()
        search.typeText("site.hub-check.example.com:\(port)/visits\n")
        XCTAssertTrue(app.webViews.staticTexts["Visit 1 and 1"].waitForExistence(timeout: 30))
        sleep(3)
        app.terminate()
        app.launch()
        app.tabBars.buttons["Вкладки"].tap()
        let tab = app.buttons.matching(NSPredicate(format: "label CONTAINS 'site.hub-check'")).firstMatch
        XCTAssertTrue(tab.waitForExistence(timeout: 10))
        tab.tap()
        XCTAssertTrue(app.webViews.staticTexts["Visit 2 and 2"].waitForExistence(timeout: 30))
        app.buttons["browser-tabs"].tap()
        app.buttons["Закрыть все"].tap()
    }

    func testGames() {
        app.launch()
        let games = [("chay", "Открыть чайхану"), ("karavan", "Новый поход"), ("silk", "Играть"), ("babushka", "Играть одному"),
                     ("enot", "Играть"), ("cover", "Играть"), ("normal", "Играть")]
        for (id, start) in games {
            let card = app.buttons["open-" + id]
            XCTAssertTrue(card.waitForExistence(timeout: 20))
            card.tap()
            // The silk factory says "Продолжить" when another test has left it with a saved game.
            let play = app.webViews.buttons.matching(NSPredicate(format: "label IN %@", [start, "Продолжить"])).firstMatch
            XCTAssertTrue(play.waitForExistence(timeout: 120))
            play.tap()
            _ = play.waitForNonExistence(timeout: 5) // the caravan keeps its button under the next window
            sleep(3)
            picture("8-game-\(id)")
            app.buttons["close-game"].tap()
            XCTAssertTrue(card.waitForExistence(timeout: 10))
        }
    }

    func testMainPath() {
        app.launch()
        XCTAssertTrue(app.textFields["search"].waitForExistence(timeout: 20))
        sleep(15) // icons
        picture("1-home")

        let search = app.textFields["search"]
        search.tap()
        search.typeText("example.com\n")
        XCTAssertTrue(app.webViews.staticTexts["Learn more"].waitForExistence(timeout: 40))
        picture("2-browser")

        app.buttons["browser-tabs"].tap()
        XCTAssertTrue(app.buttons["Закрыть все"].waitForExistence(timeout: 10))
        picture("3-tabs")

        app.tabBars.buttons["История"].tap()
        let visit = app.descendants(matching: .any).matching(NSPredicate(format: "label CONTAINS 'Example Domain'"))
        XCTAssertTrue(visit.firstMatch.waitForExistence(timeout: 10))
        app.tabBars.buttons["Загрузки"].tap()
        XCTAssertTrue(app.staticTexts["Загрузок пока нет"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Настройки"].tap()
        XCTAssertTrue(app.staticTexts["Мой сервер"].waitForExistence(timeout: 10))
        picture("4-settings")

        app.tabBars.buttons["Главная"].tap()
        app.swipeUp()
        picture("1-home-folders")
        for _ in 0..<3 where !app.buttons["folder-Новости"].isHittable { app.swipeUp(velocity: .slow) }
        app.buttons["folder-Новости"].tap()
        XCTAssertTrue(app.buttons["open-gazeta"].waitForExistence(timeout: 10))
        sleep(2)
        picture("1-folder")
        app.navigationBars.buttons.firstMatch.tap()
        for _ in 0..<3 where !app.buttons["folder-Популярное"].isHittable { app.swipeDown(velocity: .slow) }
        app.buttons["folder-Популярное"].tap()
        XCTAssertTrue(app.buttons["open-instagram"].waitForExistence(timeout: 10))
        for (index, id) in ["instagram", "facebook", "whatsapp"].enumerated() {
            app.buttons["open-" + id].tap()
            XCTAssertTrue(app.webViews.firstMatch.waitForExistence(timeout: 20))
            sleep(12)
            picture("\(index + 5)-\(id)")
            let next = app.webViews.buttons["Continue to WhatsApp Web"]
            if id == "whatsapp", next.exists {
                next.tap()
                sleep(15)
                picture("8-whatsapp-code")
            }
            app.buttons["browser-home"].tap()
        }
    }

    /// From the code to a page that goes through the person's own server.
    func testServerCode() throws {
        let values = ProcessInfo.processInfo.environment
        guard let port = values["HUB_NODE_TLS_PORT"], let user = values["HUB_NODE_USER"],
              let key = values["HUB_NODE_KEY"] else { throw XCTSkip("no test node") }
        app.launch()
        XCTAssertTrue(app.textFields["search"].waitForExistence(timeout: 20))
        XCUIDevice.shared.system.open(URL(string: "freedomhub://server?host=127.0.0.1&port=\(port)&user=\(user)&key=\(key)")!)
        let open = XCUIApplication(bundleIdentifier: "com.apple.springboard").buttons["Open"]
        if open.waitForExistence(timeout: 5) { open.tap() }
        let connect = app.buttons["Подключить"]
        XCTAssertTrue(connect.waitForExistence(timeout: 20))
        sleep(1)
        picture("9-server-offer")
        connect.tap()
        XCTAssertTrue(app.staticTexts["Сервер подключён"].waitForExistence(timeout: 30))
        picture("10-server-connected")
        app.buttons["Закрыть Freedom Hub"].tap()
        XCTAssertTrue(app.wait(for: .notRunning, timeout: 10))

        app.launch()
        XCTAssertTrue(app.staticTexts["Мой сервер работает"].waitForExistence(timeout: 30))
        let search = app.textFields["search"]
        search.tap()
        search.typeText("example.com\n")
        XCTAssertTrue(app.webViews.staticTexts["Learn more"].waitForExistence(timeout: 40))
        XCTAssertTrue(app.buttons.matching(NSPredicate(format: "label CONTAINS 'Через мой сервер'")).firstMatch.exists)
        picture("11-through-server")
        app.buttons["browser-tabs"].tap()
        app.buttons["Закрыть все"].tap()

        app.tabBars.buttons["Настройки"].tap()
        app.staticTexts["Мой сервер"].tap()
        let on = app.switches["Открывать сайты через сервер"]
        XCTAssertTrue(on.waitForExistence(timeout: 10))
        picture("12-server-settings")
        on.switches.firstMatch.tap()
        XCTAssertTrue(app.buttons["Закрыть Freedom Hub"].waitForExistence(timeout: 10))
    }
}
