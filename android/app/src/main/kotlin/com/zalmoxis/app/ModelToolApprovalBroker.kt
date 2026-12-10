package com.zalmoxis.app

import com.zalmoxis.app.security.ActionApprovalRecord
import com.zalmoxis.app.security.ActionPreviewRequest
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

/** Bridges LiteRT tool calls to the existing, payload-bound Android approval dialog. */
internal data class PendingModelToolApproval(
    val id: String = UUID.randomUUID().toString(),
    val request: ActionPreviewRequest,
    internal val completion: CompletableDeferred<ActionApprovalRecord?> = CompletableDeferred(),
)

internal object ModelToolApprovalBroker {
    private val pending = Channel<PendingModelToolApproval>(Channel.UNLIMITED)
    private val approvalGate = Mutex()
    val requests = pending.receiveAsFlow()

    suspend fun requestApproval(
        request: ActionPreviewRequest,
        timeoutMillis: Long = 120_000L,
    ): ActionApprovalRecord? {
        return approvalGate.withLock {
            val item = PendingModelToolApproval(request = request)
            pending.send(item)
            withTimeoutOrNull(timeoutMillis) { item.completion.await() }.also {
                if (it == null) item.completion.complete(null)
            }
        }
    }

    fun resolve(item: PendingModelToolApproval, approval: ActionApprovalRecord?) {
        item.completion.complete(approval)
    }
}
