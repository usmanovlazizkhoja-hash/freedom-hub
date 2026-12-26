package freedomhub

import freedomhub.core.Address
import freedomhub.core.Browser
import freedomhub.core.ChunkedStream
import freedomhub.core.Downloads
import freedomhub.core.ExactStream
import freedomhub.core.Http
import freedomhub.core.Icons
import freedomhub.core.Library
import freedomhub.core.LinkPolicy
import freedomhub.core.LinkPolicy.Decision
import freedomhub.core.NodeAddress
import freedomhub.core.Route
import freedomhub.core.ServerCode
import freedomhub.core.SavedTab
import freedomhub.core.Service
import freedomhub.core.Tab
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

class CoreTest {
    @get:Rule val folder = TemporaryFolder()

    private val catalog = File("src/main/assets/catalog.json").readText()
    private val file by lazy { File(folder.root, "data/library.json") }
    private fun library() = Library(Service.catalog(catalog), file)

    @Test fun catalogIsValidAndTheSameAsOnIPhone() {
        assertEquals(File("../../ios/Sources/Resources/catalog.json").readText(), catalog)
        for (name in listOf("enot", "cover", "normal")) {
            val game = File("src/main/assets/$name.html").readText()
            assertEquals(File("../../ios/Sources/Resources/$name.html").readText(), game)
            assertTrue("default-src 'none'" in game)
        }
        val games = File("../../games").listFiles { it: File -> it.isDirectory }!!
        assertEquals(setOf("chay", "karavan", "silk", "babushka"), games.map { it.name }.toSet())
        for (game in games) assertTrue(game.name, "default-src 'none'" in File(game, "index.html").readText())
        val services = Service.catalog(catalog)
        assertTrue(services.size > 10)
        val folders = library().folders
        assertEquals("Популярное", folders.first().name)
        assertEquals(services.toSet(), folders.drop(1).flatMap { it.services }.toSet())
        assertTrue(folders.all { it.services.size >= 3 } && folders.first().services.all { it.popular })
        assertEquals("Мои сайты", library().apply { addOwn("", "https://example.com/") }.folders.last().name)
        assertEquals(services.size + 1, (services.map { it.storeID } + Service.web.storeID).toSet().size)
        for (service in services) {
            assertTrue(service.id, service.url.startsWith("https://") && service.owns(service.url) && service.isKnown)
        }
    }

    @Test fun addresses() {
        assertEquals("https://example.com", Address.site(" example.com "))
        assertEquals("https://example.com/a?b=1", Address.site("http://Example.com:80/a?b=1"))
        assertEquals("https://example.com:8443/", Address.site("example.com:8443/"))
        // A look-alike name with Cyrillic letters must be visible as such.
        assertEquals("xn--pple-43d.com", Address.displayHost(Address.site("https://\u0430pple.com")!!))
        for (bad in listOf("", "привет мир", "слово", "javascript:alert(1)", "file:///etc/passwd", "a@b.com", "site..com", ".com",
            "https://instagram.com\\@evil.org")) {
            assertNull(bad, Address.site(bad))
        }
        assertEquals("https://duckduckgo.com/?q=c%2B%2B%20%26%20go", Address.page("c++ & go"))
        assertEquals("evil.org", Address.host("https://instagram.com@evil.org/"))
        assertEquals("[::1]", Address.host("https://[::1]:9/x"))
        assertEquals(9, Address.port("https://[::1]:9/x"))
    }

    @Test fun serviceIsFoundByAddressWithoutFalseMatches() {
        val library = library()
        assertEquals("instagram", library.serviceFor("https://www.instagram.com/p/1").id)
        assertEquals("web", library.serviceFor("https://notinstagram.com").id)
        assertEquals("web", library.serviceFor("https://instagram.com.evil.org").id)
    }

