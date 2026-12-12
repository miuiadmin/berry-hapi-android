package app.hapi.companion.ui.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Surface
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.hapi.companion.ui.theme.HapiTheme
import app.hapi.companion.ui.theme.HapiTypography
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * P7c: the reading rhythm of a markdown message, measured on the phone it is read
 * on.
 *
 * The web stacks blocks with collapsed CSS margins (10px between paragraphs, a
 * `p + ul` special case, a heading with no space under it); a browser at a desk
 * reads fine that way. A phone at arm's length does not: it wants more air
 * between paragraphs, a heading that owns its section, and a list whose items are
 * further apart than the 6px a desktop grid gives them. These are the numbers of
 * that decision ([MarkdownMetrics], [headingMetrics]), measured through the
 * bounds the layout actually produced.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-xxhdpi")
class MarkdownReadingRhythmTest {

    @get:Rule val compose = createComposeRule()

    /** The device density the layout ran at, so dp can be compared with measured px. */
    private var density: Density = Density(1f)

    private fun mount(markdown: String) {
        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false, oled = false) {
                density = LocalDensity.current
                Surface { Box { Markdown(markdown) } }
            }
        }
        compose.waitForIdle()
    }

    private fun px(dp: Float): Float = with(density) { dp.dp.toPx() }

    private fun topOf(text: String): Float =
        compose.onNodeWithText(text).fetchSemanticsNode().positionInRoot.y

    private fun heightOf(text: String): Float =
        compose.onNodeWithText(text).fetchSemanticsNode().size.height.toFloat()

    /** The gap between the bottom of [above] and the top of [below]. */
    private fun gap(above: String, below: String): Float = topOf(below) - (topOf(above) + heightOf(above))

    @Test
    fun `two paragraphs are the reading gap apart`() {
        mount("First paragraph.\n\nSecond paragraph.")
        assertNear(px(MarkdownMetrics.TextGap.value), gap("First paragraph.", "Second paragraph."))
    }

    @Test
    fun `text before a list keeps the wider break`() {
        mount("Intro line.\n\n- one\n- two")
        assertNear(px(MarkdownMetrics.TextToBlockGap.value), gap("Intro line.", "one"))
    }

    @Test
    fun `a heading sits under its space above and hugs its section below`() {
        mount("Before it.\n\n## A section\n\nThe text of the section.")
        val heading = headingMetrics(2)
        // Above: the larger of the paragraph's gap and the heading's own space.
        assertNear(px(maxOf(MarkdownMetrics.TextGap.value, heading.top.value)), gap("Before it.", "A section"))
        // Below: the heading's own, smaller, bottom margin — the title belongs to
        // the paragraph it introduces instead of floating between the two.
        assertTrue(heading.bottom.value < MarkdownMetrics.TextGap.value)
        assertNear(px(heading.bottom.value), gap("A section", "The text of the section."))
    }

    @Test
    fun `headings are bigger than the body and grow with the level above it`() {
        val sizes = (1..6).map { headingFontSizeSp(it) }
        // Paseo stepped hierarchy relative to 15sp body: H1 1.55x .. H6 0.93x, all Bold, 1.3x line height.
        assertEquals(sizes.sortedDescending(), sizes)
        assertTrue(abs(sizes[0] - 23.25f) < 0.01f, "H1 1.55x: ${sizes[0]}sp")
        assertTrue(abs(sizes[1] - 20.25f) < 0.01f, "H2 1.35x: ${sizes[1]}sp")
        assertTrue(abs(sizes[2] - 17.7f) < 0.01f, "H3 1.18x: ${sizes[2]}sp")
        assertTrue(abs(sizes[3] - 16.05f) < 0.01f, "H4 1.07x: ${sizes[3]}sp")
        assertTrue(abs(sizes[4] - 15.0f) < 0.01f, "H5 1.0x: ${sizes[4]}sp")
        assertTrue(abs(sizes[5] - 13.95f) < 0.01f, "H6 0.93x: ${sizes[5]}sp")
        assertTrue((1..6).all { headingMetrics(it).fontWeight == FontWeight.Bold })
        assertTrue((1..6).all { abs(headingLineHeightSp(it) - headingFontSizeSp(it) * 1.3f) < 0.01f })
        assertTrue((1..5).none { headingMetrics(it).muted })
        assertTrue(headingMetrics(6).muted, "H6 uses muted ink")
        // The scale is relative, so a reader's larger body text takes the headings
        // with it instead of leaving them behind.
        assertTrue(headingFontSizeSp(1, bodySizeSp = 18f) > headingFontSizeSp(1, bodySizeSp = 15f))
        // The room above a heading grows with its rank, the room below stays tight.
        val tops = (1..6).map { headingMetrics(it).top.value }
        assertEquals(tops.sortedDescending(), tops)
        assertEquals(listOf(20f, 16f, 14f, 12f, 10f, 10f), tops)
        assertEquals(listOf(6f, 5f, 4f, 4f, 3f, 3f), (1..6).map { headingMetrics(it).bottom.value })
        // H1 and H2 tighten tracking to -0.02em for crisp long-form hierarchy.
        assertEquals((-0.02).em, headingMetrics(1).letterSpacing)
        assertEquals((-0.02).em, headingMetrics(2).letterSpacing)
    }

    @Test
    fun `unified paseo block metrics and 1_45x reading body line height stay consistent`() {
        assertEquals(12.dp, MarkdownMetrics.TextGap)
        assertEquals(12.dp, MarkdownMetrics.TextToBlockGap)
        assertEquals(12.dp, MarkdownMetrics.BlockGap)
        assertEquals(4.dp, MarkdownMetrics.ListItemGap)
        val readingBody = markdownReadingBodyStyle(HapiTypography.body)
        assertEquals(15.sp, readingBody.fontSize)
        assertTrue(abs(readingBody.lineHeight.value - 21.75f) < 0.01f, "expected 21.75sp but was ${readingBody.lineHeight}")
    }

    @Test
    fun `list items keep compact paseo vertical spacing`() {
        mount("- first item\n- second item")
        assertNear(px(MarkdownMetrics.ListItemGap.value), gap("first item", "second item"))
    }

    private fun assertNear(expected: Float, actual: Float) {
        assertTrue(abs(expected - actual) <= 1.5f, "expected ${expected}px but was ${actual}px")
    }
}
