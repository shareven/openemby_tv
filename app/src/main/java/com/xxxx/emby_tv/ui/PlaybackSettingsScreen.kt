package com.xxxx.emby_tv.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.tv.material3.Border
import androidx.tv.material3.ClickableSurfaceDefaults
import androidx.tv.material3.ExperimentalTvMaterial3Api
import androidx.tv.material3.Icon
import androidx.tv.material3.LocalContentColor
import androidx.tv.material3.MaterialTheme
import androidx.tv.material3.Surface
import androidx.tv.material3.Text
import com.xxxx.emby_tv.R
import com.xxxx.emby_tv.data.local.PreferencesManager
import com.xxxx.emby_tv.data.repository.EmbyRepository
import com.xxxx.emby_tv.ui.components.BufferSettingRow
import com.xxxx.emby_tv.ui.components.IntroMarkerSection
import com.xxxx.emby_tv.ui.components.MarkerLibraryState
import com.xxxx.emby_tv.ui.components.MarkerLoadStatus
import com.xxxx.emby_tv.ui.components.subtitleLanguageLabels
import com.xxxx.emby_tv.ui.components.toMarkerLibraries
import com.xxxx.emby_tv.ui.player.SubtitleLanguageResolver
import com.xxxx.emby_tv.util.ExternalPlayerHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** 左侧分类，顺序即列表顺序 */
private enum class PlaybackSection { ExternalPlayer, DefaultPlayer, SourcePref, VideoAlign, SkipIntro, SubtitleLang, IntroMarker, Buffer }

private class SectionEntry(val section: PlaybackSection, val title: String, val summary: String?)

/** 右侧单选选项 */
private class OptionEntry(val label: String, val selected: Boolean, val value: Int)

/** 缓冲设置的一行（供右栏列表与底部说明共用） */
private class BufferRow(
    val nameResId: Int, val descResId: Int, val recommendResId: Int,
    val options: List<Int>, val value: Int, val formatResId: Int, val onChange: (Int) -> Unit
)

