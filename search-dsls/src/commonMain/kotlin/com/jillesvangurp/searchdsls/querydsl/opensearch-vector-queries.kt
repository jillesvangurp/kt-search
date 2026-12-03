package com.jillesvangurp.searchdsls.querydsl

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.PropertyNamingConvention
import com.jillesvangurp.searchdsls.SearchEngineVariant.*
import com.jillesvangurp.searchdsls.VariantRestriction
import kotlin.reflect.KProperty

/** OpenSearch options shared by dense k-NN and neural queries. */
class OpenSearchKnnOptions internal constructor() : JsonDsl() {
    /** Sets engine-specific query tuning such as `ef_search` or `nprobes`. */
    var methodParameters by property<Map<String, Number>>()

    /** Requests scores for all matching nested vectors of each returned parent. */
    var expandNestedDocs by property<Boolean>()

    /** Sets the pre-filter when the vector engine supports filtered k-NN. */
    fun filter(query: ESQuery) {
        this["filter"] = query.wrapWithName()
    }

    /** Enables or disables rescoring with the engine's default oversampling. */
    fun rescore(enabled: Boolean) {
        this["rescore"] = enabled
    }

    /** Rescores candidates after oversampling by [oversampleFactor]. */
    fun rescore(oversampleFactor: Double) {
        this["rescore"] = mapOf("oversample_factor" to oversampleFactor)
    }
}

private fun JsonDsl.vectorLimit(k: Int?, maxDistance: Double?, minScore: Double?) {
    require(listOf(k, maxDistance, minScore).count { it != null } <= 1) {
        "Supply at most one of k, maxDistance, or minScore"
    }
    k?.let { this["k"] = it }
    maxDistance?.let { this["max_distance"] = it }
    minScore?.let { this["min_score"] = it }
}

/** Finds nearest neighbors in an OpenSearch `knn_vector` field. Supply a radial bound to replace [k]. */
@VariantRestriction(OS1, OS2, OS3)
fun QueryClauses.opensearchKnn(
    field: String,
    vector: List<Number>,
    k: Int? = null,
    maxDistance: Double? = null,
    minScore: Double? = null,
    block: OpenSearchKnnOptions.() -> Unit = {}
) = customQuery("knn") {
    put(field, OpenSearchKnnOptions().apply {
        this["vector"] = vector
        val neighbors = k ?: 10.takeIf { maxDistance == null && minScore == null }
        vectorLimit(neighbors, maxDistance, minScore)
        block()
    }, PropertyNamingConvention.AsIs)
}

/** Finds nearest neighbors using the Kotlin property name as the OpenSearch vector field. */
@VariantRestriction(OS1, OS2, OS3)
fun QueryClauses.opensearchKnn(
    field: KProperty<*>,
    vector: List<Number>,
    k: Int? = null,
    maxDistance: Double? = null,
    minScore: Double? = null,
    block: OpenSearchKnnOptions.() -> Unit = {}
) = opensearchKnn(field.name, vector, k, maxDistance, minScore, block)

/** Embeds text or an image on the OpenSearch server before searching a vector or semantic field. */
@VariantRestriction(OS2, OS3)
fun QueryClauses.neural(
    field: String,
    queryText: String? = null,
    queryImage: String? = null,
    modelId: String? = null,
    k: Int? = null,
    maxDistance: Double? = null,
    minScore: Double? = null,
    block: OpenSearchKnnOptions.() -> Unit = {}
) = customQuery("neural") {
    require(queryText != null || queryImage != null) { "Supply queryText or queryImage" }
    put(field, OpenSearchKnnOptions().apply {
        queryText?.let { this["query_text"] = it }
        queryImage?.let { this["query_image"] = it }
        modelId?.let { this["model_id"] = it }
        vectorLimit(k, maxDistance, minScore)
        block()
    }, PropertyNamingConvention.AsIs)
}

