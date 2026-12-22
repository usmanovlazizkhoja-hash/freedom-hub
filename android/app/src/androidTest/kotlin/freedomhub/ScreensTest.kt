package freedomhub

import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.assertNotNull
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
        device.setOrientationNatural()
        device.pressHome()
        runner.targetContext.run {
            startActivity(packageManager.getLaunchIntentForPackage(app)!!.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK or Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        find(By.res("search"))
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
        find(By.text("Сетевой узел"))
        picture("4-settings")
        find(By.text("Сетевой узел")).click()
        find(By.text("Сохранить"))
        picture("5-node")
        device.pressBack()
        find(By.text("Главная")).click()
        for ((index, id) in listOf("instagram", "facebook", "whatsapp").withIndex()) {
            find(By.res("open-$id"), 5).let { it.click() }
            find(By.res("browser-home"))
            Thread.sleep(15_000)
            picture("${index + 6}-$id")
            find(By.res("browser-home")).click()
            find(By.res("search"))
        }
        find(By.text("Вкладки")).click()
        find(By.text("Закрыть все")).click()
        assertNotNull(find(By.text("Вкладок пока нет")))
    }
}
