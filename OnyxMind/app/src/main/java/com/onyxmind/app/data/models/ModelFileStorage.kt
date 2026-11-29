package com.onyxmind.app.data.models

import android.content.Context
import com.onyxmind.app.domain.model.GgufHeaderValidator
import com.onyxmind.app.domain.model.ImportedModel
import com.onyxmind.app.domain.model.ModelCatalog
import java.io.DataInputStream
import java.io.File
import java.io.FileNotFoundException
import java.io.FileOutputStream
import java.io.IOException
import java.nio.file.FileAlreadyExistsException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.UUID
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
private data class ImportedModelMetadata(
    val originalFileName: String,
)

class ModelFileStorage(context: Context) {
    private val modelsDirectory = File(context.filesDir, "models")
    private val transfersDirectory = File(context.filesDir, "model-transfers")
    private val metadataDirectory = File(context.filesDir, "model-metadata")
    private val importTransferReconciler = ImportTransferReconciler(transfersDirectory)
    private val json = Json.Default

    fun catalogModelFile(modelId: String): File? {
        ModelCatalog.findById(modelId) ?: return null
        return File(modelsDirectory, "$modelId.gguf")
    }

    fun isCatalogModelAvailable(modelId: String): Boolean {
        val file = catalogModelFile(modelId) ?: return false
        return hasSupportedGgufHeader(file)
    }

    fun availableCatalogModelIds(): Set<String> = ModelCatalog.models
        .mapNotNull { model -> catalogModelFile(model.id) }
        .filter(::hasSupportedGgufHeader)
        .mapTo(mutableSetOf()) { file -> file.nameWithoutExtension }

    fun isModelAvailable(modelId: String): Boolean =
        isCatalogModelAvailable(modelId) || importedModelFile(modelId)?.let(::hasSupportedGgufHeader) == true

    fun availableModelFileSize(modelId: String): Long? {
        val file = catalogModelFile(modelId) ?: importedModelFile(modelId) ?: return null
        return file.takeIf(::hasSupportedGgufHeader)?.length()
    }

    fun availableImportedModels(): List<ImportedModel> =
        modelsDirectory.listFiles()
            ?.filter { file -> IMPORTED_FILE_PATTERN.matches(file.name) && hasSupportedGgufHeader(file) }
            ?.mapNotNull(::toImportedModel)
            ?.sortedBy { model -> model.fileName.lowercase() }
            .orEmpty()

    fun findAvailableImportedModelBySha256(sha256: String): ImportedModel? {
        if (!SHA256_PATTERN.matches(sha256)) return null
        val file = importedModelFile(importedModelId(sha256)) ?: return null
        return file.takeIf(::hasSupportedGgufHeader)?.let(::toImportedModel)
    }

    fun promoteImportedModel(
        temporaryFile: File,
        sha256: String,
        originalFileName: String,
    ): ImportedModel {
        require(SHA256_PATTERN.matches(sha256)) { "Invalid import SHA-256" }
        require(isValidOriginalFileName(originalFileName)) { "Invalid imported file name" }
        val modelId = importedModelId(sha256)
        val target = importedModelFile(modelId) ?: throw IllegalArgumentException("Invalid import ID")
        require(temporaryFile.parentFile == transfersDirectory) { "Unexpected temporary file location" }
        if (!temporaryFile.isFile) throw FileNotFoundException("Temporary import file is missing")
        if (!hasSupportedGgufHeader(temporaryFile)) throw InvalidGgufFileException()
        if (target.exists()) throw FileAlreadyExistsException(target.absolutePath)
        if (!modelsDirectory.exists() && !modelsDirectory.mkdirs()) {
            throw IOException("Could not create the model directory")
        }

        Files.move(temporaryFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        val metadataSaved = try {
            writeImportedModelMetadata(modelId, originalFileName)
            true
        } catch (_: IOException) {
            false
        } catch (_: RuntimeException) {
            false
        }
        return ImportedModel(
            id = modelId,
            fileName = if (metadataSaved) originalFileName else target.name,
            sizeBytes = target.length(),
            sha256 = sha256,
        )
    }

    fun importReconciliationCandidates(): List<File> = importTransferReconciler.candidates()

    fun reconcileImportTemporaryFiles(
        candidates: List<File>,
        protectedTemporaryPaths: Set<String>,
    ): ImportReconciliationResult = importTransferReconciler.reconcile(candidates, protectedTemporaryPaths)

    fun createTemporaryFile(): File {
        if (!transfersDirectory.exists() && !transfersDirectory.mkdirs()) {
            throw IOException("Could not create the model transfer directory")
        }
        return File(transfersDirectory, "${UUID.randomUUID()}.part")
    }

    fun resolveTemporaryFile(path: String): File {
        val file = File(path).canonicalFile
        require(file.parentFile == transfersDirectory.canonicalFile) {
            "Unexpected temporary file location"
        }
        require(file.name.endsWith(".part")) { "Unexpected temporary file name" }
        return file
    }

    fun promoteCatalogModel(temporaryFile: File, modelId: String): File {
        val target = catalogModelFile(modelId) ?: throw IllegalArgumentException("Unknown catalog model")
        require(temporaryFile.parentFile == transfersDirectory) { "Unexpected temporary file location" }
        if (!temporaryFile.isFile) throw FileNotFoundException("Temporary model file is missing")
        if (!hasSupportedGgufHeader(temporaryFile)) throw InvalidGgufFileException()
        if (target.exists()) throw FileAlreadyExistsException(target.absolutePath)
        if (!modelsDirectory.exists() && !modelsDirectory.mkdirs()) {
            throw IOException("Could not create the model directory")
        }

        Files.move(temporaryFile.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        return target
    }

    fun deleteTemporaryFile(file: File): Boolean {
        if (file.parentFile != transfersDirectory) return false
        return !file.exists() || file.delete()
    }

    private fun importedModelFile(modelId: String): File? {
        if (!IMPORTED_ID_PATTERN.matches(modelId)) return null
        return File(modelsDirectory, "$modelId.gguf")
    }

    private fun toImportedModel(file: File): ImportedModel? {
        val modelId = file.name.removeSuffix(".gguf")
        if (!IMPORTED_ID_PATTERN.matches(modelId)) return null
        val sha256 = modelId.removePrefix("import_")
        return ImportedModel(
            id = modelId,
            fileName = readOriginalFileName(modelId) ?: file.name,
            sizeBytes = file.length(),
            sha256 = sha256,
        )
    }

    private fun readOriginalFileName(modelId: String): String? {
        val file = File(metadataDirectory, "$modelId.json")
        if (!file.isFile) return null
        return try {
            json.decodeFromString(ImportedModelMetadata.serializer(), file.readText())
                .originalFileName
                .takeIf(::isValidOriginalFileName)
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        }
    }

    private fun writeImportedModelMetadata(modelId: String, originalFileName: String) {
        if (!metadataDirectory.exists() && !metadataDirectory.mkdirs()) {
            throw IOException("Could not create the model metadata directory")
        }
        val target = File(metadataDirectory, "$modelId.json")
        if (target.exists()) throw FileAlreadyExistsException(target.absolutePath)
        val temporary = File(metadataDirectory, "$modelId.${UUID.randomUUID()}.tmp")
        try {
            val content = json.encodeToString(
                ImportedModelMetadata.serializer(),
                ImportedModelMetadata(originalFileName),
            )
            FileOutputStream(temporary, false).use { output ->
                output.write(content.toByteArray(Charsets.UTF_8))
                output.fd.sync()
            }
            Files.move(temporary.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE)
        } finally {
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun isValidOriginalFileName(fileName: String): Boolean =
        fileName.isNotBlank() &&
            fileName.endsWith(".gguf", ignoreCase = true) &&
            !fileName.contains('/') &&
            !fileName.contains('\\') &&
            fileName == fileName.trim()

    private fun importedModelId(sha256: String): String = "import_$sha256"

    private fun hasSupportedGgufHeader(file: File): Boolean {
        if (!file.isFile || file.length() < GgufHeaderValidator.MINIMUM_HEADER_BYTES) return false
        return try {
            DataInputStream(file.inputStream().buffered()).use { input ->
                val header = ByteArray(8)
                input.readFully(header)
                GgufHeaderValidator.hasSupportedHeader(header, file.length())
            }
        } catch (_: IOException) {
            false
        }
    }

    private companion object {
        val SHA256_PATTERN = Regex("[0-9a-f]{64}")
        val IMPORTED_ID_PATTERN = Regex("import_[0-9a-f]{64}")
        val IMPORTED_FILE_PATTERN = Regex("import_[0-9a-f]{64}\\.gguf")
    }
}

class InvalidGgufFileException : IOException("The file has no supported GGUF header")
