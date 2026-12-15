package com.mineinabyss.features.overlay

import org.bukkit.FluidCollisionMode
import org.bukkit.Fluid
import org.bukkit.Location
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.round
import kotlin.math.sin

private const val FIT_COLUMNS = 25
private const val FIT_ROWS = 13
private const val MAX_SCREEN_ASPECT = 21.0 / 9.0

/** The core shaders only reproject overlay content while the camera x/z sit on this grid, keep MIA_GRID in sync */
private const val FOV_GRID = 64.0

/** Entity rotations reach the client floored to this step (Mth.packDegrees), so the camera only matches the layout on angles that sit on it */
private const val PACKET_ANGLE = 360f / 256f

/** At ±90 degrees the page has no right or up axis */
private const val MAX_PITCH = 89f

/** @property cleared The eye's own block, and the one above it when braced, sent to the player as air while open */
class CameraPlacement(val view: PlaneView, val mirrorView: PlaneView, val cleared: List<Block>)

fun snapToPacketAngle(degrees: Float) = round(degrees / PACKET_ANGLE) * PACKET_ANGLE

fun placeCamera(player: Player, screen: OverlayScreen, fixedEye: Location?): CameraPlacement {
    fun fitted(eye: Location, cleared: List<Block>) = fit(player, eye, screen.layout, screen.shaderCutoff, cleared)
    fun placement(view: PlaneView, cleared: List<Block>): CameraPlacement {
        val behind = view.eye.clone().apply {
            yaw += 180f
            pitch = -pitch
        }
        return CameraPlacement(view, fitted(behind, cleared), cleared)
    }

    val natural = (fixedEye ?: player.eyeLocation).clone().apply {
        yaw = snapToPacketAngle(yaw)
        // Mannequins and fixed item displays stand upright, so any camera pitch shows them tilted
        pitch = snapToPacketAngle((fixedEye?.pitch ?: 0f).coerceIn(-MAX_PITCH, MAX_PITCH))
    }
    if (fixedEye != null) return placement(PlaneView(snappedToFovGrid(natural), 1.0, screen.layout), emptyList())

    val eyeCell = listOf(natural.block).filter(::clearable)
    val view = fitted(snappedToFovGrid(natural), eyeCell)
    if (view.fit >= Overlays.config.crampedFit) return placement(view, eyeCell)

    val bracedEye = braced(natural)
    // A two block hole leaves the camera right under its ceiling
    val bracedCells = listOf(bracedEye.block, bracedEye.block.getRelative(BlockFace.UP)).filter(::clearable)
    return placement(fitted(snappedToFovGrid(bracedEye), bracedCells), bracedCells)
}

/**
 * Rays span the whole screen, since the page shader shows blocks between its content floor and cutoff as page content.
 * The block holding the eye, and fluids around an eye under water, would pull the page in all the way while drawing nothing in front of it
 */
private fun fit(player: Player, eye: Location, layout: PlaneLayout, cutoff: Double, cleared: List<Block>): PlaneView {
    val config = Overlays.config
    val reach = cutoff + config.fitMargin
    val halfY = 0.5 / layout.scale
    val halfX = halfY * MAX_SCREEN_ASPECT / layout.aspect
    val eyeBlock = eye.block
    val fluids = if (player.world.getFluidData(eye).fluidType == Fluid.EMPTY) FluidCollisionMode.ALWAYS else FluidCollisionMode.NEVER
    val fit = (0 until FIT_ROWS).flatMap { row -> (0 until FIT_COLUMNS).map { column -> column to row } }.minOf { (column, row) ->
        val x = 0.5 + halfX * (2.0 * column / (FIT_COLUMNS - 1) - 1)
        val y = 0.5 + halfY * (2.0 * row / (FIT_ROWS - 1) - 1)
        val ray = layout.worldAt(eye, x, y, reach).toVector().subtract(eye.toVector())
        val length = ray.length()
        player.world.rayTraceBlocks(eye, ray.normalize(), length, fluids, false) { it != eyeBlock && it !in cleared }
            ?.let { it.hitPosition.distance(eye.toVector()) / length - config.fitMargin / cutoff } ?: 1.0
    }
    return PlaneView(eye, fit.coerceAtLeast(config.minPlaneDistance / PlaneLayout.PLANE_DISTANCE), layout)
}

private fun snapToFovGrid(v: Double) = (floor(v * FOV_GRID) + 0.5) / FOV_GRID

private fun snappedToFovGrid(eye: Location) = eye.clone().apply {
    x = snapToFovGrid(x)
    z = snapToFovGrid(z)
}

/** In a hole too tight for the page, backs the eye against its block's back face and turns it to the nearest cardinal direction, leaving the most room in front */
private fun braced(eye: Location): Location {
    val yaw = round(eye.yaw / 90f) * 90f
    val radians = Math.toRadians(yaw.toDouble())
    val forward = Vector(-sin(radians), 0.0, cos(radians))
    return eye.block.location.add(0.5, 0.0, 0.5).subtract(forward.multiply(0.5 - Overlays.config.braceInset)).apply {
        y = eye.y
        this.yaw = yaw
    }
}

/** Liquids around the eye only tint the view, while anything else in its block, like a trapdoor overhead, would cover the page */
private fun clearable(block: Block) = !block.type.isAir && !block.isLiquid
