package lab.proof

import lab.fixed.Indexer as FixedIndexer
import lab.given.Indexer as GivenIndexer
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test
import kotlin.concurrent.thread
import kotlin.system.measureNanoTime

class ThroughputTest {
    @Test
    fun measureThroughput() {
        val input = makeInput()
        val records = input.flatten()
        val expectedLines = records.sumOf { (_, lines) -> lines.toLong() }
        val expectedFiles = records
            .groupingBy { (path, _) -> path.substringAfterLast('.') }
            .eachCount()

        val fixedCheck = FixedIndexer()
        for (part in input) {
            for ((path, lines) in part) fixedCheck.record(path, lines)
        }
        val fixedStats = fixedCheck.snapshot()
        assertEquals(expectedLines, fixedStats.totalLines)
        assertEquals(expectedFiles, fixedStats.filesByExtension)

        val givenWarmup = runGivenWithEightThreads(input)
        val givenIsCorrect = givenWarmup.totalLines == expectedLines &&
            givenWarmup.filesByExtension == expectedFiles
        if (!givenIsCorrect) {
            println("THROUGHPUT: given/, 8 потоков has no valid measurement because " +
                "the full result is incorrect; expected lines=$expectedLines, " +
                "actual lines=${givenWarmup.totalLines}, expected files=$expectedFiles, " +
                "actual files=${givenWarmup.filesByExtension}")
        }

        val modes = listOfNotNull(
            if (givenIsCorrect) MeasurementMode("given/, 8 потоков", ::runGivenWithEightThreads) else null,
            MeasurementMode("fixed/, 8 потоков", ::runFixedWithEightThreads),
            MeasurementMode("fixed/, 1 поток", ::runFixedWithOneThread),
        )

        repeat(WARMUP_RUNS) {
            for (mode in modes) {
                val stats = mode.run(input)
                assertEquals(expectedLines, stats.totalLines, "${mode.name} totalLines during warm-up")
                assertEquals(expectedFiles, stats.filesByExtension, "${mode.name} files during warm-up")
            }
        }

        val samples = modes.associateWith { mutableListOf<Long>() }
        repeat(MEASURED_RUNS) { round ->
            val rotation = round % modes.size
            val order = modes.drop(rotation) + modes.take(rotation)
            for (mode in order) {
                var result: Result? = null
                val elapsed = measureNanoTime { result = mode.run(input) }
                val stats = checkNotNull(result)
                assertEquals(expectedLines, stats.totalLines, "${mode.name} totalLines")
                assertEquals(expectedFiles, stats.filesByExtension, "${mode.name} filesByExtension")
                samples.getValue(mode).add(elapsed / 1_000_000)
            }
        }

        println("THROUGHPUT: processors=${Runtime.getRuntime().availableProcessors()}, " +
            "input=$FILES, seed=$SEED, warmup=$WARMUP_RUNS, samples=$MEASURED_RUNS, unit=ms")
        for (mode in modes) {
            val values = samples.getValue(mode)
            println("THROUGHPUT: ${mode.name}: ${values.joinToString()} ms; " +
                "median=${median(values)} ms; range=${values.minOrNull()}..${values.maxOrNull()} ms")
        }

        val fixedEightMedian = median(samples.getValue(modes.first { it.name == "fixed/, 8 потоков" }))
        val fixedOneMedian = median(samples.getValue(modes.first { it.name == "fixed/, 1 поток" }))
        if (givenIsCorrect) {
            val givenEightMedian = median(samples.getValue(modes.first { it.name == "given/, 8 потоков" }))
            println("THROUGHPUT: fixed 8-thread change=" +
                "${(fixedEightMedian - givenEightMedian) * 100.0 / givenEightMedian}%")
        } else {
            println("THROUGHPUT: given/fixed time change cannot be calculated from an incorrect given/ result")
        }
        println("THROUGHPUT: fixed scaling (1-thread / 8-thread)=" +
            "${fixedOneMedian.toDouble() / fixedEightMedian}")
    }

    private fun runGivenWithEightThreads(input: List<List<Pair<String, Int>>>): Result {
        val indexer = GivenIndexer()
        val workers = input.map { part ->
            thread { for ((path, lines) in part) indexer.record(path, lines) }
        }
        workers.forEach { it.join() }
        val stats = indexer.snapshot()
        return Result(stats.totalLines, stats.filesByExtension)
    }

    private fun runFixedWithEightThreads(input: List<List<Pair<String, Int>>>): Result {
        val indexer = FixedIndexer()
        val workers = input.map { part ->
            thread { for ((path, lines) in part) indexer.record(path, lines) }
        }
        workers.forEach { it.join() }
        val stats = indexer.snapshot()
        return Result(stats.totalLines, stats.filesByExtension)
    }

    private fun runFixedWithOneThread(input: List<List<Pair<String, Int>>>): Result {
        val indexer = FixedIndexer()
        for (part in input) {
            for ((path, lines) in part) indexer.record(path, lines)
        }
        val stats = indexer.snapshot()
        return Result(stats.totalLines, stats.filesByExtension)
    }

    private fun median(values: List<Long>): Long = values.sorted()[values.size / 2]

    private data class Result(
        val totalLines: Long,
        val filesByExtension: Map<String, Int>,
    )

    private data class MeasurementMode(
        val name: String,
        val run: (List<List<Pair<String, Int>>>) -> Result,
    )

    private companion object {
        const val WARMUP_RUNS = 3
        const val MEASURED_RUNS = 5
    }
}
