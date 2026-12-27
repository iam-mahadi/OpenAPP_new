package com.studio.shizutools

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.MIGRATION_1_2
import com.studio.shizutools.data.db.MIGRATION_2_3
import com.studio.shizutools.data.db.MIGRATION_3_4
import com.studio.shizutools.data.db.MIGRATION_4_5
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun closeDb() {
        db.close()
    }

    @Test
    fun testDatabaseInitializationAndDaos() = runBlocking {
        assertNotNull(db.appDao())
        assertNotNull(db.pinnedAppDao())
        assertNotNull(db.freezeHistoryDao())
        val count = db.appDao().getAllAppsSync()
        assertNotNull(count)
    }

    @Test
    fun migrateFrom3To5_preservesDataAndCreatesAllIndices() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration_test_v3_v5.db"
        val dbFile = context.getDatabasePath(dbName)
        dbFile.parentFile?.mkdirs()
        if (dbFile.exists()) dbFile.delete()

        // 1. Seed a genuine SQLite v3 database file with initial rows and without v4/v5 indices
        val callback = object : SupportSQLiteOpenHelper.Callback(3) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `app_entities` (
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `isFrozen` INTEGER NOT NULL,
                        `isPinned` INTEGER NOT NULL,
                        `isSystemApp` INTEGER NOT NULL,
                        `versionName` TEXT NOT NULL,
                        `lastUpdated` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `pinned_apps` (
                        `packageName` TEXT NOT NULL,
                        `pinnedAt` INTEGER NOT NULL,
                        `displayOrder` INTEGER NOT NULL,
                        PRIMARY KEY(`packageName`)
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `freeze_history` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `packageName` TEXT NOT NULL,
                        `appName` TEXT NOT NULL,
                        `action` TEXT NOT NULL,
                        `timestamp` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "INSERT INTO `app_entities` VALUES ('com.example.migrated', 'Migrated App', 1, 1, 0, '2.0', 1000)"
                )
                db.execSQL(
                    "INSERT INTO `pinned_apps` VALUES ('com.example.migrated', 1000, 3)"
                )
                db.execSQL(
                    "INSERT INTO `freeze_history` (`packageName`, `appName`, `action`, `timestamp`) VALUES ('com.example.migrated', 'Migrated App', 'AUTO_FREEZE', 2000)"
                )
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.absolutePath)
                .callback(callback)
                .build()
        )
        helper.writableDatabase.close()
        helper.close()

        // 2. Open with Room at v5 using MIGRATION_3_4 and MIGRATION_4_5
        val migratedDb = Room.databaseBuilder(context, AppDatabase::class.java, dbName)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5)
            .allowMainThreadQueries()
            .build()

        try {
            val apps = migratedDb.appDao().getAllAppsSync()
            assertEquals(1, apps.size)
            assertEquals("com.example.migrated", apps[0].packageName)
            assertTrue(apps[0].isFrozen)
            assertTrue(apps[0].isPinned)

            val pinned = migratedDb.pinnedAppDao().getAllPinnedAppsSync()
            assertEquals(1, pinned.size)
            assertEquals(3, pinned[0].displayOrder)

            val history = migratedDb.freezeHistoryDao().getAllHistorySync()
            assertEquals(1, history.size)
            assertEquals("AUTO_FREEZE", history[0].action)

            // 3. Assert all v4 and v5 indices exist in sqlite_master
            val indices = mutableSetOf<String>()
            migratedDb.openHelper.readableDatabase.query(
                "SELECT name FROM sqlite_master WHERE type = 'index'"
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    indices.add(cursor.getString(0))
                }
            }
            assertTrue("Missing index_pinned_apps_displayOrder", "index_pinned_apps_displayOrder" in indices)
            assertTrue("Missing index_app_entities_isPinned_appName", "index_app_entities_isPinned_appName" in indices)
            assertTrue("Missing index_freeze_history_timestamp", "index_freeze_history_timestamp" in indices)
            assertTrue("Missing index_freeze_history_action", "index_freeze_history_action" in indices)
        } finally {
            migratedDb.close()
            dbFile.delete()
        }
    }

    @Test
    fun exportedSchemaV5_existsInTestResources() {
        val stream = checkNotNull(
            javaClass.classLoader?.getResourceAsStream("com.studio.shizutools.data.db.AppDatabase/5.json")
        ) { "Missing exported Room v5 schema in test resources" }
        val schemaJson = stream.bufferedReader().use { it.readText() }
        val parsed = JSONObject(schemaJson)
        assertEquals(5, parsed.getJSONObject("database").getInt("version"))
    }
}
