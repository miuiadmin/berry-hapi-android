package app.hapi.companion.feature.sessions

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.hapi.companion.R
import app.hapi.companion.ui.components.HapiActionMenuGap
import app.hapi.companion.ui.components.HapiActionMenuItem
import app.hapi.companion.ui.components.HapiAlertDialog
import app.hapi.companion.ui.components.HapiButtonVariant
import app.hapi.companion.ui.components.HapiChoiceDialog
import app.hapi.companion.ui.components.HapiDialogConfirmButton
import app.hapi.companion.ui.components.HapiDialogDismissButton
import app.hapi.companion.ui.components.HapiDialogError
import app.hapi.companion.ui.components.HapiIcons
import app.hapi.companion.ui.components.HapiMenuHeading
import app.hapi.companion.ui.components.Text
import app.hapi.companion.ui.theme.HapiPalette
import app.hapi.companion.ui.theme.HapiTokenSet
import app.hapi.companion.ui.theme.hapi
import app.hapi.companion.ui.theme.hapiTokens
import app.hapi.data.store.BotListState
import app.hapi.protocol.wire.BotDisplayStatus
import app.hapi.protocol.wire.BotStatusKey
import app.hapi.protocol.wire.BotSummary
import app.hapi.protocol.wire.botDisplayStatus
import app.hapi.protocol.wire.listableBots
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.launch

/** Unified semantic status color across BotsSection, BotLedgerBar, and BotLedgerSheet. */
internal fun botStatusColor(status: BotDisplayStatus?, tokens: HapiTokenSet): Color = when (status?.key) {
    BotStatusKey.RUNNING -> tokens.badgeSuccessText
    BotStatusKey.PAUSED -> tokens.hint
    BotStatusKey.MACHINE_OFFLINE -> tokens.badgeWarningText
    BotStatusKey.FAILED -> if (tokens.isDark) HapiPalette.red400 else HapiPalette.red600
    BotStatusKey.CREATING -> if (tokens.isDark) HapiPalette.blue300 else HapiPalette.blue500
    null -> tokens.hint
}

/** Shared centered archive confirmation dialog used by both BotsSection and BotLedgerSheet. */
@Composable
internal fun BotArchiveConfirmDialog(
    botName: String,
    busy: Boolean,
    error: String?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    confirmTag: String? = null,
) {
    HapiAlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        modifier = modifier,
        title = { Text(stringResource(R.string.bots_row_archive_title, botName)) },
        text = { Text(stringResource(R.string.bots_ledger_archive_desc)) },
        content = error?.let { msg ->
            {
                HapiDialogError(text = msg)
            }
        },
        confirmButton = {
            HapiDialogConfirmButton(
                label = stringResource(if (busy) R.string.berry_bot_archiving else R.string.bots_ledger_archive_confirm),
                variant = HapiButtonVariant.Destructive,
                enabled = !busy,
                modifier = if (confirmTag != null) Modifier.testTag(confirmTag) else Modifier,
                onClick = onConfirm,
            )
        },
        dismissButton = {
            HapiDialogDismissButton(
                label = stringResource(R.string.home_cancel),
                enabled = !busy,
                onClick = onDismiss,
            )
        },
    )
}

/**
 * The session list's "Bots" section (`web/src/components/Bots/BotsSection.tsx`).
 */
