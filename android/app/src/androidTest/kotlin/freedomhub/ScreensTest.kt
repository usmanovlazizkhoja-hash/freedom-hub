package freedomhub

import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

/** Walks through the app like a person and saves pictures of the screens. */
@RunWith(AndroidJUnit4::class)
class ScreensTest {
    private val runner = InstrumentationRegistry.getInstrumentation()
    private val device = UiDevice.getInstance(runner)
    private val app = runner.targetContext.packageName
    private val screens = File("/sdcard/Pictures/hub")

    private fun find(what: BySelector, seconds: Long = 40): UiObject2 =
        device.wait(Until.findObject(what), seconds * 1000) ?: run {
            picture("failure")
            throw AssertionError("not on the screen: $what")
        }

    private fun picture(name: String) {
        device.executeShellCommand("mkdir -p $screens")
        device.executeShellCommand("screencap -p $screens/$name.png")
    }

    @Before fun open() {
        Configurator.getInstance().waitForIdleTimeout = 1000 // a site that moves is never idle
        device.setOrientationNatural()
        device.pressHome()
        // The home screen of a slow phone may come up after the app and cover it.
        for (attempt in 1..3) {
            runner.targetContext.run {
                startActivity(packageManager.getLaunchIntentForPackage(app)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
            }
            if (device.wait(Until.hasObject(By.res("search")), 20_000)) break
        }
        find(By.res("search"))
    }

    @Test fun games() {
        val games = mapOf("chay" to "Открыть чайхану", "karavan" to "Новый поход", "silk" to "Играть", "babushka" to "Играть одному",
            "enot" to "Играть", "cover" to "Играть", "normal" to "Играть")
        for ((id, start) in games) {
            find(By.res("open-$id")).click()
            find(By.text(start), 150).click() // a virtual phone has no graphics card and draws games slowly
            Thread.sleep(3000)
            picture("13-game-$id")
            if (id == "silk") {
                device.pressBack() // back to the title of the game, then out of it
                find(By.text("Продолжить"), 150)
                device.pressBack()
            } else find(By.res("close-game")).click()
            find(By.res("open-$id"))
        }
    }

    @Test fun mainPath() {
        Thread.sleep(15_000) // icons
        picture("1-home")
        find(By.res("search")).click()
        find(By.res("search")).text = "example.com"
        device.pressEnter()
        find(By.textContains("Example Domain"))
        Thread.sleep(1500)
        picture("2-browser")
        find(By.res("browser-tabs")).click()
        find(By.text("Закрыть все"))
        Thread.sleep(800)
        picture("3-tabs")
        find(By.text("История")).click()
        find(By.textContains("example.com"))
        find(By.text("Загрузки")).click()
        find(By.text("Загрузок пока нет"))
        find(By.text("Настройки")).click()
        find(By.text("Мой сервер"))
        picture("4-settings")
        find(By.text("Мой сервер")).click()
        find(By.text("Вписать вручную"))
        picture("5-server")
        device.pressBack()
        find(By.text("Главная")).click()
        device.run { swipe(displayWidth / 2, displayHeight * 3 / 4, displayWidth / 2, displayHeight / 4, 30) }
        Thread.sleep(1000)
        picture("1-home-folders")
        find(By.res("folder-Новости")).click()
        find(By.res("open-gazeta"))
        Thread.sleep(3000)
        picture("1-folder")
        device.pressBack()
        find(By.res("folder-Популярное")).click()
        for ((index, id) in listOf("instagram", "facebook", "whatsapp").withIndex()) {
            find(By.res("open-$id"), 5).click()
            find(By.res("browser-home"))
            Thread.sleep(15_000)
            picture("${index + 6}-$id")
            find(By.res("browser-home")).click()
            find(By.res("open-$id"))
        }
        find(By.text("Вкладки")).click()
        find(By.text("Закрыть все")).click()
        assertNotNull(find(By.text("Вкладок пока нет")))
    }

    /** What the biggest sites answer to an address of a data centre: this test runs in one. Only pictures. */
    @Test fun sitesFromDataCentre() {
        for (site in listOf("www.tiktok.com", "www.tiktok.com/@nasa", "www.instagram.com/nasa/", "m.youtube.com")) {
            find(By.res("search")).click()
            find(By.res("search")).text = site
            device.pressEnter()
            find(By.res("browser-home"))
            Thread.sleep(25_000)
            picture("site-" + site.filter(Char::isLetterOrDigit))
            find(By.res("browser-home")).click()
        }
    }

    /** From the code of a server to the question about it and back to direct pages. */
    @Test fun serverCode() {
        val key = InstrumentationRegistry.getArguments().getString("hubKey")
        assumeTrue("no test node", key != null)
        fun offer(key: String?) = runner.targetContext.startActivity(Intent(Intent.ACTION_VIEW,
            Uri.parse("freedomhub://server?host=10.0.2.2&port=18443&user=ci&key=$key")).setPackage(app).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        offer("wrong")
        find(By.text("Подключить")).click()
        find(By.text("Сервер пока не отвечает"))
        picture("9-server-silent")
        find(By.text("Отмена")).click()
        offer(key)
        find(By.text("Подключить сервер?"))
        picture("10-server-offer")
        find(By.text("Подключить")).click()
        find(By.text("Сервер подключён"))
        picture("11-server-connected")
        // The restart would end this test too, so the server is switched off again.
        find(By.text("Позже")).click()
        find(By.text("Настройки")).click()
        find(By.text("Мой сервер")).click()
        find(By.text("Перезапустить"))
        picture("12-server-settings")
        find(By.text("Открывать сайты через сервер")).click()
        assertTrue(device.wait(Until.gone(By.text("Перезапустить")), 10_000))
    }
}