/**
 * 播放设置页：左右两栏布局。
 * 左栏为全部分类（带当前值摘要，一屏可见，上下键切换分类并即时预览右侧内容，右键进入右栏）；
 * 右栏显示所选分类的选项。返回键在 KeyDown 阶段拦截（与其他设置页一致），
 * 避免在 KeyUp 阶段消费导致 framework 残留返回键跟踪状态、下一次返回误触发首页的退出拦截。
 */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlaybackSettingsScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val prefs = remember { PreferencesManager(context) }

    // 外部播放器偏好：0 从不 / 1 总是 / 2 仅杜比视界
    var externalMode by remember { mutableIntStateOf(prefs.externalPlayerMode) }
    var preferredPlayerPkg by remember { mutableStateOf(prefs.preferredExternalPlayerPackage) }
    var players by remember { mutableStateOf<List<ExternalPlayerHelper.PlayerOption>>(emptyList()) }

    // 多片源版本优先：0 杜比视界优先 / 1 HDR优先 / 2 流畅优先 / 3 默认排序 / 4 清晰度优先
    var sourcePref by remember { mutableIntStateOf(prefs.sourcePreference) }

    // 视频尺寸对齐（解码兼容）：自动 / 固定 16 / 关闭
    var videoAlignment by remember { mutableIntStateOf(prefs.videoAlignment) }

    // 跳过片头
    var autoSkipIntro by remember { mutableStateOf(prefs.autoSkipIntro) }

    // 默认字幕语言："" 服务器默认 / "system" 跟随系统（默认） / "off" 不启用 / 其他为语言码
    var defaultSubLang by remember { mutableStateOf(prefs.defaultSubtitleLanguage) }
    val languageLabels = subtitleLanguageLabels()

    // 标记片头（服务端媒体库设置）
    var markerLibraries by remember { mutableStateOf<List<MarkerLibraryState>>(emptyList()) }
    var markerStatus by remember { mutableStateOf<MarkerLoadStatus>(MarkerLoadStatus.Loading) }

    // 缓冲设置
    var minBufferMs by remember { mutableIntStateOf(prefs.minBufferMs) }
    var maxBufferMs by remember { mutableIntStateOf(prefs.maxBufferMs) }
    var playbackBufferMs by remember { mutableIntStateOf(prefs.playbackBufferMs) }
    var rebufferMs by remember { mutableIntStateOf(prefs.rebufferMs) }
    var bufferSizeBytes by remember { mutableIntStateOf(prefs.bufferSizeBytes) }

    // 当前选中的分类与左栏焦点
    var selectedSection by remember { mutableStateOf(PlaybackSection.ExternalPlayer) }
    val sectionFocusRequesters = remember { PlaybackSection.entries.map { FocusRequester() } }
    // 绑定到右栏当前分类的第一行，供从左栏按右键进入时聚焦
    val rightFirstFocus = remember { FocusRequester() }
    // 缓冲设置：当前聚焦的行，用于在底部显示其说明
    var focusedBufferIndex by remember { mutableIntStateOf(0) }

    // 从左栏进入右栏：优先聚焦右栏第一行；标记片头区块首行不可预知，走默认焦点搜索。
    // 注意：未绑定的 FocusRequester 调 requestFocus() 不会抛异常，不能用 runCatching 判断是否生效
    fun enterRightPane() {
        val useFirstRow = selectedSection != PlaybackSection.IntroMarker
        val requested = useFirstRow && runCatching { rightFirstFocus.requestFocus() }.isSuccess
        if (!requested) focusManager.moveFocus(FocusDirection.Right)
    }

    LaunchedEffect(Unit) {
        try {
            val libs = toMarkerLibraries(EmbyRepository.getInstance(context).getVirtualFolders())
            if (libs.isEmpty()) {
                markerStatus = MarkerLoadStatus.NoLibraries
            } else {
                markerLibraries = libs
                markerStatus = MarkerLoadStatus.Loaded
            }
        } catch (e: Exception) {
            // 4xx：权限不足（需管理员）；其他：网络/服务异常
            markerStatus = if (e.message?.contains("HTTP Error: 4") == true) {
                MarkerLoadStatus.Denied
            } else {
                MarkerLoadStatus.Failed
            }
        }
    }

    LaunchedEffect(Unit) {
        kotlinx.coroutines.delay(150)
        try {
            sectionFocusRequesters[selectedSection.ordinal].requestFocus()
        } catch (_: Exception) {
        }
        players = withContext(Dispatchers.IO) {
            ExternalPlayerHelper.queryPlayers(context)
        }
    }

    // 左栏分类及其当前值摘要
    val externalModeLabel = stringResource(
        when (externalMode) {
            1 -> R.string.external_player_always
            2 -> R.string.external_player_dv_only
            else -> R.string.external_player_never
        }
    )
    val playerLabel = players.find { it.packageName == preferredPlayerPkg }?.label
        ?: stringResource(R.string.external_player_system)
    val sourcePrefLabel = stringResource(
        when (sourcePref) {
            0 -> R.string.source_pref_dv_first
            1 -> R.string.source_pref_hdr_first
            2 -> R.string.source_pref_smooth
            4 -> R.string.source_pref_quality_first
            else -> R.string.source_pref_default
        }
    )
    val alignLabel = stringResource(
        when (videoAlignment) {
            PreferencesManager.VIDEO_ALIGN_FORCE_16 -> R.string.video_align_force
            PreferencesManager.VIDEO_ALIGN_OFF -> R.string.video_align_off
            else -> R.string.video_align_auto
        }
    )
    val skipIntroLabel = stringResource(if (autoSkipIntro) R.string.auto_skip_intro else R.string.manual_skip_intro)
    val subtitleLabel = when (defaultSubLang) {
        "" -> stringResource(R.string.subtitle_lang_server_default)
        "system" -> stringResource(R.string.subtitle_lang_system)
        "off" -> stringResource(R.string.subtitle_lang_off)
        else -> languageLabels[defaultSubLang] ?: defaultSubLang
    }

    val sections = listOf(
        SectionEntry(PlaybackSection.ExternalPlayer, stringResource(R.string.external_player_preference), externalModeLabel),
        SectionEntry(PlaybackSection.DefaultPlayer, stringResource(R.string.default_external_player), playerLabel),
        SectionEntry(PlaybackSection.SourcePref, stringResource(R.string.source_preference), sourcePrefLabel),
        SectionEntry(PlaybackSection.VideoAlign, stringResource(R.string.video_align_section), alignLabel),
        SectionEntry(PlaybackSection.SkipIntro, stringResource(R.string.skip_intro), skipIntroLabel),
        SectionEntry(PlaybackSection.SubtitleLang, stringResource(R.string.default_subtitle_language), subtitleLabel),
        SectionEntry(PlaybackSection.IntroMarker, stringResource(R.string.intro_marker_section), null),
        SectionEntry(PlaybackSection.Buffer, stringResource(R.string.buffer_settings), null),
    )

    // 右栏各分类的选项（LazyListScope 内不能调用 stringResource，需在此预先构建）
    val externalModeOptions = listOf(
        OptionEntry(stringResource(R.string.external_player_never), externalMode == 0, 0),
        OptionEntry(stringResource(R.string.external_player_always), externalMode == 1, 1),
        OptionEntry(stringResource(R.string.external_player_dv_only), externalMode == 2, 2),
    )
    val systemPlayerLabel = stringResource(R.string.external_player_system)
    val sourcePrefOptions = listOf(
        OptionEntry(stringResource(R.string.source_pref_dv_first), sourcePref == 0, 0),
        OptionEntry(stringResource(R.string.source_pref_hdr_first), sourcePref == 1, 1),
        OptionEntry(stringResource(R.string.source_pref_smooth), sourcePref == 2, 2),
        OptionEntry(stringResource(R.string.source_pref_quality_first), sourcePref == 4, 4),
        OptionEntry(stringResource(R.string.source_pref_default), sourcePref == 3, 3),
    )
    val videoAlignOptions = listOf(
        OptionEntry(stringResource(R.string.video_align_auto), videoAlignment == PreferencesManager.VIDEO_ALIGN_AUTO, PreferencesManager.VIDEO_ALIGN_AUTO),
        OptionEntry(stringResource(R.string.video_align_force), videoAlignment == PreferencesManager.VIDEO_ALIGN_FORCE_16, PreferencesManager.VIDEO_ALIGN_FORCE_16),
        OptionEntry(stringResource(R.string.video_align_off), videoAlignment == PreferencesManager.VIDEO_ALIGN_OFF, PreferencesManager.VIDEO_ALIGN_OFF),
    )
    val skipIntroOptions = listOf(
        OptionEntry(stringResource(R.string.manual_skip_intro), !autoSkipIntro, 0),
        OptionEntry(stringResource(R.string.auto_skip_intro), autoSkipIntro, 1),
    )
    // 默认字幕语言：两列网格，14 个选项一屏可见
    val subtitleCodes = listOf("", "system", *SubtitleLanguageResolver.commonLanguages.toTypedArray(), "off")
    val subtitleOptions = listOf(
        stringResource(R.string.subtitle_lang_server_default),
        stringResource(R.string.subtitle_lang_system),
        *SubtitleLanguageResolver.commonLanguages.map { languageLabels[it] ?: it }.toTypedArray(),
        stringResource(R.string.subtitle_lang_off),
    ).mapIndexed { index, label -> OptionEntry(label, defaultSubLang == subtitleCodes[index], index) }
    val markerStatusText = when (markerStatus) {
        MarkerLoadStatus.Loading -> stringResource(R.string.intro_marker_loading)
        MarkerLoadStatus.Denied -> stringResource(R.string.intro_marker_need_admin)
        MarkerLoadStatus.Failed -> stringResource(R.string.intro_marker_load_failed)
        MarkerLoadStatus.NoLibraries -> stringResource(R.string.intro_marker_no_libraries)
        MarkerLoadStatus.Loaded -> ""
    }

    val bufferRows = listOf(
        BufferRow(R.string.min_buffer, R.string.min_buffer_desc, R.string.min_buffer_recommend,
            listOf(15_000, 20_000, 30_000, 45_000, 60_000, 90_000, 120_000), minBufferMs, R.string.seconds,
            { minBufferMs = it; prefs.minBufferMs = it }),
        BufferRow(R.string.max_buffer, R.string.max_buffer_desc, R.string.max_buffer_recommend,
            listOf(30_000, 60_000, 90_000, 120_000, 180_000, 300_000), maxBufferMs, R.string.seconds,
            { maxBufferMs = it; prefs.maxBufferMs = it }),
        BufferRow(R.string.playback_buffer, R.string.playback_buffer_desc, R.string.playback_buffer_recommend,
            listOf(1_000, 2_000, 3_000, 5_000, 8_000, 10_000), playbackBufferMs, R.string.seconds,
            { playbackBufferMs = it; prefs.playbackBufferMs = it }),
        BufferRow(R.string.rebuffer, R.string.rebuffer_desc, R.string.rebuffer_recommend,
            listOf(3_000, 5_000, 8_000, 10_000, 15_000, 20_000), rebufferMs, R.string.seconds,
            { rebufferMs = it; prefs.rebufferMs = it }),
        BufferRow(R.string.buffer_size, R.string.buffer_size_desc, R.string.buffer_size_recommend,
            listOf(32_768_000, 65_536_000, 134_217_728, 268_435_456, 536_870_912), bufferSizeBytes, R.string.mega_bytes,
            { bufferSizeBytes = it; prefs.bufferSizeBytes = it }),
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .onKeyEvent { event ->
                if (event.key == Key.Back && event.type == KeyEventType.KeyDown) {
                    onBack()
                    true
                } else false
            },
        contentAlignment = Alignment.Center
    ) {
        // 与设置主页保持一致：无外层卡片，标题居中，内容区左右两栏
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 48.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = stringResource(R.string.playback_settings),
                style = MaterialTheme.typography.headlineMedium,
                color = Color.White,
                fontWeight = FontWeight.Bold
            )

            Spacer(modifier = Modifier.height(18.dp))

            Row(modifier = Modifier.weight(1f).fillMaxWidth()) {
                // ===== 左栏：分类列表 =====
                LazyColumn(
                    modifier = Modifier
                        .width(280.dp)
                        .fillMaxHeight()
                        .onKeyEvent { event ->
                            if (event.key == Key.DirectionRight && event.type == KeyEventType.KeyDown) {
                                // 标记片头区块不拦截，交给系统默认焦点搜索进入右栏
                                if (selectedSection == PlaybackSection.IntroMarker) false
                                else {
                                    enterRightPane()
                                    true
                                }
                            } else false
                        },
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    itemsIndexed(sections, key = { _, entry -> entry.section }) { index, entry ->
                        val isSelected = entry.section == selectedSection
                        SectionItem(
                            title = entry.title,
                            summary = entry.summary,
                            isSelected = isSelected,
                            modifier = Modifier
                                .onFocusChanged { state ->
                                    if (state.isFocused) selectedSection = entry.section
                                }
                                .focusRequester(sectionFocusRequesters[index]),
                            onClick = {
                                selectedSection = entry.section
                                enterRightPane()
                            }
                        )
                    }
                }

                Spacer(modifier = Modifier.width(20.dp))

                // ===== 右栏：所选分类的选项 =====
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .onKeyEvent { event ->
                            // 左键或返回键：回到左栏当前分类（缓冲设置的左右键用于调节值，返回键作为"上一级"）
                            if (event.type == KeyEventType.KeyDown &&
                                (event.key == Key.DirectionLeft || event.key == Key.Back)
                            ) {
                                runCatching { sectionFocusRequesters[selectedSection.ordinal].requestFocus() }
                                true
                            } else false
                        }
                ) {
                    Text(
                        text = sections[selectedSection.ordinal].title,
                        style = MaterialTheme.typography.titleSmall,
                        color = Color.White.copy(alpha = 0.75f),
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )

                    LazyColumn(
                        modifier = Modifier.weight(1f),
                        contentPadding = PaddingValues(vertical = 2.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        when (selectedSection) {
                            PlaybackSection.ExternalPlayer -> optionRows(externalModeOptions, rightFirstFocus) {
                                externalMode = it
                                prefs.externalPlayerMode = it
                            }

                            PlaybackSection.DefaultPlayer -> {
                                item {
                                    SettingOptionRow(
                                        title = systemPlayerLabel,
                                        isSelected = preferredPlayerPkg.isEmpty(),
                                        modifier = Modifier.focusRequester(rightFirstFocus)
                                    ) {
                                        preferredPlayerPkg = ""
                                        prefs.preferredExternalPlayerPackage = ""
                                    }
                                }
                                items(players, key = { it.packageName ?: it.label }) { player ->
                                    SettingOptionRow(
                                        title = player.label,
                                        isSelected = preferredPlayerPkg == player.packageName
                                    ) {
                                        preferredPlayerPkg = player.packageName ?: ""
                                        prefs.preferredExternalPlayerPackage = preferredPlayerPkg
                                    }
                                }
                            }

                            PlaybackSection.SourcePref -> optionRows(sourcePrefOptions, rightFirstFocus) {
                                sourcePref = it
                                prefs.sourcePreference = it
                            }

                            PlaybackSection.VideoAlign -> optionRows(videoAlignOptions, rightFirstFocus) {
                                videoAlignment = it
                                prefs.videoAlignment = it
                            }

                            PlaybackSection.SkipIntro -> optionRows(skipIntroOptions, rightFirstFocus) {
                                autoSkipIntro = it == 1
                                prefs.autoSkipIntro = autoSkipIntro
                            }

                            PlaybackSection.SubtitleLang -> optionGrid(subtitleOptions, rightFirstFocus) { index ->
                                defaultSubLang = subtitleCodes[index]
                                prefs.defaultSubtitleLanguage = defaultSubLang
                            }

                            PlaybackSection.IntroMarker -> {
                                if (markerStatus == MarkerLoadStatus.Loaded) {
                                    item {
                                        IntroMarkerSection(
                                            libraries = markerLibraries,
                                            onUpdateLibrary = { itemId, update ->
                                                markerLibraries = markerLibraries.map {
                                                    if (it.itemId == itemId) update(it) else it
                                                }
                                            },
                                            showDescription = true,
                                            rowSpacing = 8.dp,
                                            optionRow = { label, selected, onClick ->
                                                SettingOptionRow(
                                                    title = label,
                                                    isSelected = selected,
                                                    onClick = onClick
                                                )
                                            }
                                        )
                                    }
                                } else {
                                    item { MarkerDescText(markerStatusText) }
                                }
                            }

                            PlaybackSection.Buffer -> {
                                itemsIndexed(bufferRows) { index, row ->
                                    BufferSettingRow(
                                        nameResId = row.nameResId,
                                        descResId = row.descResId,
                                        recommendResId = row.recommendResId,
                                        options = row.options,
                                        currentValue = row.value,
                                        onValueChange = row.onChange,
                                        formatResId = row.formatResId,
                                        showDescription = false,
                                        chipFocusRequester = if (index == 0) rightFirstFocus else null,
                                        modifier = Modifier.onFocusChanged { state ->
                                            if (state.hasFocus) focusedBufferIndex = index
                                        }
                                    )
                                }
                                item {
                                    // 重置默认（账号页按钮样式：聚焦白底黑字）
                                    ResetBufferButton(
                                        onClick = {
                                            val defaults = prefs.getBufferDefaults()
                                            minBufferMs = defaults.minBufferMs
                                            maxBufferMs = defaults.maxBufferMs
                                            playbackBufferMs = defaults.playbackBufferMs
                                            rebufferMs = defaults.rebufferMs
                                            bufferSizeBytes = defaults.bufferSizeBytes
                                            prefs.resetBufferDefaults()
                                        }
                                    )
                                }
                            }
                        }
                    }

                    // 缓冲设置：底部显示当前聚焦项的说明与推荐值
                    if (selectedSection == PlaybackSection.Buffer) {
                        val focused = bufferRows[focusedBufferIndex.coerceIn(bufferRows.indices)]
                        BufferHelpText(descResId = focused.descResId, recommendResId = focused.recommendResId)
                    }
                }
            }
        }
    }
}

