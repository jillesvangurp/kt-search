package com.jillesvangurp.ktsearch

import io.kotest.matchers.shouldBe
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test

class IsmIndexOperationsTest {
    @Test
    fun explainReadsManagedAndUnmanagedIndexes() = coRun {
        val rest = RecordingIsmClient(
            """{
                "events-1": {
                    "policy_id":"retention", "enabled":true,
                    "state":{"name":"hot","start_time":1},
                    "action":{"name":"rollover","failed":true,"index":0},
                    "step":{"name":"attempt_rollover","step_status":"failed"},
                    "info":{"message":"Rollover alias is missing"},
                    "policy":{"policy_id":"retention"}
                },
                "events-2":{"policy_id":null},
                "total_managed_indices":1
            }""",
        )
        val response = SearchClient(rest, Json).explainIsm("events-*", showPolicy = true)
        rest.method shouldBe HttpMethod.Get
        rest.path shouldBe listOf("_plugins", "_ism", "explain", "events-*")
        rest.parameters shouldBe mapOf("show_policy" to "true")
        response.totalManagedIndices shouldBe 1
        response.indexes.getValue("events-1") shouldBe IsmIndexStatus(
            policyId = "retention",
            enabled = true,
            state = IsmIndexStatus.State("hot"),
            action = IsmIndexStatus.Action("rollover", failed = true),
            step = IsmIndexStatus.Step("attempt_rollover", "failed"),
            policy = jsonObject("""{"policy_id":"retention"}"""),
            info = jsonObject("""{"message":"Rollover alias is missing"}"""),
        )
        response.indexes.getValue("events-2").policyId shouldBe null
    }

    @Test
    fun sendsIndexActionsAndReturnsPartialFailures() = coRun {
        val rest = RecordingIsmClient(
            """{
                "updated_indices":1,
                "failures":true,
                "failed_indices":[{"index_name":"events-2","index_uuid":"uuid-2","reason":"failed"}]
            }""",
        )
        val client = SearchClient(rest)
        val result = client.attachIsmPolicy("events-*", "retention")
        rest.assertPost("add", jsonObject("""{"policy_id":"retention"}"""))
        result.updatedIndices shouldBe 1
        result.failures shouldBe true
        result.failedIndices shouldBe listOf(IsmIndexMutationResponse.Failure("events-2", "uuid-2", "failed"))

        client.changeIsmPolicy("events-*", "new-retention", "warm", listOf("hot"))
        rest.assertPost(
            "change_policy",
            jsonObject("""{"policy_id":"new-retention","state":"warm","include":[{"state":"hot"}]}"""),
        )

        client.retryIsmIndex("events-*", "warm")
        rest.assertPost("retry", jsonObject("""{"state":"warm"}"""))
        client.retryIsmIndex("events-*")
        rest.assertPost("retry", null)

        client.detachIsmPolicy("events-*")
        rest.assertPost("remove", null)
    }
}

private fun jsonObject(json: String): JsonObject = Json.parseToJsonElement(json).jsonObject

private class RecordingIsmClient(private val response: String) : RestClient {
    lateinit var path: List<String>
    lateinit var method: HttpMethod
    var parameters: Map<String, Any>? = null
    var body: JsonObject? = null

    override suspend fun nextNode() = Node("localhost", 9200)
    override fun close() = Unit

    override suspend fun doRequest(
        pathComponents: List<String>,
        httpMethod: HttpMethod,
        parameters: Map<String, Any>?,
        payload: String?,
        contentType: String,
        headers: Map<String, Any>?,
    ): RestResponse {
        path = pathComponents.flatMap { it.split('/') }.filter { it.isNotEmpty() }
        method = httpMethod
        this.parameters = parameters
        body = payload?.let(::jsonObject)
        return RestResponse.Status2XX.OK(response.encodeToByteArray())
    }

    fun assertPost(action: String, payload: JsonObject?) {
        method shouldBe HttpMethod.Post
        path shouldBe listOf("_plugins", "_ism", action, "events-*")
        body shouldBe payload
    }
}
