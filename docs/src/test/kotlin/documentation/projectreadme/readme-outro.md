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
