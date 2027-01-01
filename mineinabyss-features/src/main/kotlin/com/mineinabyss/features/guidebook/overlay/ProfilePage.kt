package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.Article
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.overlay.Box
import com.mineinabyss.features.overlay.Emotes
import com.mineinabyss.features.overlay.HoverArea
import com.mineinabyss.features.overlay.ItemElement
import com.mineinabyss.features.overlay.PlaneElement
import com.mineinabyss.features.overlay.Placement
import com.mineinabyss.features.overlay.emoteElement
import com.mineinabyss.features.overlay.tooltipFor

/** Share of its slot a framed button's emote covers */
private const val FRAMED_FILL = 0.62

/** The tilted items in the slots reach about 0.06 behind their own depth, a nearer slot would cut off their top */
private const val SLOT_DISTANCE = 2.12

class ProfilePage(style: GuideStyle, images: GuideImages, content: GuideContent, article: (Article) -> OverlayPage) : ProfileWidgets(style, images, content) {
    private val nameplate = ProfileNameplate(style, images, content)
    private val details = ProfileDetails(style, images, content, article)
    private val gallery = BackgroundGallery(style, images, content)

    val page = OverlayPage("profile", effect = ::paintedBackground, selected = { it.profileView != ProfileView.STATS }) { ctx ->
        val shown = ctx.shownData()
        val values = content.profileValues(shown, muted)
        buildList {
            addAll(chrome(ctx, Tab.PROFILE))
            addAll(nameplate.build(shown))
            add(figure(ctx, shown))
            if (ctx.own || shown.profile.showArmor) addAll(equipment(ctx, shown))
            if (ctx.own || shown.profile.showCoins) addAll(purse(shown, values))
            if (ctx.own) addAll(actionButtons(ctx) + cornerButtons(ctx) + picture(ctx))
            addAll(rightPage(ctx, shown, values))
        }
    }

    private fun paintedBackground(ctx: OverlayBook.Screen) = images.backgroundOf(ctx.shownProfile)?.let { GuideAssets.effect(GuideAssets.background(it)) }

    private fun rightPage(ctx: OverlayBook.Screen, shown: ProfileData, values: Map<String, String>) = when (ctx.state.profileView) {
        ProfileView.STATS -> details.stats(ctx, shown, values)
        ProfileView.BACKGROUNDS -> gallery.build(ctx)
        ProfileView.SETTINGS -> details.settings(ctx, values)
        ProfileView.HELP -> details.help(ctx, values)
    }

    private fun OverlayBook.Screen.toggle(view: ProfileView) = navigate {
        profileView = if (profileView == view) ProfileView.STATS else view
        confirmingBackground = null
    }

    private fun figure(ctx: OverlayBook.Screen, shown: ProfileData) =
        MannequinElement(p.figure.x, p.figure.y, p.figure.w, p.figure.h, ctx.player, shown.look, ctx.state.figureTurn) {
            ctx.state.figureGrabbed = !ctx.state.figureGrabbed
            ctx.refresh()
        }

    private fun picture(ctx: OverlayBook.Screen): PlaneElement {
        val hint = content.profile.backgrounds.hint.takeIf { ctx.state.profileView != ProfileView.BACKGROUNDS }
        return HoverArea("picture", p.picture.box, backdrop = true, label = hint, onClick = { ctx.toggle(ProfileView.BACKGROUNDS) })
    }

    private fun slot(area: Box) = artwork(Emotes.get(GuideAssets.SLOT), area, SLOT_DISTANCE)

    private fun equipment(ctx: OverlayBook.Screen, shown: ProfileData): List<PlaneElement> {
        val gear = shown.player.player?.equipment ?: return emptyList()
        val worn = listOf("helmet" to gear.helmet, "chestplate" to gear.chestplate, "leggings" to gear.leggings, "boots" to gear.boots)
        return worn.flatMapIndexed { i, (name, item) ->
            val area = p.slot.box.run { copy(y = y + i * (h + p.slotGap)) }
            if (item.isEmpty) return@flatMapIndexed listOf(slot(area))

            val placement = Placement(area.x + area.w / 2, area.y + area.h / 2, area.w * p.itemFill, area.h * p.itemFill)
            listOf(slot(area), ItemElement("$name:${item.hashCode()}", item, placement) { item.tooltipFor(ctx.player) })
        }
    }

    private fun purse(shown: ProfileData, values: Map<String, String>): List<PlaneElement> {
        val amounts = content.profile.purse.map { body(fill(it, values, shown.player)) }
        return inline(p.bottom.x, p.bottom.y + (p.bottom.h - lineHeight(s.body)) / 2, amounts)
    }

    private fun actionButtons(ctx: OverlayBook.Screen): List<PlaneElement> {
        val bar = p.bottom
        val w = bar.h / layout.aspect
        return content.profile.buttons.asReversed().flatMapIndexed { i, button ->
            val emote = Emotes.find(button.emote) ?: return@flatMapIndexed emptyList()
            val area = Box(bar.x + bar.w - w - i * (w + p.slotGap), bar.y, w, bar.h)
            val icon = layout.emoteElement(
                emote, scaleOf(emote, if (button.framed) area.h * FRAMED_FILL else area.h),
                area.x + area.w / 2, area.y + area.h / 2, anchorX = 0.5, anchorY = 0.5,
                label = button.hint, hit = area,
            ) { button.actions.forEach { it.run(ctx) } }
            if (button.framed) listOf(slot(area), icon) else listOf(icon)
        }
    }

    private fun cornerButtons(ctx: OverlayBook.Screen): List<PlaneElement> {
        val profile = content.profile
        val settings = cornerButton(ctx, ProfileView.SETTINGS, GuideAssets.BUTTON_SETTINGS, profile.settings.hint, right = l.rightX + l.rightW)
        val help = cornerButton(ctx, ProfileView.HELP, GuideAssets.BUTTON_HELP, profile.help.hint, right = settings.x - p.slotGap)
        return listOf(settings, help)
    }

    private fun cornerButton(ctx: OverlayBook.Screen, view: ProfileView, icon: String, hint: String, right: Double): PlaneElement {
        val open = ctx.state.profileView == view
        val emote = Emotes.get(if (open) GuideAssets.BUTTON_STATS else icon)
        return layout.emoteElement(
            emote, scaleOf(emote, p.cornerSize), right, p.cornerTop, anchorX = 1.0,
            label = if (open) content.profile.stats.hint else hint, depth = GuideAssets.CHROME_DISTANCE, scaleWithDepth = true,
        ) { ctx.toggle(view) }
    }
}
