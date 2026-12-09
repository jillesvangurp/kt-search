package com.jillesvangurp.ktsearch

import com.jillesvangurp.searchdsls.SearchEngineVariant.OS3
import io.kotest.assertions.nondeterministic.eventually
import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import kotlin.test.Test
import kotlin.time.Duration.Companion.seconds
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

class DataStreamRecoveryTest : SearchTestBase() {
    @Test
    fun lostBulkResponseCanBeReconciledAcrossRollover() = coRun(timeout = 130.seconds) {
        onlyOn("Uses a custom data stream timestamp field", OS3) {
            val stream = randomIndexName()
            val alias = "$stream-read"
            val template = "$stream-template"
            val policy = "$stream-policy"
            val first = buildJsonObject {
                put("createdAt", "2026-12-01T10:00:00Z")
                put("workspace", "factory")
            }
            fun IsmPolicy.configure() {
                description = "Retain fixture records after rollover"
                defaultState = "write"
                template(stream, priority = 300)
                state("write") {
                    rollover(minIndexAge = "1d", minPrimaryShardSize = "20gb")
                    transitionTo("retained")
                }
                state("retained")
            }

            val revision = client.putIsmPolicy(policy) { configure() }
            client.getIsmPolicy(policy).sequenceNumber shouldBe revision.sequenceNumber
            client.putIsmPolicy(policy, revision) { configure() }
            shouldThrow<RestException> {
                client.putIsmPolicy(policy, revision) { configure() }
            }.status shouldBe 409

            client.createIndexTemplate(template) {
                indexPatterns = listOf(stream)
                dataStream(timestampField = "createdAt")
                template {
                    settings { replicas = 0 }
                    mappings {
                        date("createdAt")
                        keyword("workspace")
                    }
                    aliases(alias)
                }
            }

            try {
                client.createDataStream(stream)
                val before = client.getDataStreams(stream).dataStreams.single()
                before.timestampField.name shouldBe "createdAt"
                before.generation shouldBe 1L
                val initialIndex = before.indices.single()

                val unreliableClient = SearchClient(LoseSuccessfulBulkResponse(client.restClient, stream))
                shouldThrow<LostBulkResponse> {
                    unreliableClient.bulk(target = stream, refresh = Refresh.False) {
                        create(first, id = "stable-id")
                    }
                }

                val rollover = client.rollover(stream)
                rollover.acknowledged shouldBe true
                rollover.shardsAcknowledged shouldBe true
                rollover.rolledOver shouldBe true
                rollover.oldIndex shouldBe initialIndex.name

                val after = client.getDataStreams(stream).dataStreams.single()
                after.generation shouldBe 2L
                after.indices.first() shouldBe initialIndex
                after.indices.last().name shouldBe rollover.newIndex
                val recovered = client.mGet(realtime = true) {
                    after.indices.forEach { backing ->
                        doc {
                            index = backing.name
                            id = "stable-id"
                        }
                    }
                }.docs
                recovered.map { it.found } shouldBe listOf(true, false)
                recovered.first().source shouldBe first

                client.bulk(target = stream, failOnFirstError = true, refresh = Refresh.False) {
                    create(first, id = "second-id")
                }
                client.refresh(stream)
                client.search(alias) { }.searchHits.map { it.id }.toSet() shouldBe setOf("stable-id", "second-id")
                eventually(120.seconds) {
                    after.indices.map { client.getAppliedIsmPolicy(it.name) } shouldBe listOf(policy, policy)
                    val oldest = after.indices.first().name
                    val status = client.explainIsm(oldest, showPolicy = true).indexes[oldest]
                    status?.policyId shouldBe policy
                    status?.enabled shouldBe true
                    status?.policy?.get("policy_id")?.jsonPrimitive?.content shouldBe policy
                }
            } finally {
                runCatching { client.deleteDataStream(stream) }
                client.deleteIndexTemplate(template)
                client.deleteIsmPolicy(policy)
            }
        }
    }

    @Test
    fun existingIndexCanBeAttachedToAndDetachedFromRetention() = coRun {
        onlyOn("Exercises the OpenSearch ISM index actions", OS3) {
            val index = randomIndexName()
            val policy = "$index-policy"
            client.putIsmPolicy(policy) {
                description = "Retain existing indexes before expiration"
                defaultState = "retained"
                state("retained") {
                    readOnly()
                    replicaCount(0)
                    forceMerge(1)
                    transitionTo("expired", minIndexAge = "30d")
                }
                state("expired") { delete() }
            }
            try {
                client.createIndex(index, TestDocument.mapping)
                val attached = client.attachIsmPolicy(index, policy)
                attached.updatedIndices shouldBe 1
                attached.failures shouldBe false

                val rejected = client.attachIsmPolicy(index, policy)
                rejected.failures shouldBe true
                rejected.failedIndices.single().indexName shouldBe index

                val detached = client.detachIsmPolicy(index)
                detached.updatedIndices shouldBe 1
                detached.failures shouldBe false
                client.getAppliedIsmPolicy(index) shouldBe null
                client.search(index) { }.total shouldBe 0L
            } finally {
                runCatching { client.deleteIndex(index) }
                client.deleteIsmPolicy(policy)
            }
        }
    }
}

private class LostBulkResponse : IllegalStateException("Bulk write succeeded but the response was lost")

private class LoseSuccessfulBulkResponse(
    private val delegate: RestClient,
    private val stream: String,
) : RestClient by delegate {
    override suspend fun doRequest(
        pathComponents: List<String>,
        httpMethod: HttpMethod,
        parameters: Map<String, Any>?,
        payload: String?,
        contentType: String,
        headers: Map<String, Any>?,
    ): RestResponse {
        val response = delegate.doRequest(pathComponents, httpMethod, parameters, payload, contentType, headers)
        if (pathComponents.joinToString("/").trimStart('/') == "$stream/_bulk" && response.completedNormally) {
            val bulk = response.asResult().parse(BulkResponse.serializer())
            bulk.errors shouldBe false
            throw LostBulkResponse()
        }
        return response
    }
}
