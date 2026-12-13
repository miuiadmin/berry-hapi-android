package app.hapi.companion

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import app.hapi.companion.di.HubGraph
import app.hapi.companion.feature.sessions.LocalSessionActionFailures
import app.hapi.companion.feature.sessions.SessionActionFailureDialog
import app.hapi.companion.feature.sessions.SessionActionFailures
import app.hapi.companion.feature.toasts.HubToasts
import app.hapi.companion.feature.toasts.incomingToast
import app.hapi.companion.feature.toasts.incomingToastStrings
import app.hapi.companion.ui.components.HapiToastHost
import app.hapi.companion.ui.components.HapiToastGlyph
import app.hapi.companion.ui.components.HapiToastHostState
import app.hapi.companion.ui.components.HapiToastPriority
import app.hapi.companion.ui.components.HapiToastWords
import app.hapi.companion.ui.components.LocalHapiToasts
import app.hapi.protocol.wire.SyncEvent
import kotlinx.coroutines.flow.Flow

/** Mount one notification host over the pages, alongside the session-action failure dialog. */
@Composable
internal fun AppToasts(
    navController: NavHostController,
    hubGraph: HubGraph?,
    failures: SessionActionFailures = remember { SessionActionFailures() },
    content: @Composable () -> Unit,
) {
    val toasts = remember { HapiToastHostState() }
    DisposableEffect(toasts) { onDispose { toasts.dismissAll() } }
    if (hubGraph != null) CollectHubToasts(navController, hubGraph.hubUrl, hubGraph.toasts, toasts)
    CompositionLocalProvider(LocalHapiToasts provides toasts, LocalSessionActionFailures provides failures) {
        Box(Modifier.fillMaxSize()) {
            content()
            HapiToastHost(toasts, Modifier.align(Alignment.TopCenter))
            failures.current?.let { failure ->
                SessionActionFailureDialog(failure, onClose = { failures.dismiss(failure) })
            }
        }
    }
}

@Composable
internal fun CollectHubToasts(
    navController: NavHostController,
    hubUrl: String,
    events: Flow<SyncEvent.Toast>,
    toasts: HapiToastHostState,
) {
    val words by rememberUpdatedState(incomingToastStrings())
    DisposableEffect(events, hubUrl, toasts) {
        onDispose { toasts.dismissMatching { it.startsWith(HubToasts.KeyPrefix) } }
    }
    LaunchedEffect(navController, hubUrl, toasts) {
        // Also discard a queued Ready if the user opens that chat before it reaches the card.
        navController.currentBackStackEntryFlow.collect { entry ->
            entry.toastChatId(hubUrl)?.let { sessionId ->
                val key = HubToasts.readyKey(sessionId)
                toasts.dismissMatching(deferWhileTouching = true) { it == key }
            }
        }
    }
    LaunchedEffect(events, navController, hubUrl, toasts) {
        val policy = HubToasts.Policy()
        events.collect { event ->
            val notification = policy.accept(event, navController.currentBackStackEntry?.toastChatId(hubUrl), SystemClock.uptimeMillis())
                ?: return@collect
            val (title, body) = incomingToast(event.data.title, event.data.body, words)
            val open = notification.sessionId?.let { sessionId ->
                {
                    // Same chat: keep its existing reader and pending prompt surfaces. A different
                    // chat uses the normal Hub-bound route; swipe-dismiss never visits that route.
                    if (navController.currentBackStackEntry?.toastChatId(hubUrl) != sessionId) {
                        navController.navigateHubChat(hubUrl, sessionId)
                    }
                }
            }
            toasts.show(
                HapiToastWords(
                    title = title,
                    body = body,
                    key = notification.key,
                    priority = when {
                        notification.kind == HubToasts.Kind.Ready -> HapiToastPriority.Routine
                        notification.kind.actionable -> HapiToastPriority.Actionable
                        else -> HapiToastPriority.Normal
                    },
                    onOpen = open,
                    dismissOnTap = false,
                    glyph = when {
                        notification.kind == HubToasts.Kind.TaskCompleted -> HapiToastGlyph.Completed
                        notification.kind.actionable -> HapiToastGlyph.Attention
                        notification.sessionId != null -> HapiToastGlyph.Message
                        else -> null
                    },
                ),
            )
        }
    }
}

private fun NavBackStackEntry.toastChatId(hubUrl: String): String? =
    if (destination.route == Routes.CHAT && isChatFromHub(hubUrl)) arguments?.getString("sessionId") else null