@Composable
fun BotsSection(
    state: BotListState,
    onOpenSession: (String) -> Unit,
    onArchiveBot: suspend (String) -> Unit,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier,
    onToggleBotPaused: (suspend (String, Boolean) -> Unit)? = null,
    onNewBot: (() -> Unit)? = null,
) {
    val tokens = MaterialTheme.hapiTokens
    val scope = rememberCoroutineScope()
    var actionBusy by remember { mutableStateOf(false) }
    var actionError by remember { mutableStateOf<String?>(null) }
    var actionMenuTarget by remember { mutableStateOf<BotSummary?>(null) }
    var errorDetailTarget by remember { mutableStateOf<BotSummary?>(null) }
    var archiveConfirmTarget by remember { mutableStateOf<BotSummary?>(null) }
    var dialogError by remember { mutableStateOf<String?>(null) }

    val archiveFailedFallback = stringResource(R.string.bots_ledger_archive_failed)
    val pauseFailedFallback = stringResource(R.string.bots_ledger_pause_failed)

    when (state) {
        BotListState.Loading, BotListState.Unsupported -> return
        is BotListState.Failed -> {
            Row(
                modifier = modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 6.dp)
                    .testTag("bots-section-error"),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = stringResource(R.string.bots_section_load_failed),
                    fontSize = 12.sp,
                    color = if (tokens.isDark) HapiPalette.red400 else HapiPalette.red600,
                    modifier = Modifier.weight(1f),
                )
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(role = Role.Button, onClick = onRetry)
                        .padding(horizontal = 8.dp)
                        .testTag("bots-section-retry"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(R.string.bots_ledger_retry),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = tokens.link,
                    )
                }
            }
            return
        }
        is BotListState.Loaded -> {
            val listed = remember(state.bots) { listableBots(state.bots) }
            if (listed.isEmpty()) return

            Column(modifier = modifier.fillMaxWidth().padding(top = 4.dp).testTag("bots-section")) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 8.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = HapiIcons.Bot,
                        contentDescription = null,
                        tint = MaterialTheme.hapi.hint,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = stringResource(R.string.bots_section_title),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.hapi.hint,
                        modifier = Modifier.weight(1f),
                    )
                    if (onNewBot != null) {
                        val newBotDesc = stringResource(R.string.bots_new)
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 48.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(role = Role.Button, onClick = onNewBot)
                                .semantics { contentDescription = newBotDesc }
                                .padding(horizontal = 8.dp)
                                .testTag("bots-section-new-button"),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Icon(
                                imageVector = HapiIcons.Plus,
                                contentDescription = null,
                                tint = tokens.link,
                                modifier = Modifier.size(14.dp),
                            )
                            Text(
                                text = stringResource(R.string.berry_bot_new_short),
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium,
                                color = tokens.link,
                            )
                        }
                    }
                }
                listed.forEach { bot ->
                    BotRow(
                        bot = bot,
                        actionBusy = actionBusy,
                        onOpenSession = onOpenSession,
                        onArchiveImmediate = { botId ->
                            if (actionBusy) return@BotRow
                            actionBusy = true
                            actionError = null
                            scope.launch {
                                try {
                                    onArchiveBot(botId)
                                } catch (c: CancellationException) {
                                    throw c
                                } catch (e: Exception) {
                                    actionError = formatBotError(e) ?: archiveFailedFallback
                                } finally {
                                    actionBusy = false
                                }
                            }
                        },
                        onOpenActions = { target ->
                            actionMenuTarget = target
                        },
                        onShowErrorDetail = { target ->
                            errorDetailTarget = target
                        },
                    )
                }
                actionError?.let { errorMsg ->
                    val errColor = if (tokens.isDark) HapiPalette.red400 else HapiPalette.red600
                    val errBg = if (tokens.isDark) HapiPalette.red900.copy(alpha = 0.25f) else HapiPalette.red50
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 8.dp, vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(errBg)
                            .padding(start = 10.dp, end = 2.dp)
                            .testTag("bots-section-action-error"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Text(
                            text = errorMsg,
                            fontSize = 12.sp,
                            color = errColor,
                            modifier = Modifier.weight(1f).padding(vertical = 8.dp),
                        )
                        IconButton(
                            onClick = { actionError = null },
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                imageVector = HapiIcons.X,
                                contentDescription = stringResource(R.string.button_dismiss),
                                tint = errColor,
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    actionMenuTarget?.let { target ->
        val isPaused = target.state == "paused"
        val pausable = onToggleBotPaused != null && (target.state == "active" || target.state == "paused")
        val hasErrorDetail = target.state == "failed" && !target.lastError.isNullOrBlank()
        HapiChoiceDialog(
            onDismissRequest = { actionMenuTarget = null },
            tag = "bot-row-actions-dialog",
        ) {
            HapiMenuHeading(target.name)
            if (pausable) {
                HapiActionMenuItem(
                    text = stringResource(if (isPaused) R.string.bots_ledger_resume else R.string.bots_ledger_pause),
                    icon = if (isPaused) HapiIcons.Reopen else HapiIcons.StoppedBadge,
                    enabled = !actionBusy,
                    modifier = Modifier.testTag("bot-row-action-toggle-pause"),
                    onClick = {
                        actionMenuTarget = null
                        if (actionBusy) return@HapiActionMenuItem
                        actionBusy = true
                        actionError = null
                        scope.launch {
                            try {
                                onToggleBotPaused?.invoke(target.id, !isPaused)
                            } catch (c: CancellationException) {
                                throw c
                            } catch (e: Exception) {
                                actionError = formatBotError(e) ?: pauseFailedFallback
                            } finally {
                                actionBusy = false
                            }
                        }
                    },
                )
                HapiActionMenuGap()
            }
            if (hasErrorDetail) {
                HapiActionMenuItem(
                    text = stringResource(R.string.berry_bot_view_error),
                    icon = HapiIcons.ToolAlertTriangle,
                    modifier = Modifier.testTag("bot-row-action-view-error"),
                    onClick = {
                        actionMenuTarget = null
                        errorDetailTarget = target
                    },
                )
                HapiActionMenuGap()
            }
            HapiActionMenuItem(
                text = stringResource(R.string.bots_ledger_archive),
                icon = HapiIcons.Archive,
                destructive = true,
                enabled = !actionBusy,
                modifier = Modifier.testTag("bot-row-action-archive"),
                onClick = {
                    actionMenuTarget = null
                    dialogError = null
                    archiveConfirmTarget = target
                },
            )
        }
    }

    errorDetailTarget?.let { target ->
        HapiAlertDialog(
            onDismissRequest = { errorDetailTarget = null },
            modifier = Modifier.testTag("bot-error-detail-dialog"),
            title = { Text(stringResource(R.string.berry_bot_error_detail_title, target.name)) },
            content = {
                Text(
                    text = target.lastError.orEmpty(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.fg,
                    modifier = Modifier.testTag("bot-error-detail-message"),
                )
            },
            confirmButton = {
                HapiDialogConfirmButton(
                    label = stringResource(R.string.dialog_close),
                    variant = HapiButtonVariant.Secondary,
                    onClick = { errorDetailTarget = null },
                )
            },
        )
    }

    archiveConfirmTarget?.let { target ->
        BotArchiveConfirmDialog(
            botName = target.name,
            busy = actionBusy,
            error = dialogError,
            confirmTag = "bots-section-archive-confirm",
            onDismiss = { archiveConfirmTarget = null },
            onConfirm = {
                if (actionBusy) return@BotArchiveConfirmDialog
                actionBusy = true
                dialogError = null
                scope.launch {
                    try {
                        onArchiveBot(target.id)
                        archiveConfirmTarget = null
                    } catch (c: CancellationException) {
                        throw c
                    } catch (e: Exception) {
                        dialogError = formatBotError(e) ?: archiveFailedFallback
                    } finally {
                        actionBusy = false
                    }
                }
            },
        )
    }
}

@Composable
private fun BotRow(
    bot: BotSummary,
    actionBusy: Boolean,
    onOpenSession: (String) -> Unit,
    onArchiveImmediate: (String) -> Unit,
    onOpenActions: (BotSummary) -> Unit,
    onShowErrorDetail: (BotSummary) -> Unit,
) {
    val display = botDisplayStatus(bot) ?: return
    val tokens = MaterialTheme.hapiTokens
    val statusColor = botStatusColor(display, tokens)
    val statusText = stringResource(botStatusLabelRes(display))
    val needs = bot.counts.needsYou
    val homeSessionId = bot.homeChatSessionId
    val hasFailureReason = bot.state == "failed" && !bot.lastError.isNullOrBlank()
    val purposeSummary = bot.purpose.trim()
    val hasStats = bot.state != "failed" && (bot.counts.working > 0 || bot.counts.workers > 0)

    var armedFailedArchive by remember(bot.id) { mutableStateOf(false) }

    val rowClickModifier = when {
        homeSessionId != null -> Modifier.clickable { onOpenSession(homeSessionId) }
        hasFailureReason -> Modifier.alpha(0.85f).clickable { onShowErrorDetail(bot) }
        else -> Modifier.alpha(0.7f)
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 52.dp)
            .clip(RoundedCornerShape(8.dp))
            .then(rowClickModifier)
            .padding(start = 8.dp, end = 2.dp, top = 6.dp, bottom = 6.dp)
            .testTag("bot-row-${bot.id}"),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .background(statusColor, CircleShape)
                .testTag("bot-status-dot-${bot.id}"),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = bot.name,
                fontSize = 14.sp,
                fontWeight = FontWeight.Medium,
                color = tokens.fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            // Web keeps the failure reason on the row's `title`; a phone has no hover, so it is a line of its own.
            if (hasFailureReason) {
                Text(
                    text = bot.lastError.orEmpty(),
                    fontSize = 11.sp,
                    color = statusColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("bot-row-error-${bot.id}"),
                )
            } else if (purposeSummary.isNotEmpty()) {
                Text(
                    text = purposeSummary,
                    fontSize = 12.sp,
                    color = MaterialTheme.hapi.hint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("bot-row-purpose-${bot.id}"),
                )
            }
            if (hasStats) {
                Text(
                    text = stringResource(R.string.berry_bot_row_stats, bot.counts.working, bot.counts.workers),
                    fontSize = 11.sp,
                    color = MaterialTheme.hapi.hint,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("bot-row-stats-${bot.id}"),
                )
            }
        }
        Text(
            text = statusText,
            fontSize = 11.sp,
            fontWeight = FontWeight.Medium,
            color = statusColor,
            maxLines = 1,
        )
        if (needs > 0) {
            val badgeText = if (needs > 99) "99+" else needs.toString()
            val badgeDesc = stringResource(R.string.bots_needs_you_badge, needs)
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 18.dp, minHeight = 16.dp)
                    .clip(CircleShape)
                    .background(HapiPalette.red600)
                    .padding(horizontal = 5.dp)
                    .semantics { contentDescription = badgeDesc }
                    .testTag("bot-needs-you-badge"),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = badgeText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
        if (homeSessionId == null && bot.state == "failed") {
            val label = stringResource(
                if (armedFailedArchive) R.string.bots_row_confirm_archive else R.string.bots_row_archive,
            )
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .clickable(enabled = !actionBusy, role = Role.Button) {
                        if (armedFailedArchive) {
                            armedFailedArchive = false
                            onArchiveImmediate(bot.id)
                        } else {
                            armedFailedArchive = true
                        }
                    }
                    .testTag("bot-row-archive-${bot.id}"),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .then(if (armedFailedArchive) Modifier.background(HapiPalette.red600) else Modifier)
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                ) {
                    Text(
                        text = label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        color = if (armedFailedArchive) Color.White else MaterialTheme.hapi.hint,
                    )
                }
            }
        } else if (bot.state != "creating") {
            IconButton(
                onClick = { onOpenActions(bot) },
                enabled = !actionBusy,
                modifier = Modifier.size(48.dp).testTag("bot-row-actions-${bot.id}"),
            ) {
                Icon(
                    imageVector = HapiIcons.MoreVertical,
                    contentDescription = stringResource(R.string.berry_bot_row_more_actions),
                    tint = MaterialTheme.hapi.hint,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

private fun botStatusLabelRes(status: BotDisplayStatus): Int = when (status.key) {
    BotStatusKey.CREATING -> R.string.bots_status_creating
    BotStatusKey.RUNNING -> R.string.bots_status_running
    BotStatusKey.PAUSED -> R.string.bots_status_paused
    BotStatusKey.FAILED -> R.string.bots_status_failed
    BotStatusKey.MACHINE_OFFLINE -> R.string.bots_status_machine_offline
}

private fun formatBotError(error: Throwable): String? =
    error.message?.takeIf { it.isNotBlank() }
