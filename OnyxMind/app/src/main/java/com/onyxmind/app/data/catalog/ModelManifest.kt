package com.onyxmind.app.data.catalog

import android.content.Context
import com.onyxmind.app.domain.model.DownloadSource
import com.onyxmind.app.domain.model.ModelCatalog
import java.net.URI
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class ModelManifestDto(
    val schemaVersion: Int,
    val verifiedAt: String,
    val models: List<ModelManifestEntryDto>,
)

@Serializable
data class ModelManifestEntryDto(
    val modelId: String,
    val repository: String? = null,
    val revision: String? = null,
    val fileName: String? = null,
    val downloadUrl: String? = null,
    val expectedBytes: Long? = null,
    val sha256: String? = null,
    val sourceUrl: String? = null,
    val license: String? = null,
    val licenseUrl: String? = null,
    val licenseNote: String? = null,
    val architecture: String? = null,
    val blockedReason: String? = null,
)

class ModelManifest(
    val schemaVersion: Int,
    val verifiedAt: String,
    val sources: Map<String, DownloadSource>,
    val blockedReasons: Map<String, String>,
) {
    fun sourceFor(modelId: String): DownloadSource? = sources[modelId]
}

object ModelManifestParser {
    private val json = Json { ignoreUnknownKeys = false }

    fun parse(content: String): ModelManifest {
        val dto = json.decodeFromString(ModelManifestDto.serializer(), content)
        ModelManifestValidator.validate(dto)
        val sources = dto.models.mapNotNull { entry ->
            entry.toSource()?.let { entry.modelId to it }
        }.toMap()
        val blockedReasons = dto.models.mapNotNull { entry ->
            entry.blockedReason?.let { entry.modelId to it }
        }.toMap()
        return ModelManifest(dto.schemaVersion, dto.verifiedAt, sources, blockedReasons)
    }

    private fun ModelManifestEntryDto.toSource(): DownloadSource? {
        if (downloadUrl == null) return null
        return DownloadSource(
            modelId = modelId,
            repository = requireNotNull(repository),
            revision = requireNotNull(revision),
            fileName = requireNotNull(fileName),
            downloadUrl = downloadUrl,
            expectedBytes = requireNotNull(expectedBytes),
            sha256 = requireNotNull(sha256),
            sourceUrl = requireNotNull(sourceUrl),
            license = license,
            licenseUrl = licenseUrl,
            licenseNote = licenseNote,
            architecture = requireNotNull(architecture),
        )
    }
}

object ModelManifestValidator {
    private val revisionPattern = Regex("[0-9a-f]{40}")
    private val sha256Pattern = Regex("[0-9a-f]{64}")
    private val repositoryPattern = Regex("[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+")

    fun validate(manifest: ModelManifestDto) {
        require(manifest.schemaVersion == 1) { "Unsupported model manifest schema" }
        require(manifest.verifiedAt.matches(Regex("\\d{4}-\\d{2}-\\d{2}"))) {
            "Invalid manifest verification date"
        }
        val catalogIds = ModelCatalog.models.mapTo(mutableSetOf()) { it.id }
        val manifestIds = manifest.models.map { it.modelId }
        require(manifestIds.size == manifestIds.toSet().size) { "Duplicate model manifest ID" }
        require(manifestIds.toSet() == catalogIds) { "Manifest and catalog IDs differ" }
        manifest.models.forEach(::validateEntry)
    }

    private fun validateEntry(entry: ModelManifestEntryDto) {
        if (entry.blockedReason != null) {
            require(entry.blockedReason == "MODEL_VERSION_UNSPECIFIED") {
                "Unknown manifest blocking reason"
            }
            require(
                listOf(
                    entry.repository,
                    entry.revision,
                    entry.fileName,
                    entry.downloadUrl,
                    entry.expectedBytes,
                    entry.sha256,
                    entry.sourceUrl,
                ).all { it == null },
            ) { "A blocked model must not contain a download source" }
            return
        }

        val repository = requireNotNull(entry.repository) { "Missing repository" }
        val revision = requireNotNull(entry.revision) { "Missing revision" }
        val fileName = requireNotNull(entry.fileName) { "Missing file name" }
        val expectedBytes = requireNotNull(entry.expectedBytes) { "Missing byte count" }
        val sha256 = requireNotNull(entry.sha256) { "Missing SHA-256" }
        val downloadUrl = requireNotNull(entry.downloadUrl) { "Missing download URL" }
        val sourceUrl = requireNotNull(entry.sourceUrl) { "Missing source URL" }

        require(repositoryPattern.matches(repository)) { "Invalid repository" }
        require(revisionPattern.matches(revision)) { "Revision must be a full commit hash" }
        require(fileName.endsWith(".gguf") && !fileName.contains('/')) { "Invalid GGUF file name" }
        require(expectedBytes >= 24L) { "Invalid expected file size" }
        require(sha256Pattern.matches(sha256)) { "Invalid SHA-256" }
        require(!entry.architecture.isNullOrBlank()) { "Missing GGUF architecture" }

        val expectedPath = "/$repository/resolve/$revision/$fileName"
        require(readHttpsUrl(downloadUrl).path == expectedPath) { "Download URL is not pinned" }
        require(readHttpsUrl(sourceUrl).path == "/$repository") { "Invalid source URL" }
        entry.licenseUrl?.let { readHttpsUrl(it) }
    }

    private fun readHttpsUrl(value: String): URI {
        val uri = URI(value)
        require(uri.scheme == "https" && uri.host == "huggingface.co") {
            "Only pinned Hugging Face HTTPS URLs are allowed"
        }
        require(uri.userInfo == null && uri.fragment == null && uri.query == null) {
            "Unexpected URL component"
        }
        return uri
    }
}

class BundledModelManifest(context: Context) {
    private val applicationContext = context.applicationContext

    val value: ModelManifest by lazy {
        val content = applicationContext.assets.open("model_manifest.json").bufferedReader().use {
            it.readText()
        }
        ModelManifestParser.parse(content)
    }
}
