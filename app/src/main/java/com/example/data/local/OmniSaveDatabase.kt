package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        FolderEntity::class,
        ProjectMergeEntity::class,
        ArchiveEntryEntity::class,
        EntryRevisionEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class OmniSaveDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun projectMergeDao(): ProjectMergeDao
    abstract fun archiveEntryDao(): ArchiveEntryDao
    abstract fun entryRevisionDao(): EntryRevisionDao

    companion object {
        @Volatile
        private var INSTANCE: OmniSaveDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN reminderAt INTEGER")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN isArchived INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN isTrashed INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN trashedAt INTEGER")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN isLocked INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographId TEXT")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographUrl TEXT")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographPasswordHash TEXT")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographSelfDestructMode TEXT")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographExpiresAt INTEGER")
                db.execSQL("ALTER TABLE archive_entries ADD COLUMN monographPublishedAt INTEGER")
            }
        }

        fun getInstance(context: Context): OmniSaveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OmniSaveDatabase::class.java,
                    "omnisave_vault.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
