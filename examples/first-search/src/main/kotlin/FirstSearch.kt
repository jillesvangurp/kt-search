package example

import com.jillesvangurp.ktsearch.KtorRestClient
import com.jillesvangurp.ktsearch.Refresh
import com.jillesvangurp.ktsearch.SearchClient
import com.jillesvangurp.ktsearch.bulk
import com.jillesvangurp.ktsearch.createIndex
import com.jillesvangurp.ktsearch.deleteIndex
import com.jillesvangurp.ktsearch.index
import com.jillesvangurp.ktsearch.parseHits
import com.jillesvangurp.ktsearch.parsedBuckets
import com.jillesvangurp.ktsearch.search
import com.jillesvangurp.ktsearch.termsResult
import com.jillesvangurp.searchdsls.querydsl.TermsAgg
import com.jillesvangurp.searchdsls.querydsl.agg
import com.jillesvangurp.searchdsls.querydsl.bool
import com.jillesvangurp.searchdsls.querydsl.match
import com.jillesvangurp.searchdsls.querydsl.term
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Book(val title: String, val category: String)

data class BookSearchResult(val title: String, val counts: Map<String, Long>)

fun main() = runBlocking {
    val port = System.getenv("KTSEARCH_PORT")?.toInt() ?: 9200
    val client = SearchClient(KtorRestClient(port = port))
    try {
        val result = firstSearch(client)
        println(result.title)
        result.counts.forEach { (category, count) ->
            println("$category: $count")
        }
    } finally {
        client.close()
    }
}

suspend fun firstSearch(client: SearchClient): BookSearchResult {
    val index = "kt-search-first-${UUID.randomUUID()}"
    client.createIndex(index) {
        settings {
            shards = 1
            replicas = 0
        }
        mappings {
            text(Book::title)
            keyword(Book::category)
        }
    }
    try {
        client.bulk(refresh = Refresh.WaitFor) {
            index(doc = Book("Apple pie", "recipes"), index = index)
            index(doc = Book("Apple trees", "gardening"), index = index)
            index(doc = Book("Banana bread", "recipes"), index = index)
        }
        val results = client.search(index) {
            query = bool {
                must(match(Book::title, "apple"))
                filter(term(Book::category, "recipes"))
            }
        }
        val title = results.parseHits<Book>().single().title
        val categories = client.search(index) {
            resultSize = 0
            agg("by_category", TermsAgg(Book::category))
        }
        val counts = categories.aggregations.termsResult("by_category")
            .parsedBuckets.associate { it.parsed.key to it.parsed.docCount }
        return BookSearchResult(title, counts)
    } finally {
        client.deleteIndex(index)
    }
}
