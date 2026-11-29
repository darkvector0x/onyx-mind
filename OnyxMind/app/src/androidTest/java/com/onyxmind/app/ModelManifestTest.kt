package com.onyxmind.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.data.catalog.BundledModelManifest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelManifestTest {
    @Test
    fun bundledManifestContainsExactlyThreeVerifiedSources() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val manifest = BundledModelManifest(context).value

        assertEquals(1, manifest.schemaVersion)
        assertEquals(3, manifest.sources.size)
        assertTrue(manifest.blockedReasons.isEmpty())

        val qwen = requireNotNull(manifest.sourceFor("qwen25_15b_q4km"))
        assertEquals(986_049_088L, qwen.expectedBytes)
        assertEquals(
            "59aa9f44bde5349dbe292d7024d197db605f422b8baf65f3246a59abbde4e8e9",
            qwen.sha256,
        )
        assertTrue(qwen.downloadUrl.contains("/resolve/${qwen.revision}/"))
        assertTrue(qwen.downloadUrl.startsWith("https://huggingface.co/"))
    }
}
