package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Badge
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.ShopStaffMember
import com.example.domain.isValidCashierEmail
import com.example.ui.theme.extraColors

@Composable
fun StaffManagementSection(
    staffMembers: List<ShopStaffMember>,
    saving: Boolean,
    onAddCashier: (String, String?) -> Unit,
    onToggleCashier: (String, Boolean) -> Unit,
    onRemoveCashier: (String) -> Unit,
    onOpenHelp: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    var emailInput by rememberSaveable { mutableStateOf("") }
    var displayNameInput by rememberSaveable { mutableStateOf("") }
    var removeTargetUserId by rememberSaveable { mutableStateOf<String?>(null) }

    val emailTrimmed = emailInput.trim()
    val emailValid = emailTrimmed.isNotEmpty() && isValidCashierEmail(emailTrimmed)
    val removeTarget = removeTargetUserId?.let { id -> staffMembers.firstOrNull { it.userId == id } }

    StampMateCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.Badge,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
            )
            Text(
                text = "Staff & Cashiers",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f),
            )
            if (onOpenHelp != null) {
                IconButton(
                    onClick = onOpenHelp,
                    modifier = Modifier.testTag("staff_help_button"),
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.HelpOutline,
                        contentDescription = "Cashier permissions help",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
        StampMateBody(
            text = "Add helpers by their StampMate email (requests & QR only).",
            muted = true,
        )

        StampMateField(
            label = "Cashier email address",
            value = emailInput,
            onValueChange = { emailInput = it },
            placeholder = "cashier@example.com",
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
            error = if (emailTrimmed.isEmpty() || emailValid) null else "Enter a valid email address.",
            testTag = "cashier_email_input",
        )
        StampMateField(
            label = "Display name / shift (optional)",
            value = displayNameInput,
            onValueChange = { displayNameInput = it },
            placeholder = "e.g. Morning counter",
            maxLength = 60,
            testTag = "cashier_display_name_input",
        )
        StampMateButton(
            label = if (saving) "Adding..." else "Add cashier",
            enabled = !saving && emailValid,
            onClick = {
                onAddCashier(emailTrimmed, displayNameInput.trim().ifEmpty { null })
                emailInput = ""
                displayNameInput = ""
            },
            testTag = "add_cashier_button",
        )

        if (staffMembers.isEmpty()) {
            StampMateBody(
                text = "No cashiers added yet.",
                muted = true,
            )
        } else {
            staffMembers.forEach { member ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    MonogramAvatar(
                        name = member.labelName,
                        size = 40.dp,
                        containerColor = if (member.isActive) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.extraColors.muted
                        },
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = member.labelName,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (member.email.isNotBlank()) {
                            Text(
                                text = member.email,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.extraColors.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            text = if (member.isActive) "Active · Requests only" else "Paused · Access revoked",
                            style = MaterialTheme.typography.labelSmall,
                            color = if (member.isActive) {
                                MaterialTheme.extraColors.success
                            } else {
                                MaterialTheme.extraColors.muted
                            },
                        )
                    }
                    Switch(
                        checked = member.isActive,
                        enabled = !saving,
                        onCheckedChange = { checked -> onToggleCashier(member.userId, checked) },
                        modifier = Modifier
                            .semantics {
                                contentDescription = if (member.isActive) {
                                    "Pause cashier ${member.labelName}"
                                } else {
                                    "Activate cashier ${member.labelName}"
                                }
                            }
                            .testTag("cashier_toggle_${member.userId}"),
                    )
                    IconButton(
                        enabled = !saving,
                        onClick = { removeTargetUserId = member.userId },
                        modifier = Modifier.testTag("remove_cashier_${member.userId}"),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.DeleteOutline,
                            contentDescription = "Remove cashier ${member.labelName}",
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            }
        }
    }

    if (removeTarget != null) {
        AlertDialog(
            onDismissRequest = { removeTargetUserId = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = {
                Text(
                    text = "Remove ${removeTarget.labelName}?",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            },
            text = {
                Text(
                    text = "They will immediately lose cashier access for your shop and won't be able to view or approve requests.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.extraColors.muted,
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val uid = removeTarget.userId
                        removeTargetUserId = null
                        onRemoveCashier(uid)
                    },
                    modifier = Modifier.testTag("confirm_remove_cashier_button"),
                ) {
                    Text(
                        text = "Remove",
                        color = MaterialTheme.colorScheme.error,
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { removeTargetUserId = null }) {
                    Text("Cancel", color = MaterialTheme.colorScheme.primary)
                }
            },
        )
    }
}
