package com.mineinabyss.features.guidebook

import com.mineinabyss.features.guidebook.overlay.OverlayBook
import com.mineinabyss.geary.modules.WorldScoped
import com.mineinabyss.geary.modules.observe
import com.mineinabyss.geary.systems.query.query
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import org.bukkit.entity.Player

@Serializable
@SerialName("mineinabyss:open_guidebook")
class OpenGuideBook

fun WorldScoped.createOpenGuideBookAction(book: OverlayBook) = observe<OpenGuideBook>().exec(query<Player>()) { (player) ->
    book.open(player)
}
