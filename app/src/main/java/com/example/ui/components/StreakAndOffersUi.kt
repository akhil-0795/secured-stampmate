package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Celebration
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.LocalFireDepartment
import androidx.compose.material.icons.filled.LocalOffer
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.CustomerStreakRow
import com.example.data.ShopOfferRow
import com.example.data.ShopWithOffer
import com.example.domain.FREE_STREAK_RESTORES_TOTAL
import com.example.domain.PAID_RESTORE_PRICE_LABEL
import com.example.domain.formatStreakCountdown
import com.example.domain.resolveEffectiveStreak
import com.example.ui.theme.extraColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomerStreakCard(
    streaks: List<CustomerStreakRow>,
    shops: List<ShopWithOffer>,
    pendingShopIds: Set<String>,
    busy: Boolean,
    message: String?,
    error: String?,
    onRequestStreak: (String) -> Unit,
    onRestoreStreak: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val haptic = LocalHapticFeedback.current
    var showPaidDialog by rememberSaveable { mutableStateOf(false) }

    val availableShops = shops.map { it.business.id to it.business.name }
    var selectedShopId by rememberSaveable(availableShops.map { it.first }) {
        mutableStateOf(
            streaks.firstOrNull()?.businessId
                ?: availableShops.firstOrNull()?.first
                ?: ""
        )
    }
    val effectiveShopId = if (availableShops.any { it.first == selectedShopId }) {
        selectedShopId
    } else {
        streaks.firstOrNull()?.businessId ?: availableShops.firstOrNull()?.first.orEmpty()
    }
    val selectedShopName = availableShops.firstOrNull { it.first == effectiveShopId }?.second
        ?: streaks.firstOrNull { it.businessId == effectiveShopId }?.businessName
        ?: "Shop"

    val streakRow = streaks.firstOrNull { it.businessId == effectiveShopId }
    val effective = resolveEffectiveStreak(
        rawStreak = streakRow?.currentStreak ?: 0,
        rawRestorable = streakRow?.restorableStreak ?: 0,
        lastApprovedAtIso = streakRow?.lastApprovedAt,
        serverActiveStreak = streakRow?.serverActiveStreak,
        serverRestorableStreak = streakRow?.serverRestorableStreak,
        serverIsExpired = streakRow?.serverIsExpired,
        serverRemainingSeconds = streakRow?.serverRemainingSeconds,
        fetchedAtMillis = streakRow?.fetchedAtMillis,
    )
    val freeRestoresLeft = streakRow?.freeRestoresRemaining ?: FREE_STREAK_RESTORES_TOTAL
    val isPending = effectiveShopId in pendingShopIds || (streakRow?.hasPendingRequest == true)
    val isBurning = effective.activeStreak > 0

    StampMateCard(
        borderColor = if (isBurning) MaterialTheme.extraColors.warning.copy(alpha = 0.55f) else MaterialTheme.extraColors.border,
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (isBurning) {
                AnimatedFireLogo(size = 44.dp)
            } else {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.extraColors.subtleSurface),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocalFireDepartment,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.muted,
                        modifier = Modifier.size(24.dp),
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = if (isBurning) {
                        "${effective.activeStreak} streak active"
                    } else if (effective.isExpired && effective.restorableStreak > 0) {
                        "Streak expired (0)"
                    } else {
                        "Start a daily streak"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = if (isBurning) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = when {
                        isBurning -> "${formatStreakCountdown(effective.remainingMillis)} · Best: ${streakRow?.longestStreak ?: effective.activeStreak}"
                        effective.isExpired && effective.restorableStreak > 0 ->
                            "Missed the 24h window · ${effective.restorableStreak} can be restored"
                        else -> "Check in every 24h to keep the fire burning"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
            }
            StatusPill(
                text = "$freeRestoresLeft free",
                containerColor = MaterialTheme.extraColors.subtleSurface,
                contentColor = MaterialTheme.extraColors.muted,
            )
        }

        if (availableShops.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                availableShops.take(6).forEach { (id, name) ->
                    FilterChip(
                        selected = id == effectiveShopId,
                        onClick = { selectedShopId = id },
                        label = {
                            Text(
                                text = name,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier.heightIn(min = 48.dp),
                    )
                }
            }
        }

        if (effectiveShopId.isNotBlank()) {
            StampMateButton(
                label = when {
                    busy -> "Sending..."
                    isPending -> "Request pending approval"
                    else -> "Request streak at $selectedShopName"
                },
                enabled = !busy && !isPending,
                loading = busy && !isPending,
                leadingIcon = if (isPending) Icons.Filled.Schedule else Icons.Filled.LocalFireDepartment,
                onClick = {
                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    onRequestStreak(effectiveShopId)
                },
                testTag = "request_streak_button",
            )

            // Restore button when expired (3 free restores, then paid notice)
            if (effective.activeStreak == 0 && effective.restorableStreak > 0) {
                if (freeRestoresLeft > 0) {
                    StampMateButton(
                        label = "Restore ${effective.restorableStreak} streak ($freeRestoresLeft free left)",
                        secondary = true,
                        enabled = !busy,
                        loading = busy,
                        leadingIcon = Icons.Filled.Restore,
                        onClick = {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onRestoreStreak(effectiveShopId)
                        },
                        testTag = "restore_streak_free_button",
                    )
                } else {
                    StampMateButton(
                        label = "Restore ${effective.restorableStreak} streak — $PAID_RESTORE_PRICE_LABEL",
                        secondary = true,
                        enabled = !busy,
                        leadingIcon = Icons.Filled.Restore,
                        onClick = { showPaidDialog = true },
                        testTag = "restore_streak_paid_button",
                    )
                }
            }
        } else {
            Text(
                text = "No shops available yet. Check back once a shop registers.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.extraColors.muted,
            )
        }

        if (!message.isNullOrBlank()) {
            StatusPill(
                text = message,
                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.14f),
                contentColor = MaterialTheme.extraColors.success,
            )
        }
        if (!error.isNullOrBlank()) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }

    if (showPaidDialog) {
        AlertDialog(
            onDismissRequest = { showPaidDialog = false },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Paid streak restore ($PAID_RESTORE_PRICE_LABEL)",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "You've used all 3 free streak restorations at $selectedShopName. Online payment checkout isn't connected yet, so you aren't charged—you can start a fresh streak anytime by requesting a check-in.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
            },
            confirmButton = {
                TextButton(onClick = { showPaidDialog = false }) {
                    Text("Got it", color = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}

@Composable
fun StreakDetailsDialog(
    streaks: List<CustomerStreakRow>,
    shops: List<ShopWithOffer>,
    pendingShopIds: Set<String>,
    busy: Boolean,
    message: String?,
    error: String?,
    onRequestStreak: (String) -> Unit,
    onRestoreStreak: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.background,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AnimatedFireLogo(size = 28.dp)
                Text(
                    text = "Your Streaks",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                )
            }
        },
        text = {
            CustomerStreakCard(
                streaks = streaks,
                shops = shops,
                pendingShopIds = pendingShopIds,
                busy = busy,
                message = message,
                error = error,
                onRequestStreak = onRequestStreak,
                onRestoreStreak = onRestoreStreak,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close", color = MaterialTheme.colorScheme.primary)
            }
        },
    )
}

@Composable
fun ShopOffersCarousel(
    offers: List<ShopOfferRow>,
    modifier: Modifier = Modifier,
) {
    if (offers.isEmpty()) return
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = MaterialTheme.extraColors.honey,
                modifier = Modifier.size(20.dp),
            )
            StampMateSectionLabel(text = "Exclusive Offers")
        }
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            items(offers, key = { it.id }) { offer ->
                OfferBannerCard(
                    offer = offer,
                    modifier = Modifier.size(width = 272.dp, height = 144.dp),
                )
            }
        }
    }
}

