@file:OptIn(androidx.tv.material3.ExperimentalTvMaterial3Api::class)

package com.jing.sakura.player

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ClickableSurfaceScale
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface

private val SPEED_OPTIONS = listOf(0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f, 3.0f)

private val ASPECT_OPTIONS = AspectRatioMode.entries

/**
 * 播放设置浮层：倍速 / 画面比例 / 选集。
 *
 * 遥控操作：左右在当前行移动选项，上下在分类之间切换，OK 确认，BACK 关闭。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerSettingsOverlay(
    currentSpeed: Float,
    currentAspect: AspectRatioMode,
    onSpeedChange: (Float) -> Unit,
    onAspectChange: (AspectRatioMode) -> Unit,
    onChooseEpisode: () -> Unit,
    onDismiss: () -> Unit
) {
    val speedFocusRequester = remember { FocusRequester() }
    val aspectFocusRequester = remember { FocusRequester() }
    val episodeFocusRequester = remember { FocusRequester() }
    var activeRow by remember { mutableStateOf(SettingsRow.SPEED) }

    // 进入时聚焦到当前行
    LaunchedEffect(Unit) {
        runCatching {
            when (activeRow) {
                SettingsRow.SPEED -> speedFocusRequester
                SettingsRow.ASPECT -> aspectFocusRequester
                SettingsRow.EPISODE -> episodeFocusRequester
            }.requestFocus()
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.key == Key.Back && event.type == KeyEventType.KeyUp) {
                    onDismiss()
                    true
                } else {
                    false
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth(0.7f)
                .shadow(
                    elevation = 24.dp,
                    shape = RoundedCornerShape(20.dp),
                    ambientColor = Color.Black.copy(alpha = 0.6f),
                    spotColor = Color.Black.copy(alpha = 0.7f)
                )
                .padding(28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            Text(
                text = "播放设置",
                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // 倍速行
            SettingsSection(
                title = "倍速",
                isActive = activeRow == SettingsRow.SPEED
            ) {
                OptionsRow(
                    options = SPEED_OPTIONS.map { formatSpeed(it) },
                    selectedIndex = SPEED_OPTIONS.indexOfFirst { it == currentSpeed },
                    focusRequester = speedFocusRequester,
                    onFocusEntered = { activeRow = SettingsRow.SPEED },
                    onSelect = { index ->
                        val speed = SPEED_OPTIONS[index]
                        onSpeedChange(speed)
                    }
                )
            }

            // 画面比例行
            SettingsSection(
                title = "画面比例",
                isActive = activeRow == SettingsRow.ASPECT
            ) {
                OptionsRow(
                    options = ASPECT_OPTIONS.map { it.label },
                    selectedIndex = ASPECT_OPTIONS.indexOfFirst { it == currentAspect },
                    focusRequester = aspectFocusRequester,
                    onFocusEntered = { activeRow = SettingsRow.ASPECT },
                    onSelect = { index ->
                        val mode = ASPECT_OPTIONS[index]
                        onAspectChange(mode)
                    }
                )
            }

            // 选集入口
            SettingsSection(
                title = "选集",
                isActive = activeRow == SettingsRow.EPISODE
            ) {
                val episodeLabel = "打开选集列表"
                var focused by remember { mutableStateOf(false) }
                Surface(
                    onClick = onChooseEpisode,
                    scale = ClickableSurfaceScale.None,
                    shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
                    colors = ClickableSurfaceDefaults.colors(
                        containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
                    ),
                    border = ClickableSurfaceDefaults.border(
                        focusedBorder = Border(
                            BorderStroke(2.dp, MaterialTheme.colorScheme.border)
                        )
                    ),
                    modifier = Modifier
                        .focusRequester(episodeFocusRequester)
                        .onFocusChanged {
                            focused = it.isFocused || it.hasFocus
                            if (focused) activeRow = SettingsRow.EPISODE
                        }
                        .padding(horizontal = 18.dp, vertical = 8.dp)
                ) {
                    Text(
                        text = episodeLabel,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontSize = 18.sp
                    )
                }
            }
        }
    }
}

private enum class SettingsRow { SPEED, ASPECT, EPISODE }

@Composable
private fun SettingsSection(
    title: String,
    isActive: Boolean,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = if (isActive) MaterialTheme.colorScheme.border
            else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f)
        )
        content()
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OptionsRow(
    options: List<String>,
    selectedIndex: Int,
    focusRequester: FocusRequester,
    onFocusEntered: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val state = rememberLazyListState()
    var hasFocus by remember { mutableStateOf(false) }
    LazyRow(
        state = state,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 6.dp),
        modifier = Modifier
            .fillMaxWidth()
            .onFocusChanged {
                hasFocus = it.hasFocus || it.isFocused
                if (hasFocus) onFocusEntered()
            }
            .focusRequester(focusRequester)
    ) {
        items(options) { label ->
            val index = options.indexOf(label)
            val selected = index == selectedIndex
            OptionChip(
                text = label,
                selected = selected,
                onClick = { onSelect(index) }
            )
        }
    }
}

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun OptionChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    var focused by remember { mutableStateOf(false) }
    val accent = MaterialTheme.colorScheme.border
    Surface(
        onClick = onClick,
        scale = ClickableSurfaceScale.None,
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(10.dp)),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (selected) accent.copy(alpha = 0.25f)
            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
            focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
            contentColor = MaterialTheme.colorScheme.onSurface
        ),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(BorderStroke(2.dp, accent))
        ),
        modifier = Modifier
            .onFocusChanged { focused = it.isFocused || it.hasFocus }
            .padding(horizontal = 18.dp, vertical = 8.dp)
    ) {
        Text(
            text = text,
            fontSize = 18.sp,
            fontWeight = if (selected || focused) FontWeight.Bold else FontWeight.Normal,
            color = if (focused) accent else MaterialTheme.colorScheme.onSurface
        )
    }
}

private fun formatSpeed(speed: Float): String =
    if (speed == speed.toInt().toFloat()) "${speed.toInt()}.0x" else "${speed}x"
