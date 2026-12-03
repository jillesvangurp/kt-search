# Migrating from the old Es Kotlin Client

| [KT Search Manual](README.md) | Previous: [Jupyter Notebooks](Jupyter.md) | - |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |

---                

The old [es-kotlin-client](https://github.com/jillesvangurp/es-kotlin-client)
wrapped Elasticsearch's Java `RestHighLevelClient`. KT Search sends REST
requests through Ktor by default and uses Kotlin types for responses.

- The packages have changed, so you can run both clients during a migration.
- Start by updating your query DSL imports. Most existing queries use the
  same DSL shape. Check engine-specific operators against
  [Compatibility](Compatibility.md).
- Replace calls and response types that came from the Java client with
  [KT Search client APIs](https://jillesvangurp.github.io/kt-search/api/).
- Call the suspending client functions from your application's coroutine
  scope. For a small JVM program, see [Getting Started](GettingStarted.md).
- For endpoints specific to your deployment or plugins, use the
  [REST client and DSL extension points](ExtendingTheDSL.md).

At FORMATION, we ran both clients for several months during our migration.
Most of our queries carried over with import changes.



---

| [KT Search Manual](README.md) | Previous: [Jupyter Notebooks](Jupyter.md) | - |
| [Github](https://github.com/jillesvangurp/kt-search) | &copy; Jilles van Gurp |  |