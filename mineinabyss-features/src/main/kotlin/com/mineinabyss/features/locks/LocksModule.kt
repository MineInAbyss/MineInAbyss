package com.mineinabyss.features.locks

import com.mineinabyss.components.locks.LockData
import com.mineinabyss.components.locks.lockData
import com.mineinabyss.components.playerDataOrNull
import com.mineinabyss.features.locks.display.PadlockDisplays
import com.mineinabyss.features.locks.menus.LockMenu
import com.mineinabyss.features.locks.menus.LockSettingsMenu
import com.mineinabyss.features.locks.select.LockSelectMode
import com.mineinabyss.geary.papermc.datastore.decodePrefabs
import com.mineinabyss.geary.papermc.toGeary
import com.mineinabyss.geary.papermc.tracking.items.ItemTracking
import com.mineinabyss.guiy.canvas.guiy
import org.bukkit.*
import org.bukkit.block.Block
import org.bukkit.block.data.type.Chest
import org.bukkit.entity.Entity
import org.bukkit.entity.Player
import org.bukkit.inventory.EquipmentSlot
import org.bukkit.inventory.ItemStack

class LocksModule(val config: LocksConfig, val messages: LockMessages, custom: CustomLockables?) {
    val lockables = Lockables(config, custom)
    val circuit = RedstoneCircuit(lockables)
    val selectMode = LockSelectMode(this)
    val padlocks = PadlockDisplays(this)

    fun isLockItem(item: ItemStack?, world: World): Boolean =
        item != null && !item.isEmpty && with(world.toGeary()) { config.lockItem in item.persistentDataContainer.decodePrefabs() }

    fun isHoldingLockItem(player: Player) = isLockItem(player.inventory.itemInMainHand, player.world)

    fun countLockItems(player: Player): Int =
        player.inventory.contents.filterNotNull().filter { isLockItem(it, player.world) }.sumOf { it.amount }

    fun consumeLockItem(player: Player, hand: EquipmentSlot? = null): Boolean {
        val inventory = player.inventory
        val item = when (hand) {
            null -> inventory.contents.firstOrNull { isLockItem(it, player.world) }
            else -> inventory.getItem(hand).takeIf { isLockItem(it, player.world) }
        } ?: return false

        if (player.gameMode != GameMode.CREATIVE) item.subtract()
        return true
    }

    fun createLockItem(world: World): ItemStack? = world.toGeary().getAddon(ItemTracking).createItem(config.lockItem)

    fun templateFor(player: Player): LockData {
        val settings = player.playerDataOrNull?.lockData
        return LockData(
            owner = player.uniqueId,
            players = settings?.lockTemplate.orEmpty() - player.uniqueId,
            guildEnabled = settings?.lockGuildByDefault == true,
        )
    }

    fun openMenu(player: Player, holders: List<LockHolder>) {
        val manageable = holders.filter(player::canManage)
        if (manageable.isEmpty()) return messages.error(player, messages.cannotManage)

        guiy(player) { LockMenu(this, player, manageable) }
    }

    fun openSettings(player: Player) {
        guiy(player) { LockSettingsMenu(this, player) }
    }

    // The client retries a denied main hand click with the off hand, which would open or use what the lock item was aimed at
    fun isOffHandRetry(player: Player, hand: EquipmentSlot): Boolean =
        hand == EquipmentSlot.OFF_HAND && isHoldingLockItem(player) && !isLockItem(player.inventory.itemInOffHand, player.world)

    /**
     * @param denied whether a protection plugin already denied the interaction, managers can still open their locks
     * @return whether the click belonged to the lock item, callers cancel it then
     */
    fun useLockItem(player: Player, item: ItemStack?, hand: EquipmentSlot, denied: Boolean, holder: LockHolder): Boolean {
        if (isOffHandRetry(player, hand)) return true
        if (!isLockItem(item, player.world)) return false

        if (!denied || player.canManage(holder)) applyLockItem(player, holder, hand)
        return true
    }

    private fun applyLockItem(player: Player, holder: LockHolder, hand: EquipmentSlot) {
        if (player.isSneaking || selectMode.isSelecting(player)) {
            // Holding lock items in both hands would otherwise toggle it twice
            if (hand == EquipmentSlot.HAND) selectMode.toggle(player, listOf(holder))
            return
        }

        val existing = holder.read()
        if (existing != null) {
            if (player.canManage(existing)) openMenu(player, listOf(holder))
            else messages.error(player, messages.alreadyLocked)
            return
        }

        if (deniesLocking(player, holder)) return
        if (!consumeLockItem(player, hand)) return

        lockWith(holder, templateFor(player))
        messages.success(player, messages.lockPlaced)
    }

    fun lockWith(holder: LockHolder, data: LockData) {
        holder.write(data)
        playSound(holder.location, Sound.BLOCK_IRON_TRAPDOOR_CLOSE)
        padlocks.refresh(holder)
    }

    fun deniesLocking(player: Player, holder: LockHolder): Boolean {
        if (player.mayLock(holder)) return false

        messages.error(player, messages.protectedRegion)
        return true
    }

    fun onPadlockClicked(player: Player, holders: List<LockHolder>) {
        if (holders.isEmpty()) return

        if (isHoldingLockItem(player)) selectMode.toggle(player, holders) else openMenu(player, holders)
    }

    fun deniesUse(player: Player, holder: LockHolder, notify: Boolean = true): Boolean {
        val lock = holder.read() ?: return false
        if (lockables.isPublicUse(lock, holder) || player.canAccess(lock)) return false

        if (notify) messages.error(player, messages.locked)
        return true
    }

    fun deniesBreak(player: Player, block: Block): Boolean {
        val denial = breakDenial(player, block) ?: LockStorage.mirrorOf(block)?.let { breakDenial(player, it) } ?: return false

        messages.error(player, denial)
        return true
    }

    fun deniesReplacingMirror(player: Player, block: Block): Boolean {
        val mirror = LockStorage.mirrorOf(block)?.takeUnless { it.type.sameBlockAs(block.type) } ?: return false
        val denial = breakDenial(player, mirror) ?: return false

        messages.error(player, denial)
        return true
    }

    private fun breakDenial(player: Player, block: Block): String? = when {
        block.holdsUpLocked(player) -> messages.holdsUpLocked
        block.powersLockedTable(player) -> messages.powersLockedTable
        block.lock.protectsFrom(player) -> messages.cannotBreak
        else -> null
    }

    fun deniesBreak(player: Player?, entity: Entity): Boolean {
        if (!entity.lockData.protectsFrom(player)) return false

        messages.error(player, messages.cannotBreak)
        return true
    }

    fun isProtectedFromWorld(block: Block): Boolean = protectedFromWorld(listOf(block))(block)

    /** Searches for entities hanging on [blocks] only once for all of them */
    fun protectedFromWorld(blocks: Collection<Block>): (Block) -> Boolean {
        val holdingHanging = holdingLockedHanging(blocks)
        return { block ->
            block.isLocked || block.powersLockedTable(null) || block.holdsUpLockedBlock(null) || block in holdingHanging
        }
    }

    fun protectedFromSyncedWorld(blocks: Collection<Block>): (Block) -> Boolean {
        val isProtected = protectedFromWorld(blocks)
        val isMirrorProtected = protectedFromWorld(blocks.mapNotNull(LockStorage::mirrorOf))
        return { block -> isProtected(block) || LockStorage.mirrorOf(block)?.let(isMirrorProtected) == true }
    }

    fun removeLock(stale: LockHolder, player: Player): Boolean {
        val holder = stale.refreshed()?.takeIf { it.read() != null } ?: return false

        holder.write(null)
        giveLockItem(player, holder.location)
        playSound(holder.location, Sound.BLOCK_IRON_TRAPDOOR_OPEN)
        padlocks.refresh(holder)
        return true
    }

    fun giveLockItem(player: Player?, fallback: Location) {
        // Creative players lock for free, so handing one back would create items
        if (player?.gameMode == GameMode.CREATIVE) return

        val item = createLockItem(fallback.world) ?: return
        val leftover = player?.inventory?.addItem(item)?.values ?: listOf(item)
        val dropAt = player?.location ?: fallback
        leftover.forEach { dropAt.world.dropItemNaturally(dropAt, it) }
    }

    /**
     * Call after [block] was broken by someone allowed to.
     * A double chest stays locked through its other half, so no item is returned until both are gone
     *
     * @param knownLock the lock read before something else could clear it, null to read it now
     */
    fun onLockedBlockRemoved(block: Block, player: Player?, knownLock: LockData? = null) {
        val holder = block.lockHolder
        val lock = knownLock ?: holder.read() ?: return

        holder.blocks.forEach(LockStorage::clearRemovedBlock)
        LockStorage.clearMirror(block, lock)

        val otherHalf = holder.blocks.firstOrNull { it != block }
        if (otherHalf != null && block.blockData is Chest) {
            otherHalf.lockHolder.takeIf { it.read() != null }?.let(padlocks::refresh)
            return
        }

        otherHalf?.let { LockStorage.clearMirror(it, lock) }
        giveLockItem(player, block.location.toCenterLocation())
        padlocks.refresh(holder)
    }

    fun onLockedEntityRemoved(entity: Entity, player: Player?) {
        val holder = entity.lockHolder.takeIf { it.read() != null } ?: return

        giveLockItem(player, entity.location)
        padlocks.refresh(holder)
    }

    private fun playSound(at: Location, sound: Sound) = at.world.playSound(at.toCenterLocation(), sound, SoundCategory.BLOCKS, 1f, 1.4f)
}
