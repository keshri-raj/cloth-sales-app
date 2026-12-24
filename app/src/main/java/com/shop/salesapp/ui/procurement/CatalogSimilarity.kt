package com.shop.salesapp.ui.procurement

import com.shop.salesapp.data.remote.Product
import com.shop.salesapp.ui.product.compareCatalogProducts
import java.text.Normalizer
import java.util.Locale

private fun normalize(value: String): String = Normalizer.normalize(value.lowercase(Locale.ROOT), Normalizer.Form.NFKD)
    .replace(Regex("\\p{M}+"), "").replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

private fun distance(first: String, second: String): Int {
    var previous = IntArray(second.length + 1) { it }
    for (i in first.indices) {
        val row = IntArray(second.length + 1)
        row[0] = i + 1
        for (j in second.indices) {
            row[j + 1] = minOf(row[j] + 1, previous[j + 1] + 1, previous[j] + if (first[i] == second[j]) 0 else 1)
        }
        previous = row
    }
    return previous.last()
}

internal fun similarCatalogProducts(query: String, products: List<Product>): List<Product> {
    val normalized = normalize(query)
    if (normalized.isBlank()) return products.sortedWith(::compareCatalogProducts)
    val terms = normalized.split(' ')
    return products.mapNotNull { product ->
        val name = normalize(product.name)
        val full = normalize("${product.name} ${product.sizeVariant}")
        val sku = normalize(product.sku)
        val words = full.split(' ')
        val score = when {
            sku == normalized -> 1000
            full == normalized -> 900
            name == normalized -> 850
            full.contains(normalized) || sku.contains(normalized) -> 700
            else -> {
                val matches = terms.map { term ->
                    words.maxOfOrNull { word ->
                        when {
                            word == term -> 100
                            word.startsWith(term) -> 80
                            term.length >= 4 && word.length >= 3 && distance(term, word) <= if (term.length >= 7) 2 else 1 -> 60
                            else -> 0
                        }
                    } ?: 0
                }
                if (matches.none { it > 0 }) 0 else matches.sum() * 4 / terms.size
            }
        }
        if (score == 0) null else product to score
    }.sortedWith { first, second ->
        val relevance = second.second.compareTo(first.second)
        if (relevance != 0) relevance else compareCatalogProducts(first.first, second.first)
    }
        .map { it.first }
}
