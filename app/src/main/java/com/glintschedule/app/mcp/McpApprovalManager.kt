package com.glintschedule.app.mcp

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

enum class ApprovalKind(val label: String) {
    DEVICE_PAIRING("新设备接入请求"),
    TOOL_WRITE("远程修改操作确认")
}

enum class ApprovalDecision {
    ALLOW_AND_TRUST,
    ALLOW_ONCE,
    DENY,
    DENY_AND_BAN
}

data class PendingApprovalRequest(
    val id: String,
    val kind: ApprovalKind,
    val clientIp: String,
    val deviceName: String,
    val fingerprint: String,
    val macAddress: String?,
    val macSource: String,
    val toolName: String?,
    val summary: String,
    val isDestructive: Boolean,
    val createdAtMs: Long,
    val expiresAtMs: Long
)

/**
 * Bounded on-device approval queue allowing users to approve or reject new MCP devices
 * and remote write/delete operations directly from notification actions or the MCP screen.
 */
class McpApprovalManager(
    private val maxPending: Int = 4,
    private val timeoutMs: Long = 45_000L
) {
    private val lock = Any()
    private val waiters = HashMap<String, CompletableDeferred<ApprovalDecision>>()

    private val _pendingApprovals = MutableStateFlow<List<PendingApprovalRequest>>(emptyList())
    val pendingApprovals: StateFlow<List<PendingApprovalRequest>> = _pendingApprovals.asStateFlow()

    /**
     * Enqueues an approval request and suspends until the user decides or timeout elapses.
     * Returns null when the queue is full (caller should reject with HTTP 429).
     */
    suspend fun requestApproval(
        kind: ApprovalKind,
        clientIp: String,
        deviceName: String,
        fingerprint: String,
        macAddress: String?,
        macSource: String,
        toolName: String? = null,
        summary: String,
        isDestructive: Boolean = false,
        nowMs: Long = System.currentTimeMillis()
    ): ApprovalDecision? {
        val id = UUID.randomUUID().toString().replace("-", "").take(12)
        val deferred = CompletableDeferred<ApprovalDecision>()
        val req = PendingApprovalRequest(
            id = id,
            kind = kind,
            clientIp = clientIp,
            deviceName = deviceName.ifBlank { "未知客户端" },
            fingerprint = fingerprint,
            macAddress = macAddress,
            macSource = macSource,
            toolName = toolName,
            summary = summary,
            isDestructive = isDestructive,
            createdAtMs = nowMs,
            expiresAtMs = nowMs + timeoutMs
        )

        synchronized(lock) {
            if (waiters.size >= maxPending) return null
            waiters[id] = deferred
            _pendingApprovals.value = _pendingApprovals.value + req
        }

        return try {
            withTimeoutOrNull(timeoutMs) { deferred.await() } ?: ApprovalDecision.DENY
        } finally {
            synchronized(lock) {
                waiters.remove(id)
                _pendingApprovals.value = _pendingApprovals.value.filterNot { it.id == id }
            }
        }
    }

    fun resolve(requestId: String, decision: ApprovalDecision): Boolean {
        val deferred = synchronized(lock) {
            val w = waiters.remove(requestId)
            if (w != null) {
                _pendingApprovals.value = _pendingApprovals.value.filterNot { it.id == requestId }
            }
            w
        } ?: return false
        return deferred.complete(decision)
    }

    fun cancelAll() {
        val snapshot = synchronized(lock) {
            val list = waiters.values.toList()
            waiters.clear()
            _pendingApprovals.value = emptyList()
            list
        }
        snapshot.forEach { it.complete(ApprovalDecision.DENY) }
    }
}
