package com.mineinabyss.features.core.signsearch

import com.github.shynixn.mccoroutine.bukkit.launch
import com.mineinabyss.features.abyss
import com.mineinabyss.idofront.commands.brigadier.Args
import com.mineinabyss.idofront.commands.brigadier.IdoCommand
import com.mineinabyss.idofront.commands.brigadier.default
import com.mineinabyss.idofront.features.DICommandContext
import com.mineinabyss.idofront.features.get
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.messaging.info
import com.mineinabyss.idofront.messaging.success
import com.mineinabyss.idofront.plugin.Plugins
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.future.await
import kotlinx.coroutines.launch
import net.kyori.adventure.text.Component
import net.kyori.adventure.text.JoinConfiguration
import net.kyori.adventure.text.Component.text
import net.kyori.adventure.text.event.ClickCallback
import net.kyori.adventure.text.event.ClickEvent
import net.kyori.adventure.text.event.HoverEvent
import net.kyori.adventure.text.format.NamedTextColor.DARK_GRAY
import net.kyori.adventure.text.format.NamedTextColor.GOLD
import net.kyori.adventure.text.format.NamedTextColor.GRAY
import net.kyori.adventure.text.format.NamedTextColor.GREEN
import net.kyori.adventure.text.format.NamedTextColor.RED
import net.kyori.adventure.text.format.NamedTextColor.WHITE
import net.kyori.adventure.text.format.NamedTextColor.YELLOW
import net.kyori.adventure.text.format.TextDecoration
import org.bukkit.Bukkit
import org.bukkit.Location
import org.bukkit.Tag
import org.bukkit.block.Block
import org.bukkit.block.BlockFace
import org.bukkit.block.data.Directional
import org.bukkit.block.data.Rotatable
import org.bukkit.entity.Player
import org.bukkit.util.Vector
import java.util.UUID
import kotlin.math.pow
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.toJavaDuration
import kotlin.time.TimeSource

context(di: DICommandContext)
fun IdoCommand.signSearchCommands() {
    "signs" {
        "search" {
            description = "Search sign text in the world you are in, loaded and saved chunks alike"
            executes.asPlayer().args("terms" to Args.greedyString()) { terms ->
                get<SignSearch>().start(player, SignQuery(terms))
            }
            requires { sender.isOp }
        }
        "page" {
            executes.asPlayer().args("page" to Args.integer(min = 1).default { 1 }) { page ->
                get<SignSearch>().showPage(player, page)
            }
            requires { sender.isOp }
        }
        "cancel" {
            executes {
                if (get<SignSearch>().cancel()) sender.success("Cancelled the running sign search")
                else sender.error("No sign search is running")
            }
            requires { sender.isOp }
        }
        if (Plugins.isEnabled("CoreProtect")) "inspect" {
            description = "Toggle clicking signs to see who wrote on them"
            executes.asPlayer {
                get<SignInspector>().toggle(player)
            }
        }
    }
}

class SignSearch {
    private class Results(val world: UUID, val query: SignQuery, val hits: List<SignHit>)

    private var job: Job? = null
    private val results = mutableMapOf<UUID, Results>()

    fun start(player: Player, query: SignQuery) {
        if (query.terms.isEmpty()) return player.error("Give at least one search term, separate terms with commas")
        if (job?.isActive == true) return player.error("A sign search is already running, stop it with /mia signs cancel")

        val (world, origin) = player.world to player.location
        player.info("Searching signs in ${world.name} for: ${query.terms.joinToString(", ")}")
        job = abyss.launch {
            val started = TimeSource.Monotonic.markNow()
            val progress = ScanProgress()
            val reporter = launch {
                while (true) {
                    delay(5.seconds)
                    player.info("Scanned ${progress.scanned.get()}/${progress.total.get()} chunks, ${progress.matches.get()} matches so far")
                }
            }
            val scan = runCatching { SignScanner.scan(world, query, progress) }
            reporter.cancel()
            scan.onFailure {
                if (it is CancellationException) throw it
                abyss.logger.e("Sign search failed: ${it.stackTraceToString()}")
                return@launch player.error("Sign search failed, see console")
            }

            val hits = progress.hits.sortedBy { (it.sign.x - origin.x).pow(2) + (it.sign.z - origin.z).pow(2) }
            results[player.uniqueId] = Results(world.uid, query, hits)
            val failed = progress.failed.get().takeIf { it > 0 }?.let { ", $it reads failed, see console" }.orEmpty()
            val capped = if (progress.matches.get() > hits.size) ", only the first ${hits.size} are listed, narrow the search" else ""
            player.success("Found ${progress.matches.get()} matching signs in ${progress.scanned.get()} chunks after ${started.elapsedNow().inWholeSeconds}s$failed$capped")
            if (hits.isNotEmpty()) showPage(player, 1)
        }
    }

    fun cancel() = job?.takeIf { it.isActive }?.apply { cancel() } != null

