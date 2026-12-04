# Getting Started

| [KT Search Manual](README.md) | Previous: [What is KT Search](WhatIsKtSearch.md) | Next: [Compatibility](Compatibility.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |

---                

Run a Kotlin program that indexes three books, searches by title with
a category filter, and counts books by category. It deletes its
temporary index when it finishes.

You need Java 17 or newer and a local Elasticsearch or OpenSearch
cluster. The commands below use the Gradle wrapper in the
[KT Search repository](https://github.com/jillesvangurp/kt-search).

## Start a local cluster

If you already have a local cluster at `http://localhost:9200`
without authentication, continue to the next step. Otherwise
start a disposable Elasticsearch node with Docker. The port is
bound to your machine's loopback interface.

```bash
docker run --detach --rm --name kt-search-quickstart \
  -p 127.0.0.1:9200:9200 \
  -e discovery.type=single-node \
  -e xpack.security.enabled=false \
  -e 'ES_JAVA_OPTS=-Xms1g -Xmx1g' \
  docker.elastic.co/elasticsearch/elasticsearch:9.5.6
```

Wait until `curl -fsS http://localhost:9200` prints the cluster
information. For a cluster that requires HTTPS or credentials,
see [Client Configuration](ClientConfiguration.md).

## Run the example

From the repository root, run the
[first-search project](https://github.com/jillesvangurp/kt-search/tree/master/examples/first-search).
This project resolves KT Search from its Maven repository.

```bash
./gradlew -p examples/first-search run
```

The program prints the matching title followed by the counts.

```text
Apple pie
recipes: 2
gardening: 1
```

If you started the Docker container above, stop it with
`docker stop kt-search-quickstart`.

## Read the program

`title` is a text field for full-text search. `category` is a
keyword field for exact filters. The bulk call waits for a
refresh so the new books are visible to the search. The terms
aggregation returns one count per category across the whole index.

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

## Add KT Search to your project

The example's Gradle build uses the following configuration.
The Kotlin serialization plugin is needed here because the
program defines a `@Serializable` class.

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

## Next steps

- [Client Configuration](ClientConfiguration.md) for HTTPS, API keys, and AWS SigV4.
- [Search and Queries](Search.md) for filters, sorting, and response parsing.
- [Index Repository](IndexRepository.md) for typed document operations.
- [Petstore Spring Boot demo](https://github.com/jillesvangurp/kt-search/tree/master/petstore-demo)
  for search, facets, and a dashboard in a running application.
- [Install ktsearch](https://github.com/jillesvangurp/kt-search/blob/master/ktsearch-cli/README.md)
  to inspect or manage a cluster from the shell.



---

| [KT Search Manual](README.md) | Previous: [What is KT Search](WhatIsKtSearch.md) | Next: [Compatibility](Compatibility.md) |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |