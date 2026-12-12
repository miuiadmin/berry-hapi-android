package app.hapi.companion.ui.theme

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * Unified Berry-HAPI visual surface, shape, shadow, and motion specification
 * shared across dialogs, floating menus, popovers, bottom sheets, toasts,
 * drawers, and grouped settings pages.
 *
 * Key invariants:
 * - Never derive light-mode chip fills via `tokens.subtleBg.copy(alpha = ...)`
 *   because `HapiTokensLight.subtleBg` is semi-transparent black (`alpha = 0.04f`);
 *   overwriting alpha turns it into dark gray/black. Always use [iconChipFill].
 * - Dialogs and floating popups never darken or blur the window behind them
 *   (no `FLAG_DIM_BEHIND`, no `FLAG_BLUR_BEHIND` layering seam).
 */
object BerrySurfaceSpec {
    /** Centered modal dialogs (`HapiAlertDialog`, `HapiChoiceDialog`, `ThreadSidePanel` leading edge). */
    val DialogCorner: Dp = 28.dp
    val DialogShape = RoundedCornerShape(DialogCorner)

    /** Floating menus, popovers, date picker, schedule picker, and grouped settings cards. */
    val CardCorner: Dp = 24.dp
    val CardShape = RoundedCornerShape(CardCorner)

    /** Compact floating cards: toasts, callouts, suggestion popups, inline drawers. */
    val FloatingCorner: Dp = 20.dp
    val FloatingShape = RoundedCornerShape(FloatingCorner)

    /** Interactive rows, dialog buttons, text fields, error banners, and choice tiles. */
    val ControlCorner: Dp = 14.dp
    val ControlShape = RoundedCornerShape(ControlCorner)

    /** Rounded-square icon containers inside action menus and pickers. */
    val IconChipSize: Dp = 32.dp
    val IconChipCorner: Dp = 10.dp
    val IconChipShape = RoundedCornerShape(IconChipCorner)

    /** Soft grouped canvas behind white cards (Settings hub & subpages). */
    fun groupedCanvas(tokens: HapiTokenSet): Color =
        if (tokens.isDark) tokens.bg else Color(0xFFF6F7F8)

    /** Elevated card/dialog/menu surface fill. */
    fun elevatedSurface(tokens: HapiTokenSet): Color = tokens.dialogBg

    /** Whisper-thin 0.5dp perimeter stroke separating floating cards from bright/dark canvases. */
    fun whisperRim(tokens: HapiTokenSet): Color =
        if (tokens.isDark) Color.White.copy(alpha = 0.10f) else Color.Black.copy(alpha = 0.05f)

    /** Soft inset hairline divider between rows inside a grouped card or menu. */
    fun insetDivider(tokens: HapiTokenSet): Color =
        tokens.divider.copy(alpha = if (tokens.isDark) 0.65f else 0.50f)

    /**
     * Soft pale-gray (light) / frosted-slate (dark) rounded-square chip behind
     * menu & sheet action icons. Explicitly built from pure white/black alpha
     * so light mode stays whisper-light (`#F1F1F1` over white), never black.
     */
    fun iconChipFill(tokens: HapiTokenSet, destructive: Boolean = false): Color = when {
        destructive -> HapiPalette.red500.copy(alpha = if (tokens.isDark) 0.16f else 0.10f)
        tokens.isDark -> Color.White.copy(alpha = 0.09f)
        else -> Color.Black.copy(alpha = 0.055f)
    }

    /** Soft circular avatar background for hero headers. */
    fun avatarFill(tokens: HapiTokenSet): Color =
        if (tokens.isDark) Color.White.copy(alpha = 0.12f) else Color(0xFFE5E7EB)

    /** Soft pill badge fill next to hero titles (e.g. version / role chip). */
    fun badgeFill(tokens: HapiTokenSet): Color =
        if (tokens.isDark) Color.White.copy(alpha = 0.10f) else Color(0xFFECEEEF)

    /** Diffuse ambient shadow tint. */
    fun shadowAmbient(tokens: HapiTokenSet): Color =
        Color.Black.copy(alpha = if (tokens.isDark) 0.42f else 0.10f)

    /** Diffuse spot shadow tint. */
    fun shadowSpot(tokens: HapiTokenSet): Color =
        Color.Black.copy(alpha = if (tokens.isDark) 0.52f else 0.14f)

    /** Snappy, damped iOS-like spring for floating overlays, toasts, menus, and dialogs. */
    fun <T> iosOverlaySpring(dampingRatio: Float = 0.80f, stiffness: Float = 440f): SpringSpec<T> =
        spring(dampingRatio = dampingRatio, stiffness = stiffness)
}
