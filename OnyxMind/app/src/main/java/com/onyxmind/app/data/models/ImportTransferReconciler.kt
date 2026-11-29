package com.onyxmind.app.data.models

import java.io.File
import java.io.IOException

data class ImportReconciliationResult(
    val deletedFiles: Int,
    val failedFiles: Int,
)

class ImportTransferReconciler(
    private val transfersDirectory: File,
) {
    fun candidates(): List<File> {
        val root = transfersDirectory.canonicalFile
        return transfersDirectory.listFiles()
            ?.mapNotNull { file ->
                val canonical = file.canonicalFile
                canonical.takeIf {
                    it.parentFile == root && it.isFile && it.name.endsWith(IMPORT_TEMPORARY_SUFFIX)
                }
            }
            .orEmpty()
    }

    fun reconcile(
        candidates: List<File>,
        protectedTemporaryPaths: Set<String>,
    ): ImportReconciliationResult {
        val root = transfersDirectory.canonicalFile
        val protectedFiles = try {
            protectedTemporaryPaths.mapTo(mutableSetOf()) { File(it).canonicalFile }
        } catch (_: IOException) {
            return ImportReconciliationResult(deletedFiles = 0, failedFiles = candidates.size)
        } catch (_: SecurityException) {
            return ImportReconciliationResult(deletedFiles = 0, failedFiles = candidates.size)
        }

        var deletedFiles = 0
        var failedFiles = 0
        candidates.forEach { candidate ->
            val file = try {
                candidate.canonicalFile
            } catch (_: IOException) {
                failedFiles++
                return@forEach
            } catch (_: SecurityException) {
                failedFiles++
                return@forEach
            }
            if (
                file.parentFile != root ||
                !file.name.endsWith(IMPORT_TEMPORARY_SUFFIX) ||
                file in protectedFiles
            ) {
                return@forEach
            }
            if (!file.exists()) return@forEach
            if (file.isFile && file.delete()) {
                deletedFiles++
            } else {
                failedFiles++
            }
        }
        return ImportReconciliationResult(deletedFiles, failedFiles)
    }

    private companion object {
        const val IMPORT_TEMPORARY_SUFFIX = ".part"
    }
}
