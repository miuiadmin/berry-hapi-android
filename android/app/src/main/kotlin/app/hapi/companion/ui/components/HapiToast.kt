package app.hapi.companion.ui.components

import android.os.SystemClock
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import app.hapi.companion.R
import app.hapi.companion.ui.theme.BerrySurfaceSpec
import app.hapi.companion.ui.theme.HapiTypography
import app.hapi.companion.ui.theme.hapiTokens
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Local notices and foreground Hub notifications share a single host. */
val LocalHapiToasts: ProvidableCompositionLocal<HapiToastHostState> = staticCompositionLocalOf { HapiToastHostState() }

const val HAPI_TOAST_DURATION_MS: Long = 6_000

private val ToastMaxWidth = 384.dp
private val ToastLiftAway = 32.dp
private val ToastPullOpen = 44.dp
private const val MaxWaitingToasts = 8

class HapiToastAction(val label: String, val onClick: () -> Unit)

enum class HapiToastPriority { Routine, Normal, Actionable }

enum class HapiToastGlyph { Message, Attention, Completed }

/**
 * A key replaces the same notice in place and resets its duration. Null duration is persistent.
 * [onOpen] is for a conversation destination and enables the handle and downward gesture.
 * [onClick] retains the existing local notice tap-to-close behavior (including the stop notice).
 * The optional inline action normally closes first; the stop action updates its notice in place.
 */
class HapiToastWords(
    val title: String,
    val body: String = "",
    val key: String? = null,
    val durationMs: Long? = HAPI_TOAST_DURATION_MS,
    val action: HapiToastAction? = null,
    val actionDismisses: Boolean = true,
    val priority: HapiToastPriority = HapiToastPriority.Normal,
    val onOpen: (() -> Unit)? = null,
    val dismissOnTap: Boolean = true,
    val onClick: () -> Unit = {},
    val glyph: HapiToastGlyph? = null,
)

class HapiToastUp(val id: String, val words: HapiToastWords)

/** What times a toast's stay (the web's `setTimeout`): the app's runs on the main dispatcher; a test's is turned by hand. */
fun interface HapiToastTimer {
    /** Runs [action] once [delayMs] have passed, unless what this returns is called first. */
    fun after(delayMs: Long, action: () -> Unit): () -> Unit

    companion object {
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

        /** The app's. */
        val Main: HapiToastTimer = HapiToastTimer { delayMs, action ->
            val timer = scope.launch {
                delay(delayMs)
                action()
            }
            timer::cancel
        }
    }
}

/** One visible card and a bounded waiting queue. Only the visible card is timed. */
@Stable
class HapiToastHostState(
    private val timer: HapiToastTimer = HapiToastTimer.Main,
    private val nowMs: () -> Long = SystemClock::uptimeMillis,
) {
    private val lock = Any()
    private var nextId = 0L
    private val waiting = mutableListOf<HapiToastUp>()
    private var activeTimer: Timer? = null
    private var remainingMs: Long? = null
    private var touched: HapiToastUp? = null
    private var replacement: HapiToastUp? = null
    private var hideOnRelease = false

    private class Timer(val startedMs: Long, var cancel: () -> Unit = {})

    private var visible by mutableStateOf<HapiToastUp?>(null)
    internal val current: HapiToastUp? get() = visible
    val toasts: List<HapiToastUp> get() = listOfNotNull(current)

    fun show(words: HapiToastWords): String = synchronized(lock) {
        val id = words.key?.let { "named:$it" } ?: "toast-${++nextId}"
        val incoming = HapiToastUp(id, words)
        val active = visible
        val pendingIndex = waiting.indexOfFirst { it.id == id }
        when {
            active == null -> activate(incoming)
            active.id == id -> if (touched === active) replacement = incoming else activate(incoming)
            pendingIndex >= 0 -> waiting[pendingIndex] = incoming
            else -> {
                waiting += incoming
                if (waiting.size > MaxWaitingToasts) {
                    // Keep the newest information at each priority (especially permission/input/failures).
                    waiting.remove(waiting.minBy { it.words.priority })
                }
                showActionableOverRoutine()
            }
        }
        id
    }

    private fun showActionableOverRoutine() {
        if (touched == null && visible?.words?.priority == HapiToastPriority.Routine &&
            waiting.any { it.words.priority == HapiToastPriority.Actionable }
        ) promote()
    }

    private fun activate(toast: HapiToastUp?) {
        activeTimer?.cancel?.invoke()
        activeTimer = null
        touched = null
        replacement = null
        hideOnRelease = false
        visible = toast
        remainingMs = toast?.words?.durationMs
        startTimer()
    }

    private fun startTimer() {
        val duration = remainingMs ?: return
        val scheduled = Timer(nowMs())
        activeTimer = scheduled
        scheduled.cancel = timer.after(duration.coerceAtLeast(0L)) {
            synchronized(lock) { if (activeTimer === scheduled) promote() }
        }
    }

    private fun promote() {
        val next = waiting.maxByOrNull { it.words.priority }
        waiting.remove(next)
        activate(next)
    }

    internal fun beginTouch(toast: HapiToastUp): Boolean = synchronized(lock) {
        if (visible !== toast || touched != null) return false
        touched = toast
        activeTimer?.let { scheduled ->
            activeTimer = null
            scheduled.cancel()
            remainingMs = remainingMs?.minus(nowMs() - scheduled.startedMs)
        }
        true
    }

    internal fun endTouch(toast: HapiToastUp) = synchronized(lock) {
        if (touched !== toast) return
        touched = null
        val next = replacement
        when {
            hideOnRelease -> promote()
            next != null -> activate(next)
            else -> startTimer()
        }
        showActionableOverRoutine()
    }

    /** Only the card the user actually touched can open or execute an action. */
    internal fun interact(toast: HapiToastUp, dismiss: Boolean, action: () -> Unit = {}): Boolean {
        synchronized(lock) {
            if (visible !== toast) return false
            if (dismiss) promote()
        }
        action()
        return true
    }

    fun dismissId(id: String) = synchronized(lock) {
        waiting.removeAll { it.id == id }
        if (visible?.id == id) promote()
    }

    fun dismiss(key: String) = dismissId("named:$key")

    internal fun dismissMatching(deferWhileTouching: Boolean = false, matches: (String) -> Boolean) = synchronized(lock) {
        waiting.removeAll { it.words.key?.let(matches) == true }
        if (visible?.words?.key?.let(matches) == true) {
            if (deferWhileTouching && touched != null) hideOnRelease = true else promote()
        }
    }

    fun dismissAll() = synchronized(lock) {
        waiting.clear()
        activate(null)
    }
}

