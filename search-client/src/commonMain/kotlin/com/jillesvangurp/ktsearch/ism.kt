package com.jillesvangurp.ktsearch

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.withJsonDsl
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** An OpenSearch Index State Management policy. */
class IsmPolicy : JsonDsl() {
    var description by property<String>()
    var defaultState by property<String>()
    private val states = mutableListOf<IsmState>()
    private val templates = mutableListOf<JsonDsl>()

    init {
        this["states"] = states
    }

    /** Apply this policy to newly created indexes matching [indexPatterns]. */
    fun template(vararg indexPatterns: String, priority: Int = 100) {
        templates += withJsonDsl {
            this["index_patterns"] = indexPatterns.toList()
            this["priority"] = priority
        }
        this["ism_template"] = templates
    }

    /** Add a named state with an empty action and transition list by default. */
    fun state(name: String, block: IsmState.() -> Unit = {}) {
        states += IsmState(name).apply(block)
    }
}

/** Ordered actions and transitions for a named ISM state. */
class IsmState internal constructor(name: String) : JsonDsl() {
    private val actions = mutableListOf<JsonDsl>()
    private val transitions = mutableListOf<JsonDsl>()

    init {
        this["name"] = name
        this["actions"] = actions
        this["transitions"] = transitions
    }

    /** Rollover when any configured threshold is reached. Age and size use OpenSearch units. */
    fun rollover(
        minIndexAge: String? = null,
        minPrimaryShardSize: String? = null,
        minDocCount: Long? = null,
        preventEmptyRollover: Boolean = true,
    ) {
        require(minIndexAge != null || minPrimaryShardSize != null || minDocCount != null) {
            "A rollover action requires a threshold"
        }
        actions += withJsonDsl {
            this["rollover"] = withJsonDsl {
                minIndexAge?.let { this["min_index_age"] = it }
                minPrimaryShardSize?.let { this["min_primary_shard_size"] = it }
                minDocCount?.let { this["min_doc_count"] = it }
                this["prevent_empty_rollover"] = preventEmptyRollover
            }
        }
    }

    /** Move to [stateName] once this state's actions complete. */
    fun transitionTo(stateName: String) {
        transitions += withJsonDsl { this["state_name"] = stateName }
    }
}

/** An ISM policy definition and the revision needed for optimistic updates. */
@Serializable
data class IsmPolicyRecord(
    @SerialName("_id") val id: String,
    @SerialName("_seq_no") val sequenceNumber: Long,
    @SerialName("_primary_term") val primaryTerm: Long,
    val policy: JsonObject,
)

/** Read an OpenSearch policy and its current revision. */
suspend fun SearchClient.getIsmPolicy(id: String): IsmPolicyRecord =
    restClient.get {
        path("_plugins", "_ism", "policies", id)
    }.parse(IsmPolicyRecord.serializer(), json)

/** Create a policy or update the policy at [previous]'s exact revision. */
suspend fun SearchClient.putIsmPolicy(
    id: String,
    previous: IsmPolicyRecord? = null,
    block: IsmPolicy.() -> Unit,
): IsmPolicyRecord {
    require(previous == null || previous.id == id) { "Policy revision belongs to a different policy" }
    return restClient.put {
        path("_plugins", "_ism", "policies", id)
        parameter("if_seq_no", previous?.sequenceNumber)
        parameter("if_primary_term", previous?.primaryTerm)
        json(withJsonDsl { this["policy"] = IsmPolicy().apply(block) })
    }.parse(IsmPolicyRecord.serializer(), json)
}

/** Read the applied policy ID for a concrete [index], or null if the index is unmanaged. */
suspend fun SearchClient.getAppliedIsmPolicy(index: String): String? =
    restClient.get {
        path("_plugins", "_ism", "explain", index)
    }.parseJsonObject().getValue(index).jsonObject["policy_id"]?.jsonPrimitive?.contentOrNull

/** Remove a policy definition. Existing indexes and their documents are retained. */
suspend fun SearchClient.deleteIsmPolicy(id: String): JsonObject =
    restClient.delete {
        path("_plugins", "_ism", "policies", id)
    }.parseJsonObject()
