package com.example.data.local.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        ConversationEntity::class,
        MessageEntity::class,
        CategoryEntity::class,
        CategoryRuleEntity::class,
        ExcludedSenderEntity::class,
        SenderNotificationEntity::class,
        BlockedSenderEntity::class,
        SyncMetadataEntity::class,
        AutoReplyLogEntity::class,
        ScheduledMessageEntity::class,
        AutoForwardRuleEntity::class
    ],
    version = 5,
    exportSchema = false
)
abstract class AmarizeDatabase : RoomDatabase() {
    abstract fun conversationDao(): ConversationDao
    abstract fun messageDao(): MessageDao
    abstract fun categoryDao(): CategoryDao
    abstract fun ruleDao(): RuleDao
    abstract fun senderNotificationDao(): SenderNotificationDao
    abstract fun blockedSenderDao(): BlockedSenderDao
    abstract fun syncMetadataDao(): SyncMetadataDao
    abstract fun autoReplyLogDao(): AutoReplyLogDao
    abstract fun scheduledMessageDao(): ScheduledMessageDao
    abstract fun autoForwardDao(): AutoForwardDao

    companion object {
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `scheduled_messages` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `conversationId` INTEGER NOT NULL,
                        `threadId` INTEGER,
                        `address` TEXT NOT NULL,
                        `displayName` TEXT NOT NULL,
                        `body` TEXT NOT NULL,
                        `attachmentUri` TEXT,
                        `subscriptionId` INTEGER NOT NULL,
                        `scheduledAtMillis` INTEGER NOT NULL,
                        `status` TEXT NOT NULL,
                        `errorMessage` TEXT,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_messages_conversationId` ON `scheduled_messages` (`conversationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_messages_status` ON `scheduled_messages` (`status`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_scheduled_messages_scheduledAtMillis` ON `scheduled_messages` (`scheduledAtMillis`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `auto_forward_rules` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `sourceConversationId` INTEGER NOT NULL,
                        `sourceAddress` TEXT NOT NULL,
                        `sourceNormalizedAddress` TEXT NOT NULL,
                        `sourceDisplayName` TEXT NOT NULL,
                        `targetAddress` TEXT NOT NULL,
                        `targetNormalizedAddress` TEXT NOT NULL,
                        `targetDisplayName` TEXT NOT NULL,
                        `startAtMillis` INTEGER NOT NULL,
                        `endAtMillis` INTEGER NOT NULL,
                        `maxMessagesLimit` INTEGER NOT NULL,
                        `forwardedCount` INTEGER NOT NULL,
                        `isActive` INTEGER NOT NULL,
                        `stoppedAtMillis` INTEGER,
                        `stopReason` TEXT,
                        `createdAtMillis` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_forward_rules_sourceConversationId` ON `auto_forward_rules` (`sourceConversationId`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_forward_rules_sourceNormalizedAddress` ON `auto_forward_rules` (`sourceNormalizedAddress`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_auto_forward_rules_isActive` ON `auto_forward_rules` (`isActive`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `draftText` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `draftUpdatedAtMillis` INTEGER")
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `sortDateMillis` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("UPDATE `conversations` SET `sortDateMillis` = MAX(`lastMessageDate`, COALESCE(`draftUpdatedAtMillis`, 0))")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_isPinned_sortDateMillis` ON `conversations` (`isPinned`, `sortDateMillis`)")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `conversations` ADD COLUMN `trashedAtMillis` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_conversations_isTrashed` ON `conversations` (`isTrashed`)")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `isTrashed` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `messages` ADD COLUMN `trashedAtMillis` INTEGER")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_messages_isTrashed` ON `messages` (`isTrashed`)")
            }
        }

        @Volatile
        private var INSTANCE: AmarizeDatabase? = null

        fun getInstance(context: Context): AmarizeDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AmarizeDatabase::class.java,
                    "amarize_messages.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                INSTANCE?.let { seedDefaultCategories(it) }
                            }
                        }
                    })
                    .build()
                INSTANCE = instance
                instance
            }
        }

        suspend fun seedDefaultCategories(database: AmarizeDatabase) {
            // No pre-created categories on fresh install; users create categories as desired.
            val syncDao = database.syncMetadataDao()
            if (syncDao.getMetadata() == null) {
                syncDao.upsert(SyncMetadataEntity())
            }
        }
    }
}
