package com.mineinabyss.features.goals

import kotlinx.serialization.Serializable

@Serializable
data class ItemCategory(val categoryName: String, val items: List<String>)

class ItemCategories(categories: List<ItemCategory>) {
    private val byItem = categories
        .flatMap { category -> category.items.map { it to category.categoryName } }
        .groupBy({ (item, _) -> item }, { (_, category) -> category })

    fun categoriesOf(factIds: Collection<String>): Set<String> = factIds.flatMapTo(mutableSetOf()) { byItem[it].orEmpty() }
}
