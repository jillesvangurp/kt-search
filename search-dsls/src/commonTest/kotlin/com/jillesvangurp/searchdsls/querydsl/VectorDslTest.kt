package com.jillesvangurp.searchdsls.querydsl

import com.jillesvangurp.jsondsl.json
import com.jillesvangurp.searchdsls.mappingdsl.*
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlin.test.Test

class VectorDslTest {
    @Test
    fun keepsLegacyTopLevelKnnDefaults() {
        val search = SearchDSL().apply {
            knn = KnnQuery("embedding", listOf(0.1, 0.2))
        }
        search.json().compact() shouldBe """
            {"knn":{"field":"embedding","query_vector":[0.1,0.2],"k":10,"num_candidates":10}}
        """.compact()
    }

    @Test
    fun rendersInferenceAndSparseOptionsInRetrieverTree() {
        val search = SearchDSL().apply {
            val dense = knnRetriever("embedding", ElasticQueryVector.textEmbedding("apple pie", "dense"), k = 6) {
                rescoreVector(2.0)
            }
            val sparse = standardRetriever(sparseVector("tokens", mapOf("MixedCase" to 1.0),
                pruningConfig = SparseVectorPruning(onlyScorePrunedTokens = true)))
            retriever = rrfRetriever(dense, sparse, rankConstant = 30)
        }
        search.json().compact() shouldBe """
            {"retriever":{"rrf":{"retrievers":[
              {"knn":{"field":"embedding","query_vector_builder":{
                "text_embedding":{"model_text":"apple pie","model_id":"dense"}},
                "k":6,"rescore_vector":{"oversample":2.0}}},
              {"standard":{"query":{"sparse_vector":{"field":"tokens","query_vector":{
                "MixedCase":1.0},"prune":true,"pruning_config":{"only_score_pruned_tokens":true}}}}}
            ],"rank_constant":30}}}
        """.compact()
    }

    @Test
    fun rendersLinearAndRerankingRetrievers() {
        val search = SearchDSL().apply {
            val lexical = standardRetriever(match("body", "dessert"))
            val dense = knnRetriever("embedding", listOf(1, 2), k = 3)
            retriever = textSimilarityReranker(
                linearRetriever(
                    LinearRetrieverInput(lexical, weight = 0.4),
                    LinearRetrieverInput(dense, weight = 0.6, normalizer = "minmax"),
                    rankWindowSize = 10
                ),
                field = "body", inferenceText = "dessert", inferenceId = "rerank"
            )
        }
        search.json().compact() shouldBe """
            {"retriever":{"text_similarity_reranker":{"retriever":{"linear":{"retrievers":[
              {"retriever":{"standard":{"query":{"match":{"body":{"query":"dessert"}}}}},"weight":0.4},
              {"retriever":{"knn":{"field":"embedding","query_vector":[1,2],"k":3}},
                "weight":0.6,"normalizer":"minmax"}
            ],"rank_window_size":10}},"field":"body","inference_text":"dessert","inference_id":"rerank"}}}
        """.compact()
    }

    @Test
    fun rendersRadialSearchAndKeepsFieldNames() {
        val search = SearchDSL().apply {
            val group = term("group", "public")
            query = opensearchKnn("passages.denseVector", listOf(1, 2), minScore = 0.5) {
                filter(group)
                methodParameters = mapOf("ef_search" to 100)
                rescore(2.0)
            }
        }
        search.json().compact() shouldBe """
            {"query":{"knn":{"passages.denseVector":{"vector":[1,2],"min_score":0.5,
              "filter":{"term":{"group":{"value":"public"}}},
              "method_parameters":{"ef_search":100},"rescore":{"oversample_factor":2.0}}}}}
        """.compact()
    }

    @Test
    fun rendersDenseAndSparseMappingOptions() {
        val mappings = FieldMappings().apply {
            denseVector("encodedVector", 128, index = true, similarity = KnnSimilarity.MaxInnerProduct) {
                denseVectorElementType(DenseVectorElementType.bfloat16)
                denseVectorIndexOptions(DenseVectorIndexType.bbq_hnsw, oversample = 2.0)
            }
            knnVector("compressedVector", 128, mode = "on_disk", compressionLevel = "16x")
            rankVectors("tokenEmbeddings", 128, DenseVectorElementType.byte)
            opensearchSparseVector("learnedTokens", engine = "lucene", parameters = mapOf("n_postings" to 10))
        }
        mappings.json().compact() shouldBe """
            {"encodedVector":{"type":"dense_vector","dims":128,"index":true,
              "similarity":"max_inner_product","element_type":"bfloat16",
              "index_options":{"type":"bbq_hnsw","rescore_vector":{"oversample":2.0}}},
              "compressedVector":{"type":"knn_vector","dimension":128,"mode":"on_disk","compression_level":"16x"},
              "tokenEmbeddings":{"type":"rank_vectors","dims":128,"element_type":"byte"},
              "learnedTokens":{"type":"sparse_vector","method":{"name":"seismic","engine":"lucene",
                "parameters":{"n_postings":10}}}}
        """.compact()
    }

    @Test
    fun rendersExactVectorQueryWithLookup() {
        val search = SearchDSL().apply {
            query = elasticDenseVector(
                "embedding", ElasticQueryVector.lookup("recipes", "doc-1", "related.vector"),
                similarityFunction = KnnSimilarity.DotProduct
            )
            fields("embedding")
        }
        search.json().compact() shouldBe """
            {"query":{"dense_vector":{"field":"embedding","query_vector_builder":{
              "lookup":{"index":"recipes","id":"doc-1","path":"related.vector"}},
              "similarity_function":"dot_product"}},"fields":["embedding"]}
        """.compact()
    }

    @Test
    fun addsRerankTextWithoutReplacingOtherSearchExtensions() {
        val search = SearchDSL().apply {
            rerankQueryText("recipe")
            this["ext"] = mapOf("other_extension" to mapOf("enabled" to true))
            rerankQueryText("dessert")
        }
        search.json().compact() shouldBe """
            {"ext":{"other_extension":{"enabled":true},
              "rerank":{"query_context":{"query_text":"dessert"}}}}
        """.compact()
    }

    @Test
    fun rejectsMutuallyExclusiveVectorInputs() {
        constructQueryClause {
            shouldThrow<IllegalArgumentException> {
                opensearchKnn("embedding", listOf(1), k = 1, minScore = 0.5)
            }
            shouldThrow<IllegalArgumentException> {
                neuralSparse("tokens", queryTokens = mapOf("x" to 1), queryText = "x")
            }
            shouldThrow<IllegalArgumentException> {
                sparseVector("tokens", queryVector = mapOf("x" to 1), query = "x")
            }
            matchAll()
        }
    }

    private fun String.compact() = filterNot(Char::isWhitespace)
}
