package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.domain.buildCustomerQrUri
import com.example.domain.oneStampAwayMessage

/**
 * Standout "1 Stamp Away" reward nudge banner with a lightweight pulsing sparkle.
 * Only animates while actually mounted for a card that is exactly 1 stamp away.
 */
@Composable
fun OneStampAwayBanner(
    rewardTitle: String,
    modifier: Modifier = Modifier,
    lightSurface: Boolean = false,
) {
    val infiniteTransition = rememberInfiniteTransition(label = "one_stamp_away_banner")
    val sparkleScale by infiniteTransition.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 900, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "sparkle_scale",
    )

    val bgColor = if (lightSurface) Color(0xFFFFF3E0) else Color(0x2EFF9E44)
    val accentColor = if (lightSurface) Color(0xFFB45309) else Color(0xFFFFD166)
    val borderColor = if (lightSurface) Color(0xFFF59E0B) else Color(0x88FF9E44)

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("one_stamp_away_banner"),
        shape = RoundedCornerShape(14.dp),
        color = bgColor,
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.AutoAwesome,
                contentDescription = null,
                tint = accentColor,
                modifier = Modifier
                    .size(20.dp)
                    .scale(sparkleScale),
            )
            Text(
                text = oneStampAwayMessage(rewardTitle),
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                color = accentColor,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/**
 * Bright, high-contrast modal displaying the customer's opaque StampMate QR code
 * (stampmate://customer/<uuid>). Contains zero emails, phone numbers, or keys.
 */
@Composable
fun CustomerQrDialog(
    userId: String,
    highlightedRewardTitle: String? = null,
    highlightedShopName: String? = null,
    onDismiss: () -> Unit,
) {
    val payload = buildCustomerQrUri(userId)
    val shortMemberCode = userId.replace("-", "").takeLast(6).uppercase()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 24.dp)
                .testTag("customer_qr_dialog"),
            shape = RoundedCornerShape(26.dp),
            color = Color.White,
            shadowElevation = 10.dp,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Your StampMate QR",
                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                            color = Color(0xFF1A1412),
                        )
                        if (!highlightedShopName.isNullOrBlank()) {
                            Text(
                                text = highlightedShopName,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color(0xFF6B5E58),
                            )
                        }
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_customer_qr_dialog"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Close,
                            contentDescription = "Close QR code",
                            tint = Color(0xFF1A1412),
                        )
                    }
                }

                if (!highlightedRewardTitle.isNullOrBlank()) {
                    OneStampAwayBanner(
                        rewardTitle = highlightedRewardTitle,
                        lightSurface = true,
                    )
                }

                QrCodeImage(
                    content = payload,
                    contentDescription = "Your personal StampMate QR code for instant counter stamping",
                    size = 230.dp,
                )

                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xFFF3ECE8),
                ) {
                    Text(
                        text = "MEMBER ID • $shortMemberCode",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontWeight = FontWeight.Bold,
                            fontFeatureSettings = "tnum",
                        ),
                        color = Color(0xFF4A3D37),
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                    )
                }

                Text(
                    text = "Show this QR code to the shop owner or cashier for an instant, verified stamp. No personal info or email is stored in this code.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF6B5E58),
                    textAlign = TextAlign.Center,
                )

                StampMateButton(
                    label = "Done",
                    onClick = onDismiss,
                    testTag = "done_customer_qr_dialog",
                )
            }
        }
    }
}