@Composable
fun HapiToastHost(state: HapiToastHostState, modifier: Modifier = Modifier) {
    val active = state.current
    val reducedMotion = rememberReducedMotion()
    // Keep one slot, even during the exit. A queued successor replaces the contents of the slot,
    // rather than mounting its card beside a departing one.
    val hostModifier = modifier
        .fillMaxWidth()
        .windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top))
        .padding(top = 16.dp, start = 12.dp, end = 12.dp)
    if (reducedMotion) {
        if (active != null) key(active) {
            FloatingToastCard(active, state, interactive = true, modifier = hostModifier)
        }
    } else {
        AnimatedVisibility(
            visible = active != null,
            modifier = hostModifier,
            enter = slideInVertically(
                animationSpec = BerrySurfaceSpec.iosOverlaySpring(dampingRatio = 0.80f, stiffness = 420f),
                initialOffsetY = { -it - 48 },
            ) + fadeIn(animationSpec = tween(160)),
            exit = slideOutVertically(
                animationSpec = tween(200, easing = FastOutLinearInEasing),
                targetOffsetY = { -it - 48 },
            ) + fadeOut(animationSpec = tween(160)),
        ) {
            var last by remember { mutableStateOf<HapiToastUp?>(null) }
            if (active != null && active !== last) SideEffect { last = active }
            val displayed = active ?: last
            if (displayed != null) key(displayed) {
                FloatingToastCard(displayed, state, interactive = active != null, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun FloatingToastCard(
    toast: HapiToastUp,
    state: HapiToastHostState,
    interactive: Boolean,
    modifier: Modifier,
) {
    val words = toast.words
    val tokens = MaterialTheme.hapiTokens
    val shape = BerrySurfaceSpec.FloatingShape
    val corner = BerrySurfaceSpec.FloatingCorner
    val haptics = rememberHapiHaptics()
    val reducedMotion = rememberReducedMotion()
    val scope = rememberCoroutineScope()
    val open = words.onOpen
    val click = open ?: words.onClick.takeIf { words.dismissOnTap }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    var settle by remember { mutableStateOf<Job?>(null) }
    val gestures = if (!interactive) Modifier else Modifier.pointerInput(toast, reducedMotion, haptics) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (!state.beginTouch(toast)) return@awaitEachGesture
            settle?.cancel()
            dragOffset = 0f
            var travel = Offset.Zero
            var dragged = false
            var hadMultiplePointers = false
            var target = ToastGesture.None
            var committed = false
            val upPx = min(size.height / 3f, ToastLiftAway.toPx())
            val downPx = ToastPullOpen.toPx()
            try {
                while (true) {
                    val event = awaitPointerEvent(PointerEventPass.Initial)
                    val pointer = event.changes.firstOrNull { it.id == down.id }
                    if (event.changes.count { it.pressed || it.previousPressed } > 1) hadMultiplePointers = true
                    if (hadMultiplePointers) {
                        event.changes.forEach { it.consume() }
                        target = ToastGesture.None
                    } else if (pointer != null && pointer.pressed) {
                        travel += pointer.position - pointer.previousPosition
                        val distance = travel.getDistance()
                        val slop = viewConfiguration.touchSlop
                        if (dragged || distance > slop) {
                            dragged = true
                            pointer.consume() // Cancel any tap, including one starting over the inline action.
                            val y = travel.y * ((distance - slop).coerceAtLeast(0f) / distance.coerceAtLeast(1f))
                            dragOffset = if (abs(travel.y) > abs(travel.x)) {
                                if (open != null) y.coerceIn(-2 * upPx, 2 * downPx) else y.coerceIn(-2 * upPx, 0f)
                            } else 0f
                            val next = when {
                                dragOffset < -upPx -> ToastGesture.Dismiss
                                dragOffset > downPx -> ToastGesture.Open
                                else -> ToastGesture.None
                            }
                            if (next != target && next != ToastGesture.None) haptics.gestureThreshold()
                            target = next
                        }
                    }
                    if (event.changes.none { it.pressed }) {
                        if (pointer == null || pointer.isConsumed) target = ToastGesture.None
                        if (dragged) pointer?.consume()
                        // Native clickable handles true taps during Main before we release the queue lock.
                        awaitPointerEvent(PointerEventPass.Final)
                        break
                    }
                }
                committed = when (target) {
                    ToastGesture.Dismiss -> state.interact(toast, dismiss = true)
                    ToastGesture.Open -> open != null && state.interact(toast, dismiss = true, action = open)
                    ToastGesture.None -> false
                }
            } finally {
                if (!committed && dragOffset != 0f) {
                    settle = settleBack(scope, dragOffset, reducedMotion) { dragOffset = it }
                }
                state.endTouch(toast)
            }
        }
    }
    Box(modifier, contentAlignment = Alignment.TopCenter) {
        Box(
            Modifier
                .widthIn(max = ToastMaxWidth)
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .then(gestures)
                .offset { IntOffset(0, dragOffset.roundToInt()) }
                .drawWithCache {
                    softShadow(BerrySurfaceSpec.elevatedSurface(tokens), corner, BerrySurfaceSpec.shadowAmbient(tokens), 18.dp, 8.dp)
                }
                .clip(shape)
                .background(BerrySurfaceSpec.elevatedSurface(tokens), shape)
                .border(0.5.dp, BerrySurfaceSpec.whisperRim(tokens), shape)
                .then(if (interactive && click != null) {
                    Modifier.clickable(
                        interactionSource = null,
                        indication = null,
                        onClickLabel = stringResource(if (open != null) R.string.floating_toast_open_chat else R.string.floating_toast_dismiss),
                        role = Role.Button,
                    ) { state.interact(toast, dismiss = true, click) }
                } else Modifier)
                .testTag("toast")
                .semantics(mergeDescendants = true) {
                    if (interactive) {
                        liveRegion = LiveRegionMode.Polite
                        dismiss { state.interact(toast, dismiss = true) }
                    } else hideFromAccessibility()
                },
        ) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.padding(horizontal = 13.dp).height(IntrinsicSize.Max).testTag("toast-inner"),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    words.glyph?.let { glyph ->
                        Icon(
                            imageVector = when (glyph) {
                                HapiToastGlyph.Message -> HapiIcons.Message
                                HapiToastGlyph.Attention -> HapiIcons.ToolAlertTriangle
                                HapiToastGlyph.Completed -> HapiIcons.Check
                            },
                            contentDescription = null,
                            tint = if (glyph == HapiToastGlyph.Attention) tokens.badgeWarningText else tokens.hint,
                            modifier = Modifier.padding(top = 13.dp).size(18.dp),
                        )
                    }
                    ToastWords(words.title, words.body, "toast", Modifier.weight(1f), compact = true)
                    words.action?.takeIf { interactive }?.let { action ->
                        ToastWord(action.label, { state.interact(toast, words.actionDismisses, action.onClick) }, tokens.link, tokens.subtleBg, "toast")
                    }
                }
                if (open != null) {
                    Box(
                        Modifier.padding(bottom = 7.dp).size(width = 32.dp, height = 4.dp)
                            .background(tokens.hint.copy(alpha = 0.8f), CircleShape)
                            .testTag("toast-handle"),
                    )
                }
            }
        }
    }
}

private enum class ToastGesture { None, Dismiss, Open }

/** Legacy in-chat banner; it keeps its close mark, click behavior and inline action. */
@Composable
internal fun HapiToastCard(
    title: String,
    body: String,
    actionLabel: String?,
    onAction: (() -> Unit)?,
    onDismiss: () -> Unit,
    onClick: () -> Unit,
    tag: String,
    modifier: Modifier = Modifier,
) {
    val tokens = MaterialTheme.hapiTokens
    val shape = BerrySurfaceSpec.FloatingShape
    val corner = BerrySurfaceSpec.FloatingCorner
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = modifier
            .widthIn(max = ToastMaxWidth)
            .fillMaxWidth()
            .drawWithCache {
                softShadow(
                    fill = tokens.dialogBg,
                    cornerRadius = corner,
                    shadowColor = Color.Black.copy(alpha = if (tokens.isDark) 0.32f else 0.10f),
                    blur = 18.dp,
                    offsetY = 8.dp,
                )
            }
            .clip(shape)
            .background(tokens.dialogBg, shape)
            .border(0.5.dp, BerrySurfaceSpec.whisperRim(tokens), shape)
            .drawWithCache { drawFrostedGlassRim(cornerRadius = corner, isDark = tokens.isDark) }
            .clickable(interactionSource = null, indication = null, onClick = onClick)
            .testTag(tag)
            .semantics { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 13.dp).height(IntrinsicSize.Max).testTag("$tag-inner"),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ToastWords(title, body, tag, Modifier.weight(1f), compact = false)
            if (actionLabel != null && onAction != null) {
                ToastWord(actionLabel, onAction, tokens.link, tokens.subtleBg, tag)
            }
            Text(
                text = "x",
                style = HapiTypography.wholeLines(HapiTypography.caption),
                color = tokens.hint,
                modifier = Modifier.padding(vertical = 13.dp).testTag("$tag-close"),
            )
        }
    }
}

