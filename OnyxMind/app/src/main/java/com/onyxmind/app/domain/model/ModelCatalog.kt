package com.onyxmind.app.domain.model

enum class ModelTag {
    Small,
    Fast,
}

data class CatalogModel(
    val id: String,
    val family: String,
    val name: String,
    val size: String,
    val ram: String,
    val quantization: String,
    val description: String,
    val recommended: Boolean,
    val preferred: Boolean = false,
    val performanceWarning: Boolean = false,
    val tags: Set<ModelTag> = emptySet(),
)

object ModelCatalog {
    val models = listOf(
        CatalogModel(
            id = "qwen25_15b_q4km",
            family = "QWEN · 1.5B",
            name = "Qwen2.5-1.5B Instruct Abliterated",
            size = "ca. 1 GB",
            ram = "ab 6 GB",
            quantization = "Q4_K_M",
            description = "Schnell und für Einsteiger geeignet. Das Standardmodell für den direkten Einstieg.",
            recommended = true,
            preferred = true,
            tags = setOf(ModelTag.Small, ModelTag.Fast),
        ),
        CatalogModel(
            id = "huihui_qwen3_4b_q4km",
            family = "HUIHUI · 4B",
            name = "Huihui-Qwen3-4B Instruct Abliterated",
            size = "ca. 2–3 GB",
            ram = "ab 8 GB",
            quantization = "Q4_K_M",
            description = "Guter Kompromiss aus Qualität und Geschwindigkeit für Geräte mit 8 GB RAM.",
            recommended = true,
            tags = setOf(ModelTag.Fast),
        ),
        CatalogModel(
            id = "qwen_sealion_4b_vl_q4km",
            family = "QWEN · 4B · VISION",
            name = "Qwen-SEA-LION-v4-4B VL Magic Decensored",
            size = "ca. 2–4 GB",
            ram = "ab 8 GB",
            quantization = "Q4_K_M",
            description = "Mehrsprachiges 4B-Modell mit Vision-Fähigkeit, geeignet für Geräte mit 8 GB RAM.",
            recommended = false,
        ),
    )

    fun findById(id: String): CatalogModel? = models.firstOrNull { it.id == id }
}
