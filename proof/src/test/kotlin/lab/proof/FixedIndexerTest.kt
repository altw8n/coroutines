package lab.proof

import lab.fixed.Indexer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.concurrent.thread

class FixedIndexerTest {
    @Test
    fun concurrentRecordsMatchSequentialCounts() {
        val input = listOf("A.kt" to 3, "B.md" to 5, "C.kt" to 4, "D.json" to 2)
        val expectedLines = input.sumOf { (_, lines) -> lines.toLong() }
        val expectedFiles = input.groupingBy { (path, _) -> path.substringAfterLast('.') }.eachCount()

        val indexer = Indexer()
        val workers = input.chunked(2).map { batch ->
            thread {
                for ((path, lines) in batch) indexer.record(path, lines)
            }
        }
        workers.forEach { it.join() }

        val actual = indexer.snapshot()
        assertEquals(expectedLines, actual.totalLines)
        assertEquals(expectedFiles, actual.filesByExtension)
    }
}
