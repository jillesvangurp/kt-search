# KT Search Pet Store Demo

This Spring Boot app uses KT Search to search a pet catalog.
The UI shows search-as-you-type results with highlights,
filters by breed and price, and charts fed by aggregations.

The app keeps stored pets and searchable documents in separate
indices. Before indexing a pet for search, it adds a price
bucket, an image, and a Wikipedia link. The rebuild operation
repopulates the search index from the stored pets.

![petstore demo](petstore-demo.webp)

## Run it locally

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

## Wiring the search client

The Spring config uses the Ktor-based REST client that ships
with kt-search. Swap the hostname or credentials in
`application.yml` if you want to point the demo at a
different cluster.

```kotlin
// The Ktor-based REST client powers both the DSL-based repository
// helpers and the lower-level raw requests we occasionally need.
val elastic = properties.elastic
return SearchClient(
  KtorRestClient(
    host = elastic.host,
    port = elastic.port,
    https = elastic.https,
    user = elastic.username,
    password = elastic.password,
    // Very verbose but allows you to
    // see all the interactions with Elasticsearch
    logging = true
  ),
)
```

## Indices, aliases, and mappings

On startup we create versioned indices plus read/write
aliases. The app can repoint an alias after it builds
a replacement index.

```kotlin
// Each projection has read and write aliases. Repoint the aliases
// after the replacement index has been populated.
ensureIndexExists(
  indexName = properties.indices.petsIndex,
  readAlias = properties.indices.petsRead,
  writeAlias = properties.indices.petsWrite,
  repository = petsRepository,
  mappingBuilder = this::petsMapping
)

ensureIndexExists(
  indexName = properties.indices.petSearchIndex,
  readAlias = properties.indices.petSearchRead,
  writeAlias = properties.indices.petSearchWrite,
  repository = petSearchRepository,
  mappingBuilder = this::petSearchMapping
)
```

Raw documents live in `pets` with a strict mapping; the
search projection in `pet-search` uses a more flexible,
text-friendly mapping.

```kotlin
settings {
  shards = 1
  replicas = 0
}
mappings(dynamicEnabled = false) {
  keyword(Pet::id)
  keyword(Pet::animal) { index = false; store = true }
  keyword(Pet::breed) { index = false; store = true }
  keyword(Pet::sex) { index = false; store = true }
  field("age", "integer") { index = false; store = true }
  field("price", "double") { index = false; store = true }
  text(Pet::name) { index = false; store = true }
  text(Pet::description) { index = false; store = true }
  keyword(Pet::traits) { index = false; store = true }
  keyword("imageUrl") { index = false; store = true }
}
```

```kotlin
settings {
  shards = 1
  replicas = 0
}
mappings(dynamicEnabled = true) {
  keyword(PetSearchDocument::id)
  keyword(PetSearchDocument::animal)
  keyword(PetSearchDocument::breed)
  keyword(PetSearchDocument::sex)
  field("age", "integer")
  field("price", "double")
  keyword(PetSearchDocument::priceBucket)
  // Store traits as text for matching and keep a keyword subfield for
  // aggregations or exact matching.
  text(PetSearchDocument::traits) {
    fields { keyword("keyword") }
  }
  text(PetSearchDocument::name)
  text(PetSearchDocument::description)
  keyword("wikipediaUrl")
  keyword("image_url")
}
```

## Enriching pets before search

Every pet is augmented with helper data (hero image,
Wikipedia link, price bucket) before landing in the search
index. That keeps the UI payload compact and search results
consistent.

```kotlin
private fun Pet.toSearchDocument(): PetSearchDocument {
  val normalizedAnimal = animal.lowercase()
  val normalizedBreed = breed.lowercase()
  val animalBreedKey = "$normalizedAnimal|$normalizedBreed"
  val wiki = wikiLookup[animalBreedKey]
    ?: wikiLookup["$normalizedAnimal|$normalizedAnimal"]
  val image = imageUrl
    ?: stockImages[animalBreedKey]
    ?: stockImages["$normalizedAnimal|$normalizedAnimal"]
  // Use a coarse price bucket that lines up with the UI facets and the
  // aggregation configuration.
  val priceBucket = when {
    price < 500 -> "budget"
    price < 1500 -> "mid"
    else -> "premium"
  }
  return PetSearchDocument(
    id = id,
    name = name,
    animal = animal,
    breed = breed,
    sex = sex,
    age = age,
    price = price,
    priceBucket = priceBucket,
    description = description,
    traits = traits,
    wikipediaUrl = wiki,
    imageUrl = image
  )
}
```

## Search flow

The API builds a bool query with optional filters and a
dis_max clause to blend typo-friendly prefix matching with
best_fields relevance. Aggregations back the UI facets.

```kotlin
val filters = collectFilters(animal, breed, sex, ageRange, priceRange)
// The UI sends optional filters plus a free-form search string. We
// translate that into a bool query with filters and a dis_max clause
// that mixes best_fields and phrase_prefix matches to keep results
// relevant even with typos.
val response = rawSearch<PetSearchDocument>(
  target = properties.indices.petSearchRead
) {
  from = 0
  resultSize = 100
  applySearchQuery(searchText, filters)
  highlight {
    preTags = "<mark>"
    postTags = "</mark>"
    requireFieldMatch = false
    order = Order.score
    add(PetSearchDocument::name) {
      numberOfFragments = 0
    }
    add(PetSearchDocument::breed) {
      numberOfFragments = 0
    }
    add(PetSearchDocument::animal) {
      numberOfFragments = 0
    }
    add(PetSearchDocument::description) {
      fragmentSize = 120
      numberOfFragments = 2
    }
    add("traits") {
      numberOfFragments = 0
    }
  }
  agg("animals", TermsAgg("animal") { aggSize = 10 })
  agg("breeds", TermsAgg("breed") { aggSize = 20 })
  agg("sexes", TermsAgg("sex") { aggSize = 5 })
  agg(
    "ages",
    RangesAgg("age") {
      ranges = listOf(
        AggRange.create { to = 2.0; key = "0-2" },
        AggRange.create { from = 2.0; to = 8.0; key = "2-8" },
        AggRange.create { from = 8.0; key = "8+" }
      )
    }
  )
  agg(
    "prices",
    RangesAgg("price") {
      ranges = listOf(
        AggRange.create { to = 500.0; key = "budget" },
        AggRange.create { from = 500.0; to = 1500.0; key = "mid" },
        AggRange.create { from = 1500.0; key = "premium" }
      )
    }
  )
}
```

## Seeding demo data

Startup creates any missing indices and loads the bundled JSON
dataset if the search index is empty. Spring waits for this to
finish before the demo serves requests.

```kotlin
// Complete initialization before Spring starts serving requests.
runBlocking {
  petStoreService.ensureIndices()
  val resource = resourceLoader.getResource(properties.sampleData)
  resource.inputStream.use { stream ->
    petStoreService.loadSamplePetsIfEmpty(stream)
  }
}
```

