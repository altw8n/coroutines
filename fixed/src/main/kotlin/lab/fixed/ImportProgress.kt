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
) {
    private val mutableProgress = MutableStateFlow(initialProgress)
    val progress: StateFlow<ImportProgress> = mutableProgress.asStateFlow()
    internal val state: MutableStateFlow<ImportProgress>
        get() = mutableProgress

    lateinit var job: Job
        internal set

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

        val indexer = Indexer()
        val run = ImportRun(
            ImportProgress(
                status = ImportStatus.IN_PROGRESS,
                filesProcessed = 0,
                totalLines = 0,
            ),
        )
        run.job = scope.launch {
            try {
                client.files()
                    .filter { it.path.substringAfterLast('.') == extension }
                    .take(limit)
                    .collect { file ->
                        indexer.record(file.path, file.lines)
                        val stats = indexer.snapshot()
                        run.state.value = ImportProgress(
                            status = ImportStatus.IN_PROGRESS,
                            filesProcessed = stats.filesByExtension.values.sum(),
                            totalLines = stats.totalLines,
                        )
                    }
                run.state.value = run.state.value.copy(status = ImportStatus.COMPLETED)
            } catch (cancelled: CancellationException) {
                run.state.value = run.state.value.copy(status = ImportStatus.CANCELLED)
                throw cancelled
            } catch (failure: Exception) {
                run.state.value = run.state.value.copy(
                    status = ImportStatus.FAILED,
                    failedPage = client.requestedPages.lastOrNull(),
                )
            }
        }
        return run
    }
}
