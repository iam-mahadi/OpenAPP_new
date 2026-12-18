package com.studio.shizutools

import android.app.Application
import android.util.Log
import com.studio.shizutools.data.db.AppDatabase
import com.studio.shizutools.shizuku.ShizukuManager

class OpenAppApplication : Application() {

    override fun onCreate() {
        super.onCreate()

        // 1. Install Global Safe Uncaught Exception Handler
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("OpenAppApplication", "Uncaught exception on thread: ${thread.name}", throwable)
            // If default handler exists and it's a fatal crash outside caught paths, defer
            defaultHandler?.uncaughtException(thread, throwable)
        }

        // 2. Safely initialize AppDatabase singleton
        try {
            AppDatabase.getInstance(this)
        } catch (t: Throwable) {
            Log.e("OpenAppApplication", "Failed to pre-initialize AppDatabase", t)
        }

        // 3. Safely initialize ShizukuManager
        try {
            ShizukuManager.init()
        } catch (t: Throwable) {
            Log.e("OpenAppApplication", "Failed to initialize ShizukuManager", t)
        }
    }
}