    @Test fun linkPolicy() {
        fun check(expected: Decision, url: String, main: Boolean = true, tapped: Boolean = true) =
            assertEquals(url, expected, LinkPolicy.decide(url, main, tapped))
        check(Decision.Open, "https://a.b")
        check(Decision.Secure, "http://a.b")
        check(Decision.AskToLeave, "intent://a#Intent;end")
        check(Decision.Ignore, "intent://a#Intent;end", tapped = false)
        check(Decision.Ignore, "intent://a#Intent;end", main = false)
        for (url in listOf("file:///a", "content://a", "JavaScript:alert(1)", "data:text/html,x")) check(Decision.Ignore, url)
        for (url in listOf("https://apps.apple.com/app/id1", "https://play.google.com/store/apps/details?id=a", "market://details?id=a"))
            assertTrue(url, LinkPolicy.isStore(url))
        for (url in listOf("https://www.apple.com/", "https://play.google.com/books", "https://apps.apple.com.evil.org/"))
            assertFalse(url, LinkPolicy.isStore(url))
    }

    @Test fun libraryIsSavedAndSearched() {
        val first = library()
        val own = first.addOwn("  ", "https://www.news.example/")
        assertEquals("news.example", own.name)
        first.toggleFavorite(own)
        first.moveFavorite(own, -1)
        first.record("One", "https://news.example/1", own, 1)
        first.record("One again", "https://news.example/1", own, 2)
        first.saveTabs(listOf(SavedTab(own.id, "https://news.example/1")))
        val second = library()
        assertEquals(own, second.service(own.id))
        assertEquals(own.id, second.favorites[second.favorites.size - 2].id)
        assertEquals(listOf("One again"), second.history.map { it.title })
        assertEquals(1, second.savedTabs.size)
        assertFalse(second.saveFailed)
        second.removeOwn(own)
        assertTrue(library().run { history.isEmpty() && service(own.id) == null })
        assertEquals(listOf("youtube"), second.services.filter { it.matches(" YOUTU ") }.map { it.id })
    }

    @Test fun updateOffersTikTokOnce() {
        file.parentFile!!.mkdirs()
        // The file as version 0.3.0 wrote it.
        file.writeText("""{"favorites":["instagram","facebook","youtube","telegram"],"own":[],"history":[],"tabs":[]}""")
        val updated = library()
        assertEquals(listOf("instagram", "facebook", "youtube", "tiktok", "telegram"), updated.favorites.map { it.id })
        updated.toggleFavorite(updated.service("tiktok")!!)
        assertFalse(library().favorites.any { it.id == "tiktok" })
    }

    @Test fun historyHasALimit() {
        val library = library()
        repeat(Library.HISTORY_LIMIT + 5) { library.record("", "https://a.example/$it", Service.web) }
        assertEquals(Library.HISTORY_LIMIT, library.history.size)
    }

    @Test fun damagedLibraryIsKeptAside() {
        file.parentFile!!.mkdirs()
        file.writeText("{broken")
        assertEquals(5, library().favorites.size)
        assertEquals("{broken", File(file.parentFile, "library-damaged.json").readText())
    }

    @Test fun unfinishedNodeSettingsBlockEverything() {
        val node = NodeAddress("node.example", 8443, "anna")
        assertEquals(Route.Direct, Route.resolve(false, node, "k"))
        assertEquals(Route.Node(node, "k"), Route.resolve(true, node, "k"))
        for (bad in listOf(node.copy(host = ""), node.copy(host = "a b"), node.copy(host = "https://a"), node.copy(port = 0), node.copy(user = ""))) {
            assertEquals(Route.Blocked, Route.resolve(true, bad, "k"))
        }
        assertEquals(Route.Blocked, Route.resolve(true, node, ""))
        assertFalse("the key must not get into logs", Route.Node(node, "secret").toString().contains("secret"))
    }

    @Test fun downloadNames() {
        assertEquals("_.._etc_passwd", Downloads.safeName("/../etc/passwd"))
        assertEquals("Файл", Downloads.safeName(".. "))
        assertTrue(Downloads.safeName("я".repeat(300) + ".pdf").run { endsWith(".pdf") && toByteArray().size < 255 })
        assertEquals("отчёт 1.pdf", Downloads.fileName("attachment; filename=\"x.pdf\"; filename*=UTF-8''%D0%BE%D1%82%D1%87%D1%91%D1%82%201.pdf", "", null))
        assertEquals("_report.bin", Downloads.fileName("attachment; filename=\"../report.bin\"", "https://a.b/c", null))
        assertEquals("c.zip", Downloads.fileName(null, "https://a.b/d/c.zip?x=/y", null))
    }

