package app.hapi.companion.ui.markdown

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.hapi.companion.ui.components.LocalReducedMotion
import app.hapi.companion.ui.theme.HapiTheme
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

/**
 * Coverage for Berry's Markdown reading upgrades: GFM checkboxes, GFM alert
 * callouts and nested blockquotes, wide tables with zebra/scroll/alignment,
 * CodeBlock copy confirmation + inline expand/collapse, and four-locale parity
 * for `strings_berry_markdown.xml`.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-xxhdpi")
class BerryMarkdownFeaturesTest {

    @get:Rule val compose = createComposeRule()

    private fun mountMarkdown(markdown: String, maxWidthDp: Int = 380) {
        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false, oled = false) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Surface {
                        Box(Modifier.width(maxWidthDp.dp)) {
                            Markdown(markdown)
                        }
                    }
                }
            }
        }
        compose.waitForIdle()
    }

    // -------------------------------------------------------- GFM Checkbox --

    @Test
    fun `gfm task list renders checked and unchecked checkbox capsules without raw brackets`() {
        val md = """
            - [x] Ship release notes
            - [ ] Verify dark mode
            - [X] Update changelog
        """.trimIndent()

        val parsed = prepareDocument(md)
        assertEquals(3, parsed.taskMarkers.size)
        assertEquals(2, parsed.taskMarkers.values.count { it })
        assertEquals(1, parsed.taskMarkers.values.count { !it })

        mountMarkdown(md)

        compose.onAllNodesWithTag("md-task-checkbox-checked", useUnmergedTree = true).assertCountEquals(2)
        compose.onAllNodesWithTag("md-task-checkbox-unchecked", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithText("Ship release notes").assertIsDisplayed()
        compose.onNodeWithText("Verify dark mode").assertIsDisplayed()
        compose.onNodeWithText("Update changelog").assertIsDisplayed()
        compose.onAllNodesWithText("[x]", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("[ ]", substring = true).assertCountEquals(0)

        compose.onNodeWithTag("md-task-checkbox-unchecked", useUnmergedTree = true)
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "Incomplete"))
    }

    // --------------------------------------------------- GFM Alerts/Callouts --

    @Test
    fun `gfm alerts render semantic callout cards with titles and stripped markers`() {
        val md = """
            > [!NOTE]
            > Useful note body.

            > [!TIP]
            > Helpful tip body.

            > [!IMPORTANT]
            > Key architecture detail.

            > [!WARNING]
            > Careful with migrations.

            > [!CAUTION]
            > Irreversible operation.
        """.trimIndent()

        val parsed = prepareDocument(md)
        assertEquals(
            setOf(
                MarkdownCalloutKind.NOTE,
                MarkdownCalloutKind.TIP,
                MarkdownCalloutKind.IMPORTANT,
                MarkdownCalloutKind.WARNING,
                MarkdownCalloutKind.CAUTION,
            ),
            parsed.callouts.values.toSet(),
        )

        mountMarkdown(md)

        for ((tag, title, body) in listOf(
            Triple("md-callout-note", "Note", "Useful note body."),
            Triple("md-callout-tip", "Tip", "Helpful tip body."),
            Triple("md-callout-important", "Important", "Key architecture detail."),
            Triple("md-callout-warning", "Warning", "Careful with migrations."),
            Triple("md-callout-caution", "Caution", "Irreversible operation."),
        )) {
            compose.onNodeWithTag(tag, useUnmergedTree = true).assertIsDisplayed()
            compose.onNodeWithText(title).assertIsDisplayed()
            compose.onNodeWithText(body).assertIsDisplayed()
        }
        compose.onAllNodesWithText("[!NOTE]", substring = true).assertCountEquals(0)
        compose.onAllNodesWithText("[!WARNING]", substring = true).assertCountEquals(0)
    }

    @Test
    fun `nested blockquotes render distinct outer and nested quote containers`() {
        val md = """
            > Outer quote line
            >
            > > Inner nested quote
        """.trimIndent()

        mountMarkdown(md)

        compose.onNodeWithTag("md-blockquote", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("md-blockquote-nested", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Outer quote line").assertIsDisplayed()
        compose.onNodeWithText("Inner nested quote").assertIsDisplayed()
    }

    // ----------------------------------------------------------- Rich Table --

    @Test
    fun `wide table renders header, zebra data rows, column alignment and horizontal scroll`() {
        val md = """
            | Service | Endpoint Path | Latency | Status |
            | :--- | :---: | ---: | :--- |
            | Gateway | /v1/messages/stream/primary | 12 ms | Healthy |
            | Worker | /v1/jobs/background/runner | 24 ms | Running |
            | Indexer | /v1/search/documents/batch | 31 ms | Idle |
            | Archive | /v1/snapshots/nightly/sync | 45 ms | Queued |
        """.trimIndent()

        mountMarkdown(md, maxWidthDp = 240)

        compose.onNodeWithTag("md-table", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("md-table-scroll", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("md-table-header-0", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("md-table-row-1", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("md-table-row-2", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("md-table-row-3", useUnmergedTree = true).assertExists()
        compose.onNodeWithTag("md-table-row-4", useUnmergedTree = true).assertExists()

        // The 4-column table's measured row width exceeds the 240dp viewport so horizontalScroll engages.
        val tableWidth = compose.onNodeWithTag("md-table", useUnmergedTree = true)
            .fetchSemanticsNode().size.width
        val headerRowWidth = compose.onNodeWithTag("md-table-header-0", useUnmergedTree = true)
            .fetchSemanticsNode().size.width
        assertTrue(headerRowWidth > tableWidth, "wide table should overflow container for horizontal scroll ($headerRowWidth vs $tableWidth)")
    }

    // ----------------------------------------------- CodeBlock copy & expand --

    @Test
    fun `code block badge is canonical lowercase and copy shows copied state then auto reverts`() {
        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false, oled = false) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Surface {
                        CodeBlock(
                            code = "val answer = 42",
                            language = "Kotlin",
                            compact = false,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        // Badge normalizes language to lowercase pill.
        compose.onNodeWithTag("code-lang-badge", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("kotlin").assertIsDisplayed()

        // Pause auto-advance before clicking so we can assert both the transient
        // "Copied" pill and its automatic revert after CODE_COPY_REVERT_MS.
        compose.mainClock.autoAdvance = false
        compose.onNodeWithTag("code-copy-button", useUnmergedTree = true).performClick()
        // Flush GlobalSnapshotManager on the main looper, then pump one frame to recompose.
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.onNodeWithText("Copied", useUnmergedTree = true).assertIsDisplayed()

        // After 2s revert window, flush snapshot and recompose back to idle copy icon state.
        compose.mainClock.advanceTimeBy(CODE_COPY_REVERT_MS + 100L)
        compose.waitForIdle()
        compose.mainClock.advanceTimeByFrame()
        compose.onAllNodesWithText("Copied", useUnmergedTree = true).assertCountEquals(0)
    }

    @Test
    fun `collapsed long code block expands in place on tap and collapses back`() {
        val longCode = (1..24).joinToString("\n") { "line $it" }
        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false, oled = false) {
                CompositionLocalProvider(LocalReducedMotion provides true) {
                    Surface {
                        CodeBlock(
                            code = longCode,
                            language = "text",
                            collapseLongContent = true,
                            collapsedHeight = 160.dp,
                            showActions = true,
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("code-truncated", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Show all (24 lines)").assertIsDisplayed()

        compose.onNodeWithTag("code-truncated", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.onAllNodesWithTag("code-truncated", useUnmergedTree = true).assertCountEquals(0)
        compose.onNodeWithTag("code-collapse", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Collapse").assertIsDisplayed()

        compose.onNodeWithTag("code-collapse", useUnmergedTree = true).performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("code-truncated", useUnmergedTree = true).assertIsDisplayed()
    }

    // -------------------------------------------- Four-locale string parity --

    @Test
    fun `berry markdown string resource tables have identical keys across all four locales`() {
        val start = File(System.getProperty("user.dir")).absoluteFile
        val resDir = generateSequence(start) { it.parentFile }
            .flatMap { sequenceOf(it.resolve("src/main/res"), it.resolve("android/app/src/main/res")) }
            .firstOrNull { it.resolve("values/strings_berry_markdown.xml").isFile }
            ?: error("Unable to locate strings_berry_markdown.xml from $start")

        val formatSpecifier = Regex("""%%|%(?:[1-9]\d*\${'$'})?[-#+ 0,(<]*\d*(?:\.\d+)?(?:[tT][A-Za-z]|[A-Za-z])""")
        fun loadStrings(localeDir: String): Map<String, String> {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }.newDocumentBuilder().parse(resDir.resolve("$localeDir/strings_berry_markdown.xml")).documentElement
            val nodes = (0 until doc.childNodes.length)
                .mapNotNull { doc.childNodes.item(it) as? Element }
                .filter { it.tagName == "string" }
            val map = nodes.associate { it.getAttribute("name") to it.textContent }
            assertEquals(nodes.size, map.size, "Duplicate keys in $localeDir")
            return map
        }
        fun argsOf(text: String): List<String> =
            formatSpecifier.findAll(text).map { it.value }.filterNot { it == "%%" }.sorted().toList()

        val base = loadStrings("values")
        assertTrue(base.isNotEmpty(), "Default locale table must not be empty")
        for (locale in listOf("values-zh-rCN", "values-ja", "values-ru")) {
            val localized = loadStrings(locale)
            assertEquals(base.keys, localized.keys, "Key mismatch in $locale")
            for ((key, defaultVal) in base) {
                val translated = localized.getValue(key)
                assertTrue(translated.isNotBlank(), "$key is blank in $locale")
                assertEquals(argsOf(defaultVal), argsOf(translated), "$key format args in $locale")
            }
        }
    }
}
