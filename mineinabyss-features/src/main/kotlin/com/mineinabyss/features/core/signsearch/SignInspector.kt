package com.mineinabyss.features.core.signsearch

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.deeperworld.sections.correspondingLocation
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.messaging.info
import com.mineinabyss.idofront.plugin.Plugins
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import net.coreprotect.CoreProtect
import net.coreprotect.api.result.SignResult
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor.GOLD
import net.kyori.adventure.text.format.NamedTextColor.GRAY
import net.kyori.adventure.text.format.NamedTextColor.WHITE
import net.kyori.adventure.text.format.NamedTextColor.YELLOW
import org.bukkit.Location
import org.bukkit.Tag
import org.bukkit.entity.Player
import org.bukkit.event.EventHandler
import org.bukkit.event.EventPriority
import org.bukkit.event.Listener
import org.bukkit.event.player.PlayerInteractEvent
import org.bukkit.event.player.PlayerQuitEvent
import org.bukkit.inventory.EquipmentSlot
import java.util.UUID
import kotlin.time.Clock
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SignInspector : Listener {
    private val inspecting = mutableSetOf<UUID>()

    fun toggle(player: Player) {
        if (inspecting.remove(player.uniqueId)) return player.info("Sign inspector disabled")

        inspecting += player.uniqueId
        player.info("Sign inspector enabled, click a sign to see who wrote on it")
    }

    @EventHandler(priority = EventPriority.LOWEST)
    fun PlayerInteractEvent.onInspectSign() {
        if (player.uniqueId !in inspecting) return
        val sign = clickedBlock?.takeIf { Tag.ALL_SIGNS.isTagged(it.type) } ?: return

        isCancelled = true
        if (hand == EquipmentSlot.HAND) inspect(player, sign.location)
    }

    @EventHandler
    fun PlayerQuitEvent.onQuit() {
        inspecting -= player.uniqueId
    }

    private fun inspect(player: Player, location: Location) {
        val api = CoreProtect.getInstance().api
        // DeeperWorld copies the text to the sign in the other section, only the one written on is logged
        val linked = if (Plugins.isEnabled("DeeperWorld")) location.correspondingLocation else null
        abyss.launch {
            val results = withContext(Dispatchers.IO) { listOfNotNull(location, linked).map { api.signLookup(it, ALL_TIME) } }
            if (null in results) return@launch player.error("CoreProtect lookups are disabled")

            val edits = results.filterNotNull().flatten().filter { it.actionId == WRITTEN }.sortedByDescending { it.timestamp }
            if (edits.isEmpty()) return@launch player.info("CoreProtect has no writing logged for this sign")

            player.sendMessage(text("Sign history at ${location.blockX} ${location.blockY} ${location.blockZ}", GOLD))
            edits.take(MAX_EDITS).forEach { player.sendMessage(describe(it)) }
            if (edits.size > MAX_EDITS) player.sendMessage(text("and ${edits.size - MAX_EDITS} older edits", GRAY))
        }
    }

    private fun describe(edit: SignResult): Component {
        val writtenAt = Instant.fromEpochMilliseconds(edit.timestamp)
        val side = if (edit.isFront) "front" else "back"
        return text()
            .append(text("${(Clock.System.now() - writtenAt).inWholeSeconds.seconds} ago ", GRAY).hoverEvent(HoverEvent.showText(text("$writtenAt"))))
            .append(text(edit.player, YELLOW), text(" on the $side: ", GRAY), text(edit.message.trim().ifEmpty { "(cleared)" }, WHITE))
            .build()
    }

    private companion object {
        const val ALL_TIME = 0
        // Dyeing and waxing a sign is logged with its text as well, under another action
        const val WRITTEN = 1
        const val MAX_EDITS = 10
    }
}
