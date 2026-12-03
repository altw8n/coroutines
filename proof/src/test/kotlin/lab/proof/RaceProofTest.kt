package lab.proof

import lab.fixed.Indexer as FixedIndexer
import lab.given.Indexer as GivenIndexer
import org.jetbrains.lincheck.Lincheck
import org.jetbrains.lincheck.LincheckAssertionError
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Tag
import org.junit.jupiter.api.Test
import kotlin.concurrent.thread

private const val STATS_MISMATCH = "KFD_STATS_MISMATCH"
private const val LINCHECK_TRACE_HEADER = "The following interleaving leads to the error:"
private const val LINCHECK_INVOCATIONS = 1_000

@Tag("race-proof")
class RaceProofTest {
    private var firstTrace: String? = null

    @Test
    fun checkTarget() {
        val target = requireNotNull(System.getProperty("kfd.target"))
        require(target in setOf("given", "fixed")) { "Unknown target: $target" }
        val failures = (1..100).count { defectReproduced(target) }
        firstTrace?.let { println(it) }
        println("RACE-PROOF: $failures/100 runs failed on $target/")
        assertEquals(0, failures, "Counterexample found")
    }

    private fun defectReproduced(target: String): Boolean {
        try {
            Lincheck.runConcurrentTest(invocations = LINCHECK_INVOCATIONS) {
                if (target == "given") {
                    val indexer = GivenIndexer()
                    val first = thread { indexer.record("A.kt", 3) }
                    val second = thread { indexer.record("B.kt", 5) }
                    first.join()
                    second.join()
                    val stats = indexer.snapshot()
                    checkStats(stats.totalLines, stats.filesByExtension)
                } else {
                    val indexer = FixedIndexer()
                    val first = thread { indexer.record("A.kt", 3) }
                    val second = thread { indexer.record("B.kt", 5) }
                    first.join()
                    second.join()
                    val stats = indexer.snapshot()
                    checkStats(stats.totalLines, stats.filesByExtension)
                }
            }
            return false
        } catch (failure: LincheckAssertionError) {
            val report = failure.message ?: throw failure
            val statsCheckFailed = report.lineSequence().any {
                it.startsWith("java.lang.IllegalStateException: $STATS_MISMATCH ")
            }
            val hasTrace = report.lineSequence().any { it == LINCHECK_TRACE_HEADER }
            if (!statsCheckFailed || !hasTrace) throw failure
            if (firstTrace == null) firstTrace = report
            return true
        }
    }

    private fun checkStats(totalLines: Long, filesByExtension: Map<String, Int>) {
        val expectedLines = 8L
        val expectedFiles = mapOf("kt" to 2)
        check(totalLines == expectedLines && filesByExtension == expectedFiles) {
            "$STATS_MISMATCH expected totalLines=$expectedLines, filesByExtension=$expectedFiles; " +
                "actual totalLines=$totalLines, filesByExtension=$filesByExtension"
        }
    }
}
