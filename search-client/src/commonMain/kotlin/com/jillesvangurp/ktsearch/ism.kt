package com.jillesvangurp.ktsearch

import com.jillesvangurp.jsondsl.JsonDsl
import com.jillesvangurp.jsondsl.withJsonDsl
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonIgnoreUnknownKeys
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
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
        minSize: String? = null,
    ) {
        require(minIndexAge != null || minPrimaryShardSize != null || minDocCount != null || minSize != null) {
            "A rollover action requires a threshold"
        }
        actions += withJsonDsl {
            this["rollover"] = withJsonDsl {
                minIndexAge?.let { this["min_index_age"] = it }
                minPrimaryShardSize?.let { this["min_primary_shard_size"] = it }
                minDocCount?.let { this["min_doc_count"] = it }
                minSize?.let { this["min_size"] = it }
                this["prevent_empty_rollover"] = preventEmptyRollover
            }
        }
    }

    /** Block writes to the managed index. Use this after rollover on a data stream. */
    fun readOnly() {
        actions += withJsonDsl { this["read_only"] = emptyMap<String, String>() }
    }

    /** Set the number of replica copies per primary shard. */
    fun replicaCount(numberOfReplicas: Int) {
        require(numberOfReplicas >= 0) { "Replica count must be nonnegative" }
        actions += withJsonDsl {
            this["replica_count"] = withJsonDsl { this["number_of_replicas"] = numberOfReplicas }
        }
    }

    /** Merge each shard down to [maxNumSegments] segments. */
    fun forceMerge(maxNumSegments: Int) {
        require(maxNumSegments > 0) { "Max segment count must be positive" }
        actions += withJsonDsl {
            this["force_merge"] = withJsonDsl { this["max_num_segments"] = maxNumSegments }
        }
    }

    /** Delete the managed index and its documents when this action runs. */
    fun delete() {
        actions += withJsonDsl { this["delete"] = emptyMap<String, String>() }
    }

    /** Move to [stateName] after this state's actions and any configured conditions. */
    fun transitionTo(
        stateName: String,
        minIndexAge: String? = null,
        minRolloverAge: String? = null,
        minStateAge: String? = null,
        minDocCount: Long? = null,
        minSize: String? = null,
    ) {
        val conditions = withJsonDsl {
            minIndexAge?.let { this["min_index_age"] = it }
            minRolloverAge?.let { this["min_rollover_age"] = it }
            minStateAge?.let { this["min_state_age"] = it }
            minDocCount?.let { this["min_doc_count"] = it }
            minSize?.let { this["min_size"] = it }
        }
        transitions += withJsonDsl {
            this["state_name"] = stateName
            if (conditions.isNotEmpty()) this["conditions"] = conditions
        }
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

/** Index management state from the ISM Explain API. An unmanaged index has no [policyId]. */
@Serializable
@JsonIgnoreUnknownKeys
data class IsmIndexStatus(
    @SerialName("policy_id") val policyId: String? = null,
    val enabled: Boolean? = null,
    val state: State? = null,
    val action: Action? = null,
    val step: Step? = null,
    val policy: JsonObject? = null,
    val info: JsonObject? = null,
) {
    /** The currently active policy state. */
    @Serializable
    @JsonIgnoreUnknownKeys
    data class State(val name: String)

    /** The active operation and whether it has failed. */
    @Serializable
    @JsonIgnoreUnknownKeys
    data class Action(val name: String, val failed: Boolean? = null)

    /** Progress within the active operation. */
    @Serializable
    @JsonIgnoreUnknownKeys
    data class Step(val name: String, @SerialName("step_status") val status: String? = null)
}

/** The result of querying ISM status for one or more indexes. */
data class IsmExplainResponse(val indexes: Map<String, IsmIndexStatus>, val totalManagedIndices: Int?)

/** Read ISM state for [index], which can be a concrete name or index pattern. */
suspend fun SearchClient.explainIsm(index: String, showPolicy: Boolean? = null): IsmExplainResponse {
    val response = restClient.get {
        path("_plugins", "_ism", "explain", index)
        parameter("show_policy", showPolicy)
    }.parseJsonObject()
    val indexes = response.mapNotNull { (name, value) ->
        (value as? JsonObject)?.let { name to json.decodeFromJsonElement(IsmIndexStatus.serializer(), it) }
    }.toMap()
    return IsmExplainResponse(indexes, response["total_managed_indices"]?.jsonPrimitive?.intOrNull)
}

/** Read the applied policy ID for a concrete [index], or null if the index is unmanaged. */
suspend fun SearchClient.getAppliedIsmPolicy(index: String): String? =
    explainIsm(index).indexes[index]?.policyId

/** The ISM API reports per-index errors even when the HTTP request succeeds. */
@Serializable
data class IsmIndexMutationResponse(
    @SerialName("updated_indices") val updatedIndices: Int,
    val failures: Boolean,
    @SerialName("failed_indices") val failedIndices: List<Failure> = emptyList(),
) {
    /** An index whose requested operation could not be accepted. */
    @Serializable
    data class Failure(
        @SerialName("index_name") val indexName: String,
        @SerialName("index_uuid") val indexUuid: String? = null,
        val reason: String,
    )
}

/** Apply an existing policy to unmanaged indexes matching [index]. */
suspend fun SearchClient.attachIsmPolicy(index: String, policyId: String): IsmIndexMutationResponse =
    mutateIsmIndex("add", index, withJsonDsl { this["policy_id"] = policyId })

/** Queue a policy change. [state] selects the destination and [includeStates] filters the current states. */
suspend fun SearchClient.changeIsmPolicy(
    index: String,
    policyId: String,
    state: String? = null,
    includeStates: List<String> = emptyList(),
): IsmIndexMutationResponse = mutateIsmIndex("change_policy", index, withJsonDsl {
    this["policy_id"] = policyId
    state?.let { this["state"] = it }
    if (includeStates.isNotEmpty()) this["include"] = includeStates.map { mapOf("state" to it) }
})

/** Retry a failed managed action, optionally starting in [state]. */
suspend fun SearchClient.retryIsmIndex(index: String, state: String? = null): IsmIndexMutationResponse =
    mutateIsmIndex("retry", index, state?.let { withJsonDsl { this["state"] = it } })

/** Detach the policy while keeping the indexes and their documents. */
suspend fun SearchClient.detachIsmPolicy(index: String): IsmIndexMutationResponse =
    mutateIsmIndex("remove", index)

private suspend fun SearchClient.mutateIsmIndex(
    operation: String,
    index: String,
    body: JsonDsl? = null,
): IsmIndexMutationResponse = restClient.post {
    path("_plugins", "_ism", operation, index)
    if (body != null) json(body)
}.parse(IsmIndexMutationResponse.serializer(), json)

/** Remove a policy definition. Existing indexes and their documents are retained. */
suspend fun SearchClient.deleteIsmPolicy(id: String): JsonObject =
    restClient.delete {
        path("_plugins", "_ism", "policies", id)
    }.parseJsonObject()
