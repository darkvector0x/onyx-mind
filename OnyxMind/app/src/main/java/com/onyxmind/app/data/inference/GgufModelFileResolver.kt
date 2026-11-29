package com.onyxmind.app.data.inference

import com.onyxmind.app.domain.inference.AvailableModelFileResolver
import com.onyxmind.app.domain.model.GgufHeaderValidator
import com.onyxmind.app.domain.model.ModelCatalog
import java.io.DataInputStream
import java.io.File
import java.io.IOException

class GgufModelFileResolver(
    private val modelsDirectory: File,
) : AvailableModelFileResolver {
    override fun resolve(modelId: String): File? {
        if (ModelCatalog.findById(modelId) == null && !IMPORTED_ID_PATTERN.matches(modelId)) {
            return null
        }
        return try {
            val root = modelsDirectory.canonicalFile
            val file = File(root, "$modelId.gguf").canonicalFile
            if (
                file.parentFile != root ||
                !file.isFile ||
                file.length() < GgufHeaderValidator.MINIMUM_HEADER_BYTES
            ) {
                return null
            }
            DataInputStream(file.inputStream().buffered()).use { input ->
                val header = ByteArray(8)
                input.readFully(header)
                file.takeIf {
                    GgufHeaderValidator.hasSupportedHeader(header, file.length())
                }
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }
    }

    private companion object {
        val IMPORTED_ID_PATTERN = Regex("import_[0-9a-f]{64}")
    }
}
