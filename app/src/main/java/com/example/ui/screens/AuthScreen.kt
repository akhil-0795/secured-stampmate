package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.AuthFields
import com.example.domain.AuthMode
import com.example.domain.Role
import com.example.ui.AuthUiState
import com.example.ui.components.StampMateBody
import com.example.ui.components.StampMateButton
import com.example.ui.components.StampMateCard
import com.example.ui.components.StampMateField
import com.example.ui.components.StampMateScreen
import com.example.ui.components.StampMateTitle
import com.example.ui.components.StatusPill
import com.example.ui.theme.extraColors

@Composable
fun AuthScreen(
    role: Role,
    mode: AuthMode,
    state: AuthUiState,
    onSubmit: (AuthFields) -> Unit,
    onClearFeedback: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var name by rememberSaveable(role, mode) { mutableStateOf("") }
    var email by rememberSaveable(role, mode) { mutableStateOf("") }
    var password by rememberSaveable(role, mode) { mutableStateOf("") }
    var passwordVisible by rememberSaveable(role, mode) { mutableStateOf(false) }

    val actionLabel = stringResource(
        if (mode == AuthMode.REGISTER) R.string.auth_action_register else R.string.auth_action_login
    )
    val isOwner = role == Role.OWNER

    StampMateScreen(modifier = modifier) {
        // Brand + role header
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(16.dp),
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, MaterialTheme.extraColors.border),
                modifier = Modifier.size(54.dp),
            ) {
                Image(
                    painter = painterResource(R.drawable.img_stampmate_logo_1798890797892),
                    contentDescription = stringResource(R.string.cd_app_logo),
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(54.dp),
                )
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                StatusPill(
                    text = if (isOwner) "Business Owner" else "Customer",
                    icon = if (isOwner) Icons.Filled.Storefront else Icons.Filled.Person,
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.primary,
                )
                StampMateTitle(text = actionLabel)
            }
        }

        StampMateCard {
            if (mode == AuthMode.REGISTER) {
                StampMateField(
                    label = stringResource(R.string.auth_field_name),
                    value = name,
                    placeholder = "Your full name",
                    onValueChange = {
                        name = it
                        onClearFeedback()
                    },
                    error = state.errors.name,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Filled.Person,
                            contentDescription = null,
                            tint = MaterialTheme.extraColors.muted,
                        )
                    },
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                    testTag = "auth_name_input",
                )
            }

            StampMateField(
                label = stringResource(R.string.auth_field_email),
                value = email,
                placeholder = stringResource(R.string.auth_email_placeholder),
                onValueChange = {
                    email = it
                    onClearFeedback()
                },
                error = state.errors.email,
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Email,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.muted,
                    )
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Email,
                    capitalization = KeyboardCapitalization.None,
                ),
                testTag = "auth_email_input",
            )

            StampMateField(
                label = stringResource(R.string.auth_field_password),
                value = password,
                placeholder = if (mode == AuthMode.REGISTER) "Minimum 6 characters" else "Enter your password",
                onValueChange = {
                    password = it
                    onClearFeedback()
                },
                error = state.errors.password,
                visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Filled.Lock,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.muted,
                    )
                },
                trailingIcon = {
                    IconButton(
                        onClick = { passwordVisible = !passwordVisible },
                        modifier = Modifier.testTag("auth_password_visibility_toggle"),
                    ) {
                        Icon(
                            imageVector = if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                            contentDescription = stringResource(
                                if (passwordVisible) R.string.cd_hide_password else R.string.cd_show_password
                            ),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Password,
                    capitalization = KeyboardCapitalization.None,
                ),
                testTag = "auth_password_input",
            )

            StampMateButton(
                label = if (state.loading) stringResource(R.string.auth_please_wait) else actionLabel,
                enabled = !state.loading,
                loading = state.loading,
                onClick = {
                    onSubmit(AuthFields(name = name, email = email, password = password))
                },
                testTag = "auth_submit_button",
            )
        }

        if (state.authError != null) {
            StampMateCard(
                containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.08f),
                borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.35f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.ErrorOutline,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.error,
                    )
                    Text(
                        text = state.authError,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        if (state.statusMessage != null) {
            StampMateCard(
                containerColor = MaterialTheme.extraColors.success.copy(alpha = 0.10f),
                borderColor = MaterialTheme.extraColors.success.copy(alpha = 0.35f),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.CheckCircle,
                        contentDescription = null,
                        tint = MaterialTheme.extraColors.success,
                    )
                    Text(
                        text = state.statusMessage,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.extraColors.success,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.extraColors.border)
            Text(
                text = "OR",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.extraColors.muted,
            )
            HorizontalDivider(modifier = Modifier.weight(1f), color = MaterialTheme.extraColors.border)
        }

        StampMateBody(
            text = stringResource(R.string.auth_preview_prompt),
            muted = true,
            center = true,
        )

        StampMateButton(
            label = stringResource(R.string.auth_preview_button),
            secondary = true,
            onClick = onPreview,
            testTag = "auth_preview_button",
        )
    }
}
