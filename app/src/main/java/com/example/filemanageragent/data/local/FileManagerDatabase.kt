package com.example.filemanageragent.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import com.example.filemanageragent.data.local.dao.AgentMessageFileDao
import com.example.filemanageragent.data.local.dao.AgentPlanExecutionDao
import com.example.filemanageragent.data.local.dao.CustomCategoryDao
import com.example.filemanageragent.data.local.dao.FileActivityDao
import com.example.filemanageragent.data.local.dao.FileDao
import com.example.filemanageragent.data.local.dao.ManagedDirectoryDao
import com.example.filemanageragent.data.local.dao.SyncOutboxDao
import com.example.filemanageragent.data.local.dao.SyncStateDao
import com.example.filemanageragent.data.local.entity.AgentMessageFileEntity
import com.example.filemanageragent.data.local.entity.AgentPlanExecutionEntity
import com.example.filemanageragent.data.local.entity.AgentPlanExecutionItemEntity
import com.example.filemanageragent.data.local.entity.CustomCategoryEntity
import com.example.filemanageragent.data.local.entity.CustomCategoryFileEntity
import com.example.filemanageragent.data.local.entity.FileActivityEntity
import com.example.filemanageragent.data.local.entity.FileEntity
import com.example.filemanageragent.data.local.entity.ManagedDirectoryEntity
import com.example.filemanageragent.data.local.entity.SyncOutboxEntity
import com.example.filemanageragent.data.local.entity.SyncStateEntity
import com.example.filemanageragent.data.local.dao.TrashDao
import com.example.filemanageragent.data.local.entity.TrashEntity

