package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.PlaneLayout
import net.kyori.adventure.key.Key

/**
 * GuidePack hands most of these to the guidebook shaders as uniforms.
 * Distances are blocks from the eye, positions are page units
 * @property MARKER_X The fixed scroll marker, the moving one sits MARKER_RATE to its left per unit scrolled
 * @property MARKER_Y Inside the book's top frame, where the page shader paints over the markers
 * @property MARKER_DISTANCE Nothing else may be drawn in front of this
 * @property CHROME_DISTANCE In front of the page shader's clip layer, behind the cursor
 * @property CONTENT_NEAR Overlay content other than markers must stay behind this, the shaders paint nearer pixels as world
 * @property UNCLIPPED_NEAR Content nearer than this is drawn outside the clip rows too
 * @property INK_TO The gallery's page shader makes content from UNCLIPPED_NEAR up to this translucent.
 *   In front of the creatures
 * @property BLURRED_FROM The gallery's page shader blurs content from this distance up to BEHIND_PAGE_FROM
 * @property BEHIND_PAGE_DISTANCE Must stay behind the profile mannequin and in front of SHADER_CUTOFF
 * @property BEHIND_PAGE_FROM The page shader covers content from this distance on.
 *   Between the profile mannequin and BEHIND_PAGE_DISTANCE
 * @property CAMERA_NEAR The client's near plane
 */
object GuideAssets {
    const val MARKER_X = 0.9
    const val MARKER_Y = 0.055
    const val MARKER_RATE = 0.25
    const val MARKER_SCALE = 0.4f
    const val MARKER_DISTANCE = 1.85
    const val MAX_SCROLL = 2.0
    const val MARKER_REACH = MAX_SCROLL * MARKER_RATE
    const val SCAN_MARGIN = 0.02
    const val CHROME_DISTANCE = 1.93
    const val CHROME_BACK_DISTANCE = 1.94
    const val CONTENT_BACK_DISTANCE = PlaneLayout.PLANE_DISTANCE + 0.02
    const val STAMP_DISTANCE = 1.965
    const val INK_TO = 1.975
    const val BLURRED_FROM = 2.46
    const val CONTENT_NEAR = 1.8
    const val UNCLIPPED_NEAR = 1.95
    const val BEHIND_PAGE_DISTANCE = 3.3
    const val BEHIND_PAGE_FROM = 3.15
    const val SHADER_CUTOFF = 3.5
    const val CAMERA_NEAR = 0.05
    const val BLUR_RADIUS = 4.0

    const val PAGE = "page"
    const val MAP = "map"
    const val GALLERY = "bestiary"
    val page = effect(PAGE)
    val gallery = effect(GALLERY)
    fun effect(name: String): Key = Key.key("mineinabyss", "overlay/guidebook/$name")

    const val TAG_BACK = "guidebook_tag_back"
    const val IMAGE_LAYER = "guidebook_image_layer"
    const val MARKER = "guidebook_marker"
    const val NAMEPLATE = "guidebook_nameplate"
    const val SLOT = "lock_button_frame"
    const val FRAME = "guidebook_frame"
    const val FRAME_USED = "guidebook_frame_used"
    const val PROGRESS_BAR = "guidebook_progress_bar"
    const val PROGRESS_FILL = "guidebook_progress_fill"
    const val PROGRESS_FILL_TIP = "guidebook_progress_fill_tip"
    const val LOCKED = "guidebook_locked"
    const val STAMP = "guidebook_stamp"
    const val SEAL = "advancement_special_completed"
    const val SCROLL_LINE = "guidebook_scroll_line"
    const val SCROLL_HANDLE = "guidebook_scrollbar_thumb"
    const val BUTTON_STATS = "guidebook_button_stats"
    const val BUTTON_HELP = "guidebook_button_help"
    const val BUTTON_SETTINGS = "guidebook_button_settings"

    val marker get() = Emotes.get(MARKER)
    fun markerWidth(layout: PlaneLayout) = layout.textWidth(Emotes.width(marker), MARKER_SCALE)
    fun markerHeight(layout: PlaneLayout) = layout.textHeight(marker.height, MARKER_SCALE)

    fun scrollMarkers(layout: PlaneLayout): Box {
        val w = markerWidth(layout)
        val h = markerHeight(layout)
        return Box(MARKER_X - MARKER_REACH - w / 2, MARKER_Y - h / 2, MARKER_REACH + w, h)
    }

    /** Kept apart from the images, which can have the same name */
    fun background(id: String) = "profile_$id"
    fun tab(tab: Tab) = "guidebook_tab_${tab.name.lowercase()}"
}
