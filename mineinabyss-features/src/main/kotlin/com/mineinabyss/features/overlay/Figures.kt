package com.mineinabyss.features.overlay

import com.destroystokyo.paper.ClientOption
import com.destroystokyo.paper.SkinParts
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
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

class FigureLook(val profile: ResolvableProfile, val skinParts: SkinParts? = null, val gear: Map<EquipmentSlot, ItemStack> = emptyMap(), val backpack: ItemStack? = null)

object Figures {
    private val HANDS = listOf(EquipmentSlot.HAND, EquipmentSlot.OFF_HAND)
    private val ARMOR = listOf(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET)

    const val HEIGHT = 1.8

    fun look(owner: Player, armor: Boolean = true): FigureLook {
        val worn = (if (armor) ARMOR + HANDS else HANDS).associateWith(owner.equipment::getItem)
        val hat = cosmetic { owner.getCosmeticHat()?.item }?.let { EquipmentSlot.HEAD to it }
        return FigureLook(
            ResolvableProfile.resolvableProfile(owner.playerProfile),
            owner.getClientOption(ClientOption.SKIN_PARTS),
            worn + listOfNotNull(hat),
            cosmetic { owner.getCosmeticBackpack()?.item },
        )
    }

    fun mannequin(viewer: Player, look: FigureLook, at: Location, scale: Double): Mannequin =
        at.spawn<Mannequin> {
            profile = look.profile
            look.skinParts?.let(::setSkinParts)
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
            look.gear.forEach(equipment::setItem)
            setRotation(at.yaw, 0f)
            bodyYaw = at.yaw
        }.shownTo(viewer)

    fun stand(viewer: Player, at: Location, scale: Double): ArmorStand = spawnStand(viewer, at) {
        it.isMarker = true
        it.getAttribute(Attribute.SCALE)?.baseValue = scale
        it.setRotation(at.yaw, 0f)
    }

    private inline fun cosmetic(get: () -> ItemStack?): ItemStack? =
        if (abyss.isHMCCosmeticsEnabled) runCatching(get).getOrNull() else null
}

internal fun <T : Entity> T?.shownTo(viewer: Player): T =
    requireNotNull(this) { "Overlay entity location has no world" }.also { viewer.showEntity(abyss, it) }
