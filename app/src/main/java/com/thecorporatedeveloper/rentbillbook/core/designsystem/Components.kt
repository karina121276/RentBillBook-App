package com.thecorporatedeveloper.rentbillbook.core.designsystem

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.displayCutoutPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Apartment
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.AccountBalanceWallet
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Description
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.MeetingRoom
import androidx.compose.material.icons.outlined.People
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.annotation.DrawableRes
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.MoneyFormatter
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncStateLabel
import com.thecorporatedeveloper.rentbillbook.domain.model.SyncSummary
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.DividerLight
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ThemeColorMath

/**
 * Central reusable official RentBillBook logo composable.
 * Renders the text-free RentBillBook emblem preserving its exact original
 * proportions and colours with [ContentScale.Fit] (never stretched or cropped).
 */
@Composable
fun RentBillBookLogo(
    size: Dp,
    modifier: Modifier = Modifier,
    contentDescription: String? = stringResource(R.string.app_name)
) {
    Image(
        painter = painterResource(id = R.drawable.ic_rentbillbook_brand),
        contentDescription = contentDescription,
        contentScale = ContentScale.Fit,
        modifier = modifier.size(size)
    )
}

@Composable
fun RentBillBookBrandMark(
    modifier: Modifier = Modifier,
    darkModeText: Boolean = false,
    iconSize: Int = 40
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        RentBillBookLogo(size = iconSize.dp)
        Spacer(Modifier.width(10.dp))
        Column {
            if (darkModeText) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White,
                    fontWeight = FontWeight.Bold
                )
            } else {
                Text(
                    text = buildAnnotatedString {
                        withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.ExtraBold)) {
                            append("Rent")
                        }
                        withStyle(SpanStyle(color = BrandBlue, fontWeight = FontWeight.ExtraBold)) {
                            append("Bill")
                        }
                        withStyle(SpanStyle(color = NavyPrimary, fontWeight = FontWeight.ExtraBold)) {
                            append("Book")
                        }
                    },
                    style = MaterialTheme.typography.titleLarge.copy(fontSize = 20.sp, letterSpacing = (-0.3).sp),
                    maxLines = 1
                )
            }
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                color = if (darkModeText) Color.White.copy(alpha = 0.8f) else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun RbbBrandedTopBar(
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceWhite,
        shadowElevation = 0.5.dp
    ) {
        Column {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RentBillBookBrandMark(iconSize = 38)
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    content = actions
                )
            }
            HorizontalDivider(color = DividerLight, thickness = 1.dp)
        }
    }
}

/**
 * Premium light-blue rounded hero banner matching the supplied RentBillBook reference designs.
 * Displays crisp navy headline & subtitle on the left and the supplied artwork on the right
 * without stretching or distortion.
 */
@Composable
fun RbbHeroBannerCard(
    title: String,
    subtitle: String,
    @DrawableRes illustrationRes: Int,
    illustrationContentDescription: String,
    backdropColor: Color = LightBlueCard,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        color = backdropColor,
        border = BorderStroke(1.dp, BorderSubtle),
        shadowElevation = 1.dp
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(138.dp)
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            IceBlueSurface,
                            backdropColor
                        )
                    )
                )
        ) {
            Image(
                painter = painterResource(id = illustrationRes),
                contentDescription = illustrationContentDescription,
                contentScale = ContentScale.Fit,
                alignment = Alignment.BottomEnd,
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .fillMaxHeight()
                    .fillMaxWidth(0.56f)
            )
            Column(
                modifier = Modifier
                    .align(Alignment.CenterStart)
                    .fillMaxWidth(0.56f)
                    .padding(start = 18.dp, top = 16.dp, bottom = 16.dp, end = 6.dp),
                verticalArrangement = Arrangement.Center
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontSize = 24.sp,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = (-0.4).sp
                    ),
                    color = NavyPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall.copy(
                        fontSize = 13.sp,
                        lineHeight = 18.sp
                    ),
                    color = TextPrimary.copy(alpha = 0.82f),
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Compact RentBillBook form header banner featuring back navigation, bold navy title,
 * clear subtitle, and bundled artwork matching the iPhone-inspired reference screens.
 */
@Composable
fun RbbFormHeaderBanner(
    title: String,
    subtitle: String,
    @DrawableRes illustrationRes: Int,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    bannerTestTag: String = "form_header_banner",
    trailingContent: (@Composable () -> Unit)? = null
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag(bannerTestTag),
        color = SurfaceWhite,
        shadowElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(IceBlueSurface, SurfaceWhite)
                    )
                )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .displayCutoutPadding()
                    .padding(start = 10.dp, end = 16.dp, top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onBack)
                        .testTag("top_bar_back"),
                    shape = CircleShape,
                    color = SurfaceWhite,
                    border = BorderStroke(1.dp, BorderSubtle),
                    shadowElevation = 1.dp
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back",
                            tint = NavyPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontSize = 20.sp,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = (-0.3).sp
                        ),
                        color = NavyPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(10.dp))
                if (trailingContent != null) {
                    trailingContent()
                } else {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = IceBlueSurface,
                        border = BorderStroke(1.dp, BorderSubtle)
                    ) {
                        Image(
                            painter = painterResource(id = illustrationRes),
                            contentDescription = title,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier
                                .size(60.dp)
                                .padding(6.dp)
                        )
                    }
                }
            }
            HorizontalDivider(color = DividerLight, thickness = 1.dp)
        }
    }
}

