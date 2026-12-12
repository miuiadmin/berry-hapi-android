package app.hapi.companion.ui.components

import android.animation.ValueAnimator
import android.content.Context
import android.database.ContentObserver
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.View
import android.view.Window
import android.view.WindowManager
import androidx.annotation.RequiresApi
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.InfiniteRepeatableSpec
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.DialogWindowProvider

/**
 * Navigation and popup motion for the native Android client (fork-only):
 *
 * - Page transitions slide horizontally like iOS `UINavigationController`
 *   (push slides the incoming page in from the right while the outgoing page
 *   glides a third to the left; pop reverses it with the dismissed page
 *   sliding off on top) with zero opacity fade.
 * - Dialogs and popups strip Android's default fading window animation and
 *   open with a brisk scale spring instead of fading in.
 *
 * Both are skipped when the device asks for reduced motion (P6f): see
 * [LocalReducedMotion] and [rememberReducedMotion].
 */
internal object HapiMotion {
    /** iOS-style ease-out curve (`cubic-bezier(0.32, 0.72, 0, 1)`). */
    val PageEasing: Easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
    const val PAGE_DURATION_MS = 320

    /** Material 3 Expressive fast spatial spring (tactile press, switch travel, small controls). */
    fun <T> expressiveSpatialFast(
        reduced: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> =
        if (reduced) {
            snap()
        } else {
            spring(
                dampingRatio = 0.6f,
                stiffness = 800f,
                visibilityThreshold = visibilityThreshold,
            )
        }

    /** Material 3 Expressive default spatial spring (containers, toast settle-back, predictive pop scale). */
    fun <T> expressiveSpatialDefault(
        reduced: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> =
        if (reduced) {
            snap()
        } else {
            spring(
                dampingRatio = 0.8f,
                stiffness = 380f,
                visibilityThreshold = visibilityThreshold,
            )
        }

    /** Material 3 Expressive default effects spring (critically damped, zero overshoot for alpha/color). */
    fun <T> expressiveEffectsDefault(
        reduced: Boolean = false,
        visibilityThreshold: T? = null,
    ): FiniteAnimationSpec<T> =
        if (reduced) {
            snap()
        } else {
            spring(
                dampingRatio = Spring.DampingRatioNoBouncy,
                stiffness = 1600f,
                visibilityThreshold = visibilityThreshold,
            )
        }

    /** The push/pop slide; [reduced] makes the page arrive and leave in one frame. */
    fun pageOffsetSpec(reduced: Boolean = false): FiniteAnimationSpec<IntOffset> =
        if (reduced) snap() else tween(PAGE_DURATION_MS, easing = PageEasing)

    /** Push: incoming page slides in from the right; no opacity fade. */
    fun pushEnter(reduced: Boolean = false): EnterTransition =
        if (reduced) EnterTransition.None else slideInHorizontally(pageOffsetSpec()) { width -> width }

    /** Push: outgoing page glides left one-third of its width; no opacity fade. */
    fun pushExit(reduced: Boolean = false): ExitTransition =
        if (reduced) ExitTransition.None else slideOutHorizontally(pageOffsetSpec()) { width -> -(width / 3) }

    /**
     * Pop: returning page glides back from one-third left; no opacity fade.
     * When [predictiveBack] is enabled, pairs the slide with a subtle 0.95 -> 1.0
     * Material 3 Expressive spring scale-in.
     */
    fun popEnter(reduced: Boolean = false, predictiveBack: Boolean = false): EnterTransition = when {
        reduced -> EnterTransition.None
        predictiveBack -> slideInHorizontally(pageOffsetSpec()) { width -> -(width / 3) } +
            scaleIn(
                animationSpec = expressiveSpatialDefault(reduced = false),
                initialScale = 0.95f,
            )
        else -> slideInHorizontally(pageOffsetSpec()) { width -> -(width / 3) }
    }

    /**
     * Pop: dismissed page slides off to the right; no opacity fade.
     * When [predictiveBack] is enabled, pairs the slide with a subtle 1.0 -> 0.90
     * Material 3 Expressive spring scale-out.
     */
    fun popExit(reduced: Boolean = false, predictiveBack: Boolean = false): ExitTransition = when {
        reduced -> ExitTransition.None
        predictiveBack -> slideOutHorizontally(pageOffsetSpec()) { width -> width } +
            scaleOut(
                animationSpec = expressiveSpatialDefault(reduced = false),
                targetScale = 0.90f,
            )
        else -> slideOutHorizontally(pageOffsetSpec()) { width -> width }
    }

    /** Brisk iOS-style scale spring for dialogs and anchored menus (no fade); instant when [reduced]. */
    fun popupScaleSpec(reduced: Boolean = false): FiniteAnimationSpec<Float> =
        if (reduced) {
            snap()
        } else {
            spring(
                dampingRatio = 0.82f,
                stiffness = 520f,
            )
        }
}

/**
 * Whether the app animates at all. `true` means every page push, dialog spring
 * and endless spinner/spinner-like loop is drawn at its resting frame instead.
 *
 * Set once per composition from the device ([rememberReducedMotion] is what
 * readers use); a test, a preview or a future in-app switch can provide it
 * directly, and the device's own answer still wins — see [rememberReducedMotion].
 */
val LocalReducedMotion = compositionLocalOf { false }

/**
 * The device's own answer: "Remove animations" (or the animator duration
 * scale at 0) in the accessibility settings, and `ValueAnimator` having been
 * switched off system-wide. Watched while the app runs, so flipping the switch
 * in Settings takes effect without a restart.
 */
@Composable
fun rememberSystemReducedMotion(): Boolean {
    val context = LocalContext.current
    var reduced by remember(context) { mutableStateOf(systemReducedMotion(context)) }
    DisposableEffect(context) {
        val resolver = context.contentResolver
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                reduced = systemReducedMotion(context)
            }
        }
        resolver.registerContentObserver(
            Settings.Global.getUriFor(Settings.Global.ANIMATOR_DURATION_SCALE),
            false,
            observer,
        )
        // `ValueAnimator.areAnimatorsEnabled()` can also be turned off by the
        // platform; the same setting is what an app can watch for it.
        reduced = systemReducedMotion(context)
        onDispose { resolver.unregisterContentObserver(observer) }
    }
    return reduced
}

