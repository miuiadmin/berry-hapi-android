package app.hapi.companion.feature.sessions

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import app.hapi.companion.ui.theme.HapiTheme
import app.hapi.data.store.BotListState
import app.hapi.protocol.wire.AgentAvailabilityEntry
import app.hapi.protocol.wire.AgentAvailabilityResponse
import app.hapi.protocol.wire.BotCounts
import app.hapi.protocol.wire.BotSummary
import app.hapi.protocol.wire.CreateBotRequest
import app.hapi.protocol.wire.Machine
import app.hapi.protocol.wire.MachineMetadata
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Element

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xxhdpi")
class BotsUiTest {
    @get:Rule val compose = createComposeRule()

    @Test
    fun `BotsSection opens home chat on tap and supports two-step failed archive`() {
        val opened = mutableListOf<String>()
        val archived = mutableListOf<String>()
        val activeBot = BotSummary(
            id = "b1",
            name = "Release Manager",
            machineId = "m1",
            homeDir = "~/.hapi/bots/release-manager",
            agent = "claude",
            homeChatSessionId = "s1",
            state = "active",
            machineOnline = true,
            counts = BotCounts(needsYou = 3, working = 1, workers = 1),
        )
        val failedBot = BotSummary(
            id = "b2",
            name = "Broken Bot",
            machineId = "m1",
            homeDir = "~/.hapi/bots/broken",
            agent = "claude",
            homeChatSessionId = null,
            state = "failed",
            lastError = "spawn failed",
            machineOnline = true,
        )

        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BotsSection(
                        state = BotListState.Loaded(listOf(activeBot, failedBot)),
                        onOpenSession = { opened += it },
                        onArchiveBot = { archived += it },
                        onRetry = {},
                    )
                }
            }
        }
        compose.waitForIdle()
        compose.onNodeWithText("Release Manager").assertIsDisplayed()
        compose.onNodeWithText("3").assertIsDisplayed()
        // The failure reason the hub sent is on the row, and only on the row of a failed bot.
        compose.onNodeWithTag("bot-row-error-b2", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("spawn failed", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("bot-row-error-b1", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("bot-row-b1").performClick()
        assertEquals(listOf("s1"), opened)

        // Two-step inline archive on failed bot without home chat.
        compose.onNodeWithTag("bot-row-archive-b2").performClick()
        compose.onNodeWithText("Confirm?").assertIsDisplayed()
        compose.onNodeWithTag("bot-row-archive-b2").performClick()
        compose.waitForIdle()
        assertEquals(listOf("b2"), archived)
    }

    @Test
    fun `CreateBotDialog validates name shows advanced preview and submits`() = runBlocking {
        val requests = mutableListOf<CreateBotRequest>()
        val machine = Machine(
            id = "m1",
            namespace = "default",
            seq = 1L,
            createdAt = 100L,
            updatedAt = 100L,
            active = true,
            activeAt = 100L,
            metadata = MachineMetadata(
                host = "workstation",
                platform = "darwin",
                happyCliVersion = "0.29.0",
                displayName = "Workstation",
            ),
            metadataVersion = 1L,
            runnerStateVersion = 1L,
        )
        val createdBot = BotSummary(
            id = "b9",
            name = "Ops",
            machineId = "m1",
            homeDir = "~/.hapi/bots/ops",
            agent = "claude",
            homeChatSessionId = "s9",
            state = "creating",
            machineOnline = true,
        )

        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) }
                CreateBotDialog(
                    machines = listOf(machine),
                    checkAgentAvailability = {
                        AgentAvailabilityResponse(listOf(AgentAvailabilityEntry(agent = "claude", available = true)))
                    },
                    onCreateBot = { req ->
                        requests += req
                        createdBot
                    },
                    onCreated = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()
        compose.onNodeWithTag("create-bot-submit").assertIsEnabled()

        // Empty name shows inline validation error.
        compose.onNodeWithTag("create-bot-submit").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("create-bot-error").assertIsDisplayed()
        assertEquals(0, requests.size)

        // Valid name + advanced preview + submit.
        compose.onNodeWithTag("create-bot-name-input").performTextReplacement("Ops Bot")
        compose.onNodeWithTag("create-bot-advanced").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Default: ~/.hapi/bots/ops-bot. A leading ~ is resolved on the machine.").assertIsDisplayed()
        compose.onNodeWithTag("create-bot-submit").performClick()
        compose.waitForIdle()
        assertEquals(1, requests.size)
        assertEquals("Ops Bot", requests.single().name)
        assertEquals("m1", requests.single().machineId)
        assertEquals("claude", requests.single().agent)
    }

    @Test
    fun `BotsSection renders purpose stats new button inline pause dialog and error details`() {
        val pausedCalls = mutableListOf<Pair<String, Boolean>>()
        val archived = mutableListOf<String>()
        var newClicks = 0
        val activeBot = BotSummary(
            id = "b1",
            name = "Release Manager",
            purpose = "Keep releases on schedule",
            machineId = "m1",
            homeDir = "~/.hapi/bots/release-manager",
            agent = "claude",
            homeChatSessionId = "s1",
            state = "active",
            machineOnline = true,
            counts = BotCounts(needsYou = 1, working = 2, workers = 3),
        )
        val failedBot = BotSummary(
            id = "b2",
            name = "Broken Bot",
            machineId = "m1",
            homeDir = "~/.hapi/bots/broken",
            agent = "claude",
            homeChatSessionId = null,
            state = "failed",
            lastError = "Full error stack detail from runner",
            machineOnline = true,
        )

        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BotsSection(
                        state = BotListState.Loaded(listOf(activeBot, failedBot)),
                        onOpenSession = {},
                        onArchiveBot = { archived += it },
                        onRetry = {},
                        onToggleBotPaused = { id, paused -> pausedCalls += id to paused },
                        onNewBot = { newClicks++ },
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("bot-status-dot-b1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("bot-row-purpose-b1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("Keep releases on schedule", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithTag("bot-row-stats-b1", useUnmergedTree = true).assertIsDisplayed()
        compose.onNodeWithText("In progress 2 · Workers 3", useUnmergedTree = true).assertIsDisplayed()

        // + New header button triggers callback.
        compose.onNodeWithTag("bots-section-new-button").assertIsDisplayed().performClick()
        assertEquals(1, newClicks)

        // Centered HapiChoiceDialog toggles pause.
        compose.onNodeWithTag("bot-row-actions-b1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bot-row-actions-dialog").assertIsDisplayed()
        compose.onNodeWithTag("bot-row-action-toggle-pause").performClick()
        compose.waitForIdle()
        assertEquals(listOf("b1" to true), pausedCalls)

        // Archive through centered HapiChoiceDialog -> shared BotArchiveConfirmDialog.
        compose.onNodeWithTag("bot-row-actions-b1").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bot-row-action-archive").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("hapi-dialog").assertIsDisplayed()
        compose.onNodeWithTag("bots-section-archive-confirm").performClick()
        compose.waitForIdle()
        assertEquals(listOf("b1"), archived)

        // Tapping failed bot without home chat opens full error dialog.
        compose.onNodeWithTag("bot-row-b2").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bot-error-detail-dialog").assertIsDisplayed()
        compose.onNodeWithTag("bot-error-detail-message")
            .assertIsDisplayed()
            .assertTextEquals("Full error stack detail from runner")
    }

    @Test
    fun `BotsSection shows fallback archive error when exception has no message`() {
        val failedBot = BotSummary(
            id = "b2",
            name = "Broken Bot",
            machineId = "m1",
            homeDir = "~/.hapi/bots/broken",
            agent = "claude",
            homeChatSessionId = null,
            state = "failed",
            lastError = "spawn failed",
            machineOnline = true,
        )

        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    BotsSection(
                        state = BotListState.Loaded(listOf(failedBot)),
                        onOpenSession = {},
                        onArchiveBot = { throw IllegalStateException() },
                        onRetry = {},
                    )
                }
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("bot-row-archive-b2").performClick()
        compose.onNodeWithTag("bot-row-archive-b2").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("bots-section-action-error").assertIsDisplayed()
        compose.onNodeWithText("The bot could not be archived.").assertIsDisplayed()
    }

    @Test
    fun `CreateBotDialog updates character counters and uses centered choice dialogs`() = runBlocking {
        val requests = mutableListOf<CreateBotRequest>()
        val machineA = Machine(
            id = "m1",
            namespace = "default",
            seq = 1L,
            createdAt = 100L,
            updatedAt = 100L,
            active = true,
            activeAt = 100L,
            metadata = MachineMetadata(host = "box-a", platform = "darwin", happyCliVersion = "0.29.0", displayName = "Box A"),
            metadataVersion = 1L,
            runnerStateVersion = 1L,
        )
        val machineB = machineA.copy(
            id = "m2",
            metadata = MachineMetadata(host = "box-b", platform = "linux", happyCliVersion = "0.29.0", displayName = "Box B"),
        )
        val createdBot = BotSummary(
            id = "b10",
            name = "Triage",
            machineId = "m2",
            homeDir = "~/.hapi/bots/triage",
            agent = "claude",
            homeChatSessionId = "s10",
            state = "creating",
            machineOnline = true,
        )

        compose.setContent {
            HapiTheme(darkTheme = false, dynamicColor = false) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { Box(Modifier.fillMaxSize()) }
                CreateBotDialog(
                    machines = listOf(machineA, machineB),
                    checkAgentAvailability = {
                        AgentAvailabilityResponse(listOf(AgentAvailabilityEntry(agent = "claude", available = true)))
                    },
                    onCreateBot = { req ->
                        requests += req
                        createdBot
                    },
                    onCreated = {},
                    onDismiss = {},
                )
            }
        }
        compose.waitForIdle()

        compose.onNodeWithTag("create-bot-name-count").assertIsDisplayed()
        compose.onNodeWithText("0/40").assertIsDisplayed()
        compose.onNodeWithTag("create-bot-purpose-count").assertIsDisplayed()
        compose.onNodeWithText("0/500").assertIsDisplayed()

        compose.onNodeWithTag("create-bot-name-input").performTextReplacement("Triage")
        compose.onNodeWithTag("create-bot-purpose-input").performTextReplacement("Line one\nLine two")
        compose.waitForIdle()
        compose.onNodeWithText("6/40").assertIsDisplayed()
        compose.onNodeWithText("17/500").assertIsDisplayed()

        // Pick second machine via centered HapiChoiceDialog.
        compose.onNodeWithTag("create-bot-machine").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("create-bot-machine-dialog").assertIsDisplayed()
        compose.onNodeWithText("Box B").performClick()
        compose.waitForIdle()

        // Pick permission mode via centered HapiChoiceDialog.
        compose.onNodeWithTag("create-bot-permission").performClick()
        compose.waitForIdle()
        compose.onNodeWithTag("create-bot-permission-dialog").assertIsDisplayed()
        compose.onNodeWithText("Plan Mode").performClick()
        compose.waitForIdle()

        compose.onNodeWithTag("create-bot-submit").performClick()
        compose.waitForIdle()
        assertEquals(1, requests.size)
        assertEquals("Triage", requests.single().name)
        assertEquals("Line one\nLine two", requests.single().purpose)
        assertEquals("m2", requests.single().machineId)
        assertEquals("plan", requests.single().permissionMode)
    }

    @Test
    fun `strings_berry_bot xml defines identical keys and format specifiers across all four locales`() {
        val start = File(System.getProperty("user.dir")).absoluteFile
        val resDir = generateSequence(start) { it.parentFile }
            .flatMap { sequenceOf(it.resolve("src/main/res"), it.resolve("android/app/src/main/res")) }
            .firstOrNull { it.resolve("values/strings_berry_bot.xml").isFile }
            ?: error("Unable to locate strings_berry_bot.xml from $start")

        val formatSpecifier = Regex("""%%|%(?:[1-9]\d*\${'$'})?[-#+ 0,(<]*\d*(?:\.\d+)?(?:[tT][A-Za-z]|[A-Za-z])""")
        fun loadStrings(dir: String): Map<String, String> {
            val doc = DocumentBuilderFactory.newInstance().apply {
                isNamespaceAware = true
                setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
            }.newDocumentBuilder().parse(resDir.resolve("$dir/strings_berry_bot.xml")).documentElement
            val nodes = (0 until doc.childNodes.length)
                .mapNotNull { doc.childNodes.item(it) as? Element }
                .filter { it.tagName == "string" }
            val map = nodes.associate { it.getAttribute("name") to it.textContent }
            assertEquals(nodes.size, map.size, "Duplicate keys in $dir/strings_berry_bot.xml")
            return map
        }
        fun argsOf(text: String): List<String> = formatSpecifier
            .findAll(text.replace("\\${'$'}", "$"))
            .map { it.value }
            .filterNot { it == "%%" }
            .sorted()
            .toList()

        val base = loadStrings("values")
        assertTrue(base.isNotEmpty())
        for (locale in listOf("values-zh-rCN", "values-ja", "values-ru")) {
            val translated = loadStrings(locale)
            assertEquals(base.keys, translated.keys, "Key mismatch in $locale/strings_berry_bot.xml")
            for ((key, value) in base) {
                val localized = translated.getValue(key)
                assertTrue(localized.isNotBlank(), "$key is blank in $locale")
                assertEquals(argsOf(value), argsOf(localized), "Format args mismatch for $key in $locale")
            }
        }
    }
}
