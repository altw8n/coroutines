package lab.proof

import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import lab.fixed.FileImporter
import lab.fixed.FileRecord
import lab.fixed.ImportPage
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
    fun lateProgressObserverImmediatelySeesFirstProcessedFile() = runBlocking {
        val client = PageClient()
        val secondPageRequested = CompletableDeferred<Unit>()
        val allowSecondPageReply = CompletableDeferred<Unit>()
        client.beforeSecondPageReply = {
            secondPageRequested.complete(Unit)
            allowSecondPageReply.await()
        }
        val run = FileImporter().start(client, extension = "kt", limit = 3, scope = this)

        secondPageRequested.await()
        val firstObservedProgress = run.progress.first()

        assertEquals(ImportStatus.IN_PROGRESS, firstObservedProgress.status)
        assertEquals(1, firstObservedProgress.filesProcessed)
        assertEquals(12L, firstObservedProgress.totalLines)

        allowSecondPageReply.complete(Unit)
        run.job.join()

        assertEquals(3, run.progress.value.filesProcessed)
        assertEquals(24L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2), client.requestedPages)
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

    @Test
    fun restartAfterFailureStartsFromZeroOnTheSameClient() = runBlocking {
        val client = PageClient()
        client.beforeSecondPageReply = { throw IOException("Page 2 is unavailable") }
        val firstRun = FileImporter().start(client, extension = "kt", limit = 3, scope = this)
        firstRun.job.join()

        client.beforeSecondPageReply = null
        val secondRun = firstRun.restart(this)
        secondRun.job.join()

        assertEquals(ImportStatus.FAILED, firstRun.progress.value.status)
        assertEquals(1, firstRun.progress.value.filesProcessed)
        assertEquals(12L, firstRun.progress.value.totalLines)
        assertEquals(ImportStatus.COMPLETED, secondRun.progress.value.status)
        assertEquals(3, secondRun.progress.value.filesProcessed)
        assertEquals(24L, secondRun.progress.value.totalLines)
        assertEquals(listOf(1, 2, 1, 2), client.requestedPages)
    }

    @Test
    fun importWithTwoMatchesAndLimitThreeReadsThroughTheFinalPage() = runBlocking {
        val client = PageClient(
            mapOf(
                1 to ImportPage(
                    files = listOf(FileRecord("guide.md", 10)),
                    nextPage = 2,
                ),
                2 to ImportPage(
                    files = listOf(FileRecord("src/First.kt", 6)),
                    nextPage = 3,
                ),
                3 to ImportPage(
                    files = listOf(
                        FileRecord("image.png", 80),
                        FileRecord("src/Second.kt", 8),
                    ),
                    nextPage = null,
                ),
            ),
        )
        val run = FileImporter().start(client, extension = "kt", limit = 3, scope = this)

        run.job.join()

        assertEquals(ImportStatus.COMPLETED, run.progress.value.status)
        assertEquals(2, run.progress.value.filesProcessed)
        assertEquals(14L, run.progress.value.totalLines)
        assertEquals(listOf(1, 2, 3), client.requestedPages)
    }
}
