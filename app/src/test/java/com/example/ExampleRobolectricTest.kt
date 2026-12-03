package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.firebase.BackendSyncMode
import com.example.data.firebase.FirebaseAvailability
import com.google.firebase.FirebaseApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("Royal Chess", appName)
  }

  @Test
  fun `firebase availability configures royal-chess project`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    assertTrue(FirebaseAvailability.isConfigured(context))
    assertEquals(BackendSyncMode.CLOUD_FIREBASE, FirebaseAvailability.syncMode(context))
    val apps = FirebaseApp.getApps(context)
    assertTrue(apps.isNotEmpty())
    assertEquals("royal-chess-88ab5", apps.first().options.projectId)
  }
}
