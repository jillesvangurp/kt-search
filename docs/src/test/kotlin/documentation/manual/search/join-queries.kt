package documentation.manual.search

import com.jillesvangurp.ktsearch.createIndex
import com.jillesvangurp.ktsearch.deleteIndex
import com.jillesvangurp.ktsearch.ids
import com.jillesvangurp.ktsearch.repository.repository
import com.jillesvangurp.ktsearch.search
import com.jillesvangurp.ktsearch.searchHits
import com.jillesvangurp.searchdsls.querydsl.hasChild
import com.jillesvangurp.searchdsls.querydsl.hasParent
import com.jillesvangurp.searchdsls.querydsl.matchAll
import com.jillesvangurp.searchdsls.querydsl.parentId
import documentation.printStdOut
import documentation.sourceGitRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable

val joinQueriesMd = sourceGitRepository.md {
    val indexName = "docs-join-queries-demo"
    runBlocking {
        runCatching { client.deleteIndex(target = indexName, ignoreUnavailable = true) }
        // BEGIN PARENTCHILDCREATE

        @Serializable
        data class JoinField(val name: String, val parent: String? = null)

        @Serializable
        data class TestDoc(val name: String, val joinField: JoinField)

        val parent1 = "parent-1"
        val parent2 = "parent-2"
        val child1 = "child-1"

        client.createIndex(indexName) {
            mappings(dynamicEnabled = false) {
                text("name")
                join("joinField") {
                    relations("parent" to listOf("child"))
                }
            }
        }

        val repo = client.repository(indexName, TestDoc.serializer())

        repo.index(
            TestDoc(name = parent1, joinField = JoinField(name = "parent")),
            id = parent1
        )
        repo.index(
            TestDoc(name = parent2, joinField = JoinField(name = "parent")),
            id = parent2
        )
        repo.index(
            TestDoc(
                name = child1,
                joinField = JoinField(name = "child", parent = parent1)
            ),
            id = child1,
            routing = parent1
        )
    }
    // END PARENTCHILDCREATE

    +"""
        Elasticsearch has the possibility of doing SQL style joins but in a way that is horizonatally scalable.
        However, Elasticsearch does warn again using these due to potential performance issues.
        Read more about this in the following documentation:
        https://www.elastic.co/guide/en/elasticsearch/reference/current/joining-queries.html
        https://www.elastic.co/guide/en/elasticsearch/reference/current/nested.html
        https://www.elastic.co/guide/en/elasticsearch/reference/current/parent-join.html
    """.trimIndent()

    /* TODO:
    section("Nested") {

    }
    */

    section("Parent / Child") {
        +"""
            Elasticsearch supports parent and child style joins.
            The has_child query returns parent documents whose child documents match the specified query
            While the has_parent query returns child documents whose parent document matches the specified query.
            
            First you need to create an index with a join field mapping and insert some documents:
        """.trimIndent()

        this.exampleFromSnippet("documentation/manual/search/join-queries.kt", "PARENTCHILDCREATE")

        section("Has Child") {
            +"""
                Return all documents that have a child that matches the query
            """.trimIndent()
            example {
                val response = client.search(indexName) {
                    query = hasChild("child") {
                        query = matchAll()
                    }
                }
                println(response.ids)
            }.printStdOut(this)
        }

        section("Has Parent") {
            +"""
                Return all documents that have a parent that matches the query
            """.trimIndent()
            example {
                val response = client.search(indexName) {
                    query = hasParent("parent") {
                        query = matchAll()
                    }
                }
                println(response.ids)
            }.printStdOut(this)
        }

        section("Inner Hits") {
            +"""
                Return matching documents with inner hits of matching children
            """.trimIndent()
            example {
                val response = client.search(indexName) {
                    query = hasChild("child") {
                        query = matchAll()
                        innerHits()
                    }
                }
                val parent = response.searchHits.single()
                val children = parent.innerHits?.get("child")?.hits?.hits.orEmpty()
                println(children.map { it.id })
            }.printStdOut(this)

            +"""
               You can also add options to inner_hits such as name: 
            """.trimIndent()
            example {
                client.search(indexName) {
                    query = hasChild("child") {
                        query = matchAll()
                        innerHits {
                            name = "child-inner-hits"
                        }
                    }
                }
            }
        }

        section("Parent ID") {
            +"""
                Returns child documents joined to a specific parent document.
            """.trimIndent()
            example {
                val response = client.search(indexName) {
                    query = parentId(type = "child", id = "parent-1")
                }
                println(response.ids)
            }.printStdOut(this)
        }
    }
}
