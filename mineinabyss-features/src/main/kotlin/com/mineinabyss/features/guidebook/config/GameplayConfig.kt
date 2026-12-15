package com.mineinabyss.features.guidebook.config

import com.mineinabyss.idofront.serialization.StringsSerializer
import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.EncodeDefault.Mode
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
enum class Placeholder {
    @SerialName("mob") MOB,
    @SerialName("layer") LAYER,
}

@Serializable
class Article(
    val id: String,
    val title: String,
    val body: @Serializable(StringsSerializer::class) List<String> = emptyList(),
    @EncodeDefault(Mode.NEVER) val summary: Map<String, String> = emptyMap(),
    @EncodeDefault(Mode.NEVER) val image: String? = null,
    @EncodeDefault(Mode.NEVER) val placeholder: Placeholder? = null,
    @EncodeDefault(Mode.NEVER) val buttons: List<GuideButton> = emptyList(),
)

@Serializable
class GameplayConfig(
    val title: String = "Gameplay",
    val intro: String = "How things work down here.",
    val articles: List<Article> = emptyList(),
)
