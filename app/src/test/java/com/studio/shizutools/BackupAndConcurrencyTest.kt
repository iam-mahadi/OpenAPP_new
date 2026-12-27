package com.studio.shizutools

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.backup.BackupManager
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.AppEntity
import com.studio.shizutools.data.db.FreezeHistoryEntity
import com.studio.shizutools.data.db.PinnedAppEntity
import com.studio.shizutools.data.preferences.UserPreferencesRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import android.net.Uri
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class BackupAndConcurrencyTest {

    @Test
    fun restoreFromJson_doesNotMutateDataStoreOrDbWhenJsonPartiallyInvalid() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val prefRepo = UserPreferencesRepository(context)

        prefRepo.updateTimeoutMinutes(15)
        db.pinnedAppDao().clearAllPinned()
        db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = "com.old.pinned", displayOrder = 0))

        // Valid settings, but malformed pinnedApps entry missing packageName
        val badJson = """
            {
              "version": 3,
              "settings": { "timeoutMinutes": 45, "themeMode": "DARK" },
              "pinnedApps": [ { "displayOrder": 0 } ]
            }
        """.trimIndent()

        val result = BackupManager.restoreFromJson(context, badJson)
        assertTrue(result.isFailure)

        // Neither DataStore nor Room DB should have changed
        val currentSettings = prefRepo.userSettingsFlow.first()
        assertEquals(15, currentSettings.timeoutMinutes)
        val pinned = db.pinnedAppDao().getAllPinnedAppsSync()
        assertEquals(listOf("com.old.pinned"), pinned.map { it.packageName })
    }

    @Test
    fun backupAndRestore_clearsOldPins_preservesAllHistoryBeyond50_andDeduplicates() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val prefRepo = UserPreferencesRepository(context)

        db.pinnedAppDao().clearAllPinned()
        db.appDao().clearAllApps()
        db.freezeHistoryDao().clearHistory()

        // Seed 65 history records (> 50 LIMIT) and two apps
        db.appDao().insertApps(
            listOf(
                AppEntity(packageName = "com.old.pinned", appName = "Old App", isFrozen = false, isPinned = true, isSystemApp = false, versionName = "1.0"),
                AppEntity(packageName = "com.restored.app", appName = "Restored App", isFrozen = false, isPinned = true, isSystemApp = false, versionName = "1.0")
            )
        )
        db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = "com.restored.app", displayOrder = 0))

        val baseTs = 1_700_000_000_000L
        val seededHistory = (0 until 65).map { idx ->
            FreezeHistoryEntity(
                packageName = "com.restored.app",
                appName = "Restored App",
                timestamp = baseTs + idx,
                action = "FREEZE"
            )
        }
        db.freezeHistoryDao().insertAllHistory(seededHistory)
        prefRepo.updateTimeoutMinutes(30)

        // Create atomic snapshot backup
        val summaryResult = BackupManager.createSnapshotBackup(context)
        assertTrue(summaryResult.isSuccess)
        val summary = summaryResult.getOrThrow()
        assertEquals(65, summary.historyCount)
        assertFalse(File(context.filesDir, "openapp_backup_snapshot.json.tmp").exists())
        assertTrue(File(context.filesDir, "openapp_backup_snapshot.json").exists())

        val snapshotJson = BackupManager.getBackupJsonString(context)!!

        // Mutate state after backup: add stale pin com.old.pinned, remove com.restored.app pin, change timeout
        db.pinnedAppDao().clearAllPinned()
        db.pinnedAppDao().insertPinned(PinnedAppEntity(packageName = "com.old.pinned", displayOrder = 0))
        db.appDao().updatePinState("com.old.pinned", true)
        db.appDao().updatePinState("com.restored.app", false)
        prefRepo.updateTimeoutMinutes(10)

        // Restore snapshot
        val restoreResult = BackupManager.restoreFromJson(context, snapshotJson)
        assertTrue(restoreResult.isSuccess)

        // Old pin must be cleared (replaced, not merged)
        val restoredPinned = db.pinnedAppDao().getAllPinnedAppsSync().map { it.packageName }
        assertEquals(listOf("com.restored.app"), restoredPinned)
        assertFalse(db.appDao().getAppByPackageName("com.old.pinned")!!.isPinned)
        assertTrue(db.appDao().getAppByPackageName("com.restored.app")!!.isPinned)

        // All 65 logs must be deduplicated without adding duplicates (still 65 total)
        assertEquals(65, db.freezeHistoryDao().getAllHistorySync().size)

        // Settings committed cleanly
        assertEquals(30, prefRepo.userSettingsFlow.first().timeoutMinutes)
    }

    @Test
    fun restoreFromJson_rejectsOversizedPayloads() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val oversized = "{\"padding\":\"${"a".repeat(2 * 1024 * 1024 + 10)}\"}"
        val result = BackupManager.restoreFromJson(context, oversized)
        assertTrue(result.isFailure)
    }

    @Test
    fun exportToUri_andImportFromUri_roundTripsPinnedAppsAndOptimizationProfile() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val db = AppDatabase.getInstance(context)
        val prefRepo = UserPreferencesRepository(context)

        db.pinnedAppDao().clearAllPinned()
        db.appDao().clearAllApps()
        db.freezeHistoryDao().clearHistory()
        File(context.filesDir, "openapp_backup_snapshot.json").delete()

        db.appDao().insertApp(
            AppEntity("com.test.uriapp", "URI App", isFrozen = false, isPinned = true, isSystemApp = false, versionName = "1.0")
        )
        db.pinnedAppDao().insertPinned(PinnedAppEntity("com.test.uriapp", displayOrder = 0))
        prefRepo.updateOptimizationProfile("AGGRESSIVE")

        val exportFile = File(context.cacheDir, "saf_roundtrip_test.json")
        exportFile.delete()
        val exportUri = Uri.fromFile(exportFile)

        // Export succeeds even without prior manual createSnapshotBackup()
        val exportRes = BackupManager.exportToUri(context, exportUri)
        assertTrue(exportRes.isSuccess)
        assertTrue(exportFile.exists() && exportFile.length() > 0L)

        // Mutate state before import
        db.pinnedAppDao().clearAllPinned()
        prefRepo.updateOptimizationProfile("BALANCED")

        val importRes = BackupManager.importFromUri(context, exportUri)
        assertTrue(importRes.isSuccess)
        assertEquals(listOf("com.test.uriapp"), db.pinnedAppDao().getAllPinnedAppsSync().map { it.packageName })
        assertEquals("AGGRESSIVE", prefRepo.userSettingsFlow.first().optimizationProfile)
    }

    @Test
    fun backupRulesAndDataExtractionRules_excludeRoomDbAndIncludeSettings() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        fun parseIncludesAndExcludes(xmlResId: Int): Pair<Set<String>, Set<String>> {
            val includes = mutableSetOf<String>()
            val excludes = mutableSetOf<String>()
            context.resources.getXml(xmlResId).use { parser ->
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    if (event == XmlPullParser.START_TAG) {
                        val domain = parser.getAttributeValue(null, "domain")
                        val path = parser.getAttributeValue(null, "path")
                        if (parser.name == "include" && domain != null && path != null) {
                            includes.add("$domain:$path")
                        } else if (parser.name == "exclude" && domain != null && path != null) {
                            excludes.add("$domain:$path")
                        }
                    }
                    event = parser.next()
                }
            }
            return includes to excludes
        }

        val (backupInc, backupExc) = parseIncludesAndExcludes(R.xml.backup_rules)
        assertTrue("file:datastore/shizutools_settings.preferences_pb" in backupInc)
        assertTrue("sharedpref:floating_fast_config.xml" in backupInc)
        assertFalse(backupInc.any { it.startsWith("database:") })
        assertTrue(backupExc.isEmpty())

        val (extractInc, extractExc) = parseIncludesAndExcludes(R.xml.data_extraction_rules)
        assertTrue("file:datastore/shizutools_settings.preferences_pb" in extractInc)
        assertTrue("sharedpref:floating_fast_config.xml" in extractInc)
        assertFalse(extractInc.any { it.startsWith("database:") })
        assertTrue(extractExc.isEmpty())
    }
}
