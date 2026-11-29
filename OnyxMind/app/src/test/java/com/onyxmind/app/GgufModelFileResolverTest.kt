package com.onyxmind.app

import com.onyxmind.app.data.inference.GgufModelFileResolver
import java.io.File
import java.io.IOException
import java.nio.file.Files
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assume.assumeNoException
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class GgufModelFileResolverTest {
    @get:Rule
    val temporaryFolder = TemporaryFolder()

    @Test
    fun knownCatalogFileWithSupportedHeaderIsResolvedCanonically() {
        val models = temporaryFolder.newFolder("models")
        val model = File(models, "$CATALOG_ID.gguf").apply { writeBytes(validHeader()) }

        val resolved = GgufModelFileResolver(models).resolve(CATALOG_ID)

        assertEquals(model.canonicalFile, resolved)
    }

    @Test
    fun supportedImportedModelIdIsResolved() {
        val models = temporaryFolder.newFolder("models")
        val importId = "import_${"a".repeat(64)}"
        val model = File(models, "$importId.gguf").apply { writeBytes(validHeader()) }

        val resolved = GgufModelFileResolver(models).resolve(importId)

        assertEquals(model.canonicalFile, resolved)
    }

    @Test
    fun unknownTraversalAndTemporaryIdentifiersAreRejected() {
        val models = temporaryFolder.newFolder("models")
        val resolver = GgufModelFileResolver(models)

        assertNull(resolver.resolve("unknown-model"))
        assertNull(resolver.resolve("../$CATALOG_ID"))
        assertNull(resolver.resolve("$CATALOG_ID.part"))
        assertNull(resolver.resolve("import_${"A".repeat(64)}"))
    }

    @Test
    fun shortCorruptAndMissingFilesAreUnavailable() {
        val models = temporaryFolder.newFolder("models")
        val resolver = GgufModelFileResolver(models)
        val model = File(models, "$CATALOG_ID.gguf")

        model.writeBytes(validHeader().copyOf(8))
        assertNull(resolver.resolve(CATALOG_ID))

        model.writeBytes(validHeader().apply { this[4] = 4 })
        assertNull(resolver.resolve(CATALOG_ID))

        model.delete()
        assertNull(resolver.resolve(CATALOG_ID))
    }

    @Test
    fun canonicalFileOutsideTheModelsDirectoryIsRejected() {
        val root = temporaryFolder.newFolder("root")
        val models = File(root, "models").apply { mkdirs() }
        val outside = File(root, "outside.gguf").apply { writeBytes(validHeader()) }
        val link = File(models, "$CATALOG_ID.gguf")
        try {
            Files.createSymbolicLink(link.toPath(), outside.canonicalFile.toPath())
        } catch (error: IOException) {
            assumeNoException(error)
        } catch (error: UnsupportedOperationException) {
            assumeNoException(error)
        } catch (error: SecurityException) {
            assumeNoException(error)
        }

        assertNull(GgufModelFileResolver(models).resolve(CATALOG_ID))
    }

    private fun validHeader() = ByteArray(24).apply {
        this[0] = 'G'.code.toByte()
        this[1] = 'G'.code.toByte()
        this[2] = 'U'.code.toByte()
        this[3] = 'F'.code.toByte()
        this[4] = 3
    }

    private companion object {
        const val CATALOG_ID = "qwen25_15b_q4km"
    }
}