@Composable
private fun ToastWords(title: String, body: String, tag: String, modifier: Modifier, compact: Boolean) {
    val tokens = MaterialTheme.hapiTokens
    Column(modifier.padding(vertical = 13.dp).testTag("$tag-words")) {
        Text(
            text = title,
            style = HapiTypography.wholeLines(MaterialTheme.typography.bodyMedium).copy(fontWeight = FontWeight.SemiBold),
            color = tokens.fg,
            maxLines = if (compact) 2 else Int.MAX_VALUE,
            overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
            modifier = Modifier.testTag("$tag-title"),
        )
        Spacer(Modifier.height(4.dp))
        if (body.isNotEmpty()) {
            Text(
                text = body,
                style = HapiTypography.wholeLines(HapiTypography.caption),
                color = tokens.hint,
                maxLines = if (compact) 3 else Int.MAX_VALUE,
                overflow = if (compact) TextOverflow.Ellipsis else TextOverflow.Clip,
                modifier = Modifier.testTag("$tag-body"),
            )
        }
    }
}

/**
 * Brings a card back that was lifted too little to be taken away, unless another
 * drag cancels it first.
 */
private fun settleBack(
    scope: CoroutineScope,
    from: Float,
    reducedMotion: Boolean,
    set: (Float) -> Unit,
): Job = scope.launch {
    animate(
        initialValue = from,
        targetValue = 0f,
        animationSpec = HapiMotion.expressiveSpatialDefault(reducedMotion),
    ) { value, _ -> set(value) }
}

/**
 * The toast's word to press (web `rounded-md px-2 py-1 text-xs font-semibold
 * text-[var(--app-link)] hover:bg-[var(--app-subtle-bg)]`): the word's own
 * box is 24 high and 8 from the word on either side, as on the web.
 */
@Composable
private fun ToastWord(label: String, onClick: () -> Unit, ink: Color, pressedBg: Color, tag: String) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    Box(
        contentAlignment = Alignment.TopCenter,
        modifier = Modifier
            .fillMaxHeight()
            .clickable(interactionSource = interaction, indication = null, role = Role.Button, onClick = onClick)
            .testTag("$tag-action")
            .padding(vertical = 13.dp),
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier
                .height(24.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(if (pressed) pressedBg else Color.Transparent)
                .testTag("$tag-word")
                .padding(horizontal = 8.dp),
        ) {
            Text(
                text = label,
                style = HapiTypography.wholeLines(HapiTypography.caption).copy(fontWeight = FontWeight.SemiBold),
                color = ink,
                maxLines = 1,
            )
        }
    }
}
