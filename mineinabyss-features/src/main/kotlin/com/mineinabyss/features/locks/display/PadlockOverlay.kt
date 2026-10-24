package com.mineinabyss.features.locks.display

import com.mineinabyss.features.helpers.ClientEntities
import com.mineinabyss.features.locks.*
import com.mineinabyss.features.locks.select.SelectionOutline
import org.bukkit.Bukkit
import org.bukkit.Color
import org.bukkit.FluidCollisionMode
import org.bukkit.attribute.Attribute
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.util.BoundingBox
import org.bukkit.util.Vector

private val GROUP_OUTLINE_COLOR: Color = Color.fromRGB(0xE0B040)

/** What a viewer gets around nearby padlocks while sneaking or holding a lock item: hitboxes to click, outlines of grouped blocks and the lock's info text */
internal class PadlockOverlay(private val locks: LocksModule) {
    private val display get() = locks.config.display

    fun update(viewer: PadlockViewer, sneaking: Boolean) {
        if (sneaking || viewer.holdingLock) updateHitboxes(viewer) else viewer.clearHitboxes()
        if (sneaking) updateInfo(viewer) else viewer.clearInfo()
    }

    fun onHitboxClick(viewer: PadlockViewer, entityId: Int, attack: Boolean, hand: EquipmentSlot) {
        val player = viewer.player
        val key = viewer.hitboxes.entries.firstOrNull { it.value == entityId }?.key ?: return

        // The hitbox keeps the block behind it from being broken, so a left click only ever ends a selection
        if (attack) {
            locks.selectMode.handleLeftClick(player)
            return
        }

        if (hand != EquipmentSlot.HAND) return
        viewer.lastClickTick = Bukkit.getCurrentTick().takeUnless { it - viewer.lastClickTick < CLICK_COOLDOWN_TICKS } ?: return

        locks.onPadlockClicked(player, holdersOf(viewer, key))
    }

    private fun updateHitboxes(viewer: PadlockViewer) {
        val player = viewer.player
        val location = player.location
        val rangeSquared = display.hitbox.range * display.hitbox.range
        val wanted = viewer.padlocks.filterValues { it.spot.distanceSquared(location) <= rangeSquared }

        // Catches blocks removed without any event, such as by plugins setting blocks directly
        wanted.values.flatMap { it.blocks }.forEach { key ->
            key.block()?.takeUnless(locks.lockables::isLockable)?.let(locks.padlocks::refreshBlock)
        }

        val stale = viewer.hitboxes.keys.filter { it !in wanted }
        ClientEntities.remove(player, stale.mapNotNull(viewer.hitboxes::remove))

        val spawns = wanted.filterKeys { it !in viewer.hitboxes }.flatMap { (key, padlock) ->
            val spot = currentSpot(key) ?: padlock.spot
            val half = (spot.scale ?: display.padlock.scale) * display.hitbox.sizePerScale / 2.0
            val box = spot.hitbox ?: BoundingBox.of(Vector.fromJOML(spot.renderedCenter()), half, half, half)
            val hitbox = PadlockPackets.hitbox(player.world, box)
            viewer.hitboxes[key] = hitbox.id
            ClientEntities.spawn(hitbox)
        }
        ClientEntities.send(player, spawns)

        updateOutlines(viewer)
    }

    /** Each part is judged by its own distance, so a long group never pops in and out as a whole */
    private fun updateOutlines(viewer: PadlockViewer) {
        val location = viewer.player.location
        val rangeSquared = display.outline.range * display.outline.range
        val wanted = viewer.padlocks.asSequence().filter { it.key is GroupKey }.flatMap { it.value.blocks }
            .mapNotNull { member -> member.block()?.let { member to it.distanceSquared(location) } }
            .filter { (_, distance) -> distance <= rangeSquared }
            .sortedBy { (_, distance) -> distance }
            .take(display.outline.max)
            .map { (member, _) -> member }
            .toSet()

        val stale = viewer.outlines.keys.filter { it !in wanted }
        ClientEntities.remove(viewer.player, stale.mapNotNull(viewer.outlines::remove))

        for (member in wanted - viewer.outlines.keys) {
            val block = member.block() ?: continue
            viewer.outlines[member] = SelectionOutline.show(viewer.player, listOf(block), GROUP_OUTLINE_COLOR)
        }
    }

    private fun updateInfo(viewer: PadlockViewer) {
        val target = lookTarget(viewer)
        if (target == viewer.info?.key) return

        viewer.clearInfo()
        if (target == null) return

        val holder = holdersOf(viewer, target).firstOrNull() ?: return
        val lock = holder.read() ?: return
        val groupSpot = (target as? GroupKey)?.let { viewer.padlocks[it]?.spot }
        val anchor = groupSpot?.groupInfoAnchor() ?: holder.infoAnchor(locks.lockables)

        val text = PadlockPackets.text(viewer.player.world, anchor, lockInfoText(viewer.player, lock, locks.messages.padlockInfo))
        ClientEntities.send(viewer.player, ClientEntities.spawn(text))
        viewer.info = PadlockInfo(target, text.id)
    }

    private fun lookTarget(viewer: PadlockViewer): LockKey? {
        val player = viewer.player
        val eye = player.eyeLocation
        val lockables = locks.lockables

        // Lockable blocks without collision still stop the ray, like wire and buttons, any other passable block lets it through
        val result = player.world.rayTrace(
            eye, eye.direction, display.info.range, FluidCollisionMode.NEVER, false, 0.0,
            { it != player && lockables.isLockable(it) },
            { !it.isPassable || lockables.isLockable(it) },
        )

        val key = result?.hitEntity?.let { EntityKey(it.uniqueId) }
            ?: result?.hitBlock?.takeIf(lockables::isLockable)?.lockHolder?.key
        val distance = result?.hitPosition?.distance(eye.toVector()) ?: display.info.range
        val shared = (key as? BlockKey)?.let(viewer.memberOf::get)
        return customTarget(viewer, distance) ?: (shared ?: key)?.takeIf { it in viewer.padlocks }
    }

    /** Entities like furniture have an empty bounding box, so the ray is tested against their custom bounds instead */
    private fun customTarget(viewer: PadlockViewer, within: Double): LockKey? {
        if (locks.lockables.custom == null) return null

        val player = viewer.player
        val eye = player.eyeLocation
        val start = eye.toVector()
        val maxReach = player.getAttribute(Attribute.ENTITY_INTERACTION_RANGE)?.value ?: 4.0
        val reachSquared = (within + maxReach) * (within + maxReach)

        return viewer.padlocks.keys.asSequence().filterIsInstance<EntityKey>().mapNotNull { key ->
            val entity = key.entity()
                ?.takeIf { it.world == player.world && it.location.distanceSquared(eye) <= reachSquared }
                ?: return@mapNotNull null
            val hit = locks.lockables.claim(entity.lockHolder)?.bounds?.rayTrace(start, eye.direction, within) ?: return@mapNotNull null

            key to hit.hitPosition.distanceSquared(start)
        }.minByOrNull { it.second }?.first
    }

    private fun currentSpot(key: LockKey): PadlockSpot? =
        (key as? EntityKey)?.entity()?.lockHolder?.padlockSpot(locks.lockables)

    private fun holdersOf(viewer: PadlockViewer, key: LockKey): List<LockHolder> = when (key) {
        is BlockKey -> listOfNotNull(key.block()?.lockHolder)
        is EntityKey -> listOfNotNull(key.entity()?.lockHolder)
        is GroupKey -> viewer.padlocks[key]?.blocks.orEmpty().mapNotNull { it.block()?.lockHolder }
    }
}
