# KT Search Manual

KT Search is a Kotlin Multiplatform client for Elasticsearch and OpenSearch.
Use the same coroutine-based client for both engines. Define mappings, send
bulk writes, and build queries and aggregations with Kotlin DSLs. Read query
hits as Kotlin data classes or work directly with the JSON.

## Table of contents

### Introduction

[What is KT Search](WhatIsKtSearch.md)

[Getting Started](GettingStarted.md)

[Compatibility](Compatibility.md)

[Client Configuration](ClientConfiguration.md)

[Indices, Settings, Mappings, and Aliases](IndexManagement.md)

### Search

[Search and Queries](Search.md)

[Text Queries](TextQueries.md)

[Term Level Queries](TermLevelQueries.md)

[Compound Queries](CompoundQueries.md)

[Geo Spatial Queries](GeoQueries.md)

[Specialized Queries](SpecializedQueries.md)

[Aggregations](Aggregations.md)

[Deep Paging Using search_after and scroll](DeepPaging.md)

[Join Queries](JoinQueries.md)

[Highlighting](Highlighting.md)

[Reusing your Query logic](ReusableSearchQueries.md)

### Indices and Documents

[Deleting by query](DeleteByQuery.md)

[Document Manipulation](DocumentManipulation.md)

[Index Repository](IndexRepository.md)

[Efficiently Ingest Content Using Bulk Indexing](BulkIndexing.md)

[Creating Data Streams](DataStreams.md)

### Advanced Topics

[Dense, Sparse, and Hybrid Vector Search](KnnSearch.md)

[Extending the Json DSLs](ExtendingTheDSL.md)

[Using Kotlin Scripting](Scripting.md)

[Jupyter Notebooks](Jupyter.md)

[Migrating from the old Es Kotlin Client](Migrating.md)

## About this Manual

The manual includes examples compiled with the documentation build.
Examples that call a cluster run against a local test fixture. Some
configuration snippets show settings for services that need credentials
or a separate cluster.

See [Contributing](https://github.com/jillesvangurp/kt-search/blob/master/CONTRIBUTING.md)
for how to regenerate the manual.

## Related projects

- [kt-search-kts](https://github.com/jillesvangurp/kt-search-kts)
  adds argument parsing and connection options for Kotlin scripts.
- [Logback appender](https://github.com/jillesvangurp/kt-search/tree/master/kt-search-lib-logback)
  sends Logback events to Elasticsearch or OpenSearch.
- [Full-stack Kotlin demo](https://github.com/formation-res/kt-fullstack-demo)
  is the example from the July 2022 Kotlin Virtual User Group talk.
- [es-kotlin-client](https://github.com/jillesvangurp/es-kotlin-client)
  is the predecessor to KT Search and is no longer maintained.
- [Rankquest Studio](https://rankquest.jillesvangurp.com)
  runs relevance tests against a search API.
- [querylight](https://github.com/jillesvangurp/querylight)
  is an in-memory search engine you can embed in Kotlin applications.

