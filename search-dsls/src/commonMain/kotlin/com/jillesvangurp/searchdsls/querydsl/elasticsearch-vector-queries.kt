package com.jillesvangurp.searchdsls.querydsl

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.camelCase2SnakeCase
import com.jillesvangurp.searchdsls.SearchEngineVariant.*
import com.jillesvangurp.searchdsls.VariantRestriction
import com.jillesvangurp.searchdsls.mappingdsl.KnnSimilarity
import kotlin.reflect.KProperty

/** An Elasticsearch query vector or server-side configuration that generates one. */
class ElasticQueryVector private constructor(internal val key: String, internal val value: Any) {
    companion object {
        /** Uses a precomputed vector. Integral values also support byte and bit fields. */
        fun values(vector: List<Number>) = ElasticQueryVector("query_vector", vector)

        /** Uses a hex or Base64 vector on Elasticsearch versions that support that encoding. */
        fun encoded(vector: String) = ElasticQueryVector("query_vector", vector)

        /** Embeds [text] at query time using a deployed text embedding model or inference endpoint. */
        fun textEmbedding(text: String, modelId: String? = null) = inference {
            this["text_embedding"] = JsonDsl().apply {
                this["model_text"] = text
                modelId?.let { this["model_id"] = it }
            }
        }

        /** Reuses an indexed document's vector as an Elasticsearch query vector. */
        fun lookup(index: String, id: String, path: String, routing: String? = null) = inference {
            this["lookup"] = JsonDsl().apply {
                this["index"] = index
                this["id"] = id
                this["path"] = path
                routing?.let { this["routing"] = it }
            }
        }

        /** Embeds text using an Elasticsearch endpoint with the `embedding` task type. */
        fun embedding(text: String, inferenceId: String? = null) = inference {
            this["embedding"] = embeddingConfig(text, inferenceId)
        }

        /** Embeds a single typed input, such as a Base64 image data URI, using Elasticsearch. */
        fun embedding(input: EmbeddingInput, inferenceId: String? = null) = inference {
            this["embedding"] = embeddingConfig(input, inferenceId)
        }

        /** Embeds several typed inputs together using an Elasticsearch `embedding` endpoint. */
        fun embedding(input: List<EmbeddingInput>, inferenceId: String? = null) = inference {
            this["embedding"] = embeddingConfig(input, inferenceId)
        }

        private fun embeddingConfig(input: Any, inferenceId: String?) = JsonDsl().apply {
            this["input"] = input
            inferenceId?.let { this["inference_id"] = it }
        }

        /** Configures another `query_vector_builder` supported by the server, such as `embedding`. */
        fun inference(block: JsonDsl.() -> Unit) = ElasticQueryVector(
            "query_vector_builder", JsonDsl().apply(block)
        )
    }
}

/** Typed input to an Elasticsearch multimodal embedding endpoint. */
class EmbeddingInput(type: String, value: String, format: String? = null) : JsonDsl() {
    init {
        this["type"] = type
        this["value"] = value
        format?.let { this["format"] = it }
    }
}

/** Elasticsearch approximate kNN options for a top-level search, query clause or retriever. */
@VariantRestriction(ES8, ES9)
class KnnQuery(
    field: String,
    input: ElasticQueryVector,
    k: Int? = null,
    numCandidates: Int? = null,
    block: KnnQuery.() -> Unit = {}
) : JsonDsl() {
    /** Raw similarity threshold for candidate matches. */
    var similarity by property<Double>()

    /** Multiplier for scores when used in a top-level search or query clause. */
    var boost by property<Double>()

    /** Percentage of vectors to explore with DiskBBQ. */
    var visitPercentage by property<Double>()

    init {
        this["field"] = field
        this[input.key] = input.value
        k?.let { this["k"] = it }
        numCandidates?.let { this["num_candidates"] = it }
        block()
    }

    /** Creates the original top-level kNN request, retaining its candidate defaults. */
    constructor(
        field: String,
        queryVector: List<Double>,
        k: Int = 10,
        numCandidates: Int = k,
        block: (JsonDsl.() -> Unit)? = null
    ) : this(field, ElasticQueryVector.values(queryVector), k, numCandidates, { block?.invoke(this) })

    /** Creates the original top-level kNN request using the Kotlin property name. */
    constructor(
        field: KProperty<*>,
        queryVector: List<Double>,
        k: Int = 10,
        numCandidates: Int = k,
        block: (JsonDsl.() -> Unit)? = null
    ) : this(field.name, queryVector, k, numCandidates, block)

    /** Sets a pre-filter applied while selecting nearest neighbors. */
    fun filter(query: ESQuery) {
        this["filter"] = query.wrapWithName()
    }

    /** Sets multiple pre-filters applied while selecting nearest neighbors. */
    fun filters(vararg queries: ESQuery) {
        this["filter"] = queries.map { it.wrapWithName() }
    }

    /** Oversamples and rescores candidates using the original vectors of a quantized field. */
    fun rescoreVector(oversample: Double) {
        this["rescore_vector"] = mapOf("oversample" to oversample)
    }
}

