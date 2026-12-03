package lab.fixed

data class FileRecord(
    val path: String,
    val lines: Int,
)

data class ImportPage(
    val files: List<FileRecord>,
    val nextPage: Int?,
)

open class PageClient(
    private val pages: Map<Int, ImportPage> = defaultPages,
) {
    val requestedPages: MutableList<Int> = mutableListOf()
    var beforeSecondPageReply: (suspend () -> Unit)? = null

    open suspend fun loadPage(number: Int): ImportPage {
        requestedPages += number
        if (number == 2) {
            beforeSecondPageReply?.invoke()
        }
        return pages[number]
            ?: throw IllegalArgumentException("Unknown page number: $number")
    }

    private companion object {
        val defaultPages = mapOf(
        1 to ImportPage(
            files = listOf(
                FileRecord("README.md", 30),
                FileRecord("src/Main.kt", 12),
            ),
            nextPage = 2,
        ),
        2 to ImportPage(
            files = listOf(
                FileRecord("src/Parser.kt", 7),
                FileRecord("logo.svg", 40),
                FileRecord("src/Report.kt", 5),
            ),
            nextPage = 3,
        ),
        3 to ImportPage(
            files = listOf(
                FileRecord("src/Cache.kt", 9),
                FileRecord("notes.txt", 4),
            ),
            nextPage = null,
        ),
        )
    }
}
