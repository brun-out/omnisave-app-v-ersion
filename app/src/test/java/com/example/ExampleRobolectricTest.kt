package com.example

import android.content.Context
import android.net.Uri
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.OmniSaveRepository
import com.example.data.local.ArchiveEntryEntity
import com.example.data.local.EntryRevisionEntity
import com.example.data.local.FolderEntity
import com.example.data.local.OmniSaveDatabase
import com.example.data.model.AccentPalette
import com.example.data.model.AppLockAuthType
import com.example.data.model.BoardThemeMode
import com.example.data.model.EntryType
import com.example.data.model.MonographSelfDestructMode
import com.example.data.preferences.WorkspacePreferencesStore
import com.example.service.DocumentFormatEngine
import com.example.service.FileVaultManager
import com.example.service.LocalVaultCrypto
import com.example.service.MonographCryptoHelper
import com.example.service.NoteImportManager
import com.example.service.OcrTaggingEngine
import com.example.service.OgMetadataFetcher
import com.example.service.SecurityLockHelper
import com.example.service.SmartLinkLauncher
import com.example.service.ZipBackupExporter
import com.example.ui.components.MarkdownBlock
import com.example.ui.components.MarkdownDocumentParser
import com.example.ui.components.MarkdownTableAlign
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ExampleRobolectricTest {

    private lateinit var context: Context
    private lateinit var db: OmniSaveDatabase
    private lateinit var vaultManager: FileVaultManager
    private lateinit var importer: NoteImportManager
    private lateinit var ocrEngine: OcrTaggingEngine

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, OmniSaveDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        vaultManager = FileVaultManager(context)
        importer = NoteImportManager(context, vaultManager)
        ocrEngine = OcrTaggingEngine(context, vaultManager)
    }

    @After
    fun teardown() {
        db.close()
    }

    @Test
    fun appNameMatchesOmniSave() {
        val appName = context.getString(R.string.app_name)
        assertEquals("OmniSave", appName)
    }

    @Test
    fun securityLockHelper_hashesAndVerifiesSaltedSecrets() {
        val saltA = SecurityLockHelper.generateSaltBase64()
        val saltB = SecurityLockHelper.generateSaltBase64()
        assertNotEquals(saltA, saltB)

        val hashA = SecurityLockHelper.hashSecret("8429", saltA)
        assertTrue(SecurityLockHelper.verifySecret("8429", saltA, hashA))
        assertFalse(SecurityLockHelper.verifySecret("0000", saltA, hashA))

        val combined = SecurityLockHelper.createCombinedPasswordHash("monograph-secret")
        assertTrue(SecurityLockHelper.verifyCombinedPasswordHash("monograph-secret", combined))
        assertFalse(SecurityLockHelper.verifyCombinedPasswordHash("wrong", combined))
    }

    @Test
    fun noteImportManager_parsesMarkdownFrontmatterPlainTextAndJsonManifest() {
        val md = """
            ---
            title: Architecture Blueprint
            folder: Engineering
            tags: [architecture, kotlin, compose]
            created: 2025-02-01T10:00:00Z
            pinned: true
            starred: true
            ---
            # Architecture Blueprint

            Core modules and #offline sync plan.
        """.trimIndent()

        val parsedMd = importer.parseMarkdown(md, "blueprint.md", null)
        assertEquals("Architecture Blueprint", parsedMd.title)
        assertEquals("Engineering", parsedMd.folderName)
        assertTrue(parsedMd.tags.containsAll(listOf("architecture", "kotlin", "compose", "offline")))
        assertTrue(parsedMd.isPinned)
        assertTrue(parsedMd.isStarred)
        assertTrue(parsedMd.createdAt > 0L)

        val parsedTxt = importer.parsePlainText(
            "Sprint Kickoff Notes\nReview backlog #planning #q2",
            "kickoff.txt",
            "Work"
        )
        assertEquals("Sprint Kickoff Notes", parsedTxt.title)
        assertEquals("Work", parsedTxt.folderName)
        assertTrue(parsedTxt.tags.containsAll(listOf("planning", "q2")))

        val jsonManifest = """
            {
              "folders": [{"id": 7, "name": "Research", "colorHex": 4282237676}],
              "entries": [
                {
                  "id": 99,
                  "type": "PROMPT",
                  "title": "Code Reviewer",
                  "content": "Inspect diff carefully",
                  "folderId": 7,
                  "tags": ["ai", "review"],
                  "createdAt": 1700000000000,
                  "isStarred": true
                }
              ]
            }
        """.trimIndent()
        val parsedJson = importer.parseJsonContent(jsonManifest, "export.json")
        assertEquals(1, parsedJson.folders.size)
        assertEquals(1, parsedJson.notes.size)
        assertEquals("Research", parsedJson.notes.first().folderName)
        assertEquals("Code Reviewer", parsedJson.notes.first().title)
        assertEquals(1700000000000L, parsedJson.notes.first().createdAt)
    }

    @Test
    fun roomDao_supportsFoldersRenameTrashAndMonographFields() = runTest {
        val folderId = db.folderDao().insertFolder(FolderEntity(name = "Projects", colorHex = 0xFFFF0000))
        db.folderDao().updateFolder(folderId, "Active Projects", 0xFF3DC2EC)
        val folders = db.folderDao().getAllFoldersOnce()
        assertEquals("Active Projects", folders.first().name)

        val entryId = db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(
                type = "NOTE",
                title = "Secret Spec",
                content = "Private details",
                folderId = folderId,
                reminderAt = 1800000000000L,
                isLocked = true,
                monographUrl = "https://omnisave.app/monograph/abc123",
                isTrashed = true
            )
        )
        val loaded = db.archiveEntryDao().getEntryById(entryId)
        assertNotNull(loaded)
        assertTrue(loaded!!.isLocked)
        assertTrue(loaded.isTrashed)
        assertEquals("https://omnisave.app/monograph/abc123", loaded.monographUrl)

        db.archiveEntryDao().emptyTrash()
        assertEquals(0, db.archiveEntryDao().getAllEntriesOnce().size)
    }

    @Test
    fun folderMerge_multipleFoldersConsolidateIntoTargetAndCleanUpSources() = runTest {
        val f1 = db.folderDao().insertFolder(FolderEntity(name = "Drafts", colorHex = 0xFFFF0000))
        val f2 = db.folderDao().insertFolder(FolderEntity(name = "Scratch", colorHex = 0xFF3DC2EC))
        val targetId = db.folderDao().insertFolder(FolderEntity(name = "ArchiveSpec", colorHex = 0xFF7900FF))

        db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(type = "NOTE", title = "Note 1", content = "Alpha", folderId = f1)
        )
        db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(type = "NOTE", title = "Note 2", content = "Beta", folderId = f2)
        )
        db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(type = "NOTE", title = "Note 3", content = "Gamma", folderId = targetId)
        )

        val now = System.currentTimeMillis()
        listOf(f1, f2).forEach { srcId ->
            db.archiveEntryDao().reassignFolderEntries(fromFolderId = srcId, toFolderId = targetId, updatedAt = now)
            db.projectMergeDao().deleteMergesForFolder(srcId)
            db.folderDao().deleteFolderById(srcId)
        }

        val remainingFolders = db.folderDao().getAllFoldersOnce()
        assertEquals(1, remainingFolders.size)
        assertEquals(targetId, remainingFolders.first().id)

        val entries = db.archiveEntryDao().getAllEntriesOnce()
        assertEquals(3, entries.size)
        assertTrue(entries.all { it.folderId == targetId })
    }

    @Test
    fun noteImportManager_ignoresJsonNulls_parsesUtcIso_andPreservesTrashAndLockFlags() {
        val backupJson = """
            {
              "folders": [{"id": 3, "name": "Ops"}],
              "entries": [
                {
                  "id": 42,
                  "type": "NOTE",
                  "title": "Archived Audit",
                  "content": "Sanitized body",
                  "url": null,
                  "folderName": null,
                  "tags": ["audit"],
                  "createdAt": "2025-02-01T10:00:00Z",
                  "isTrashed": true,
                  "isLocked": true
                }
              ]
            }
        """.trimIndent()

        val parsed = importer.parseJsonContent(backupJson, "backup.json")
        assertEquals(1, parsed.notes.size)
        val record = parsed.notes.first()
        assertEquals("Archived Audit", record.title)
        assertEquals(null, record.url)
        assertEquals(null, record.folderName)
        assertTrue(record.isTrashed)
        assertTrue(record.isLocked)
        assertEquals(1738404000000L, record.createdAt)
    }

    @Test
    fun monographExpiration_unpublishesOnlyExpiredEntries() = runTest {
        val now = 1_800_000_000_000L
        val expiredId = db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(
                type = "NOTE",
                title = "Expired Note",
                monographId = "exp1",
                monographUrl = "https://omnisave.app/monograph/exp1",
                monographSelfDestructMode = "ONE_HOUR",
                monographExpiresAt = now - 60_000L,
                monographPublishedAt = now - 3_660_000L
            )
        )
        val activeId = db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(
                type = "NOTE",
                title = "Active Note",
                monographId = "act1",
                monographUrl = "https://omnisave.app/monograph/act1",
                monographSelfDestructMode = "ONE_HOUR",
                monographExpiresAt = now + 3_600_000L,
                monographPublishedAt = now
            )
        )

        val clearedCount = db.archiveEntryDao().expireDueMonographs(now)
        assertEquals(1, clearedCount)

        val expiredEntry = db.archiveEntryDao().getEntryById(expiredId)!!
        val activeEntry = db.archiveEntryDao().getEntryById(activeId)!!
        assertEquals(null, expiredEntry.monographUrl)
        assertEquals(null, expiredEntry.monographExpiresAt)
        assertEquals("https://omnisave.app/monograph/act1", activeEntry.monographUrl)
    }

    @Test
    fun markdownDocumentParser_parsesTablesAlignmentsEscapedPipesAndTemplates() {
        val md = """
            # Release Matrix

            | Module | Owner | Status | Notes |
            | :--- | :---: | ---: | --- |
            | Auth | Alice | 100% | Escape \| pipe |
            | Tables | Bob | 95% | Styled |
        """.trimIndent()

        val blocks = MarkdownDocumentParser.parse(md)
        assertTrue(blocks.first() is MarkdownBlock.Heading)
        val table = blocks.filterIsInstance<MarkdownBlock.Table>().firstOrNull()
        assertNotNull(table)
        assertEquals(listOf("Module", "Owner", "Status", "Notes"), table!!.headers)
        assertEquals(
            listOf(
                MarkdownTableAlign.LEFT,
                MarkdownTableAlign.CENTER,
                MarkdownTableAlign.RIGHT,
                MarkdownTableAlign.LEFT
            ),
            table.alignments
        )
        assertEquals(2, table.rows.size)
        assertEquals("Escape | pipe", table.rows[0][3])

        val template = MarkdownDocumentParser.buildTableTemplate(listOf("Task", "Owner"), rowCount = 2)
        val parsedTemplate = MarkdownDocumentParser.parse(template).filterIsInstance<MarkdownBlock.Table>().first()
        assertEquals(listOf("Task", "Owner"), parsedTemplate.headers)
        assertEquals(2, parsedTemplate.rows.size)
    }

    @Test
    fun documentFormatEngine_docxRoundTripPreservesMarkdownTablesAndBengaliUtf8() {
        val bengaliTitle = "বাংলা পরিকল্পনা ২০২৬"
        val body = """
            দৈনন্দিন কাজের তালিকা এবং খরচ হিসাব।

            | বিষয় | অবস্থা | বাজেট |
            | --- | --- | --- |
            | ডিজাইন | সম্পন্ন | ৳৫০০০ |
            | কোডিং | চলমান | ৳১০০০০ |
        """.trimIndent()

        val docxBytes = DocumentFormatEngine.buildDocxBytes(
            title = bengaliTitle,
            body = body,
            url = "https://en.wikipedia.org/wiki/Bengali_alphabet",
            tags = listOf("বাংলা", "পরিকল্পনা")
        )
        assertTrue(docxBytes.size > 100)

        val extracted = DocumentFormatEngine.extractTextFromDocxBytes(docxBytes)
        assertTrue(extracted.contains(bengaliTitle))
        assertTrue(extracted.contains("দৈনন্দিন কাজের তালিকা"))
        assertTrue(extracted.contains("| বিষয় | অবস্থা | বাজেট |"))
        assertTrue(extracted.contains("| ডিজাইন | সম্পন্ন | ৳৫০০০ |"))
    }

    @Test
    fun manualTaggingAndUnfiledCreation_neverAutoTagOrAutoCategorize() = runTest {
        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.createFolder("YouTube Videos", 0xFFFF0000)
        repository.createFolder("Kotlin Development", 0xFF3DC2EC)

        val unfiledId = repository.createEntry(
            type = EntryType.LINK,
            title = "Compose YouTube tutorial with Kotlin code",
            content = "Watch youtube.com/watch?v=dQw4w9WgXcQ for Android Compose notes",
            rawUrl = "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            importedUri = null,
            manualFolderId = null,
            manualTags = listOf("custom-tag"),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 0
        )

        val rawCreated = db.archiveEntryDao().getEntryById(unfiledId)!!
        assertEquals(null, rawCreated.folderId)
        assertTrue(LocalVaultCrypto.isEncryptedString(rawCreated.tagsCsv))
        val decryptedCreated = repository.entriesFlow.first().first { it.id == unfiledId }
        assertEquals("custom-tag", decryptedCreated.tagsCsv)

        val noTagsId = repository.createEntry(
            type = EntryType.AI_CHAT,
            title = "Gemini prompt session",
            content = "LLM chat about budget invoice",
            rawUrl = null,
            importedUri = null,
            manualFolderId = null,
            manualTags = emptyList(),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 1
        )
        val blankTagsEntry = db.archiveEntryDao().getEntryById(noTagsId)!!
        assertEquals(null, blankTagsEntry.folderId)
        assertEquals("", blankTagsEntry.tagsCsv)

        val parsedBn = importer.parsePlainText(
            rawText = "নতুন নোট\nআজকের #বাংলা #পরিকল্পনা তৈরি করলাম",
            fileName = "নোট.txt",
            folderHint = "ব্যক্তিগত"
        )
        assertEquals("নতুন নোট", parsedBn.title)
        assertTrue(parsedBn.tags.containsAll(listOf("বাংলা", "পরিকল্পনা")))
    }

    @Test
    fun smartLinkLauncher_resolvesNativePackagesAndDeepLinksForSupportedPlatforms() {
        val ytUrl = SmartLinkLauncher.normalizeUrl("youtube.com/watch?v=dQw4w9WgXcQ")
        assertEquals("https://youtube.com/watch?v=dQw4w9WgXcQ", ytUrl)
        assertEquals(listOf("com.google.android.youtube"), SmartLinkLauncher.resolveTargetPackages(ytUrl))
        assertEquals(Uri.parse("vnd.youtube:dQw4w9WgXcQ"), SmartLinkLauncher.resolveDeepLinkUri(ytUrl))

        val pinUrl = "https://www.pinterest.com/pin/123456789/"
        assertEquals(listOf("com.pinterest"), SmartLinkLauncher.resolveTargetPackages(pinUrl))
        assertEquals(Uri.parse("pinterest://pin/123456789"), SmartLinkLauncher.resolveDeepLinkUri(pinUrl))

        val fbUrl = "https://www.facebook.com/AndroidDevelopers"
        assertEquals(
            listOf("com.facebook.katana", "com.facebook.lite"),
            SmartLinkLauncher.resolveTargetPackages(fbUrl)
        )
        assertTrue(SmartLinkLauncher.resolveDeepLinkUri(fbUrl).toString().startsWith("fb://"))

        val wikiUrl = "https://en.wikipedia.org/wiki/Floppy_disk"
        assertEquals(listOf("org.wikipedia"), SmartLinkLauncher.resolveTargetPackages(wikiUrl))
        assertEquals(
            Uri.parse("wikipedia://en.wikipedia.org/wiki/Floppy_disk"),
            SmartLinkLauncher.resolveDeepLinkUri(wikiUrl)
        )
    }

    @Test
    fun securityLockHelper_validatesNumericPinLengthsAndComputesCooldown() {
        assertTrue(SecurityLockHelper.isValidNumericPin("0429", 4))
        assertTrue(SecurityLockHelper.isValidNumericPin("042918", 6))
        assertFalse(SecurityLockHelper.isValidNumericPin("0429", 6))
        assertFalse(SecurityLockHelper.isValidNumericPin("04291", 4))
        assertFalse(SecurityLockHelper.isValidNumericPin("12a4", 4))
        assertFalse(SecurityLockHelper.isValidNumericPin("1234", 5))

        assertEquals(0L, SecurityLockHelper.computeCooldownDurationMs(1))
        assertEquals(0L, SecurityLockHelper.computeCooldownDurationMs(4))
        assertEquals(30_000L, SecurityLockHelper.computeCooldownDurationMs(5))
        assertEquals(60_000L, SecurityLockHelper.computeCooldownDurationMs(6))
        assertEquals(120_000L, SecurityLockHelper.computeCooldownDurationMs(7))

        assertEquals(0, SecurityLockHelper.remainingCooldownSeconds(1_000L, nowMs = 1_000L))
        assertEquals(1, SecurityLockHelper.remainingCooldownSeconds(1_200L, nowMs = 1_000L))
        assertEquals(30, SecurityLockHelper.remainingCooldownSeconds(31_000L, nowMs = 1_000L))
    }

    @Test
    fun omniSaveRepository_persists6DigitPinPrivacySettingsAndEnforcesCooldown() = runTest {
        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.clearAppLock()
        repository.setAppLockSecret(
            secret = "246810",
            pinLength = 6,
            lockOnLaunch = true,
            immediateLock = true
        )
        repository.setAppLockScreenCaptureBlocked(true)
        repository.setAppLockCooldownEnabled(true)

        val configuredPrefs = repository.preferencesFlow.first()
        assertTrue(configuredPrefs.appLockEnabled)
        assertEquals(6, configuredPrefs.appLockPinLength)
        assertTrue(configuredPrefs.appLockImmediate)
        assertTrue(configuredPrefs.appLockScreenCaptureBlocked)
        assertTrue(configuredPrefs.appLockCooldownEnabled)

        val baseTime = 1_900_000_000_000L
        repeat(4) { attemptIndex ->
            val outcome = repository.verifyAppLockWithCooldown("000000", nowMs = baseTime + attemptIndex * 1_000L)
            assertFalse(outcome.success)
            assertEquals(0, outcome.lockoutSeconds)
            assertEquals(5 - (attemptIndex + 1), outcome.remainingBeforeCooldown)
        }

        // 5th failed attempt triggers 30-second cooldown
        val fifthFail = repository.verifyAppLockWithCooldown("000000", nowMs = baseTime + 4_000L)
        assertFalse(fifthFail.success)
        assertEquals(5, fifthFail.failedAttempts)
        assertEquals(30, fifthFail.lockoutSeconds)
        assertEquals(0, fifthFail.remainingBeforeCooldown)

        // Even the right PIN is blocked while cooldown is active
        val blockedDuringCooldown = repository.verifyAppLockWithCooldown("246810", nowMs = baseTime + 10_000L)
        assertFalse(blockedDuringCooldown.success)
        assertTrue(blockedDuringCooldown.lockoutSeconds >= 24)

        // After cooldown elapses, correct PIN succeeds and resets failure counters
        val unlockedAfterCooldown = repository.verifyAppLockWithCooldown("246810", nowMs = baseTime + 35_000L)
        assertTrue(unlockedAfterCooldown.success)

        val resetPrefs = repository.preferencesFlow.first()
        assertEquals(0, resetPrefs.failedPinAttempts)
        assertEquals(0L, resetPrefs.appLockoutUntilMs)

        repository.clearAppLock()
    }

    @Test
    fun securityLockHelper_andRepository_supportCustomPasswordAppLock() = runTest {
        assertTrue(SecurityLockHelper.isValidCustomPassword("Omni#2026"))
        assertTrue(SecurityLockHelper.isValidCredential("Omni#2026", AppLockAuthType.PASSWORD))
        assertFalse(SecurityLockHelper.isValidCustomPassword("abc"))
        assertFalse(SecurityLockHelper.isValidCustomPassword("    "))

        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.clearAppLock()
        repository.setAppLockSecret(
            secret = "OmniVault!99",
            authType = AppLockAuthType.PASSWORD,
            lockOnLaunch = true,
            immediateLock = true
        )

        val prefs = repository.preferencesFlow.first()
        assertTrue(prefs.appLockEnabled)
        assertEquals(AppLockAuthType.PASSWORD, prefs.appLockAuthType)

        assertFalse(repository.verifyAppLockWithCooldown("wrong-pass", nowMs = 1_900_000_000_000L).success)
        assertTrue(repository.verifyAppLockWithCooldown("OmniVault!99", nowMs = 1_900_000_001_000L).success)

        repository.clearAppLock()
    }

    @Test
    fun haloBlueTheme_andManualCustomTagPersistence_workCleanly() = runTest {
        assertEquals("Halo Blue", AccentPalette.HALO_BLUE.label)
        assertEquals(0xFF1D74FF, AccentPalette.HALO_BLUE.primaryHex)
        assertTrue(
            AccentPalette.entries.containsAll(
                listOf(
                    AccentPalette.PURE_RED,
                    AccentPalette.HALO_BLUE,
                    AccentPalette.BRIGHT_SKY_BLUE,
                    AccentPalette.ELECTRIC_VIOLET,
                    AccentPalette.CORAL_ORANGE
                )
            )
        )

        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.setAccentPalette(AccentPalette.HALO_BLUE)
        val addedEn = repository.addCustomTag("#HaloDesign")
        val addedBn = repository.addCustomTag("  বাংলাট্যাগ ")
        val dupIgnored = repository.addCustomTag("halodesign")
        val blankRejected = repository.addCustomTag(" # , ")

        assertEquals("HaloDesign", addedEn)
        assertEquals("বাংলাট্যাগ", addedBn)
        assertEquals("halodesign", dupIgnored)
        assertEquals(null, blankRejected)

        val prefs = repository.preferencesFlow.first()
        assertEquals(AccentPalette.HALO_BLUE, prefs.accentPalette)
        assertTrue(prefs.customTags.contains("HaloDesign"))
        assertTrue(prefs.customTags.contains("বাংলাট্যাগ"))
        assertEquals(1, prefs.customTags.count { it.equals("halodesign", ignoreCase = true) })
    }

    @Test
    fun monographCryptoHelper_encryptsAndDecryptsUtf8PayloadsAcrossRoundTrip() {
        val rawContent = "# Confidential Brief\n\nLaunch key & বাংলা নোট ✓"
        val tags = listOf("architecture", "বাংলা")
        val encrypted = MonographCryptoHelper.encrypt(
            password = "CorrectHorseBattery!9",
            content = rawContent,
            tags = tags,
            externalUrl = "https://example.com/spec"
        )

        assertTrue(encrypted.ciphertextBase64.isNotBlank())
        assertTrue(encrypted.saltBase64.isNotBlank())
        assertTrue(encrypted.ivBase64.isNotBlank())

        val decrypted = MonographCryptoHelper.decrypt(
            password = "CorrectHorseBattery!9",
            ciphertextBase64 = encrypted.ciphertextBase64,
            saltBase64 = encrypted.saltBase64,
            ivBase64 = encrypted.ivBase64
        )
        assertEquals(rawContent, decrypted.content)
        assertEquals(tags, decrypted.tags)
        assertEquals("https://example.com/spec", decrypted.externalUrl)

        val wrongResult = runCatching {
            MonographCryptoHelper.decrypt(
                password = "WrongPassword",
                ciphertextBase64 = encrypted.ciphertextBase64,
                saltBase64 = encrypted.saltBase64,
                ivBase64 = encrypted.ivBase64
            )
        }
        assertTrue(wrongResult.isFailure)
    }

    @Test
    fun monographPublishAndUnpublish_usesFirebaseHostingDomain() = runTest {
        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer,
            cloudMonographRepository = null
        )

        val entryId = repository.createEntry(
            type = EntryType.MARKDOWN,
            title = "Public Spec",
            content = "# Public Spec\n\nLive content.",
            rawUrl = null,
            importedUri = null,
            manualFolderId = null,
            manualTags = listOf("spec"),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 0
        )

        val publishResult = repository.publishMonograph(
            entryId = entryId,
            passwordProtectionEnabled = true,
            rawPassword = "monograph-pass",
            selfDestructMode = MonographSelfDestructMode.TWENTY_FOUR_HOURS
        )
        assertTrue(publishResult.isSuccess)
        val publishedUrl = publishResult.getOrThrow()
        assertTrue(publishedUrl.startsWith("https://gen-lang-client-0760665460.web.app/monograph/"))

        val stored = db.archiveEntryDao().getEntryById(entryId)!!
        assertEquals(publishedUrl, stored.monographUrl)
        assertNotNull(stored.monographId)
        assertNotNull(stored.monographPasswordHash)
        assertEquals(MonographSelfDestructMode.TWENTY_FOUR_HOURS.name, stored.monographSelfDestructMode)
        assertNotNull(stored.monographExpiresAt)

        val unpublishResult = repository.unpublishMonograph(entryId)
        assertTrue(unpublishResult.isSuccess)
        val unpublished = db.archiveEntryDao().getEntryById(entryId)!!
        assertEquals(null, unpublished.monographUrl)
        assertEquals(null, unpublished.monographId)
        assertEquals(null, unpublished.monographPasswordHash)
    }

    @Test
    fun manualTagDeletion_removesFromWorkspaceAndEntries() = runTest {
        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.addCustomTag("TargetTag")
        repository.addCustomTag("KeepTag")

        val noteA = repository.createEntry(
            type = EntryType.NOTE,
            title = "Note A",
            content = "Body A",
            rawUrl = null,
            importedUri = null,
            manualFolderId = null,
            manualTags = listOf("TargetTag", "KeepTag"),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 0
        )
        val noteB = repository.createEntry(
            type = EntryType.NOTE,
            title = "Note B",
            content = "Body B",
            rawUrl = null,
            importedUri = null,
            manualFolderId = null,
            manualTags = listOf("KeepTag"),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 1
        )

        repository.deleteTagFromWorkspace("targettag")

        val prefs = repository.preferencesFlow.first()
        assertFalse(prefs.customTags.any { it.equals("TargetTag", ignoreCase = true) })
        assertTrue(prefs.customTags.contains("KeepTag"))

        val decryptedEntries = repository.entriesFlow.first()
        val updatedA = decryptedEntries.first { it.id == noteA }
        val updatedB = decryptedEntries.first { it.id == noteB }
        assertEquals("KeepTag", updatedA.tagsCsv)
        assertEquals("KeepTag", updatedB.tagsCsv)
    }

    @Test
    fun localVaultCrypto_encryptsAndDecryptsStringsAndVaultFiles() = runTest {
        val sampleText = "OmniSave private vault payload • বাংলা নোট ২০২৬"
        val ciphertext = LocalVaultCrypto.encryptString(context, sampleText)
        assertTrue(LocalVaultCrypto.isEncryptedString(ciphertext))
        assertNotEquals(sampleText, ciphertext)
        assertEquals(sampleText, LocalVaultCrypto.decryptString(context, ciphertext))
        assertEquals("Legacy unencrypted note", LocalVaultCrypto.decryptString(context, "Legacy unencrypted note"))

        val rawBytes = "Secret attachment binary content".toByteArray(Charsets.UTF_8)
        val writtenFile = vaultManager.writeEncryptedAttachment(rawBytes, "secret_note.txt", "unit_test_vault")
        assertNotNull(writtenFile)
        val diskBytes = writtenFile!!.readBytes()
        assertTrue(LocalVaultCrypto.isEncryptedFileBytes(diskBytes))
        assertFalse(diskBytes.contentEquals(rawBytes))

        val decryptedBytes = vaultManager.readBytes(writtenFile.absolutePath)
        assertNotNull(decryptedBytes)
        assertArrayEquals(rawBytes, decryptedBytes)
        assertEquals("Secret attachment binary content", vaultManager.readUtf8Text(writtenFile.absolutePath))
        vaultManager.deleteLocalFile(writtenFile.absolutePath)
    }

    @Test
    fun omniSaveRepository_encryptsAtRestAndMigratesLegacyPlaintext() = runTest {
        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        val createdId = repository.createEntry(
            type = EntryType.NOTE,
            title = "Encrypted At Rest",
            content = "Top secret journal paragraph.",
            rawUrl = "https://omnisave.example/private",
            importedUri = null,
            manualFolderId = null,
            manualTags = listOf("vault"),
            pinToBoard = true,
            starItem = false,
            noteColorIndex = 0
        )

        val rawStored = db.archiveEntryDao().getEntryById(createdId)!!
        assertTrue(LocalVaultCrypto.isEncryptedString(rawStored.title))
        assertTrue(LocalVaultCrypto.isEncryptedString(rawStored.content))
        assertTrue(LocalVaultCrypto.isEncryptedString(rawStored.url))
        assertTrue(LocalVaultCrypto.isEncryptedString(rawStored.tagsCsv))

        val legacyId = db.archiveEntryDao().insertEntry(
            ArchiveEntryEntity(
                type = "NOTE",
                title = "Legacy Plaintext Title",
                content = "Legacy plaintext body",
                tagsCsv = "legacy",
                ocrExtractedText = "OCR raw text"
            )
        )
        db.entryRevisionDao().insertRevision(
            EntryRevisionEntity(
                entryId = legacyId,
                versionNumber = 1,
                title = "Legacy Plaintext Title",
                content = "Legacy plaintext body",
                tagsCsv = "legacy",
                summary = "Initial capture"
            )
        )

        val migratedCount = repository.migratePlaintextDataToEncrypted()
        assertTrue(migratedCount >= 2)

        val migratedRaw = db.archiveEntryDao().getEntryById(legacyId)!!
        assertTrue(LocalVaultCrypto.isEncryptedString(migratedRaw.title))
        assertTrue(LocalVaultCrypto.isEncryptedString(migratedRaw.content))
        assertTrue(LocalVaultCrypto.isEncryptedString(migratedRaw.tagsCsv))
        assertTrue(LocalVaultCrypto.isEncryptedString(migratedRaw.ocrExtractedText))

        val decryptedLegacy = repository.entriesFlow.first().first { it.id == legacyId }
        assertEquals("Legacy Plaintext Title", decryptedLegacy.title)
        assertEquals("Legacy plaintext body", decryptedLegacy.content)
        assertEquals("legacy", decryptedLegacy.tagsCsv)
    }

    @Test
    fun themeAndAccentPalettes_preserveExistingAndPersistNewMinimalistThemes() = runTest {
        assertTrue(
            BoardThemeMode.entries.containsAll(
                listOf(
                    BoardThemeMode.DAYLIGHT_CORK,
                    BoardThemeMode.HIGH_CONTRAST_DARK,
                    BoardThemeMode.TRANSPARENT,
                    BoardThemeMode.CUSTOM_WALLPAPER,
                    BoardThemeMode.WARM_CREAM,
                    BoardThemeMode.MATTE_DARK,
                    BoardThemeMode.OLED_MIX
                )
            )
        )
        assertTrue(
            AccentPalette.entries.containsAll(
                listOf(
                    AccentPalette.PURE_RED,
                    AccentPalette.BRIGHT_SKY_BLUE,
                    AccentPalette.ELECTRIC_VIOLET,
                    AccentPalette.CORAL_ORANGE,
                    AccentPalette.HALO_BLUE,
                    AccentPalette.WARM_ESPRESSO,
                    AccentPalette.TERRACOTTA_SAND,
                    AccentPalette.SAGE_OLIVE
                )
            )
        )

        val prefsStore = WorkspacePreferencesStore(context)
        val repository = OmniSaveRepository(
            database = db,
            prefsStore = prefsStore,
            fileVaultManager = vaultManager,
            ogFetcher = OgMetadataFetcher(),
            ocrEngine = ocrEngine,
            zipExporter = ZipBackupExporter(context),
            noteImporter = importer
        )

        repository.setThemeMode(BoardThemeMode.WARM_CREAM)
        repository.setAccentPalette(AccentPalette.WARM_ESPRESSO)
        var prefs = repository.preferencesFlow.first()
        assertEquals(BoardThemeMode.WARM_CREAM, prefs.themeMode)
        assertFalse(prefs.isDarkMode)
        assertEquals(AccentPalette.WARM_ESPRESSO, prefs.accentPalette)

        repository.setThemeMode(BoardThemeMode.MATTE_DARK)
        repository.setAccentPalette(AccentPalette.TERRACOTTA_SAND)
        prefs = repository.preferencesFlow.first()
        assertEquals(BoardThemeMode.MATTE_DARK, prefs.themeMode)
        assertTrue(prefs.isDarkMode)
        assertEquals(AccentPalette.TERRACOTTA_SAND, prefs.accentPalette)

        repository.setThemeMode(BoardThemeMode.OLED_MIX)
        repository.setAccentPalette(AccentPalette.SAGE_OLIVE)
        prefs = repository.preferencesFlow.first()
        assertEquals(BoardThemeMode.OLED_MIX, prefs.themeMode)
        assertTrue(prefs.isDarkMode)
        assertEquals(AccentPalette.SAGE_OLIVE, prefs.accentPalette)
    }
}
