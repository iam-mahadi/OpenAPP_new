package com.studio.shizutools.data.db

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Dao
interface AppDao {
    @Query("SELECT * FROM app_entities ORDER BY isPinned DESC, appName ASC")
    fun getAllApps(): Flow<List<AppEntity>>

    @Query("SELECT * FROM app_entities ORDER BY isPinned DESC, appName ASC")
    suspend fun getAllAppsSync(): List<AppEntity>

    @Query("SELECT * FROM app_entities WHERE isPinned = 1 ORDER BY appName ASC")
    fun getPinnedApps(): Flow<List<AppEntity>>

    @Query("SELECT * FROM app_entities ORDER BY isPinned DESC, appName ASC LIMIT :limit")
    fun getTopApps(limit: Int): Flow<List<AppEntity>>

    @Query("SELECT * FROM app_entities WHERE packageName = :packageName LIMIT 1")
    suspend fun getAppByPackageName(packageName: String): AppEntity?

    @Query("SELECT COUNT(*) FROM app_entities")
    suspend fun getAppCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApps(apps: List<AppEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertApp(app: AppEntity)

    @Query("UPDATE app_entities SET isFrozen = :isFrozen WHERE packageName = :packageName")
    suspend fun updateFreezeState(packageName: String, isFrozen: Boolean)

    @Query("UPDATE app_entities SET isPinned = :isPinned WHERE packageName = :packageName")
    suspend fun updatePinState(packageName: String, isPinned: Boolean)

    @Query("DELETE FROM app_entities WHERE packageName NOT IN (:activePackageNames)")
    suspend fun deleteAppsNotIn(activePackageNames: List<String>)

    @Query("DELETE FROM app_entities")
    suspend fun clearAllApps()
}

@Dao
interface PinnedAppDao {
    @Query("SELECT * FROM pinned_apps ORDER BY displayOrder ASC, pinnedAt DESC")
    fun getAllPinnedApps(): Flow<List<PinnedAppEntity>>

    @Query("SELECT * FROM pinned_apps ORDER BY displayOrder ASC, pinnedAt DESC")
    suspend fun getAllPinnedAppsSync(): List<PinnedAppEntity>

    @Query("SELECT EXISTS(SELECT 1 FROM pinned_apps WHERE packageName = :packageName)")
    fun isPinned(packageName: String): Flow<Boolean>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPinned(app: PinnedAppEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllPinned(apps: List<PinnedAppEntity>)

    @Query("UPDATE pinned_apps SET displayOrder = :order WHERE packageName = :packageName")
    suspend fun updateDisplayOrder(packageName: String, order: Int)

    @Query("DELETE FROM pinned_apps WHERE packageName = :packageName")
    suspend fun deletePinned(packageName: String)

    @Query("DELETE FROM pinned_apps")
    suspend fun clearAllPinned()

    @androidx.room.Transaction
    suspend fun updateDisplayOrders(orders: List<Pair<String, Int>>) {
        orders.forEach { (pkg, order) ->
            updateDisplayOrder(pkg, order)
        }
    }
}

@Dao
interface FreezeHistoryDao {
    @Query("SELECT * FROM freeze_history ORDER BY timestamp DESC LIMIT 50")
    fun getRecentHistory(): Flow<List<FreezeHistoryEntity>>

    @Query("SELECT COUNT(*) FROM freeze_history WHERE action = 'FREEZE'")
    fun getTotalFreezeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHistory(history: FreezeHistoryEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAllHistory(histories: List<FreezeHistoryEntity>)

    @Query("DELETE FROM freeze_history")
    suspend fun clearHistory()
}

val MIGRATION_3_4 = object : Migration(3, 4) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("CREATE INDEX IF NOT EXISTS index_pinned_apps_displayOrder ON pinned_apps(displayOrder)")
    }
}

@Database(
    entities = [AppEntity::class, PinnedAppEntity::class, FreezeHistoryEntity::class],
    version = 4,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun pinnedAppDao(): PinnedAppDao
    abstract fun freezeHistoryDao(): FreezeHistoryDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "shizutools.db"
                )
                    .addMigrations(MIGRATION_3_4)
                    .fallbackToDestructiveMigrationOnDowngrade()
                    .fallbackToDestructiveMigration()
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
