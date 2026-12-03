package documentation.manual.gettingstarted

import com.jillesvangurp.ktsearch.KtorRestClient
import com.jillesvangurp.ktsearch.SearchClient
import documentation.githubLink
import documentation.manual.ManualPages
import documentation.mdLink
import documentation.sourceGitRepository
import example.firstSearch
import io.kotest.matchers.shouldBe
import kotlinx.coroutines.runBlocking
import java.io.File

val whatIsKtSearchMd = sourceGitRepository.md {
    includeMdFile("whatisktsearch.md")
}

private val quickstart = File("../examples/first-search")

val gettingStartedMd = sourceGitRepository.md {
    +"""
        Run a Kotlin program that indexes three books, searches by title, and
        filters by category. It creates a temporary index and deletes it
        when it finishes.

        You need Java 17 or newer and a local Elasticsearch or OpenSearch
        cluster. The commands below use the Gradle wrapper in the
        [KT Search repository]($githubLink).
    """.trimIndent()

    section("Start a local cluster") {
        +"""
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
        """.trimIndent()
    }

    val client = SearchClient(KtorRestClient(port = 9990))
    val result = try {
        runBlocking { firstSearch(client) }
    } finally {
        client.close()
    }

    result shouldBe "Apple pie"

    section("Run the example") {
        +"""
            From the repository root, run the
            [first-search project]($githubLink/tree/master/examples/first-search).
            This project resolves KT Search from its Maven repository.

            ```bash
            ./gradlew -p examples/first-search run
            ```

            The program prints:

            ```text
            $result
            ```

            If you started the Docker container above, stop it with
            `docker stop kt-search-quickstart`.
        """.trimIndent()
    }

    section("Read the program") {
        +"""
            `title` is a text field for full-text search. `category` is a
            keyword field for exact filters. The bulk call waits for a
            refresh so the new books are visible to the search.
        """.trimIndent()
        mdCodeBlock(
            quickstart.resolve("src/main/kotlin/FirstSearch.kt").readText().trimEnd(),
            type = "kotlin",
            wrap = true,
        )
    }

    section("Add KT Search to your project") {
        +"""
            The example's Gradle build uses the following configuration.
            The Kotlin serialization plugin is needed here because the
            program defines a `@Serializable` class.
        """.trimIndent()
        mdCodeBlock(
            quickstart.resolve("build.gradle.kts").readText().trimEnd(),
            type = "kotlin",
            wrap = true,
        )
        includeMdFile("../../projectreadme/gradle-maven.md")
    }

    section("Next steps") {
        +"""
            - ${ManualPages.ClientConfiguration.page.mdLink} for HTTPS, API keys, and AWS SigV4.
            - ${ManualPages.Search.page.mdLink} for filters, sorting, and response parsing.
            - ${ManualPages.IndexRepository.page.mdLink} for typed document operations.
            - [Petstore Spring Boot demo]($githubLink/tree/master/petstore-demo)
              for search, facets, and a dashboard in a running application.
            - [Install ktsearch]($githubLink/blob/master/ktsearch-cli/README.md)
              to inspect or manage a cluster from the shell.
        """.trimIndent()
    }
}
