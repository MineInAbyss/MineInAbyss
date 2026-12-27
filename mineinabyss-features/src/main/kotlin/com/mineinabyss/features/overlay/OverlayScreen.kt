package com.mineinabyss.features.overlay

import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import org.bukkit.entity.Player

class OverlaySounds(
    val open: Key? = Key.key("item.book.page_turn"),
    val close: Key? = Key.key("item.book.put"),
    val click: Key? = Key.key("ui.button.click"),
    val volume: Float = 0.6f,
    val hover: Sound? = null,
) {
    fun play(player: Player, key: Key?) = key?.let { player.playSound(Sound.sound(it, Sound.Source.MASTER, volume, 1f)) }
}

/**
 * @property hidesNearby Hides entities near the camera, which would cover the page
 * @property shaderCutoff Must match the Cutoff uniform of the post effect
 * @property reserved Part of the page that tooltips stay off
 * @property content While it stays equal and non-null across refreshes, replaced displays linger until the new ones have arrived
 */
interface OverlayScreen {
    val postEffect: Key
    val layout: PlaneLayout get() = PlaneLayout.DEFAULT
    val sounds: OverlaySounds get() = OverlaySounds()
    val hidesNearby: Boolean get() = true
    val shaderCutoff: Double get() = 3.6
    val content: Any? get() = null
    val reserved: Box? get() = null

    fun build(session: OverlaySession): List<PlaneElement>

    /** The page behind the player for the F5 front view, which cannot share elements with the other one */
    fun buildMirror(session: OverlaySession) = build(session)

    fun tick(session: OverlaySession) {}
    fun scroll(session: OverlaySession, notches: Int) {}
    fun holdsCursor(session: OverlaySession): Boolean = false
    fun drag(session: OverlaySession, yaw: Float, pitch: Float) {}
}
