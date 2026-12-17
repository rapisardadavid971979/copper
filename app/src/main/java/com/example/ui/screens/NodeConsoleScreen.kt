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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.domain.PeerNodeSummary
import com.example.ui.CopperUiState
import com.example.ui.theme.JetBrainsMonoFontFamily

@Composable
fun NodeConsoleScreen(
    state: CopperUiState,
    onRunCli: (String) -> Unit,
    onAddPeer: (String, String) -> Unit,
    onCheckPeer: (PeerNodeSummary) -> Unit,
    onDeletePeer: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var modeIndex by remember { mutableIntStateOf(0) }

    Box(
        modifier = modifier.fillMaxSize(),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 680.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                SegmentedButton(
                    selected = modeIndex == 0,
                    onClick = { modeIndex = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.Terminal, contentDescription = null) },
                ) {
                    Text("CLI Console")
                }
                SegmentedButton(
                    selected = modeIndex == 1,
                    onClick = { modeIndex = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.Dns, contentDescription = null) },
                ) {
                    Text("HTTP Peers")
                }
            }

            if (modeIndex == 0) {
                CliTerminalPane(
                    state = state,
                    onRunCli = onRunCli,
                    modifier = Modifier.weight(1f),
                )
            } else {
                PeerNodesPane(
                    state = state,
                    onAddPeer = onAddPeer,
                    onCheckPeer = onCheckPeer,
                    onDeletePeer = onDeletePeer,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun CliTerminalPane(
    state: CopperUiState,
    onRunCli: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var commandText by remember { mutableStateOf("") }
    val quickCommands = remember {
        listOf("status", "keys", "keygen AuditNode", "verify", "inspect 0", "seal")
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            quickCommands.forEach { preset ->
                SuggestionChip(
                    onClick = { onRunCli(preset) },
                    label = {
                        Text(
                            text = preset,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    },
                )
            }
        }

        Surface(
            color = Color(0xFF0D1015),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
        ) {
            LazyColumn(
                contentPadding = PaddingValues(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                items(
                    items = state.cliLogs,
                    key = { it.id },
                ) { entry ->
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(
                            text = "$ copper ${entry.command}",
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color(0xFFE58C60),
                        )
                        Text(
                            text = entry.output,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (entry.isError) Color(0xFFFF6B6B) else Color(0xFFDDE3EC),
                        )
                    }
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            OutlinedTextField(
                value = commandText,
                onValueChange = { commandText = it },
                label = { Text("Enter CLI command (e.g. status)") },
                singleLine = true,
                modifier = Modifier
                    .weight(1f)
                    .testTag("cli_command_input"),
            )
            Button(
                onClick = {
                    onRunCli(commandText)
                    commandText = ""
                },
                enabled = commandText.isNotBlank(),
                modifier = Modifier.testTag("cli_run_button"),
            ) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(stringResource(R.string.action_run_cli))
            }
        }
    }
}

@Composable
private fun PeerNodesPane(
    state: CopperUiState,
    onAddPeer: (String, String) -> Unit,
    onCheckPeer: (PeerNodeSummary) -> Unit,
    onDeletePeer: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    var peerUrl by remember { mutableStateOf("") }
    var peerLabel by remember { mutableStateOf("") }

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Text(
                        text = "Inspect Flask Node (/status, /chain)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    OutlinedTextField(
                        value = peerUrl,
                        onValueChange = { peerUrl = it },
                        label = { Text("Node URL (e.g. http://10.0.2.2:5000)") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("peer_url_input"),
                    )
                    OutlinedTextField(
                        value = peerLabel,
                        onValueChange = { peerLabel = it },
                        label = { Text("Display Label (optional)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            onAddPeer(peerUrl, peerLabel)
                            peerUrl = ""
                            peerLabel = ""
                        },
                        enabled = peerUrl.isNotBlank(),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("add_peer_button"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.action_add_peer))
                    }
                }
            }
        }

        items(
            items = state.peers,
            key = { it.id },
        ) { peer ->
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
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(3.dp),
                    ) {
                        Text(text = peer.label, style = MaterialTheme.typography.titleMedium)
                        Text(
                            text = peer.url,
                            fontFamily = JetBrainsMonoFontFamily,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Text(
                            text = peer.lastStatusText,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (peer.isReachable) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                        )
                    }
                    OutlinedButton(
                        onClick = { onCheckPeer(peer) },
                        modifier = Modifier.testTag("check_peer_${peer.id}"),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Refresh,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Spacer(Modifier.width(4.dp))
                        Text("Check")
                    }
                    IconButton(onClick = { onDeletePeer(peer.id) }) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Remove peer",
                        )
                    }
                }
            }
        }
    }
}
