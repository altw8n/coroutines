package lab.fixed

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

fun PageClient.files(startPage: Int = 1): Flow<FileRecord> = flow {
    require(startPage > 0) { "Page number must be positive" }
    var pageNumber: Int? = startPage
    while (pageNumber != null) {
        val page = loadPage(pageNumber)
        for (file in page.files) {
            emit(file)
        }
        pageNumber = page.nextPage
    }
}
