# KT Search

[![Tests and docs](https://github.com/jillesvangurp/kt-search/actions/workflows/deploy-docs-and-test.yml/badge.svg?branch=master)](https://github.com/jillesvangurp/kt-search/actions/workflows/deploy-docs-and-test.yml)

KT Search is a Kotlin Multiplatform client for Elasticsearch and OpenSearch.
Use it to index documents, build queries and aggregations with Kotlin DSLs,
and read results as Kotlin data classes.

- [Run your first search](https://jillesvangurp.github.io/kt-search/manual/GettingStarted.html)
  with a small JVM Gradle project and a local cluster.
- [Explore the Spring Boot demo](petstore-demo/README.md) to see filters,
  highlights, dashboard aggregations, and a separate search index in one app.
- [Check compatibility](https://jillesvangurp.github.io/kt-search/manual/Compatibility.html)
  for your engine and Kotlin target.
- [Install the CLI](ktsearch-cli/README.md) to inspect a cluster, query an index,
  or run maintenance from the shell.

## A Kotlin query

```kotlin
val search = SearchDSL().apply {
  query = bool {
    must(match("title", "apple"))
    filter(term("category", "recipes"))
  }
}
```

This query matches `apple` in the analyzed title and requires an exact
category of `recipes`. Pass the DSL to `SearchClient.search` or render it
as JSON for your own HTTP client.

## Documentation

- [Manual](https://jillesvangurp.github.io/kt-search/manual/)
  · [Client API](https://jillesvangurp.github.io/kt-search/api/)
  · [DSL API](https://jillesvangurp.github.io/kt-search/dsl-api/)
- [Connect to a cluster](https://jillesvangurp.github.io/kt-search/manual/ClientConfiguration.html)
  with HTTPS, API keys, or AWS SigV4.
- [Bulk index documents](https://jillesvangurp.github.io/kt-search/manual/BulkIndexing.html),
  [aggregate results](https://jillesvangurp.github.io/kt-search/manual/Aggregations.html),
  or [page through large result sets](https://jillesvangurp.github.io/kt-search/manual/DeepPaging.html).
- [Extend the DSL](https://jillesvangurp.github.io/kt-search/manual/ExtendingTheDSL.html)
  with operators and endpoints from your own plugins.

## Packages and tools

| Package or tool | Use it to |
| --- | --- |
| `search-client` | Send requests from Kotlin and parse results. |
| `search-dsls` | Build search and mapping JSON with your own HTTP client. |
| [`ktsearch`](ktsearch-cli/README.md) | Inspect and administer clusters from the shell on macOS and Linux. |
| [Logback appender](kt-search-lib-logback/README.md) | Send Logback events to Elasticsearch or OpenSearch from a JVM application. |
| [Alerts demo](kt-search-alerts-demo/README.md) | Try the experimental alert rules DSL. |

See the [release notes](https://github.com/jillesvangurp/kt-search/releases)
for changes by version. The project is licensed under the [MIT License](LICENSE).

## Contribute

See [CONTRIBUTING.md](CONTRIBUTING.md) to run tests or update the
generated documentation. Report issues or suggest changes in the
[issue tracker](https://github.com/jillesvangurp/kt-search/issues).

For consulting or training on search, see [Jilles van Gurp's website](https://www.jillesvangurp.com).

