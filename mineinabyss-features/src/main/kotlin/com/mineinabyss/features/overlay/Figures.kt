package com.mineinabyss.features.overlay

import com.destroystokyo.paper.ClientOption
import com.mineinabyss.features.abyss
import com.mineinabyss.features.helpers.getCosmeticBackpack
import com.mineinabyss.features.helpers.getCosmeticHat
import com.mineinabyss.features.helpers.spawnStand
import com.mineinabyss.idofront.spawning.spawn
import io.papermc.paper.datacomponent.item.ResolvableProfile
import net.kyori.adventure.text.Component
import org.bukkit.Location
import org.bukkit.attribute.Attribute
import org.bukkit.entity.ArmorStand
import org.bukkit.entity.Entity
import org.bukkit.entity.Mannequin
import org.bukkit.entity.Player
import org.bukkit.inventory.ItemStack

object Figures {
    const val HEIGHT = 1.8

    fun mannequin(viewer: Player, owner: Player, at: Location, scale: Double): Mannequin =
        at.spawn<Mannequin> {
            profile = ResolvableProfile.resolvableProfile(owner.playerProfile)
            setSkinParts(owner.getClientOption(ClientOption.SKIN_PARTS))
            description = Component.empty()
            isCustomNameVisible = false
            isImmovable = true
            setGravity(false)
            isInvulnerable = true
            isSilent = true
            isCollidable = false
            isPersistent = false
            isVisibleByDefault = false
            getAttribute(Attribute.SCALE)?.baseValue = scale
            val gear = owner.equipment
            equipment.apply {
                setHelmet(cosmetic { owner.getCosmeticHat()?.item } ?: gear.helmet)
                setChestplate(gear.chestplate)
                setLeggings(gear.leggings)
                setBoots(gear.boots)
                setItemInMainHand(gear.itemInMainHand)
                setItemInOffHand(gear.itemInOffHand)
            }
            setRotation(at.yaw, 0f)
            bodyYaw = at.yaw
        }.shownTo(viewer)

    fun stand(viewer: Player, at: Location, scale: Double): ArmorStand = spawnStand(viewer, at) {
        it.isMarker = true
        it.getAttribute(Attribute.SCALE)?.baseValue = scale
        it.setRotation(at.yaw, 0f)
    }

    fun backpack(owner: Player): ItemStack? = cosmetic { owner.getCosmeticBackpack()?.item }

    private inline fun cosmetic(get: () -> ItemStack?): ItemStack? =
        if (abyss.isHMCCosmeticsEnabled) runCatching(get).getOrNull() else null
}

internal fun <T : Entity> T?.shownTo(viewer: Player): T =
    requireNotNull(this) { "Overlay entity location has no world" }.also { viewer.showEntity(abyss, it) }
