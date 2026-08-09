package com.example.filemanageragent

import android.content.Context
import androidx.room.Room
import com.example.filemanageragent.data.local.FileManagerDatabase
import com.example.filemanageragent.data.repository.FileRepository
import com.example.filemanageragent.data.repository.LocalFileRepository
import com.example.filemanageragent.data.scanner.SafFileScanner
import com.example.filemanageragent.data.security.SecureApiKeyStore
import com.example.filemanageragent.data.security.SecureSessionStore
import com.example.filemanageragent.data.scanner.RawFileScanner
import com.example.filemanageragent.data.repository.AuthRepository
import com.example.filemanageragent.data.repository.BackendAuthRepository
import com.example.filemanageragent.data.repository.AgentRepository
import com.example.filemanageragent.data.repository.AgentMessageFileRepository
import com.example.filemanageragent.data.repository.AgentPlanExecutionRepository
import com.example.filemanageragent.data.repository.AttachmentRepository
import com.example.filemanageragent.data.repository.BackendAgentRepository
import com.example.filemanageragent.data.repository.BackendAttachmentRepository
import com.example.filemanageragent.data.repository.BackendConversationRepository
import com.example.filemanageragent.data.repository.ConversationRepository
import com.example.filemanageragent.data.repository.CloudIndexSyncRepository
import com.example.filemanageragent.data.repository.CloudSyncOutboxWriter
import com.example.filemanageragent.data.repository.CustomCategoryRepository
import com.example.filemanageragent.data.repository.LocalAgentMessageFileRepository
import com.example.filemanageragent.data.preferences.AppPreferencesStore
import com.example.filemanageragent.data.remote.NetworkModule
import com.example.filemanageragent.data.scanner.ShizukuQqFileScanner
import com.example.filemanageragent.data.scanner.MediaStoreIncrementalScanner
import com.example.filemanageragent.data.shizuku.ShizukuAccessManager

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val shizukuAccessManager = ShizukuAccessManager(appContext)

    private val database = Room.databaseBuilder(
        appContext,
        FileManagerDatabase::class.java,
        "file-manager.db",
    ).addMigrations(
        FileManagerDatabase.MIGRATION_1_2,
        FileManagerDatabase.MIGRATION_2_3,
        FileManagerDatabase.MIGRATION_3_4,
        FileManagerDatabase.MIGRATION_4_5,
        FileManagerDatabase.MIGRATION_5_6,
        FileManagerDatabase.MIGRATION_6_7,
        FileManagerDatabase.MIGRATION_7_8,
    ).build()

    val apiKeyStore = SecureApiKeyStore(appContext)
    val sessionStore = SecureSessionStore(appContext)
    private val network = NetworkModule.create(sessionStore)
    val cloudSyncOutboxWriter = CloudSyncOutboxWriter(
        context = appContext,
        database = database,
        fileDao = database.fileDao(),
        syncStateDao = database.syncStateDao(),
        outboxDao = database.syncOutboxDao(),
        sessionStore = sessionStore,
        gson = network.gson,
    )
    private val customCategoryRepository = CustomCategoryRepository(
        context = appContext,
        database = database,
        categoryDao = database.customCategoryDao(),
        fileDao = database.fileDao(),
        outboxWriter = cloudSyncOutboxWriter,
    )
    val preferencesStore = AppPreferencesStore(appContext, customCategoryRepository)

    val fileRepository: FileRepository = LocalFileRepository(
        context = appContext,
        database = database,
        fileDao = database.fileDao(),
        activityDao = database.activityDao(),
        directoryDao = database.managedDirectoryDao(),
        trashDao = database.trashDao(),
        scanner = SafFileScanner(appContext),
        rawScanner = RawFileScanner(),
        mediaStoreScanner = MediaStoreIncrementalScanner(appContext),
        qqScanner = ShizukuQqFileScanner(appContext, shizukuAccessManager),
        shizukuAccessManager = shizukuAccessManager,
        preferencesStore = preferencesStore,
        cloudSyncOutboxWriter = cloudSyncOutboxWriter,
    )

    val authRepository: AuthRepository = BackendAuthRepository(network.api, sessionStore)
    val conversationRepository: ConversationRepository = BackendConversationRepository(network.api)
    val cloudIndexSyncRepository = CloudIndexSyncRepository(
        api = network.api,
        database = database,
        fileDao = database.fileDao(),
        activityDao = database.activityDao(),
        syncStateDao = database.syncStateDao(),
        outboxDao = database.syncOutboxDao(),
        sessionStore = sessionStore,
        preferencesStore = preferencesStore,
        outboxWriter = cloudSyncOutboxWriter,
        gson = network.gson,
    )
    val agentMessageFileRepository: AgentMessageFileRepository =
        LocalAgentMessageFileRepository(database.agentMessageFileDao())
    val attachmentRepository: AttachmentRepository = BackendAttachmentRepository(appContext, network.api)
    val agentRepository: AgentRepository = BackendAgentRepository(
        api = network.api,
    )
    val agentPlanExecutionRepository = AgentPlanExecutionRepository(
        context = appContext,
        database = database,
        dao = database.agentPlanExecutionDao(),
        agentRepository = agentRepository,
        gson = network.gson,
    )
}
