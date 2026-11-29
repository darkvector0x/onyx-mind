package com.onyxmind.app

import com.onyxmind.app.domain.model.ModelCatalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelCatalogTest {
    @Test
    fun catalogMatchesTheApprovedModelList() {
        assertEquals(
            listOf(
                "Qwen2.5-1.5B Instruct Abliterated",
                "Huihui-Qwen3-4B Instruct Abliterated",
                "Qwen-SEA-LION-v4-4B VL Magic Decensored",
            ),
            ModelCatalog.models.map { it.name },
        )
        assertTrue(ModelCatalog.models.all { it.quantization == "Q4_K_M" })
        assertEquals(listOf("ca. 1 GB", "ca. 2–3 GB", "ca. 2–4 GB"), ModelCatalog.models.map { it.size })
        assertEquals("qwen25_15b_q4km", ModelCatalog.models.single { it.preferred }.id)
    }
}
