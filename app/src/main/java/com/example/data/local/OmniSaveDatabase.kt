package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        FolderEntity::class,
        ProjectMergeEntity::class,
        ArchiveEntryEntity::class,
        EntryRevisionEntity::class
    ],
    version = 1,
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

        fun getInstance(context: Context): OmniSaveDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    OmniSaveDatabase::class.java,
                    "omnisave_vault.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
