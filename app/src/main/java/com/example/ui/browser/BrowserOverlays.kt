package com.example.ui.browser

import android.annotation.SuppressLint
import android.view.ViewGroup
import android.webkit.WebResourceRequest
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.engine.PendingExternalAppPrompt
import com.example.engine.UrlResolver
import com.example.engine.WebLongPressHitType
import com.example.engine.WebLongPressTarget
import com.example.ui.glass.GlassTone
import com.example.ui.glass.LiquidGlassSurface
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon
import com.example.ui.theme.GlassWhite
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.LocalGlassStyle

/**
 * Clean matte frosted long-press context menu for WebView links & images.
 * Displays the bold target URL at top (max 3 lines with ellipsis) and ONLY the exact
 * link/image actions requested.
 */
@Composable
fun WebLongPressContextDialog(
    target: WebLongPressTarget,
    onPreview: (String) -> Unit,
    onOpenInApp: (String) -> Unit,
    onOpenInNewTab: (String) -> Unit,
    onOpenInBackgroundTab: (String) -> Unit,
    onOpenInIncognitoTab: (String) -> Unit,
    onCopyLinkText: (String) -> Unit,
    onCopyLink: (String) -> Unit,
    onSaveImage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val dividerColor = if (style.isDark) Color.White.copy(alpha = 0.12f) else Color.Black.copy(alpha = 0.08f)

    val hasLink = !target.linkUrl.isNullOrBlank() &&
        (target.hitType == WebLongPressHitType.LINK || target.hitType == WebLongPressHitType.IMAGE_LINK)
    val hasImage = !target.imageUrl.isNullOrBlank() &&
        (target.hitType == WebLongPressHitType.IMAGE || target.hitType == WebLongPressHitType.IMAGE_LINK)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(max = 360.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .testTag("web_long_press_dialog")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(24.dp),
                tone = GlassTone.OBSIDIAN_PANEL
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                ) {
                    Text(
                        text = target.displayUrl,
                        style = MaterialTheme.typography.titleSmall.copy(
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            lineHeight = 19.sp
                        ),
                        color = primaryText,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 10.dp)
                    )

                    HorizontalDivider(color = dividerColor, thickness = 1.dp)

                    if (hasLink) {
                        val linkUrl = target.linkUrl!!
                        ContextMenuActionRow(
                            label = "Preview",
                            icon = SolarIconKind.BROWSE,
                            textColor = primaryText,
                            testTag = "ctx_preview",
                            onClick = {
                                onDismiss()
                                onPreview(linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Open in App",
                            icon = SolarIconKind.OPEN_EXTERNAL,
                            textColor = primaryText,
                            testTag = "ctx_open_in_app",
                            onClick = {
                                onDismiss()
                                onOpenInApp(linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Open in new tab",
                            icon = SolarIconKind.NEW_TAB,
                            textColor = primaryText,
                            testTag = "ctx_open_new_tab",
                            onClick = {
                                onDismiss()
                                onOpenInNewTab(linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Open in background tab",
                            icon = SolarIconKind.TABS,
                            textColor = primaryText,
                            testTag = "ctx_open_bg_tab",
                            onClick = {
                                onDismiss()
                                onOpenInBackgroundTab(linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Open in incognito tab",
                            icon = SolarIconKind.PRIVATE_TAB,
                            textColor = primaryText,
                            testTag = "ctx_open_incognito_tab",
                            onClick = {
                                onDismiss()
                                onOpenInIncognitoTab(linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Copy link text",
                            icon = SolarIconKind.DUPLICATE,
                            textColor = primaryText,
                            testTag = "ctx_copy_link_text",
                            onClick = {
                                onDismiss()
                                onCopyLinkText(target.linkText?.takeIf { it.isNotBlank() } ?: linkUrl)
                            }
                        )
                        ContextMenuActionRow(
                            label = "Copy link",
                            icon = SolarIconKind.DUPLICATE,
                            textColor = primaryText,
                            testTag = "ctx_copy_link",
                            onClick = {
                                onDismiss()
                                onCopyLink(linkUrl)
                            }
                        )
                    }

                    if (hasImage) {
                        val imgUrl = target.imageUrl!!
                        ContextMenuActionRow(
                            label = "Save image",
                            icon = SolarIconKind.DOWNLOADS,
                            textColor = primaryText,
                            testTag = "ctx_save_image",
                            onClick = {
                                onDismiss()
                                onSaveImage(imgUrl)
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ContextMenuActionRow(
    label: String,
    icon: SolarIconKind,
    textColor: Color,
    testTag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .testTag(testTag)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        SolarLineDuotoneIcon(
            kind = icon,
            tint = textColor.copy(alpha = 0.84f),
            contentDescription = null,
            size = 19.dp
        )
        Spacer(modifier = Modifier.width(14.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = FontWeight.Medium,
                fontSize = 15.5.sp
            ),
            color = textColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

/**
 * Dismissible floating bottom-sheet mini-WebView preview launched from Long-Press -> "Preview".
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
fun LinkPreviewBottomSheet(
    url: String,
    onOpenInNewTab: (String) -> Unit,
    onDismiss: () -> Unit
) {
    BackHandler(onBack = onDismiss)
    val context = LocalContext.current
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.72f) else Color(0xFF475569)

    val previewWebView = remember(url) {
        WebView(context).apply {
            layoutParams = ViewGroup.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            )
            settings.apply {
                javaScriptEnabled = true
                domStorageEnabled = true
                useWideViewPort = true
                loadWithOverviewMode = true
                allowFileAccess = false
                allowContentAccess = false
                mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
            }
            webViewClient = object : WebViewClient() {
                override fun shouldOverrideUrlLoading(view: WebView?, request: WebResourceRequest?): Boolean {
                    val target = request?.url?.toString() ?: return false
                    return !UrlResolver.isSafeBrowsableUrl(target)
                }
            }
            if (UrlResolver.isSafeBrowsableUrl(url)) {
                loadUrl(url)
            }
        }
    }

    DisposableEffect(previewWebView) {
        onDispose {
            (previewWebView.parent as? ViewGroup)?.removeView(previewWebView)
            previewWebView.stopLoading()
            previewWebView.destroy()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.50f))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onDismiss
            ),
        contentAlignment = Alignment.BottomCenter
    ) {
        LiquidGlassSurface(
            modifier = Modifier
                .widthIn(max = 560.dp)
                .fillMaxWidth()
                .fillMaxHeight(0.76f)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 10.dp, vertical = 10.dp)
                .testTag("link_preview_sheet")
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = {}
                ),
            shape = RoundedCornerShape(28.dp),
            tone = GlassTone.OBSIDIAN_PANEL
        ) {
            Column(modifier = Modifier.fillMaxSize()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Page Preview",
                            style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                            color = primaryText
                        )
                        Text(
                            text = UrlResolver.extractDisplayHost(url).ifBlank { url },
                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                            color = secondaryText,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    TextButton(
                        onClick = {
                            onDismiss()
                            onOpenInNewTab(url)
                        },
                        modifier = Modifier.testTag("link_preview_open_tab")
                    ) {
                        Text("Open Tab")
                    }
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("link_preview_close")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Close,
                            contentDescription = "Close preview",
                            tint = primaryText
                        )
                    }
                }

                AndroidView(
                    factory = {
                        (previewWebView.parent as? ViewGroup)?.removeView(previewWebView)
                        previewWebView
                    },
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                        .clip(RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp))
                )
            }
        }
    }
}

/**
 * Quick frosted confirmation prompt shown when a tapped web link (e.g. t.me, Play Store, YouTube)
 * can be opened natively in an installed Android app.
 */
@Composable
fun ExternalAppConfirmDialog(
    prompt: PendingExternalAppPrompt,
    onConfirmOpenApp: () -> Unit,
    onStayInBrowser: () -> Unit,
    onDismiss: () -> Unit
) {
    val style = LocalGlassStyle.current
    val primaryText = if (style.isDark) GlassWhite else Color(0xFF0F172A)
    val secondaryText = if (style.isDark) GlassWhite.copy(alpha = 0.74f) else Color(0xFF475569)

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                ),
            contentAlignment = Alignment.Center
        ) {
            LiquidGlassSurface(
                modifier = Modifier
                    .widthIn(max = 400.dp)
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .testTag("external_app_confirm_dialog")
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {}
                    ),
                shape = RoundedCornerShape(26.dp),
                tone = GlassTone.OBSIDIAN_PANEL
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "Open in ${prompt.appLabel}?",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = primaryText
                    )
                    Text(
                        text = prompt.url,
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                        color = secondaryText,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(
                            onClick = onStayInBrowser,
                            modifier = Modifier.testTag("external_app_stay_button")
                        ) {
                            Text("Stay in BeeSurf")
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = onConfirmOpenApp,
                            modifier = Modifier.testTag("external_app_open_button")
                        ) {
                            Text("Open App")
                        }
                    }
                }
            }
        }
    }
}
