package documentation.manual.search

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.PropertyNamingConvention.ConvertToSnakeCase
import com.jillesvangurp.jsondsl.withJsonDsl
import com.jillesvangurp.ktsearch.*
import com.jillesvangurp.searchdsls.querydsl.SearchDSL
import com.jillesvangurp.searchdsls.querydsl.SortOrder
import com.jillesvangurp.searchdsls.querydsl.matchAll
import com.jillesvangurp.searchdsls.querydsl.sort
import documentation.printStdOut
import documentation.sourceGitRepository
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.count
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlin.time.Duration.Companion.minutes

val deepPagingMd = sourceGitRepository.md {
    val client = SearchClient(KtorRestClient(Node("localhost", 9990)))
    @Serializable
    data class TestDoc(val id: String, val name: String, val timestamp: Long, val tags: List<String> = listOf())
    val indexName = "docs-search-demo"

    runBlocking {
        // re-create the index
        client.deleteIndex(target = indexName, ignoreUnavailable = true)
        client.createIndex(indexName) {
            mappings {
                keyword(TestDoc::id)
                text(TestDoc::name)
                field(TestDoc::timestamp, "long")
                keyword(TestDoc::tags)
            }
        }

        val docs = listOf(
            TestDoc(
                id = "1",
                name = "Apple",
                timestamp = 1778072804403L,
                tags = listOf("fruit")
            ),
            TestDoc(
                id = "2",
                name = "Banana",
                timestamp = 1778072804403L,
                tags = listOf("fruit")
            ),
            TestDoc(
                id = "3",
                name = "Beans",
                timestamp = 1778072804404L,
                tags = listOf("legumes")
            )
        )
        docs.forEach { d ->
            client.indexDocument(
                target=indexName,
                document = d,
                id = d.id,
                refresh = Refresh.WaitFor
            )
        }
        // clean up ..
        val newIndex="${indexName}-v2"
        client.deleteIndex(target = newIndex, ignoreUnavailable = true)
    }

    +"""
        Choose a paging API based on how you consume the results.

        | Task | API | Snapshot lifecycle |
        | --- | --- | --- |
        | Show a few pages of search results | `search` with `from` and `resultSize` | Each request searches the current index. |
        | Export or process a result set in one job | `searchAfter` | KT Search closes the point in time (PIT) when flow collection ends. |
        | Fetch the next page in a separate request | `searchPointInTimePage` | The application keeps and closes the PIT and carries the sort values between requests. |
        | Scan documents on OpenSearch 1 or without a stable PIT sort | `scroll` | The scroll context holds a snapshot while pages are fetched. |

        Offset paging is bounded by the index's result window, which defaults
        to 10,000 hits. See [Compatibility](Compatibility.md) for engine details.
    """.trimIndent()

    section("Stream results with searchAfter") {
        example {
            val (resp,hitsFlow) = client.searchAfter(indexName,1.minutes) {
                resultSize = 1
                query = matchAll()
            }
            println("reported result set size ${resp.total}")
            println("results in the hits flow: ${hitsFlow.count()}")
        }.printStdOut(this)

        +"""
            Collect the returned flow once, even when the first response
            has zero hits. Collection closes the latest PIT on completion,
            early exit, cancellation, or error. If you skip collection, the
            PIT stays open until it expires. Use `search` when you only need
            the first page.

            KT Search advances using the last hit's sort values. For a
            custom sort, set `optInToCustomSort = true` and include a unique
            tie-breaker. This example sorts by an ID mapped as a keyword.
        """.trimIndent()

        example {
            val (resp,hitsFlow) = client.searchAfter(
                target = indexName,
                keepAlive = 1.minutes,
                optInToCustomSort = true
            ) {
                resultSize = 1
                query = matchAll()

                sort {
                    add(TestDoc::id)
                }
            }
            println("reported result set size ${resp.total}")
            println("results in the hits flow: ${hitsFlow.count()}")
        }.printStdOut(this)
    }

    section("Independently requested PIT pages") {
        +"""
            For separate requests, keep the PIT ID and last hit's sort array in
            your own cursor. `searchPointInTimePage` rejects partial searches
            and uses an engine-appropriate stable sort. On OpenSearch, supply
            a single-valued keyword field with doc values, unique within each
            index. The index name breaks ties across indexes. Returned storage
            IDs remain independent of IDs inside document payloads.

            Keep the full sort array as JSON, including numeric values. Bind
            the cursor to the caller and query. If the PIT expires, start a
            new search. If the helper rejects an incomplete page, stop paging
            and close the latest PIT ID from the exception when present.
            Use scroll for legacy documents without a suitable unique field.
        """.trimIndent()
        example {
            var pit = client.createPointInTime(
                indexName, 1.minutes, allowPartialCreation = false,
            )
            try {
                val first = client.searchPointInTimePage(
                    pit, 1.minutes, uniqueKeyField = "id",
                ) { resultSize = 1 }
                pit = first.pitId ?: first.pointInTimeId ?: pit
                val next = client.searchPointInTimePage(
                    pit, 1.minutes, uniqueKeyField = "id",
                    searchAfter = first.searchHits.last().sort,
                ) { resultSize = 1 }
                pit = next.pitId ?: next.pointInTimeId ?: pit
                println("Second page storage ID: ${next.searchHits.single().id}")
            } catch (e: IncompletePitPageException) {
                pit = e.pitId ?: pit
                throw e
            } finally {
                client.deletePointInTime(pit)
            }
        }.printStdOut(this)
    }

    section("Resume from a saved cursor") {
        +"""
            To fetch one page after a known position, use `client.search` and set the DSL's `searchAfter` property.
            Supply one value per sort field in the same order and keep each value's type. Here the timestamp is
            a number, and the unique ID is a string that breaks ties between equal timestamps.
        """.trimIndent()

        example {
            val cursorTimestamp = 1778072804403L
            val cursorId = "1"
            val page = client.search(indexName) {
                resultSize = 1
                query = matchAll()
                sort {
                    add(TestDoc::timestamp, SortOrder.ASC)
                    add(TestDoc::id, SortOrder.ASC)
                }
                searchAfter = listOf(cursorTimestamp, cursorId)
            }
            println("Next document: ${page.hits?.hits?.single()?.id}")
        }.printStdOut(this)

        +"""
            For the next request, use the last hit's `sort` values as the cursor and repeat the same query and sort.
            When paging through a changing index, use a point in time and keep the complete returned `sort` array,
            including its tie-breaker.
        """.trimIndent()
    }

    section("Reindexing using search_after and bulk") {
        +"""
            A key use case for deep paging is processing all documents in an index.
            And of course indices in Elasticsearch can be extremely large. So, it is
            important to this incrementally.
            
            A good use case is reindexing documents. This is easy with kt-search!
        """.trimIndent()

        example {
            // we will rely on dynamic mapping
            val newIndex="${indexName}-v2"
            // WaitFor enables us to search right after
            client.bulk(refresh = Refresh.WaitFor) {
                val (_,flow) = client.searchAfter(
                    target = indexName,
                    keepAlive = 1.minutes
                )
                // for each document ...
                flow.onEach { hit ->
                    val doc = hit.parseHit<TestDoc>()
                    // modify the name and put it in our new index
                    index(doc.copy(name= "${doc.name} v2"), index=newIndex)
                }.collect()
            }
            println("$newIndex has ${client.search(newIndex).total} documents")
        }.printStdOut(this)
    }

    section("Scrolling searches") {
        +"""
            Even though `search_after` is the recommended way to do this, you can still use scrolling searches. 
            Scrolling searches work in a very similar way to `search_after` but are a bit easier to use.
             
            The main difference is that you have more control over consistency of the index with `search_after` 
            if changes happen while you page through results.
            
            For a scrolling search, simply search as normally but set the scroll parameter:
        """.trimIndent()

        example {
            val response = client.search(indexName, scroll = "1m")
            // the response has a scrollId that we can use to scroll all the results
            val hitsFlow = client.scroll(response)
            // the flow contains all the hits
            println("Found ${hitsFlow.count()} results")
        }
    }
    section("Doing it the hard way") {
        +"""
            If you want to do deep paging manually, this is of course possible. The example 
            below serves as an illustration why you might prefer to use the easy way
            above instead:
        """.trimIndent()

        example {
            // create a point in time
            val pit = client.createPointInTime(indexName,1.minutes)
            val q = SearchDSL().apply {
                resultSize=2

                query = matchAll()

                // this is not part of the DSL
                this["pit"] = withJsonDsl  {
                    this["id"] = pit
                }
                // it's recommended to sort on _shard_doc
                sort {
                    add("_shard_doc", SortOrder.ASC)
                }
            }
            // don't specify the index
            // the pit id implies the index
            var resp = client.search(null, q)

            var results=resp.hits?.hits?.size ?:0
            // specify from where to continue searching
            resp.hits?.hits?.last()?.sort?.let { sort ->
                q.searchAfter = sort
            }
            // the response will include a pit id
            resp.pitId?.let { pid ->
                q["pit"] = withJsonDsl  {
                    this["id"] = pid
                    this["keep_alive"] = "60s"
                }
            }
            // get the next page of results
            resp = client.search(null, q)
            results += resp.hits?.hits?.size ?: 0

            // repeat ...
            println("found $results results")
        }.printStdOut(this)

        +"""
            Like with `search_after` you can also choose to specify scroll ids manually. If you do this,
            be sure to delete your scrolls after you are done searching.
            
        """.trimIndent()

        example {
            var resp = client.search(indexName, scroll = "1m") {
                resultSize=2
                query=matchAll()
            }
            var results=resp.hits?.hits?.size ?:0
            // fetch the next page with the scroll API
            resp = client.scroll(
                scrollId = resp.scrollId?:error("no scrollId"),
                scroll = 1.minutes
            )
            results+=resp.hits?.hits?.size ?:0

            // .. repeat this until done

            // finally release the scrollId
            client.deleteScroll(resp.scrollId)
            println("found $results results")
        }.printStdOut(this)
    }
}
