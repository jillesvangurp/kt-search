import json
from pathlib import Path

from sentence_transformers import SentenceTransformer, SparseEncoder

texts = [
    "Apple crumble with a crisp oat topping",
    "Roast chicken with rice and vegetables",
    "Lemon and blueberry muffins",
]
query = "fruit dessert with oats"

dense = SentenceTransformer("sentence-transformers/all-MiniLM-L6-v2")
sparse = SparseEncoder(
    "opensearch-project/opensearch-neural-sparse-encoding-doc-v3-distill",
)


def token_weights(embedding):
    embedding = embedding.coalesce()
    return {
        str(token_id): round(weight, 6)
        for token_id, weight in zip(
            embedding.indices()[0].tolist(), embedding.values().tolist()
        )
        if round(weight, 6) > 0
    }


# The dense model uses the same encoder for documents and queries.
dense_docs = dense.encode(texts, normalize_embeddings=True).tolist()
dense_query = dense.encode(query, normalize_embeddings=True).tolist()
# The sparse model uses a different encoder for each side of the search.
sparse_docs = sparse.encode_document(texts, max_active_dims=64)
sparse_query = sparse.encode_query(query)

example = {
    "documents": [
        {
            "text": text,
            "embedding": [round(x, 6) for x in vector],
            "tokens": token_weights(tokens),
        }
        for text, vector, tokens in zip(texts, dense_docs, sparse_docs)
    ],
    "query": query,
    "embedding": [round(x, 6) for x in dense_query],
    "tokens": token_weights(sparse_query),
}
Path("vector-example.json").write_text(
    json.dumps(example, indent=2) + "\n", encoding="utf-8"
)
