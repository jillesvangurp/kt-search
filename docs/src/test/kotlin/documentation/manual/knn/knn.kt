package documentation.manual.knn

import com.jillesvangurp.ktsearch.*
import com.jillesvangurp.searchdsls.SearchEngineFamily
import com.jillesvangurp.searchdsls.mappingdsl.*
import com.jillesvangurp.searchdsls.querydsl.*
import documentation.manual.search.client
import documentation.printStdOut
import documentation.sourceGitRepository
import io.kotest.matchers.string.shouldContain
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.UUID

val knnMd = sourceGitRepository.md {
    +"""
        Dense search compares fixed-length numeric embeddings. Sparse search
        compares weighted tokens, including terms the model learned to associate
        with the input. Hybrid search combines result lists from these methods
        or from a regular keyword query.

        ## Generate embeddings locally

        This example uses the two models from the [Querylight TS demo](https://github.com/formation-res/querylight-ts/blob/main/docs/demo/ask-the-docs-end-to-end.md).
        [MiniLM](https://huggingface.co/sentence-transformers/all-MiniLM-L6-v2)
        generates 384-dimensional English sentence embeddings. Querylight TS
        runs the [ONNX conversion](https://huggingface.co/Xenova/all-MiniLM-L6-v2)
        in the browser with mean pooling and normalization. The
        [OpenSearch sparse encoder](https://huggingface.co/opensearch-project/opensearch-neural-sparse-encoding-doc-v3-distill)
        expands documents into weighted tokens. It encodes the query with
        a lighter lookup using the same token IDs.

        Save the following as `embed.py` and run
        `uv run --python 3.12 --with 'sentence-transformers>=5.2,<6' embed.py`.
        The first run downloads both models. It writes `vector-example.json`
        in the current directory. You can also use the
        [bundled output](https://github.com/jillesvangurp/kt-search/blob/master/docs/src/test/resources/vector-example.json).
    """.trimIndent()
    mdCodeBlock(
        File("src/test/kotlin/documentation/manual/knn/embed.py").readText().trimEnd(),
        type = "python"
    )

    +"""
        Each document and the query have an `embedding` array and a `tokens`
        object. Keep the model, token vocabulary, normalization, and preprocessing
        consistent between indexing and querying. For an asymmetric model, use its
        document and query encoders as shown. Changing models requires regenerating
        the stored vectors. For multilingual documents, try
        [multilingual-e5-small](https://huggingface.co/intfloat/multilingual-e5-small)
        and follow its `query:` and `passage:` prefix conventions.

        ## Index and search the same data on either engine

        Use Elasticsearch 8.15+ or OpenSearch 2.11+ for the dense and sparse
        example. It uses `dense_vector` and `sparse_vector` on Elasticsearch,
        and `knn_vector` and `rank_features` on OpenSearch. OpenSearch 3.3+ can
        also index sparse vectors with the `opensearchSparseVector()` mapping.

        Put the following code in a JVM project with `search-client` and the
        Kotlin serialization plugin. Use a new index name each time you run
        the example. See [Client Configuration](ClientConfiguration.md) for
        connecting to your cluster.
    """.trimIndent()
    mdCodeBlock(
        """
        import com.jillesvangurp.ktsearch.*
        import com.jillesvangurp.searchdsls.SearchEngineFamily
        import com.jillesvangurp.searchdsls.mappingdsl.*
        import com.jillesvangurp.searchdsls.querydsl.*
        import kotlinx.serialization.Serializable
        import kotlinx.serialization.json.Json
        import kotlinx.serialization.json.jsonPrimitive
        import java.io.File

        val client = SearchClient()
        val embeddingJson = File("vector-example.json").readText()
        val index = "vector-quickstart"
        """.trimIndent(),
        type = "kotlin"
    )
    +"Run the following inside a suspend function."
    val embeddingJson = checkNotNull(
        object {}.javaClass.getResourceAsStream("/vector-example.json")
    ).bufferedReader().use { it.readText() }
    val index = "vector-quickstart-${UUID.randomUUID()}"
    val output = example {
        @Serializable
        data class Passage(
            val text: String,
            val embedding: List<Double>,
            val tokens: Map<String, Double>
        )

        @Serializable
        data class VectorExample(
            val documents: List<Passage>,
            val query: String,
            val embedding: List<Double>,
            val tokens: Map<String, Double>
        )

        val input = Json.decodeFromString<VectorExample>(embeddingJson)
        val dimensions = input.embedding.size
        val family = client.engineInfo().variantInfo.variant.family
        val openSearch = family == SearchEngineFamily.Opensearch

        client.createIndex(index) {
            settings {
                shards = 1
                if (openSearch) knn = true
            }
            mappings {
                text("text")
                if (openSearch) {
                    knnVector("embedding", dimensions) {
                        vectorMethod("hnsw", "lucene", "cosinesimil")
                    }
                    rankFeatures("tokens")
                } else {
                    denseVector("embedding", dimensions, index = true)
                    sparseVector("tokens")
                }
            }
        }
        client.bulk(target = index, refresh = Refresh.True) {
            input.documents.forEach { create(it) }
        }

        val dense = client.search(index) {
            resultSize = 3
            query = if (openSearch) {
                opensearchKnn("embedding", input.embedding, k = 3)
            } else {
                elasticKnn("embedding", input.embedding, k = 3)
            }
        }
        val sparse = client.search(index) {
            resultSize = 3
            query = if (openSearch) {
                neuralSparse("tokens", queryTokens = input.tokens)
            } else {
                sparseVector("tokens", queryVector = input.tokens)
            }
        }
        val denseText = dense.searchHits.first().source
            ?.get("text")?.jsonPrimitive?.content
        val sparseText = sparse.searchHits.first().source
            ?.get("text")?.jsonPrimitive?.content
        println("Query: ${input.query}")
        println("Dense: $denseText")
        println("Sparse: $sparseText")
    }
    runBlocking { client.deleteIndex(index, ignoreUnavailable = true) }
    output.result.getOrThrow()
    output.stdOut shouldContain "Dense: Apple crumble with a crisp oat topping"
    output.stdOut shouldContain "Sparse: Apple crumble with a crisp oat topping"
    output.printStdOut(this)

    +"""
        Read the text from `_source`. Elasticsearch 9.2+ usually leaves the
        vectors out of `_source` on new indices. If you need them in a response,
        request them with `fields("embedding", "tokens")`. Set
        `excludeSourceVectors = false` in index settings if you need to
        preserve the exact input values. See [Elastic's vector storage guide](https://www.elastic.co/docs/deploy-manage/production-guidance/optimize-performance/approximate-knn-search#exclude-vectors-from-source).

        ## Filter and tune dense search

        On Elasticsearch, put `filter(...)` inside `elasticKnn { ... }` or
        `KnnQuery { ... }` to filter while selecting neighbors. Set `k` to the
        number of neighbors and increase `numCandidates` to trade extra work
        per shard for recall. `KnnQuery` remains the top-level `_search` option.
        Use `knnSearches(...)` for several top-level vector searches or
        `elasticKnn(...)` to use kNN as a query clause.

        On OpenSearch, use `filter(...)` inside `opensearchKnn { ... }` with
        Lucene or Faiss. Pass `maxDistance` or `minScore` in place of `k` for
        a radial search on a supported index. Set `methodParameters` for
        engine-specific tuning such as `ef_search` or `nprobes`.

        To reduce index memory, configure `denseVectorIndexOptions(...)` on
        Elasticsearch or `mode` and `compressionLevel` on an OpenSearch
        `knnVector(...)` mapping. Try oversampling with `rescoreVector(...)`
        on Elasticsearch or `rescore(...)` on OpenSearch. Check the engine's
        allowed combinations of data type, dimension, index method, and
        compression. Measure recall and latency before choosing settings.
        [Elasticsearch dense vector mapping](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/dense-vector)
        · [OpenSearch k-NN vector mapping](https://docs.opensearch.org/latest/mappings/supported-field-types/knn-vector/)

        Exact scoring is useful for a small candidate set or as a baseline
        for measuring recall. Use `opensearchExactKnn(...)` on OpenSearch.
        On Elasticsearch, use `scriptScore(...)` with an `exists` or other
        selective query and a Painless vector function such as
        `cosineSimilarity(params.vector, 'embedding') + 1.0`. On deployments
        that support the newer exact `dense_vector` query, use
        `elasticDenseVector(...)` directly. [Elasticsearch exact vector query](https://www.elastic.co/docs/reference/query-languages/query-dsl/query-dsl-dense-vector-query)

        ## Tune sparse search

        Use `sparseVector(...)` for new Elasticsearch mappings and queries.
        `text_expansion` and `weighted_tokens` are deprecated. Reindex older
        `rank_features` mappings into `sparse_vector` when migrating. For a
        larger index, pass `pruningConfig = SparseVectorPruning(...)` and
        measure the effect on recall. On releases that expose mapping-level
        pruning, use `sparseVectorIndexOptions(...)` to tune the field defaults.
        [Elasticsearch sparse vector queries](https://www.elastic.co/docs/reference/query-languages/query-dsl/query-dsl-sparse-vector-query)

        On OpenSearch, `neuralSparse(...)` searches both `rank_features` and
        the 3.3+ `sparse_vector` mapping. The latter uses SEISMIC and accepts
        `NeuralSparseMethodParameters` for `k`, `topN`, and `heapFactor`.
        [OpenSearch neural sparse queries](https://docs.opensearch.org/latest/query-dsl/specialized/neural-sparse/index/)
    """.trimIndent()

    includeMdFile("hybrid-and-inference.md")
}
