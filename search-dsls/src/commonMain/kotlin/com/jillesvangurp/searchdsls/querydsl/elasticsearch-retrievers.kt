package com.jillesvangurp.searchdsls.querydsl

import com.jillesvangurp.jsondsl.JsonDsl

/** An Elasticsearch retriever that can be used on its own or in a retriever tree. */
class ElasticRetriever internal constructor(name: String, config: JsonDsl) : JsonDsl() {
    init {
        this[name] = config
    }
}

/** Configures an Elasticsearch retriever using its JSON options. */
fun customRetriever(name: String, block: JsonDsl.() -> Unit) = ElasticRetriever(name, JsonDsl().apply(block))

/** Wraps a Query DSL clause, such as a keyword or sparse vector query, in an Elasticsearch retriever. */
fun standardRetriever(query: ESQuery, filter: ESQuery? = null, block: JsonDsl.() -> Unit = {}) =
    customRetriever("standard") {
        this["query"] = query.wrapWithName()
        filter?.let { this["filter"] = it.wrapWithName() }
        block()
    }

/** Runs approximate nearest-neighbor retrieval on an Elasticsearch `dense_vector` field. */
fun knnRetriever(
    field: String,
    queryVector: List<Number>,
    k: Int,
    numCandidates: Int? = null,
    block: KnnQuery.() -> Unit = {}
) = knnRetriever(field, ElasticQueryVector.values(queryVector), k, numCandidates, block)

/** Runs approximate nearest-neighbor retrieval using a vector or an inference model. */
fun knnRetriever(
    field: String,
    input: ElasticQueryVector,
    k: Int,
    numCandidates: Int? = null,
    block: KnnQuery.() -> Unit = {}
) = ElasticRetriever("knn", KnnQuery(field, input, k, numCandidates, block))

/** Combines two or more Elasticsearch result lists by reciprocal rank fusion. */
fun rrfRetriever(
    first: ElasticRetriever,
    second: ElasticRetriever,
    vararg others: ElasticRetriever,
    rankWindowSize: Int? = null,
    rankConstant: Int? = null,
    filter: ESQuery? = null,
    block: JsonDsl.() -> Unit = {}
) = customRetriever("rrf") {
    this["retrievers"] = listOf(first, second, *others)
    rankWindowSize?.let { this["rank_window_size"] = it }
    rankConstant?.let { this["rank_constant"] = it }
    filter?.let { this["filter"] = it.wrapWithName() }
    block()
}

/** A child retriever and its weight and score normalization in a linear combination. */
class LinearRetrieverInput(
    retriever: ElasticRetriever,
    weight: Double? = null,
    normalizer: String? = null
) : JsonDsl() {
    init {
        this["retriever"] = retriever
        weight?.let { this["weight"] = it }
        normalizer?.let { this["normalizer"] = it }
    }
}

/** Combines Elasticsearch result lists using weighted, optionally normalized scores. */
fun linearRetriever(
    first: LinearRetrieverInput,
    second: LinearRetrieverInput,
    vararg others: LinearRetrieverInput,
    rankWindowSize: Int? = null,
    normalizer: String? = null,
    filter: ESQuery? = null,
    block: JsonDsl.() -> Unit = {}
) = customRetriever("linear") {
    this["retrievers"] = listOf(first, second, *others)
    rankWindowSize?.let { this["rank_window_size"] = it }
    normalizer?.let { this["normalizer"] = it }
    filter?.let { this["filter"] = it.wrapWithName() }
    block()
}

/** Reranks a child retriever's top hits with an Elasticsearch inference endpoint. */
fun textSimilarityReranker(
    retriever: ElasticRetriever,
    field: String,
    inferenceText: String,
    inferenceId: String? = null,
    rankWindowSize: Int? = null,
    minScore: Double? = null,
    block: JsonDsl.() -> Unit = {}
) = customRetriever("text_similarity_reranker") {
    this["retriever"] = retriever
    this["field"] = field
    this["inference_text"] = inferenceText
    inferenceId?.let { this["inference_id"] = it }
    rankWindowSize?.let { this["rank_window_size"] = it }
    minScore?.let { this["min_score"] = it }
    block()
}