/** Sets multiple Elasticsearch top-level kNN searches, one per supplied vector field or input. */
@VariantRestriction(ES8, ES9)
fun SearchDSL.knnSearches(first: KnnQuery, vararg others: KnnQuery) {
    this["knn"] = listOf(first, *others)
}

/** Wraps Elasticsearch kNN options as a query clause for use inside compound queries. */
@VariantRestriction(ES8, ES9)
fun QueryClauses.elasticKnn(options: KnnQuery) = ESQuery("knn", options)

/** Finds nearest neighbors in an indexed Elasticsearch field using a precomputed vector. */
@VariantRestriction(ES8, ES9)
fun QueryClauses.elasticKnn(
    field: String,
    queryVector: List<Number>,
    k: Int? = null,
    numCandidates: Int? = null,
    block: KnnQuery.() -> Unit = {}
) = elasticKnn(KnnQuery(field, ElasticQueryVector.values(queryVector), k, numCandidates, block))

/** Finds nearest neighbors in an indexed Elasticsearch field using the supplied query input. */
@VariantRestriction(ES8, ES9)
fun QueryClauses.elasticKnn(
    field: String,
    input: ElasticQueryVector,
    k: Int? = null,
    numCandidates: Int? = null,
    block: KnnQuery.() -> Unit = {}
) = elasticKnn(KnnQuery(field, input, k, numCandidates, block))

/**
 * Scores an Elasticsearch dense vector field exhaustively. Requires the `dense_vector`
 * query type on the server. Use [scriptScore] with a vector function on earlier releases.
 */
@VariantRestriction(ES9)
fun QueryClauses.elasticDenseVector(
    field: String,
    input: ElasticQueryVector,
    similarityFunction: KnnSimilarity? = null,
    quantized: Boolean? = null,
    block: JsonDsl.() -> Unit = {}
) = customQuery("dense_vector") {
    require(similarityFunction == null || quantized != true) {
        "similarity_function cannot be combined with quantized scoring"
    }
    this["field"] = field
    this[input.key] = input.value
    similarityFunction?.let { this["similarity_function"] = it.name.camelCase2SnakeCase() }
    quantized?.let { this["quantized"] = it }
    block()
}

/** Scores an Elasticsearch dense vector field exhaustively using a precomputed vector. */
@VariantRestriction(ES9)
fun QueryClauses.elasticDenseVector(
    field: String,
    queryVector: List<Number>,
    similarityFunction: KnnSimilarity? = null,
    quantized: Boolean? = null,
    block: JsonDsl.() -> Unit = {}
) = elasticDenseVector(field, ElasticQueryVector.values(queryVector), similarityFunction, quantized, block)

/** Configures how Elasticsearch prunes sparse query tokens. */
class SparseVectorPruning(
    tokensFreqRatioThreshold: Int? = null,
    tokensWeightThreshold: Double? = null,
    onlyScorePrunedTokens: Boolean? = null
) : JsonDsl() {
    init {
        tokensFreqRatioThreshold?.let { this["tokens_freq_ratio_threshold"] = it }
        tokensWeightThreshold?.let { this["tokens_weight_threshold"] = it }
        onlyScorePrunedTokens?.let { this["only_score_pruned_tokens"] = it }
    }
}

/** Searches an Elasticsearch sparse field with precomputed token weights or inference on [query]. */
@VariantRestriction(ES8, ES9)
fun QueryClauses.sparseVector(
    field: String,
    queryVector: Map<String, Number>? = null,
    query: String? = null,
    inferenceId: String? = null,
    prune: Boolean? = null,
    pruningConfig: SparseVectorPruning? = null,
    block: JsonDsl.() -> Unit = {}
) = customQuery("sparse_vector") {
    require((queryVector == null) != (query == null)) { "Supply queryVector or query" }
    require(queryVector == null || inferenceId == null) { "inferenceId requires query text" }
    this["field"] = field
    queryVector?.let { this["query_vector"] = it }
    query?.let { this["query"] = it }
    inferenceId?.let { this["inference_id"] = it }
    (prune ?: pruningConfig?.let { true })?.let { this["prune"] = it }
    pruningConfig?.let { this["pruning_config"] = it }
    block()
}
