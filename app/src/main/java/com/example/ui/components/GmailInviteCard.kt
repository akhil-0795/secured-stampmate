package com.example.ui.components

import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MailOutline
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.extraColors

private const val GMAIL_PACKAGE = "com.google.android.gm"

@Composable
fun GmailInviteCard(
    referralCode: String? = null,
    shopName: String? = null,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val subject = stringResource(R.string.gmail_invite_subject)
    val baseBody = stringResource(R.string.gmail_invite_body)
    val unavailableMessage = stringResource(R.string.gmail_unavailable_message)
    var feedbackMessage by rememberSaveable { mutableStateOf<String?>(null) }

    val fullBody = buildString {
        append(baseBody)
        val cleanShop = shopName?.trim().orEmpty()
        if (cleanShop.isNotEmpty()) {
            append("\n\nShop: $cleanShop")
        }
        val cleanCode = referralCode?.trim().orEmpty()
        if (cleanCode.isNotEmpty()) {
            append("\nUse my referral code: $cleanCode")
        }
    }

    StampMateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Filled.MailOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(22.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = stringResource(R.string.gmail_card_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = stringResource(R.string.gmail_card_subtitle),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
            }
        }

        StampMateButton(
            label = stringResource(R.string.gmail_invite_button),
            leadingIcon = Icons.Filled.MailOutline,
            secondary = true,
            onClick = {
                feedbackMessage = null
                val gmailIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, fullBody)
                    setPackage(GMAIL_PACKAGE)
                }
                val fallbackIntent = Intent(Intent.ACTION_SENDTO).apply {
                    data = Uri.parse("mailto:")
                    putExtra(Intent.EXTRA_SUBJECT, subject)
                    putExtra(Intent.EXTRA_TEXT, fullBody)
                }
                try {
                    context.startActivity(gmailIntent)
                } catch (_: ActivityNotFoundException) {
                    try {
                        context.startActivity(
                            Intent.createChooser(fallbackIntent, subject)
                        )
                    } catch (_: ActivityNotFoundException) {
                        feedbackMessage = unavailableMessage
                    }
                }
            },
            testTag = "share_via_gmail_button",
        )

        feedbackMessage?.let { msg ->
            Text(
                text = msg,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}
