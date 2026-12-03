# First search

Index three books, filter a full-text query by category, and print the
matching title. The program deletes its temporary index when it finishes.

For local cluster setup and a walkthrough of the code, see
[Getting Started](https://jillesvangurp.github.io/kt-search/manual/GettingStarted.html).

With Java 17 or newer and a local unauthenticated cluster on port 9200,
run from the repository root:

```bash
./gradlew -p examples/first-search run
```

The program prints `Apple pie`. The build uses a released version of
`search-client` from the FORMATION Maven repository.
