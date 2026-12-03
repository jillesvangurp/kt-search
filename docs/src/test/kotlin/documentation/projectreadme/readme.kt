package documentation.projectreadme

import com.jillesvangurp.searchdsls.querydsl.SearchDSL
import com.jillesvangurp.searchdsls.querydsl.bool
import com.jillesvangurp.searchdsls.querydsl.match
import com.jillesvangurp.searchdsls.querydsl.term
import documentation.githubLink
import documentation.sourceGitRepository

val projectReadme = sourceGitRepository.md {
    +"""
        [![Tests and docs]($githubLink/actions/workflows/deploy-docs-and-test.yml/badge.svg?branch=master)]($githubLink/actions/workflows/deploy-docs-and-test.yml)
    """.trimIndent()
    includeMdFile("oneliner.md")
    includeMdFile("readme-intro.md")
    example {
        val search = SearchDSL().apply {
            query = bool {
                must(match("title", "apple"))
                filter(term("category", "recipes"))
            }
        }
    }
    +"""
        This query matches `apple` in the analyzed title and requires an exact
        category of `recipes`. Pass the DSL to `SearchClient.search` or render it
        as JSON for your own HTTP client.
    """.trimIndent()

    section("Documentation") {
        +"""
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
        """.trimIndent()
    }
    includeMdFile("readme-outro.md")
}
