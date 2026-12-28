package com.mineinabyss.features.overlay

import org.bukkit.FluidCollisionMode
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.tan

private const val FIT_COLUMNS = 25
private const val FIT_ROWS = 13
private const val MAX_SCREEN_ASPECT = 21.0 / 9.0

/** The page keeps its FOV 70 size while the world behind it shrinks, so at FOV 110 it covers this much more of the world */
private val WIDEST_FOV = tan(Math.toRadians(110.0 / 2)) / tan(Math.toRadians(70.0 / 2))

/** Closest a nearby wall may pull the page in, in blocks like the distances below */
private const val MIN_PLANE_DISTANCE = 0.3

/** Space kept between the page and the wall that pulled it in */
private const val FIT_MARGIN = 0.1

/** Share of the full page distance below which the eye backs into its block instead */
private const val CRAMPED_FIT = 0.2

/** Distance from the back face of the block a braced eye sits at */
private const val BRACE_INSET = 0.3

/** Water left above an eye that would sit right under the surface */
private const val SURFACE_CLEARANCE = 1.25

/** The core shaders only reproject overlay content while the camera x/z sit on this grid, keep MIA_GRID in sync */
private const val FOV_GRID = 64.0

/** The camera's height sits on this grid, half a step above it tells the shaders that the advancement key may be held, keep MIA_HEIGHT_GRID in sync */
internal const val HEIGHT_GRID = 4096.0

/** Entity rotations reach the client floored to this step (Mth.packDegrees), so the camera only matches the layout on angles that sit on it */
internal const val PACKET_ANGLE = 360f / 256f

/** @property cleared The eye's own block, and the one above it when braced, sent to the player as air or its water while open */
class CameraPlacement(val view: PlaneView, val mirrorView: PlaneView, val cleared: List<Block>)

fun snapToPacketAngle(degrees: Float) = round(degrees / PACKET_ANGLE) * PACKET_ANGLE

fun placeCamera(player: Player, screen: OverlayScreen, fixedEye: Location?): CameraPlacement {
    fun fitted(eye: Location, cleared: List<Block>) = fit(player, eye, screen.layout, screen.shaderCutoff, cleared)
    fun placement(view: PlaneView, cleared: List<Block>) =
        CameraPlacement(view, fitted(view.eye.clone().apply { yaw += 180f }, cleared), cleared)

    val natural = (fixedEye ?: player.eyeLocation).clone().apply {
        yaw = snapToPacketAngle(yaw)
        // Mannequins and fixed item displays stand upright, so any camera pitch shows them tilted
        pitch = 0f
        if (fixedEye == null) y = sunken(this)
    }
    if (fixedEye != null) return placement(PlaneView(snappedToFovGrid(natural), 1.0, screen.layout), emptyList())

    val eyeCell = listOf(natural.block).filter(::clearable)
    val view = fitted(snappedToFovGrid(natural), eyeCell)
    if (view.fit >= CRAMPED_FIT) return placement(view, eyeCell)

    val bracedEye = braced(natural)
    // A two block hole leaves the camera right under its ceiling
    val bracedCells = listOf(bracedEye.block, bracedEye.block.getRelative(BlockFace.UP)).filter(::clearable)
    return placement(fitted(snappedToFovGrid(bracedEye), bracedCells), bracedCells)
}

/**
 * Rays span the screen's width and the page's height at any FOV, since the page shader shows blocks between its content floor and cutoff as page content.
 * The block holding the eye, and fluids around an eye under water, would pull the page in all the way while drawing nothing in front of it.
 * The water surface above such an eye does get drawn in front
 */
private fun fit(player: Player, eye: Location, layout: PlaneLayout, cutoff: Double, cleared: List<Block>): PlaneView {
    val reach = cutoff + FIT_MARGIN
    val halfX = 0.5 / layout.scale * MAX_SCREEN_ASPECT / layout.aspect
    val halfY = 0.5 * WIDEST_FOV
    val eyeBlock = eye.block
    val surface = surfaceAbove(eye)
    val submerged = eye.y < surface
    val fluids = if (submerged) FluidCollisionMode.NEVER else FluidCollisionMode.ALWAYS
    val fit = (0 until FIT_ROWS).flatMap { row -> (0 until FIT_COLUMNS).map { column -> column to row } }.minOf { (column, row) ->
        val x = 0.5 + halfX * (2.0 * column / (FIT_COLUMNS - 1) - 1)
        val y = 0.5 + halfY * (2.0 * row / (FIT_ROWS - 1) - 1)
        val ray = layout.worldAt(eye, x, y, reach).toVector().subtract(eye.toVector())
        val length = ray.length()
        ray.normalize()
        val toBlock = player.world.rayTraceBlocks(eye, ray, length, fluids, false) { it != eyeBlock && it !in cleared }
            ?.hitPosition?.distance(eye.toVector()) ?: length
        val toSurface = if (submerged && ray.y > 0) (surface - eye.y) / ray.y else length
        val nearest = minOf(toBlock, toSurface)
        if (nearest < length) nearest / length - FIT_MARGIN / cutoff else 1.0
    }
    return PlaneView(eye, fit.coerceAtLeast(MIN_PLANE_DISTANCE / PlaneLayout.PLANE_DISTANCE), layout)
}

/** Height of the water surface above an eye under water, at or below the eye when it is not */
private fun surfaceAbove(eye: Location): Double {
    var block = eye.block
    while (true) {
        val height = block.world.getFluidData(block.location).computeHeight(block.location)
        if (height < 1f) return block.y + height.toDouble()
        block = block.getRelative(BlockFace.UP)
    }
}

/** Height that keeps an eye under water away from the surface, at most halfway to the floor */
private fun sunken(eye: Location): Double {
    val surface = surfaceAbove(eye)
    if (eye.y >= surface) return eye.y
    val floor = eye.world.rayTraceBlocks(eye, BlockFace.DOWN.direction, SURFACE_CLEARANCE, FluidCollisionMode.NEVER, true)?.hitPosition?.y
    val deepest = floor?.let { (surface + it) / 2 } ?: Double.NEGATIVE_INFINITY
    return minOf(eye.y, maxOf(surface - SURFACE_CLEARANCE, deepest))
}

private fun snapToFovGrid(v: Double) = (floor(v * FOV_GRID) + 0.5) / FOV_GRID

private fun snappedToFovGrid(eye: Location) = eye.clone().apply {
    x = snapToFovGrid(x)
    y = round(y * HEIGHT_GRID) / HEIGHT_GRID
    z = snapToFovGrid(z)
}

/** In a hole too tight for the page, backs the eye against its block's back face and turns it to the nearest cardinal direction, leaving the most room in front */
private fun braced(eye: Location): Location {
    val yaw = round(eye.yaw / 90f) * 90f
    val radians = Math.toRadians(yaw.toDouble())
    val forward = Vector(-sin(radians), 0.0, cos(radians))
    return eye.block.location.add(0.5, 0.0, 0.5).subtract(forward.multiply(0.5 - BRACE_INSET)).apply {
        y = eye.y
        this.yaw = yaw
    }
}

/** Liquids around the eye only tint the view, while anything else in its block, like a trapdoor overhead, would cover the page */
private fun clearable(block: Block) = !block.type.isAir && !block.isLiquid
