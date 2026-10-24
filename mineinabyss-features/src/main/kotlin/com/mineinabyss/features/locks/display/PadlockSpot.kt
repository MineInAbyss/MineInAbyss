package com.mineinabyss.features.locks.display

import org.bukkit.Location
import org.bukkit.entity.Display
import org.bukkit.util.BoundingBox
import org.joml.Math
import org.joml.Quaternionf
import org.joml.Vector2f
import org.joml.Vector3d
import org.joml.Vector3f
import org.joml.plus

/**
 * @property translation in the display's own frame, so after billboarding +Z points at the viewer
 * @property hitbox world box the clickable hitbox covers, null for a cube around the padlock itself
 * @property scale null for the configured padlock scale
 */
data class PadlockSpot(
    val position: Vector3d, val rotation: Vector2f = Vector2f(),
    val billboard: Display.Billboard = Display.Billboard.FIXED,
    val translation: Vector3f = Vector3f(),
    val roll: Quaternionf = Quaternionf(),
    val hitbox: BoundingBox? = null,
    val scale: Float? = null,
) {
    fun distanceSquared(location: Location) = position.distanceSquared(location.x, location.y, location.z)

    fun renderedCenter(): Vector3d {
        if (billboard != Display.Billboard.FIXED) return position.plus(Vector3f(0f, translation.y, 0f))

        val orientation = Quaternionf().rotationYXZ(-Math.toRadians(rotation.x), Math.toRadians(rotation.y), 0f)
        return position.plus(Vector3f(translation).rotate(orientation))
    }
}