@Database(
    entities = [
        FileEntity::class,
        FileActivityEntity::class,
        ManagedDirectoryEntity::class,
        TrashEntity::class,
        AgentMessageFileEntity::class,
        SyncStateEntity::class,
        SyncOutboxEntity::class,
        CustomCategoryEntity::class,
        CustomCategoryFileEntity::class,
        AgentPlanExecutionEntity::class,
        AgentPlanExecutionItemEntity::class,
    ],
    version = 8,
    exportSchema = true,
)
abstract class FileManagerDatabase : RoomDatabase() {
    abstract fun fileDao(): FileDao
    abstract fun activityDao(): FileActivityDao
    abstract fun managedDirectoryDao(): ManagedDirectoryDao
    abstract fun trashDao(): TrashDao
    abstract fun agentMessageFileDao(): AgentMessageFileDao
    abstract fun syncStateDao(): SyncStateDao
    abstract fun syncOutboxDao(): SyncOutboxDao
    abstract fun customCategoryDao(): CustomCategoryDao
    abstract fun agentPlanExecutionDao(): AgentPlanExecutionDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE file_activities ADD COLUMN fileId INTEGER")
                database.execSQL("ALTER TABLE file_activities ADD COLUMN fileUri TEXT")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL("ALTER TABLE files ADD COLUMN mediaStoreVolume TEXT")
                database.execSQL("ALTER TABLE files ADD COLUMN mediaStoreId INTEGER")
                database.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS index_files_mediaStoreVolume_mediaStoreId " +
                        "ON files(mediaStoreVolume, mediaStoreId)"
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_message_files (
                        conversationId TEXT NOT NULL,
                        messageId TEXT NOT NULL,
                        fileId INTEGER NOT NULL,
                        itemIndex INTEGER NOT NULL,
                        PRIMARY KEY(conversationId, messageId, fileId)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_agent_message_files_conversationId
                    ON agent_message_files(conversationId)
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE INDEX IF NOT EXISTS index_agent_message_files_messageId
                    ON agent_message_files(messageId)
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                // SQLite 的 ALTER TABLE 无法直接添加带随机默认值的非空唯一列，
                // 因此重建两张表并在复制旧数据时一次性补齐稳定 UUID。
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS files_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        fileUid TEXT NOT NULL,
                        uri TEXT NOT NULL,
                        rootTreeUri TEXT NOT NULL,
                        parentUri TEXT,
                        displayName TEXT NOT NULL,
                        mimeType TEXT,
                        sizeBytes INTEGER NOT NULL,
                        modifiedAtMillis INTEGER NOT NULL,
                        discoveredAtMillis INTEGER NOT NULL,
                        category TEXT,
                        sha256 TEXT,
                        isFavorite INTEGER NOT NULL,
                        note TEXT NOT NULL,
                        isProcessed INTEGER NOT NULL,
                        `exists` INTEGER NOT NULL,
                        mediaStoreVolume TEXT,
                        mediaStoreId INTEGER,
                        syncVersion INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO files_new (
                        id, fileUid, uri, rootTreeUri, parentUri, displayName, mimeType,
                        sizeBytes, modifiedAtMillis, discoveredAtMillis, category, sha256,
                        isFavorite, note, isProcessed, `exists`, mediaStoreVolume,
                        mediaStoreId, syncVersion
                    )
                    SELECT
                        id,
                        lower(hex(randomblob(4))) || '-' ||
                        lower(hex(randomblob(2))) || '-4' ||
                        substr(lower(hex(randomblob(2))), 2) || '-' ||
                        substr('89ab', abs(random()) % 4 + 1, 1) ||
                        substr(lower(hex(randomblob(2))), 2) || '-' ||
                        lower(hex(randomblob(6))),
                        uri, rootTreeUri, parentUri, displayName, mimeType,
                        sizeBytes, modifiedAtMillis, discoveredAtMillis, category, sha256,
                        isFavorite, note, isProcessed, `exists`, mediaStoreVolume,
                        mediaStoreId, 1
                    FROM files
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE files")
                database.execSQL("ALTER TABLE files_new RENAME TO files")
                database.execSQL("CREATE UNIQUE INDEX index_files_uri ON files(uri)")
                database.execSQL("CREATE UNIQUE INDEX index_files_fileUid ON files(fileUid)")
                database.execSQL("CREATE INDEX index_files_rootTreeUri ON files(rootTreeUri)")
                database.execSQL("CREATE INDEX index_files_discoveredAtMillis ON files(discoveredAtMillis)")
                database.execSQL("CREATE INDEX index_files_isFavorite ON files(isFavorite)")
                database.execSQL(
                    "CREATE UNIQUE INDEX index_files_mediaStoreVolume_mediaStoreId " +
                        "ON files(mediaStoreVolume, mediaStoreId)"
                )

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS file_activities_new (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        activityUid TEXT NOT NULL,
                        action TEXT NOT NULL,
                        fileName TEXT NOT NULL,
                        detail TEXT NOT NULL,
                        occurredAtMillis INTEGER NOT NULL,
                        fileId INTEGER,
                        fileUri TEXT,
                        fileUid TEXT,
                        syncVersion INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT INTO file_activities_new (
                        id, activityUid, action, fileName, detail, occurredAtMillis,
                        fileId, fileUri, fileUid, syncVersion
                    )
                    SELECT
                        a.id,
                        lower(hex(randomblob(4))) || '-' ||
                        lower(hex(randomblob(2))) || '-4' ||
                        substr(lower(hex(randomblob(2))), 2) || '-' ||
                        substr('89ab', abs(random()) % 4 + 1, 1) ||
                        substr(lower(hex(randomblob(2))), 2) || '-' ||
                        lower(hex(randomblob(6))),
                        a.action, a.fileName, a.detail, a.occurredAtMillis,
                        a.fileId, a.fileUri, f.fileUid, 1
                    FROM file_activities a
                    LEFT JOIN files f ON f.id = a.fileId
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE file_activities")
                database.execSQL("ALTER TABLE file_activities_new RENAME TO file_activities")
                database.execSQL(
                    "CREATE UNIQUE INDEX index_file_activities_activityUid " +
                        "ON file_activities(activityUid)"
                )
                database.execSQL(
                    "CREATE INDEX index_file_activities_occurredAtMillis " +
                        "ON file_activities(occurredAtMillis)"
                )

                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_state (
                        ownerKey TEXT NOT NULL,
                        deviceId TEXT NOT NULL,
                        generationId TEXT NOT NULL,
                        baselineStatus TEXT NOT NULL,
                        expectedFileCount INTEGER NOT NULL,
                        receivedFileCount INTEGER NOT NULL,
                        lastClientSequence INTEGER NOT NULL,
                        lastServerRevision INTEGER NOT NULL,
                        lastSyncAtMillis INTEGER,
                        lastError TEXT,
                        PRIMARY KEY(ownerKey)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS sync_outbox (
                        clientChangeId TEXT NOT NULL,
                        ownerKey TEXT NOT NULL,
                        clientSequence INTEGER NOT NULL,
                        entityType TEXT NOT NULL,
                        entityUid TEXT NOT NULL,
                        operationType TEXT NOT NULL,
                        clientVersion INTEGER NOT NULL,
                        payloadHash TEXT NOT NULL,
                        payloadJson TEXT NOT NULL,
                        status TEXT NOT NULL,
                        retryCount INTEGER NOT NULL,
                        nextAttemptAtMillis INTEGER NOT NULL,
                        lastError TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(clientChangeId)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE UNIQUE INDEX index_sync_outbox_ownerKey_clientSequence " +
                        "ON sync_outbox(ownerKey, clientSequence)"
                )
                database.execSQL(
                    "CREATE INDEX index_sync_outbox_status_nextAttemptAtMillis " +
                        "ON sync_outbox(status, nextAttemptAtMillis)"
                )
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_categories (
                        categoryUid TEXT NOT NULL,
                        name TEXT NOT NULL,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        syncVersion INTEGER NOT NULL,
                        PRIMARY KEY(categoryUid)
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS custom_category_files (
                        categoryUid TEXT NOT NULL,
                        fileUid TEXT NOT NULL,
                        assignedAtMillis INTEGER NOT NULL,
                        syncVersion INTEGER NOT NULL,
                        PRIMARY KEY(categoryUid, fileUid),
                        FOREIGN KEY(categoryUid) REFERENCES custom_categories(categoryUid)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_category_files_categoryUid " +
                        "ON custom_category_files(categoryUid)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_custom_category_files_fileUid " +
                        "ON custom_category_files(fileUid)"
                )
            }
        }

        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_plan_executions (
                        planId TEXT NOT NULL,
                        conversationId TEXT NOT NULL,
                        action TEXT NOT NULL,
                        planJson TEXT NOT NULL,
                        targetTreeUri TEXT,
                        clientExecutionId TEXT NOT NULL,
                        stage TEXT NOT NULL,
                        resultJson TEXT,
                        retryCount INTEGER NOT NULL,
                        nextAttemptAtMillis INTEGER NOT NULL,
                        lastError TEXT,
                        createdAtMillis INTEGER NOT NULL,
                        updatedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(planId)
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_agent_plan_executions_stage ON agent_plan_executions(stage)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_agent_plan_executions_conversationId ON agent_plan_executions(conversationId)")
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_plan_execution_items (
                        planId TEXT NOT NULL,
                        itemIndex INTEGER NOT NULL,
                        fileUid TEXT,
                        localFileId INTEGER,
                        state TEXT NOT NULL,
                        success INTEGER,
                        errorCode TEXT,
                        message TEXT,
                        updatedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(planId, itemIndex),
                        FOREIGN KEY(planId) REFERENCES agent_plan_executions(planId)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                database.execSQL("CREATE INDEX IF NOT EXISTS index_agent_plan_execution_items_planId ON agent_plan_execution_items(planId)")
                database.execSQL("CREATE INDEX IF NOT EXISTS index_agent_plan_execution_items_fileUid ON agent_plan_execution_items(fileUid)")
            }
        }

        /**
         * Version 7 was distributed during development with two different Room schemas: one had
         * the plan-execution foreign key and query indices created by MIGRATION_6_7, while a fresh
         * v7 install created the same tables without those annotations. Rebuild the child table and
         * create all indices idempotently so both variants converge without losing execution data.
         */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: androidx.sqlite.db.SupportSQLiteDatabase) {
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_agent_plan_executions_stage " +
                        "ON agent_plan_executions(stage)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_agent_plan_executions_conversationId " +
                        "ON agent_plan_executions(conversationId)"
                )
                database.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS agent_plan_execution_items_new (
                        planId TEXT NOT NULL,
                        itemIndex INTEGER NOT NULL,
                        fileUid TEXT,
                        localFileId INTEGER,
                        state TEXT NOT NULL,
                        success INTEGER,
                        errorCode TEXT,
                        message TEXT,
                        updatedAtMillis INTEGER NOT NULL,
                        PRIMARY KEY(planId, itemIndex),
                        FOREIGN KEY(planId) REFERENCES agent_plan_executions(planId)
                            ON UPDATE NO ACTION ON DELETE CASCADE
                    )
                    """.trimIndent()
                )
                database.execSQL(
                    """
                    INSERT OR REPLACE INTO agent_plan_execution_items_new (
                        planId, itemIndex, fileUid, localFileId, state, success,
                        errorCode, message, updatedAtMillis
                    )
                    SELECT
                        planId, itemIndex, fileUid, localFileId, state, success,
                        errorCode, message, updatedAtMillis
                    FROM agent_plan_execution_items
                    """.trimIndent()
                )
                database.execSQL("DROP TABLE agent_plan_execution_items")
                database.execSQL(
                    "ALTER TABLE agent_plan_execution_items_new " +
                        "RENAME TO agent_plan_execution_items"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_agent_plan_execution_items_planId " +
                        "ON agent_plan_execution_items(planId)"
                )
                database.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_agent_plan_execution_items_fileUid " +
                        "ON agent_plan_execution_items(fileUid)"
                )
            }
        }
    }
}