/**
 * Sticky bottom CTA bar that handles navigation bar & IME keyboard insets so primary
 * Save/Generate actions stay accessible and cleanly separated from scrollable form fields.
 */
@Composable
fun RbbBottomFormCtaBar(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceWhite,
        shadowElevation = 8.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
        ) {
            HorizontalDivider(color = DividerLight, thickness = 1.dp)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                content = content
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RbbTopBar(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    windowInsets: WindowInsets = WindowInsets.statusBars
        .union(WindowInsets.displayCutout.only(WindowInsetsSides.Top)),
    actions: @Composable () -> Unit = {}
) {
    Surface(
        color = SurfaceWhite,
        shadowElevation = 1.dp
    ) {
        CenterAlignedTopAppBar(
            title = {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleLarge,
                        color = NavyPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (!subtitle.isNullOrBlank()) {
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            navigationIcon = {
                if (onBack != null) {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("top_bar_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = stringResource(R.string.cd_back),
                            tint = NavyPrimary
                        )
                    }
                }
            },
            actions = { actions() },
            windowInsets = windowInsets,
            colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                containerColor = SurfaceWhite
            )
        )
    }
}

@Composable
fun RbbBottomNavigationBar(
    currentTab: String,
    onSelectTab: (String) -> Unit
) {
    val items = listOf(
        Triple("home", stringResource(R.string.nav_home), Icons.Filled.Home to Icons.Outlined.Home),
        Triple("properties", stringResource(R.string.nav_properties), Icons.Filled.Apartment to Icons.Outlined.Apartment),
        Triple("rooms", stringResource(R.string.nav_rooms), Icons.Filled.MeetingRoom to Icons.Outlined.MeetingRoom),
        Triple("bills", stringResource(R.string.nav_bills), Icons.Filled.Description to Icons.Outlined.Description),
        Triple("payments", stringResource(R.string.nav_payments), Icons.Filled.AccountBalanceWallet to Icons.Outlined.AccountBalanceWallet)
    )
    Surface(
        color = SurfaceWhite,
        shadowElevation = 6.dp
    ) {
        Column {
            HorizontalDivider(color = DividerLight, thickness = 1.dp)
            NavigationBar(
                containerColor = SurfaceWhite,
                tonalElevation = 0.dp,
                windowInsets = WindowInsets.navigationBars
            ) {
                items.forEach { (route, label, icons) ->
                    val selected = currentTab == route
                    val iconScale by animateFloatAsState(
                        targetValue = if (selected) 1.08f else 1.0f,
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        label = "nav_icon_scale_$route"
                    )
                    val contentTint by animateColorAsState(
                        targetValue = if (selected) NavyPrimary else TextSecondary,
                        animationSpec = tween(durationMillis = 190, easing = FastOutSlowInEasing),
                        label = "nav_tint_$route"
                    )
                    NavigationBarItem(
                        selected = selected,
                        onClick = { onSelectTab(route) },
                        modifier = Modifier.testTag("nav_tab_$route"),
                        alwaysShowLabel = true,
                        icon = {
                            Icon(
                                imageVector = if (selected) icons.first else icons.second,
                                contentDescription = label,
                                tint = contentTint,
                                modifier = Modifier
                                    .size(22.dp)
                                    .scale(iconScale)
                            )
                        },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                                fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                color = contentTint,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        colors = NavigationBarItemDefaults.colors(
                            selectedIconColor = NavyPrimary,
                            selectedTextColor = NavyPrimary,
                            indicatorColor = IceBlueSurface,
                            unselectedIconColor = TextSecondary,
                            unselectedTextColor = TextSecondary
                        )
                    )
                }
            }
        }
    }
}

@Composable
fun RbbCard(
    modifier: Modifier = Modifier,
    containerColor: Color = SurfaceWhite,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val cardModifier = if (onClick != null) modifier.clickable(onClick = onClick) else modifier
    Card(
        modifier = cardModifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, BorderSubtle.copy(alpha = 0.7f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            content = content
        )
    }
}

@Composable
fun RbbPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    enabled: Boolean = true,
    containerColor: Color = MaterialTheme.colorScheme.primary,
    testTag: String = "primary_button"
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(26.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = containerColor,
            contentColor = ThemeColorMath.contrastingContentColor(containerColor)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge, fontSize = 15.sp)
    }
}

