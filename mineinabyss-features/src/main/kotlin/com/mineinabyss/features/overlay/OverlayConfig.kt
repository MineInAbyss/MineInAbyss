package com.mineinabyss.features.overlay

import com.mineinabyss.idofront.serialization.DurationSerializer
import kotlinx.serialization.Serializable
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private typealias SerialDuration = @Serializable(DurationSerializer::class) Duration

/**
 * Distances are in blocks
 * @property clickDebounce Attack, interact and arm swing all arrive for one click
 * @property hideInterval How often entities near the camera are hidden and faked blocks resent
 * @property hideMargin How far an entity may move between two scans
 * @property minPlaneDistance Closest the page may be pulled in by a nearby wall
 * @property fitMargin Space kept between the page and the wall that pulled it in
 * @property crampedFit Share of the full page distance below which the eye backs into its block instead
 * @property braceInset Distance from the back face of the block a braced eye sits at
 * @property hoverGrowth Scale factor of a text element while aimed at
 * @property highlightGrowth Scale factor of a highlighted text element
 */
@Serializable
class OverlayConfig(
    val clickDebounce: SerialDuration = 150.milliseconds,
    val hideInterval: SerialDuration = 100.milliseconds,
    val hideMargin: Double = 1.5,
    val minPlaneDistance: Double = 0.3,
    val fitMargin: Double = 0.1,
    val crampedFit: Double = 0.2,
    val braceInset: Double = 0.3,
    val hoverGrowth: Float = 1.1f,
    val highlightGrowth: Float = 1.1f,
) {
    init {
        require(hideInterval.isPositive()) { "Overlay hideInterval must be positive" }
        require(minPlaneDistance > 0) { "Overlay minPlaneDistance must be positive" }
        require(crampedFit in 0.0..1.0) { "Overlay crampedFit must be between 0 and 1" }
    }
}
