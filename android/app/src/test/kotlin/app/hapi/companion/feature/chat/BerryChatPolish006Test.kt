package app.hapi.companion.feature.chat

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.hapi.companion.feature.chat.blocks.AgentReasoningBlockView
import app.hapi.companion.feature.chat.blocks.UserTextBlockView
import app.hapi.companion.feature.chat.blocks.previewToolCall
import app.hapi.companion.ui.markdown.InlineMathBitmaps
import app.hapi.companion.ui.markdown.InlineMathMetrics
import app.hapi.companion.ui.markdown.InlineMathRenderer
import app.hapi.companion.ui.markdown.LocalInlineMathRenderer
import app.hapi.companion.ui.markdown.Markdown
import app.hapi.companion.ui.theme.HapiTheme
import app.hapi.data.store.ChatHistoryPagingState
import app.hapi.protocol.chat.AgentReasoningBlock
import app.hapi.protocol.chat.AgentTextBlock
import app.hapi.protocol.chat.ToolGroupBlock
import app.hapi.protocol.chat.ToolGroupingOptions
import app.hapi.protocol.chat.UserTextBlock
import app.hapi.protocol.chat.VisibleChatBlock
import app.hapi.protocol.chat.buildVisibleChatBlocks
import app.hapi.protocol.markdown.MarkdownTransforms
import app.hapi.protocol.markdown.MathBlockNode
import app.hapi.protocol.markdown.MathInlineNode
import app.hapi.protocol.window.MessageMerge
import app.hapi.protocol.window.MessageWindowLogic
import app.hapi.protocol.window.WindowMessage
import app.hapi.protocol.wire.DecryptedMessage
import app.hapi.protocol.wire.MessagesPage
import app.hapi.protocol.wire.TruncatedContentMeta
import kotlinx.coroutines.CompletableDeferred
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import org.commonmark.node.Node
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class BerryChatPolish006Test {

    @get:Rule
    val compose = createComposeRule()

    @Before
    fun setUp() {
        InlineMathBitmaps.clear()
        InlineMathMetrics.clear()
    }

    @After
    fun tearDown() {
        InlineMathBitmaps.clear()
        InlineMathMetrics.clear()
    }

    // ------------------------------------------------- 1. Expand without jump --

    @Test
    fun `expanding a tool group while following tail grows downward without auto-scrolling`() {
        val tools = (1..12).map { i ->
            previewToolCall("tg-$i", "Read", input = mapOf("file_path" to "src/file-$i.kt"))
        }
        val group = buildVisibleChatBlocks(tools, ToolGroupingOptions(hasMoreMessages = false))
            .filterIsInstance<ToolGroupBlock>()
            .single()
        assertFalse(group.defaultOpen)

        val blocks = textRows(0..14) + group + textRows(15..15)
        val listState = LazyListState()
        val reading = TranscriptReadingState(followsTail = true)
        val uiState = mutableStateOf(transcriptState(blocks))

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                Box(Modifier.fillMaxWidth().height(420.dp)) {
                    ChatTranscript(
                        state = uiState.value,
                        paging = ChatHistoryPagingState(),
                        jumpToken = 0L,
                        jumpingLatest = false,
                        onViewport = { _, _ -> },
                        onLayout = { _, _ -> },
                        onRetryHistory = {},
                        onJumpToLatest = {},
                        listState = listState,
                        readingState = reading,
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(reading.followsTail)
            assertFalse(listState.canScrollForward, "should start settled at the tail")
        }

        val headerTag = "tool-group-header-${group.id}"
        val topBefore = compose.onNodeWithTag(headerTag, useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot.top

        compose.onNodeWithTag(headerTag, useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.runOnIdle {
            assertFalse(reading.followsTail, "expanding a card must detach tail-follow")
            assertTrue(listState.canScrollForward, "expanded content must stay below viewport instead of auto-scrolling to bottom")
        }
        val topAfter = compose.onNodeWithTag(headerTag, useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot.top
        assertTrue(
            abs(topAfter - topBefore) <= 2f,
            "tool group header jumped from $topBefore to $topAfter on expand",
        )
    }

    @Test
    fun `expanding a reasoning card while following tail grows downward without auto-scrolling`() {
        val longThinking = (1..24).joinToString("\n\n") { i ->
            "Step $i: inspecting transcript geometry and verifying that expansion grows below the tapped header."
        }
        val reasoning = AgentReasoningBlock(
            id = "reason-tail",
            localId = null,
            createdAt = 15L,
            invokedAt = 15L,
            text = longThinking,
            meta = null,
        )
        val blocks = textRows(0..14) + reasoning + textRows(16..16)
        val listState = LazyListState()
        val reading = TranscriptReadingState(followsTail = true)
        val uiState = mutableStateOf(transcriptState(blocks))

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                Box(Modifier.fillMaxWidth().height(420.dp)) {
                    ChatTranscript(
                        state = uiState.value,
                        paging = ChatHistoryPagingState(),
                        jumpToken = 0L,
                        jumpingLatest = false,
                        onViewport = { _, _ -> },
                        onLayout = { _, _ -> },
                        onRetryHistory = {},
                        onJumpToLatest = {},
                        listState = listState,
                        readingState = reading,
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertTrue(reading.followsTail)
            assertFalse(listState.canScrollForward)
        }

        val topBefore = compose.onNodeWithTag("reasoning-toggle", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot.top

        compose.onNodeWithTag("reasoning-toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("reasoning-body", useUnmergedTree = true).assertIsDisplayed()
        compose.runOnIdle {
            assertFalse(reading.followsTail, "expanding reasoning must detach tail-follow")
            assertTrue(listState.canScrollForward, "expanding reasoning must not auto-scroll to bottom")
        }
        val topAfter = compose.onNodeWithTag("reasoning-toggle", useUnmergedTree = true)
            .assertIsDisplayed()
            .fetchSemanticsNode()
            .boundsInRoot.top
        assertTrue(
            abs(topAfter - topBefore) <= 2f,
            "reasoning header jumped from $topBefore to $topAfter on expand",
        )
    }

    // ------------------------------------- 2. Reasoning pendingFull feedback --

    @Test
    fun `reasoning card with pendingFull shows loading state immediately and triggers ensureFullMessage`() {
        val fetched = mutableListOf<String>()
        val block = AgentReasoningBlock(
            id = "reason-preview-1",
            localId = null,
            createdAt = 1L,
            invokedAt = 1L,
            text = "",
            meta = null,
        )
        val interactions = ChatInteractions(
            flavor = "claude",
            permissionOverrides = emptyMap(),
            resolvePermission = { _, _ -> },
            retryFailedMessage = {},
            ensureFullMessage = { fetched += it },
            isBlockTextPendingFull = { it == "reason-preview-1" },
        )

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalChatInteractions provides interactions) {
                    AgentReasoningBlockView(block = block)
                }
            }
        }
        compose.waitForIdle()
        assertEquals(emptyList(), fetched)

        compose.onNodeWithTag("reasoning-toggle", useUnmergedTree = true).performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("reasoning-body", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("reasoning-loading-full", useUnmergedTree = true).assertIsDisplayed()
        assertEquals(listOf("reason-preview-1"), fetched)
    }

    @Test
    fun `user message block automatically fetches full text when pendingFull is true`() {
        val fetched = mutableListOf<String>()
        val block = UserTextBlock(
            id = "user-preview-1",
            localId = null,
            createdAt = 1L,
            invokedAt = 1L,
            text = "Truncated user prompt prefix...",
            attachments = null,
            status = "sent",
            originalText = null,
            meta = null,
        )
        val interactions = ChatInteractions(
            flavor = "claude",
            permissionOverrides = emptyMap(),
            resolvePermission = { _, _ -> },
            retryFailedMessage = {},
            ensureFullMessage = { fetched += it },
            isBlockTextPendingFull = { it == "user-preview-1" },
        )

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalChatInteractions provides interactions) {
                    UserTextBlockView(block = block)
                }
            }
        }
        compose.waitForIdle()

        assertEquals(listOf("user-preview-1"), fetched)
        compose.onNodeWithText("Truncated user prompt prefix...", substring = true).assertIsDisplayed()
    }

    // ----------------------------- 3. MarkdownMath CJK guard & inline math --

    @Test
    fun `MarkdownMath does not swallow Chinese message with two dollar variables into inline math`() {
        val message = "请帮我检查一下\$VAR1在配置里的定义\n" +
            "这里是一段较长的中文业务说明，用来描述前后两个环境变量的关系，" +
            "确保不会因为包含两个美元符号\$VAR2而被整段吞成空白公式占位符。"
        val doc = MarkdownTransforms.parse(message)
        val inlineMath = collectNodes(doc) { it is MathInlineNode }
        val blockMath = collectNodes(doc) { it is MathBlockNode }

        assertEquals(0, inlineMath.size, "multiline CJK with two dollar vars must stay plain text")
        assertEquals(0, blockMath.size)
    }

    @Test
    fun `inline math renders raw formula text while KaTeX bitmap is still pending`() {
        val pending = CompletableDeferred<ImageBitmap?>()
        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxWidth()) {
                    CompositionLocalProvider(
                        LocalInlineMathRenderer provides InlineMathRenderer { pending.await() },
                    ) {
                        Markdown(text = "Result is \$a^2 + b^2\$ here", modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
        compose.waitForIdle()
        // Exact match hits only the inline placeholder's fallback Text (the outer paragraph is "Result is a^2 + b^2 here").
        compose.onNodeWithText("a^2 + b^2", useUnmergedTree = true).assertIsDisplayed()
        pending.complete(ImageBitmap(24, 12))
        compose.waitForIdle()
        compose.onNodeWithText("a^2 + b^2", useUnmergedTree = true).assertDoesNotExist()
    }

    // --------------------- 4. Duplicate key safety & prepend anchor math -----

    @Test
    fun `ChatTranscript deduplicates duplicate row keys and mounts without crashing`() {
        val duplicateBlocks = listOf(
            AgentTextBlock(id = "dup-row", localId = null, createdAt = 1L, invokedAt = 1L, text = "First copy", meta = null),
            AgentTextBlock(id = "dup-row", localId = null, createdAt = 2L, invokedAt = 2L, text = "Second copy", meta = null),
            AgentTextBlock(id = "chat-history-control", localId = null, createdAt = 3L, invokedAt = 3L, text = "Colliding key", meta = null),
        )
        val rows = buildTranscriptRows(duplicateBlocks)
        assertEquals(3, rows.size)
        assertEquals(3, rows.map { it.key }.distinct().size)
        assertTrue(rows.none { it.key == "chat-history-control" })

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                Box(Modifier.fillMaxWidth().height(420.dp)) {
                    ChatTranscript(
                        state = transcriptState(duplicateBlocks),
                        paging = ChatHistoryPagingState(),
                        jumpToken = 0L,
                        jumpingLatest = false,
                        onViewport = { _, _ -> },
                        onLayout = { _, _ -> },
                        onRetryHistory = {},
                        onJumpToLatest = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("First copy", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Second copy", useUnmergedTree = true).assertIsDisplayed()
    }

    @Test
    fun `computePrependAnchorCorrection computes exact non-negative scroll target when anchored at index 0`() {
        val anchor = TranscriptContentAnchor(key = "m-50", rowIndex = 0, offsetPx = 116)
        val prependedKeys = (30..79).map { "m-$it" }

        val correction = assertNotNull(
            computePrependAnchorCorrection(
                firstVisibleItemIndex = 0,
                anchor = anchor,
                newRowKeys = prependedKeys,
            ),
        )
        assertEquals(21, correction.listIndex)
        assertEquals(0, correction.scrollOffset)
        assertEquals(116, correction.backwardAdjustPx)

        // Negative offsetPx (scrolled past top of item) uses positive scrollOffset and zero backward adjust.
        val negativeOffsetCorrection = assertNotNull(
            computePrependAnchorCorrection(
                firstVisibleItemIndex = 0,
                anchor = TranscriptContentAnchor(key = "m-50", rowIndex = 0, offsetPx = -24),
                newRowKeys = prependedKeys,
            ),
        )
        assertEquals(21, negativeOffsetCorrection.listIndex)
        assertEquals(24, negativeOffsetCorrection.scrollOffset)
        assertEquals(0, negativeOffsetCorrection.backwardAdjustPx)

        // When Compose already anchored on a content row (index >= 1), no correction is needed.
        assertNull(
            computePrependAnchorCorrection(
                firstVisibleItemIndex = 1,
                anchor = anchor,
                newRowKeys = prependedKeys,
            ),
        )
    }

    @Test
    fun `prepending older history from index 0 keeps the visible row anchored and stops nearTop`() {
        val listState = LazyListState(firstVisibleItemIndex = 0, firstVisibleItemScrollOffset = 0)
        val reading = TranscriptReadingState(followsTail = false)
        val uiState = mutableStateOf(transcriptState(textRows(50..89), hasMore = true))
        var latestNeedsOlder = false
        var latestLaidOutVersion = -1L

        compose.setContent {
            HapiTheme(dynamicColor = false) {
                Box(Modifier.fillMaxWidth().height(420.dp)) {
                    ChatTranscript(
                        state = uiState.value,
                        paging = ChatHistoryPagingState(),
                        jumpToken = 0L,
                        jumpingLatest = false,
                        onViewport = { _, needsOlder -> latestNeedsOlder = needsOlder },
                        onLayout = { version, _ -> latestLaidOutVersion = version },
                        onRetryHistory = {},
                        onJumpToLatest = {},
                        listState = listState,
                        readingState = reading,
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(0, listState.firstVisibleItemIndex)
            assertTrue(latestNeedsOlder, "at index 0 with hasMore=true, should initially demand older page")
        }

        // Prepend 30 older rows while LazyColumn is anchored at HISTORY_KEY (index 0).
        compose.runOnIdle {
            uiState.value = uiState.value.copy(
                blocks = textRows(20..89),
                historyVersion = 1L,
                messagesVersion = 1L,
            )
        }
        compose.waitUntil(5_000) { latestLaidOutVersion == 1L }
        compose.waitForIdle()

        compose.runOnIdle {
            assertTrue(
                listState.firstVisibleItemIndex >= 29,
                "expected viewport to stay anchored near m-50 (index ~30), got ${listState.firstVisibleItemIndex}",
            )
            assertTrue(
                listState.layoutInfo.visibleItemsInfo.any { it.key == "m-50" },
                "m-50 must stay visible instead of jumping to m-20",
            )
            assertFalse(latestNeedsOlder, "after prepend anchor restoration, nearTop must stop chaining loads")
        }
    }

    // --------------------- 5. Cache protection & MessageMerge dedupe ---------

    @Test
    fun `applyLatestResponse preserves full local row against previewMode truncated copy and MessageMerge dedupes empty-existing`() {
        fun reasoningWire(id: String, text: String, rowHash: String?, truncated: Boolean) = DecryptedMessage(
            id = id,
            seq = 10L,
            createdAt = 1000L,
            rowHash = rowHash,
            truncatedContent = if (truncated) TruncatedContentMeta(originalBytes = 8192L, fields = listOf("thinking")) else null,
            content = buildJsonObject {
                put("role", "agent")
                put("content", buildJsonObject {
                    put("type", "codex")
                    put("data", buildJsonObject {
                        put("type", "reasoning")
                        put("message", text)
                    })
                })
            },
        )

        val fullLocal = WindowMessage(wire = reasoningWire("r-1", "FULL_REASONING_BODY", "hash-v1", truncated = false))
        val truncatedRemote = WindowMessage(wire = reasoningWire("r-1", "", "hash-v1", truncated = true))
        val initial = MessageWindowLogic.createState("s1").copy(messages = listOf(fullLocal))
        val page = MessagesPage(
            direction = "latest",
            limit = 50,
            epoch = 1L,
            reset = false,
            hasMore = false,
        )

        val applied = MessageWindowLogic.applyLatestResponse(
            previous = initial,
            responseMessages = listOf(truncatedRemote),
            page = page,
            replaceServerRows = true,
            requestBaseline = mapOf(fullLocal.id to fullLocal),
        )
        val kept = applied.messages.single()
        assertNull(kept.wire.truncatedContent, "full cached row must not be downgraded to truncated preview")
        assertTrue(kept.wire.content.toString().contains("FULL_REASONING_BODY"))

        // MessageMerge deduplicates by id even when existing is empty.
        val dup1 = WindowMessage(wire = reasoningWire("r-dup", "first", "h1", truncated = false))
        val dup2 = WindowMessage(wire = reasoningWire("r-dup", "second", "h2", truncated = false))
        val merged = MessageMerge.mergeMessages(emptyList(), listOf(dup1, dup2))
        assertEquals(1, merged.size)
        assertTrue(merged.single().wire.content.toString().contains("second"))
    }

    // ------------------------------------------------------------- helpers --

    private fun textRows(range: IntRange): List<VisibleChatBlock> = range.map { i ->
        AgentTextBlock(
            id = "m-$i",
            localId = null,
            createdAt = i.toLong(),
            invokedAt = i.toLong(),
            text = "Message $i: " + "Steady transcript paragraph content. ".repeat(4),
            meta = null,
        )
    }

    private fun transcriptState(
        blocks: List<VisibleChatBlock>,
        hasMore: Boolean = false,
    ) = ChatUiState(
        sessionId = "polish-006",
        header = ChatHeaderUi("Polish 006", active = true, thinking = false),
        flavor = "claude",
        basePath = null,
        blocks = blocks,
        permissionOverrides = emptyMap(),
        hasMore = hasMore,
        isLoadingOlder = false,
        isSyncingTail = false,
        isInitialLoading = false,
        loadFailed = false,
        warning = null,
        tailRevision = 0,
    )

    private fun collectNodes(root: Node, predicate: (Node) -> Boolean): List<Node> {
        val out = mutableListOf<Node>()
        fun walk(node: Node) {
            var child = node.firstChild
            while (child != null) {
                if (predicate(child)) out += child
                walk(child)
                child = child.next
            }
        }
        walk(root)
        return out
    }
}
