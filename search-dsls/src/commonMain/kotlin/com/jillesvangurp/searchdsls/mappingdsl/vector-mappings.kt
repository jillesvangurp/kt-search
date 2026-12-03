package com.jillesvangurp.searchdsls.mappingdsl

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.searchdsls.SearchEngineVariant.*
import com.jillesvangurp.searchdsls.VariantRestriction
import kotlin.reflect.KProperty

/** The element encodings used by Elasticsearch dense vectors. */
enum class DenseVectorElementType { float, bfloat16, byte, bit }

/** Elasticsearch vector index algorithms and quantization formats. */
enum class DenseVectorIndexType {
    flat, int8_flat, int4_flat, bbq_flat, hnsw, int8_hnsw, int4_hnsw, bbq_hnsw, bbq_disk
}

/** Sets the element encoding of an Elasticsearch `dense_vector` field. */
fun FieldMappingConfig.denseVectorElementType(type: DenseVectorElementType) {
    this["element_type"] = type.name
}

/** Sets Elasticsearch vector index options. [block] accepts additional server-specific options. */
fun FieldMappingConfig.denseVectorIndexOptions(
    type: DenseVectorIndexType,
    m: Int? = null,
    efConstruction: Int? = null,
    oversample: Double? = null,
    block: JsonDsl.() -> Unit = {}
) {
    this["index_options"] = JsonDsl().apply {
        this["type"] = type.name
        m?.let { this["m"] = it }
        efConstruction?.let { this["ef_construction"] = it }
        oversample?.let { this["rescore_vector"] = mapOf("oversample" to it) }
        block()
    }
}

/** Maps externally generated token weights in Elasticsearch. */
@VariantRestriction(ES8, ES9)
fun FieldMappings.sparseVector(name: String, block: FieldMappingConfig.() -> Unit = {}) =
    field(name, "sparse_vector", block)

/** Maps externally generated token weights in Elasticsearch. */
@VariantRestriction(ES8, ES9)
fun FieldMappings.sparseVector(property: KProperty<*>, block: FieldMappingConfig.() -> Unit = {}) =
    sparseVector(property.name, block)

/** Configures the default Elasticsearch query-time pruning for a `sparse_vector` field. */
@VariantRestriction(ES9)
fun FieldMappingConfig.sparseVectorIndexOptions(
    prune: Boolean = true,
    tokensFreqRatioThreshold: Int? = null,
    tokensWeightThreshold: Double? = null
) {
    require(prune || (tokensFreqRatioThreshold == null && tokensWeightThreshold == null)) {
        "Token thresholds require pruning to be enabled"
    }
    this["index_options"] = JsonDsl().apply {
        this["prune"] = prune
        if (tokensFreqRatioThreshold != null || tokensWeightThreshold != null) {
            this["pruning_config"] = JsonDsl().apply {
                tokensFreqRatioThreshold?.let { this["tokens_freq_ratio_threshold"] = it }
                tokensWeightThreshold?.let { this["tokens_weight_threshold"] = it }
            }
        }
    }
}

/** Maps several vectors per document for Elasticsearch late-interaction rescoring. */
@VariantRestriction(ES8, ES9)
fun FieldMappings.rankVectors(
    name: String,
    dimensions: Int,
    elementType: DenseVectorElementType? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "rank_vectors") {
    this["dims"] = dimensions
    elementType?.let { this["element_type"] = it.name }
    block()
}

/** Maps text embedded by an Elasticsearch inference endpoint at indexing and query time. */
@VariantRestriction(ES8, ES9)
fun FieldMappings.semanticText(
    name: String,
    inferenceId: String? = null,
    searchInferenceId: String? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "semantic_text") {
    inferenceId?.let { this["inference_id"] = it }
    searchInferenceId?.let { this["search_inference_id"] = it }
    block()
}

/** Maps text or multimodal input using an Elasticsearch `embedding` inference endpoint. */
@VariantRestriction(ES9)
fun FieldMappings.elasticSemantic(
    name: String,
    inferenceId: String,
    searchInferenceId: String? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "semantic") {
    this["inference_id"] = inferenceId
    searchInferenceId?.let { this["search_inference_id"] = it }
    block()
}

/** Maps a dense embedding in OpenSearch. Enable [IndexSettings.knn] for approximate search. */
@VariantRestriction(OS1, OS2, OS3)
fun FieldMappings.knnVector(
    name: String,
    dimension: Int,
    dataType: String? = null,
    spaceType: String? = null,
    mode: String? = null,
    compressionLevel: String? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "knn_vector") {
    this["dimension"] = dimension
    dataType?.let { this["data_type"] = it }
    spaceType?.let { this["space_type"] = it }
    mode?.let { this["mode"] = it }
    compressionLevel?.let { this["compression_level"] = it }
    block()
}

/** Maps a dense embedding in OpenSearch. Enable [IndexSettings.knn] for approximate search. */
@VariantRestriction(OS1, OS2, OS3)
fun FieldMappings.knnVector(
    property: KProperty<*>,
    dimension: Int,
    dataType: String? = null,
    spaceType: String? = null,
    mode: String? = null,
    compressionLevel: String? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = knnVector(property.name, dimension, dataType, spaceType, mode, compressionLevel, block)

/** Selects an OpenSearch dense or sparse index algorithm and its engine-specific parameters. */
fun FieldMappingConfig.vectorMethod(
    name: String,
    engine: String? = null,
    spaceType: String? = null,
    parameters: Map<String, Any>? = null
) {
    this["method"] = JsonDsl().apply {
        this["name"] = name
        engine?.let { this["engine"] = it }
        spaceType?.let { this["space_type"] = it }
        parameters?.let { this["parameters"] = it }
    }
}

/** Maps sparse embeddings for SEISMIC search in OpenSearch 3.3 and later. */
@VariantRestriction(OS3)
fun FieldMappings.opensearchSparseVector(
    name: String,
    engine: String? = null,
    parameters: Map<String, Any>? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "sparse_vector") {
    vectorMethod("seismic", engine, parameters = parameters)
    block()
}

/** Maps input embedded by a deployed OpenSearch model. */
@VariantRestriction(OS3)
fun FieldMappings.opensearchSemantic(
    name: String,
    modelId: String,
    searchModelId: String? = null,
    rawFieldType: String? = null,
    block: FieldMappingConfig.() -> Unit = {}
) = field(name, "semantic") {
    this["model_id"] = modelId
    searchModelId?.let { this["search_model_id"] = it }
    rawFieldType?.let { this["raw_field_type"] = it }
    block()
}