/** [Settings.Global.ANIMATOR_DURATION_SCALE] at 0, or animators off system-wide. */
internal fun systemReducedMotion(context: Context): Boolean {
    val scale = Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f,
    )
    return scale == 0f || !ValueAnimator.areAnimatorsEnabled()
}

/**
 * What every animation in the app asks: an ancestor's [LocalReducedMotion], or
 * the device's own answer when nothing provided it (a dialog in a test host, a
 * preview). Either says reduced, and the motion is gone.
 */
@Composable
fun rememberReducedMotion(): Boolean = LocalReducedMotion.current || rememberSystemReducedMotion()

/**
 * Hand the device's answer to everything below: the app's root wraps its
 * pages in this once, so [LocalReducedMotion] holds the live value.
 */
@Composable
fun ProvideReducedMotion(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalReducedMotion provides rememberSystemReducedMotion(), content = content)
}

/**
 * An endless float animation, unless the device asks for reduced motion — then
 * no transition is created at all (not a stopped one: the frame is simply the
 * resting one, [initialValue]) and nothing ticks.
 */
@Composable
fun rememberInfiniteFloat(
    label: String,
    initialValue: Float,
    targetValue: Float,
    animationSpec: InfiniteRepeatableSpec<Float>,
): Float {
    if (rememberReducedMotion()) return initialValue
    val transition = rememberInfiniteTransition(label = label)
    val value by transition.animateFloat(
        initialValue = initialValue,
        targetValue = targetValue,
        animationSpec = animationSpec,
        label = "$label-value",
    )
    return value
}

/**
 * Tailwind's `animate-spin`: a full turn over [periodMillis] in a straight
 * line. At rest (reduced motion) the angle is 0 and the glyph stands still —
 * the state it draws is also said in words beside it.
 */
@Composable
fun rememberSpinnerTurns(label: String, periodMillis: Int = 1_000): Float =
    rememberInfiniteFloat(
        label = label,
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(periodMillis, easing = LinearEasing)),
    )

/** Tailwind's `animate-pulse`: [from] down to [to] and back; at rest it stays at [from]. */
@Composable
fun rememberPulseAlpha(
    label: String,
    from: Float = 1f,
    to: Float = 0.5f,
    periodMillis: Int = 1_000,
    easing: Easing = LinearEasing,
): Float = rememberInfiniteFloat(
    label = label,
    initialValue = from,
    targetValue = to,
    animationSpec = infiniteRepeatable(tween(periodMillis, easing = easing), RepeatMode.Reverse),
)

