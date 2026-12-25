package com.mineinabyss.features.overlay

import net.minecraft.util.Mth
import org.bukkit.entity.Player

/** Degrees of head turn that move the cursor by the height of the screen, keep this and the bounds in sync with overlay_cursor.glsl */
private const val CURSOR_TURN = 150f

/** How far the cursor gets from the middle of the screen, in screen heights */
private const val CURSOR_REACH_X = 0.85f
private const val CURSOR_REACH_Y = 0.48f

/**
 * Follows the player's aim, which the client draws as the cursor by itself.
 * The aim arrives on the netty thread, and so does the callback
 * @property onMove Gets the degrees the mouse turned and tilted, and whether the cursor was held
 */
class OverlayCursor(
    private val player: Player,
    private val view: PlaneView,
    private val onMove: (turn: Float, tilt: Float, held: Boolean) -> Unit,
) {
    private val horse = AimHorse(player, view)
    @Volatile private var mounted = false

    /** In page units, as is [y] */
    @Volatile var x = 0.5f
        private set
    @Volatile var y = 0.5f
        private set
    var held = false
        private set

    private var lastYaw = view.eye.yaw
    private var lastPitch = 0f

    /** Yaw relative to the page, which counts on past half a turn where the client's own aim wraps */
    private var turned = 0f
    private var heldTurn = 0f
    private var heldPitch = 0f

    fun mount() {
        horse.mount()
        mounted = true
    }

    fun remove() = horse.remove()

    @Synchronized
    fun look(yaw: Float, pitch: Float) {
        val turn = Mth.wrapDegrees(yaw - lastYaw)
        val tilt = pitch - lastPitch
        lastYaw = yaw
        lastPitch = pitch
        turned += turn
        if (!mounted) return
        val holding = held
        if (!holding) aim()
        onMove(turn, tilt, holding)
    }

    private fun aim() {
        val aimX = turned / CURSOR_TURN
        val aimY = lastPitch / CURSOR_TURN
        val shownX = aimX.coerceIn(-CURSOR_REACH_X, CURSOR_REACH_X)
        val shownY = aimY.coerceIn(-CURSOR_REACH_Y, CURSOR_REACH_Y)
        x = (0.5 + shownX / (view.layout.scale * view.layout.aspect)).toFloat()
        y = (0.5 + shownY / view.layout.scale).toFloat()
        horse.turnBack((shownX - aimX) * CURSOR_TURN, (shownY - aimY) * CURSOR_TURN)
    }

    /** The mouse turns something else while held, so the cursor hides and comes back where it was */
    @Synchronized
    fun hold(hold: Boolean) {
        if (hold == held) return
        held = hold
        if (hold) {
            heldTurn = turned
            heldPitch = lastPitch
        } else horse.turn(heldTurn - turned, heldPitch - lastPitch)
        horse.showCursor(!hold)
    }
}
