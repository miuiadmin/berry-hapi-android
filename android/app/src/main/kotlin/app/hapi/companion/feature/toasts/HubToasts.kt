package app.hapi.companion.feature.toasts

import app.hapi.companion.Routes
import app.hapi.protocol.wire.SyncEvent

/** Foreground notifications are derived only from the Hub's existing SSE toast payload. */
internal object HubToasts {
    const val KeyPrefix = "hub-toast:"
    private const val DuplicateWindowMs = 2_500L
    private const val MaxRecent = 128
    private val WebSessionPath = Regex("""^/sessions/([^/?#]+)""")
    private val InputTitle = Regex("""^(.+)\s+needs your input$""")

    enum class Kind(val actionable: Boolean = false) {
        Ready,
        Permission(true),
        Input(true),
        TaskCompleted,
        TaskFailed(true),
        ScheduledNotSent(true),
        DeletedTaskPromptTaken,
        PausedTaskPromptTaken,
        Other,
    }

    fun inputAgent(title: String): String? = InputTitle.matchEntire(title)?.groupValues?.get(1)?.trim()

    fun kindOf(trimmedTitle: String): Kind = when (trimmedTitle) {
        "Ready for input" -> Kind.Ready
        "Permission Request" -> Kind.Permission
        "Task completed" -> Kind.TaskCompleted
        "Task failed" -> Kind.TaskFailed
        "Scheduled message not sent" -> Kind.ScheduledNotSent
        "Deleted task prompt was taken" -> Kind.DeletedTaskPromptTaken
        "Paused task prompt was taken" -> Kind.PausedTaskPromptTaken
        else -> if (inputAgent(trimmedTitle) != null) Kind.Input else Kind.Other
    }

    /** A session id wins; otherwise map the known `/sessions/<id>` SPA path. */
    fun sessionIdFor(toast: SyncEvent.Toast): String? = toast.data.sessionId
        .takeIf { it.isNotBlank() } ?: WebSessionPath.find(toast.data.url)?.groupValues?.get(1)

    fun routeFor(toast: SyncEvent.Toast): String? = sessionIdFor(toast)?.let(Routes::chat)

    fun readyKey(sessionId: String): String = "${KeyPrefix}ready:$sessionId"

    data class Accepted(val kind: Kind, val sessionId: String?, val key: String)
    private data class Signature(val sessionId: String?, val title: String, val body: String)

    /** Per Hub lifetime; bounded exact retransmit dedup plus in-place Ready grouping per chat. */
    class Policy {
        private val recent = LinkedHashMap<Signature, Long>()

        fun accept(toast: SyncEvent.Toast, currentChatId: String?, nowMs: Long): Accepted? {
            val title = toast.data.title.trim()
            if (title.isEmpty()) return null
            val kind = kindOf(title)
            val sessionId = sessionIdFor(toast)
            if (kind == Kind.Ready && sessionId != null && sessionId == currentChatId) return null

            val signature = Signature(sessionId, title, toast.data.body.trim())
            recent.entries.removeAll { nowMs - it.value >= DuplicateWindowMs }
            if (signature in recent) return null
            recent[signature] = nowMs
            if (recent.size > MaxRecent) recent.remove(recent.keys.first())

            // Distinct questions, permissions, and task results in the same chat remain distinct.
            // A repeated exact event replaces its queued/visible copy instead of stacking.
            val key = if (kind == Kind.Ready && sessionId != null) readyKey(sessionId) else {
                val parts = listOf(sessionId.orEmpty(), title, signature.body)
                parts.joinToString(separator = "", prefix = "${KeyPrefix}event:") { "${it.length}:$it" }
            }
            return Accepted(kind, sessionId, key)
        }
    }
}
