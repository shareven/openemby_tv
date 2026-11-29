package com.xxxx.emby_tv.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Keyboard
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PlayCircle
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Subtitles
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Text
import com.xxxx.emby_tv.R
import com.xxxx.emby_tv.ui.components.MenuListItem
import com.xxxx.emby_tv.ui.components.ThemeSelectionDialog
import com.xxxx.emby_tv.ui.viewmodel.MainViewModel

/**
 * 设置汇总页：菜单中只保留一个“设置”入口，具体设置从这里进入。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun SettingsScreen(
    mainViewModel: MainViewModel,
    onNavigate: (String) -> Unit,
    onBack: () -> Unit
) {
    var showThemeDialog by remember { mutableStateOf(false) }
    val primaryColor = MaterialTheme.colorScheme.secondary
    val firstFocusRequester = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(100)
        try {
            firstFocusRequester.requestFocus()
        } catch (_: Exception) {
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 48.dp)
            .onKeyEvent { keyEvent ->
                if (keyEvent.type == KeyEventType.KeyDown && keyEvent.key == Key.Back) {
                    onBack()
                    true
                } else false
            },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            text = stringResource(R.string.settings),
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(32.dp))

        val itemModifier = Modifier
            .fillMaxWidth(0.5f)
            .focusRequester(firstFocusRequester)

        MenuListItem(
            text = stringResource(R.string.theme_color),
            icon = Icons.Filled.Palette,
            onClick = { showThemeDialog = true },
            primaryColor = primaryColor,
            modifier = itemModifier
        )
        Spacer(modifier = Modifier.height(12.dp))

        MenuListItem(
            text = stringResource(R.string.playback_settings),
            icon = Icons.Filled.PlayCircle,
            onClick = { onNavigate("playback_settings") },
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth(0.5f)
        )
        Spacer(modifier = Modifier.height(12.dp))

        MenuListItem(
            text = stringResource(R.string.proxy_settings),
            icon = Icons.Filled.Settings,
            onClick = { onNavigate("proxy_settings") },
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth(0.5f)
        )
        Spacer(modifier = Modifier.height(12.dp))

        MenuListItem(
            text = stringResource(R.string.key_settings),
            icon = Icons.Filled.Keyboard,
            onClick = { onNavigate("key_settings") },
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth(0.5f)
        )
        Spacer(modifier = Modifier.height(12.dp))

        MenuListItem(
            text = stringResource(R.string.security_settings),
            icon = Icons.Filled.Lock,
            onClick = { onNavigate("security_settings") },
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth(0.5f)
        )
        Spacer(modifier = Modifier.height(12.dp))

        MenuListItem(
            text = stringResource(R.string.online_subtitle_settings),
            icon = Icons.Filled.Subtitles,
            onClick = { onNavigate("online_subtitle_settings") },
            primaryColor = primaryColor,
            modifier = Modifier.fillMaxWidth(0.5f)
        )
    }

    if (showThemeDialog) {
        ThemeSelectionDialog(
            onDismiss = { showThemeDialog = false },
            onThemeSelected = { themeColor ->
                mainViewModel.saveThemeId(themeColor.id)
                showThemeDialog = false
            }
        )
    }
}
