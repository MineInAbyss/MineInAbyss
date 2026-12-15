package com.mineinabyss.features.overlay

import net.kyori.adventure.key.Key
import net.kyori.adventure.sound.Sound
import org.bukkit.entity.Player

class OverlaySounds(
    val open: Key? = Key.key("item.book.page_turn"),
    val close: Key? = Key.key("item.book.put"),
    val click: Key? = Key.key("ui.button.click"),
    val volume: Float = 0.6f,
) {
    fun play(player: Player, key: Key?) = key?.let { player.playSound(Sound.sound(it, Sound.Source.MASTER, volume, 1f)) }
}

/**
 * @property postEffect Must sit under mineinabyss:overlay/ so a session lost on a crash gets cleaned up on join
 * @property hidesNearby Hides entities near the camera, which would cover the page
 * @property shaderCutoff Must match the Cutoff uniform of the post effect
 * @property pitchRange Degrees of head turn that span the page height, read on the netty thread
 * @property content While it stays equal and non-null across refreshes, replaced displays linger until the new ones have arrived
 */
interface OverlayScreen {
    val postEffect: Key
    val layout: PlaneLayout get() = PlaneLayout.DEFAULT
    val sounds: OverlaySounds get() = OverlaySounds()
    val hidesNearby: Boolean get() = true
    val shaderCutoff: Double get() = 3.6
    val cursorScale: Float get() = 0.5f
    val pitchRange: Float get() = 120f
    val content: Any? get() = null

    fun build(session: OverlaySession): List<PlaneElement>
    fun scroll(session: OverlaySession, notches: Int) {}
    fun holdsCursor(session: OverlaySession): Boolean = false
    fun drag(session: OverlaySession, yaw: Float, pitch: Float) {}
    fun hint(hovered: PlaneElement?): String =
        hovered?.label?.let { "<gold>$it" } ?: "<gray>Move the mouse to aim, click to select, sneak to close"
}
