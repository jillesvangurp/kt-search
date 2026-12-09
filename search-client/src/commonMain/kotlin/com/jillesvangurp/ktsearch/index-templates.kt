@file:Suppress("unused")

package com.jillesvangurp.ktsearch

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.json
import com.jillesvangurp.jsondsl.withJsonDsl
import com.jillesvangurp.searchdsls.mappingdsl.IndexSettingsAndMappingsDSL
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

class ComponentTemplate: JsonDsl() {
    var template by property("template",defaultValue = IndexSettingsAndMappingsDSL())
}

suspend fun SearchClient.updateComponentTemplate(templateId: String, block: IndexSettingsAndMappingsDSL.()->Unit): JsonObject {
    return restClient.put {
        path("_component_template",templateId)
        body = ComponentTemplate().also {
            it.template.apply(block)
        }.json(true)
    }.parseJsonObject()
}

suspend fun SearchClient.deleteComponentTemplate(templateId: String): JsonObject {
    return restClient.delete {
        path("_component_template",templateId)
    }.parseJsonObject()
}

class IndexTemplate: JsonDsl() {
    var indexPatterns by property("index_patterns",defaultValue = listOf<String>())
    var dataStream by property<JsonDsl>()
    var composedOf by property("composed_of",defaultValue = listOf<String>())
    var priority by property("priority",defaultValue = 300)
    var meta by property<Map<String,String>>(customPropertyName = "_meta")

    /** Configure inline mappings, settings and aliases for this template. */
    fun template(block: IndexSettingsAndMappingsDSL.() -> Unit) {
        this["template"] = IndexSettingsAndMappingsDSL().apply(block)
    }

    /** Mark this as a data stream template, optionally naming its timestamp field on OpenSearch. */
    fun dataStream(timestampField: String? = null) {
        dataStream = withJsonDsl {
            if (timestampField != null) {
                this["timestamp_field"] = withJsonDsl { this["name"] = timestampField }
            }
        }
    }
}

suspend fun SearchClient.createIndexTemplate(templateId: String, block: IndexTemplate.() -> Unit): JsonObject {
    return restClient.put {
        path("_index_template", templateId)
        body = IndexTemplate().apply(block).json(true)
    }.parseJsonObject()
}

suspend fun SearchClient.deleteIndexTemplate(templateId: String): JsonObject {
    return restClient.delete {
        path("_index_template", templateId)
    }.parseJsonObject()
}

suspend fun SearchClient.createDataStream(name: String): JsonObject {
    return restClient.put {
        path("_data_stream", name)
    }.parseJsonObject()
}

suspend fun SearchClient.exists(name: String): Boolean {
    restClient.head {
        path(name)
    }.let {
        if(it.status<300) {
            return true
        } else if(it.status==404) {
            return false
        } else {
            throw it.asResult().exceptionOrNull()?: error("should have an exception")
        }
    }
}
suspend fun SearchClient.deleteDataStream(name: String): JsonObject {
    return restClient.delete {
        path("_data_stream", name)
    }.parseJsonObject()
}

/** Data streams returned by [getDataStreams]. */
@Serializable
data class DataStreamsResponse(
    @SerialName("data_streams") val dataStreams: List<DataStream>,
)

/** Data stream metadata, with the current write index last in [indices]. */
@Serializable
data class DataStream(
    val name: String,
    val generation: Long,
    val indices: List<BackingIndex>,
    @SerialName("timestamp_field") val timestampField: TimestampField,
) {
    @Serializable
    data class BackingIndex(
        @SerialName("index_name") val name: String,
        @SerialName("index_uuid") val uuid: String,
    )

    @Serializable
    data class TimestampField(val name: String)
}

/** Fetch data stream metadata. Omit [name] to list all visible data streams. */
suspend fun SearchClient.getDataStreams(name: String? = null): DataStreamsResponse =
    restClient.get {
        path("_data_stream", name)
    }.parse(DataStreamsResponse.serializer(), json)

/** Result of rolling over the current write index of a data stream or alias. */
@Serializable
data class RolloverResponse(
    val acknowledged: Boolean,
    @SerialName("shards_acknowledged") val shardsAcknowledged: Boolean,
    @SerialName("old_index") val oldIndex: String,
    @SerialName("new_index") val newIndex: String,
    @SerialName("rolled_over") val rolledOver: Boolean,
)

/** Create a new write index for [target] unconditionally. */
suspend fun SearchClient.rollover(target: String): RolloverResponse =
    restClient.post {
        path(target, "_rollover")
    }.parse(RolloverResponse.serializer(), json)
