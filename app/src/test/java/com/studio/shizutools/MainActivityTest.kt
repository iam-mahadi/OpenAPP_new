package com.studio.shizutools

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import com.studio.shizutools.util.ShortcutHelper
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MainActivityTest {

    @Test
    fun testMainActivityLaunchesWithoutCrash_andApplicationProvidesLazySingletons() {
        val controller = Robolectric.buildActivity(MainActivity::class.java)
        controller.create().start().resume()
        val activity = controller.get()
        assertNotNull(activity)

        val app = activity.application as OpenAppApplication
        assertSame(app.database, OpenAppApplication.database(activity))
        assertSame(app.preferencesRepository, OpenAppApplication.preferencesRepository(activity))
        assertNotNull(app.appManagerRepository)
    }

    @Test
    fun testMainActivityHandlesInvalidShortcutIntentWithoutCrashing() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val intent = Intent(context, MainActivity::class.java).apply {
            action = ShortcutHelper.ACTION_TEMP_LAUNCH
            putExtra(ShortcutHelper.EXTRA_PACKAGE_NAME, "../etc/passwd")
        }
        val controller = Robolectric.buildActivity(MainActivity::class.java, intent)
        controller.create().start().resume()
        assertNotNull(controller.get())
    }
}
