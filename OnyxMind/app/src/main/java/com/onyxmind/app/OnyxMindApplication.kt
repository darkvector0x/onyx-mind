package com.onyxmind.app

import android.app.Application
import android.content.Context
import com.onyxmind.app.data.catalog.BundledModelManifest
import com.onyxmind.app.data.chat.ChatDatabase
import com.onyxmind.app.data.chat.DefaultChatRepository
import com.onyxmind.app.data.chat.RoomChatStore
import com.onyxmind.app.data.download.DefaultDownloadRepository
import com.onyxmind.app.data.download.DownloadExecutor
import com.onyxmind.app.data.download.DownloadStorageChecker
import com.onyxmind.app.data.download.ModelDownloadScheduler
import com.onyxmind.app.data.download.OkHttpModelDownloader
import com.onyxmind.app.data.download.OnyxMindDatabase
import com.onyxmind.app.data.download.SystemModelDownloadScheduler
import com.onyxmind.app.data.inference.GgufModelFileResolver
import com.onyxmind.app.data.inference.LlamaJniBridge
import com.onyxmind.app.data.inference.ModelRuntimeManager
import com.onyxmind.app.data.models.DefaultModelRepository
import com.onyxmind.app.data.models.ModelFileStorage
import com.onyxmind.app.data.models.SafModelImporter
import com.onyxmind.app.data.resources.AndroidDeviceResourceReader
import com.onyxmind.app.data.resources.DefaultRamPreflight
import com.onyxmind.app.data.settings.DataStoreSettingsRepository
import com.onyxmind.app.data.settings.ModelSelectionStore
import com.onyxmind.app.domain.chat.ChatRepository
import com.onyxmind.app.domain.inference.ModelRuntime
import com.onyxmind.app.domain.model.ModelImportService
import com.onyxmind.app.domain.model.ModelRepository
import com.onyxmind.app.domain.resources.DeviceResourceReader
import com.onyxmind.app.domain.resources.RamPreflight
import com.onyxmind.app.domain.settings.AutoLoadController
import com.onyxmind.app.domain.settings.SettingsRepository
import java.io.File
import java.util.concurrent.Executors
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.launch

class OnyxMindApplication : Application() {
    lateinit var services: ServiceRegistry
        private set

    override fun onCreate() {
        super.onCreate()
        services = ServiceRegistry(this)
        services.reconcileStorageOnStart()
    }
}

class ServiceRegistry(context: Context) {
    private val applicationContext = context.applicationContext
    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val modelManifest = BundledModelManifest(applicationContext)
    private val fileStorage = ModelFileStorage(applicationContext)
    private val database by lazy { OnyxMindDatabase.create(applicationContext) }
    private val downloadDao by lazy { database.downloadDao() }
    private val chatDatabase by lazy { ChatDatabase.create(applicationContext) }
    private val storageChecker = DownloadStorageChecker(applicationContext)
    private val scheduler: ModelDownloadScheduler = SystemModelDownloadScheduler(applicationContext)
    val deviceResourceReader: DeviceResourceReader = AndroidDeviceResourceReader(applicationContext)

    val settingsRepository: SettingsRepository by lazy {
        DataStoreSettingsRepository(applicationContext)
    }

    val modelRepository: ModelRepository by lazy {
        DefaultModelRepository(
            applicationScope = applicationScope,
            selectionStore = ModelSelectionStore(applicationContext),
            fileStorage = fileStorage,
        )
    }

    val chatRepository: ChatRepository by lazy {
        DefaultChatRepository(RoomChatStore(chatDatabase))
    }

    val modelImporter: ModelImportService by lazy {
        SafModelImporter(
            context = applicationContext,
            fileStorage = fileStorage,
            storageChecker = storageChecker,
            modelManifest = modelManifest,
            modelRepository = modelRepository,
        )
    }

    val ramPreflight: RamPreflight by lazy {
        DefaultRamPreflight(
            resourceReader = deviceResourceReader,
            fileStorage = fileStorage,
        )
    }

    private val nativeDispatcher by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "OnyxMind-Native")
        }.asCoroutineDispatcher()
    }

    private val nativeStopDispatcher by lazy {
        Executors.newSingleThreadExecutor { runnable ->
            Thread(runnable, "OnyxMind-Native-Stop")
        }.asCoroutineDispatcher()
    }

    val modelRuntime: ModelRuntime by lazy {
        ModelRuntimeManager(
            modelRepository = modelRepository,
            modelFileResolver = GgufModelFileResolver(File(applicationContext.filesDir, "models")),
            ramPreflight = ramPreflight,
            nativeRuntime = LlamaJniBridge,
            nativeDispatcher = nativeDispatcher,
            stopDispatcher = nativeStopDispatcher,
        )
    }

    val autoLoadController: AutoLoadController by lazy {
        AutoLoadController(
            settingsRepository = settingsRepository,
            modelRepository = modelRepository,
            modelRuntime = modelRuntime,
        )
    }

    val downloadRepository: DefaultDownloadRepository by lazy {
        DefaultDownloadRepository(
            dao = downloadDao,
            bundledManifest = modelManifest,
            storageChecker = storageChecker,
            fileStorage = fileStorage,
            scheduler = scheduler,
        )
    }

    val downloadExecutor: DownloadExecutor by lazy {
        DownloadExecutor(
            dao = downloadDao,
            bundledManifest = modelManifest,
            fileStorage = fileStorage,
            storageChecker = storageChecker,
            downloader = OkHttpModelDownloader(storageChecker),
            modelRepository = modelRepository,
        )
    }

    fun reconcileStorageOnStart() {
        val importCandidates = try {
            fileStorage.importReconciliationCandidates()
        } catch (_: RuntimeException) {
            emptyList()
        }
        applicationScope.launch {
            val protectedTemporaryPaths = try {
                downloadDao.getUnfinished().mapNotNullTo(mutableSetOf<String>()) { it.temporaryFilePath }
            } catch (_: RuntimeException) {
                null
            }
            if (protectedTemporaryPaths != null) {
                fileStorage.reconcileImportTemporaryFiles(importCandidates, protectedTemporaryPaths)
            }
            downloadRepository.reconcile()
        }
    }
}
