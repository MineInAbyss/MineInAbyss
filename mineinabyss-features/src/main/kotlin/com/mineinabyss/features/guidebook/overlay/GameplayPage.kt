package com.mineinabyss.features.guidebook.overlay

import com.mineinabyss.features.guidebook.config.Article
import com.mineinabyss.features.guidebook.config.GuideContent
import com.mineinabyss.features.guidebook.config.GuideStyle
import com.mineinabyss.features.guidebook.config.Placeholder
import com.mineinabyss.features.guidebook.config.Tab
import com.mineinabyss.features.overlay.Emotes

private val Placeholder.glyph get() = when (this) {
    Placeholder.MOB -> GuideAssets.IMAGE_MOB
    Placeholder.LAYER -> GuideAssets.IMAGE_LAYER
}

class GameplayPage(style: GuideStyle, images: GuideImages, content: GuideContent) : GuideWidgets(style, images, content) {
    val page = OverlayPage("gameplay") { ctx ->
        val config = content.gameplay
        val articles = config.articles.map { a -> link(a.title) { ctx.open(article(a)) } }
        chrome(ctx, Tab.GAMEPLAY) + column(l.leftX, l.top, l.leftW, listOf(heading("$title${config.title}"), body(config.intro)) + articles)
    }

    fun article(article: Article): OverlayPage {
        val effect = article.image?.let(GuideAssets::effect)
        return OverlayPage(article.id, effect = { effect }) { ctx ->
            val blocks = listOf(heading("$title${article.title}"), body(article.body)) + buttons(ctx, article.buttons)
            val text = scrolled(ctx, l.top) { column(l.leftX, it, l.leftW, blocks) }
            val summary = article.summary.map { (k, v) -> "$title<b>$k</b><${c.summary}>: $v" }
            val image = article.placeholder?.let { image(l.rightX, l.top, l.rightW, Emotes.get(it.glyph)) }
            val summaryTop = image?.let { it.bottom + l.imageGap } ?: belowImage(article.image)
            chrome(ctx, Tab.GAMEPLAY) + text + column(l.rightX, summaryTop, l.rightW, body(summary)) + listOfNotNull(image)
        }
    }
}
