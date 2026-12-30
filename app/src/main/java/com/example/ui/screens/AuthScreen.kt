package com.example.ui.screens

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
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

    val actionLabel = stringResource(
        if (mode == AuthMode.REGISTER) R.string.auth_action_register else R.string.auth_action_login
    )

    StampMateScreen(modifier = modifier) {
        StampMateTitle(text = actionLabel)

        if (mode == AuthMode.REGISTER) {
            StampMateField(
                label = stringResource(R.string.auth_field_name),
                value = name,
                onValueChange = {
                    name = it
                    onClearFeedback()
                },
                error = state.errors.name,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words),
                testTag = "auth_name_input",
            )
        }

        StampMateField(
            label = stringResource(R.string.auth_field_email),
            value = email,
            onValueChange = {
                email = it
                onClearFeedback()
            },
            error = state.errors.email,
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Email,
                capitalization = KeyboardCapitalization.None,
            ),
            testTag = "auth_email_input",
        )

        StampMateField(
            label = stringResource(R.string.auth_field_password),
            value = password,
            onValueChange = {
                password = it
                onClearFeedback()
            },
            error = state.errors.password,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = KeyboardType.Password,
                capitalization = KeyboardCapitalization.None,
            ),
            testTag = "auth_password_input",
        )

        StampMateButton(
            label = if (state.loading) stringResource(R.string.auth_please_wait) else actionLabel,
            enabled = !state.loading,
            onClick = {
                onSubmit(AuthFields(name = name, email = email, password = password))
            },
            testTag = "auth_submit_button",
        )

        if (state.authError != null) {
            StampMateCard {
                StampMateBody(text = state.authError)
            }
        }

        if (state.statusMessage != null) {
            StampMateCard {
                StampMateBody(text = state.statusMessage)
            }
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
