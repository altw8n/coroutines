package lab.proof

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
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

    @Test
    fun recordsFailedPageAndKeepsProgressWhenPageTwoFails() = runBlocking {
        val client = PageClient()
        client.beforeSecondPageReply = { throw IOException("Page 2 is unavailable") }
        val run = FileImporter().start(client, extension = "kt", limit = 3, scope = this)

        run.job.join()

        assertEquals(ImportStatus.FAILED, run.progress.value.status)
        assertEquals(2, run.progress.value.failedPage)
        assertEquals(1, run.progress.value.filesProcessed)
        assertEquals(12L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2), client.requestedPages)

        client.beforeSecondPageReply = null
        run.resume(this).join()

        assertEquals(ImportStatus.COMPLETED, run.progress.value.status)
        assertEquals(3, run.progress.value.filesProcessed)
        assertEquals(24L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2, 2), client.requestedPages)
    }

    @Test
    fun cancellationWhilePageTwoIsWaitingPreservesProgressAndCancelsJob() = runBlocking {
        val client = PageClient()
        val secondPageRequested = CompletableDeferred<Unit>()
        val allowSecondPageReply = CompletableDeferred<Unit>()
        client.beforeSecondPageReply = {
            secondPageRequested.complete(Unit)
            allowSecondPageReply.await()
        }
        val run = FileImporter().start(client, extension = "kt", limit = 3, scope = this)

        secondPageRequested.await()
        run.cancel()
        run.job.join()

        assertEquals(ImportStatus.CANCELLED, run.progress.value.status)
        assertEquals(1, run.progress.value.filesProcessed)
        assertEquals(12L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2), client.requestedPages)
        assertEquals(true, run.job.isCancelled)
        assertEquals(false, allowSecondPageReply.isCompleted)

        client.beforeSecondPageReply = null
        val restarted = run.restart(this)
        restarted.job.join()

        assertEquals(ImportStatus.CANCELLED, run.progress.value.status)
        assertEquals(ImportStatus.COMPLETED, restarted.progress.value.status)
        assertEquals(3, restarted.progress.value.filesProcessed)
        assertEquals(24L, restarted.progress.value.totalLines)
        assertEquals(listOf(1, 2, 1, 2), client.requestedPages)
    }
}
