package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardGiftcard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StatusPill
import com.example.ui.theme.extraColors

@Composable
fun WelcomeScreen(
    onOpenAuth: (Role, AuthMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    var selectedRole by rememberSaveable { mutableStateOf(Role.CUSTOMER) }
    val isOwner = selectedRole == Role.OWNER

    StampMateScreen(modifier = modifier) {
        Spacer(modifier = Modifier.height(12.dp))

        // Hero brand header with the official Terracotta Stamp logo
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(26.dp),
                shadowElevation = 6.dp,
                border = BorderStroke(1.5.dp, MaterialTheme.extraColors.border),
                modifier = Modifier.size(92.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.logo_terracotta_monogram_1798707148755),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(92.dp),
                )
            }

            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.displaySmall,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                StampMateBody(
                    text = stringResource(R.string.welcome_subtitle),
                    muted = true,
                    center = true,
                )
            }

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                StatusPill(
                    text = "Scan QR",
                    icon = Icons.Filled.QrCodeScanner,
                    containerColor = MaterialTheme.extraColors.subtleSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
                StatusPill(
                    text = "Collect",
                    icon = Icons.Filled.Verified,
                    containerColor = MaterialTheme.extraColors.subtleSurface,
                    contentColor = MaterialTheme.colorScheme.onSurface,
                )
                StatusPill(
                    text = "Rewards",
                    icon = Icons.Filled.CardGiftcard,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
            }
        }

        Spacer(modifier = Modifier.height(6.dp))

        // Clean role switcher card
        StampMateCard {
            Text(
                text = "Continue as",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.extraColors.muted,
            )

            Surface(
                shape = RoundedCornerShape(14.dp),
                color = MaterialTheme.extraColors.subtleSurface,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    RoleSegmentButton(
                        label = "Customer",
                        icon = Icons.Filled.Person,
                        selected = !isOwner,
                        onClick = { selectedRole = Role.CUSTOMER },
                        testTag = "role_segment_customer",
                        modifier = Modifier.weight(1f),
                    )
                    RoleSegmentButton(
                        label = "Shop owner",
                        icon = Icons.Filled.Storefront,
                        selected = isOwner,
                        onClick = { selectedRole = Role.OWNER },
                        testTag = "role_segment_owner",
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(
                    text = if (isOwner) {
                        "Run your loyalty programme"
                    } else {
                        "Your digital stamp wallet"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                StampMateBody(
                    text = stringResource(
                        if (isOwner) R.string.role_owner_prompt else R.string.role_customer_prompt
                    ),
                    muted = true,
                )
            }

            Spacer(modifier = Modifier.height(2.dp))

            StampMateButton(
                label = stringResource(
                    if (isOwner) R.string.owner_login else R.string.customer_login
                ),
                onClick = { onOpenAuth(selectedRole, AuthMode.LOGIN) },
                testTag = if (isOwner) "owner_login_button" else "customer_login_button",
            )

            StampMateButton(
                label = stringResource(
                    if (isOwner) R.string.owner_register else R.string.customer_register
                ),
                secondary = true,
                onClick = { onOpenAuth(selectedRole, AuthMode.REGISTER) },
                testTag = if (isOwner) "owner_register_button" else "customer_register_button",
            )
        }

        Text(
            text = "Paperless loyalty stamps for local shops and regulars.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.extraColors.muted,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
        )
    }
}

@Composable
private fun RoleSegmentButton(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier,
) {
    val bg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.surface else Color.Transparent,
        animationSpec = tween(durationMillis = 180),
        label = "role_segment_bg",
    )
    val contentColor by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.extraColors.muted,
        animationSpec = tween(durationMillis = 180),
        label = "role_segment_fg",
    )

    Surface(
        shape = RoundedCornerShape(11.dp),
        color = bg,
        shadowElevation = if (selected) 2.dp else 0.dp,
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(11.dp))
            .clickable(onClick = onClick)
            .testTag(testTag),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = contentColor,
                modifier = Modifier.size(18.dp),
            )
            Spacer(modifier = Modifier.size(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge.copy(
                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                ),
                color = contentColor,
                maxLines = 1,
            )
        }
    }
}
