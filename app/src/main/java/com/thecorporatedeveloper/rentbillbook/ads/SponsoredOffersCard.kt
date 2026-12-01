package com.thecorporatedeveloper.rentbillbook.ads

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.thecorporatedeveloper.rentbillbook.ui.theme.RbbTheme

/**
 * Reusable Adsterra Sponsored Offers card matching RentBillBook's blue-and-white / dark design.
 * Opens the configured SmartLink ONLY when the user intentionally taps the "Explore Offers" button.
 * Neither the outer card container nor lifecycle/scroll events ever trigger navigation.
 */
@Composable
fun SponsoredOffersCard(
    placementId: String,
    modifier: Modifier = Modifier,
    onExploreOffers: () -> Unit
) {
    val colors = RbbTheme.colors
    val isDark = colors.isDark
    val cardBorder = colors.brandBlue.copy(alpha = if (isDark) 0.35f else 0.24f)
    val cardGradient = if (isDark) {
        Brush.linearGradient(
            listOf(
                colors.surfaceWhite,
                colors.surfaceElevated
            )
        )
    } else {
        Brush.linearGradient(
            listOf(
                colors.surfaceWhite,
                colors.lightBlueCard.copy(alpha = 0.55f)
            )
        )
    }
    val headingColor = colors.textPrimary
    val bodyColor = colors.textSecondary

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("sponsored_offers_card_$placementId"),
        shape = RoundedCornerShape(18.dp),
        color = Color.Transparent,
        shadowElevation = 2.dp,
        border = BorderStroke(1.dp, cardBorder)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(cardGradient)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isDark) colors.brandBlue.copy(alpha = 0.22f) else colors.iceBlueSurface,
                    border = BorderStroke(1.dp, colors.brandBlue.copy(alpha = 0.25f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Filled.LocalOffer,
                            contentDescription = null,
                            tint = colors.brandBlue,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = "SPONSORED",
                            style = MaterialTheme.typography.labelSmall,
                            color = colors.brandBlue,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .size(28.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(colors.brandBlue.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = colors.brandBlue,
                        modifier = Modifier.size(15.dp)
                    )
                }
            }

            Text(
                text = "Discover Special Offers",
                style = MaterialTheme.typography.titleMedium,
                color = headingColor,
                fontWeight = FontWeight.Bold
            )

            Text(
                text = "Explore offers and opportunities.",
                style = MaterialTheme.typography.bodySmall,
                color = bodyColor
            )

            Spacer(Modifier.height(2.dp))

            Button(
                onClick = onExploreOffers,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                ),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("explore_offers_btn_$placementId")
            ) {
                Text(
                    text = "Explore Offers",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                    contentDescription = "Open external offers link",
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

/**
 * Convenience wrapper wiring [SponsoredOffersCard] directly to [AdsterraSmartLink.open].
 */
@Composable
fun AdsterraOffersSection(
    placementId: String,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    SponsoredOffersCard(
        placementId = placementId,
        modifier = modifier,
        onExploreOffers = {
            AdsterraSmartLink.open(
                context = context,
                placementId = placementId,
                onNoBrowserAvailable = {
                    Toast.makeText(
                        context,
                        "No browser app found to open this offer link.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )
        }
    )
}
