package com.thecorporatedeveloper.rentbillbook.feature.notifications

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.NotificationsNone
import androidx.compose.material.icons.filled.Payments
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.thecorporatedeveloper.rentbillbook.R
import com.thecorporatedeveloper.rentbillbook.core.common.DateUtils
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationCategoryCounts
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationCategoryFilter
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationContract
import com.thecorporatedeveloper.rentbillbook.core.common.NotificationTypes
import com.thecorporatedeveloper.rentbillbook.core.database.NotificationEntity
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookUiState
import com.thecorporatedeveloper.rentbillbook.feature.main.RentBillBookViewModel
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbEmptyState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.RbbErrorState
import com.thecorporatedeveloper.rentbillbook.core.designsystem.ShimmerListScreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.BorderSubtle
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandBlue
import com.thecorporatedeveloper.rentbillbook.ui.theme.BrandGold
import com.thecorporatedeveloper.rentbillbook.ui.theme.IceBlueSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.LightBlueCard
import com.thecorporatedeveloper.rentbillbook.ui.theme.NavyPrimary
import com.thecorporatedeveloper.rentbillbook.ui.theme.ScreenBackground
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsAmberSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsBlueBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsDangerBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsGreenBorder
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyBottom
import com.thecorporatedeveloper.rentbillbook.ui.theme.SettingsSkyTop
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftGreenSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftOrangeSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.SoftRedSurface
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusGreen
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusOrange
import com.thecorporatedeveloper.rentbillbook.ui.theme.StatusRed
import com.thecorporatedeveloper.rentbillbook.ui.theme.SurfaceWhite
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextMuted
import com.thecorporatedeveloper.rentbillbook.ui.theme.TextSecondary

/**
 * Full-screen redesigned RentBillBook Notifications Center (no bottom navigation bar).
 * Displays strictly the four permitted notification types:
 * 1. Payment Received (PAYMENT_RECEIVED)
 * 2. Record Reading Reminder (READING_REMINDER)
 * 3. Generate Bill Reminder (BILL_REMINDER)
 * 4. Pending Payment Reminder (PENDING_PAYMENT_REMINDER)
 */
