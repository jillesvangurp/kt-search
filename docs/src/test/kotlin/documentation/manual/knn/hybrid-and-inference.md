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
