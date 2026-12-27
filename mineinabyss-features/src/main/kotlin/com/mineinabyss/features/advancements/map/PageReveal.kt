package com.mineinabyss.features.advancements.map

import com.mineinabyss.features.advancements.NodeState

/**
 * @property concealed Shown, without giving away what they are
 * @property limit Where the deepest layer with progress in it ends, null in the last one
 */
class PageReveal(private val page: MapPage, private val requiresOf: (String) -> List<String>, private val stateOf: (String) -> NodeState) {
    private val retro = retroRevealed()
    private val obtained = page.nodes
        .filter { (id, node) -> NodeTag.NO_LAYER_REVEAL !in node.tags && stateOf(id) == NodeState.COMPLETED }
        .values.map(page::layerOf).toSet()
    private val deepest = page.nodes.filter { (id, node) -> opensLayer(id, node) }.values.maxOfOrNull(page::layerOf) ?: 0

    val shown = page.nodes.filter { (id, node) -> isShown(id, node) }.keys
    val concealed = shown.filter { stateOf(it) == NodeState.LOCKED && NodeTag.ALWAYS_VISIBLE !in page.nodes.getValue(it).tags }.toSet()
    val limit = page.cuts.getOrNull(deepest)

    private fun opensLayer(id: String, node: MapNode) = when {
        NodeTag.ORIGIN in node.tags -> true
        NodeTag.NO_LAYER_REVEAL in node.tags -> false
        NodeTag.SECRET in node.tags -> stateOf(id) == NodeState.COMPLETED
        else -> stateOf(id) != NodeState.LOCKED
    }

    private fun isShown(id: String, node: MapNode) = when {
        page.layerOf(node) > deepest -> false
        NodeTag.ORIGIN in node.tags -> true
        NodeTag.NO_LAYER_REVEAL in node.tags && page.layerOf(node) !in obtained -> false
        stateOf(id) == NodeState.COMPLETED -> true
        NodeTag.SECRET in node.tags -> false
        stateOf(id) == NodeState.LOCKED -> NodeTag.ALWAYS_VISIBLE in node.tags || id in retro
        else -> true
    }

    private fun retroRevealed(): Set<String> = buildSet {
        fun reveal(id: String) {
            if (add(id)) requiresOf(id).forEach(::reveal)
        }
        page.nodes.filterValues { NodeTag.RETRO_REVEAL in it.tags }.keys.forEach { id ->
            val requires = requiresOf(id)
            if (requires.size > 1 && requires.any { stateOf(it) == NodeState.COMPLETED }) reveal(id)
        }
    }
}
