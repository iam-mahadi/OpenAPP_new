package com.studio.shizutools

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.data.db.MIGRATION_3_4
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppDatabaseTest {

    private lateinit var db: AppDatabase

    @Before
    fun createDb() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .addMigrations(MIGRATION_3_4)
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
}
