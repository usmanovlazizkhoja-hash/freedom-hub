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
        guard let run = testRun, !run.hasSucceeded else { return }
        picture("failure")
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

    func testMainPath() {
        app.launch()
        XCTAssertTrue(app.buttons["open-instagram"].waitForExistence(timeout: 20))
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
        XCTAssertTrue(app.staticTexts["Сетевой узел"].waitForExistence(timeout: 10))
        picture("4-settings")

        app.tabBars.buttons["Главная"].tap()
        for (index, id) in ["instagram", "facebook", "whatsapp"].enumerated() {
            app.buttons["open-" + id].tap()
            XCTAssertTrue(app.webViews.firstMatch.waitForExistence(timeout: 20))
            sleep(12)
            picture("\(index + 5)-\(id)")
            app.buttons["browser-home"].tap()
        }
    }
}
