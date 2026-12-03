### Maven on the JVM

Add `https://maven.tryformation.com/releases` to your Maven repositories and
use `com.jillesvangurp:search-client-jvm`. Use the version from the Gradle
example above or a later release you have verified with your Kotlin compiler.
The JVM artifact brings in the search DSL and the default Ktor transport at
runtime. Declare Ktor APIs directly if your application configures its own
`HttpClient`.

For only the query and mapping DSLs, use `search-dsls` in Gradle or
`search-dsls-jvm` in Maven.
