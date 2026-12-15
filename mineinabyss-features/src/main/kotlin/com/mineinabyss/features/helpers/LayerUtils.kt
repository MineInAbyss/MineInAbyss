package com.mineinabyss.features.helpers

import com.mineinabyss.components.layer.Layer
import com.mineinabyss.components.layer.VisitedLayers
import com.mineinabyss.deeperworld.datastructures.Section
import com.mineinabyss.deeperworld.sections.section
import com.mineinabyss.features.abyss
import com.mineinabyss.geary.papermc.tracking.entities.toGearyOrNull
import com.mineinabyss.geary.serialization.setPersisting
import org.bukkit.Location
import org.bukkit.World
import org.bukkit.entity.Player


val Location.layer: Layer? get() = this.section?.let { abyss.layers.worldManager.getLayerForSection(it.key) }

val Section.layer: Layer? get() = abyss.layers.worldManager.getLayerForSection(key)

val World.isAbyssWorld: Boolean get() = abyss.layers.worldManager.isAbyssWorld(this)

private val Player.visits: VisitedLayers get() = toGearyOrNull()?.get<VisitedLayers>() ?: VisitedLayers()

val Player.visitedLayers: Set<String> get() = visits.layers

val Player.revealedLayers: Set<String> get() = visits.revealed

/** A player Geary no longer tracks, like one teleported while quitting, keeps their saved visits */
private inline fun Player.editVisits(edit: VisitedLayers.() -> VisitedLayers) {
    val entity = toGearyOrNull() ?: return
    val edited = visits.edit()
    if (edited != visits) entity.setPersisting(edited)
}

fun Player.markVisited(layer: Layer?) {
    layer?.id?.let { markVisited(it) }
}

fun Player.markVisited(id: String) = editVisits { copy(layers = layers + id) }

fun Player.markRevealed(id: String) = editVisits { copy(revealed = revealed + id) }

fun Player.forgetRevealed() = editVisits { copy(revealed = emptySet()) }

fun Player.forgetVisits() = editVisits { VisitedLayers() }
