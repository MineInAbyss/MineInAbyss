package com.mineinabyss.features.achievements.menu.rig

import com.mineinabyss.features.achievements.menu.ui.Screen
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import kotlin.math.abs

class Cursor(
    private val camera: Entity,
    private val owner: Player,
    private val turnPlayer: (Float, Float) -> Unit,
) {
    var x = 0.0
        private set
    var y = 0.0
        private set

    private var ticksUntilNextTurn = 0

    fun update() {
        val forward = camera.location.direction
        val right = forward.clone().crossProduct(Vector(0, 1, 0))
        val look = owner.location.direction
        val along = look.dot(forward)

        var inBounds = false
        if (along > 0.0) {
            val hit = look.multiply(Screen.DISTANCE / along)
            x = hit.dot(right).coerceIn(-Screen.HALF_WIDTH, Screen.HALF_WIDTH)
            y = hit.y.coerceIn(-Screen.HALF_HEIGHT, Screen.HALF_HEIGHT)
            inBounds =
                abs(hit.dot(right)) <= Screen.HALF_WIDTH && abs(hit.y) <= Screen.HALF_HEIGHT
        }

        if (ticksUntilNextTurn > 0) ticksUntilNextTurn--
        if (!inBounds && ticksUntilNextTurn == 0) turnBack(forward, right)
    }

    private fun turnBack(forward: Vector, right: Vector) {
        val target = forward.multiply(Screen.DISTANCE).add(right.multiply(x))
            .add(Vector(0.0, y, 0.0))
        val aim = owner.location.setDirection(target)
        turnPlayer(
            wrapDegrees(aim.yaw - owner.location.yaw),
            aim.pitch - owner.location.pitch
        )
        ticksUntilNextTurn = owner.ping / MILLIS_PER_TICK + 1
    }

    private fun wrapDegrees(degrees: Float) = (degrees + 180f).mod(360f) - 180f

    private companion object {
        const val MILLIS_PER_TICK = 50
    }
}