@Composable
fun RbbOutlinedButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    borderColor: Color = BrandBlue,
    contentColor: Color = NavyPrimary,
    testTag: String = "outlined_button"
) {
    OutlinedButton(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp)
            .testTag(testTag),
        shape = RoundedCornerShape(25.dp),
        border = BorderStroke(1.2.dp, borderColor),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = contentColor)
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(text = text, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun StatusPill(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = containerColor
    ) {
        Text(
            text = text,
            color = contentColor,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
fun BillStatusPill(status: String) {
    when (status) {
        "PAID" -> StatusPill(stringResource(R.string.status_paid), SoftGreenSurface, StatusGreen)
        "PARTIALLY_PAID" -> StatusPill(stringResource(R.string.status_partial), SoftOrangeSurface, StatusOrange)
        else -> StatusPill(stringResource(R.string.status_not_paid), SoftRedSurface, StatusRed)
    }
}

@Composable
fun OccupancyPill(status: String) {
    if (status == "OCCUPIED") {
        StatusPill(stringResource(R.string.status_occupied), SoftGreenSurface, StatusGreen)
    } else {
        StatusPill(stringResource(R.string.status_vacant), SoftRedSurface, StatusRed)
    }
}

@Composable
fun SyncStatusBanner(
    syncSummary: SyncSummary,
    onSyncNow: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (!syncSummary.autoSyncEnabled) return
    var showManualSyncConfirmDialog by remember { mutableStateOf(false) }

    val (bg, fg, icon, label) = when (syncSummary.state) {
        SyncStateLabel.SYNCED -> Quad(
            SoftGreenSurface,
            StatusGreen,
            Icons.Filled.CloudDone,
            stringResource(R.string.sync_synced)
        )
        SyncStateLabel.PENDING_SYNC -> Quad(
            SoftOrangeSurface,
            StatusOrange,
            Icons.Filled.CloudSync,
            "${stringResource(R.string.sync_pending)} (${syncSummary.pendingCount})"
        )
        SyncStateLabel.SYNC_PAUSED -> Quad(
            SoftOrangeSurface,
            StatusOrange,
            Icons.Filled.CloudOff,
            if (syncSummary.pendingCount > 0) {
                "${stringResource(R.string.sync_paused)} (${syncSummary.pendingCount})"
            } else {
                stringResource(R.string.sync_paused)
            }
        )
        SyncStateLabel.SYNC_FAILED -> Quad(
            SoftRedSurface,
            StatusRed,
            Icons.Filled.CloudOff,
            "${stringResource(R.string.sync_failed)} (${syncSummary.failedCount})"
        )
        SyncStateLabel.NEEDS_ATTENTION -> Quad(
            SoftRedSurface,
            StatusRed,
            Icons.Filled.Warning,
            "${stringResource(R.string.sync_attention)} (${syncSummary.attentionCount})"
        )
    }

    val subtitleText = when {
        syncSummary.state == SyncStateLabel.SYNC_PAUSED -> buildString {
            append(stringResource(R.string.auto_sync_off_banner_message))
            if (syncSummary.pendingCount > 0) {
                append(" ")
                append(stringResource(R.string.auto_sync_changes_waiting, syncSummary.pendingCount))
            }
        }
        !syncSummary.lastError.isNullOrBlank() -> syncSummary.lastError
        else -> null
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .clickable {
                if (!syncSummary.autoSyncEnabled) {
                    showManualSyncConfirmDialog = true
                } else {
                    onSyncNow()
                }
            }
            .testTag("sync_status_banner"),
        shape = RoundedCornerShape(12.dp),
        color = bg
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Column {
                    Text(label, style = MaterialTheme.typography.labelMedium, color = fg, fontWeight = FontWeight.SemiBold)
                    if (!subtitleText.isNullOrBlank()) {
                        Text(
                            text = subtitleText,
                            style = MaterialTheme.typography.bodySmall,
                            color = fg,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(
                text = stringResource(R.string.sync_now),
                style = MaterialTheme.typography.labelSmall,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        }
    }

    if (showManualSyncConfirmDialog) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { showManualSyncConfirmDialog = false },
            modifier = Modifier.testTag("manual_sync_confirm_dialog"),
            title = {
                Text(
                    text = stringResource(R.string.dialog_manual_sync_while_off_title),
                    fontWeight = FontWeight.Bold,
                    color = NavyPrimary
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = stringResource(R.string.dialog_manual_sync_while_off_message),
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextPrimary
                    )
                    if (syncSummary.pendingCount > 0) {
                        Text(
                            text = stringResource(R.string.auto_sync_changes_waiting, syncSummary.pendingCount),
                            style = MaterialTheme.typography.labelMedium,
                            color = StatusOrange,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showManualSyncConfirmDialog = false
                        onSyncNow()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = BrandBlue),
                    modifier = Modifier.testTag("manual_sync_confirm_button")
                ) {
                    Text(stringResource(R.string.sync_now))
                }
            },
            dismissButton = {
                TextButton(
                    onClick = { showManualSyncConfirmDialog = false },
                    modifier = Modifier.testTag("manual_sync_cancel_button")
                ) {
                    Text(stringResource(R.string.action_cancel))
                }
            }
        )
    }
}

private data class Quad<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun RbbFormField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    prefixText: String? = null,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    singleLine: Boolean = true,
    readOnly: Boolean = false,
    enabled: Boolean = true,
    testTag: String = ""
) {
    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = TextPrimary
            )
            if (required) {
                Text(" *", color = StatusRed, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(6.dp))
        OutlinedTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
            placeholder = { Text(placeholder, color = TextMuted) },
            leadingIcon = leadingIcon?.let {
                { Icon(it, contentDescription = null, tint = TextSecondary, modifier = Modifier.size(20.dp)) }
            },
            prefix = prefixText?.let { { Text(it, color = TextPrimary, fontWeight = FontWeight.SemiBold) } },
            singleLine = singleLine,
            readOnly = readOnly,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(
                keyboardType = keyboardType,
                imeAction = imeAction
            ),
            keyboardActions = keyboardActions,
            shape = RoundedCornerShape(12.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedContainerColor = SurfaceWhite,
                unfocusedContainerColor = SurfaceWhite,
                disabledContainerColor = ScreenBackground,
                focusedTextColor = TextPrimary,
                unfocusedTextColor = TextPrimary,
                disabledTextColor = TextMuted,
                cursorColor = BrandBlue,
                focusedBorderColor = NavyPrimary,
                unfocusedBorderColor = BorderSubtle
            )
        )
    }
}

/**
 * Numeric amount input field that enforces non-negative decimal values (>= 0, max 2 decimal places)
 * and opens the numeric decimal keypad. Rejects negative signs, plus signs, and letters live.
 */
@Composable
fun RbbAmountField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "0",
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    prefixText: String? = "₹ ",
    imeAction: ImeAction = ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    enabled: Boolean = true,
    testTag: String = ""
) {
    RbbFormField(
        label = label,
        value = value,
        onValueChange = { raw ->
            onValueChange(MoneyFormatter.sanitizeNonNegativeDecimal(raw, maxDecimals = 2))
        },
        modifier = modifier,
        placeholder = placeholder,
        required = required,
        leadingIcon = leadingIcon,
        prefixText = prefixText,
        keyboardType = KeyboardType.Decimal,
        imeAction = imeAction,
        keyboardActions = keyboardActions,
        singleLine = true,
        enabled = enabled,
        testTag = testTag
    )
}

