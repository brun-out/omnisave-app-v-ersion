package com.example.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val colorHex: Long = 0xFFE07A5F,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "project_merges",
    indices = [Index(value = ["folderAId", "folderBId"], unique = true)]
)
data class ProjectMergeEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val folderAId: Long,
    val folderBId: Long,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "archive_entries")
data class ArchiveEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: String,
    val title: String,
    val content: String = "",
    val url: String? = null,
    val ogTitle: String? = null,
    val ogDescription: String? = null,
    val ogImageUrl: String? = null,
    val ogFaviconUrl: String? = null,
    val localFilePath: String? = null,
    val originalFileName: String? = null,
    val mimeType: String? = null,
    val folderId: Long? = null,
    val tagsCsv: String = "",
    val ocrExtractedText: String = "",
    val ocrStatus: String = "IDLE",
    val isPinned: Boolean = true,
    val isStarred: Boolean = false,
    val noteColorIndex: Int = 0,
    val boardOrder: Int = 0,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val tiltDegrees: Float = 0f,
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val reminderAt: Long? = null,
    val isArchived: Boolean = false,
    val isTrashed: Boolean = false,
    val trashedAt: Long? = null,
    val isLocked: Boolean = false,
    val monographId: String? = null,
    val monographUrl: String? = null,
    val monographPasswordHash: String? = null,
    val monographSelfDestructMode: String? = null,
    val monographExpiresAt: Long? = null,
    val monographPublishedAt: Long? = null
)

@Entity(
    tableName = "entry_revisions",
    indices = [Index(value = ["entryId"])]
)
data class EntryRevisionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val entryId: Long,
    val versionNumber: Int,
    val title: String,
    val content: String,
    val tagsCsv: String,
    val summary: String,
    val createdAt: Long = System.currentTimeMillis()
)
