package lab.fixed

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow

fun PageClient.files(): Flow<FileRecord> = flow {
    var pageNumber: Int? = 1
    while (pageNumber != null) {
        val page = loadPage(pageNumber)
        for (file in page.files) {
            emit(file)
        }
        pageNumber = page.nextPage
    }
}
