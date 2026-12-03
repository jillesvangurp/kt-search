package com.jillesvangurp.ktsearch.petstore

import com.jillesvangurp.kotlin4example.SourceRepository
import org.junit.jupiter.api.Test
import java.io.File

private const val repoUrl = "https://github.com/jillesvangurp/kt-search"

private val petStoreRepository = SourceRepository(
    repoUrl = repoUrl,
    sourcePaths = setOf(
        "petstore-demo/src/main/kotlin",
        "petstore-demo/src/test/kotlin"
    )
)

class PetstoreReadmeTest {

    @Test
    fun generateReadme() {
        val md = petStoreRepository.md {
            +"""
                # KT Search Pet Store Demo
                
                This Spring Boot app uses KT Search to search a pet catalog.
                The UI shows search-as-you-type results with highlights,
                filters by breed and price, and charts fed by aggregations.

                The app keeps stored pets and searchable documents in separate
                indices. Before indexing a pet for search, it adds a price
                bucket, an image, and a Wikipedia link. The rebuild operation
                repopulates the search index from the stored pets.

                ![petstore demo](petstore-demo.webp)
            """.trimIndent()

            section("Run it locally") {
                +"""
                    You need Java 25 and Docker Compose. From the repository
                    root, start the demo cluster and wait for it to be ready:

                    ```bash
                    docker compose -f petstore-demo/docker-compose.yml \
                      up -d --wait elasticsearch
                    ./gradlew :petstore-demo:bootRun
                    ```

                    Open <http://localhost:8080> and select a filter to narrow
                    the seeded results. You can also call the search API:

                    ```bash
                    curl -fsS 'http://localhost:8080/api/pets/search'
                    ```

                    The JSON response includes a positive `total`, pet
                    `results`, and `facets`. Spring loads the sample pets
                    before it serves requests.

                    Stop Gradle with Ctrl+C, then stop the demo cluster:

                    ```bash
                    docker compose -f petstore-demo/docker-compose.yml down
                    ```
                """.trimIndent()
            }

            section("Wiring the search client") {
                +"""
                    The Spring config uses the Ktor-based REST client that ships
                    with kt-search. Swap the hostname or credentials in
                    `application.yml` if you want to point the demo at a
                    different cluster.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/SearchConfiguration.kt",
                    "SEARCH_CLIENT_BEAN"
                )
            }

            section("Indices, aliases, and mappings") {
                +"""
                    On startup we create versioned indices plus read/write
                    aliases. The app can repoint an alias after it builds
                    a replacement index.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/PetStoreService.kt",
                    "ENSURE_INDICES"
                )
                +"""
                    Raw documents live in `pets` with a strict mapping; the
                    search projection in `pet-search` uses a more flexible,
                    text-friendly mapping.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/PetStoreService.kt",
                    "PETS_MAPPING"
                )
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/PetStoreService.kt",
                    "SEARCH_MAPPING"
                )
            }

            section("Enriching pets before search") {
                +"""
                    Every pet is augmented with helper data (hero image,
                    Wikipedia link, price bucket) before landing in the search
                    index. That keeps the UI payload compact and search results
                    consistent.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/PetStoreService.kt",
                    "ENRICH_PET"
                )
            }

            section("Search flow") {
                +"""
                    The API builds a bool query with optional filters and a
                    dis_max clause to blend typo-friendly prefix matching with
                    best_fields relevance. Aggregations back the UI facets.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/PetStoreService.kt",
                    "SEARCH_PETS"
                )
            }

            section("Seeding demo data") {
                +"""
                    Startup creates any missing indices and loads the bundled JSON
                    dataset if the search index is empty. Spring waits for this to
                    finish before the demo serves requests.
                """.trimIndent()
                exampleFromSnippet(
                    "src/main/kotlin/com/jillesvangurp/ktsearch/petstore/StartupRunner.kt",
                    "STARTUP_BOOTSTRAP"
                )
            }
        }

        File("README.md").writeText(md.value)
    }
}
