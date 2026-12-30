package com.example.ui.browser

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import com.example.ui.glass.SolarIconKind
import com.example.ui.glass.SolarLineDuotoneIcon

/**
 * Compact "Find in page" bar shown under the address bar. Typing searches the active page;
 * the arrows jump to the previous or next match; close clears the highlights.
 */
@Composable
fun FindInPageBar(
    visible: Boolean,
    onFind: (query: String, forward: Boolean) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier
) {
    var query by rememberSaveable { mutableStateOf("") }

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn() + slideInVertically(initialOffsetY = { -it / 2 }),
        exit = fadeOut() + slideOutVertically(targetOffsetY = { -it / 2 }),
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
    ) {
        Box(modifier = Modifier.fillMaxWidth().padding(top = 84.dp, start = 16.dp, end = 16.dp), contentAlignment = Alignment.TopCenter) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(28.dp),
                color = MaterialTheme.colorScheme.surface,
                tonalElevation = 6.dp
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    SolarLineDuotoneIcon(
                        kind = SolarIconKind.SEARCH,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        contentDescription = null,
                        size = 20.dp,
                        modifier = Modifier.padding(start = 8.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    TextField(
                        value = query,
                        onValueChange = {
                            query = it
                            onFind(it, true)
                        },
                        placeholder = { Text("Find in page") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = { onFind(query, true) }),
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            disabledIndicatorColor = Color.Transparent,
                            focusedTextColor = MaterialTheme.colorScheme.onSurface,
                            unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                            cursorColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { onFind(query, false) }, modifier = Modifier.size(40.dp)) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.CHEVRON_DOWN,
                            tint = MaterialTheme.colorScheme.onSurface,
                            contentDescription = "Previous match",
                            size = 20.dp,
                            modifier = Modifier.graphicsLayer(rotationZ = 180f)
                        )
                    }
                    IconButton(onClick = { onFind(query, true) }, modifier = Modifier.size(40.dp)) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.CHEVRON_DOWN,
                            tint = MaterialTheme.colorScheme.onSurface,
                            contentDescription = "Next match",
                            size = 20.dp
                        )
                    }
                    IconButton(
                        onClick = {
                            query = ""
                            onClose()
                        },
                        modifier = Modifier.size(40.dp)
                    ) {
                        SolarLineDuotoneIcon(
                            kind = SolarIconKind.CLOSE,
                            tint = MaterialTheme.colorScheme.onSurface,
                            contentDescription = "Close find",
                            size = 20.dp
                        )
                    }
                }
            }
        }
    }
}
