package lab.proof

import kotlinx.coroutines.runBlocking
import lab.fixed.FileRecord
import lab.fixed.PageClient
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
}
