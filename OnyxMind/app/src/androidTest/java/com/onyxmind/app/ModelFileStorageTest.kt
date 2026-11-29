package com.onyxmind.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.onyxmind.app.data.models.InvalidGgufFileException
import com.onyxmind.app.data.models.ModelFileStorage
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ModelFileStorageTest {
    @Test
    fun onlyValidInternalCatalogFilesAreAvailable() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = ModelFileStorage(context)
        val modelId = "qwen25_15b_q4km"
        val modelFile = requireNotNull(storage.catalogModelFile(modelId))

        try {
            modelFile.delete()
            assertFalse(storage.isCatalogModelAvailable(modelId))

            assertTrue(modelFile.parentFile?.mkdirs() == true || modelFile.parentFile?.isDirectory == true)
            modelFile.writeBytes(
                byteArrayOf(
                    'G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(),
                    3, 0, 0, 0,
                ) + ByteArray(16),
            )

            assertTrue(modelFile.absolutePath.startsWith(context.filesDir.absolutePath))
            assertTrue(storage.isCatalogModelAvailable(modelId))
            assertEquals(setOf(modelId), storage.availableCatalogModelIds().intersect(setOf(modelId)))

            modelFile.writeBytes(ByteArray(24))
            assertFalse(storage.isCatalogModelAvailable(modelId))
        } finally {
            modelFile.delete()
        }
    }

    @Test
    fun validImportBecomesAvailableWithOriginalNameAndHashIdentity() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = ModelFileStorage(context)
        val sha256 = "1".repeat(64)
        val modelId = "import_$sha256"
        val target = File(context.filesDir, "models/$modelId.gguf")
        val metadata = File(context.filesDir, "model-metadata/$modelId.json")
        val temporary = storage.createTemporaryFile()

        try {
            target.delete()
            metadata.delete()
            temporary.writeBytes(validGgufHeader())

            val imported = storage.promoteImportedModel(temporary, sha256, "Local Model.gguf")

            assertEquals(modelId, imported.id)
            assertEquals("Local Model.gguf", imported.fileName)
            assertEquals(24L, imported.sizeBytes)
            assertTrue(target.isFile)
            assertFalse(temporary.exists())
            assertTrue(storage.isModelAvailable(modelId))
            assertEquals(24L, storage.availableModelFileSize(modelId))
            assertNotNull(storage.findAvailableImportedModelBySha256(sha256))
            assertEquals("Local Model.gguf", storage.availableImportedModels().first { it.id == modelId }.fileName)
        } finally {
            target.delete()
            metadata.delete()
            storage.deleteTemporaryFile(temporary)
        }
    }

    @Test
    fun invalidImportIsNotPromotedAndTemporaryFileCanBeCleanedUp() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val storage = ModelFileStorage(context)
        val sha256 = "2".repeat(64)
        val target = File(context.filesDir, "models/import_$sha256.gguf")
        val temporary = storage.createTemporaryFile()

        try {
            target.delete()
            temporary.writeBytes(ByteArray(24))

            assertThrows(InvalidGgufFileException::class.java) {
                storage.promoteImportedModel(temporary, sha256, "Invalid.gguf")
            }

            assertFalse(target.exists())
            assertTrue(temporary.exists())
            assertFalse(storage.isModelAvailable("import_$sha256"))
        } finally {
            target.delete()
            storage.deleteTemporaryFile(temporary)
        }
    }

    private fun validGgufHeader() = byteArrayOf(
        'G'.code.toByte(), 'G'.code.toByte(), 'U'.code.toByte(), 'F'.code.toByte(),
        3, 0, 0, 0,
    ) + ByteArray(16)
}
