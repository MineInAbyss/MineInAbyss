package com.mineinabyss.features.overlay

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.nms.aliases.toNMS
import kotlinx.coroutines.Job
import kotlinx.coroutines.asCoroutineDispatcher
import net.kyori.adventure.text.Component
import net.minecraft.util.Mth
import org.bukkit.entity.Player
import kotlin.math.abs

/** Degrees of head turn that move the cursor by the height of the screen, keep this and the bounds in sync with overlay_cursor.glsl */
private const val CURSOR_TURN = 150f

/** How far the cursor gets from the middle of the screen, in screen heights */
private const val CURSOR_REACH_X = 0.85f
private const val CURSOR_REACH_Y = 0.48f

/**
 * A moving mouse already shows that no screen is open, and the client reports it every tick.
 * The cursor of a distant player hops when a probe meets a movement, so they get up to this much more
 */
private const val PROBE_STILL_MILLIS = 40L

/**
 * Follows the player's aim, which the client draws as the cursor by itself.
 * The aim arrives on the netty thread, and so do both callbacks
 * @property onMove Gets the degrees the mouse turned and tilted, and whether the cursor was held
 * @property onEscape The player closed the menu with the escape key
 */
class OverlayCursor(
    private val player: Player,
    private val view: PlaneView,
    private val onMove: (turn: Float, tilt: Float, held: Boolean) -> Unit,
    private val onEscape: () -> Unit,
) {
    private val horse = AimHorse(player, view)
    private val probe = ScreenProbe(horse)
    private var probing: Job? = null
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
    private var lastMove = System.currentTimeMillis()

    /** Yaw relative to the page, which counts on past half a turn where the client's own aim wraps */
    private var turned = 0f
    private var heldTurn = 0f
    private var heldPitch = 0f

    fun mount() {
        horse.mount()
        // The client answers a mount with a line on how to dismount
        player.sendActionBar(Component.empty())
        probing = abyss.launch(player.toNMS().connection.connection.channel.eventLoop().asCoroutineDispatcher()) { awaitEscape() }
        mounted = true
    }

    fun remove() {
        probing?.cancel()
        horse.remove()
    }

    private suspend fun awaitEscape() {
        do {
            probe.awaitNext()
            val start = System.currentTimeMillis()
            val still = start - lastMove > PROBE_STILL_MILLIS + (probe.roundTrip.inWholeMilliseconds / 4).coerceAtMost(PROBE_STILL_MILLIS)
        } while (!still || !probe.closeScreen(Aim(lastYaw, lastPitch)) || lastMove >= start)
        onEscape()
    }

    @Synchronized
    fun look(yaw: Float, pitch: Float) {
        val turn = Mth.wrapDegrees(yaw - lastYaw)
        val tilt = pitch - lastPitch
        lastYaw = yaw
        lastPitch = pitch
        turned += turn
        val moved = abs(turn) > MIN_MOUSE_TURN || abs(tilt) > MIN_MOUSE_TURN
        if (moved) lastMove = System.currentTimeMillis()
        if (!mounted) return
        val holding = held
        if (!holding) aim()
        if (moved) onMove(turn, tilt, holding)
    }

    private fun aim() {
        val aimX = turned / CURSOR_TURN
        val aimY = lastPitch / CURSOR_TURN
        val shownX = aimX.coerceIn(-CURSOR_REACH_X, CURSOR_REACH_X)
        val shownY = aimY.coerceIn(-CURSOR_REACH_Y, CURSOR_REACH_Y)
        x = (0.5 + shownX / (view.layout.scale * view.layout.aspect)).toFloat()
        y = (0.5 + shownY / view.layout.scale).toFloat()
        val back = turnTo(shownX * CURSOR_TURN)
        if (horse.turnBack(back, (shownY - aimY) * CURSOR_TURN)) turned = shownX * CURSOR_TURN - back
    }

    /** The answer to a turn is only known up to whole turns, so one has to stay under half a turn to be counted right */
    private fun turnTo(target: Float) = Mth.wrapDegrees(target - turned)

    /** The mouse turns something else while held, so the cursor hides and comes back where it was */
    @Synchronized
    fun hold(hold: Boolean) {
        if (hold == held) return
        held = hold
        if (hold) {
            heldTurn = turned
            heldPitch = lastPitch
        } else {
            val back = turnTo(heldTurn)
            turned = heldTurn - back
            horse.turnNow(back, heldPitch - lastPitch)
        }
        horse.showCursor(!hold)
    }

    /** Whether the pong was an answer to a probe */
    fun pong(id: Int): Boolean {
        if (!horse.isAnswer(id)) return false
        probe.answer(Aim(lastYaw, lastPitch))
        return true
    }

    fun ticked() = probe.ticked()

    fun respawn() = probe.respawn()

    /** The advancement screen has its own redirect, a probe must not take it for the pause menu */
    fun openedAdvancements() {
        lastMove = System.currentTimeMillis()
    }
}
