package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideLayer
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.LayerLocation
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.guidebook.config.withName
import com.mineinabyss.features.helpers.layer
import com.mineinabyss.features.helpers.loaded
import com.mineinabyss.features.helpers.revealedLayers
import com.mineinabyss.features.okibotravel.OkiboTravelConfig
import com.mineinabyss.features.okibotravel.OkiboTravelFeature
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.OverlayElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.idofront.messaging.error
import com.mineinabyss.idofront.time.inWholeTicks
import net.kyori.adventure.key.Key
import org.bukkit.Location

private class Place(val entry: LayerLocation, val center: Location?)

class LocationsPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    val page = OverlayPage("locations", effect = ::locationEffect, selected = { it.selectedLocation != null }) { ctx ->
        val layers = content.layers.layers
        val discovered = content.discovered(ctx.player)
        val expanded = ctx.state.expandedLayer
            ?: ctx.player.location.layer?.id?.takeIf { it in discovered }
            ?: layers.firstOrNull { it.id in discovered }?.id
            ?: layers.firstOrNull()?.id
            ?: ""
        val places = placesIn(expanded)
        fun select(id: String) = ctx.navigate {
            expandedLayer = id
            selectedLocation = null
        }
        val selected = ctx.state.selectedLocation?.let { id -> places.firstOrNull { it.entry.id == id } }
        // A place with its own image takes the only effect chain, so the map gives way to the plain list
        val left = if (selected?.entry?.image == null) layerMap(ctx, discovered, expanded, ::select) else layerList(ctx, discovered, expanded, ::select)
        val right = if (selected == null) placeList(ctx, expanded, places.map { it.entry }) else placeDetail(ctx, selected)
        chrome(ctx, Tab.LOCATIONS) + left + right
    }

    private fun placesIn(layer: String): List<Place> {
        val layerIds = content.layers.layers.map { it.id }
        fun listedLayer(location: Location) = location.layer?.id?.takeIf { it in layerIds } ?: layerIds.firstOrNull()
        val stations = loaded<OkiboTravelConfig>(OkiboTravelFeature)?.okiboStations.orEmpty()
            .filter { listedLayer(it.location) == layer }
            .map { station ->
                Place(LayerLocation("okibo_${station.id}", station.displayName, layer, description = content.layers.stationDescription), station.location)
            }
        val configured = content.locations.locations.filter { it.layer == layer }.map { Place(it, content.locations.center(it)) }
        return stations + configured
    }

    private fun layerList(ctx: PageContext, discovered: Set<String>, expanded: String, onSelect: (String) -> Unit): List<PlaneElement> =
        column(l.leftX, l.top, l.leftW, heading("$title${content.layers.title}"), center = true) +
            layerColumn(ctx, l.leftW, expanded, known = discovered, dimUnselected = false, onSelect = onSelect)

    private fun placeList(ctx: PageContext, expanded: String, places: List<LayerLocation>): List<PlaneElement> {
        val layers = content.layers
        val entries = places.map { place ->
            val marked = if (ctx.hasWaypoint(place)) "<${c.marked}>${layers.markedPrefix}" else ""
            link("$marked${place.name}") { ctx.navigate { selectedLocation = place.id } }
        }.ifEmpty { listOf(body(layers.emptyLayer)) }
        return column(l.rightX, l.top, l.rightW, heading(content.layer(expanded).colored), center = true) +
            column(l.rightX, l.top + l.placesTop, l.rightW, entries)
    }

    private fun placeDetail(ctx: PageContext, place: Place): List<PlaneElement> {
        val layers = content.layers
        val entry = place.entry
        val slotHeight = entry.image?.let(images::height) ?: layout.textHeight(Emotes.get(GuideAssets.IMAGE_LAYER).height, s.image)
        val waypoint = link(if (ctx.hasWaypoint(entry)) layers.unmark else layers.mark) {
            if (!ctx.toggleWaypoint(entry, place.center)) ctx.player.error(layers.noPosition)
            ctx.refresh()
        }
        val details = listOf(heading("$title${entry.name}"), body(entry.description.ifEmpty { layers.noDescription }), waypoint)
        return scrolled(ctx, l.top) { top ->
            val slotImage = if (entry.image == null) image(l.rightX, top, l.rightW, Emotes.get(GuideAssets.IMAGE_LAYER)) else null
            listOfNotNull(slotImage) + column(l.rightX, top + slotHeight + l.imageGap, l.rightW, details)
        }
    }

    private fun locationEffect(state: BookState): Key =
        state.selectedLocation?.let(content.locations::get)?.image?.let(GuideAssets::effect) ?: GuideMap.EFFECT

    private fun layerMap(ctx: PageContext, discovered: Set<String>, expanded: String, onSelect: (String) -> Unit): List<PlaneElement> {
        val known = content.layers.layers.withIndex()
            .filter { (_, layer) -> layer.id in discovered }
            .associate { (band, layer) -> band to layer }
        fun bandOf(id: String?) = known.entries.firstOrNull { it.value.id == id }?.key
        queueReveals(ctx.state, known, ctx.player.revealedLayers)

        val map = style.map
        fun beside(band: Int, x: Double, w: Double, text: String): OverlayElement {
            val top = (map.top(band) + map.bottom(band)) / 2 - lineHeight(s.small) / 2
            return column(x, top, w, small(text), center = true).single()
        }
        val iconX = map.x + map.w + l.mapIcons.gap
        val icons = known.mapValues { (band, layer) -> layer.whistle?.let { beside(band, iconX, l.mapIcons.width, ":$it:") } }
        val hereMark = bandOf(ctx.player.location.layer?.id)?.takeIf { t.hereMarker.isNotEmpty() }
            ?.let { beside(it, iconX + l.mapIcons.width, l.mapIcons.hereWidth, ctx.withName(t.hereMarker)) }

        val selectedBand = bandOf(expanded) ?: 0
        val highlight = BandHighlight(layout, selectedBand)
        val bands = known.map { (band, layer) ->
            val area = Box(map.x, map.top(band), map.w, map.bottom(band) - map.top(band))
            fun hover(on: Boolean) {
                highlight.select(if (on) band else selectedBand)
                icons[band]?.grow(if (on) s.whistleHover else 1f)
            }
            MapBandElement(band, area, layer.name, ::hover) { onSelect(layer.id) }
        }
        return fogSignals(ctx.state, known) + highlight + bands + icons.values.filterNotNull() + listOfNotNull(hereMark)
    }

    private fun queueReveals(state: BookState, known: Map<Int, GuideLayer>, revealed: Set<String>) {
        val r = style.reveal
        val ticks = r.durationTicks
        val pending = known.filterValues { layer -> layer.id !in revealed && state.reveals.none { it.layer == layer.id } }
        pending.entries.forEachIndexed { i, (band, layer) ->
            state.reveals += Reveal(layer.id, band, progress = -((r.hold + r.stagger * i).inWholeTicks.toDouble() / ticks))
        }
    }

    private fun fogSignals(state: BookState, known: Map<Int, GuideLayer>) = (0 until GuideMap.BANDS).mapNotNull { band ->
        val reveal = state.reveals.firstOrNull { it.band == band }
        when {
            reveal != null -> FogSignal(layout, band, reveal.progress)
            band in known -> null
            else -> FogSignal(layout, band, 0.0)
        }
    } + FogReference(layout)
}
