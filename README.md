# KT Search

[![Tests and docs](https://github.com/jillesvangurp/kt-search/actions/workflows/deploy-docs-and-test.yml/badge.svg?branch=master)](https://github.com/jillesvangurp/kt-search/actions/workflows/deploy-docs-and-test.yml)

KT Search is a Kotlin Multiplatform client for Elasticsearch and OpenSearch.
Use the same coroutine-based client for both engines. Define mappings, send
bulk writes, and build queries and aggregations with Kotlin DSLs. Read query
hits as Kotlin data classes or work directly with the JSON.

The client uses Ktor by default. You can configure your own HTTP transport or
use the query and mapping DSLs on their own to build request JSON. The
[compatibility guide](https://jillesvangurp.github.io/kt-search/manual/Compatibility.html)
covers JVM, JavaScript, Wasm, native targets, and engine-specific features.

## Index and search documents

The [first-search example](examples/first-search/README.md) creates
a temporary index, bulk indexes three books, and searches for
recipes with `apple` in the title. A second request uses an
aggregation to count books by category across the whole index.

With Java 17 or newer and an unauthenticated Elasticsearch or
OpenSearch cluster at `http://localhost:9200`, run this from the
repository root. See [Getting Started](https://jillesvangurp.github.io/kt-search/manual/GettingStarted.html)
for local cluster setup.

```bash
./gradlew -p examples/first-search run
```

```text
Apple pie
recipes: 2
gardening: 1
```

```kotlin
package example

import com.jillesvangurp.ktsearch.KtorRestClient
import com.jillesvangurp.ktsearch.Refresh
import com.jillesvangurp.ktsearch.SearchClient
import com.jillesvangurp.ktsearch.bulk
import com.jillesvangurp.ktsearch.createIndex
import com.jillesvangurp.ktsearch.deleteIndex
import com.jillesvangurp.ktsearch.index
import com.jillesvangurp.ktsearch.parseHits
import com.jillesvangurp.ktsearch.parsedBuckets
import com.jillesvangurp.ktsearch.search
import com.jillesvangurp.ktsearch.termsResult
import com.jillesvangurp.searchdsls.querydsl.TermsAgg
import com.jillesvangurp.searchdsls.querydsl.agg
import com.jillesvangurp.searchdsls.querydsl.bool
import com.jillesvangurp.searchdsls.querydsl.match
import com.jillesvangurp.searchdsls.querydsl.term
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.Serializable
import java.util.UUID

@Serializable
data class Book(val title: String, val category: String)

data class BookSearchResult(val title: String, val counts: Map<String, Long>)

fun main() = runBlocking {
  val port = System.getenv("KTSEARCH_PORT")?.toInt() ?: 9200
  val client = SearchClient(KtorRestClient(port = port))
  try {
    val result = firstSearch(client)
    println(result.title)
    result.counts.forEach { (category, count) ->
      println("$category: $count")
    }
  } finally {
    client.close()
  }
}

suspend fun firstSearch(client: SearchClient): BookSearchResult {
  val index = "kt-search-first-${UUID.randomUUID()}"
  client.createIndex(index) {
    settings {
      shards = 1
      replicas = 0
    }
    mappings {
      text(Book::title)
      keyword(Book::category)
    }
  }
  try {
    client.bulk(refresh = Refresh.WaitFor) {
      index(doc = Book("Apple pie", "recipes"), index = index)
      index(doc = Book("Apple trees", "gardening"), index = index)
      index(doc = Book("Banana bread", "recipes"), index = index)
    }
    val results = client.search(index) {
      query = bool {
        must(match(Book::title, "apple"))
        filter(term(Book::category, "recipes"))
      }
    }
    val title = results.parseHits<Book>().single().title
    val categories = client.search(index) {
      resultSize = 0
      agg("by_category", TermsAgg(Book::category))
    }
    val counts = categories.aggregations.termsResult("by_category")
      .parsedBuckets.associate { it.parsed.key to it.parsed.docCount }
    return BookSearchResult(title, counts)
  } finally {
    client.deleteIndex(index)
  }
}
```

`match` searches the analyzed title, and `term` filters on the
exact category. The aggregation sets `resultSize = 0` because it
only needs the category counts. Both requests use `client.search`
with a trailing DSL block.

For a running app that combines facets with
full-text search and highlighting, see the [Petstore Spring Boot demo](petstore-demo/README.md).

## Add KT Search to your project

The example uses the released `search-client` artifact from the
FORMATION Maven repository. This is its JVM Gradle build. The
Kotlin serialization plugin generates the serializer for `Book`.

```kotlin
plugins {
  application
  kotlin("jvm") version "2.4.21"
  kotlin("plugin.serialization") version "2.4.21"
}

repositories {
  mavenCentral()
  maven("https://maven.tryformation.com/releases") {
    content { includeGroup("com.jillesvangurp") }
  }
}

dependencies {
  implementation("com.jillesvangurp:search-client:2.10.2")
}

java {
  sourceCompatibility = JavaVersion.VERSION_17
  targetCompatibility = JavaVersion.VERSION_17
}

kotlin {
  compilerOptions {
    jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
  }
}

application {
  mainClass.set("example.FirstSearchKt")
}
```

### Maven on the JVM

Add `https://maven.tryformation.com/releases` to your Maven repositories and
use `com.jillesvangurp:search-client-jvm`. Use the version from the Gradle
example above or a later release you have verified with your Kotlin compiler.
The JVM artifact brings in the search DSL and the default Ktor transport at
runtime. Declare Ktor APIs directly if your application configures its own
`HttpClient`.

For only the query and mapping DSLs, use `search-dsls` in Gradle or
`search-dsls-jvm` in Maven.

## Documentation and examples

- [Manual](https://jillesvangurp.github.io/kt-search/manual/)
  · [Client API](https://jillesvangurp.github.io/kt-search/api/)
  · [DSL API](https://jillesvangurp.github.io/kt-search/dsl-api/)
- [Connect to a cluster](https://jillesvangurp.github.io/kt-search/manual/ClientConfiguration.html)
  with HTTPS, API keys, or AWS SigV4.
- [Manage index mappings and aliases](https://jillesvangurp.github.io/kt-search/manual/IndexManagement.html),
  [bulk index documents](https://jillesvangurp.github.io/kt-search/manual/BulkIndexing.html),
  or use an [IndexRepository](https://jillesvangurp.github.io/kt-search/manual/IndexRepository.html)
  for typed operations on a single index.
- Build [aggregations](https://jillesvangurp.github.io/kt-search/manual/Aggregations.html),
  [page through results](https://jillesvangurp.github.io/kt-search/manual/DeepPaging.html),
  or run [vector and hybrid searches](https://jillesvangurp.github.io/kt-search/manual/KnnSearch.html).
- [Extend the DSL](https://jillesvangurp.github.io/kt-search/manual/ExtendingTheDSL.html)
  with operators and endpoints from your own plugins.
- Use [Kotlin scripts](https://jillesvangurp.github.io/kt-search/manual/Scripting.html)
  or a [Jupyter notebook with the Kotlin kernel](jupyter-example/README.md).

## Packages and tools

| Package or tool | Use it to |
| --- | --- |
| `search-client` | Send requests from Kotlin and parse results. |
| `search-dsls` | Build search and mapping JSON with your own HTTP client. |
| [`ktsearch`](ktsearch-cli/README.md) | Inspect and administer clusters from the shell on macOS and Linux. |
| [Logback appender](kt-search-lib-logback/README.md) | Send Logback events to Elasticsearch or OpenSearch from a JVM application. |
| [Alerts demo](kt-search-alerts-demo/README.md) | Try the experimental alert rules DSL. |

`ktsearch` ships as native binaries for macOS and Linux. For Homebrew:

```bash
brew tap jillesvangurp/tap https://github.com/jillesvangurp/homebrew-tap
brew install ktsearch
```

Run `ktsearch top` to see live cluster and node health.

![ktsearch top showing cluster and node health](ktsearch-cli/images/ktsearch-top.webp)

See the [release notes](https://github.com/jillesvangurp/kt-search/releases)
for changes by version. The project is licensed under the [MIT License](LICENSE).

## Contribute

See [CONTRIBUTING.md](CONTRIBUTING.md) to run tests or update the
generated documentation. Report issues or suggest changes in the
[issue tracker](https://github.com/jillesvangurp/kt-search/issues).

For consulting or training on search, see [Jilles van Gurp's website](https://www.jillesvangurp.com).