@Composable
fun OfferBannerCard(
    offer: ShopOfferRow,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.extraColors.isDark
    val gradient = when {
        offer.isFestival -> Brush.linearGradient(
            listOf(MaterialTheme.extraColors.rewardStart, MaterialTheme.extraColors.rewardEnd),
        )
        else -> Brush.linearGradient(
            listOf(MaterialTheme.extraColors.heroStart, MaterialTheme.extraColors.heroEnd),
        )
    }
    val borderColor = when {
        offer.isFestival -> Color.Transparent
        else -> MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
    }
    val accent = when {
        offer.isFestival -> Color.White
        else -> MaterialTheme.colorScheme.primary
    }
    val titleColor = if (offer.isFestival) Color.White else MaterialTheme.colorScheme.onPrimaryContainer
    val bodyColor = if (offer.isFestival) {
        MaterialTheme.extraColors.festivalSoftText
    } else {
        MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.78f)
    }

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(20.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        shadowElevation = 0.dp,
    ) {
        Column(
            modifier = Modifier
                .background(gradient)
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                StatusPill(
                    text = offer.badgeText?.takeIf { it.isNotBlank() }
                        ?: if (offer.isFestival) "Festival Special" else "Exclusive Offer",
                    icon = if (offer.isFestival) Icons.Filled.Celebration else Icons.Filled.LocalOffer,
                    containerColor = if (offer.isFestival) Color.White.copy(alpha = 0.22f) else accent.copy(alpha = 0.14f),
                    contentColor = if (offer.isFestival) Color.White else accent,
                )
                if (!offer.validUntil.isNullOrBlank()) {
                    Text(
                        text = "Until ${offer.validUntil}",
                        style = MaterialTheme.typography.labelSmall,
                        color = bodyColor,
                    )
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = offer.title,
                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    color = titleColor,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!offer.description.isNullOrBlank()) {
                    Text(
                        text = offer.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = bodyColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Text(
                text = offer.businessName,
                style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun OwnerOffersManagerSection(
    offers: List<ShopOfferRow>,
    saving: Boolean,
    onCreateOffer: (offerType: String, title: String, badgeText: String?, description: String?, validUntil: String?) -> Unit,
    onToggleOffer: (offerId: String, active: Boolean) -> Unit,
    onDeleteOffer: (offerId: String) -> Unit,
) {
    var offerType by rememberSaveable { mutableStateOf("festival") }
    var title by rememberSaveable { mutableStateOf("") }
    var badge by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var validUntil by rememberSaveable { mutableStateOf("") }

    StampMateSectionLabel(text = "Shop offers & festival specials")
    StampMateCard {
        Text(
            text = "Showcase discounts or festival specials to every customer in StampMate.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extraColors.muted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FilterChip(
                selected = offerType == "festival",
                onClick = { offerType = "festival" },
                label = { Text("Festival special") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Celebration,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.extraColors.warning.copy(alpha = 0.18f),
                    selectedLabelColor = MaterialTheme.extraColors.warning,
                    selectedLeadingIconColor = MaterialTheme.extraColors.warning,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
            FilterChip(
                selected = offerType == "offer",
                onClick = { offerType = "offer" },
                label = { Text("Shop offer") },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.LocalOffer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                },
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                    selectedLabelColor = MaterialTheme.colorScheme.primary,
                    selectedLeadingIconColor = MaterialTheme.colorScheme.primary,
                ),
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }

        StampMateField(
            label = "Title",
            value = title,
            placeholder = if (offerType == "festival") "Diwali Sweet Box Combo" else "Buy 1 Get 1 Cold Coffee",
            onValueChange = { title = it },
            maxLength = 80,
            testTag = "offer_title_input",
        )
        StampMateField(
            label = "Badge label (optional)",
            value = badge,
            placeholder = if (offerType == "festival") "Festival 25% OFF" else "20% OFF",
            onValueChange = { badge = it },
            maxLength = 28,
            testTag = "offer_badge_input",
        )
        StampMateField(
            label = "Details (optional)",
            value = description,
            placeholder = "Valid on dine-in & takeaway orders",
            onValueChange = { description = it },
            maxLength = 220,
            testTag = "offer_description_input",
        )
        StampMateField(
            label = "Valid until (optional)",
            value = validUntil,
            placeholder = "e.g. 15 Nov",
            onValueChange = { validUntil = it },
            maxLength = 32,
            testTag = "offer_valid_until_input",
        )
        StampMateButton(
            label = if (saving) "Publishing..." else if (offerType == "festival") "Publish festival special" else "Publish shop offer",
            enabled = !saving && title.trim().isNotEmpty(),
            loading = saving,
            leadingIcon = if (offerType == "festival") Icons.Filled.Celebration else Icons.Filled.LocalOffer,
            onClick = {
                onCreateOffer(
                    offerType,
                    title.trim(),
                    badge.trim().ifBlank { null },
                    description.trim().ifBlank { null },
                    validUntil.trim().ifBlank { null },
                )
                title = ""
                badge = ""
                description = ""
                validUntil = ""
            },
            testTag = "publish_offer_button",
        )
    }

    offers.forEach { offer ->
        StampMateCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    StatusPill(
                        text = offer.badgeText?.takeIf { it.isNotBlank() }
                            ?: if (offer.isFestival) "Festival" else "Offer",
                        icon = if (offer.isFestival) Icons.Filled.Celebration else Icons.Filled.LocalOffer,
                        containerColor = if (offer.isFestival) MaterialTheme.extraColors.warning.copy(alpha = 0.16f) else MaterialTheme.colorScheme.primaryContainer,
                        contentColor = if (offer.isFestival) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = offer.title,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                    if (!offer.description.isNullOrBlank()) {
                        Text(
                            text = offer.description,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.extraColors.muted,
                        )
                    }
                    if (!offer.validUntil.isNullOrBlank()) {
                        Text(
                            text = "Valid until ${offer.validUntil}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.extraColors.muted,
                        )
                    }
                }
                Switch(
                    checked = offer.isActive,
                    onCheckedChange = { onToggleOffer(offer.id, it) },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = MaterialTheme.colorScheme.primary,
                    ),
                    modifier = Modifier.testTag("toggle_offer_${offer.id}"),
                )
                IconButton(
                    onClick = { onDeleteOffer(offer.id) },
                    modifier = Modifier.testTag("delete_offer_${offer.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Delete,
                        contentDescription = "Delete offer",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