    fun showPage(player: Player, page: Int) {
        val results = results[player.uniqueId] ?: return player.error("Run /mia signs search first")
        if (results.hits.isEmpty()) return player.error("Your last search found no matching signs")
        val pages = Math.ceilDiv(results.hits.size, PAGE_SIZE)
        if (page > pages) return player.error("There are only $pages pages")

        val worldName = Bukkit.getWorld(results.world)?.name ?: "an unloaded world"
        player.sendMessage(text("${results.hits.size} signs in $worldName matching ", GOLD).append(text(results.query.terms.joinToString(", "), RED)))
        results.hits.drop((page - 1) * PAGE_SIZE).take(PAGE_SIZE).forEach { player.sendMessage(describe(it, results)) }
        player.sendMessage(pageNavigation(page, pages))
    }

    private fun teleport(player: Player, hit: SignHit, worldId: UUID) {
        if (!player.isOp) return
        val world = Bukkit.getWorld(worldId) ?: return player.error("That world is no longer loaded")
        abyss.launch {
            world.getChunkAtAsync(hit.sign.x shr 4, hit.sign.z shr 4).await()
            val sign = world.getBlockAt(hit.sign.x, hit.sign.y, hit.sign.z)
            if (!Tag.ALL_SIGNS.isTagged(sign.type)) {
                player.teleportAsync(sign.location.add(0.5, 0.0, 0.5)).await()
                return@launch player.error("The sign is no longer there, teleported to where it was")
            }
            val facing = when (val data = sign.blockData) {
                is Directional -> data.facing
                is Rotatable -> data.rotation
                else -> BlockFace.SOUTH
            }.let { if (hit.frontMatches) it else it.oppositeFace }
            world.getChunkAtAsync(sign.getRelative(facing).location).await()
            player.teleportAsync(standingSpot(sign, facing)).await()
            player.success("Teleported to the sign")
        }
    }

    // Stands the player on the block in front of the matched side, looking at the sign
    private fun standingSpot(sign: Block, facing: BlockFace): Location {
        val front = sign.getRelative(facing)
        val feet = listOf(0, 1, -1).map { front.getRelative(BlockFace.UP, it) }
            .firstOrNull { it.isPassable && it.getRelative(BlockFace.UP).isPassable } ?: sign
        val spot = feet.location.add(0.5, 0.0, 0.5)
        return spot.setDirection(sign.location.toCenterLocation().toVector().subtract(spot.toVector().add(Vector(0.0, EYE_HEIGHT, 0.0))))
    }

    // Built from plain components rather than MiniMessage so sign text can't inject tags
    private fun describe(hit: SignHit, results: Results): Component {
        val worldId = results.world
        val signText = Component.join(
            JoinConfiguration.newlines(),
            text("Front", sideColor(hit.frontMatches)),
            *highlighted(hit.sign.front, results.query),
            text(" ".repeat(DIVIDER_WIDTH), DARK_GRAY, TextDecoration.STRIKETHROUGH),
            text("Back", sideColor(hit.backMatches)),
            *highlighted(hit.sign.back, results.query),
        )
        fun side(name: String, matches: Boolean) = text(name, sideColor(matches)).hoverEvent(HoverEvent.showText(signText))

        return text()
            .append(
                text("[Teleport]", YELLOW)
                    .hoverEvent(HoverEvent.showText(text("Teleport to ${hit.sign.x} ${hit.sign.y} ${hit.sign.z}")))
                    .clickEvent(ClickEvent.callback({ (it as? Player)?.let { player -> teleport(player, hit, worldId) } }, CLICK_OPTIONS))
            )
            .append(text(" ${hit.matched.joinToString(", ")}: ", GRAY))
            .append(side("Front", hit.frontMatches), text(" | ", DARK_GRAY), side("Back", hit.backMatches))
            .build()
    }

    private fun highlighted(lines: List<String>, query: SignQuery) = lines.zip(query.highlights(lines)) { line, marked ->
        val builder = text()
        var start = 0
        for (end in 1..line.length) if (end == line.length || marked[end] != marked[start]) {
            builder.append(text(line.substring(start, end), if (marked[start]) GOLD else WHITE))
            start = end
        }
        builder.build()
    }.toTypedArray()

    private fun sideColor(matches: Boolean) = if (matches) GREEN else RED

    private fun pageNavigation(page: Int, pages: Int): Component {
        fun button(label: String, target: Int, enabled: Boolean) =
            if (!enabled) text(label, DARK_GRAY)
            else text(label, YELLOW).clickEvent(ClickEvent.runCommand("/mia signs page $target")).hoverEvent(HoverEvent.showText(text("Page $target")))

        return text()
            .append(button("« Prev", page - 1, page > 1), text("  Page $page/$pages  ", GRAY), button("Next »", page + 1, page < pages))
            .build()
    }

    private companion object {
        const val PAGE_SIZE = 8
        const val DIVIDER_WIDTH = 24
        const val EYE_HEIGHT = 1.62
        val CLICK_OPTIONS: ClickCallback.Options = ClickCallback.Options.builder()
            .uses(ClickCallback.UNLIMITED_USES)
            .lifetime(30.minutes.toJavaDuration())
            .build()
    }
}