/**
 * Non-negative whole integer input field (e.g., meter readings, unit counts, floors).
 * Opens the numeric keypad and strips all non-digit characters live.
 */
@Composable
fun RbbIntegerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "0",
    required: Boolean = false,
    leadingIcon: ImageVector? = null,
    imeAction: ImeAction = ImeAction.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
    enabled: Boolean = true,
    testTag: String = ""
) {
    RbbFormField(
        label = label,
        value = value,
        onValueChange = { raw ->
            onValueChange(MoneyFormatter.sanitizeNonNegativeInteger(raw))
        },
        modifier = modifier,
        placeholder = placeholder,
        required = required,
        leadingIcon = leadingIcon,
        keyboardType = KeyboardType.Number,
        imeAction = imeAction,
        keyboardActions = keyboardActions,
        singleLine = true,
        enabled = enabled,
        testTag = testTag
    )
}

@Composable
fun RbbSearchBar(
    query: String,
    onQueryChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier
) {
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier
            .fillMaxWidth()
            .testTag("search_input"),
        placeholder = { Text(placeholder, color = TextMuted) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextSecondary) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedContainerColor = SurfaceWhite,
            unfocusedContainerColor = SurfaceWhite,
            focusedTextColor = TextPrimary,
            unfocusedTextColor = TextPrimary,
            cursorColor = BrandBlue,
            focusedBorderColor = NavyPrimary,
            unfocusedBorderColor = BorderSubtle
        )
    )
}