/** A loop from 0 to 1 restarted every [periodMillis] (a halo growing, stripes drifting); 0 at rest. */
@Composable
fun rememberLoopFraction(
    label: String,
    periodMillis: Int,
    easing: Easing = LinearEasing,
): Float = rememberInfiniteFloat(
    label = label,
    initialValue = 0f,
    targetValue = 1f,
    animationSpec = infiniteRepeatable(tween(periodMillis, easing = easing)),
)

/**
 * Strips the Android framework's default dialog window animation (which fades
 * the whole window in and out) so Compose's own non-fade scale/slide motion
 * drives the dialog instead. No-op under Robolectric where no dialog window exists.
 */
@Composable
internal fun DisableDialogWindowAnimation() {
    val view = LocalView.current
    SideEffect {
        (view.parent as? DialogWindowProvider)?.window?.setWindowAnimations(0)
    }
}

internal const val DIALOG_BLUR_RADIUS_DP = 22
internal const val DIALOG_BLUR_DIM_AMOUNT = 0.36f
internal const val DIALOG_FALLBACK_DIM_AMOUNT = 0.5f

/**
 * Applies the dialog window scrim: on API 31+ when cross-window blur is
 * enabled by the system, enables `FLAG_BLUR_BEHIND` with a 22dp blur radius
 * and a softer `0.36f` dim so the blurred backdrop breathes through; otherwise
 * falls back to the web's `0.5f` dim.
 *
 * Fully guarded with [runCatching] so Robolectric and quirky OEM window
 * managers never throw.
 */
@Composable
internal fun WebDialogScrim() {
    val view = LocalView.current
    val density = LocalDensity.current
    val blurRadiusPx = remember(density) { with(density) { DIALOG_BLUR_RADIUS_DP.dp.roundToPx() } }
    SideEffect {
        applyWebDialogScrim(view, blurRadiusPx)
    }
}

internal fun applyWebDialogScrim(view: View, blurRadiusPx: Int) {
    runCatching {
        val window = (view.parent as? DialogWindowProvider)?.window ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            applyWebDialogScrimApi31(window, view.context, blurRadiusPx)
        } else {
            window.setDimAmount(DIALOG_FALLBACK_DIM_AMOUNT)
        }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun applyWebDialogScrimApi31(window: Window, context: Context, blurRadiusPx: Int) {
    runCatching {
        val windowManager = window.windowManager
            ?: context.getSystemService(WindowManager::class.java)
        val blurEnabled = windowManager?.isCrossWindowBlurEnabled == true
        applyWindowScrimConfig(window, blurRadiusPx, blurEnabled)
    }.onFailure {
        runCatching { window.setDimAmount(DIALOG_FALLBACK_DIM_AMOUNT) }
    }
}

@RequiresApi(Build.VERSION_CODES.S)
internal fun applyWindowScrimConfig(
    window: Window,
    blurRadiusPx: Int,
    crossWindowBlurEnabled: Boolean,
) {
    if (crossWindowBlurEnabled && blurRadiusPx > 0) {
        window.addFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val attrs = window.attributes
        if (attrs != null) {
            attrs.blurBehindRadius = blurRadiusPx
            window.attributes = attrs
        }
        window.setDimAmount(DIALOG_BLUR_DIM_AMOUNT)
    } else {
        window.clearFlags(WindowManager.LayoutParams.FLAG_BLUR_BEHIND)
        val attrs = window.attributes
        if (attrs != null) {
            attrs.blurBehindRadius = 0
            window.attributes = attrs
        }
        window.setDimAmount(DIALOG_FALLBACK_DIM_AMOUNT)
    }
}

/**
 * Springs a dialog or popup from [initialScale] to `1f` on first composition,
 * with full opacity throughout (no fade). Under reduced motion the popup is
 * simply at its full size from the first frame.
 */
@Composable
internal fun rememberIosPopupScale(initialScale: Float = 0.92f): Float {
    val reduced = rememberReducedMotion()
    if (reduced) return 1f
    var shown by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { shown = true }
    val scale by animateFloatAsState(
        targetValue = if (shown) 1f else initialScale,
        animationSpec = HapiMotion.popupScaleSpec(),
        label = "ios-popup-scale",
    )
    return scale
}
