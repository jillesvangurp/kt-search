# First search

Index three books, filter a full-text query by category, and count books in
each category. The program deletes its temporary index when it finishes.

For local cluster setup and a walkthrough of the code, see
[Getting Started](https://jillesvangurp.github.io/kt-search/manual/GettingStarted.html).

With Java 17 or newer and a local unauthenticated cluster on port 9200,
run from the repository root:

```bash
./gradlew -p examples/first-search run
```

The program prints the matching title followed by the category counts.

```text
Apple pie
recipes: 2
gardening: 1
```

The build uses a released version of `search-client` from the FORMATION
Maven repository.