    @Test fun iconsAreFoundInThePage() {
        val html = """
            <LINK rel="shortcut icon" href="/small.ico"><link rel='mask-icon' href='/mask.png'>
            <link sizes="192x192" href="//cdn.example/big.png?a=1&amp;b=2" rel="icon"><link rel=apple-touch-icon href=touch.png>
            <link rel="icon" type="image/svg+xml" href="/x.svg"><link rel="stylesheet" href="/icon.css"><link rel=icon href="http://a.b/c.png">"""
        assertEquals(listOf("https://cdn.example/big.png?a=1&b=2", "https://site.example/a/touch.png", "https://site.example/small.ico",
            "https://site.example/apple-touch-icon.png", "https://site.example/favicon.ico"), Icons.candidates(html, "https://site.example/a/b"))
    }

    @Test fun serverCode() {
        val code = ServerCode.parse(" freedomhub://server?host=5.75.200.10&port=443&user=me&key=a-b_c\n")!!
        assertEquals(NodeAddress("5.75.200.10", 443, "me", encrypted = true), code.address)
        assertEquals("a-b_c", code.key)
        for (bad in listOf("", "hello world", "https://server?host=1.1.1.1&port=443&user=me&key=k",
            "freedomhub://server?host=1.1.1.1&port=443&user=me", "freedomhub://server?host=&port=443&user=me&key=k",
            "freedomhub://server?host=1.1.1.1/x&port=443&user=me&key=k", "freedomhub://server?host=1.1.1.1&port=0&user=me&key=k",
            "freedomhub://other?host=1.1.1.1&port=443&user=me&key=k", "freedomhub:server")) assertNull(bad, ServerCode.parse(bad))
    }

    @Test fun storeIconsAreRead() {
        val answer = """{"resultCount":2,"results":[{"trackId":7,"artworkUrl512":"https://a.example/7.jpg"},{"trackId":8,"artworkUrl512":"http://a.example/8.jpg"},{"kind":"other"}]}"""
        assertEquals(mapOf(7L to "https://a.example/7.jpg"), Icons.storeIcons(answer))
        assertTrue(Icons.storeIcons("<html>").isEmpty())
    }

    @Test fun errorsBecomeClearMessages() {
        assertEquals(Tab.Problem.NotFound, Tab.problem("net::ERR_NAME_NOT_RESOLVED", false))
        assertEquals(Tab.Problem.NodeUnavailable, Tab.problem("net::ERR_PROXY_CONNECTION_FAILED", true))
        assertEquals(Tab.Problem.Unsafe, Tab.problem("net::ERR_CERT_AUTHORITY_INVALID", false))
        assertEquals(Tab.Problem.Silent, Tab.problem("net::ERR_CONNECTION_RESET", false))
        assertEquals(Tab.Problem.NodeUnavailable, Tab.problem("net::ERR_CONNECTION_RESET", true))
        assertEquals(Tab.Problem.NoEncryption, Tab.problem("net::ERR_CLEARTEXT_NOT_PERMITTED", false))
    }

    @Test fun webAnswersAreReadExactly() {
        val input = "HTTP/1.1 200 OK\r\nA: b\r\n\r\n4\r\nWiki\r\n6;x=y\r\npedia.\r\n0\r\n\r\n".byteInputStream()
        assertEquals(listOf("HTTP/1.1 200 OK", "A: b"), Http.readHead(input))
        assertEquals("Wikipedia.", ChunkedStream(input).readBytes().decodeToString())
        assertEquals("abc", ExactStream("abcd".byteInputStream(), 3).readBytes().decodeToString())
        assertThrows(IOException::class.java) { ExactStream("ab".byteInputStream(), 3).readBytes() }
        assertThrows(IOException::class.java) { ChunkedStream("5\r\nab".byteInputStream()).readBytes() }
        assertTrue(Browser.AWAKE_LIMIT < Browser.TAB_LIMIT)
    }
}