@Composable
fun RbbFilterChipsRow(
    options: List<Pair<String, String>>, // key to label
    selectedKey: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        options.forEach { (key, label) ->
            val selected = key == selectedKey
            val selectedBg = MaterialTheme.colorScheme.primary
            Surface(
                modifier = Modifier
                    .clickable { onSelect(key) }
                    .testTag("filter_$key"),
                shape = RoundedCornerShape(20.dp),
                color = if (selected) selectedBg else SurfaceWhite,
                border = BorderStroke(1.dp, if (selected) selectedBg else BorderSubtle)
            ) {
                Text(
                    text = label,
                    color = if (selected) MaterialTheme.colorScheme.onPrimary else TextPrimary,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp)
                )
            }
        }
    }
}

@Composable
fun RbbMenuRow(
    icon: ImageVector,
    iconTint: Color,
    iconBg: Color,
    title: String,
    subtitle: String? = null,
    trailingText: String? = null,
    onClick: () -> Unit,
    testTag: String = ""
) {
    RbbCard(
        modifier = if (testTag.isNotEmpty()) Modifier.testTag(testTag) else Modifier,
        onClick = onClick
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(iconBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = iconTint, modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            if (!trailingText.isNullOrBlank()) {
                Text(
                    trailingText,
                    style = MaterialTheme.typography.titleSmall,
                    color = StatusGreen,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.width(6.dp))
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = TextMuted)
        }
    }
}

@Composable
fun RbbEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp, horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .size(68.dp)
                .clip(CircleShape)
                .background(IceBlueSurface),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = NavyPrimary, modifier = Modifier.size(34.dp))
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary, textAlign = TextAlign.Center)
        if (!actionLabel.isNullOrBlank() && onAction != null) {
            Spacer(Modifier.height(18.dp))
            RbbPrimaryButton(text = actionLabel, onClick = onAction, modifier = Modifier.fillMaxWidth(0.75f))
        }
    }
}

