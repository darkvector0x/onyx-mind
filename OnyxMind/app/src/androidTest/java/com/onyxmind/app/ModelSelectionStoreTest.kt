package com.onyxmind.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.data.settings.ModelSelectionStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelSelectionStoreTest {
    @Test
    fun selectionSurvivesStoreRecreationAndCanBeCleared() = runBlocking {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val store = ModelSelectionStore(context)

        try {
            store.clearActiveModelId()
            store.setActiveModelId("qwen25_15b_q4km")

            val recreatedStore = ModelSelectionStore(context)
            assertEquals("qwen25_15b_q4km", recreatedStore.activeModelId.first())

            recreatedStore.clearActiveModelId()
            assertNull(store.activeModelId.first())
        } finally {
            store.clearActiveModelId()
        }
    }
}
