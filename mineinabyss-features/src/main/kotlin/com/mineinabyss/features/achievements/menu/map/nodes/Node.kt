package com.mineinabyss.features.achievements.menu.map.nodes

import com.mineinabyss.features.achievements.Achievement

data class Node(
    val id: String,
    val title: String,
    val description: String,
    val requirements: List<Requirement>,
)

data class Requirement(val index: Int, val description: String, val target: Int)

fun Achievement.toNode() = Node(
    id,
    name,
    description,
    conditions.mapIndexed { i, condition -> Requirement(i, condition.label, condition.target) },
)
