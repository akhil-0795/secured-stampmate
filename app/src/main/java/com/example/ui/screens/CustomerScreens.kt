package com.example.ui.screens

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CardMembership
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.example.R
import com.example.data.UserSession
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StampCard
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle

@Composable
fun CustomerCardsScreen(modifier: Modifier = Modifier) {
    var showDemo by rememberSaveable { mutableStateOf(false) }
    var stamps by rememberSaveable { mutableIntStateOf(0) }

    StampMateScreen(modifier = modifier) {
        EmptyStateCard(
            icon = Icons.Filled.CardMembership,
            title = stringResource(R.string.cards_empty_title),
            message = stringResource(R.string.cards_empty_message),
        )
        StampMateButton(
            label = stringResource(
                if (showDemo) R.string.cards_hide_example else R.string.cards_show_example
            ),
            secondary = true,
            onClick = { showDemo = !showDemo },
            testTag = "toggle_example_card_button",
        )
        if (showDemo) {
            StampMateBody(text = stringResource(R.string.cards_example_note), muted = true)
            StampCard(
                shopName = stringResource(R.string.cards_example_shop),
                rewardName = stringResource(R.string.cards_example_reward),
                stamps = stamps,
                threshold = 4,
            )
            StampMateButton(
                label = stringResource(
                    if (stamps == 4) R.string.cards_reset_example else R.string.cards_add_example_stamp
                ),
                onClick = { stamps = if (stamps == 4) 0 else stamps + 1 },
                testTag = "add_example_stamp_button",
            )
        }
    }
}

@Composable
fun CustomerDiscoverScreen(modifier: Modifier = Modifier) {
    StampMateScreen(modifier = modifier) {
        EmptyStateCard(
            icon = Icons.Filled.Storefront,
            title = stringResource(R.string.shops_empty_title),
            message = stringResource(R.string.shops_empty_message),
        )
    }
}

@Composable
fun CustomerHistoryScreen(modifier: Modifier = Modifier) {
    StampMateScreen(modifier = modifier) {
        EmptyStateCard(
            icon = Icons.Filled.Schedule,
            title = stringResource(R.string.history_empty_title),
            message = stringResource(R.string.history_empty_message),
        )
    }
}

@Composable
fun CustomerProfileScreen(
    session: UserSession?,
    onLeavePreview: () -> Unit,
    onSignOut: () -> Unit,
    modifier: Modifier = Modifier,
) {
    StampMateScreen(modifier = modifier) {
        if (session == null) {
            StampMateCard {
                StampMateBody(text = stringResource(R.string.customer_preview_note))
            }
            StampMateButton(
                label = stringResource(R.string.leave_preview),
                secondary = true,
                onClick = onLeavePreview,
                testTag = "customer_leave_preview_button",
            )
        } else {
            StampMateTitle(text = stringResource(R.string.tab_profile))
            StampMateCard {
                StampMateBody(text = stringResource(R.string.signed_in_as), muted = true)
                StampMateBody(text = session.email)
            }
            StampMateButton(
                label = stringResource(R.string.sign_out),
                secondary = true,
                onClick = onSignOut,
                testTag = "customer_sign_out_button",
            )
        }
    }
}
