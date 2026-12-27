package com.mineinabyss.features.advancements.menu.page

import com.mineinabyss.features.advancements.progress.NodeState


data class PageReveal(
    val shown: Set<String>,
    val limit: Double?,
) {
    companion object {
        private const val ORIGIN = "origin"
        private const val SECRET = "secret"
        private const val ALWAYS_VISIBLE = "always_visible"
        private const val NO_LAYER_REVEAL = "no_layer_reveal"
        private const val RETRO_REVEAL = "retro_reveal"

        fun firstOf(page: PageLayout, layer: Int): String? {
            val cuts = page.activeCuts
            return page.nodes.entries
                .filter { (_, node) -> page.layerOf(node, cuts) == layer && NO_LAYER_REVEAL !in node.tags }
                .minWithOrNull(compareBy({ it.value.y }, { it.value.x }))?.key
        }

        private fun retroRevealed(
            page: PageLayout, requiresOf: (String) -> List<String>, stateOf: (String) -> NodeState,
        ): Set<String> {
            val result = mutableSetOf<String>()
            fun addAll(ids: List<String>) {
                for (id in ids) if (result.add(id)) addAll(requiresOf(id))
            }
            for (id in retroTagged(page)) {
                val requires = requiresOf(id)
                if (requires.size > 1 && requires.any { stateOf(it) == NodeState.COMPLETED }) addAll(listOf(id))
            }
            return result
        }

        fun retroTagged(page: PageLayout) = page.nodes.filterValues { RETRO_REVEAL in it.tags }.keys

        fun of(page: PageLayout, requiresOf: (String) -> List<String>, stateOf: (String) -> NodeState): PageReveal {
            val retro = retroRevealed(page, requiresOf, stateOf)
            val cuts = page.activeCuts
            fun layerOf(node: PageNode) = page.layerOf(node, cuts)

            val obtained = page.nodes
                .filter { (id, node) -> NO_LAYER_REVEAL !in node.tags && stateOf(id) == NodeState.COMPLETED }
                .values.map(::layerOf).toSet()
            val deepest = page.nodes.filter { (id, node) ->
                val state = stateOf(id)
                when {
                    ORIGIN in node.tags -> true
                    NO_LAYER_REVEAL in node.tags -> false
                    // there would be nothing to see yet
                    SECRET in node.tags -> state == NodeState.COMPLETED
                    else -> state != NodeState.LOCKED
                }
            }.values.maxOfOrNull(::layerOf) ?: 0

            val shown = page.nodes.filter { (id, node) ->
                val state = stateOf(id)
                when {
                    ORIGIN in node.tags -> true
                    NO_LAYER_REVEAL in node.tags && layerOf(node) !in obtained -> false
                    state == NodeState.COMPLETED -> true
                    SECRET in node.tags -> false
                    state == NodeState.LOCKED -> ALWAYS_VISIBLE in node.tags || id in retro
                    else -> true
                }
            }.keys
            return PageReveal(shown, cuts.getOrNull(deepest))
        }
    }
}
