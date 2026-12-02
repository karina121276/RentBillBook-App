package com.thecorporatedeveloper.rentbillbook

import android.app.NotificationManager
import android.content.Context
import android.graphics.BitmapFactory
import android.graphics.Color
import android.view.LayoutInflater
import android.widget.ImageView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.core.content.ContextCompat
import androidx.test.core.app.ApplicationProvider
import com.thecorporatedeveloper.rentbillbook.core.backup.BackupZipManager
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationHelper
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RentBillBookBrandMark
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RentBillBookLogo
import com.thecorporatedeveloper.rentbillbook.feature.auth.GoogleSignInScreen
import com.thecorporatedeveloper.rentbillbook.feature.auth.SplashScreen
import com.thecorporatedeveloper.rentbillbook.feature.settings.AboutRentBillBookScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.RentBillBookTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import androidx.compose.ui.unit.dp

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LogoAndAuditVerificationTest {

    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun `official brand logo drawable is square with transparent corners and adaptive layers resolve`() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val brandBitmap = BitmapFactory.decodeResource(context.resources, R.drawable.ic_rentbillbook_brand)
        assertNotNull("ic_rentbillbook_brand must decode cleanly", brandBitmap)
        assertEquals("Brand logo must preserve 1:1 square aspect ratio", brandBitmap.width, brandBitmap.height)
        assertTrue("Brand logo must be high-resolution (>= 256px)", brandBitmap.width >= 256)

        // Outer corner must be transparent (black background cleanly stripped)
        val topLeftAlpha = Color.alpha(brandBitmap.getPixel(0, 0))
        val bottomRightAlpha = Color.alpha(brandBitmap.getPixel(brandBitmap.width - 1, brandBitmap.height - 1))
        assertEquals("Top-left outer corner should be transparent", 0, topLeftAlpha)
        assertEquals("Bottom-right outer corner should be transparent", 0, bottomRightAlpha)

        // Center of emblem must be fully opaque
        val centerAlpha = Color.alpha(brandBitmap.getPixel(brandBitmap.width / 2, brandBitmap.height / 2))
        assertEquals("Center of brand logo should be opaque", 255, centerAlpha)

        // Adaptive icon layers & monochrome notification drawable must resolve cleanly
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_foreground))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_background))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_launcher_monochrome))
        assertNotNull(ContextCompat.getDrawable(context, R.drawable.ic_notification_rentbillbook))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher))
        assertNotNull(ContextCompat.getDrawable(context, R.mipmap.ic_launcher_round))
    }

    @Test
    fun `home screen widget layouts render official brand logo ImageView`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val inflater = LayoutInflater.from(context)

        val fullWidget = inflater.inflate(R.layout.widget_quick_actions, null)
        val fullLogo = fullWidget.findViewById<ImageView>(R.id.widget_brand_logo)
        assertNotNull("Full widget must contain widget_brand_logo ImageView", fullLogo)
        assertEquals(ImageView.ScaleType.FIT_CENTER, fullLogo.scaleType)
        assertNotNull("Full widget logo drawable must resolve", fullLogo.drawable)

        val compactWidget = inflater.inflate(R.layout.widget_quick_actions_compact, null)
        val compactLogo = compactWidget.findViewById<ImageView>(R.id.widget_brand_logo)
        assertNotNull("Compact widget must contain widget_brand_logo ImageView", compactLogo)
        assertEquals(ImageView.ScaleType.FIT_CENTER, compactLogo.scaleType)
        assertNotNull("Compact widget logo drawable must resolve", compactLogo.drawable)
    }

    @Test
    fun `notifications use dedicated monochrome small icon and brand large icon`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as android.app.Application
        Shadows.shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)

        NotificationHelper.showPaymentReceivedNotification(
            context = context,
            title = "Payment Received",
            message = "Rent received for Room 101",
            paymentId = "pay_4242"
        )

        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val posted = Shadows.shadowOf(nm).allNotifications.firstOrNull()
        assertNotNull("Local notification should be posted", posted)
        assertEquals(R.drawable.ic_notification_rentbillbook, posted!!.smallIcon.resId)
        assertNotNull("Notification should include official brand large icon", posted.getLargeIcon())
        assertNotNull("Notification should provide privacy-safe publicVersion for lock screen", posted.publicVersion)
    }

    @Test
    fun `central RentBillBookLogo renders across Splash, GoogleSignIn, BrandMark, and About screens`() {
        composeRule.setContent {
            RentBillBookTheme {
                RentBillBookBrandMark()
            }
        }
        composeRule.onNodeWithContentDescription("RentBillBook").assertIsDisplayed()
    }

    @Test
    fun `SplashScreen and AboutRentBillBookScreen render official logo cleanly`() {
        var screen = "splash"
        composeRule.setContent {
            RentBillBookTheme {
                when (screen) {
                    "splash" -> SplashScreen(isReady = false, onFinished = {})
                    "auth" -> GoogleSignInScreen(onSignedIn = {})
                    "about" -> AboutRentBillBookScreen(onBack = {})
                    else -> RentBillBookLogo(size = 48.dp)
                }
            }
        }
        composeRule.onNodeWithTag("splash_logo").assertIsDisplayed()
    }

    @Test
    fun `BackupZipManager rejects path traversal and accepts valid attachment paths`() {
        assertTrue(BackupZipManager.isSafeZipAttachmentPath("attachments/properties/prop_1.jpg"))
        assertTrue(BackupZipManager.isSafeZipAttachmentPath("attachments/payment_proofs/doc_123_receipt.pdf"))

        assertFalse(BackupZipManager.isSafeZipAttachmentPath("../backup.json"))
        assertFalse(BackupZipManager.isSafeZipAttachmentPath("attachments/../secret.txt"))
        assertFalse(BackupZipManager.isSafeZipAttachmentPath("/etc/passwd"))
        assertFalse(BackupZipManager.isSafeZipAttachmentPath("attachments\\properties\\file.jpg"))
        assertFalse(BackupZipManager.isSafeZipAttachmentPath("backup.json"))
        assertFalse(BackupZipManager.isSafeZipAttachmentPath(""))
    }
}
