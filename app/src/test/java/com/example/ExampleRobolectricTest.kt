package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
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
    assertEquals("KinetiCode", appName)
  }

  @Test
  fun `firebase options and default app initialize from google services resources`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val options = FirebaseOptions.fromResource(context)
    assertNotNull("FirebaseOptions.fromResource(context) returned null!", options)
    assertEquals("gen-lang-client-0142485335", options?.projectId)
    assertEquals(true, com.example.util.ensureFirebaseAppInitialized(context))
    val app = FirebaseApp.getApps(context).firstOrNull()
    assertNotNull("Default FirebaseApp should be initialized!", app)
  }
}
