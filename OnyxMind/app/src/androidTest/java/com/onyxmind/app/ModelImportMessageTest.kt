package com.onyxmind.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.domain.model.ModelImportResult
import com.onyxmind.app.ui.models.importResultMessage
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelImportMessageTest {
    @Test
    fun cleanupFailureDoesNotClaimThatTheTemporaryFileWasDiscarded() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val result = ModelImportResult.TemporaryFileCleanupFailed(ModelImportResult.InvalidGguf)

        val message = importResultMessage(context, result)

        assertTrue(message.contains("Die temporäre Datei konnte nicht entfernt werden"))
        assertTrue(message.contains("beim nächsten App-Start wiederholt"))
        assertTrue(message.contains("keinen unterstützten GGUF-Header"))
        assertFalse(message.contains("Die temporäre Datei wurde verworfen"))
    }

    @Test
    fun ordinaryInvalidGgufMessageDoesNotPromiseCleanup() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext

        val message = importResultMessage(context, ModelImportResult.InvalidGguf)

        assertTrue(message.contains("Es wurde kein Modell aktiviert"))
        assertFalse(message.contains("temporäre Datei wurde verworfen"))
    }
}
