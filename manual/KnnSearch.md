# Dense, Sparse, and Hybrid Vector Search

| [KT Search Manual](README.md) | Previous: [Creating Data Streams](DataStreams.md) | Next: [Extending the Json DSLs](ExtendingTheDSL.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |

---                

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

```python
import json
from pathlib import Path

from sentence_transformers import SentenceTransformer, SparseEncoder

texts = [
  "Apple crumble with a crisp oat topping",
  "Roast chicken with rice and vegetables",
  "Lemon and blueberry muffins",
]
query = "fruit dessert with oats"

dense = SentenceTransformer("sentence-transformers/all-MiniLM-L6-v2")
sparse = SparseEncoder(
  "opensearch-project/opensearch-neural-sparse-encoding-doc-v3-distill",
)


def token_weights(embedding):
  embedding = embedding.coalesce()
  return {
    str(token_id): round(weight, 6)
    for token_id, weight in zip(
      embedding.indices()[0].tolist(), embedding.values().tolist()
    )
    if round(weight, 6) > 0
  }


# The dense model uses the same encoder for documents and queries.
dense_docs = dense.encode(texts, normalize_embeddings=True).tolist()
dense_query = dense.encode(query, normalize_embeddings=True).tolist()
# The sparse model uses a different encoder for each side of the search.
sparse_docs = sparse.encode_document(texts, max_active_dims=64)
sparse_query = sparse.encode_query(query)

example = {
  "documents": [
    {
      "text": text,
      "embedding": [round(x, 6) for x in vector],
      "tokens": token_weights(tokens),
    }
    for text, vector, tokens in zip(texts, dense_docs, sparse_docs)
  ],
  "query": query,
  "embedding": [round(x, 6) for x in dense_query],
  "tokens": token_weights(sparse_query),
}
Path("vector-example.json").write_text(
  json.dumps(example, indent=2) + "\n", encoding="utf-8"
)
```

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

```kotlin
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
```

Run the following inside a suspend function.

```kotlin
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
```

This prints:

```text
Query: fruit dessert with oats
Dense: Apple crumble with a crisp oat topping
Sparse: Apple crumble with a crisp oat topping
```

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

## Combine keyword and vector results

Reciprocal rank fusion (RRF) combines the positions of hits in each result
list. It works when keyword, dense, and sparse queries produce scores on
different scales. `rankWindowSize` on Elasticsearch and `windowSize` for
OpenSearch inline fusion control how many candidates enter the combination.
Keep the window at least as large as the number of hits you want back.

### Elasticsearch

Add this search inside the suspend function above, after indexing. It uses
keyword, dense, and sparse retrievers. Check the subscription for RRF,
`linearRetriever(...)` for normalized weighted scores, and
`textSimilarityReranker(...)` for reranking a short list with a model.
[Elasticsearch retrievers](https://www.elastic.co/docs/reference/elasticsearch/rest-apis/retrievers)
· [Elastic subscriptions](https://www.elastic.co/subscriptions)

```kotlin
val combined = client.search(index) {
    resultSize = 3
    retriever = rrfRetriever(
        standardRetriever(match("text", input.query)),
        knnRetriever("embedding", input.embedding, k = 10, numCandidates = 30),
        standardRetriever(sparseVector("tokens", input.tokens)),
        rankWindowSize = 10
    )
}
```

A retriever tree supplies the top hits for the request. Put the queries
inside it. On deployments without RRF, you can combine keyword and dense
scores using `query = match("text", input.query)` together with a top-level
`knn = KnnQuery("embedding", input.embedding)`.
[Elasticsearch kNN search](https://www.elastic.co/docs/solutions/search/vector/knn)

### OpenSearch

On OpenSearch 2.19+, create an RRF pipeline once, then select it with the
`search_pipeline` request parameter. Use `normalizeHybridScores(...)` in
place of `rankHybridResults(...)` for score-based combination, available
from OpenSearch 2.10. You can set `defaultSearchPipeline` in index settings
if searches should use the pipeline by default.
[OpenSearch score ranker processor](https://docs.opensearch.org/latest/search-plugins/search-pipelines/score-ranker-processor/)

```kotlin
client.putSearchPipeline("recipe-rrf") { rankHybridResults() }
val combined = client.search(
    index,
    extraParameters = mapOf("search_pipeline" to "recipe-rrf")
) {
    resultSize = 3
    query = hybrid(
        match("text", input.query),
        opensearchKnn("embedding", input.embedding, k = 10),
        neuralSparse("tokens", input.tokens)
    )
}
```

On OpenSearch 3.10+, omit the pipeline and pass
`fusion = hybridRrfFusion(windowSize = 10)` to `hybrid(...)`. Use
`hybridScoreFusion(...)` for inline score normalization and combination.
[OpenSearch inline fusion](https://docs.opensearch.org/latest/vector-search/ai-search/hybrid-search/fusion-mode/)

## Run inference on the server

- **Elasticsearch.** Configure an inference endpoint, map a text field with
  `semanticText("body", inferenceId = "my-endpoint")`, and index the plain
  text into `body`. Then use `query = match("body", "fruit dessert")`.
  For indices created on Elasticsearch 9.5+, `elasticSemantic(...)` uses an
  `embedding` endpoint. To embed the query explicitly, use `elasticKnn(...)`
  with `ElasticQueryVector.textEmbedding(...)` or `ElasticQueryVector.embedding(...)`,
  depending on the inference task. On releases with the lookup builder,
  `ElasticQueryVector.lookup(index, id, path)` reuses an existing vector. For a sparse field, use
  `sparseVector("tokens", query = "fruit dessert", inferenceId = "my-elser")`.
  Pair the inference endpoint with the model used to generate that field's
  document embeddings. [Elasticsearch semantic text setup](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/semantic-text)
- **OpenSearch.** Deploy an ML model, create an ingest pipeline with the
  `text_embedding` processor, and map its output as a `knn_vector`. Query
  it with `neural("embedding", queryText = "fruit dessert", modelId = id)`.
  For sparse text, use a sparse encoding model and `neuralSparse(...)` with
  `queryText`. On OpenSearch 3.1+, `opensearchSemantic("body", modelId = id)`
  can generate document embeddings from text in `body`. Use `neural(...)`
  on the semantic field for dense or sparse inference, depending on the model. [OpenSearch inference setup](https://docs.opensearch.org/latest/vector-search/getting-started/auto-generated-embeddings/)
  · [OpenSearch semantic fields](https://docs.opensearch.org/latest/mappings/supported-field-types/semantic/)

## Rerank a candidate list

On Elasticsearch use `textSimilarityReranker(...)` around a child retriever.
On OpenSearch add `rerankWithCrossEncoder(modelId, "text")` to a search
pipeline and set `rerankQueryText(input.query)` in the search request. Both
approaches send the query and candidate text to a model for scoring. Keep the
initial candidate list short enough for your latency target.
[Elasticsearch text similarity reranking](https://www.elastic.co/docs/reference/elasticsearch/rest-apis/retrievers/text-similarity-reranker-retriever)
· [OpenSearch cross-encoder reranking](https://docs.opensearch.org/latest/search-plugins/search-relevance/rerank-cross-encoder/)

Late-interaction models such as ColBERT produce several vectors per document.
With an Elasticsearch subscription that includes Rank Vectors, map them
with `rankVectors(...)` and use `scriptScore(...)` with `maxSimDotProduct`
to score a small candidate set. OpenSearch can score
vectors stored in `_source` via `scriptScore(...)` with `lateInteractionScore`
on releases that support it. Use these functions with a multi-vector model.
The MiniLM vectors in the quickstart are single-vector embeddings.
[Elasticsearch rank vectors](https://www.elastic.co/docs/reference/elasticsearch/mapping-reference/rank-vectors)
· [OpenSearch script scoring](https://docs.opensearch.org/latest/query-dsl/specialized/script-score/#late-interaction-score)



---

| [KT Search Manual](README.md) | Previous: [Creating Data Streams](DataStreams.md) | Next: [Extending the Json DSLs](ExtendingTheDSL.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |