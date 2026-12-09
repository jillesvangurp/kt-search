# Compatibility

| [KT Search Manual](README.md) | Previous: [Getting Started](GettingStarted.md) | Next: [Client Configuration](ClientConfiguration.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |

---                

## Kotlin targets and test coverage

The JVM client targets Java 17 or newer. In release 2.10.2,
`search-client` also publishes JS, Wasm/JS, macOS (Arm64 and x64),
Linux x64, Windows x64, and iOS targets for Arm64 devices and Arm64 or x64
simulators. That release publishes a Linux Arm64 artifact for `search-dsls`.

Check the Gradle metadata for your version when selecting a target.
[Client 2.10.2 metadata](https://maven.tryformation.com/releases/com/jillesvangurp/search-client/2.10.2/search-client-2.10.2.module)
and [DSL 2.10.2 metadata](https://maven.tryformation.com/releases/com/jillesvangurp/search-dsls/2.10.2/search-dsls-2.10.2.module)
list the artifacts. The
[first-search build](https://github.com/jillesvangurp/kt-search/blob/master/examples/first-search/build.gradle.kts)
pins a JVM setup you can run as-is.

The [CI engine matrix](https://github.com/jillesvangurp/kt-search/actions/workflows/deploy-docs-and-test.yml)
runs the client JVM integration suite against Elasticsearch 7, 8, and 9 and
OpenSearch 1, 2, and 3. Individual tests skip unsupported features. The
main CI workflow skips JS and Wasm runtime tests. The six-engine matrix
describes JVM test coverage.

## Check the feature you need

| Feature | Engine details |
| --- | --- |
| [PIT paging](DeepPaging.md) | The client accepts Elasticsearch 7–9 and OpenSearch 2–3. Your server release must have a PIT API. The OpenSearch page helper requires a unique sortable field per index. Use scroll on OpenSearch 1. |
| [Geo-grid queries](GeoQueries.md) | The `geo_grid` query example targets Elasticsearch 8 and 9. |
| [Vector search](KnnSearch.md) | The manual covers Elasticsearch and OpenSearch separately, with a shared embedding recipe. Check the version requirements for sparse search, hybrid ranking, and inference. |
| [Data streams and retention](DataStreams.md) | The manual shows Elasticsearch ILM and OpenSearch ISM policies. The [Logback appender](https://github.com/jillesvangurp/kt-search/tree/master/kt-search-lib-logback) also provides OpenSearch 3 ISM setup. |

See the [client API](https://jillesvangurp.github.io/kt-search/api/) and
[DSL API](https://jillesvangurp.github.io/kt-search/dsl-api/) for individual
types and functions. For other endpoints, see [Extending the DSL](ExtendingTheDSL.md).



---

| [KT Search Manual](README.md) | Previous: [Getting Started](GettingStarted.md) | Next: [Client Configuration](ClientConfiguration.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |