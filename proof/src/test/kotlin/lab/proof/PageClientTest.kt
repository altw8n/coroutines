package lab.proof

import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.toList
import lab.fixed.FileRecord
import lab.fixed.PageClient
import lab.fixed.files
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class PageClientTest {
    @Test
    fun loadRequestedPageAndRecordItsNumber() = runBlocking {
        val client = PageClient()

        val page = client.loadPage(2)

        assertEquals(
            listOf(
                FileRecord("src/Parser.kt", 7),
                FileRecord("logo.svg", 40),
                FileRecord("src/Report.kt", 5),
            ),
            page.files,
        )
        assertEquals(3, page.nextPage)
        assertEquals(listOf(2), client.requestedPages)
    }

    @Test
    fun pageFlowIsColdAndRestartsFromTheFirstPageForEachCollection() = runBlocking {
        val client = PageClient()
        val files = client.files()

        assertEquals(emptyList<Int>(), client.requestedPages)

        val expectedFiles = listOf(
            FileRecord("README.md", 30),
            FileRecord("src/Main.kt", 12),
            FileRecord("src/Parser.kt", 7),
            FileRecord("logo.svg", 40),
            FileRecord("src/Report.kt", 5),
            FileRecord("src/Cache.kt", 9),
            FileRecord("notes.txt", 4),
        )

        assertEquals(expectedFiles, files.toList())
        assertEquals(listOf(1, 2, 3), client.requestedPages)

        assertEquals(expectedFiles, files.toList())
        assertEquals(listOf(1, 2, 3, 1, 2, 3), client.requestedPages)
    }
}
