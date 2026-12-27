package com.mineinabyss.features.advancements.map

import com.mineinabyss.features.helpers.ShorthandItemStack
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
class AdvancementMapConfig(val pages: Map<String, MapPage> = emptyMap())

/**
 * Positions are in page units and run on past the bottom of the page
 * @property cuts Where each layer below the first starts
 * @property depths Where each depth mark sits, there is art for whole thousands from 0 to 9000
 */
@Serializable
class MapPage(
    val title: String,
    val icon: ShorthandItemStack,
    val cuts: List<Double> = emptyList(),
    val depths: Map<Int, Double> = emptyMap(),
    val nodes: Map<String, MapNode> = emptyMap(),
    val joints: Map<String, Joint> = emptyMap(),
    val lines: List<MapLine> = emptyList(),
) {
    init {
        lines.forEach { line ->
            require(path(line).zipWithNext().all { (a, b) -> a.x == b.x || a.y == b.y }) { "The line from ${line.from} to ${line.to} has a slanted part" }
        }
    }

    private fun positionOf(id: String) =
        nodes[id]?.at ?: joints[id]?.at ?: error("A line leads to $id, which is not on the page")

    fun path(line: MapLine) = listOf(positionOf(line.from)) + line.points + positionOf(line.to)

    /** The advancements a line waits for, joints pass on everything that leads into them */
    fun sources(line: MapLine): List<String> = if (line.from !in joints) listOf(line.from) else lines.filter { it.to == line.from }.flatMap(::sources)

    fun targets(line: MapLine): List<String> = if (line.to !in joints) listOf(line.to) else lines.filter { it.from == line.to }.flatMap(::targets)

    fun layerOf(node: MapNode) = cuts.count { it <= node.y }

    fun firstOf(layer: Int): String? = nodes.entries
        .filter { (_, node) -> layerOf(node) == layer && NodeTag.NO_LAYER_REVEAL !in node.tags }
        .minWithOrNull(compareBy({ it.value.y }, { it.value.x }))?.key
}

@Serializable
class MapNode(
    val x: Double,
    val y: Double,
    val item: ShorthandItemStack? = null,
    val frame: NodeFrame = NodeFrame.BASE,
    val tags: Set<NodeTag> = emptySet(),
) {
    val at get() = Point(x, y)
}

@Serializable
enum class NodeFrame {
    @SerialName("base") BASE,
    @SerialName("skill") SKILL,
    @SerialName("tangent") TANGENT,
    @SerialName("special") SPECIAL,
    @SerialName("milestone") MILESTONE,
}

/**
 * @property SECRET Hidden until completed
 * @property ALWAYS_VISIBLE Shown while locked, with its item and name
 * @property NO_LAYER_REVEAL Hidden until another advancement of its layer is completed, and does not reveal its layer
 * @property RETRO_REVEAL Shown along with everything before it once any one of its requirements is completed
 */
@Serializable
enum class NodeTag {
    @SerialName("origin") ORIGIN,
    @SerialName("secret") SECRET,
    @SerialName("always_visible") ALWAYS_VISIBLE,
    @SerialName("no_layer_reveal") NO_LAYER_REVEAL,
    @SerialName("retro_reveal") RETRO_REVEAL,
}

/** @property plus Marks that the line out of it waits for more than one advancement */
@Serializable
class Joint(val x: Double, val y: Double, val plus: Boolean = false) {
    val at get() = Point(x, y)
}

@Serializable
class Point(val x: Double, val y: Double)

/** @property points The bends on the way */
@Serializable
class MapLine(val from: String, val to: String, val points: List<Point> = emptyList())
