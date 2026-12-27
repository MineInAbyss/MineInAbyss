package com.mineinabyss.features.overlay

import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import net.minecraft.util.Mth
import kotlin.math.abs
import kotlin.math.withSign
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.measureTimedValue

/** Extra turns make the angle to the boat a coarser float than the yaw, so a clamped yaw stays the same when clamped again */
private const val BOAT_TURNS = 3600f

/** Mouse movement turns further than this in degrees, less is float noise or the nudge of a probe */
internal const val MIN_MOUSE_TURN = 0.001f

private val SHORTEST_STAY = 20.milliseconds
private val LONGEST_STAY = 320.milliseconds
private val LONGEST_PAUSE = 300.milliseconds

/** After a stay and round trip of up to this together the aim is back in time for a tick of the client, and the cursor only moves on ticks */
private val HARMLESS_TIME = 52.milliseconds

/**
 * How long after a tick of the client the boat may arrive, to be gone again before the next.
 * The measured round trip also holds a frame or two of the client
 */
private val ARRIVAL_MILLIS = 12..36

data class Aim(val yaw: Float, val pitch: Float)

/**
 * Tells whether the client has a screen open, which it never reports.
 * Only without a screen does the client clamp a boat rider's yaw every frame, and the float math of that clamp rounds off the last bit of the yaw.
 * An aim that comes back with that bit intact was not clamped.
 * Everything here runs on the netty thread
 */
class ScreenProbe(private val horse: AimHorse) {
    private val answers = Channel<Aim>(Channel.UNLIMITED)
    private val ticks = Channel<Unit>(Channel.CONFLATED)
    private var respawns = 0

    /** A client whose frames take longer has not clamped yet, and looks the same as one with a screen open */
    private var stay = SHORTEST_STAY

    var roundTrip = LONGEST_PAUSE
        private set

    /**
     * The client does not tick a player in the boat and misses a short press of the sneak key, so the boat should fit between two ticks.
     * It also sets back a movement that starts during a probe for a round trip, so the pause grows with both to keep that rare
     */
    suspend fun awaitNext() {
        delay(((stay + roundTrip - HARMLESS_TIME) * 7).coerceIn(Duration.ZERO, LONGEST_PAUSE))
        ticks.tryReceive()
        ticks.receive()
        val arrival = roundTrip.inWholeMilliseconds % MILLIS_PER_TICK
        if (arrival !in ARRIVAL_MILLIS) delay((ARRIVAL_MILLIS.first - arrival).mod(MILLIS_PER_TICK).milliseconds)
    }

    /**
     * The cursor stands still while the player is in the boat, so the look is short.
     * A match can also be a slow frame, which [AimHorse.closeScreen] tells apart
     */
    suspend fun closeScreen(aim: Aim): Boolean {
        val turn = (-6..6).map { Mth.wrapDegrees(aim.yaw) + it * 360f - aim.yaw }.minBy { seatAngle(aim.yaw + it) }
        val turned = aim.yaw + turn
        // The bit that is rounded off has to be set
        val nudge = if (turned.toRawBits() and 1 == 0) Math.ulp(turned) else 0f
        horse.boardBoat(turned - seatAngle(turned).withSign(turned) - BOAT_TURNS)
        horse.turn(turn, 0f)
        horse.turn(nudge, 0f)
        delay(stay)
        if (leaveBoat(aim.pitch) != Aim(turned + nudge, aim.pitch)) {
            stay = (stay * 0.95).coerceAtLeast(SHORTEST_STAY)
            return false
        }

        respawns = 0
        horse.closeScreen()
        answers.receive()
        // A client that lost focus does not grab the mouse again and never confirms, so matches that went on until the longest stay count too
        val unfocused = stay == LONGEST_STAY
        stay = (stay * 2).coerceAtMost(LONGEST_STAY)
        return respawns > 1 || unfocused
    }

    fun answer(aim: Aim) {
        answers.trySend(aim)
    }

    fun ticked() {
        ticks.trySend(Unit)
    }

    fun respawn() {
        respawns++
    }

    /** Mounting the horse sets the player's aim back a tick or two, so what the mouse moved since is given back afterwards */
    private suspend fun leaveBoat(pitch: Float): Aim {
        horse.leaveBoat(pitch)
        val (last, time) = measureTimedValue { answers.receive() }
        roundTrip = time
        val landed = answers.receive()
        val lostYaw = Mth.wrapDegrees(last.yaw - landed.yaw)
        val lostPitch = last.pitch - landed.pitch
        if (abs(lostYaw) > MIN_MOUSE_TURN || abs(lostPitch) > MIN_MOUSE_TURN) horse.turn(lostYaw, lostPitch)
        return last
    }

    /**
     * Added to [yaw] it passes the next power of two, where a float has one bit less for the fraction.
     * The boat stops the mouse at 105 degrees, so the smallest angle leaves it the most room
     */
    private fun seatAngle(yaw: Float) = Math.scalb(1f, Math.getExponent(yaw) + 1) - abs(yaw) + 1f
}
