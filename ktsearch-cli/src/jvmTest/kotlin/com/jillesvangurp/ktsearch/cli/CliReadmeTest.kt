package com.jillesvangurp.ktsearch.cli

import com.jillesvangurp.kotlin4example.SourceRepository
import io.kotest.matchers.shouldBe
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths
import kotlin.test.Test

private const val repoUrl = "https://github.com/jillesvangurp/kt-search"

private val cliReadmeRepository = SourceRepository(
    repoUrl = repoUrl,
    sourcePaths = setOf(
        "src/commonMain/kotlin",
        "src/jvmMain/kotlin",
        "src/nativeMain/kotlin",
        "src/wasmJsMain/kotlin",
        "src/jvmTest/kotlin",
    )
)

class CliReadmeTest {
    @Test
    fun generateCliReadmeMarkdown() {
        val markdown = cliReadmeRepository.md {
            +"""
                # ktsearch-cli

                `ktsearch-cli` is a multiplatform command line tool for
                Elasticsearch and OpenSearch operations based on `kt-search`.
                It supports Elasticsearch `7-9` and OpenSearch `1-3`, with
                installable native binaries for macOS/Linux and Bash/Zsh
                completion.

                The full command reference is generated in
                [`cli-manual.md`](./cli-manual.md).
            """.trimIndent()

            section("Install with Homebrew") {
                +"""
                    Install the `ktsearch` command from the dedicated
                    Homebrew tap:

                    ```bash
                    brew tap jillesvangurp/tap https://github.com/jillesvangurp/homebrew-tap
                    brew install ktsearch
                    ```

                    Bash and Zsh completions are installed automatically.
                """.trimIndent()
            }

            section("Check a local cluster") {
                +"""
                    With Elasticsearch or OpenSearch running on localhost:9200,
                    run a read-only health check:

                    ```bash
                    ktsearch cluster health
                    ```

                    The output shows the cluster name and health status. To
                    connect to a remote cluster, set the host, TLS, and
                    authentication options for that cluster.
                """.trimIndent()
            }

            section("Quick command map") {
                +"""
                    Use this as a high-level map. For full command syntax,
                    flags, and more examples, see
                    [`cli-manual.md`](./cli-manual.md).
                """.trimIndent()
                unorderedList(
                    "`ktsearch cluster ...` for health, stats, state, and " +
                        "settings.",
                    "`ktsearch top` for live cluster/node vitals and admin " +
                        "panels.",
                    "`ktsearch cat ...` for table/csv operational views.",
                    "`ktsearch cloud elastic ...` for cloud context, check, " +
                        "and status helpers.",
                    "`ktsearch tasks status|wait ...` for task inspection " +
                        "and task polling.",
                    "`ktsearch index create|get|refresh|delete|search ...` for " +
                        "index-level operations.",
                    "`ktsearch index mappings/settings/template ...` for " +
                        "schema and template management.",
                    "`ktsearch index alias ...` and `ktsearch index " +
                        "data-stream ...` for routing/data stream tasks.",
                    "`ktsearch index snapshot ...`, `reindex ...`, and " +
                        "`ilm ...` for maintenance workflows.",
                    "`ktsearch index dump|restore ...` for NDJSON " +
                        "export/import.",
                )
                +"""
                    Example `ktsearch top` dashboard output:

                    ![ktsearch top](./images/ktsearch-top.webp)
                """.trimIndent()
                +"""
                    Commands that modify or delete data ask for confirmation
                    by default. Use `--yes` in automation.
                """.trimIndent()
            }

            section("Reindex behavior notes") {
                +"""
                    `ktsearch index reindex` defaults to `--wait false` and
                    returns the task response immediately.
                """.trimIndent()
                unorderedList(
                    "Use `--progress-reporting` to keep polling and print a " +
                        "single-line progress view (percent, docs, batches, " +
                        "rate, ETA).",
                    "If you use `--disable-refresh-interval` or " +
                        "`--set-replicas-zero`, the CLI keeps polling until " +
                        "the task completes so temporary destination settings " +
                        "can be restored safely (these flags imply progress " +
                        "reporting).",
                    "Temporary destination settings are restored to prior " +
                        "values (or defaults if they were unset).",
                )
            }

            section("Native build limitations") {
                +"""
                    Native support in Kotlin/Native and dependency toolchains
                    keeps improving, and some limits below may change in
                    future releases.
                """.trimIndent()
                unorderedList(
                    "Main focus is reliable support for `macosArm64`, " +
                        "`macosX64`, and `linuxArm64`.",
                    "`linuxX64` is supported and cross-built on macOS by " +
                        "default; disable it with " +
                        "`-Pktsearch.disableLinuxTargetsOnMac=true`.",
                    "Direct host cross-builds for `linuxArm64` on macOS " +
                        "may still fail at link time due to " +
                        "`ktor-client-curl`/OpenSSL linker issues.",
                    "Building Apple final binaries on Linux CI is not " +
                        "supported by Kotlin/Native host restrictions.",
                    "Windows `mingwX64` binaries can be built, but " +
                        "Windows ARM64 is not available as a Kotlin/Native " +
                        "target today.",
                    "For now, the easiest way to get a native binary for " +
                        "your system is to run the build on that same " +
                        "system via `./ktsearch-cli/install.sh`.",
                    "Release assets include native bundles and a JVM " +
                        "distribution; build locally for other targets.",
                )
            }

            section("Wasm builds (experimental)") {
                +"""
                    `ktsearch-cli` has experimental WebAssembly support.
                """.trimIndent()
                unorderedList(
                    "`wasmJs` status: supported as an opt-in target " +
                        "(`-Pktsearch.enableWasmCli=true`) and runnable " +
                        "with Node.js.",
                    "Build optimized wasm executable artifacts:",
                    "`./gradlew :ktsearch-cli:compileProductionExecutable" +
                        "KotlinWasmJs -Pktsearch.enableWasmCli=true`",
                    "Run from Node.js:",
                    "`./gradlew :ktsearch-cli:wasmJsNodeProductionRun " +
                        "-Pktsearch.enableWasmCli=true`",
                    "`wasmJs` limitation: platform I/O is partial. Commands " +
                        "that " +
                        "require local file read/write or gzip " +
                        "dump/restore are not supported yet.",
                    "`wasmWasi` status: not supported yet in this project.",
                    "`wasmWasi` blocker: WASI runtimes (for example " +
                        "`wasmtime`) are not wired yet. That would require " +
                        "adding a `wasmWasi` target " +
                        "plus platform I/O implementations.",
                )
            }

            section("Install / uninstall") {
                +"""
                    Use the scripts from the repository root:
                """.trimIndent()
                +"""
                    ```bash
                    ./ktsearch-cli/install.sh
                    ./ktsearch-cli/uninstall.sh
                    ```
                """.trimIndent()
                +"""
                    `install.sh` builds and installs `ktsearch` for the current
                    macOS/Linux host and also installs Bash/Zsh completion.

                    For installation behavior details (install path selection
                    and completion path overrides), see
                    [`cli-manual.md`](./cli-manual.md).
                """.trimIndent()
            }

            section("Examples") {
                +"""
                    For more examples and all flags, see
                    [`cli-manual.md`](./cli-manual.md).
                """.trimIndent()
                +"""
                    ```bash
                    ktsearch info
                    ktsearch cat indices --csv
                    ktsearch top --samples 1
                    ```
                """.trimIndent()
            }

            section("Elastic Cloud quick start") {
                +"""
                    Use Cloud ID and API key directly:
                """.trimIndent()
                +"""
                    ```bash
                    ktsearch \
                      --cloud-id "${'$'}ELASTIC_CLOUD_ID" \
                      --api-key "${'$'}ELASTIC_API_KEY" \
                      cloud elastic status
                    ```
                """.trimIndent()
                unorderedList(
                    "`--cloud-id` resolves host/port automatically and " +
                        "enforces HTTPS.",
                    "`--api-key` is a convenience alias for " +
                        "`--elastic-api-key`.",
                    "Use `cloud elastic context` to inspect effective " +
                        "endpoint/auth settings.",
                )
            }

            section("Environment") {
                +"""
                    Configure connection defaults via environment variables:
                """.trimIndent()
                unorderedList(
                    "`KTSEARCH_CLOUD_ID`",
                    "`ELASTIC_CLOUD_ID`",
                    "`KTSEARCH_HOST`",
                    "`KTSEARCH_PORT`",
                    "`KTSEARCH_HTTPS`",
                    "`KTSEARCH_USER`",
                    "`KTSEARCH_PASSWORD`",
                    "`KTSEARCH_ELASTIC_API_KEY`",
                    "`ELASTIC_API_KEY`",
                    "`KTSEARCH_LOGGING`",
                    "`KTSEARCH_AWS_SIGV4`",
                    "`KTSEARCH_AWS_REGION`",
                    "`KTSEARCH_AWS_SERVICE`",
                    "`KTSEARCH_AWS_PROFILE`",
                )
            }

            section("AWS OpenSearch auth") {
                +"""
                    Use SigV4 signing with AWS credential providers:
                """.trimIndent()
                +"""
                    ```bash
                    ktsearch \
                      --host my-domain.us-west-2.es.amazonaws.com \
                      --https --aws-sigv4 --aws-region us-west-2 \
                      cluster health
                    ```
                """.trimIndent()
                +"""
                    Credentials are resolved from the default AWS chain (env,
                    shared profile, role-based providers) on JVM. You can force
                    a profile with `--aws-profile`.
                """.trimIndent()
            }

            section("Completion") {
                +"""
                    Generate completion scripts for your shell:
                """.trimIndent()
                +"""
                    ```bash
                    ktsearch completion bash
                    ktsearch completion zsh
                    ktsearch completion fish
                    ```
                """.trimIndent()
            }

            section("Build artifacts") {
                unorderedList(
                    "Native executable: `ktsearch`",
                    "JVM fat jar: `./gradlew :ktsearch-cli:jvmFatJar`",
                    "Releases include `ktsearch-cli-all.jar`, its SHA-256 " +
                        "sidecar and the release checksum manifest.",
                )
                +"""
                    ```bash
                    shasum -a 256 -c ktsearch-cli-all.jar.sha256
                    java -jar ktsearch-cli-all.jar --help
                    ```
                """.trimIndent()
                +"""
                    The JVM distribution supports normal Java TLS truststores
                    for private CAs, with certificate and hostname validation.
                    Supply authentication through `KTSEARCH_USER` and
                    `KTSEARCH_PASSWORD`; the CLI does not need a trust bypass.
                """.trimIndent()
                +"""
                    ```bash
                    java -Djavax.net.ssl.trustStore=/run/search/ca.p12 \
                      -Djavax.net.ssl.trustStoreType=PKCS12 \
                      -jar ktsearch-cli-all.jar --https \
                      --host search.internal --port 9200 cluster health
                    ```
                """.trimIndent()
            }

            section("Use ktsearch in scripts") {
                +"""
                    Check the exit status before using the output. For
                    `cluster health`, exit status 0 means the cluster returned
                    green or yellow without a timeout. Exit status 2 means
                    the health response was red, timed out, or incomplete.
                    Request failures also return a nonzero status.

                    Use `--csv` on cat commands for CSV output. Set
                    connection defaults with environment variables. For
                    commands that prompt for confirmation, use `--yes` after
                    you have verified the intended cluster and operation.
                """.trimIndent()
            }

            section("Related tools") {
                +listOf(
                    "The tools below are useful alternatives or complements.",
                    "",
                    "| Tool | What it is good at | Compared to `ktsearch-cli` |",
                    "|---|---|---|",
                    "| `ecctl` (Elastic Cloud) | Managing Elastic Cloud deployments, traffic filters, and platform settings. | Cloud-control focused. `ktsearch-cli` focuses on index/cluster APIs. |",
                    "| `opensearch-cli` / AWS CLI (OpenSearch) | OpenSearch plugin workflows and Amazon OpenSearch domain/service operations. | Useful for service/domain provisioning and plugin commands. `ktsearch-cli` focuses on search/index operations. |",
                    "| `curl` + `jq` | Universal access to any endpoint. | Very flexible, but no domain-specific commands, no built-in safety prompts, and no integrated completion model. |",
                    "| `elasticdump` | Data migration/export workflows. | Strong ETL focus, but not a general-purpose operational CLI for aliases/templates/snapshots/ILM in one tool. |",
                    "| `elasticsearch-curator` | Policy-style index housekeeping jobs. | Great for scheduled maintenance; less suited as an interactive daily CLI for both Elasticsearch and OpenSearch generations. |",
                    "| OpenSearch/Elastic Dev Tools consoles | Interactive request authoring in UI. | Excellent for ad hoc requests, but browser-based and not ideal for shell automation in CI/scripts. |",
                ).joinToString("\n")
            }
        }

        val outputFile = outputFile()
        val content = markdown.value
        content.contains("println(") shouldBe false
        Files.writeString(outputFile, content)

        Files.exists(outputFile) shouldBe true
    }

    private fun outputFile(): Path {
        return findProjectRoot().resolve("ktsearch-cli").resolve("README.md")
    }

    private fun findProjectRoot(): Path {
        var current: Path? = Paths.get("").toAbsolutePath()
        while (current != null) {
            if (Files.exists(current.resolve("settings.gradle.kts"))) {
                return current
            }
            current = current.parent
        }
        error("Unable to locate project root from ${Paths.get("").toAbsolutePath()}")
    }
}
