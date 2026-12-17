package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.crypto.SigningKeypair
import com.example.data.local.CopperDatabase
import com.example.data.repository.LedgerRepository
import com.example.domain.AuditBlock
import com.example.domain.AuditChainEngine
import com.example.domain.AuditRecord
import com.example.domain.ChainVerificationReport
import com.example.domain.CliLogEntry
import com.example.domain.PeerNodeSummary
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class CopperUiState(
    val blocks: List<AuditBlock> = emptyList(),
    val pendingRecords: List<AuditRecord> = emptyList(),
    val identities: List<SigningKeypair> = emptyList(),
    val peers: List<PeerNodeSummary> = emptyList(),
    val verificationReport: ChainVerificationReport = ChainVerificationReport(
        isValid = true,
        brokenAtIndex = null,
        reason = null,
        blockValidity = emptyMap(),
    ),
    val canRestoreTamperedChain: Boolean = false,
    val selectedBlock: AuditBlock? = null,
    val cliLogs: List<CliLogEntry> = listOf(
        CliLogEntry(
            id = 1L,
            command = "help",
            output = "Copper Chain CLI ready. Commands: status, keygen <alias>, keys, sign <signer> <target> <label> [weight], seal [tag], verify, inspect <idx>, tamper <idx>, restore, clear",
        ),
    ),
    val snackbarMessage: String? = null,
    val isBusy: Boolean = false,
)

class CopperChainViewModel(application: Application) : AndroidViewModel(application) {
    private val repository: LedgerRepository by lazy {
        val db = CopperDatabase.getInstance(application)
        LedgerRepository(db.ledgerDao())
    }

    private val verificationFlow = MutableStateFlow(
        ChainVerificationReport(true, null, null, emptyMap()),
    )
    private val selectedBlockFlow = MutableStateFlow<AuditBlock?>(null)
    private val cliLogsFlow = MutableStateFlow(CopperUiState().cliLogs)
    private val snackbarFlow = MutableStateFlow<String?>(null)
    private val busyFlow = MutableStateFlow(false)
    private var cliCounter = 2L

    private val auxFlow = combine(
        verificationFlow,
        selectedBlockFlow,
        cliLogsFlow,
        snackbarFlow,
        busyFlow,
    ) { report, selected, logs, snackbar, busy ->
        AuxUiBundle(report, selected, logs, snackbar, busy)
    }

