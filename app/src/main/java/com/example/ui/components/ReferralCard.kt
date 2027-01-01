package com.example.ui.components

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.GroupAdd
import androidx.compose.material.icons.filled.PauseCircle
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.ReferralSummary
import com.example.data.ShopWithOffer
import com.example.domain.buildReferralShareMessage
import com.example.domain.formatMonthlyReferralProgress
import com.example.domain.formatReferralSummaryLine
import com.example.domain.normalizeReferralCode
import com.example.domain.validateReferralApply
import com.example.ui.theme.extraColors

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InviteFriendCard(
    summary: ReferralSummary,
    shops: List<ShopWithOffer> = emptyList(),
    selectedBusinessId: String? = null,
    onSelectShop: (String) -> Unit = {},
    loading: Boolean,
    applying: Boolean,
    message: String?,
    error: String?,
    onApplyCode: (String, String?) -> Unit,
    onClearMessages: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    var friendCodeInput by rememberSaveable { mutableStateOf("") }
    var copiedNotice by rememberSaveable { mutableStateOf(false) }

    val selectedShop = shops.firstOrNull { it.business.id == selectedBusinessId } ?: shops.firstOrNull()
    val effectiveShopId = selectedShop?.business?.id ?: summary.businessId
    val effectiveShopName = selectedShop?.business?.name?.takeIf { it.isNotBlank() }
        ?: summary.businessName.takeIf { it.isNotBlank() }

    val code = summary.referralCode.ifBlank { "LOADING" }
    val hasCode = summary.referralCode.isNotBlank()
    val referralsPaused = !summary.shopReferralsEnabled
    val capReached = summary.monthlyRewardedCount >= summary.monthlyCap
    val progressFraction = (summary.monthlyRewardedCount.toFloat() / summary.monthlyCap.coerceAtLeast(1).toFloat())
        .coerceIn(0f, 1f)

    val localError = if (friendCodeInput.isNotBlank()) {
        validateReferralApply(
            codeInput = friendCodeInput,
            ownReferralCode = summary.referralCode,
            hasAlreadyApplied = summary.hasAppliedCode,
            hasCompletedFirstStamp = summary.hasCompletedFirstStamp,
            shopReferralsEnabled = summary.shopReferralsEnabled,
        )
    } else null

    StampMateCard(
        modifier = modifier.testTag("invite_friend_card"),
        containerColor = MaterialTheme.colorScheme.surface,
    ) {
        // Header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(
                        if (referralsPaused) {
                            MaterialTheme.extraColors.subtleSurface
                        } else {
                            MaterialTheme.colorScheme.primaryContainer
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = if (referralsPaused) Icons.Filled.PauseCircle else Icons.Filled.GroupAdd,
                    contentDescription = null,
                    tint = if (referralsPaused) MaterialTheme.extraColors.muted else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(24.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "Invite a Friend",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = if (referralsPaused) {
                        "Referrals paused for this shop."
                    } else {
                        "Earn +1 bonus stamp after your friend's first paid visit (max ${summary.monthlyCap}/month)"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extraColors.muted,
                )
            }
        }

        // Optional shop selector so customers share/apply for the right shop
        if (shops.size > 1) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                shops.take(6).forEach { shop ->
                    val isSelected = shop.business.id == effectiveShopId
                    FilterChip(
                        selected = isSelected,
                        onClick = {
                            onClearMessages()
                            onSelectShop(shop.business.id)
                        },
                        label = { Text(shop.business.name, maxLines = 1) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.primary,
                        ),
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .testTag("referral_shop_chip_${shop.business.id}"),
                    )
                }
            }
        }

        if (referralsPaused) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.extraColors.subtleSurface)
                    .padding(horizontal = 12.dp, vertical = 12.dp)
                    .testTag("referrals_paused_banner"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.PauseCircle,
                    contentDescription = null,
                    tint = MaterialTheme.extraColors.muted,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = "Referrals paused for this shop.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
            }
            return@StampMateCard
        }

        // Referral Code box
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .border(
                    width = 1.dp,
                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.35f),
                    shape = RoundedCornerShape(14.dp),
                )
                .padding(horizontal = 16.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "YOUR REFERRAL CODE",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 1.2.sp),
                color = MaterialTheme.extraColors.muted,
            )
            Text(
                text = if (loading && !hasCode) "••••••" else code,
                style = MaterialTheme.typography.headlineSmall.copy(
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                ),
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.testTag("referral_code_text"),
            )
        }

        // Copy & Share buttons (48.dp touch targets)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            OutlinedButton(
                onClick = {
                    if (!hasCode) return@OutlinedButton
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                    clipboard?.setPrimaryClip(ClipData.newPlainText("StampMate referral code", code))
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    copiedNotice = true
                },
                enabled = hasCode,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, MaterialTheme.extraColors.border),
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ),
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 48.dp)
                    .testTag("copy_referral_code_button"),
            ) {
                Icon(
                    imageVector = if (copiedNotice) Icons.Filled.CheckCircle else Icons.Filled.ContentCopy,
                    contentDescription = "Copy referral code",
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = if (copiedNotice) "Copied" else "Copy",
                    modifier = Modifier.padding(start = 6.dp),
                    style = MaterialTheme.typography.labelLarge,
                )
            }

            StampMateButton(
                label = "Share",
                leadingIcon = Icons.Filled.Share,
                enabled = hasCode,
                onClick = {
                    val shareIntent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/plain"
                        putExtra(
                            Intent.EXTRA_TEXT,
                            buildReferralShareMessage(code, effectiveShopName),
                        )
                    }
                    context.startActivity(
                        Intent.createChooser(shareIntent, "Share your StampMate referral code")
                    )
                },
                modifier = Modifier.weight(1f),
                testTag = "share_referral_code_button",
            )
        }

        // Monthly cap progress indicator (x / 4 referral bonus stamps earned this month)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(MaterialTheme.extraColors.subtleSurface)
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CardGiftcard,
                    contentDescription = null,
                    tint = if (capReached) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp),
                )
                Text(
                    text = formatMonthlyReferralProgress(summary.monthlyRewardedCount, summary.monthlyCap),
                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("referral_monthly_progress_text"),
                )
            }
            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(RoundedCornerShape(50)),
                color = if (capReached) MaterialTheme.extraColors.warning else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.extraColors.border.copy(alpha = 0.5f),
                strokeCap = StrokeCap.Round,
            )
            Text(
                text = formatReferralSummaryLine(
                    pendingCount = summary.pendingCount,
                    rewardedCount = summary.rewardedCount,
                    cappedCount = summary.cappedCount,
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.extraColors.muted,
                modifier = Modifier.testTag("referral_summary_line"),
            )
        }

        // Friend code entry or locked status
        when {
            summary.hasAppliedCode -> {
                val status = summary.appliedStatus?.lowercase().orEmpty()
                val statusColor = when (status) {
                    "rewarded" -> MaterialTheme.extraColors.success
                    "capped" -> MaterialTheme.extraColors.muted
                    else -> MaterialTheme.extraColors.warning
                }
                val statusText = when (status) {
                    "rewarded" -> "Code ${summary.appliedCode.orEmpty()} completed! Your friend earned +1 referral bonus stamp after your first visit."
                    "capped" -> "Code ${summary.appliedCode.orEmpty()} applied, and your friend had already reached the 4/month referral bonus cap."
                    else -> "Code ${summary.appliedCode.orEmpty()} applied — your friend earns +1 bonus stamp once you complete your first approved stamp!"
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(statusColor.copy(alpha = 0.12f))
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = if (status == "rewarded") Icons.Filled.CheckCircle else Icons.Filled.Schedule,
                        contentDescription = null,
                        tint = statusColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = statusText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
            summary.hasCompletedFirstStamp -> {
                Text(
                    text = if (effectiveShopName != null) {
                        "You've already earned your first stamp at $effectiveShopName — share your code above to earn up to ${summary.monthlyCap} bonus stamps/month!"
                    } else {
                        "You've already earned your first stamp — share your code above to earn up to ${summary.monthlyCap} bonus stamps/month!"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.extraColors.muted,
                )
            }
            else -> {
                StampMateField(
                    label = if (effectiveShopName != null) {
                        "New at $effectiveShopName? Enter friend's code"
                    } else {
                        "Have a friend's referral code?"
                    },
                    value = friendCodeInput,
                    placeholder = "Enter 8-character code",
                    maxLength = 8,
                    onValueChange = { next ->
                        friendCodeInput = normalizeReferralCode(next).filter { it.isLetterOrDigit() }
                        if (error != null || message != null) onClearMessages()
                    },
                    error = localError,
                    testTag = "referral_code_input",
                )
                StampMateButton(
                    label = if (applying) "Applying..." else "Apply code",
                    enabled = !applying && friendCodeInput.isNotBlank() && localError == null,
                    secondary = true,
                    onClick = {
                        onApplyCode(normalizeReferralCode(friendCodeInput), effectiveShopId)
                    },
                    testTag = "apply_referral_code_button",
                )
            }
        }

        AnimatedVisibility(visible = message != null) {
            if (message != null) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.extraColors.success.copy(alpha = 0.14f))
                        .padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.success,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = message,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.extraColors.success,
                    )
                }
            }
        }

        AnimatedVisibility(visible = error != null) {
            if (error != null) {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

@Composable
fun ReferralBonusBanner(
    text: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.extraColors.success.copy(alpha = 0.14f))
            .border(
                width = 1.dp,
                color = MaterialTheme.extraColors.success.copy(alpha = 0.4f),
                shape = RoundedCornerShape(14.dp),
            )
            .padding(horizontal = 14.dp, vertical = 12.dp)
            .testTag("referral_bonus_banner"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = Icons.Filled.CardGiftcard,
            contentDescription = null,
            tint = MaterialTheme.extraColors.success,
            modifier = Modifier.size(22.dp),
        )
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.SemiBold),
            color = MaterialTheme.colorScheme.onSurface,
        )
    }
}
