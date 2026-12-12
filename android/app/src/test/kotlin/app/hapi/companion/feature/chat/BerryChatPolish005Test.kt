package app.hapi.companion.feature.chat

import androidx.compose.material3.Surface
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.hapi.companion.R
import app.hapi.companion.ui.components.HapiIcons
import app.hapi.companion.ui.theme.HapiTheme
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "en-rUS-w412dp-h915dp-xxhdpi")
class BerryChatPolish005Test {

    @get:Rule val compose = createComposeRule()

    @Test
    fun `jump to latest button never shows when already at bottom`() {
        assertFalse(
            shouldShowJumpToLatestButton(
                targetMessageId = null,
                followsTail = false,
                awayFromBottom = false,
                requiresLatestReset = false,
                jumpingLatest = false,
                unseenCount = 0,
            ),
            "overscrolling downward while already at bottom must not show the jump button",
        )
        assertTrue(
            shouldShowJumpToLatestButton(
                targetMessageId = null,
                followsTail = false,
                awayFromBottom = true,
                requiresLatestReset = false,
                jumpingLatest = false,
                unseenCount = 0,
            ),
            "scrolling away from bottom must show the jump button",
        )
        assertTrue(
            shouldShowJumpToLatestButton(
                targetMessageId = null,
                followsTail = true,
                awayFromBottom = false,
                requiresLatestReset = false,
                jumpingLatest = false,
                unseenCount = 2,
            ),
            "unseen messages badge must still show",
        )
    }

    @Test
    fun `opening chat overflow menu does not shift top bar icons`() {
        var filesDesc = ""
        var actionsDesc = ""
        var renameLabel = ""
        compose.setContent {
            filesDesc = stringResource(R.string.chat_open_files)
            actionsDesc = stringResource(R.string.chat_session_actions)
            renameLabel = stringResource(R.string.sessions_action_rename)
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface {
                    ChatHeader(
                        header = ChatHeaderUi(title = "Test Chat", active = true, thinking = false, hasWorkspacePath = true),
                        reconnecting = false,
                        onBack = {},
                        onRetry = {},
                    ) {
                        HeaderAction(
                            icon = HapiIcons.Files,
                            contentDescription = filesDesc,
                            onClick = {},
                        )
                        SessionOverflowMenu(
                            active = true,
                            onRename = {},
                            onReopen = {},
                            onDelete = {},
                        )
                    }
                }
            }
        }
        compose.waitForIdle()

        val filesBefore = compose.onNodeWithContentDescription(filesDesc).fetchSemanticsNode().boundsInRoot
        val moreBefore = compose.onNodeWithContentDescription(actionsDesc).fetchSemanticsNode().boundsInRoot

        compose.onNodeWithContentDescription(actionsDesc).performClick()
        compose.waitForIdle()
        compose.onNodeWithText(renameLabel).assertExists()

        val filesOpen = compose.onNodeWithContentDescription(filesDesc).fetchSemanticsNode().boundsInRoot
        val moreOpen = compose.onNodeWithContentDescription(actionsDesc).fetchSemanticsNode().boundsInRoot

        assertTrue(
            abs(filesBefore.left - filesOpen.left) <= 0.5f,
            "files icon shifted when overflow menu opened: before=${filesBefore.left}, open=${filesOpen.left}",
        )
        assertTrue(
            abs(moreBefore.left - moreOpen.left) <= 0.5f,
            "more icon shifted when overflow menu opened: before=${moreBefore.left}, open=${moreOpen.left}",
        )
    }

    @Test
    fun `sending status label has no trailing ellipsis`() {
        var label = ""
        compose.setContent {
            label = stringResource(R.string.send_status_sending)
        }
        compose.waitForIdle()
        assertEquals("Sending", label)
        assertFalse(label.contains('…'))
        assertFalse(label.contains("..."))
    }
}
