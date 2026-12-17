package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Send
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Draw
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.crypto.SigningKeypair
import com.example.domain.AuditChainEngine
import com.example.domain.AuditRecord
import com.example.ui.CopperUiState
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun SignRecordScreen(
    state: CopperUiState,
    onSignAndQueue: (SigningKeypair, String, String, Int) -> Unit,
    onRemovePending: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val identities = state.identities
    var selectedSignerId by remember { mutableStateOf(identities.firstOrNull()?.keyId.orEmpty()) }
    var targetKeyId by remember {
        mutableStateOf(identities.getOrNull(1)?.keyId ?: identities.firstOrNull()?.keyId.orEmpty())
    }
    var label by remember { mutableStateOf("Artifact Checksum Verified") }
    var weightText by remember { mutableStateOf("1") }

    LaunchedEffect(identities) {
        if (identities.none { it.keyId == selectedSignerId }) {
            selectedSignerId = identities.firstOrNull()?.keyId.orEmpty()
        }
        if (targetKeyId.isBlank() && identities.isNotEmpty()) {
            targetKeyId = identities.getOrNull(1)?.keyId ?: identities.first().keyId
        }
    }

    val selectedSigner = identities.firstOrNull { it.keyId == selectedSignerId }
    val parsedWeight = weightText.toIntOrNull()?.takeIf { it > 0 } ?: 1

    val previewCanonical by remember(selectedSigner, targetKeyId, label, parsedWeight) {
        derivedStateOf {
            AuditChainEngine.canonicalRecordPayload(
                signerKeyId = selectedSigner?.keyId ?: "<none>",
                targetKeyId = targetKeyId.ifBlank { "<target>" },
                label = label.ifBlank { "<label>" },
                sequenceWeight = parsedWeight,
                timestampMillis = 0L,
            )
        }
    }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Sign Audit Record",
                    style = MaterialTheme.typography.headlineMedium,
                )
                Text(
                    text = "Create an Ed25519-signed attestation and queue it for the next sealed block.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "Signer Identity (Ed25519)",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (identities.isEmpty()) {
                            Text(
                                text = "Create a signing keypair in the Keys tab first.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.error,
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                identities.forEach { keypair ->
                                    FilterChip(
                                        selected = keypair.keyId == selectedSignerId,
                                        onClick = { selectedSignerId = keypair.keyId },
                                        label = { Text(keypair.alias) },
                                    )
                                }
                            }
                        }

                        Text(
                            text = "Quick Target Identity",
                            style = MaterialTheme.typography.labelLarge,
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            identities.forEach { keypair ->
                                FilterChip(
                                    selected = targetKeyId == keypair.keyId,
                                    onClick = { targetKeyId = keypair.keyId },
                                    label = { Text(keypair.alias) },
                                )
                            }
                        }

                        OutlinedTextField(
                            value = targetKeyId,
                            onValueChange = { targetKeyId = it },
                            label = { Text("Target Key ID (SHA-256 fingerprint)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("target_key_input"),
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            OutlinedTextField(
                                value = label,
                                onValueChange = { label = it },
                                label = { Text("Audit Event / Label") },
                                singleLine = true,
                                modifier = Modifier
                                    .weight(2f)
                                    .testTag("record_label_input"),
                            )
                            OutlinedTextField(
                                value = weightText,
                                onValueChange = { weightText = it.filter { ch -> ch.isDigit() } },
                                label = { Text("Weight") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("record_weight_input"),
                            )
                        }

                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    text = "Canonical JSON Signing Payload",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = previewCanonical,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 4,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Button(
                            onClick = {
                                if (selectedSigner != null) {
                                    onSignAndQueue(selectedSigner, targetKeyId, label, parsedWeight)
                                }
                            },
                            enabled = selectedSigner != null && label.isNotBlank() && targetKeyId.isNotBlank(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("sign_record_button"),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.Send,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(R.string.action_sign_record))
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Pending Queue (${state.pendingRecords.size})",
                    style = MaterialTheme.typography.headlineSmall,
                )
            }

            if (state.pendingRecords.isEmpty()) {
                item {
                    Surface(
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Draw,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(32.dp),
                            )
                            Text(
                                text = "Queue is empty",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "Signed records wait here until you seal the next block on the Ledger tab.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            } else {
                items(
                    items = state.pendingRecords,
                    key = { it.recordId },
                ) { record ->
                    PendingRecordCard(
                        record = record,
                        onDelete = { onRemovePending(record.recordId) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PendingRecordCard(
    record: AuditRecord,
    onDelete: () -> Unit,
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Icon(
                imageVector = Icons.Rounded.Verified,
                contentDescription = "Verified Ed25519 signature",
                tint = MaterialTheme.colorScheme.secondary,
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = "${record.label} · wt ${record.sequenceWeight}",
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = "ID: ${record.recordId.take(20)}...",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "From ${record.signerKeyId.take(10)}... -> ${record.targetKeyId.take(10)}...",
                    fontFamily = JetBrainsMonoFontFamily,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onDelete,
                modifier = Modifier.testTag("delete_pending_${record.recordId.take(8)}"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Remove pending record",
                )
            }
        }
    }
}