/** Configures approximate OpenSearch sparse search on a SEISMIC `sparse_vector` field. */
class NeuralSparseMethodParameters(
    k: Int? = null,
    topN: Int? = null,
    heapFactor: Double? = null,
    filter: ESQuery? = null
) : JsonDsl() {
    init {
        k?.let { this["k"] = it }
        topN?.let { this["top_n"] = it }
        heapFactor?.let { this["heap_factor"] = it }
        filter?.let { this["filter"] = it.wrapWithName() }
    }
}

/** Searches an OpenSearch `rank_features` or `sparse_vector` field with token weights or text. */
@VariantRestriction(OS2, OS3)
fun QueryClauses.neuralSparse(
    field: String,
    queryTokens: Map<String, Number>? = null,
    queryText: String? = null,
    modelId: String? = null,
    analyzer: String? = null,
    methodParameters: NeuralSparseMethodParameters? = null,
    block: JsonDsl.() -> Unit = {}
) = customQuery("neural_sparse") {
    require((queryTokens == null) != (queryText == null)) { "Supply queryTokens or queryText" }
    require(queryText != null || (analyzer == null && modelId == null)) {
        "analyzer and modelId require query text"
    }
    require(analyzer == null || modelId == null) { "Supply at most one of analyzer or modelId" }
    put(field, JsonDsl().apply {
        queryTokens?.let { this["query_tokens"] = it }
        queryText?.let { this["query_text"] = it }
        modelId?.let { this["model_id"] = it }
        analyzer?.let { this["analyzer"] = it }
        methodParameters?.let { this["method_parameters"] = it }
        block()
    }, PropertyNamingConvention.AsIs)
}

/** Scores an OpenSearch vector field exactly using the k-NN plugin's scoring script. */
@VariantRestriction(OS1, OS2, OS3)
fun QueryClauses.opensearchExactKnn(
    field: String,
    vector: List<Number>,
    spaceType: String,
    filter: ESQuery = ExistsQuery(field)
) = scriptScore(filter) {
    lang = "knn"
    source = "knn_score"
    params = mapOf("field" to field, "query_value" to vector, "space_type" to spaceType)
}

/** Combines OpenSearch queries using a search pipeline or the query's inline [fusion] settings. */
@VariantRestriction(OS2, OS3)
fun QueryClauses.hybrid(
    vararg queries: ESQuery,
    filter: ESQuery? = null,
    paginationDepth: Int? = null,
    weights: List<Double>? = null,
    fusion: JsonDsl? = null
) = customQuery("hybrid") {
    require(queries.isNotEmpty()) { "A hybrid query needs at least one subquery" }
    this["queries"] = queries.map { it.wrapWithName() }
    filter?.let { this["filter"] = it.wrapWithName() }
    paginationDepth?.let { this["pagination_depth"] = it }
    weights?.let { this["weights"] = it }
    fusion?.let { this["fusion"] = it }
}

/** Configures inline score normalization and combination for OpenSearch 3.10+ hybrid search. */
@VariantRestriction(OS3)
fun hybridScoreFusion(
    normalization: String = "min_max",
    combination: String = "arithmetic_mean",
    windowSize: Int? = null
) = JsonDsl().apply {
    this["normalization"] = mapOf("technique" to normalization)
    this["combination"] = mapOf("technique" to combination)
    windowSize?.let { this["window_size"] = it }
}

/** Configures inline reciprocal rank fusion for OpenSearch 3.10+ hybrid search. */
@VariantRestriction(OS3)
fun hybridRrfFusion(rankConstant: Int? = null, windowSize: Int? = null) =
    hybridScoreFusion("rrf", "rrf", windowSize).apply {
        rankConstant?.let {
            this["combination"] = mapOf("technique" to "rrf", "rank_constant" to it)
        }
    }

/** Supplies text to an OpenSearch search pipeline's cross-encoder reranker. */
@VariantRestriction(OS2, OS3)
fun SearchDSL.rerankQueryText(text: String) {
    val extensions = get<Map<String, Any?>>("ext", PropertyNamingConvention.AsIs).orEmpty()
    this["ext"] = extensions + ("rerank" to mapOf("query_context" to mapOf("query_text" to text)))
}
