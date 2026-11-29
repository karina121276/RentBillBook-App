package com.thecorporatedeveloper.rentbillbook

import android.app.Activity
import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.common.withLocale
import com.thecorporatedeveloper.rentbillbook.core.firebase.findActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context and verify updated package name`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("RentBillBook", appName)
    assertEquals("com.thecorporatedeveloper.rentbillbook", BuildConfig.APPLICATION_ID)
    assertEquals("com.thecorporatedeveloper.rentbillbook", context.packageName)
  }

  @Test
  fun `MainActivity launches cleanly under new package without google-services config`() {
    val activity = Robolectric.buildActivity(MainActivity::class.java).setup().get()
    assertNotNull(activity)
    assertEquals("com.thecorporatedeveloper.rentbillbook", activity.packageName)
  }

  @Test
  fun `withLocale preserves host Activity for CredentialManager and localizes strings`() {
    val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    val hindiContext = activity.withLocale("hi")
    assertSame(activity, hindiContext.findActivity())
    assertEquals("होम", hindiContext.getString(R.string.nav_home))
  }
}
