package com.onyxmind.app

import com.onyxmind.app.data.models.ImportTransferReconciler
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ImportTransferReconcilerTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun orphanedImportPartFilesAreDeletedFromTheStartupSnapshot() {
        val transfers = temporaryFolder.newFolder("model-transfers")
        val reconciler = ImportTransferReconciler(transfers)
        val orphan = File(transfers, "orphan-import.part").apply { writeText("incomplete") }
        val unrelated = File(transfers, "notes.tmp").apply { writeText("keep") }

        val candidates = reconciler.candidates()
        val result = reconciler.reconcile(candidates, protectedTemporaryPaths = emptySet())

        assertEquals(listOf(orphan.canonicalFile), candidates)
        assertEquals(1, result.deletedFiles)
        assertEquals(0, result.failedFiles)
        assertFalse(orphan.exists())
        assertTrue(unrelated.isFile)
    }

    @Test
    fun activeModelFilesAreNeverCandidatesOrDeleted() {
        val transfers = temporaryFolder.newFolder("model-transfers")
        val models = temporaryFolder.newFolder("models")
        val reconciler = ImportTransferReconciler(transfers)
        val activeModel = File(models, "qwen25_15b_q4km.gguf").apply { writeText("valid-model") }
        val orphan = File(transfers, "orphan.part").apply { writeText("incomplete") }

        val result = reconciler.reconcile(
            candidates = reconciler.candidates() + activeModel,
            protectedTemporaryPaths = emptySet(),
        )

        assertEquals(1, result.deletedFiles)
        assertTrue(activeModel.isFile)
        assertEquals("valid-model", activeModel.readText())
        assertFalse(orphan.exists())
    }

    @Test
    fun registeredDownloadTemporaryFilesAreProtected() {
        val transfers = temporaryFolder.newFolder("model-transfers")
        val reconciler = ImportTransferReconciler(transfers)
        val download = File(transfers, "active-download.part").apply { writeText("download") }
        val orphan = File(transfers, "orphan.part").apply { writeText("import") }

        val result = reconciler.reconcile(
            candidates = reconciler.candidates(),
            protectedTemporaryPaths = setOf(download.absolutePath),
        )

        assertEquals(1, result.deletedFiles)
        assertTrue(download.isFile)
        assertEquals("download", download.readText())
        assertFalse(orphan.exists())
    }

    @Test
    fun filesCreatedAfterTheStartupSnapshotAreNotTouched() {
        val transfers = temporaryFolder.newFolder("model-transfers")
        val reconciler = ImportTransferReconciler(transfers)
        val candidates = reconciler.candidates()
        val newImport = File(transfers, "new-active-import.part").apply { writeText("active") }

        val result = reconciler.reconcile(candidates, protectedTemporaryPaths = emptySet())

        assertEquals(0, result.deletedFiles)
        assertTrue(newImport.isFile)
        assertEquals("active", newImport.readText())
    }
}
