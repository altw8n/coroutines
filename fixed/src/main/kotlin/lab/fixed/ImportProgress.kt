package lab.fixed

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.launch

enum class ImportStatus {
    IN_PROGRESS,
    COMPLETED,
    FAILED,
    CANCELLED,
}

data class ImportProgress(
    val status: ImportStatus,
    val filesProcessed: Int,
    val totalLines: Long,
    val failedPage: Int? = null,
)

class ImportRun internal constructor(
    initialProgress: ImportProgress,
    private val client: PageClient,
    private val extension: String,
    private val limit: Int,
    private val indexer: Indexer,
) {
    private val mutableProgress = MutableStateFlow(initialProgress)
    val progress: StateFlow<ImportProgress> = mutableProgress.asStateFlow()
    internal val state: MutableStateFlow<ImportProgress>
        get() = mutableProgress

    lateinit var job: Job
        private set

    internal fun launch(scope: CoroutineScope, startPage: Int) {
        job = scope.launch {
            try {
                client.files(startPage)
                    .filter { it.path.substringAfterLast('.') == extension }
                    .take((limit - progress.value.filesProcessed).coerceAtLeast(0))
                    .collect { file ->
                        indexer.record(file.path, file.lines)
                        val stats = indexer.snapshot()
                        state.value = ImportProgress(
                            status = ImportStatus.IN_PROGRESS,
                            filesProcessed = stats.filesByExtension.values.sum(),
                            totalLines = stats.totalLines,
                        )
                    }
                state.value = state.value.copy(status = ImportStatus.COMPLETED)
            } catch (cancelled: CancellationException) {
                state.value = state.value.copy(status = ImportStatus.CANCELLED)
                throw cancelled
            } catch (failure: Exception) {
                state.value = state.value.copy(
                    status = ImportStatus.FAILED,
                    failedPage = client.requestedPages.lastOrNull(),
                )
            }
        }
    }

    fun resume(scope: CoroutineScope): Job {
        require(progress.value.status == ImportStatus.FAILED) {
            "Only a failed import can be resumed"
        }
        val page = requireNotNull(progress.value.failedPage) { "Failed page is missing" }
        state.value = state.value.copy(status = ImportStatus.IN_PROGRESS, failedPage = null)
        launch(scope, page)
        return job
    }

    fun restart(scope: CoroutineScope): ImportRun =
        FileImporter().start(client, extension, limit, scope)

    fun cancel() {
        job.cancel()
    }
}

class FileImporter {
    fun start(
        client: PageClient,
        extension: String,
        limit: Int,
        scope: CoroutineScope,
    ): ImportRun {
        require(extension.isNotBlank()) { "Extension must not be blank" }
        require(limit > 0) { "Limit must be positive" }

        val run = ImportRun(
            ImportProgress(
                status = ImportStatus.IN_PROGRESS,
                filesProcessed = 0,
                totalLines = 0,
            ),
            client = client,
            extension = extension,
            limit = limit,
            indexer = Indexer(),
        )
        run.launch(scope, startPage = 1)
        return run
    }
}
