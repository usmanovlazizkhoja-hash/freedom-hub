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

    func testMainPath() {
        app.launch()
        XCTAssertTrue(app.buttons["open-instagram"].waitForExistence(timeout: 20))
        picture("1-home")

        let search = app.textFields["search"]
        search.tap()
        search.typeText("example.com\n")
        XCTAssertTrue(app.staticTexts["Example Domain"].waitForExistence(timeout: 40))
        picture("2-browser")

        app.buttons["Вкладки"].firstMatch.tap()
        XCTAssertTrue(app.buttons["Закрыть все"].waitForExistence(timeout: 10))
        picture("3-tabs")

        app.tabBars.buttons["История"].tap()
        XCTAssertTrue(app.staticTexts["Example Domain"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Загрузки"].tap()
        XCTAssertTrue(app.staticTexts["Загрузок пока нет"].waitForExistence(timeout: 10))
        app.tabBars.buttons["Настройки"].tap()
        XCTAssertTrue(app.staticTexts["Сетевой узел"].waitForExistence(timeout: 10))
        picture("4-settings")

        app.tabBars.buttons["Главная"].tap()
        app.buttons["open-instagram"].tap()
        XCTAssertTrue(app.webViews.firstMatch.waitForExistence(timeout: 20))
        sleep(12)
        picture("5-instagram")
    }
}
