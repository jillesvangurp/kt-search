package com.jillesvangurp.ktsearch

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.json
import com.jillesvangurp.searchdsls.SearchEngineVariant.OS2
import com.jillesvangurp.searchdsls.SearchEngineVariant.OS3
import com.jillesvangurp.searchdsls.VariantRestriction
import kotlinx.serialization.json.JsonObject

/** An OpenSearch search pipeline definition. */
class SearchPipeline : JsonDsl() {
    /** Describes the pipeline. */
    var description by property<String>()

    /** Appends a score normalization processor for OpenSearch hybrid queries. */
    fun normalizeHybridScores(
        normalization: String = "min_max",
        combination: String = "arithmetic_mean",
        weights: List<Double>? = null,
        block: JsonDsl.() -> Unit = {}
    ) = phaseResultsProcessor("normalization-processor") {
        this["normalization"] = mapOf("technique" to normalization)
        this["combination"] = JsonDsl().apply {
            this["technique"] = combination
            weights?.let { this["parameters"] = mapOf("weights" to it) }
        }
        block()
    }

    /** Appends reciprocal rank fusion for hybrid queries on OpenSearch 2.19 and later. */
    fun rankHybridResults(rankConstant: Int? = null, weights: List<Double>? = null) =
        phaseResultsProcessor("score-ranker-processor") {
            this["combination"] = JsonDsl().apply {
                this["technique"] = "rrf"
                rankConstant?.let { this["rank_constant"] = it }
                weights?.let { this["parameters"] = mapOf("weights" to it) }
            }
        }

    /** Appends an OpenSearch cross-encoder that reranks the returned hits. */
    fun rerankWithCrossEncoder(modelId: String, vararg documentFields: String) = responseProcessor("rerank") {
        require(documentFields.isNotEmpty()) { "Supply the fields to use for reranking" }
        this["ml_opensearch"] = mapOf("model_id" to modelId)
        this["context"] = mapOf("document_fields" to documentFields.toList())
    }

    /** Appends a processor that runs on the search response. */
    fun responseProcessor(name: String, block: JsonDsl.() -> Unit) {
        getOrCreateMutableList("response_processors").add(mapOf(name to JsonDsl().apply(block)))
    }

    /** Appends a processor that runs between the query and fetch phases. */
    fun phaseResultsProcessor(name: String, block: JsonDsl.() -> Unit) {
        getOrCreateMutableList("phase_results_processors").add(mapOf(name to JsonDsl().apply(block)))
    }
}

/** Creates or replaces an OpenSearch search pipeline. */
@VariantRestriction(OS2, OS3)
suspend fun SearchClient.putSearchPipeline(id: String, block: SearchPipeline.() -> Unit): JsonObject =
    restClient.put {
        path("_search", "pipeline", id)
        body = SearchPipeline().apply(block).json()
    }.parseJsonObject()

/** Retrieves an OpenSearch search pipeline. */
@VariantRestriction(OS2, OS3)
suspend fun SearchClient.getSearchPipeline(id: String): JsonObject = restClient.get {
    path("_search", "pipeline", id)
}.parseJsonObject()

/** Deletes an OpenSearch search pipeline. */
@VariantRestriction(OS2, OS3)
suspend fun SearchClient.deleteSearchPipeline(id: String): JsonObject = restClient.delete {
    path("_search", "pipeline", id)
}.parseJsonObject()