/** 单列选项列表；第一行绑定 firstFocusRequester，供左栏按右键进入时聚焦 */
private fun LazyListScope.optionRows(
    options: List<OptionEntry>,
    firstFocusRequester: FocusRequester,
    onSelect: (Int) -> Unit
) {
    itemsIndexed(options) { index, option ->
        SettingOptionRow(
            title = option.label,
            isSelected = option.selected,
            onClick = { onSelect(option.value) },
            modifier = if (index == 0) Modifier.focusRequester(firstFocusRequester) else Modifier
        )
    }
}

/** 两列选项网格，每行两个，奇数时末行留空；首个选项绑定 firstFocusRequester */
private fun LazyListScope.optionGrid(
    options: List<OptionEntry>,
    firstFocusRequester: FocusRequester,
    onSelect: (Int) -> Unit
) {
    items(options.chunked(2)) { rowOptions ->
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            rowOptions.forEachIndexed { indexInRow, option ->
                val isFirst = option === options.first()
                SettingOptionRow(
                    title = option.label,
                    isSelected = option.selected,
                    onClick = { onSelect(option.value) },
                    modifier = Modifier
                        .weight(1f)
                        .then(if (isFirst) Modifier.focusRequester(firstFocusRequester) else Modifier)
                )
                if (indexInRow == 0 && rowOptions.size == 1) {
                    Spacer(modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/** 左栏分类项：标题 + 当前值摘要 */
@Composable
private fun SectionItem(
    title: String,
    summary: String?,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    // 聚焦时容器为白底，文字需切为深色；标题由 Surface 的 contentColor 自动处理，副标题需手动跟随
    var isFocused by remember { mutableStateOf(false) }

    Surface(
        onClick = onClick,
        modifier = modifier
            .onFocusChanged { isFocused = it.isFocused }
            .fillMaxWidth()
            .height(48.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary))
            } else {
                Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)))
            },
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.2f)
            else Color.White.copy(alpha = 0.05f),
            focusedContainerColor = Color.White.copy(alpha = 0.95f),
            contentColor = Color.White,
            focusedContentColor = Color.Black
        )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 14.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                ),
                fontSize = 15.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (summary != null) {
                Text(
                    text = summary,
                    style = MaterialTheme.typography.bodySmall,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 1.dp),
                    color = when {
                        isFocused -> Color.Black.copy(alpha = 0.6f)
                        isSelected -> Color.White.copy(alpha = 0.85f)
                        else -> Color.White.copy(alpha = 0.55f)
                    }
                )
            }
        }
    }
}

