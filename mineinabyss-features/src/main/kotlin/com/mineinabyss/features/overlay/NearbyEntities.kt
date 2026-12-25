package com.mineinabyss.features.overlay

import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.hideCosmeticBackpack
import com.mineinabyss.features.helpers.showCosmeticBackpack
import com.mineinabyss.idofront.nms.aliases.toNMS
import net.minecraft.network.protocol.game.ClientboundPlayerInfoRemovePacket
import net.minecraft.network.protocol.game.ClientboundPlayerInfoUpdatePacket
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector

/** How far an entity may move between two scans, in blocks */
private const val HIDE_MARGIN = 1.5

/** Hides the entities around the camera from the player, since the page shader cannot tell them from content between its floor and cutoff */
class NearbyEntities(private val player: Player, private val camera: Entity, private val view: PlaneView, private val mirrorView: PlaneView) {
    private val hidden = mutableSetOf<Entity>()

    /** Riders are hidden with their whole group, and entities another plugin hid stay untouched */
    fun hideWithin(shaderCutoff: Double) {
        val eye = view.eye.toVector()
        val facing = view.eye.direction
        fun reach(fit: Double) = shaderCutoff * fit + HIDE_MARGIN
        val outer = reach(maxOf(view.fit, mirrorView.fit))
        view.eye.getNearbyEntities(outer, outer, outer)
            .filter { entity ->
                val offset = entity.boundingBox.offsetFrom(eye)
                offset.length() < reach(if (offset.dot(facing) >= 0) view.fit else mirrorView.fit)
            }
            .map { generateSequence(it, Entity::getVehicle).last() }
            .distinct()
            .filter { it !== camera && it !== player }
            .flatMap { it.withPassengers() }
            .filter { it.isVisibleByDefault && player.canSee(it) }
            .forEach(::hide)
    }

    private fun hide(entity: Entity) {
        player.hideEntity(abyss, entity)
        hidden += entity
        if (entity !is Player) return

        // Paper drops hidden players from the tab list
        player.toNMS().run {
            connection.send(ClientboundPlayerInfoUpdatePacket.createPlayerInitializing(listOf(entity.toNMS()), this))
        }
        if (abyss.isHMCCosmeticsEnabled) entity.hideCosmeticBackpack(player)
    }

    fun show() {
        hidden.forEach { entity ->
            player.showEntity(abyss, entity)
            if (entity is Player && abyss.isHMCCosmeticsEnabled) entity.showCosmeticBackpack(player)
        }
        hidden.clear()
    }

    /** Paper only sends a leaving player's tab list removal to players who can see them */
    fun forget(quitter: Player) {
        if (hidden.remove(quitter)) player.toNMS().connection.send(ClientboundPlayerInfoRemovePacket(listOf(quitter.uniqueId)))
    }

    private fun BoundingBox.offsetFrom(point: Vector) =
        Vector(point.x.coerceIn(minX, maxX), point.y.coerceIn(minY, maxY), point.z.coerceIn(minZ, maxZ)).subtract(point)

    private fun Entity.withPassengers(): List<Entity> = listOf(this) + passengers.flatMap { it.withPassengers() }
}
