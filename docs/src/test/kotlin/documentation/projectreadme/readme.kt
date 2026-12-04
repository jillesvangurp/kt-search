package documentation.projectreadme

import documentation.githubLink
import documentation.manual.gettingstarted.firstSearchProject
import documentation.sourceGitRepository

val projectReadme = sourceGitRepository.md {
    +"""
        [![Tests and docs]($githubLink/actions/workflows/deploy-docs-and-test.yml/badge.svg?branch=master)]($githubLink/actions/workflows/deploy-docs-and-test.yml)
    """.trimIndent()
    includeMdFile("oneliner.md")
    includeMdFile("readme-intro.md")
    section("Index and search documents") {
        +"""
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
        """.trimIndent()
        mdCodeBlock(
            firstSearchProject.resolve("src/main/kotlin/FirstSearch.kt").readText().trimEnd(),
            type = "kotlin",
            wrap = true,
        )
        +"""
            `match` searches the analyzed title, and `term` filters on the
            exact category. The aggregation sets `resultSize = 0` because it
            only needs the category counts. Both requests use `client.search`
            with a trailing DSL block.

            For a running app that combines facets with
            full-text search and highlighting, see the [Petstore Spring Boot demo](petstore-demo/README.md).
        """.trimIndent()
    }

    section("Add KT Search to your project") {
        +"""
            The example uses the released `search-client` artifact from the
            FORMATION Maven repository. This is its JVM Gradle build. The
            Kotlin serialization plugin generates the serializer for `Book`.
        """.trimIndent()
        mdCodeBlock(
            firstSearchProject.resolve("build.gradle.kts").readText().trimEnd(),
            type = "kotlin",
            wrap = true,
        )
        includeMdFile("gradle-maven.md")
    }

    section("Documentation and examples") {
        +"""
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
        """.trimIndent()
    }
    includeMdFile("readme-outro.md")
}