/** 缓冲设置底部的说明文字（跟随当前聚焦的设置项） */
@Composable
private fun BufferHelpText(descResId: Int, recommendResId: Int) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
            .padding(top = 8.dp)
    ) {
        Text(
            text = stringResource(descResId),
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.7f),
            fontSize = 13.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = stringResource(recommendResId),
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.5f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(top = 2.dp)
        )
    }
}

/** 恢复缓冲默认值按钮（账号页按钮样式：聚焦白底黑字） */
@Composable
private fun ResetBufferButton(onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))),
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.White.copy(alpha = 0.08f),
            focusedContainerColor = Color.White.copy(alpha = 0.95f),
            contentColor = Color.White,
            focusedContentColor = Color.Black
        )
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = stringResource(R.string.reset_default),
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = FontWeight.SemiBold
                )
            )
        }
    }
}

/**
 * 设置选项行（账号页样式）：
 * 未聚焦：5% 白底 + 12% 白边框；选中项：主题色边框 + 淡色背景 + 对勾
 * 聚焦：白色背景 + 黑色文字 + 2dp 白边框
 */
@Composable
private fun SettingOptionRow(
    title: String,
    isSelected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        onClick = onClick,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = ClickableSurfaceDefaults.shape(RoundedCornerShape(12.dp)),
        scale = ClickableSurfaceDefaults.scale(focusedScale = 1.02f),
        border = ClickableSurfaceDefaults.border(
            border = if (isSelected) {
                Border(BorderStroke(2.dp, MaterialTheme.colorScheme.tertiary))
            } else {
                Border(BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)))
            },
            focusedBorder = Border(BorderStroke(2.dp, Color.White))
        ),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = if (isSelected) MaterialTheme.colorScheme.onTertiary.copy(alpha = 0.2f)
            else Color.White.copy(alpha = 0.05f),
            focusedContainerColor = Color.White.copy(alpha = 0.95f),
            contentColor = if (isSelected) MaterialTheme.colorScheme.primary else Color.White,
            focusedContentColor = Color.Black
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium.copy(
                    fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                ),
                fontSize = 16.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (isSelected) {
                Icon(
                    imageVector = Icons.Default.Check,
                    contentDescription = null,
                    modifier = Modifier.width(22.dp),
                    tint = LocalContentColor.current
                )
            }
        }
    }
}

/** 标记片头区块的说明/状态文字 */
@Composable
private fun MarkerDescText(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = Color.White.copy(alpha = 0.6f),
        lineHeight = 18.sp,
        modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
    )
}