@Composable
fun NotificationsScreen(
    state: RentBillBookUiState,
    viewModel: RentBillBookViewModel,
    onBack: () -> Unit,
    onOpenRelatedEntity: (NotificationEntity) -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf(NotificationCategoryFilter.ALL) }

    // Enforce the 4 allowed, active notifications & live bill/payment reconciliation
    val allVisible = remember(state.notifications, state.bills, state.allocations, state.payments) {
        NotificationContract.filterVisibleNotifications(
            notifications = state.notifications,
            bills = state.bills,
            allocations = state.allocations,
            payments = state.payments
        )
    }

    val counts = remember(allVisible) {
        NotificationContract.computeCounts(allVisible)
    }

    val filtered = remember(allVisible, selectedCategory) {
        NotificationContract.filterByCategory(allVisible, selectedCategory)
    }

    val now = remember(filtered.size, state.notifications.size) { System.currentTimeMillis() }
    val grouped = remember(filtered, now) {
        val todayList = mutableListOf<NotificationEntity>()
        val yesterdayList = mutableListOf<NotificationEntity>()
        val earlierList = mutableListOf<NotificationEntity>()
        filtered
            .sortedByDescending { it.createdAt }
            .forEach { n ->
                when (DateUtils.classifyNotificationDayBucket(n.createdAt, now)) {
                    DateUtils.NotificationDayBucket.TODAY -> todayList.add(n)
                    DateUtils.NotificationDayBucket.YESTERDAY -> yesterdayList.add(n)
                    DateUtils.NotificationDayBucket.EARLIER -> earlierList.add(n)
                }
            }
        Triple(todayList, yesterdayList, earlierList)
    }
    val (today, yesterday, earlier) = grouped
    val todayUnreadCount = remember(today) { today.count { !it.isRead } }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to SettingsSkyTop,
                        0.26f to SettingsSkyBottom,
                        0.62f to ScreenBackground,
                        1.0f to SurfaceWhite
                    )
                )
            )
            .navigationBarsPadding()
            .testTag("screen_notifications")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            // Top RentBillBook brand header matching design reference
            NotificationsBrandBar(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
                    .statusBarsPadding()
            )

            // Header bar: Back arrow | Notifications | Mark All Read pill
            NotificationsTopActionBar(
                unreadCount = counts.unread,
                onBack = onBack,
                onMarkAllRead = { viewModel.markAllNotificationsRead() },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )

            // Four filter tabs: All (N), Unread (U), Reminders, Payments
            NotificationCategoryTabsRow(
                selected = selectedCategory,
                counts = counts,
                onSelect = { selectedCategory = it },
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 600.dp)
            )

            Spacer(Modifier.height(10.dp))

            when {
                state.isInitialLoading -> {
                    ShimmerListScreen(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .weight(1f),
                        showHeroPlaceholder = true,
                        showChipsPlaceholder = false,
                        testTag = "shimmer_notifications"
                    )
                }
                state.loadError != null -> {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .weight(1f),
                        contentAlignment = Alignment.Center
                    ) {
                        RbbErrorState(
                            message = state.loadError,
                            onRetry = { viewModel.retryDataLoad() },
                            testTag = "error_notifications"
                        )
                    }
                }
                else -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .widthIn(max = 600.dp)
                            .weight(1f),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        item(key = "notifications_stay_updated_banner") {
                            StayUpdatedHeroBanner()
                        }

                        if (filtered.isEmpty()) {
                            item(key = "empty_notifications_state") {
                                val (emptyTitle, emptySub) = when (selectedCategory) {
                                    NotificationCategoryFilter.ALL -> Pair(
                                        stringResource(R.string.empty_notifications),
                                        stringResource(R.string.notifications_empty_subtitle)
                                    )
                                    NotificationCategoryFilter.UNREAD -> Pair(
                                        stringResource(R.string.notifications_empty_unread_title),
                                        stringResource(R.string.notifications_empty_unread_subtitle)
                                    )
                                    NotificationCategoryFilter.REMINDERS -> Pair(
                                        stringResource(R.string.notifications_empty_reminders_title),
                                        stringResource(R.string.notifications_empty_reminders_subtitle)
                                    )
                                    NotificationCategoryFilter.PAYMENTS -> Pair(
                                        stringResource(R.string.notifications_empty_payments_title),
                                        stringResource(R.string.notifications_empty_payments_subtitle)
                                    )
                                }
                                Box(modifier = Modifier.testTag("notifications_empty_state")) {
                                    RbbEmptyState(
                                        icon = Icons.Filled.NotificationsNone,
                                        title = emptyTitle,
                                        subtitle = emptySub
                                    )
                                }
                            }
                        } else {
                            if (today.isNotEmpty()) {
                                item(key = "header_today") {
                                    NotificationDateSectionHeader(
                                        label = stringResource(R.string.notifications_group_today),
                                        newCount = todayUnreadCount,
                                        testTag = "notifications_header_today"
                                    )
                                }
                                items(today, key = { it.notificationId }) { n ->
                                    val displayMsg = NotificationContract.resolveDisplayMessage(
                                        notification = n,
                                        bills = state.bills,
                                        allocations = state.allocations,
                                        tenants = state.tenants,
                                        units = state.units
                                    )
                                    NotificationItemCard(
                                        notification = n,
                                        displayMessage = displayMsg,
                                        isToday = true,
                                        onClick = {
                                            if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                            onOpenRelatedEntity(n)
                                        }
                                    )
                                }
                            }
                            if (yesterday.isNotEmpty()) {
                                item(key = "header_yesterday") {
                                    Spacer(Modifier.height(4.dp))
                                    NotificationDateSectionHeader(
                                        label = stringResource(R.string.notifications_group_yesterday),
                                        newCount = 0,
                                        testTag = "notifications_header_yesterday"
                                    )
                                }
                                items(yesterday, key = { it.notificationId }) { n ->
                                    val displayMsg = NotificationContract.resolveDisplayMessage(
                                        notification = n,
                                        bills = state.bills,
                                        allocations = state.allocations,
                                        tenants = state.tenants,
                                        units = state.units
                                    )
                                    NotificationItemCard(
                                        notification = n,
                                        displayMessage = displayMsg,
                                        isToday = false,
                                        onClick = {
                                            if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                            onOpenRelatedEntity(n)
                                        }
                                    )
                                }
                            }
                            if (earlier.isNotEmpty()) {
                                item(key = "header_earlier") {
                                    Spacer(Modifier.height(4.dp))
                                    NotificationDateSectionHeader(
                                        label = stringResource(R.string.notifications_group_earlier),
                                        newCount = 0,
                                        testTag = "notifications_header_earlier"
                                    )
                                }
                                items(earlier, key = { it.notificationId }) { n ->
                                    val displayMsg = NotificationContract.resolveDisplayMessage(
                                        notification = n,
                                        bills = state.bills,
                                        allocations = state.allocations,
                                        tenants = state.tenants,
                                        units = state.units
                                    )
                                    NotificationItemCard(
                                        notification = n,
                                        displayMessage = displayMsg,
                                        isToday = false,
                                        onClick = {
                                            if (!n.isRead) viewModel.markNotificationRead(n.notificationId)
                                            onOpenRelatedEntity(n)
                                        }
                                    )
                                }
                            }
                        }

                        item(key = "notifications_bottom_spacer") {
                            Spacer(Modifier.height(16.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationsBrandBar(modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.padding(top = 10.dp, bottom = 4.dp, start = 16.dp, end = 16.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Image(
            painter = painterResource(id = R.drawable.ic_rentbillbook_brand),
            contentDescription = stringResource(R.string.app_name),
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(36.dp)
                .clip(RoundedCornerShape(10.dp))
        )
        Spacer(Modifier.width(10.dp))
        Column {
            Text(
                text = stringResource(R.string.app_name),
                style = MaterialTheme.typography.titleMedium.copy(fontSize = 19.sp),
                color = NavyPrimary,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1
            )
            Text(
                text = stringResource(R.string.app_subtitle),
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun NotificationsTopActionBar(
    unreadCount: Int,
    onBack: () -> Unit,
    onMarkAllRead: () -> Unit,
    modifier: Modifier = Modifier
) {
    val hasUnread = unreadCount > 0
    val pillBg by animateColorAsState(
        targetValue = if (hasUnread) IceBlueSurface else ScreenBackground,
        animationSpec = tween(200),
        label = "mark_all_bg"
    )
    val pillBorder by animateColorAsState(
        targetValue = if (hasUnread) SettingsBlueBorder else BorderSubtle,
        animationSpec = tween(200),
        label = "mark_all_border"
    )
    val pillContent by animateColorAsState(
        targetValue = if (hasUnread) BrandBlue else TextMuted,
        animationSpec = tween(200),
        label = "mark_all_content"
    )

    Row(
        modifier = modifier.padding(start = 6.dp, end = 16.dp, top = 6.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconButton(
            onClick = onBack,
            modifier = Modifier
                .size(48.dp)
                .testTag("notifications_back_button")
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = "Back",
                tint = NavyPrimary
            )
        }
        Spacer(Modifier.width(2.dp))
        Text(
            text = stringResource(R.string.notifications_title),
            style = MaterialTheme.typography.headlineSmall,
            color = NavyPrimary,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(8.dp))
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = pillBg,
            border = BorderStroke(1.dp, pillBorder),
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .clickable(
                    enabled = hasUnread,
                    role = Role.Button,
                    onClick = onMarkAllRead
                )
                .testTag("notifications_mark_all_read")
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Filled.Check,
                    contentDescription = null,
                    tint = pillContent,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(5.dp))
                Text(
                    text = stringResource(R.string.notifications_mark_all_read),
                    style = MaterialTheme.typography.labelLarge,
                    color = pillContent,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun NotificationCategoryTabsRow(
    selected: NotificationCategoryFilter,
    counts: NotificationCategoryCounts,
    onSelect: (NotificationCategoryFilter) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        NotificationFilterChip(
            label = stringResource(R.string.notifications_filter_all, counts.all),
            selected = selected == NotificationCategoryFilter.ALL,
            showUnreadDot = false,
            contentDesc = "All notifications, ${counts.all} total",
            testTag = "notif_filter_all",
            onClick = { onSelect(NotificationCategoryFilter.ALL) }
        )
        NotificationFilterChip(
            label = stringResource(R.string.notifications_filter_unread, counts.unread),
            selected = selected == NotificationCategoryFilter.UNREAD,
            showUnreadDot = counts.unread > 0,
            contentDesc = "Unread notifications, ${counts.unread} unread",
            testTag = "notif_filter_unread",
            onClick = { onSelect(NotificationCategoryFilter.UNREAD) }
        )
        NotificationFilterChip(
            label = stringResource(R.string.notifications_filter_reminders),
            selected = selected == NotificationCategoryFilter.REMINDERS,
            showUnreadDot = false,
            contentDesc = "Reminders, ${counts.reminders} items",
            testTag = "notif_filter_reminders",
            onClick = { onSelect(NotificationCategoryFilter.REMINDERS) }
        )
        NotificationFilterChip(
            label = stringResource(R.string.notifications_filter_payments),
            selected = selected == NotificationCategoryFilter.PAYMENTS,
            showUnreadDot = false,
            contentDesc = "Payments, ${counts.payments} items",
            testTag = "notif_filter_payments",
            onClick = { onSelect(NotificationCategoryFilter.PAYMENTS) }
        )
    }
}

@Composable
private fun NotificationFilterChip(
    label: String,
    selected: Boolean,
    showUnreadDot: Boolean,
    contentDesc: String,
    testTag: String,
    onClick: () -> Unit
) {
    val bgColor by animateColorAsState(
        targetValue = if (selected) NavyPrimary else SurfaceWhite,
        animationSpec = tween(200),
        label = "chip_bg"
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) SurfaceWhite else NavyPrimary,
        animationSpec = tween(200),
        label = "chip_text"
    )
    val borderColor by animateColorAsState(
        targetValue = if (selected) NavyPrimary else SettingsBlueBorder,
        animationSpec = tween(200),
        label = "chip_border"
    )

    Box(modifier = Modifier.padding(top = 2.dp, end = 2.dp)) {
        Surface(
            shape = RoundedCornerShape(22.dp),
            color = bgColor,
            border = BorderStroke(1.dp, borderColor),
            shadowElevation = if (selected) 2.dp else 0.dp,
            modifier = Modifier
                .clip(RoundedCornerShape(22.dp))
                .clickable(role = Role.Tab, onClick = onClick)
                .semantics { contentDescription = contentDesc }
                .testTag(testTag)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                color = textColor,
                fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                maxLines = 1,
                modifier = Modifier.padding(horizontal = 15.dp, vertical = 10.dp)
            )
        }
        if (showUnreadDot) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-2).dp)
                    .size(10.dp)
                    .clip(CircleShape)
                    .background(SurfaceWhite)
                    .padding(1.5.dp)
                    .clip(CircleShape)
                    .background(StatusRed)
                    .testTag("notif_filter_unread_dot")
            )
        }
    }
}

@Composable
private fun StayUpdatedHeroBanner() {
    val skyStart = IceBlueSurface
    val skyEnd = LightBlueCard
    val goldAccent = BrandGold
    val blueAccent = BrandBlue
    val greenAccent = StatusGreen
    val whiteSurface = SurfaceWhite

    Surface(
        shape = RoundedCornerShape(20.dp),
        color = LightBlueCard,
        border = BorderStroke(1.dp, SettingsBlueBorder),
        shadowElevation = 2.dp,
        modifier = Modifier
            .fillMaxWidth()
            .testTag("notifications_hero_banner")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(skyStart, skyEnd, skyStart.copy(alpha = 0.85f))
                    )
                )
        ) {
            // Subtle decorative atmospheric arcs matching mockup header card
            Canvas(modifier = Modifier.matchParentSize()) {
                drawCircle(
                    color = whiteSurface.copy(alpha = 0.45f),
                    radius = size.height * 0.7f,
                    center = Offset(size.width * 0.12f, size.height * 0.15f)
                )
                drawCircle(
                    color = blueAccent.copy(alpha = 0.08f),
                    radius = size.height * 0.8f,
                    center = Offset(size.width * 0.92f, size.height * 0.85f)
                )
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Warm amber bell emblem on left
                Box(
                    modifier = Modifier.size(56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        drawCircle(
                            color = goldAccent.copy(alpha = 0.16f),
                            radius = size.minDimension * 0.46f
                        )
                        drawArc(
                            color = goldAccent.copy(alpha = 0.55f),
                            startAngle = 195f,
                            sweepAngle = 45f,
                            useCenter = false,
                            topLeft = Offset(3.dp.toPx(), 4.dp.toPx()),
                            size = Size(size.width - 6.dp.toPx(), size.height - 8.dp.toPx()),
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Icon(
                        imageVector = Icons.Filled.NotificationsActive,
                        contentDescription = null,
                        tint = StatusOrange,
                        modifier = Modifier
                            .size(34.dp)
                            .rotate(-12f)
                    )
                }

                Spacer(Modifier.width(10.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.notifications_banner_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = NavyPrimary,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = stringResource(R.string.notifications_banner_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Spacer(Modifier.width(10.dp))

                // Compact checklist & calendar visual badge on right
                Box(
                    modifier = Modifier.size(width = 58.dp, height = 56.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = whiteSurface,
                        border = BorderStroke(1.5.dp, blueAccent.copy(alpha = 0.55f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(width = 44.dp, height = 50.dp)
                            .align(Alignment.CenterStart)
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            repeat(3) { idx ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(greenAccent)
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Box(
                                        modifier = Modifier
                                            .height(3.5.dp)
                                            .fillMaxWidth(if (idx == 2) 0.65f else 0.9f)
                                            .clip(RoundedCornerShape(2.dp))
                                            .background(blueAccent.copy(alpha = 0.35f))
                                    )
                                }
                            }
                        }
                    }
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = SoftOrangeSurface,
                        border = BorderStroke(1.dp, SettingsAmberBorder),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .size(26.dp)
                            .align(Alignment.BottomEnd)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Filled.CalendarToday,
                                contentDescription = null,
                                tint = StatusOrange,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NotificationDateSectionHeader(
    label: String,
    newCount: Int,
    testTag: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 6.dp, bottom = 2.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = Icons.Filled.CalendarToday,
                contentDescription = null,
                tint = NavyPrimary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                color = NavyPrimary,
                fontWeight = FontWeight.Bold
            )
        }
        if (newCount > 0) {
            Surface(
                shape = RoundedCornerShape(14.dp),
                color = StatusRed,
                modifier = Modifier.testTag("notifications_today_new_badge")
            ) {
                Text(
                    text = stringResource(R.string.notifications_new_count, newCount),
                    style = MaterialTheme.typography.labelMedium,
                    color = SurfaceWhite,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
    }
}

private data class NotificationVisualSpec(
    val icon: ImageVector,
    val iconBg: Color,
    val iconTint: Color,
    val unreadCardBg: Color,
    val unreadBorder: Color
)

@Composable
private fun notificationVisualSpecFor(type: String): NotificationVisualSpec {
    return when (type) {
        NotificationTypes.PAYMENT_RECEIVED -> NotificationVisualSpec(
            icon = Icons.Filled.AccountBalanceWallet,
            iconBg = SoftGreenSurface,
            iconTint = StatusGreen,
            unreadCardBg = SoftGreenSurface.copy(alpha = 0.48f),
            unreadBorder = SettingsGreenBorder
        )
        NotificationTypes.READING_REMINDER -> NotificationVisualSpec(
            icon = Icons.Filled.Bolt,
            iconBg = SoftOrangeSurface,
            iconTint = StatusOrange,
            unreadCardBg = SettingsAmberSurface,
            unreadBorder = SettingsAmberBorder
        )
        NotificationTypes.BILL_REMINDER -> NotificationVisualSpec(
            icon = Icons.AutoMirrored.Filled.ReceiptLong,
            iconBg = IceBlueSurface,
            iconTint = BrandBlue,
            unreadCardBg = LightBlueCard,
            unreadBorder = SettingsBlueBorder
        )
        NotificationTypes.PENDING_PAYMENT_REMINDER -> NotificationVisualSpec(
            icon = Icons.Filled.Payments,
            iconBg = SoftRedSurface,
            iconTint = StatusRed,
            unreadCardBg = SoftRedSurface.copy(alpha = 0.45f),
            unreadBorder = SettingsDangerBorder
        )
        else -> NotificationVisualSpec(
            icon = Icons.Filled.NotificationsNone,
            iconBg = IceBlueSurface,
            iconTint = BrandBlue,
            unreadCardBg = LightBlueCard,
            unreadBorder = SettingsBlueBorder
        )
    }
}

@Composable
private fun NotificationItemCard(
    notification: NotificationEntity,
    displayMessage: String,
    isToday: Boolean,
    onClick: () -> Unit
) {
    val visual = notificationVisualSpecFor(notification.notificationType)
    val cardBg = if (notification.isRead) SurfaceWhite else visual.unreadCardBg
    val borderColor = if (notification.isRead) BorderSubtle else visual.unreadBorder
    val timeText = remember(notification.createdAt, isToday) {
        if (isToday) {
            DateUtils.formatEpochTimeOnly(notification.createdAt)
        } else {
            DateUtils.formatEpochShortDateTime(notification.createdAt)
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .testTag("notification_card_${notification.notificationId}"),
        shape = RoundedCornerShape(18.dp),
        color = cardBg,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = if (notification.isRead) 1.5.dp else 2.5.dp
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left type-specific icon badge
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(if (notification.isRead) visual.iconBg else SurfaceWhite.copy(alpha = 0.85f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = visual.icon,
                    contentDescription = null,
                    tint = visual.iconTint,
                    modifier = Modifier.size(24.dp)
                )
            }

            Spacer(Modifier.width(12.dp))

            // Middle title + description
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = notification.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = NavyPrimary,
                    fontWeight = if (notification.isRead) FontWeight.SemiBold else FontWeight.Bold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = displayMessage,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(Modifier.width(10.dp))

            // Right column: time + coral unread dot on top, right chevron below
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = timeText,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted,
                        maxLines = 1
                    )
                    if (!notification.isRead) {
                        Spacer(Modifier.width(6.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(StatusRed)
                                .testTag("unread_dot_${notification.notificationId}")
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                    contentDescription = "Open details",
                    tint = NavyPrimary.copy(alpha = 0.72f),
                    modifier = Modifier.size(20.dp)
                )
            }
        }
    }
}