    val uiState: StateFlow<CopperUiState> = combine(
        repository.blocks,
        repository.pendingRecords,
        repository.identities,
        repository.peers,
        auxFlow,
    ) { blocks, pending, identities, peers, aux ->
        val latestReport = if (blocks.isEmpty()) {
            aux.report
        } else {
            AuditChainEngine.validateChain(blocks)
        }
        CopperUiState(
            blocks = blocks,
            pendingRecords = pending,
            identities = identities,
            peers = peers,
            verificationReport = latestReport,
            canRestoreTamperedChain = repository.hasBackupForRestore(),
            selectedBlock = aux.selectedBlock,
            cliLogs = aux.logs,
            snackbarMessage = aux.snackbar,
            isBusy = aux.busy,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = CopperUiState(),
    )

    init {
        viewModelScope.launch {
            repository.ensureInitialized()
            verificationFlow.value = repository.verifyCurrentChain()
        }
    }

    fun consumeSnackbar() {
        snackbarFlow.value = null
    }

    fun selectBlock(block: AuditBlock?) {
        selectedBlockFlow.value = block
    }

    fun verifyChain() {
        viewModelScope.launch {
            val report = repository.verifyCurrentChain()
            verificationFlow.value = report
            snackbarFlow.value = if (report.isValid) {
                "All blocks and Ed25519 signatures verified"
            } else {
                report.reason ?: "Tamper detected"
            }
        }
    }

    fun sealPendingBlock(sealTag: String = "") {
        viewModelScope.launch {
            runCatching {
                busyFlow.value = true
                repository.sealPendingBlock(sealTag)
            }.onSuccess { block ->
                verificationFlow.value = repository.verifyCurrentChain()
                snackbarFlow.value = "Sealed Block #${block.index} (${block.records.size} records)"
            }.onFailure { err ->
                snackbarFlow.value = err.message ?: "Failed to seal block"
            }
            busyFlow.value = false
        }
    }

    fun simulateTamperOnLatest() {
        viewModelScope.launch {
            val blocks = repository.getChainSnapshotOnce()
            val targetIdx = if (blocks.size > 1) blocks.lastIndex else 0
            val report = repository.simulateTamperAt(targetIdx)
            verificationFlow.value = report
            snackbarFlow.value = "Simulated payload edit on Block #$targetIdx — hash mismatch detected"
        }
    }

    fun restoreChain() {
        viewModelScope.launch {
            val restored = repository.restoreValidChain()
            verificationFlow.value = repository.verifyCurrentChain()
            snackbarFlow.value = if (restored) {
                "Restored valid ledger snapshot"
            } else {
                "No tamper snapshot to restore"
            }
        }
    }

    fun createIdentity(alias: String) {
        viewModelScope.launch {
            runCatching {
                repository.createIdentity(alias)
            }.onSuccess { created ->
                snackbarFlow.value = "Generated Ed25519 key '${created.alias}'"
            }.onFailure { err ->
                snackbarFlow.value = err.message ?: "Could not generate keypair"
            }
        }
    }

    fun importIdentity(seedHex: String, alias: String) {
        viewModelScope.launch {
            runCatching {
                repository.importIdentity(seedHex, alias)
            }.onSuccess { imported ->
                snackbarFlow.value = "Imported key '${imported.alias}'"
            }.onFailure { err ->
                snackbarFlow.value = err.message ?: "Invalid 64-char hex seed"
            }
        }
    }

    fun deleteIdentity(keyId: String) {
        viewModelScope.launch {
            repository.deleteIdentity(keyId)
            snackbarFlow.value = "Removed signing identity"
        }
    }

    fun signAndQueueRecord(
        signer: SigningKeypair,
        targetKeyId: String,
        label: String,
        sequenceWeight: Int,
    ) {
        viewModelScope.launch {
            runCatching {
                repository.signAndQueueRecord(signer, targetKeyId, label, sequenceWeight)
            }.onSuccess { rec ->
                snackbarFlow.value = "Signed & queued record ${rec.recordId.take(10)}..."
            }.onFailure { err ->
                snackbarFlow.value = err.message ?: "Failed to sign record"
            }
        }
    }

    fun removePendingRecord(recordId: String) {
        viewModelScope.launch {
            repository.removePendingRecord(recordId)
            snackbarFlow.value = "Removed pending record"
        }
    }

    fun addPeer(url: String, label: String) {
        viewModelScope.launch {
            runCatching {
                repository.addPeer(url, label)
            }.onSuccess {
                snackbarFlow.value = "Added peer node"
            }.onFailure { err ->
                snackbarFlow.value = err.message ?: "Invalid peer URL"
            }
        }
    }

    fun checkPeer(peer: PeerNodeSummary) {
        viewModelScope.launch {
            busyFlow.value = true
            val res = repository.checkPeer(peer)
            busyFlow.value = false
            snackbarFlow.value = res.fold(
                onSuccess = { summary -> "Peer OK: $summary" },
                onFailure = { err -> "Peer unreachable: ${err.message ?: "timeout"}" },
            )
        }
    }

    fun deletePeer(id: Long) {
        viewModelScope.launch {
            repository.deletePeer(id)
            snackbarFlow.value = "Peer removed"
        }
    }

    fun runCliCommand(rawCommand: String) {
        val trimmed = rawCommand.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            val tokens = tokenizeCommand(trimmed)
            val cmd = tokens.firstOrNull()?.lowercase().orEmpty()
            var isError = false
            val output = when (cmd) {
                "clear" -> {
                    cliLogsFlow.value = emptyList()
                    return@launch
                }
                "help" -> """
                    Available CLI commands:
                      status                         Show chain height, queue, and integrity
                      keygen [alias]                 Generate a new Ed25519 signing identity
                      keys                           List saved Ed25519 identities
                      sign <from> <to> <label> [wt]  Sign & queue an audit record
                      seal [tag]                     Seal pending records into a new block
                      verify                         Run full SHA-256 & Ed25519 chain audit
                      inspect <index>                Print block header & records JSON summary
                      tamper <index>                 Test tamper detection on block <index>
                      restore                        Restore valid ledger after tamper test
                      clear                          Clear console history
                """.trimIndent()
                "status" -> {
                    val blocks = repository.getChainSnapshotOnce()
                    val pending = repository.getPendingSnapshotOnce()
                    val report = AuditChainEngine.validateChain(blocks)
                    "Height: ${blocks.size}\nPending queue: ${pending.size}\nLatest hash: ${blocks.lastOrNull()?.hash ?: "-"}\nIntegrity: ${if (report.isValid) "VALID" else "BROKEN (${report.reason})"}"
                }
                "keygen" -> {
                    val alias = tokens.drop(1).joinToString(" ").ifBlank { "CLI-Signer" }
                    val pair = repository.createIdentity(alias)
                    "Generated '${pair.alias}'\nKey ID: ${pair.keyId}\nPublic: ${pair.publicKeyHex}"
                }
                "keys" -> {
                    val ids = repository.getIdentitiesSnapshotOnce()
                    if (ids.isEmpty()) {
                        "No signing identities saved."
                    } else {
                        ids.joinToString("\n") { "${it.alias} -> ${it.keyId.take(16)}..." }
                    }
                }
                "sign" -> {
                    if (tokens.size < 4) {
                        isError = true
                        "Usage: sign <signer_alias_or_prefix> <target_alias_or_id> <label> [weight]"
                    } else {
                        val ids = repository.getIdentitiesSnapshotOnce()
                        val signerQuery = tokens[1]
                        val targetQuery = tokens[2]
                        val maybeWeight = tokens.last().toIntOrNull()
                        val labelEnd = if (maybeWeight != null && tokens.size >= 5) tokens.lastIndex else tokens.size
                        val label = tokens.subList(3, labelEnd).joinToString(" ")
                        val weight = maybeWeight?.takeIf { tokens.size >= 5 } ?: 1
                        val signer = ids.firstOrNull {
                            it.alias.equals(signerQuery, ignoreCase = true) ||
                                it.keyId.startsWith(signerQuery, ignoreCase = true)
                        }
                        val targetId = ids.firstOrNull {
                            it.alias.equals(targetQuery, ignoreCase = true) ||
                                it.keyId.startsWith(targetQuery, ignoreCase = true)
                        }?.keyId ?: targetQuery
                        if (signer == null) {
                            isError = true
                            "Signer '$signerQuery' not found. Run 'keys' to list identities."
                        } else {
                            val result = runCatching {
                                repository.signAndQueueRecord(signer, targetId, label, weight)
                            }
                            result.fold(
                                onSuccess = { rec ->
                                    "Signed record ${rec.recordId}\nSigner: ${signer.alias}\nLabel: ${rec.label} (weight ${rec.sequenceWeight})\nQueued for next block."
                                },
                                onFailure = { err ->
                                    isError = true
                                    err.message ?: "Sign failed"
                                },
                            )
                        }
                    }
                }
                "seal" -> {
                    val tag = tokens.drop(1).joinToString(" ")
                    runCatching { repository.sealPendingBlock(tag) }.fold(
                        onSuccess = { blk ->
                            verificationFlow.value = repository.verifyCurrentChain()
                            "Sealed Block #${blk.index}\nTag: ${blk.sealTag}\nRecords: ${blk.records.size}\nHash: ${blk.hash}"
                        },
                        onFailure = { err ->
                            isError = true
                            err.message ?: "Seal failed"
                        },
                    )
                }
                "verify" -> {
                    val report = repository.verifyCurrentChain()
                    verificationFlow.value = report
                    if (report.isValid) {
                        "OK: Verified ${report.blockValidity.size} blocks and all Ed25519 signatures."
                    } else {
                        isError = true
                        "FAIL at Block #${report.brokenAtIndex}: ${report.reason}"
                    }
                }
                "inspect" -> {
                    val idx = tokens.getOrNull(1)?.toIntOrNull()
                    val blocks = repository.getChainSnapshotOnce()
                    val block = idx?.let { blocks.getOrNull(it) }
                    if (block == null) {
                        isError = true
                        "Usage: inspect <0..${(blocks.size - 1).coerceAtLeast(0)}>"
                    } else {
                        AuditChainEngine.jsonFormat.encodeToString(
                            AuditBlock.serializer(),
                            block,
                        )
                    }
                }
                "tamper" -> {
                    val blocks = repository.getChainSnapshotOnce()
                    val idx = tokens.getOrNull(1)?.toIntOrNull() ?: blocks.lastIndex.coerceAtLeast(0)
                    val report = repository.simulateTamperAt(idx)
                    verificationFlow.value = report
                    "Mutated Block #$idx sealTag.\nVerify result: ${report.reason}"
                }
                "restore" -> {
                    val ok = repository.restoreValidChain()
                    verificationFlow.value = repository.verifyCurrentChain()
                    if (ok) "Restored valid chain snapshot." else "No tamper snapshot available."
                }
                else -> {
                    isError = true
                    "Unknown command '$cmd'. Type 'help' for commands."
                }
            }

            val entry = CliLogEntry(
                id = cliCounter++,
                command = trimmed,
                output = output,
                isError = isError,
            )
            cliLogsFlow.value = (cliLogsFlow.value + entry).takeLast(40)
        }
    }

    private fun tokenizeCommand(input: String): List<String> {
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false
        for (ch in input) {
            when {
                ch == '"' -> inQuotes = !inQuotes
                ch.isWhitespace() && !inQuotes -> {
                    if (current.isNotEmpty()) {
                        result.add(current.toString())
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        if (current.isNotEmpty()) result.add(current.toString())
        return result
    }

    private data class AuxUiBundle(
        val report: ChainVerificationReport,
        val selectedBlock: AuditBlock?,
        val logs: List<CliLogEntry>,
        val snackbar: String?,
        val busy: Boolean,
    )
}
