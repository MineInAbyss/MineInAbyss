package com.mineinabyss.features.advancements.menu.page

import com.mineinabyss.features.advancements.progress.NodeState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class MenuLayout(
    val pages: Map<String, PageLayout> = emptyMap(),
    val colors: Map<String, String> = emptyMap(),
)

@Serializable
data class PageLayout(
    val title: String = "",
    val icon: String = "progression",
    val background: String? = null,
    val aspect: Double = 4.0 / 3,
    val crop: Crop? = null,
    val view: View = View.FIT,
    @SerialName("panel_width") val panelWidth: Double = 0.45,
    @SerialName("panel_height") val panelHeight: Double = 0.86,
    @SerialName("node_size") val nodeSize: Double = 64.0,
    @SerialName("line_width") val lineWidth: Double = 5.0,
    val nodes: Map<String, PageNode> = emptyMap(),
    val joints: Map<String, Joint> = emptyMap(),
    val lines: List<PageLine> = emptyList(),
    val cuts: List<Double> = emptyList(),
) {
    val activeCuts
        get() = if (view != View.SCROLL) emptyList() else {
            val top = crop?.y ?: 0.0
            val bottom = top + (crop?.h ?: 1.0)
            cuts.filter { it > top && it < bottom }.sorted()
        }

    fun layerOf(node: PageNode, cuts: List<Double> = activeCuts) = cuts.count { it <= node.y }

    fun sourcesOf(id: String, seen: MutableSet<String> = mutableSetOf()): List<String> = when {
        id !in joints -> listOf(id)
        !seen.add(id) -> emptyList()
        else -> linesInto(id).flatMap { sourcesOf(it.from, seen) }
    }

    fun targetsOf(id: String, seen: MutableSet<String> = mutableSetOf()): List<String> = when {
        id !in joints -> listOf(id)
        !seen.add(id) -> emptyList()
        else -> linesOutOf(id).flatMap { targetsOf(it.to, seen) }
    }

    fun linesInto(id: String) = lines.filter { it.to == id }
    fun linesOutOf(id: String) = lines.filter { it.from == id }

    fun isPlus(id: String) = joints[id]?.plus != false && linesInto(id).size > 1

    fun positionOf(id: String) = (nodes[id]?.let { Point(it.x, it.y) }) ?: joints[id]?.let { Point(it.x, it.y) }
}

@Serializable
enum class View {
    @SerialName("fit")
    FIT,

    @SerialName("scroll")
    SCROLL,
}

@Serializable
data class Crop(val x: Double, val y: Double, val w: Double, val h: Double)

@Serializable
data class PageNode(
    val x: Double,
    val y: Double,
    val frame: String? = null,
    val item: String? = null,
    val tags: List<String> = emptyList(),
)

@Serializable
data class Joint(val x: Double, val y: Double, val plus: Boolean? = null)

@Serializable
data class Point(val x: Double, val y: Double)

@Serializable
data class PageLine(
    val from: String,
    val to: String,
    val points: List<Point> = emptyList(),
    val before: Before = Before.FAINT,
    val follow: Match? = null,
    val match: Match = Match.ALL,
    @SerialName("when") val rules: List<LineRule> = emptyList(),
)

@Serializable
enum class Before {
    @SerialName("faint")
    FAINT,

    @SerialName("hidden")
    HIDDEN,
}

@Serializable
enum class Match {
    @SerialName("any")
    ANY,

    @SerialName("all")
    ALL,
}

@Serializable
data class LineRule(val advancement: String, val state: RuleState)

@Serializable
enum class RuleState {
    @SerialName("unlocked")
    UNLOCKED,

    @SerialName("completed")
    COMPLETED;

    fun matches(state: NodeState) = when (this) {
        UNLOCKED -> state != NodeState.LOCKED
        COMPLETED -> state == NodeState.COMPLETED
    }
}
