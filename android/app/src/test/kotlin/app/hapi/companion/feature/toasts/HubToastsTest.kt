package app.hapi.companion.feature.toasts

import app.hapi.companion.Routes
import app.hapi.protocol.wire.SyncEvent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

/**
 * Where a touch on a toast the hub pushed goes (web `ToastContainer` click
 * semantics): session id wins over url; the only mappable web url is
 * `/sessions/<id>`; everything else is display-only.
 */
class HubToastsTest {

    private fun toast(
        title: String = "Title",
        body: String = "Body",
        sessionId: String = "",
        url: String = "",
    ): SyncEvent.Toast = SyncEvent.Toast(
        data = SyncEvent.Toast.Data(title = title, body = body, sessionId = sessionId, url = url),
    )

    @Test
    fun `session id maps to the chat route and wins over url`() {
        assertEquals(Routes.chat("s-1"), HubToasts.routeFor(toast(sessionId = "s-1")))
        assertEquals(
            Routes.chat("s-1"),
            HubToasts.routeFor(toast(sessionId = "s-1", url = "/sessions/s-other")),
        )
    }

    @Test
    fun `web session urls map to chat with query fragment and sub-paths tolerated`() {
        assertEquals(Routes.chat("s-2"), HubToasts.routeFor(toast(url = "/sessions/s-2")))
        assertEquals(Routes.chat("s-3"), HubToasts.routeFor(toast(url = "/sessions/s-3?x=1#frag")))
        assertEquals(Routes.chat("s-4"), HubToasts.routeFor(toast(url = "/sessions/s-4/files")))
    }

    @Test
    fun `ordinary ready is hidden only in its own chat while prompts and results still surface`() {
        val policy = HubToasts.Policy()
        val ready = toast(title = " Ready for input ", url = "/sessions/s-1?sidebar=hidden")
        assertNull(policy.accept(ready, currentChatId = "s-1", nowMs = 0))
        assertEquals(HubToasts.readyKey("s-1"), policy.accept(ready, "s-other", 1)?.key)
        val expected = mapOf(
            "Permission Request" to HubToasts.Kind.Permission,
            "Codex needs your input" to HubToasts.Kind.Input,
            "Task completed" to HubToasts.Kind.TaskCompleted,
            "Task failed" to HubToasts.Kind.TaskFailed,
            "Scheduled message not sent" to HubToasts.Kind.ScheduledNotSent,
            "Paused task prompt was taken" to HubToasts.Kind.PausedTaskPromptTaken,
        )
        expected.forEach { (title, kind) ->
            assertEquals(kind, policy.accept(toast(title = title, sessionId = "s-1"), "s-1", 2)?.kind)
        }
    }

    @Test
    fun `exact retransmits are deduplicated and grouped without hiding different prompts or chats`() {
        val policy = HubToasts.Policy()
        val first = toast(title = "Permission Request", body = "Bash: status", sessionId = "s-1")
        val original = assertNotNull(policy.accept(first, null, 0))
        assertNull(policy.accept(first.copy(data = first.data.copy(url = "/sessions/s-1")), null, 2_499))
        assertEquals(original.key, policy.accept(first, null, 2_500)?.key)
        assertNotEquals(original.key, policy.accept(first.copy(data = first.data.copy(body = "Read: source")), null, 2_501)?.key)
        assertNotEquals(original.key, policy.accept(first.copy(data = first.data.copy(sessionId = "s-2")), null, 2_501)?.key)
        val ready = toast(title = "Ready for input", body = "One", sessionId = "s-1")
        assertEquals(policy.accept(ready, null, 3_000)?.key, policy.accept(ready.copy(data = ready.data.copy(body = "Two")), null, 3_100)?.key)
    }

    @Test
    fun `unknown urls and empty payloads are display-only`() {
        assertNull(HubToasts.routeFor(toast())) // no session id, no url
        assertNull(HubToasts.routeFor(toast(url = "/settings/voice"))) // web-only route
        assertNull(HubToasts.routeFor(toast(url = "https://example.com/sessions/s-9"))) // not a SPA path
        assertNull(HubToasts.routeFor(toast(url = "/sessions/"))) // session id slot empty
        assertNull(HubToasts.routeFor(toast(url = "/sessions"))) // not the sessions route
    }
}
