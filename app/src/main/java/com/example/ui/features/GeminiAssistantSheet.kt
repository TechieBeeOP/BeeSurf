package com.example.ui.features

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.ai.AiApiConfig
import com.example.ai.AiAssistantMode
import com.example.ai.AiAssistantUiState
import com.example.ai.AiChatMessage
import com.example.ai.AiGenerationState
import com.example.engine.UrlResolver
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.LocalGlassStyle
import com.example.ui.theme.StatusDangerRed

/**
 * In-app matte frosted Glass Gemini AI & Muse AI assistant sheet
 * powered directly by user-entered Gemini REST & OpenRouter API keys.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GeminiAssistantSheet(
    visible: Boolean,
    aiState: AiAssistantUiState,
    activePageTitle: String?,
    activePageUrl: String?,
    onSwitchMode: (AiAssistantMode) -> Unit,
    onSendPrompt: (prompt: String, includePageContext: Boolean) -> Unit,
    onSaveApiConfig: (geminiKey: String, geminiModel: String, museKey: String, museModel: String) -> Unit,
    onDismissMissingKeyPrompt: () -> Unit,
    onClearChat: () -> Unit,
    onCopiedNotice: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier
) {
    if (visible) {
        BackHandler(onBack = onDismiss)
    }

    val glassStyle = LocalGlassStyle.current
    val isDark = glassStyle.isDark
    val clipboard = LocalClipboardManager.current
    val listState = rememberLazyListState()

    var draftPrompt by remember { mutableStateOf("") }
    var showApiSettingsDialog by remember { mutableStateOf(false) }

    LaunchedEffect(aiState.missingKeyPromptMode) {
        if (aiState.missingKeyPromptMode != null) {
            showApiSettingsDialog = true
        }
    }
    val hasActiveWebPage = !activePageUrl.isNullOrBlank() && activePageUrl.startsWith("http")
    val activeHost = remember(activePageUrl) {
        if (hasActiveWebPage) UrlResolver.extractDisplayHost(activePageUrl.orEmpty()) else ""
    }
    var attachPageContext by remember(activePageUrl) { mutableStateOf(hasActiveWebPage) }

    val visibleMessages = remember(aiState.messages, aiState.mode) {
        aiState.messages.filter { it.mode == aiState.mode }
    }
    val isGenerating = aiState.generationState is AiGenerationState.Loading ||
        aiState.generationState is AiGenerationState.Streaming

    LaunchedEffect(visibleMessages.size, aiState.generationState) {
        val total = visibleMessages.size + if (aiState.generationState !is AiGenerationState.Idle) 1 else 0
        if (total > 0) {
            listState.animateScrollToItem((total - 1).coerceAtLeast(0))
        }
    }

    val primaryText = if (isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (isDark) GlassWhite.copy(alpha = 0.70f) else Color(0xFF475569)
    val accentTint = if (aiState.mode == AiAssistantMode.GEMINI) Color(0xFF0284C7) else Color(0xFF059669)
    val accentTintLight = if (aiState.mode == AiAssistantMode.GEMINI) Color(0xFF38BDF8) else Color(0xFF34D399)

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(180)),
        exit = fadeOut(tween(150)),
        modifier = modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = if (isDark) 0.48f else 0.24f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = visible,
                enter = slideInVertically(
                    initialOffsetY = { it },
                    animationSpec = spring(dampingRatio = Spring.DampingRatioNoBouncy, stiffness = Spring.StiffnessMediumLow)
                ),
                exit = slideOutVertically(targetOffsetY = { it }),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .statusBarsPadding()
                    .padding(top = 44.dp, start = 10.dp, end = 10.dp, bottom = 8.dp)
                    .navigationBarsPadding()
                    .imePadding()
            ) {
                LiquidGlassSurface(
                    modifier = Modifier
                        .widthIn(max = 560.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(0.88f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    shape = RoundedCornerShape(30.dp),
                    tone = GlassTone.FROSTED_DARK,
                    elevation = 24.dp,
                    borderWidth = 1.15.dp
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        // Top Header with Mode Switcher + Clear + Close
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(50))
                                    .background(if (isDark) GlassWhite.copy(alpha = 0.08f) else Color(0xFF0F172A).copy(alpha = 0.06f))
                                    .border(
                                        1.dp,
                                        if (isDark) GlassWhite.copy(alpha = 0.16f) else GlassWhite.copy(alpha = 0.85f),
                                        RoundedCornerShape(50)
                                    )
                                    .padding(3.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                AiAssistantMode.entries.forEach { mode ->
                                    val selected = mode == aiState.mode
                                    val chipAccent = if (mode == AiAssistantMode.GEMINI) Color(0xFF0284C7) else Color(0xFF059669)
                                    Row(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height(36.dp)
                                            .clip(RoundedCornerShape(50))
                                            .background(
                                                if (selected) chipAccent.copy(alpha = if (isDark) 0.34f else 0.18f)
                                                else Color.Transparent
                                            )
                                            .border(
                                                width = if (selected) 1.dp else 0.dp,
                                                color = if (selected) chipAccent.copy(alpha = 0.55f) else Color.Transparent,
                                                shape = RoundedCornerShape(50)
                                            )
                                            .testTag("ai_mode_${mode.name.lowercase()}")
                                            .clickable(role = Role.Tab) { onSwitchMode(mode) },
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = if (mode == AiAssistantMode.GEMINI) SolarIconKind.SPARKLE else SolarIconKind.INFINITY,
                                            tint = if (selected) (if (isDark) GlassWhite else chipAccent) else secondaryText,
                                            contentDescription = mode.title,
                                            size = 16.dp
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(
                                            text = mode.title,
                                            style = MaterialTheme.typography.labelLarge.copy(
                                                fontSize = 12.5.sp,
                                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                            ),
                                            color = if (selected) primaryText else secondaryText,
                                            maxLines = 1
                                        )
                                    }
                                }
                            }

                            IconButton(
                                onClick = { showApiSettingsDialog = true },
                                modifier = Modifier
                                    .size(44.dp)
                                    .testTag("ai_api_settings_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Settings,
                                    contentDescription = "AI API Settings",
                                    tint = primaryText,
                                    modifier = Modifier.size(20.dp)
                                )
                            }

                            if (visibleMessages.isNotEmpty()) {
                                IconButton(
                                    onClick = onClearChat,
                                    modifier = Modifier.size(44.dp).testTag("ai_clear_chat_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Delete,
                                        contentDescription = "Clear conversation",
                                        tint = secondaryText,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }

                            IconButton(
                                onClick = onDismiss,
                                modifier = Modifier.size(44.dp).testTag("ai_close_sheet_button")
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.CLOSE,
                                    tint = primaryText,
                                    contentDescription = "Close AI Assistant",
                                    size = 20.dp
                                )
                            }
                        }

                        // Optional Active Page Context Pill
                        if (hasActiveWebPage) {
                            Spacer(modifier = Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(
                                        if (attachPageContext) accentTint.copy(alpha = if (isDark) 0.18f else 0.10f)
                                        else if (isDark) GlassWhite.copy(alpha = 0.06f) else Color(0xFF0F172A).copy(alpha = 0.04f)
                                    )
                                    .border(
                                        1.dp,
                                        if (attachPageContext) accentTint.copy(alpha = 0.42f) else GlassWhite.copy(alpha = 0.18f),
                                        RoundedCornerShape(16.dp)
                                    )
                                    .clickable { attachPageContext = !attachPageContext }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.BROWSE,
                                    tint = if (attachPageContext) (if (isDark) accentTintLight else accentTint) else secondaryText,
                                    contentDescription = null,
                                    size = 16.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = activePageTitle?.ifBlank { activeHost } ?: activeHost,
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = primaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = if (attachPageContext) "Page context attached ($activeHost)" else "Tap to attach current page context",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = secondaryText,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Conversation Body or Starter Prompts
                        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                            if (visibleMessages.isEmpty() && aiState.generationState is AiGenerationState.Idle) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(horizontal = 6.dp),
                                    verticalArrangement = Arrangement.Center,
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(56.dp)
                                            .clip(RoundedCornerShape(18.dp))
                                            .background(accentTint.copy(alpha = if (isDark) 0.22f else 0.14f))
                                            .border(1.dp, accentTint.copy(alpha = 0.45f), RoundedCornerShape(18.dp)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        SolarLineDuotoneIcon(
                                            kind = if (aiState.mode == AiAssistantMode.GEMINI) SolarIconKind.SPARKLE else SolarIconKind.INFINITY,
                                            tint = if (isDark) accentTintLight else accentTint,
                                            contentDescription = null,
                                            size = 28.dp
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(12.dp))
                                    Text(
                                        text = if (aiState.mode == AiAssistantMode.GEMINI) "Ask Gemini AI" else "Muse AI Agent",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                                        color = primaryText
                                    )
                                    Spacer(modifier = Modifier.height(4.dp))
                                    Text(
                                        text = if (aiState.mode == AiAssistantMode.GEMINI) {
                                            "Instant answers, summaries, and explanations right over your browser."
                                        } else {
                                            "Structured research, comparisons, and step-by-step synthesis."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = secondaryText
                                    )
                                    Spacer(modifier = Modifier.height(18.dp))

                                    val starters = remember(hasActiveWebPage, aiState.mode) {
                                        if (hasActiveWebPage) {
                                            listOf(
                                                "Summarize this page in 4 bullets",
                                                "Explain the main topic simply",
                                                "What should I check next here?"
                                            )
                                        } else if (aiState.mode == AiAssistantMode.GEMINI) {
                                            listOf(
                                                "Explain Web3 wallets simply",
                                                "Give me 5 Android productivity tips",
                                                "Draft a polite quick email reply"
                                            )
                                        } else {
                                            listOf(
                                                "Compare top privacy search engines",
                                                "Create a 3-step research checklist",
                                                "Brainstorm 5 creative app ideas"
                                            )
                                        }
                                    }

                                    FlowRow(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                                        verticalArrangement = Arrangement.spacedBy(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        starters.forEach { starter ->
                                            Box(
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(50))
                                                    .background(
                                                        if (isDark) GlassWhite.copy(alpha = 0.10f)
                                                        else GlassWhite.copy(alpha = 0.78f)
                                                    )
                                                    .border(
                                                        1.dp,
                                                        if (isDark) GlassWhite.copy(alpha = 0.20f) else GlassWhite.copy(alpha = 0.94f),
                                                        RoundedCornerShape(50)
                                                    )
                                                    .clickable(role = Role.Button) {
                                                        onSendPrompt(starter, attachPageContext)
                                                    }
                                                    .padding(horizontal = 14.dp, vertical = 9.dp)
                                            ) {
                                                Text(
                                                    text = starter,
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = primaryText
                                                )
                                            }
                                        }
                                    }
                                }
                            } else {
                                LazyColumn(
                                    state = listState,
                                    modifier = Modifier.fillMaxSize(),
                                    contentPadding = PaddingValues(vertical = 4.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(visibleMessages, key = { it.id }) { msg ->
                                        AiMessageBubble(
                                            message = msg,
                                            isDark = isDark,
                                            primaryText = primaryText,
                                            secondaryText = secondaryText,
                                            accentTint = accentTint,
                                            onCopy = {
                                                clipboard.setText(AnnotatedString(msg.text))
                                                onCopiedNotice("Copied AI response")
                                            }
                                        )
                                    }

                                    when (val gen = aiState.generationState) {
                                        is AiGenerationState.Loading -> {
                                            item(key = "ai_loading") {
                                                Row(
                                                    modifier = Modifier
                                                        .clip(RoundedCornerShape(18.dp))
                                                        .background(if (isDark) GlassWhite.copy(alpha = 0.08f) else GlassWhite.copy(alpha = 0.75f))
                                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                                ) {
                                                    CircularProgressIndicator(
                                                        modifier = Modifier.size(16.dp),
                                                        strokeWidth = 2.dp,
                                                        color = if (isDark) accentTintLight else accentTint
                                                    )
                                                    Text(
                                                        text = "${aiState.mode.title} is thinking...",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = secondaryText
                                                    )
                                                }
                                            }
                                        }

                                        is AiGenerationState.Streaming -> {
                                            item(key = "ai_streaming") {
                                                AiMessageBubble(
                                                    message = AiChatMessage(
                                                        id = "streaming_live",
                                                        isUser = false,
                                                        text = gen.partialText,
                                                        mode = aiState.mode
                                                    ),
                                                    isDark = isDark,
                                                    primaryText = primaryText,
                                                    secondaryText = secondaryText,
                                                    accentTint = accentTint,
                                                    isStreaming = true,
                                                    onCopy = {}
                                                )
                                            }
                                        }

                                        is AiGenerationState.Error -> {
                                            item(key = "ai_error") {
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .clip(RoundedCornerShape(18.dp))
                                                        .background(StatusDangerRed.copy(alpha = if (isDark) 0.18f else 0.10f))
                                                        .border(1.dp, StatusDangerRed.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                                                        .padding(12.dp),
                                                    verticalArrangement = Arrangement.spacedBy(4.dp)
                                                ) {
                                                    Text(
                                                        text = "AI Request Failed",
                                                        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.SemiBold),
                                                        color = StatusDangerRed
                                                    )
                                                    Text(
                                                        text = gen.message,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = primaryText
                                                    )
                                                }
                                            }
                                        }

                                        AiGenerationState.Idle -> Unit
                                    }
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(10.dp))

                        // Bottom Glass Prompt Input Bar
                        val inputShape = RoundedCornerShape(26.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(inputShape)
                                .background(
                                    if (isDark) GlassWhite.copy(alpha = 0.10f)
                                    else GlassWhite.copy(alpha = 0.86f)
                                )
                                .border(
                                    1.dp,
                                    if (isDark) GlassWhite.copy(alpha = 0.24f) else GlassWhite.copy(alpha = 0.96f),
                                    inputShape
                                )
                                .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(modifier = Modifier.weight(1f).padding(vertical = 10.dp)) {
                                if (draftPrompt.isEmpty()) {
                                    Text(
                                        text = "Message ${aiState.mode.title}...",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = secondaryText
                                    )
                                }
                                BasicTextField(
                                    value = draftPrompt,
                                    onValueChange = { draftPrompt = it },
                                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = primaryText),
                                    cursorBrush = SolidColor(if (isDark) accentTintLight else accentTint),
                                    maxLines = 4,
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                                    keyboardActions = KeyboardActions(
                                        onSend = {
                                            if (draftPrompt.isNotBlank() && !isGenerating) {
                                                onSendPrompt(draftPrompt, attachPageContext)
                                                draftPrompt = ""
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .testTag("ai_prompt_input")
                                )
                            }

                            Spacer(modifier = Modifier.width(6.dp))

                            val canSend = draftPrompt.isNotBlank() && !isGenerating
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(CircleShape)
                                    .background(
                                        if (canSend) Brush.linearGradient(listOf(accentTint, accentTintLight))
                                        else SolidColor(if (isDark) GlassWhite.copy(alpha = 0.10f) else Color(0xFFCBD5E1).copy(alpha = 0.55f))
                                    )
                                    .testTag("ai_send_button")
                                    .clickable(enabled = canSend, role = Role.Button) {
                                        onSendPrompt(draftPrompt, attachPageContext)
                                        draftPrompt = ""
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                SolarLineDuotoneIcon(
                                    kind = SolarIconKind.FORWARD,
                                    tint = if (canSend) GlassWhite else secondaryText,
                                    contentDescription = "Send prompt",
                                    size = 19.dp
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (visible && showApiSettingsDialog) {
        AiApiSettingsDialog(
            config = aiState.apiConfig,
            missingKeyMode = aiState.missingKeyPromptMode,
            onSave = { geminiKey, geminiModel, museKey, museModel ->
                onSaveApiConfig(geminiKey, geminiModel, museKey, museModel)
                showApiSettingsDialog = false
            },
            onDismiss = {
                showApiSettingsDialog = false
                onDismissMissingKeyPrompt()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun AiApiSettingsDialog(
    config: AiApiConfig,
    missingKeyMode: AiAssistantMode?,
    onSave: (geminiKey: String, geminiModel: String, museKey: String, museModel: String) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)

    var geminiKey by remember(config.geminiApiKey) { mutableStateOf(config.geminiApiKey) }
    var geminiModel by remember(config.geminiModelName) { mutableStateOf(config.geminiModelName) }
    var museKey by remember(config.museApiKey) { mutableStateOf(config.museApiKey) }
    var museModel by remember(config.museModelName) { mutableStateOf(config.museModelName) }
    var showGeminiKey by remember { mutableStateOf(false) }
    var showMuseKey by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.50f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(max = 460.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 18.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(28.dp),
                tone = GlassTone.OBSIDIAN_PANEL
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 20.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = "AI API Settings",
                        style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                        color = primaryText
                    )
                    Text(
                        text = when (missingKeyMode) {
                            AiAssistantMode.GEMINI -> "Add your Gemini API Key and choose a Gemini model ID to chat directly."
                            AiAssistantMode.MUSE -> "Add your OpenRouter API Key to chat with Muse / Meta AI directly."
                            null -> "Keys and model IDs are saved privately on your device and used directly over HTTPS."
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = secondaryText
                    )

                    OutlinedTextField(
                        value = geminiKey,
                        onValueChange = { geminiKey = it },
                        label = { Text("Gemini AI API Key (AIza...)") },
                        singleLine = true,
                        visualTransformation = if (showGeminiKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showGeminiKey = !showGeminiKey }) {
                                Text(if (showGeminiKey) "Hide" else "Show")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_gemini_key_input")
                    )

                    OutlinedTextField(
                        value = geminiModel,
                        onValueChange = { geminiModel = it },
                        label = { Text("Gemini Model ID") },
                        placeholder = { Text(AiApiConfig.DEFAULT_GEMINI_MODEL) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_gemini_model_input")
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        val normalizedCurrent = AiApiConfig.normalizeGeminiModelId(geminiModel)
                        AiApiConfig.GEMINI_MODEL_PRESETS.forEach { preset ->
                            FilterChip(
                                selected = normalizedCurrent.equals(preset, ignoreCase = true),
                                onClick = { geminiModel = preset },
                                label = {
                                    Text(
                                        text = preset,
                                        style = MaterialTheme.typography.labelSmall
                                    )
                                },
                                modifier = Modifier.testTag("ai_gemini_preset_$preset")
                            )
                        }
                    }

                    OutlinedTextField(
                        value = museKey,
                        onValueChange = { museKey = it },
                        label = { Text("Muse / Meta AI Key (OpenRouter sk-or-...)") },
                        singleLine = true,
                        visualTransformation = if (showMuseKey) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            TextButton(onClick = { showMuseKey = !showMuseKey }) {
                                Text(if (showMuseKey) "Hide" else "Show")
                            }
                        },
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_muse_key_input")
                    )

                    OutlinedTextField(
                        value = museModel,
                        onValueChange = { museModel = it },
                        label = { Text("Muse / Meta Model ID") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("ai_muse_model_input")
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onDismiss,
                            modifier = Modifier.testTag("ai_settings_cancel_button")
                        ) {
                            Text("Cancel")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                val normalizedModel = AiApiConfig.normalizeGeminiModelId(geminiModel)
                                onSave(geminiKey, normalizedModel, museKey, museModel)
                            },
                            modifier = Modifier.testTag("ai_settings_save_button")
                        ) {
                            Text("Save Keys")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMessageBubble(
    message: AiChatMessage,
    isDark: Boolean,
    primaryText: Color,
    secondaryText: Color,
    accentTint: Color,
    isStreaming: Boolean = false,
    onCopy: () -> Unit
) {
    val isUser = message.isUser
    val bubbleShape = RoundedCornerShape(
        topStart = 20.dp,
        topEnd = 20.dp,
        bottomStart = if (isUser) 20.dp else 6.dp,
        bottomEnd = if (isUser) 6.dp else 20.dp
    )

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = if (isUser) Arrangement.End else Arrangement.Start
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = 320.dp)
                .clip(bubbleShape)
                .background(
                    when {
                        isUser -> accentTint.copy(alpha = if (isDark) 0.34f else 0.16f)
                        isDark -> GlassWhite.copy(alpha = 0.10f)
                        else -> GlassWhite.copy(alpha = 0.82f)
                    }
                )
                .border(
                    width = 1.dp,
                    color = when {
                        isUser -> accentTint.copy(alpha = 0.45f)
                        isDark -> GlassWhite.copy(alpha = 0.16f)
                        else -> GlassWhite.copy(alpha = 0.94f)
                    },
                    shape = bubbleShape
                )
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = message.text + if (isStreaming) " ▍" else "",
                style = MaterialTheme.typography.bodyMedium.copy(lineHeight = 20.sp),
                color = primaryText
            )
            if (!isUser && !isStreaming) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .clickable(role = Role.Button, onClick = onCopy)
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.DUPLICATE,
                            tint = secondaryText,
                            contentDescription = "Copy response",
                            size = 13.dp
                        )
                        Text(
                            text = "Copy",
                            style = MaterialTheme.typography.labelSmall,
                            color = secondaryText
                        )
                    }
                }
            }
        }
    }
}
