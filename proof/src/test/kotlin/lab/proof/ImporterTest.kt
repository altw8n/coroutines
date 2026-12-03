package lab.proof

import kotlinx.coroutines.runBlocking
import lab.fixed.FileImporter
import lab.fixed.ImportStatus
import lab.fixed.PageClient
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class ImporterTest {
    @Test
    fun importsFirstThreeKotlinFilesWithoutRequestingThirdPage() = runBlocking {
        val client = PageClient()
        val run = FileImporter().start(client, extension = "kt", limit = 3, scope = this)

        run.job.join()

        assertEquals(ImportStatus.COMPLETED, run.progress.value.status)
        assertEquals(3, run.progress.value.filesProcessed)
        assertEquals(24L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2), client.requestedPages)
    }

    @Test
    fun completesWithZeroForAnExtensionThatDoesNotOccur() = runBlocking {
        val client = PageClient()
        val run = FileImporter().start(client, extension = "java", limit = 3, scope = this)

        run.job.join()

        assertEquals(ImportStatus.COMPLETED, run.progress.value.status)
        assertEquals(0, run.progress.value.filesProcessed)
        assertEquals(0L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2, 3), client.requestedPages)
    }
}
