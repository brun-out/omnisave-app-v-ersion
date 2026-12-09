package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders ORDER BY createdAt ASC")
    fun observeAllFolders(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders ORDER BY createdAt ASC")
    suspend fun getAllFoldersOnce(): List<FolderEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertFolder(folder: FolderEntity): Long

    @Query("UPDATE folders SET name = :name, colorHex = :colorHex WHERE id = :folderId")
    suspend fun updateFolder(folderId: Long, name: String, colorHex: Long)

    @Query("DELETE FROM folders WHERE id = :folderId")
    suspend fun deleteFolderById(folderId: Long)
}

@Dao
interface ProjectMergeDao {
    @Query("SELECT * FROM project_merges ORDER BY createdAt DESC")
    fun observeAllMerges(): Flow<List<ProjectMergeEntity>>

    @Query("SELECT * FROM project_merges ORDER BY createdAt DESC")
    suspend fun getAllMergesOnce(): List<ProjectMergeEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertMerge(merge: ProjectMergeEntity): Long

    @Query("DELETE FROM project_merges WHERE id = :mergeId")
    suspend fun deleteMergeById(mergeId: Long)

    @Query("DELETE FROM project_merges WHERE folderAId = :folderId OR folderBId = :folderId")
    suspend fun deleteMergesForFolder(folderId: Long)
}

@Dao
interface ArchiveEntryDao {
    @Query("SELECT * FROM archive_entries ORDER BY isPinned DESC, boardOrder ASC, updatedAt DESC")
    fun observeAllEntries(): Flow<List<ArchiveEntryEntity>>

    @Query("SELECT * FROM archive_entries ORDER BY updatedAt DESC")
    suspend fun getAllEntriesOnce(): List<ArchiveEntryEntity>

    @Query("SELECT * FROM archive_entries WHERE id = :entryId")
    suspend fun getEntryById(entryId: Long): ArchiveEntryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: ArchiveEntryEntity): Long

    @Update
    suspend fun updateEntry(entry: ArchiveEntryEntity)

    @Query("UPDATE archive_entries SET folderId = NULL WHERE folderId = :folderId")
    suspend fun clearFolderFromEntries(folderId: Long)

    @Query("UPDATE archive_entries SET folderId = :toFolderId, updatedAt = :updatedAt WHERE folderId = :fromFolderId")
    suspend fun reassignFolderEntries(fromFolderId: Long, toFolderId: Long, updatedAt: Long)

    @Query("DELETE FROM archive_entries WHERE id = :entryId")
    suspend fun deleteEntryById(entryId: Long)

    @Query("DELETE FROM archive_entries WHERE isTrashed = 1")
    suspend fun emptyTrash()

    @Query(
        """
        UPDATE archive_entries
        SET monographId = NULL,
            monographUrl = NULL,
            monographPasswordHash = NULL,
            monographSelfDestructMode = NULL,
            monographExpiresAt = NULL,
            monographPublishedAt = NULL,
            updatedAt = :now
        WHERE monographExpiresAt IS NOT NULL AND monographExpiresAt <= :now
        """
    )
    suspend fun expireDueMonographs(now: Long): Int
}

@Dao
interface EntryRevisionDao {
    @Query("SELECT * FROM entry_revisions WHERE entryId = :entryId ORDER BY versionNumber DESC")
    fun observeRevisionsForEntry(entryId: Long): Flow<List<EntryRevisionEntity>>

    @Query("SELECT * FROM entry_revisions ORDER BY entryId ASC, versionNumber DESC")
    suspend fun getAllRevisionsOnce(): List<EntryRevisionEntity>

    @Query("SELECT COALESCE(MAX(versionNumber), 0) FROM entry_revisions WHERE entryId = :entryId")
    suspend fun getMaxVersionNumber(entryId: Long): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRevision(revision: EntryRevisionEntity): Long

    @Query("DELETE FROM entry_revisions WHERE entryId = :entryId")
    suspend fun deleteRevisionsForEntry(entryId: Long)
}
