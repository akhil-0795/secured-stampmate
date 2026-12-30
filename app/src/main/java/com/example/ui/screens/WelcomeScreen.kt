package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.WorkspacePremium
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle

@Composable
fun WelcomeScreen(
    onOpenAuth: (Role, AuthMode) -> Unit,
    modifier: Modifier = Modifier,
) {
    StampMateScreen(modifier = modifier) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.WorkspacePremium,
                contentDescription = stringResource(R.string.cd_app_logo),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(72.dp),
            )
            StampMateTitle(text = stringResource(R.string.app_name))
            StampMateBody(
                text = stringResource(R.string.welcome_subtitle),
                muted = true,
                center = true,
            )
        }

        StampMateCard {
            StampMateBody(text = stringResource(R.string.role_customer_prompt))
            StampMateButton(
                label = stringResource(R.string.customer_login),
                onClick = { onOpenAuth(Role.CUSTOMER, AuthMode.LOGIN) },
                testTag = "customer_login_button",
            )
            StampMateButton(
                label = stringResource(R.string.customer_register),
                secondary = true,
                onClick = { onOpenAuth(Role.CUSTOMER, AuthMode.REGISTER) },
                testTag = "customer_register_button",
            )
        }

        StampMateCard {
            StampMateBody(text = stringResource(R.string.role_owner_prompt))
            StampMateButton(
                label = stringResource(R.string.owner_login),
                onClick = { onOpenAuth(Role.OWNER, AuthMode.LOGIN) },
                testTag = "owner_login_button",
            )
            StampMateButton(
                label = stringResource(R.string.owner_register),
                secondary = true,
                onClick = { onOpenAuth(Role.OWNER, AuthMode.REGISTER) },
                testTag = "owner_register_button",
            )
        }
    }
}
