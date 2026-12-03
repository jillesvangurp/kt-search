package com.jillesvangurp.ktsearch

import com.jillesvangurp.jsondsl.json
import com.jillesvangurp.jsondsl.withJsonDsl
import com.jillesvangurp.searchdsls.SearchEngineVariant.*
import com.jillesvangurp.searchdsls.mappingdsl.*
import com.jillesvangurp.searchdsls.querydsl.*
import io.kotest.matchers.shouldBe
import kotlinx.serialization.Serializable
import kotlin.test.Test

class VectorSearchTest : SearchTestBase() {
    @Serializable
    private data class Passage(
        val text: String,
        val group: String,
        val embedding: List<Double>,
        val tokens: Map<String, Double>
    )

    private val vector = listOf(1.0, 0.1, 0.0)
    private val tokens = mapOf("42" to 1.0)

    @Test
    fun elasticVectorQueries() = coRun {
        onlyOn("Elasticsearch vector queries", ES8, ES9) {
            val index = randomIndexName()
            client.createIndex(index) {
                settings { shards = 1 }
                mappings {
                    text("text")
                    keyword("group")
                    denseVector("embedding", 3, index = true) {
                        denseVectorIndexOptions(DenseVectorIndexType.int8_hnsw)
                    }
                    sparseVector("tokens")
                }
            }
            try {
                seed(index)
                client.search(index) {
                    query = elasticKnn("embedding", vector, k = 1, numCandidates = 3) {
                        filter(this@search.term("group", "included"))
                    }
                }.searchHits.single().id shouldBe "relevant"

                client.search(index) {
                    query = sparseVector("tokens", tokens)
                }.searchHits.first().id shouldBe "relevant"

                client.search(index) {
                    knnSearches(
                        KnnQuery("embedding", vector, k = 1, numCandidates = 3),
                        KnnQuery("embedding", listOf(0.0, 1.0, 0.0), k = 1, numCandidates = 3)
                    )
                }.searchHits.map { it.id }.toSet() shouldBe setOf("other", "excluded")

                client.search(index) {
                    retriever = knnRetriever("embedding", vector, k = 1, numCandidates = 3)
                }.searchHits.single().id shouldBe "excluded"

                client.search(index) {
                    query = scriptScore(exists("embedding")) {
                        source = "cosineSimilarity(params.vector, 'embedding') + 1.0"
                        params = mapOf("vector" to vector)
                    }
                }.searchHits.first().id shouldBe "excluded"
            } finally {
                client.deleteIndex(index)
            }
        }
    }

    @Test
    fun elasticFetchesVectorsOnDemand() = coRun {
        onlyOn("Elasticsearch vector source options", ES9) {
            if ((client.engineInfo().variantInfo.minorVersion ?: 0) >= 2) {
                val index = randomIndexName()
                client.createIndex(index) {
                    settings { excludeSourceVectors = true }
                    mappings { denseVector("embedding", 3, index = true) }
                }
                try {
                    val passage = withJsonDsl { this["embedding"] = vector }
                    client.indexDocument(index, passage.json(), id = "passage", refresh = Refresh.True)
                    val hit = client.search(index) {
                        fields("embedding")
                    }.searchHits.single()
                    hit.fields?.containsKey("embedding") shouldBe true
                    hit.source?.containsKey("embedding") shouldBe false

                    client.search(index) {
                        filterSource { excludeVectors(false) }
                    }.searchHits.single().source?.containsKey("embedding") shouldBe true
                } finally {
                    client.deleteIndex(index)
                }
            }
        }
    }

    @Test
    fun opensearchVectorQueries() = coRun {
        onlyOn("OpenSearch neural sparse and hybrid queries", OS2, OS3) {
            val index = randomIndexName()
            val version = client.engineInfo().variantInfo
            val minor = version.minorVersion ?: 0
            val seismic = version.variant == OS3 && minor >= 3
            client.createIndex(index) {
                settings {
                    shards = 1
                    knn = true
                }
                mappings {
                    text("text")
                    keyword("group")
                    knnVector("embedding", 3) {
                        vectorMethod("hnsw", engine = "lucene", spaceType = "cosinesimil")
                    }
                    if (seismic) opensearchSparseVector("tokens") else rankFeatures("tokens")
                }
            }
            try {
                seed(index)
                client.search(index) {
                    resultSize = 1
                    query = opensearchKnn("embedding", vector, k = 1) {
                        filter(this@search.term("group", "included"))
                    }
                }.searchHits.single().id shouldBe "relevant"

                client.search(index) {
                    query = opensearchExactKnn("embedding", vector, "cosinesimil")
                }.searchHits.first().id shouldBe "excluded"

                client.search(index) {
                    query = neuralSparse(
                        "tokens", tokens,
                        methodParameters = if (seismic) NeuralSparseMethodParameters(k = 2) else null
                    )
                }.searchHits.first().id shouldBe "relevant"

                client.putSearchPipeline(index) { rankHybridResults() }
                try {
                    client.getSearchPipeline(index).containsKey(index) shouldBe true
                    client.search(index, extraParameters = mapOf("search_pipeline" to index)) {
                        query = hybrid(match("text", "oat dessert"), neuralSparse("tokens", tokens))
                    }.searchHits.first().id shouldBe "relevant"

                    client.putSearchPipeline(index) { normalizeHybridScores(weights = listOf(0.5, 0.5)) }
                    client.search(index, extraParameters = mapOf("search_pipeline" to index)) {
                        query = hybrid(match("text", "oat dessert"), neuralSparse("tokens", tokens))
                    }.searchHits.first().id shouldBe "relevant"
                } finally {
                    client.deleteSearchPipeline(index)
                }

                if (version.variant == OS3 && minor >= 10) {
                    client.search(index) {
                        query = hybrid(
                            match("text", "oat dessert"),
                            opensearchKnn("embedding", vector, k = 2),
                            filter = term("group", "included"),
                            fusion = hybridRrfFusion(rankConstant = 30, windowSize = 10)
                        )
                    }.searchHits.first().id shouldBe "relevant"
                }
            } finally {
                client.deleteIndex(index)
            }
        }
    }

    private suspend fun seed(index: String) {
        client.bulk(target = index, refresh = Refresh.True) {
            create(Passage("Oat dessert", "included", listOf(1.0, 0.2, 0.0), tokens), id = "relevant")
            create(Passage("Rice and chicken", "included", listOf(0.0, 1.0, 0.0), mapOf("63" to 1.0)), id = "other")
            create(Passage("Private recipe", "excluded", vector, mapOf("42" to 0.1)), id = "excluded")
        }
    }
}