@Composable
fun RbbKeyValueRow(
    label: String,
    value: String,
    valueColor: Color = TextPrimary,
    boldValue: Boolean = false
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Text(
            value,
            style = if (boldValue) MaterialTheme.typography.titleSmall else MaterialTheme.typography.bodyMedium,
            color = valueColor,
            fontWeight = if (boldValue) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RbbDatePickerField(
    label: String,
    isoDate: String,
    onDateSelected: (String) -> Unit,
    modifier: Modifier = Modifier,
    required: Boolean = false,
    enabled: Boolean = true,
    testTag: String = ""
) {
    var showPicker by remember { mutableStateOf(false) }
    val initialMillis = remember(isoDate) {
        try {
            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
                timeZone = java.util.TimeZone.getTimeZone("UTC")
            }
            sdf.parse(isoDate.take(10))?.time
        } catch (_: Exception) {
            null
        }
    }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
            if (required) {
                Text(" *", color = StatusRed, style = MaterialTheme.typography.labelLarge)
            }
        }
        Spacer(Modifier.height(6.dp))
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(enabled = enabled) { showPicker = true }
                .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
            shape = RoundedCornerShape(12.dp),
            color = if (enabled) SurfaceWhite else ScreenBackground,
            border = BorderStroke(1.dp, BorderSubtle)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.CalendarMonth,
                    contentDescription = "Select $label",
                    tint = if (enabled) BrandBlue else TextMuted,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (isoDate.isNotBlank()) com.thecorporatedeveloper.rentbillbook.core.common.DateUtils.formatDisplayDate(isoDate) else "Select date",
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (isoDate.isNotBlank()) TextPrimary else TextMuted
                    )
                    if (isoDate.isNotBlank()) {
                        Text(
                            text = isoDate,
                            style = MaterialTheme.typography.labelSmall,
                            color = TextSecondary
                        )
                    }
                }
            }
        }
    }

    if (showPicker) {
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { millis ->
                            val sdf = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).apply {
                                timeZone = java.util.TimeZone.getTimeZone("UTC")
                            }
                            onDateSelected(sdf.format(java.util.Date(millis)))
                        }
                        showPicker = false
                    }
                ) { Text("OK") }
            },
            dismissButton = {
                TextButton(onClick = { showPicker = false }) { Text("Cancel") }
            }
        ) {
            // showModeToggle = false enforces native calendar picker selection and disables manual typing
            DatePicker(state = datePickerState, showModeToggle = false)
        }
    }
}

data class RbbTabItem(
    val key: String,
    val label: String,
    val count: Int? = null
)

/**
 * WhatsApp-inspired horizontal tab bar with crisp navy/blue underline indicator,
 * supporting fixed equal-width tabs (e.g. Property Details) and horizontally scrollable tabs (e.g. Tenant Details).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RbbWhatsAppTabBar(
    tabs: List<RbbTabItem>,
    selectedIndex: Int,
    onSelectTab: (Int) -> Unit,
    modifier: Modifier = Modifier,
    scrollable: Boolean = false
) {
    val safeIndex = selectedIndex.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceWhite,
        shadowElevation = 1.dp
    ) {
        if (scrollable) {
            PrimaryScrollableTabRow(
                selectedTabIndex = safeIndex,
                containerColor = SurfaceWhite,
                contentColor = NavyPrimary,
                edgePadding = 8.dp,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(safeIndex, matchContentSize = false),
                        width = 48.dp,
                        height = 3.dp,
                        color = BrandBlue,
                        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                    )
                },
                divider = { HorizontalDivider(color = DividerLight, thickness = 1.dp) }
            ) {
                tabs.forEachIndexed { index, item ->
                    RbbWhatsAppTabCell(
                        item = item,
                        selected = index == safeIndex,
                        onClick = { onSelectTab(index) }
                    )
                }
            }
        } else {
            PrimaryTabRow(
                selectedTabIndex = safeIndex,
                containerColor = SurfaceWhite,
                contentColor = NavyPrimary,
                indicator = {
                    TabRowDefaults.PrimaryIndicator(
                        modifier = Modifier.tabIndicatorOffset(safeIndex, matchContentSize = false),
                        width = 72.dp,
                        height = 3.dp,
                        color = BrandBlue,
                        shape = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
                    )
                },
                divider = { HorizontalDivider(color = DividerLight, thickness = 1.dp) }
            ) {
                tabs.forEachIndexed { index, item ->
                    RbbWhatsAppTabCell(
                        item = item,
                        selected = index == safeIndex,
                        onClick = { onSelectTab(index) }
                    )
                }
            }
        }
    }
}

@Composable
private fun RbbWhatsAppTabCell(
    item: RbbTabItem,
    selected: Boolean,
    onClick: () -> Unit
) {
    Tab(
        selected = selected,
        onClick = onClick,
        modifier = Modifier.testTag("tab_${item.key}"),
        selectedContentColor = NavyPrimary,
        unselectedContentColor = TextSecondary
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Text(
                text = item.label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontSize = 13.sp,
                    letterSpacing = 0.4.sp
                ),
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                color = if (selected) NavyPrimary else TextSecondary,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Visible
            )
            if (item.count != null) {
                Spacer(Modifier.width(6.dp))
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) IceBlueSurface else ScreenBackground
                ) {
                    Text(
                        text = item.count.toString(),
                        style = MaterialTheme.typography.labelSmall.copy(fontSize = 11.sp),
                        fontWeight = FontWeight.Bold,
                        color = if (selected) BrandBlue else TextSecondary,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 1.dp)
                    )
                }
            }
        }
    }
}
