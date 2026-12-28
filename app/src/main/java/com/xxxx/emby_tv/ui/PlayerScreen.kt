package com.xxxx.emby_tv.ui

import android.app.ActivityManager
import android.content.Context
import android.content.pm.ApplicationInfo
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.*
import androidx.tv.material3.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.MimeTypes
import androidx.media3.common.Timeline
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.common.audio.SonicAudioProcessor
import androidx.media3.common.text.CueGroup
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.ForwardingAudioSink
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import androidx.media3.ui.PlayerView
import androidx.compose.ui.res.stringResource
import androidx.media3.common.Format
import androidx.media3.common.PlaybackException
import androidx.media3.common.util.UnstableApi
import androidx.media3.common.util.Util
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DecoderReuseEvaluation
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.mediacodec.MediaCodecInfo
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.Renderer
import androidx.media3.exoplayer.video.MediaCodecVideoRenderer
import androidx.media3.exoplayer.video.VideoRendererEventListener
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.upstream.BandwidthMeter
import androidx.media3.exoplayer.upstream.DefaultBandwidthMeter
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.CaptionStyleCompat
import androidx.media3.ui.SubtitleView
import com.xxxx.emby_tv.R
import com.xxxx.emby_tv.Utils
import com.xxxx.emby_tv.isHdrVideoTrackActive
import com.xxxx.emby_tv.pickPreferredMediaSource
import com.xxxx.emby_tv.data.repository.EmbyRepository
import com.xxxx.emby_tv.data.model.BaseItemDto
import com.xxxx.emby_tv.data.model.MediaDto
import com.xxxx.emby_tv.data.model.MediaStreamDto
import com.xxxx.emby_tv.data.model.RemoteSubtitleInfoDto
import com.xxxx.emby_tv.data.model.SessionDto
import com.xxxx.emby_tv.ui.components.PlayerMenu
import com.xxxx.emby_tv.ui.components.PlayerOverlay
import com.xxxx.emby_tv.ui.components.ResumePlaybackButtons
import com.xxxx.emby_tv.ui.components.SkipIntroButton
import com.xxxx.emby_tv.ui.components.getAudioTrack

import com.xxxx.emby_tv.ui.player.MkvCompressedSubtitleDetector
import com.xxxx.emby_tv.ui.player.PlayerTrackManager
import com.xxxx.emby_tv.ui.player.SubtitleConfigBuilder
import com.xxxx.emby_tv.ui.player.SubtitleLanguageResolver
import com.xxxx.emby_tv.ui.player.SubtitleOffsetController
import com.xxxx.emby_tv.ui.viewmodel.PlayerViewModel
import com.xxxx.emby_tv.data.repository.OnlineSubtitleRepository
import com.xxxx.emby_tv.util.ErrorHandler
import com.xxxx.emby_tv.util.ExternalPlayerHelper
import com.xxxx.emby_tv.util.IntroSkipHelper
import com.xxxx.emby_tv.util.ZidooHelper
import com.xxxx.emby_tv.data.local.PreferencesManager
import com.xxxx.emby_tv.data.remote.EmbyApi
import com.xxxx.emby_tv.data.remote.EmbyApi.CLIENT_VERSION
import com.xxxx.emby_tv.data.remote.HttpClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 播放器界面（Screen）- 使用 PlayerViewModel
 */
// 字幕顶部预留比例：UI 100% 映射到实际 88%，保证字幕不出屏
private const val SUBTITLE_TOP_RESERVED_FRACTION = 0.12f

// 音频安全模式（进程级）：
// 部分电视固件在"多声道 PCM → 立体声"系统降混路径上存在 bug，触发后音频 HAL 卡死，
// AudioTrack 创建持续返回 DEAD_OBJECT（有画面无声音、一直转圈加载），只能重启电视恢复。
// 触发过一次故障后，本进程内后续播放器一律直接以立体声安全模式构建，从源头避开该路径；
// 重启 APP 后自动重试原生多声道。
private var audioSafeModeChannels = -1
private const val AUDIO_RECOVERY_TAG = "AudioRecovery"
private const val SPEED_TUNNEL_TAG = "SpeedTunnel"

// 媒体流请求 User-Agent 候选表（按顺序使用）。默认用 App 自身标识；
// 部分中转服务端会把它拉黑（第一跳 /emby/videos/... 正常 302，第二跳 403），
// 被拒后自动切到下一个通用 UA 重建播放器重试。
private val STREAM_USER_AGENTS = listOf(
    EmbyApi.CLIENT + "/" + CLIENT_VERSION,
    "okhttp/5.0.0-alpha.14",
    "okhttp/4.12.0",
)

/**
 * 视频尺寸对齐：部分硬件解码器（如小米电视的 MTK C2MtkVdecTv）按 16x16 块分配输出缓冲，
 * 遇到 3840x1636 这类"高度不是 16 的倍数"的片源会分配失败并无限重试，最终播放失败：
 *   E C2MtkVdecTv_C2MIX: newBuffer_l [level_1.no_bm.graphic.bq] fetch block err status:22
 * 1636 = 16*102 + 4，尾部 4 行凑不满一个块。
 *
 * 修法：在把 Format 交给解码器之前把宽高向上对齐（1636 → 1648），解码器即可按整块分配；
 * 输出帧的裁剪来自码流，PlayerView 仍按 3840x1636 显示，观感无差异。
 * 对齐目标优先用解码器自己声明的对齐（MediaCodecInfo.alignVideoSize），
 * 设置里也可强制固定 16（兜底"需要 16 对齐但没如实声明"的解码器）或完全关闭。
 */
fun ceilToMultiple(value: Int, align: Int): Int =
    if (align > 1 && value > 0) (value + align - 1) / align * align else value

/** 返回把宽高改为 [w]×[h] 的 Format；尺寸没变则原样返回 */
fun withAlignedSize(
    format: androidx.media3.common.Format,
    w: Int,
    h: Int
): androidx.media3.common.Format {
    if (w <= 0 || h <= 0 || (w == format.width && h == format.height)) return format
    val maxInput = if (format.maxInputSize > 0) format.maxInputSize else w * h * 4
    return format.buildUpon()
        .setWidth(w)
        .setHeight(h)
        .setMaxInputSize(maxInput)
        .build()
}

/**
 * 自定义视频渲染器，落地视频尺寸对齐（见 [ceilToMultiple] 上方说明）。
 */
@UnstableApi
fun createAlignedVideoRenderer(
    context: Context,
    mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
    enableDecoderFallback: Boolean,
    alignMode: Int,
    eventHandler: Handler,
    eventListener: VideoRendererEventListener,
    allowedVideoJoiningTimeMs: Long = 5000L
): MediaCodecVideoRenderer {
    return object : MediaCodecVideoRenderer(
        context,
        mediaCodecSelector,
        allowedVideoJoiningTimeMs,
        enableDecoderFallback,
        eventHandler,
        eventListener,
        /* maxDroppedFramesToNotify= */ 0
    ) {
        /**
         * KEY_WIDTH / KEY_HEIGHT 就是在 getMediaFormat 里写到解码器上的。
         * 这里按设置把交给解码器的宽高向上对齐，codecMaxValues 同步抬高，避免 KEY_MAX_* 小于实际尺寸。
         */
        override fun getMediaFormat(
            format: androidx.media3.common.Format,
            codecMimeType: String,
            codecMaxValues: CodecMaxValues,
            codecOperatingRate: Float,
            deviceNeedsNoPostProcessWorkaround: Boolean,
            tunnelingAudioSessionId: Int
        ): android.media.MediaFormat {
            val info = runCatching { codecInfo }.getOrNull()
            val declared = info?.capabilities?.videoCapabilities
            // 自动：按解码器自己声明的对齐取整；强制：固定 16
            val target = if (alignMode == PreferencesManager.VIDEO_ALIGN_FORCE_16) {
                android.graphics.Point(ceilToMultiple(format.width, 16), ceilToMultiple(format.height, 16))
            } else {
                val p = if (info != null) {
                    runCatching { info.alignVideoSize(format.width, format.height) }.getOrNull()
                } else null
                android.graphics.Point(p?.x ?: format.width, p?.y ?: format.height)
            }
            val aligned = withAlignedSize(format, target.x, target.y)
            // 每次解码器初始化打一行，方便在设备上确认解码器名、声明对齐与实际取整结果
            Log.i(
                "VideoAlign",
                "mode=$alignMode codec=${info?.name} declared=${declared?.widthAlignment}x${declared?.heightAlignment} " +
                    "${format.width}x${format.height} -> ${aligned.width}x${aligned.height}"
            )
            val maxValues = if (aligned !== format) {
                CodecMaxValues(
                    if (codecMaxValues.width > 0) maxOf(codecMaxValues.width, aligned.width) else codecMaxValues.width,
                    if (codecMaxValues.height > 0) maxOf(codecMaxValues.height, aligned.height) else codecMaxValues.height,
                    codecMaxValues.inputSize
                )
            } else {
                codecMaxValues
            }
            return super.getMediaFormat(
                aligned,
                codecMimeType,
                maxValues,
                codecOperatingRate,
                deviceNeedsNoPostProcessWorkaround,
                tunnelingAudioSessionId
            )
        }
    }
}

/**
 * 手写声道混合矩阵。不使用 ChannelMixingMatrix.create()：
 * 它只实现了少数组合（如 6->2、8->2），对 3->2、4->2、5->2、7->2 等会直接抛
 * UnsupportedOperationException（曾导致进入播放页即闪退）。
 *
 * 一维系数数组布局（由 media3 源码确认）：coefficients[inputChannel * outputChannelCount + outputChannel]
 *
 * @param inputChannels 输入声道数 (1..8)
 * @param outputChannels 输出声道数，小于输入声道数时执行降混
 */
private fun buildChannelMixingMatrix(inputChannels: Int, outputChannels: Int): ChannelMixingMatrix {
    val coefficients: FloatArray = if (inputChannels == outputChannels) {
        // 恒等矩阵
        FloatArray(inputChannels * outputChannels).also { c ->
            for (ch in 0 until inputChannels) c[ch * outputChannels + ch] = 1f
        }
    } else if (outputChannels == 2) {
        // 降混到立体声。各声道数的标准 WAV 声道序：
        // 3:FL,FR,FC  4:FL,FR,BL,BR  5:FL,FR,FC,BL,BR  6:FL,FR,FC,LFE,BL,BR
        // 7:FL,FR,FC,LFE,BC,SL,SR  8:FL,FR,FC,LFE,BL,BR,SL,SR
        // 约定（同 ITU-R/系统降混）：FL/FR 直通，FC 双侧 0.707，LFE 丢弃，
        // BL/SL 折叠到 FL，BR/SR 折叠到 FR，BC 双侧 0.707
        val g = 0.70710678f
        val toStereo: Array<Pair<Float, Float>> = when (inputChannels) {
            1 -> arrayOf(1f to 1f)
            3 -> arrayOf(1f to 0f, 0f to 1f, g to g)
            4 -> arrayOf(1f to 0f, 0f to 1f, g to 0f, 0f to g)
            5 -> arrayOf(1f to 0f, 0f to 1f, g to g, g to 0f, 0f to g)
            6 -> arrayOf(1f to 0f, 0f to 1f, g to g, 0f to 0f, g to 0f, 0f to g)
            7 -> arrayOf(1f to 0f, 0f to 1f, g to g, 0f to 0f, g to g, g to 0f, 0f to g)
            8 -> arrayOf(1f to 0f, 0f to 1f, g to g, 0f to 0f, g to 0f, 0f to g, g to 0f, 0f to g)
            else -> Array(inputChannels) { i ->
                when (i) {
                    0 -> 1f to 0f
                    1 -> 0f to 1f
                    2 -> g to g   // FC
                    3 -> 0f to 0f // LFE
                    else -> if (i % 2 == 0) g to 0f else 0f to g
                }
            }
        }
        FloatArray(inputChannels * 2).also { c ->
            toStereo.forEachIndexed { i, pair ->
                c[i * 2] = pair.first      // 输入声道 i → 输出 FL
                c[i * 2 + 1] = pair.second // 输入声道 i → 输出 FR
            }
        }
    } else {
        // 罕见组合（输入 > 输出 >= 3）：前 outputChannels 路恒等，多余声道丢弃
        FloatArray(inputChannels * outputChannels).also { c ->
            for (ch in 0 until outputChannels) c[ch * outputChannels + ch] = 1f
        }
    }
    return ChannelMixingMatrix(inputChannels, outputChannels, coefficients)
}

/**
 * 倍速模式下屏蔽编码直通的 AudioSink 包装器。
 *
 * 部分电视（如 TCL MT5879）对 TrueHD/AC3/EAC3 走音频直通（OFFLOAD bitstream）输出，
 * media3 对编码流无法应用 Sonic 软件变速，表现为倍速参数被接受但实际播放恒为 1.0x。
 * 非 1.0 倍速时用本包装器拒绝所有非 PCM 格式，强制渲染器走解码（FFmpeg 扩展）→ PCM →
 * Sonic 变速路径；恢复 1.0 倍速后重建回原生直通能力的播放器。
 *
 * 注：media3 的 setAudioCapabilities 在 Builder 携带 context 时会被忽略（内部传 null），
 * 无法通过该 API 动态收窄直通能力，只能在构建时用包装器实现。
 */
@androidx.annotation.OptIn(UnstableApi::class)
private class SpeedPassthroughBlockingSink(
    wrapped: AudioSink,
    private val blockPassthrough: Boolean
) : ForwardingAudioSink(wrapped) {

    override fun supportsFormat(format: Format): Boolean {
        if (blockPassthrough && !Util.isEncodingLinearPcm(format.pcmEncoding)) {
            return false
        }
        return super.supportsFormat(format)
    }

    override fun getFormatSupport(format: Format): Int {
        if (blockPassthrough && !Util.isEncodingLinearPcm(format.pcmEncoding)) {
            return AudioSink.SINK_FORMAT_UNSUPPORTED
        }
        return super.getFormatSupport(format)
    }
}

/**
 * HDR 播放时可整层压暗的字幕容器（SubtitleView 是 final 类，无法继承，故外包一层）。
 *
 * 电视在 HDR 模式下会把 SDR 的 UI 图层整体提亮，纯白字幕会被推到几百 nit 而刺眼，
 * 且系统没有 API 能单独控制 UI 图层亮度。这里用颜色滤镜缩减字幕层 RGB（不影响透明度），
 * 文本字幕、ASS 内嵌样式、PGS 图形字幕都能一起压暗；SDR 播放时不压暗。
 */
@androidx.annotation.OptIn(UnstableApi::class)
private class HdrDimmableSubtitleView(context: Context) : FrameLayout(context) {
    val subtitleView = SubtitleView(context)
    private var dimFactor = 1f

    init {
        addView(
            subtitleView,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        )
    }

    /** @param factor 1.0 表示不压暗，越小越暗 */
    fun setSubtitleDim(factor: Float) {
        val newFactor = factor.coerceIn(0.1f, 1f)
        if (newFactor == dimFactor) return
        dimFactor = newFactor
        if (newFactor >= 0.999f) {
            setLayerType(LAYER_TYPE_NONE, null)
            return
        }
        val paint = Paint().apply {
            colorFilter = ColorMatrixColorFilter(
                ColorMatrix().apply { setScale(newFactor, newFactor, newFactor, 1f) }
            )
        }
        setLayerType(LAYER_TYPE_HARDWARE, paint)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun PlayerScreen(
    playerViewModel: PlayerViewModel,
    mediaId: String,
    playbackPositionTicks: Long = 0L,
    onPlaybackStateChanged: (isPlaying: Boolean) -> Unit = {},
    onNavigateToPlayer: (BaseItemDto) -> Unit = {},
    onRePlayer: (BaseItemDto, Long) -> Unit = { _, _ -> },
    onExit: () -> Unit = {},  // 添加退出回调
) {
    val context = LocalContext.current
    val view = LocalView.current

    // 获取 Repository 用于直接访问
    val repository = remember { EmbyRepository.getInstance(context) }
    val serverUrl = repository.serverUrl ?: ""
    val apiKey = repository.apiKey ?: ""

    // 客户端在线字幕仓库（直连字幕站，不依赖 Emby 服务器插件）
    val onlineSubtitleRepository = remember { OnlineSubtitleRepository.getInstance(context) }

    // 使用 rememberCoroutineScope() 替代 GlobalScope，确保协程可取消
    val scope = rememberCoroutineScope()

    // 状态变量
    var isPlaying by remember { mutableStateOf(false) }
    var isShowInfo by remember { mutableStateOf(false) }
    var media by remember { mutableStateOf<MediaDto>(MediaDto()) }
    var mediaInfo by remember { mutableStateOf<BaseItemDto>(BaseItemDto()) }
    var session by remember { mutableStateOf<SessionDto?>(null) }
    var hasReportedPlaying by remember { mutableStateOf(false) }

    // 收藏状态 - 在播放页层面管理，菜单打开/关闭时保持状态
    var isFavorite by remember { mutableStateOf(false) }

    var subtitleTracks by remember { mutableStateOf<List<MediaStreamDto>>(emptyList()) }
    var selectedSubtitleIndex by remember { mutableStateOf(-99) }
    var audioTracks by remember { mutableStateOf<List<MediaStreamDto>>(emptyList()) }
    var selectedAudioIndex by remember { mutableStateOf(-1) }
    var videoUrl by remember { mutableStateOf<String?>(null) }

    var position by remember { mutableStateOf(0L) }
    var duration by remember { mutableStateOf(0L) }
    var buffered by remember { mutableStateOf(0L) }

    var playbackCorrection by remember { mutableStateOf(0) } // 0: off, 1: server transcode
    var playMode by remember { mutableStateOf(0) } // 0: list loop, 1: single loop, 2: no loop
    var endedHandled by remember { mutableStateOf(false) }
    var showMenu by remember { mutableStateOf(false) }
    var showStats by remember { mutableStateOf(false) }

    // 继续播放/从头开始 按钮状态
    var showResumeButtons by remember { mutableStateOf(playbackPositionTicks > 0) }
    var resumeButtonsShownOnce by remember { mutableStateOf(false) }

    // 用于跟踪是否已经尝试过转码回退
    var hasTriedTranscodeFallback by remember { mutableStateOf(false) }
    // DSH-FIX: 媒体流 UA 被上游拒绝(403/404)时，换用备用 UA 重建播放器的次数
    var streamUaRetryCount by remember { mutableStateOf(0) }
    var currentTracks by remember { mutableStateOf<Tracks?>(null) }

    // 因 MKV zlib 压缩等原因改由 Emby 服务器提取外挂 SRT 的字幕索引集合
    var configRoutedSubtitleIndices by remember { mutableStateOf(setOf<Int>()) }

    // 在线字幕下载后，需要重建 MediaItem 以加载新字幕
    var subtitleConfigVersion by remember { mutableStateOf(0) }
    // 重建 MediaItem 时用于恢复的播放位置（仅在线字幕应用时使用）
    var pendingSubtitleApplyPosition by remember { mutableStateOf<Long?>(null) }

    // 多版本片源切换：null 表示使用服务器返回的默认源
    var selectedMediaSourceId by remember { mutableStateOf<String?>(null) }
    var currentMediaSourceId by remember { mutableStateOf<String?>(null) }
    // 完整片源列表：指定 MediaSourceId 重新请求时服务器只返回单个源，
    // 需保留首次获取的完整列表供菜单切换使用
    var allMediaSources by remember { mutableStateOf<List<com.xxxx.emby_tv.data.model.MediaSourceInfoDto>>(emptyList()) }
    // 信息面板展示用：当前选中的片源（匹配不到时退回第一个，避免面板空白）
    val displayMediaSource = media.mediaSources?.firstOrNull { it.id == currentMediaSourceId }
        ?: media.mediaSources?.firstOrNull()

    // 片头跳过相关状态
    val preferencesManager = remember { PreferencesManager(context) }
    var introStartMs by remember { mutableStateOf<Long?>(null) }
    var introEndMs by remember { mutableStateOf<Long?>(null) }
    var showSkipIntroButton by remember { mutableStateOf(false) }
    var autoSkipIntro by remember { mutableStateOf(preferencesManager.autoSkipIntro) }
    var hasAutoSkipped by remember { mutableStateOf(false) }

    // 缓冲设置 - 从 PreferencesManager 加载保存的值，使用 preferencesManager 作为 key 确保重新加载
    var minBufferMs by remember(preferencesManager.minBufferMs) { mutableIntStateOf(preferencesManager.minBufferMs) }
    var maxBufferMs by remember(preferencesManager.maxBufferMs) { mutableIntStateOf(preferencesManager.maxBufferMs) }
    var playbackBufferMs by remember(preferencesManager.playbackBufferMs) { mutableIntStateOf(preferencesManager.playbackBufferMs) }
    var rebufferMs by remember(preferencesManager.rebufferMs) { mutableIntStateOf(preferencesManager.rebufferMs) }
    var bufferSizeBytes by remember(preferencesManager.bufferSizeBytes) { mutableIntStateOf(preferencesManager.bufferSizeBytes) }

    // 倍速设置 - 从 PreferencesManager 加载保存的值
    var playbackSpeed by remember(preferencesManager.playbackSpeed) { mutableFloatStateOf(preferencesManager.playbackSpeed) }

    // 倍速专用 PCM 模式：非 1.0 倍速时屏蔽编码直通（直通流无法 Sonic 变速），
    // 需用仅 PCM 的音频管线构建播放器；初值与已保存倍速一致，避免进入时立即重建
    var speedPcmMode by remember { mutableStateOf(preferencesManager.playbackSpeed != 1.0f) }

    // 字幕位置设置 - 从 PreferencesManager 加载保存的值
    var subtitleBottomPadding by remember(preferencesManager.subtitleBottomPadding) { mutableFloatStateOf(preferencesManager.subtitleBottomPadding) }
    var hdrSubtitleBrightness by remember(preferencesManager.hdrSubtitleBrightness) { mutableFloatStateOf(preferencesManager.hdrSubtitleBrightness) }

    // 字幕时间偏移 - 仅当前播放会话生效
    var subtitleTimeOffsetMs by remember { mutableLongStateOf(0L) }
    val subtitleOffsetController = remember { SubtitleOffsetController() }
    val overlaySubtitleView = remember { mutableStateOf<SubtitleView?>(null) }

    // 收集设备支持的杜比视界profile
    val supportedDvProfiles by playerViewModel.supportedDvProfiles.collectAsState()


    val playbackInfoFailText = stringResource(R.string.failed_get_playback_info)
    var playbackTrigger by remember { mutableStateOf(0) }
    var currentVideoDecoderName by remember { mutableStateOf("") }
    var isTunnelingSafe by remember { mutableStateOf(false) }

    /**
     * 2026 深度探测：查询底层 MediaCodec 列表，确认硬件是否声明了隧道能力
     */
    fun checkActualHardwareTunnelingSupport(): Boolean {
        return try {
            // 检查最常用的两种 4K 格式
            val mimes = listOf(MimeTypes.VIDEO_DOLBY_VISION, MimeTypes.VIDEO_H265)
            val isMinesOK = mimes.any { mime ->
                val decoderInfos = MediaCodecUtil.getDecoderInfos(mime, false, false)
                decoderInfos.any { info ->
                    // 核心判断：硬件必须显式声明 it.tunneling 为 true
                    info.hardwareAccelerated && info.tunneling && !info.softwareOnly
                }
            }
            if (!isMinesOK) return false
            supportedDvProfiles.isNotEmpty()
        } catch (e: Exception) {
            false
        }
    }

    // TrackSelector 构建函数（播放器重建时复用；copiedParameters 非空时直接继承原播放器参数）
    fun createTrackSelector(copiedParameters: TrackSelectionParameters? = null): DefaultTrackSelector {
        return DefaultTrackSelector(context).apply {
            if (copiedParameters != null) {
                setParameters(copiedParameters)
            } else {
                // 1. 获取基础参数
                val baseParameters = buildUponParameters()
                    .setPreferredTextLanguage("zh")
                    // 开启这个：允许尝试超出硬件声明能力的解码（对杜比 P7 至关重要）
                    .setExceedRendererCapabilitiesIfNecessary(true)
                    .build()

                // 2. 动态判断隧道模式：仅在电视支持且非音频软解时开启
                isTunnelingSafe = checkActualHardwareTunnelingSupport()

                setParameters(
                    baseParameters.buildUpon()
                        // 倍速与隧道模式互斥（见下方 LaunchedEffect 注释），非 1.0 倍速时禁用隧道
                        .setTunnelingEnabled(isTunnelingSafe && playbackSpeed == 1.0f)
                        .build()
                )
            }
        }
    }


    /**
     * 构建渲染器工厂。
     * 核心：把多声道 PCM 在应用内降混到设备实际支持的输出声道数（如 5.1 → 2.0）再创建 AudioTrack，
     * 避免触发部分电视固件在"系统级多声道降混"路径上的 AudioTrack 创建失败 bug（HAL 卡死需重启电视）。
     *
     * 注意：AudioCapabilities.maxChannelCount 会把直通（DD+/Atmos bitstream）能力也算进去，
     * 在部分电视上严重虚高（实测 TCL 报 10），因此以 AudioDeviceInfo 上各输出设备的
     * 实际 PCM 声道数为准，两者取小。
     */
    fun createRenderersFactory(blockPassthrough: Boolean = false): DefaultRenderersFactory {
        val reportedMaxChannels =
            AudioCapabilities.getCapabilities(context).maxChannelCount.coerceIn(2, 8)
        val audioManager =
            context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val devicePcmChannels = audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS)
            .flatMap { device -> device.channelCounts.toList() }
            .filter { it in 2..8 }
            .distinct()
            .sorted()
        val capableChannels = if (devicePcmChannels.isNotEmpty()) {
            minOf(reportedMaxChannels, devicePcmChannels.last())
        } else {
            reportedMaxChannels
        }
        val targetChannels = if (audioSafeModeChannels > 0) audioSafeModeChannels else capableChannels
        Log.i(
            AUDIO_RECOVERY_TAG,
            "音频输出配置: 上报最大声道数=$reportedMaxChannels, 设备实测PCM声道=$devicePcmChannels, " +
                "可用声道数=$capableChannels, 目标输出声道数=$targetChannels"
        )
        return object : DefaultRenderersFactory(context) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return try {
                    val channelMixer = ChannelMixingAudioProcessor()
                    // 全量注册 1..8 声道矩阵：超出目标的降混，未超出的恒等通过。
                    // 必须保证任何 PCM 输入都有矩阵，否则 media3 会抛 UnhandledAudioFormatException
                    // 并升级为致命播放错误（黑屏）。
                    for (inputChannels in 1..8) {
                        val outputChannels =
                            if (inputChannels > targetChannels) targetChannels else inputChannels
                        channelMixer.putChannelMixingMatrix(
                            buildChannelMixingMatrix(inputChannels, outputChannels)
                        )
                    }
                    SpeedPassthroughBlockingSink(
                        DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(enableFloatOutput)
                            // 关闭 AudioTrack 系统变速路径：部分电视 HAL（实测 TCL/MStar）设置成功后
                            // PCM 写入异常，系统会把倍速异步重置回 1.0（表现为倍速失效）。
                            // 强制走 Sonic 软件变速，不依赖 HAL。
                            .setEnableAudioTrackPlaybackParams(false)
                            // 保留 Sonic（倍速支持）并前置声道降混处理器
                            .setAudioProcessors(arrayOf(channelMixer, SonicAudioProcessor()))
                            .build(),
                        blockPassthrough
                    )
                } catch (e: Exception) {
                    // 兜底：任何矩阵/构建异常都回落到原生 sink，绝不影响进入播放页
                    Log.e(AUDIO_RECOVERY_TAG, "构建降混音频管线失败，回落原生输出", e)
                    SpeedPassthroughBlockingSink(
                        DefaultAudioSink.Builder(context)
                            .setEnableFloatOutput(enableFloatOutput)
                            .setEnableAudioTrackPlaybackParams(false)
                            .build(),
                        blockPassthrough
                    )
                }
            }
            // 播放设置「视频尺寸对齐」：自动（按解码器声明的对齐）/ 强制 16 / 关闭。
            // 非「关闭」时用自定义视频渲染器在交给解码器前把宽高向上对齐，规避小米 MTK C2MtkVdecTv
            // 的 graphic.bq fetch block err status:22 播放失败；关闭时走默认渲染器，行为与之前完全一致。
            override fun buildVideoRenderers(
                context: Context,
                extensionRendererMode: Int,
                mediaCodecSelector: androidx.media3.exoplayer.mediacodec.MediaCodecSelector,
                enableDecoderFallback: Boolean,
                eventHandler: Handler,
                eventListener: VideoRendererEventListener,
                allowedVideoJoiningTimeMs: Long,
                out: ArrayList<Renderer>
            ) {
                val alignMode = preferencesManager.videoAlignment
                if (alignMode == PreferencesManager.VIDEO_ALIGN_OFF) {
                    super.buildVideoRenderers(
                        context,
                        extensionRendererMode,
                        mediaCodecSelector,
                        enableDecoderFallback,
                        eventHandler,
                        eventListener,
                        allowedVideoJoiningTimeMs,
                        out
                    )
                    return
                }
                out.add(
                    createAlignedVideoRenderer(
                        context,
                        mediaCodecSelector,
                        enableDecoderFallback,
                        alignMode,
                        eventHandler,
                        eventListener,
                        allowedVideoJoiningTimeMs
                    )
                )
                // 扩展（FFmpeg）视频渲染器照旧追加，模式沿用父类传入值
                if (extensionRendererMode != DefaultRenderersFactory.EXTENSION_RENDERER_MODE_OFF) {
                    try {
                        val ffmpegClass =
                            Class.forName("androidx.media3.decoder.ffmpeg.FfmpegVideoRenderer")
                        val ctor = ffmpegClass.getConstructor(
                            Long::class.javaPrimitiveType
                        )
                        @Suppress("UNCHECKED_CAST")
                        val ffmpeg = ctor.newInstance(5000L) as Renderer
                        out.add(ffmpeg)
                        Log.i("DSH_ALIGN", "已追加 FfmpegVideoRenderer 作为回落渲染器")
                    } catch (e: Throwable) {
                        Log.w("DSH_ALIGN", "FfmpegVideoRenderer 不可用，仅使用硬解", e)
                    }
                }
            }
        }.apply {
            // 1. 核心：增加解码器自动降级判断
            setMediaCodecSelector { mimeType, requiresSecure, requiresTunneling ->
                // 1. 获取默认解码器（如果是杜比视频，首选通常是 DV 解码器）
                val dvDecoders =
                    MediaCodecUtil.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)

                if (mimeType == MimeTypes.VIDEO_DOLBY_VISION) {
                    // 2. 获取 HEVC 备选解码器
                    val hevcDecoders = MediaCodecUtil.getDecoderInfos(
                        MimeTypes.VIDEO_H265,
                        requiresSecure,
                        requiresTunneling
                    )

                    // 3. 智能判断排序
                    val combined = ArrayList<MediaCodecInfo>()

                    // 检查是否有任何一个杜比解码器明确声称支持当前 Level/Profile
                    // Media3 会自动过滤掉完全不支持的，但对于 P7，很多电视报的是 "SUPPORT_UNKNOWN" 或功能受限
                    // 而且必须要有杜比视界的profile
                    val isHardwareLikelyToHandleDV =
                        dvDecoders.any { it.hardwareAccelerated && !it.softwareOnly } && supportedDvProfiles.isNotEmpty()

                    if (isHardwareLikelyToHandleDV) {
                        // 高性能电视：杜比优先，HEVC 垫后
                        combined.addAll(dvDecoders)
                        combined.addAll(hevcDecoders)
                    } else {
                        // 低性能电视（或 DV 解码器缺失）：HEVC 优先，确保能播
                        combined.addAll(hevcDecoders)
                        combined.addAll(dvDecoders)
                    }
                    combined
                } else {
                    // DSH-FIX: 非杜比视界片源直接按真实 mimeType 取解码器列表。
                    // 原实现落到 dvDecoders（即上面按 mimeType 查到的结果），逻辑上虽等价，
                    // 但这里显式重查一次并在为空时兜底，避免个别电视上报的解码器列表为空导致
                    // 硬解无法启用、进而出现黑屏/闪退。
                    val normalDecoders =
                        MediaCodecUtil.getDecoderInfos(mimeType, requiresSecure, requiresTunneling)
                    if (normalDecoders.isNotEmpty()) {
                        normalDecoders
                    } else {
                        dvDecoders
                    }
                }
            }

            // 逻辑：ExoPlayer 会先扫描系统 MediaCodecList。
            // 1. 如果电视硬件报支持该 Codec，优先用硬解。
            // 2. 如果电视硬件不支持（如 TrueHD/DTS），则自动切换到你的 FFmpeg 扩展。
            setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
//        setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)

            // 这确保了渲染器能够处理复杂的字幕样式
            setEnableDecoderFallback(true)
        }
    }

    // 同步检查并修复约束条件 - 在 loadControl 创建之前执行
    if (maxBufferMs < minBufferMs || minBufferMs < rebufferMs || rebufferMs < playbackBufferMs) {
        val defaults = preferencesManager.getBufferDefaults()
        minBufferMs = defaults.minBufferMs
        maxBufferMs = defaults.maxBufferMs
        playbackBufferMs = defaults.playbackBufferMs
        rebufferMs = defaults.rebufferMs
        bufferSizeBytes = defaults.bufferSizeBytes
        preferencesManager.resetBufferDefaults()
    }

    // 缓存控制配置 - 针对 TV 端视频流媒体优化（构建函数，播放器重建时复用）
    fun createLoadControl(): DefaultLoadControl {
        val activityManager =
            context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memoryClass = activityManager.memoryClass
        val largeHeap = context.applicationInfo.flags and ApplicationInfo.FLAG_LARGE_HEAP != 0

        val targetBytes = when {
            largeHeap || memoryClass >= 512 -> bufferSizeBytes.coerceAtLeast(256 * 1024 * 1024)
            memoryClass >= 256 -> bufferSizeBytes.coerceAtLeast(128 * 1024 * 1024)
            memoryClass >= 128 -> bufferSizeBytes.coerceAtLeast(64 * 1024 * 1024)
            else -> bufferSizeBytes.coerceAtLeast(32 * 1024 * 1024)
        }

        return DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                minBufferMs,
                maxBufferMs,
                playbackBufferMs,
                rebufferMs
            )
            .setTargetBufferBytes(targetBytes)
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()
    }

    val bandwidthMeter = remember {
        DefaultBandwidthMeter.getSingletonInstance(context)
    }

    val okHttpClient = HttpClient.getClient(context)

// 创建支持 OkHttp 的工厂
    // 外层必须包 DefaultDataSource：本地字幕外挂是 file:// Uri，
    // OkHttpDataSource 只支持 http(s)，直连会导致外挂轨加载失败（字幕不显示）
    // DSH-FIX: 部分中转服务端会把 EmbyApi.CLIENT 这个 User-Agent 拉黑（返回 403）。
    // 视频流请求改用通用 UA（被拒时自动切下一个候选），其余 X-Emby-* 头保持不变。
    val okHttpDataSourceFactory = OkHttpDataSource.Factory(okHttpClient)
        .setUserAgent(STREAM_USER_AGENTS[streamUaRetryCount.coerceIn(0, STREAM_USER_AGENTS.lastIndex)])
        .setDefaultRequestProperties(
            mapOf(
                "X-Emby-Client" to EmbyApi.CLIENT,
                "X-Emby-Client-Version" to CLIENT_VERSION,
                "X-Emby-Device-Name" to EmbyApi.DEVICE_NAME,
            )
        )

    // DefaultDataSource 按 scheme 分发：file:// → FileDataSource，http(s):// → OkHttp
    val dataSourceFactory = DefaultDataSource.Factory(context, okHttpDataSourceFactory)

    val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)

    // ExoPlayer 构建函数（音频自动恢复时需要整体重建播放器）
    fun buildPlayer(): ExoPlayer {
        return ExoPlayer.Builder(context, createRenderersFactory(blockPassthrough = speedPcmMode))
            .setMediaSourceFactory(mediaSourceFactory)
            .setTrackSelector(createTrackSelector())
            .setLoadControl(createLoadControl())
            .setSeekBackIncrementMs(10000)
            .setSeekForwardIncrementMs(10000)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build().apply {
                playWhenReady = true // Ensure it tries to play immediately
            }
    }

    var player by remember { mutableStateOf(buildPlayer()) }

    // ===== 外部播放器统一拉起 + 进度回传 =====
    // pkg 语义：null=使用偏好设置的默认播放器；""=系统选择器；非空=指定包名
    // Zidoo 设备上走官方控制 API（直链推送 + 断点续播 + 进度轮询回传）
    var zidooMonitorActive by remember { mutableStateOf(false) }

    fun launchZidooPlayer(url: String): Boolean {
        if (zidooMonitorActive) return true
        zidooMonitorActive = true
        try {
            player.pause()
            player.stop()
        } catch (_: Exception) {
        }
        scope.launch(Dispatchers.IO) {
            var lastPosition = position
            try {
                // 上报拉起时进度
                playerViewModel.reportProgress(
                    mediaId = mediaId, media = media, position = position,
                    selectedSubtitleIndex = selectedSubtitleIndex,
                    selectedAudioIndex = selectedAudioIndex, isPaused = true
                )
                if (!ZidooHelper.openFile(url)) {
                    withContext(Dispatchers.Main) {
                        android.widget.Toast.makeText(
                            context, context.getString(R.string.external_player_launch_failed),
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }
                    return@launch
                }
                // 等待播放器就绪后跳到续播位置
                if (position > 0) {
                    kotlinx.coroutines.delay(3000)
                    ZidooHelper.seekTo(position)
                }
                // 轮询 Zidoo 播放状态，实时回传进度；播放会话结束（用户退出播放器）时上报停止
                while (kotlinx.coroutines.currentCoroutineContext().isActive) {
                    kotlinx.coroutines.delay(5000)
                    val st = ZidooHelper.getPlayStatus() ?: break
                    if (st.positionMs > 0) {
                        lastPosition = st.positionMs
                        playerViewModel.reportProgress(
                            mediaId = mediaId, media = media, position = st.positionMs,
                            selectedSubtitleIndex = selectedSubtitleIndex,
                            selectedAudioIndex = selectedAudioIndex
                        )
                    }
                    if (st.durationMs > 0 && st.positionMs >= st.durationMs - 5000) {
                        break // 播放完成
                    }
                }
            } catch (e: Exception) {
                ErrorHandler.logError("PlayerScreen", "Zidoo 播放监控异常", e)
            } finally {
                zidooMonitorActive = false
                if (lastPosition > 0) {
                    playerViewModel.reportStopped(
                        mediaId = mediaId, media = media, position = lastPosition,
                        selectedSubtitleIndex = selectedSubtitleIndex,
                        selectedAudioIndex = selectedAudioIndex
                    )
                }
            }
        }
        return true
    }

    // Intent 方式拉起外部播放器的结果回传（VLC/MX Player 退出时回传播放位置）
    val externalPlayerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        // VLC/MX Player 等退出时会回传播放位置，同步到服务器保证"继续观看"进度正确
        val returnedPos = ExternalPlayerHelper.extractReturnedPosition(result.data)
        if (returnedPos != null && returnedPos > 0) {
            position = returnedPos
            playerViewModel.reportProgress(
                mediaId = mediaId,
                media = media,
                position = returnedPos,
                selectedSubtitleIndex = selectedSubtitleIndex,
                selectedAudioIndex = selectedAudioIndex
            )
        }
    }

    fun launchViaIntent(url: String, targetPkg: String?): Boolean {
        val intent = ExternalPlayerHelper.buildLaunchIntent(url, targetPkg, position)
        // 指定包名在本机不可用时回退系统选择器
        if (!targetPkg.isNullOrBlank()) {
            try {
                if (intent.resolveActivity(context.packageManager) == null) intent.setPackage(null)
            } catch (_: Exception) {
                intent.setPackage(null)
            }
        }
        return try {
            // 暂停内置播放并上报当前进度，交由外部播放器接管（经 launcher 拉起以接收退出位置回传）
            player.pause()
            playerViewModel.reportProgress(
                mediaId = mediaId,
                media = media,
                position = position,
                selectedSubtitleIndex = selectedSubtitleIndex,
                selectedAudioIndex = selectedAudioIndex,
                isPaused = true
            )
            externalPlayerLauncher.launch(intent)
            true
        } catch (e: Exception) {
            ErrorHandler.logError("PlayerScreen", "拉起外部播放器失败", e)
            scope.launch {
                android.widget.Toast.makeText(
                    context, context.getString(R.string.external_player_launch_failed),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            false
        }
    }

    /**
     * 外部播放器统一入口：
     * Zidoo 设备走官方控制 API（DV 双层直通 + 进度完整回传），其余走 Intent 方式
     */
    fun launchExternalPlayer(pkg: String?): Boolean {
        val url = ExternalPlayerHelper.buildPlayUrl(
            media, mediaId, currentMediaSourceId, serverUrl, apiKey
        )
        if (url == null) {
            scope.launch {
                android.widget.Toast.makeText(
                    context, context.getString(R.string.external_player_launch_failed),
                    android.widget.Toast.LENGTH_SHORT
                ).show()
            }
            return false
        }
        if (ZidooHelper.isZidooDevice() && ZidooHelper.isApiAvailable()) {
            return launchZidooPlayer(url)
        }
        return launchViaIntent(url, pkg ?: preferencesManager.preferredExternalPlayerPackage)
    }

    /**
     * 自动交给外部播放器时的提示：外部播放器会盖住应用界面，只能靠系统 Toast 把判定依据亮出来。
     * 电视 ROM 的 Toast 只有 2 行、每行约 29 个字宽（英文字母同样算一个），某行超宽会折行把下一行挤掉，
     * 所以每行控制在 27 字宽内：第一行只放"为什么跳"（命中的杜比字段 / 偏好=总是），第二行放视频规格。
     * 系统 Toast 单次最长约 3.5s，连弹两次 LONG 约 6.5s
     */
    fun showAutoExternalToast(mode: Int, videoStream: MediaStreamDto?, dvHit: String?) {
        fun clip(s: String, max: Int) = if (s.length > max) s.take(max) + "…" else s
        val line1 = if (mode == 1) {
            context.getString(R.string.external_player_auto_l1_always)
        } else {
            context.getString(R.string.external_player_auto_l1_dv, clip(dvHit.orEmpty(), 22))
        }
        val videoLabel = videoStream?.displayTitle?.takeIf { it.isNotBlank() }
            ?: listOfNotNull(
                videoStream?.height?.takeIf { it > 0 }?.let { "${it}p" },
                videoStream?.codec?.takeIf { it.isNotBlank() }?.uppercase()
            ).joinToString(" ")
        val text = line1 + "\n" +
            context.getString(R.string.external_player_auto_l2, clip(videoLabel.ifBlank { "-" }, 18))
        val showToast = {
            Toast.makeText(context, text, Toast.LENGTH_LONG).show()
        }
        showToast()
        Handler(Looper.getMainLooper()).postDelayed(showToast, 3300)
    }

    // ===== 音频故障自动恢复（全程自动，无用户交互）=====
    // 0: 正常；1: 已用立体声安全模式重建过播放器；2: 已降级为无声播放
    var audioRecoveryStage by remember { mutableIntStateOf(0) }
    // 当前播放器实例是否出现过音频输出错误（播放器重建时自动重置）
    var currentPlayerAudioError by remember { mutableStateOf(false) }

    fun handleAudioSinkFailure() {
        when (audioRecoveryStage) {
            0 -> {
                audioRecoveryStage = 1
                audioSafeModeChannels = 2
                Log.w(AUDIO_RECOVERY_TAG, "音频输出初始化失败，自动切换立体声安全模式并重建播放器")
                val oldPlayer = player
                val resumePositionMs = oldPlayer.currentPosition
                val currentMediaItem = oldPlayer.currentMediaItem
                val trackParameters = oldPlayer.trackSelectionParameters
                oldPlayer.stop()
                val newPlayer = buildPlayer()
                if (currentMediaItem != null) {
                    newPlayer.setMediaItem(currentMediaItem, resumePositionMs)
                }
                newPlayer.trackSelectionParameters = trackParameters
                newPlayer.prepare()
                newPlayer.playWhenReady = true
                player = newPlayer // Compose 自动释放旧实例、重新绑定监听与画面
            }
            1 -> {
                audioRecoveryStage = 2
                Log.w(AUDIO_RECOVERY_TAG, "立体声安全模式仍无音频，自动转为无声播放（视频继续）")
                val p = player
                p.trackSelectionParameters = p.trackSelectionParameters.buildUpon()
                    .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                    .build()
                scope.launch {
                    android.widget.Toast.makeText(
                        context,
                        context.getString(R.string.audio_output_degraded),
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    var isBuffering by remember { mutableStateOf(true) } // Start true assuming we wait for load
    var downloadSpeed by remember { mutableStateOf(0L) }
    var lastSpeedUpdate by remember { mutableStateOf(0L) }

    // Long press state
    var leftKeyDownTime by remember { mutableStateOf(0L) }
    var rightKeyDownTime by remember { mutableStateOf(0L) }

    // 即使暂停播放也不会熄屏
    DisposableEffect(view) {
        val previous = view.keepScreenOn
        view.keepScreenOn = true
        onDispose {
            view.keepScreenOn = previous
        }
    }

    // DSH-FIX: 小米/MIUI 电视的屏保不认 keepScreenOn，它看的是系统有没有"正在播放的媒体会话"。
    // 这里挂一个 MediaSession 把播放态上报给系统，屏保就不会再被拉起来；
    // 同时持一个 PARTIAL_WAKE_LOCK 兜底，防止息屏定时器在我们调用的间隙生效。
    DisposableEffect(player) {
        val ctx = context.applicationContext
        val powerManager = ctx.getSystemService(android.content.Context.POWER_SERVICE)
            as? android.os.PowerManager
        val wakeLock = powerManager?.newWakeLock(
            android.os.PowerManager.PARTIAL_WAKE_LOCK,
            "EmbyTV:Playback"
        )?.apply {
            setReferenceCounted(false)
            try {
                acquire(12 * 60 * 60 * 1000L)
            } catch (_: Exception) {
            }
        }
        var session: androidx.media3.session.MediaSession? = null
        try {
            session = androidx.media3.session.MediaSession.Builder(ctx, player).build()
            Log.i("DSH_SESSION", "MediaSession 已建立，播放态会上报系统")
        } catch (e: Exception) {
            Log.w("DSH_SESSION", "MediaSession 建立失败", e)
        }
        onDispose {
            try {
                wakeLock?.let { if (it.isHeld) it.release() }
            } catch (_: Exception) {
            }
            try {
                session?.release()
            } catch (_: Exception) {
            }
        }
    }

    // 应用倍速（player 重建后也需重新应用）
    // 电视端倍速失效的两条根因（media3 中 Sonic 软件变速仅对「非隧道 + PCM」生效）：
    // 1. 隧道模式：shouldApplyAudioProcessorPlaybackParameters 返回 false，倍速被重置 1.0
    //    → 非 1.0 倍速时关闭隧道，恢复 1.0 后再开
    // 2. 编码直通（TrueHD/AC3/EAC3 bitstream，如 TCL MT5879 对 DV+TrueHD 片源）：
    //    编码流无法 Sonic 变速，倍速参数被接受但实际恒为 1.0
    //    → 非 1.0 倍速时用屏蔽直通的 PCM 音频管线整体重建播放器（强制 FFmpeg 解码）
    // 另：渲染器重建期间 setPlaybackSpeed 可能被旧配置异步重置回 1.0，且读回值存在
    // 假阳性，故窗口期内无条件持续重发，保证最后一次落在最终配置上。
    LaunchedEffect(player, playbackSpeed, isTunnelingSafe) {
        val wantForcePcm = playbackSpeed != 1.0f
        val wantTunneling = isTunnelingSafe && playbackSpeed == 1.0f
        Log.i(
            SPEED_TUNNEL_TAG,
            "倍速效果触发: speed=${playbackSpeed}x, isTunnelingSafe=$isTunnelingSafe, " +
                "wantTunneling=$wantTunneling, speedPcmMode=$speedPcmMode, " +
                "player.speed=${player.playbackParameters.speed}"
        )

        // 跨越 1.0 边界时切换音频管线：PCM 模式（屏蔽直通）↔ 原生模式（支持直通）
        if (wantForcePcm != speedPcmMode) {
            speedPcmMode = wantForcePcm
            Log.i(SPEED_TUNNEL_TAG, "重建播放器: 屏蔽直通PCM模式=$wantForcePcm")
            val oldPlayer = player
            val resumePositionMs = oldPlayer.currentPosition
            val currentMediaItem = oldPlayer.currentMediaItem
            val trackParameters = oldPlayer.trackSelectionParameters
            oldPlayer.stop()
            val newPlayer = buildPlayer()
            if (currentMediaItem != null) {
                newPlayer.setMediaItem(currentMediaItem, resumePositionMs)
            }
            // 继承原轨道选择（保留用户手选的音轨/字幕），隧道状态按当前倍速修正
            newPlayer.trackSelectionParameters =
                if (trackParameters is DefaultTrackSelector.Parameters) {
                    trackParameters.buildUpon().setTunnelingEnabled(wantTunneling).build()
                } else {
                    trackParameters
                }
            newPlayer.prepare()
            newPlayer.playWhenReady = true
            player = newPlayer // player 变化会重启本 effect，在新播放器上继续应用倍速
            return@LaunchedEffect
        }

        // 无需重建时，确保隧道开关与倍速匹配
        val currentParams = player.trackSelectionParameters
        if (currentParams is DefaultTrackSelector.Parameters &&
            currentParams.tunnelingEnabled != wantTunneling
        ) {
            player.trackSelectionParameters = currentParams.buildUpon()
                .setTunnelingEnabled(wantTunneling)
                .build()
            Log.i(
                SPEED_TUNNEL_TAG,
                "切换隧道模式: ${currentParams.tunnelingEnabled} -> $wantTunneling"
            )
        }

        if (playbackSpeed != 1.0f) {
            repeat(40) { i ->
                player.setPlaybackSpeed(playbackSpeed)
                if (i % 4 == 0) {
                    Log.i(SPEED_TUNNEL_TAG, "重发倍速 #$i: player.speed=${player.playbackParameters.speed}")
                }
                delay(250)
            }
        } else {
            player.setPlaybackSpeed(playbackSpeed)
        }
    }

    // 字幕时间偏移：接管字幕渲染（内置 subtitleView 已隐藏，由 overlay SubtitleView 显示）
    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onCues(cueGroup: CueGroup) {
                subtitleOffsetController.onCues(cueGroup)
            }

            override fun onPositionDiscontinuity(
                oldPosition: Player.PositionInfo,
                newPosition: Player.PositionInfo,
                reason: Int
            ) {
                subtitleOffsetController.reset()
            }
        }
        player.addListener(listener)
        onDispose { player.removeListener(listener) }
    }

    LaunchedEffect(player) {
        while (isActive) {
            overlaySubtitleView.value?.setCues(
                subtitleOffsetController.cuesFor(player.currentPosition, subtitleTimeOffsetMs)
            )
            delay(50)
        }
    }

    LaunchedEffect(leftKeyDownTime) {
        if (leftKeyDownTime > 0) {
            delay(500)
            while (isActive) {
                val newPos = (player.currentPosition - 30000).coerceAtLeast(0)
                player.seekTo(newPos)
                position = newPos // Update progress bar
                if (!player.isPlaying) {
                    player.play() // Auto-play if paused
                }
                delay(200)
            }
        }
    }

    LaunchedEffect(rightKeyDownTime) {
        if (rightKeyDownTime > 0) {
            delay(500)
            while (isActive) {
                val newPos = (player.currentPosition + 30000).coerceAtMost(duration)
                player.seekTo(newPos)
                position = newPos // Update progress bar
                if (!player.isPlaying) {
                    player.play() // Auto-play if paused
                }
                delay(200)
            }
        }
    }


    // 实现转码回退逻辑
    fun fallbackToServerTranscode() {
        if (hasTriedTranscodeFallback) {
            return
        }

        hasTriedTranscodeFallback = true
        Log.d("PlayerScreen", "开始执行转码回退逻辑")

        // 使用 rememberCoroutineScope() 替代 GlobalScope，确保协程可取消
        scope.launch(Dispatchers.IO) {
            val requestAudioIndex = if (selectedAudioIndex <= -1) null else selectedAudioIndex
            val requestSubtitleIndex =
                if (selectedSubtitleIndex <= -1) null else selectedSubtitleIndex

            try {
                if (media.mediaSources?.firstOrNull()?.transcodingUrl != null) {
                    repository.stopActiveEncodings(
                        media.playSessionId
                    )
                }
                val mediaResult = repository.getPlaybackInfo(
                    mediaId,
                    if (position > 0) position * 10000 else playbackPositionTicks,
                    requestAudioIndex,
                    requestSubtitleIndex,
                    true,
                    selectedMediaSourceId
                )

                if (mediaResult.mediaSources.isNullOrEmpty()) {
                    Log.e("PlayerScreen", "转码回退失败：无法获取播放信息")
                    return@launch
                }

                // 直接访问mediaSources属性
                val source = mediaResult.mediaSources.firstOrNull()

                // 获取转码URL - 优先使用直链
                val path = source?.directStreamUrl ?: source?.transcodingUrl

                // DSH-FIX: 卖家反代不给 directStreamUrl/transcodingUrl 时，用裸流地址兜底
                val fallbackUrl = if (path == null) {
                    val msId = source?.id.orEmpty()
                    "${serverUrl}/Videos/${mediaId}/stream?Static=true" +
                        "&MediaSourceId=$msId&DeviceId=${repository.deviceId}&api_key=$apiKey"
                } else null

                if (path != null || fallbackUrl != null) {
                    val newVideoUrl = fallbackUrl ?: "${serverUrl}/emby$path"
                    // 只记录路径，避免 api_key 进入日志
                    Log.i("DSH_URL", "转码回退 ${newVideoUrl.substringBefore('?')}")

                    // 切换到主线程更新UI
                    withContext(Dispatchers.Main) {
                        Log.d("PlayerScreen", "转码回退成功，更新视频URL")
                        videoUrl = newVideoUrl

                        media = mediaResult

                        //重要步骤
                        player.stop()

                        // 重新设置播放源
                        val mediaItem = MediaItem.Builder()
                            .setUri(newVideoUrl)
                            .build()

                        player.setMediaItem(mediaItem, position)
                        Log.e(
                            "FFmpegCheck",
                            "FFmpeg Library Available: ${androidx.media3.decoder.ffmpeg.FfmpegLibrary.isAvailable()}"
                        )
                        player.prepare()
                        player.playWhenReady = true
                    }
                } else {
                    Log.e("PlayerScreen", "转码回退失败：没有找到转码URL")
                }
            } catch (e: Exception) {
                Log.e("PlayerScreen", "转码回退过程中出现异常: ${e.message}", e)
            }
        }
    }


    // 加载设置（playbackCorrection 不再持久化，每次进入播放页默认关闭，只对当前视频生效）
    LaunchedEffect(Unit) {
        try {
            val prefs = context.getSharedPreferences("emby_tv_prefs", Context.MODE_PRIVATE)
            playMode = prefs.getInt("play_mode", 0)
        } catch (e: Exception) {
            ErrorHandler.logError("PlayerScreen", "操作失败", e)
        }
    }

    /**
     * 按媒体记住当前字幕选择。用稳定标识存储，避免依赖 9000+ 的运行时合成 index：
     * 本地下载字幕存文件名，服务器字幕存 index，关闭字幕存 "off"。
     */
    fun saveSubtitleSelection(index: Int) {
        val selection = when {
            index == -1 -> "off"
            index < 0 -> return // -99：尚未初始化，不保存
            else -> {
                val track = subtitleTracks.firstOrNull { it.index == index }
                when {
                    track?.localSubtitlePath != null ->
                        "local:" + File(track.localSubtitlePath!!).name
                    track != null -> "server:$index"
                    else -> return // 找不到对应轨道，不保存
                }
            }
        }
        preferencesManager.setSubtitleSelection(mediaId, selection)
    }

    /**
     * 无本地记忆时按「播放设置 → 默认字幕语言」选轨：
     * 跟随系统 / 指定语言 → 取第一条同语言的非强制字幕轨（语言经 normalizeLanguage 归一后比较，
     * 泛化中文 chi/zh/zho 按目标语言的简繁取向处理）；不启用 → -1；跟随服务器默认或匹配不到 → fallback。
     */
    fun pickDefaultSubtitleIndex(fallback: Int): Int {
        val target = when (val pref = preferencesManager.defaultSubtitleLanguage) {
            "" -> return fallback
            "off" -> return -1
            "system" -> SubtitleLanguageResolver.systemLanguage(context)
            else -> pref
        }
        return subtitleTracks.firstOrNull { track ->
            val lang = track.language
            !lang.isNullOrBlank() && track.isForced != true &&
                SubtitleLanguageResolver.normalizeLanguage(lang, target) == target
        }?.index ?: fallback
    }

    /** 加载播放信息并挂载缓存字幕后，按本地记忆恢复字幕 index；无记忆或匹配失败时用回退值 */
    fun restoreSubtitleIndex(fallback: Int): Int {
        val remembered = preferencesManager.getSubtitleSelection(mediaId)
        if (remembered.isBlank()) return pickDefaultSubtitleIndex(fallback)
        return when {
            remembered == "off" -> -1
            remembered.startsWith("local:") -> {
                val fileName = remembered.removePrefix("local:")
                subtitleTracks.firstOrNull { track ->
                    track.localSubtitlePath?.let { File(it).name == fileName } == true
                }?.index ?: fallback
            }
            remembered.startsWith("server:") -> {
                val idx = remembered.removePrefix("server:").toIntOrNull()
                if (idx != null && subtitleTracks.any { it.index == idx }) idx else fallback
            }
            else -> fallback
        }
    }

    // 提供一个函数供 UI 调用切换（例如点击列表时调用）
    fun changeTrack(audioIndex: Int, subIndex: Int) {
        val needChange =
            (selectedAudioIndex != audioIndex && audioIndex > -1) || (selectedSubtitleIndex != subIndex && subIndex > -1)
        selectedAudioIndex = audioIndex
        selectedSubtitleIndex = subIndex
        saveSubtitleSelection(subIndex)
        hasTriedTranscodeFallback = false
        if (needChange && !(media.mediaSources?.firstOrNull()?.supportsDirectPlay
                ?: false)
        ) playbackTrigger++ // 只有手动修改时，才递增触发器，重启协程
    }

    /**
     * 在线字幕下载成功后：构造合成字幕轨、选中并重建 MediaItem。
     *
     * 不重新请求 PlaybackInfo，避免服务器返回的轨道列表覆盖刚下载的字幕。
     * 字幕文件由 SubtitleConfigBuilder 以 Stream.srt 外挂方式加载。
     */
    fun applyDownloadedSubtitle(index: Int, info: RemoteSubtitleInfoDto) {
        val title = info.name?.takeIf { it.isNotBlank() }
            ?: info.providerName?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.search_online_subtitles)
        val syntheticTrack = MediaStreamDto(
            codec = info.format,
            language = info.language ?: info.threeLetterISOLanguageName,
            displayTitle = title,
            type = "Subtitle",
            index = index,
            isExternal = true,
            supportsExternalStream = true,
            isTextSubtitleStream = true,
            isForced = info.isForced
        )
        subtitleTracks = subtitleTracks.filterNot { it.index == index } + syntheticTrack
        selectedSubtitleIndex = index
        saveSubtitleSelection(index)
        hasTriedTranscodeFallback = false
        val resumePosition = player.currentPosition.coerceAtLeast(0L)
        pendingSubtitleApplyPosition = resumePosition
        subtitleConfigVersion++
        Toast.makeText(
            context,
            context.getString(R.string.subtitle_download_applied),
            Toast.LENGTH_SHORT
        ).show()
    }

    /**
     * 客户端在线字幕下载成功后：构造本地外挂轨、选中并重建 MediaItem。
     *
     * 字幕文件已保存在应用私有目录，由 SubtitleConfigBuilder 以
     * file:// Uri 的 SubtitleConfiguration 交给 media3 加载，
     * 不经过 Emby 服务器（第三方数据源也可用）。
     */
    fun applyLocalSubtitle(saved: OnlineSubtitleRepository.SavedLocalSubtitle, displayName: String) {
        val newIndex = ((subtitleTracks.mapNotNull { it.index }.maxOrNull() ?: -1) + 1)
            .coerceAtLeast(OnlineSubtitleRepository.LOCAL_TRACK_INDEX_BASE)
        saved.index = newIndex
        val syntheticTrack = MediaStreamDto(
            codec = saved.format,
            displayTitle = displayName,
            type = "Subtitle",
            index = newIndex,
            isExternal = true,
            supportsExternalStream = true,
            isTextSubtitleStream = true,
            localSubtitlePath = saved.file.absolutePath
        )
        subtitleTracks = subtitleTracks.filterNot { it.index == newIndex } + syntheticTrack
        selectedSubtitleIndex = newIndex
        saveSubtitleSelection(newIndex)
        hasTriedTranscodeFallback = false
        pendingSubtitleApplyPosition = player.currentPosition.coerceAtLeast(0L)
        subtitleConfigVersion++
        Toast.makeText(
            context,
            context.getString(R.string.subtitle_download_applied),
            Toast.LENGTH_SHORT
        ).show()
    }

    // 数据加载逻辑
    LaunchedEffect(mediaId, playbackCorrection, playbackTrigger) {
        //  这里的逻辑只会运行一次（初始化时）或者在手动递增 trigger 时运行
        val requestAudioIndex = if (selectedAudioIndex <= -1) null else selectedAudioIndex
        val requestSubtitleIndex = if (selectedSubtitleIndex <= -1) null else selectedSubtitleIndex

        try {
            if (media.mediaSources?.firstOrNull()?.transcodingUrl != null) {
                repository.stopActiveEncodings(
                    media.playSessionId
                )
            }
            val mediaResult = repository.getPlaybackInfo(
                mediaId,
                if (position > 0) position * 10000 else playbackPositionTicks,
                requestAudioIndex,
                requestSubtitleIndex,
                hasTriedTranscodeFallback || playbackCorrection == 1,
                selectedMediaSourceId
            )

            if (mediaResult.mediaSources.isNullOrEmpty()) {
                withContext(kotlinx.coroutines.Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        context,
                        playbackInfoFailText,
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                }
                return@LaunchedEffect
            }

            // 直接使用 mediaResult 对象，赋值给状态
            media = mediaResult
            val mediaInfoResult = repository.getMediaInfo(mediaId)
            mediaInfo = mediaInfoResult

            // 更新收藏状态
            isFavorite = mediaInfoResult.userData?.isFavorite == true

            // 加载播放模式（剧集与电影分开保存，电影默认不循环）
            val isSeriesContent =
                mediaInfoResult.type == "Episode" || mediaInfoResult.seriesId != null
            val modePrefs = context.getSharedPreferences("emby_tv_prefs", Context.MODE_PRIVATE)
            playMode = if (isSeriesContent) {
                modePrefs.getInt("play_mode", 0)
            } else {
                modePrefs.getInt("play_mode_movie", 2)
            }

            // 服务器返回完整片源列表时更新缓存（指定 MediaSourceId 时只返回单源，保留原列表）
            if ((mediaResult.mediaSources?.size ?: 0) > 1) {
                allMediaSources = mediaResult.mediaSources!!
            } else if (allMediaSources.isEmpty()) {
                allMediaSources = mediaResult.mediaSources ?: emptyList()
            }

            // 初次进入：自动选择片源。优先级：偏好策略（杜比视界/HDR/流畅优先）> 上次手动选择的片源名（仅默认排序时生效）
            if (selectedMediaSourceId == null && allMediaSources.size > 1) {
                val sourcePref = preferencesManager.sourcePreference
                val preferredName = preferencesManager.preferredMediaSourceName
                val autoPick = if (sourcePref != 3) {
                    // 用户显式配置了策略时，策略优先，忽略历史手动选择记忆
                    pickPreferredMediaSource(allMediaSources, sourcePref)
                } else if (preferredName.isNotBlank()) {
                    allMediaSources.firstOrNull { !it.name.isNullOrBlank() && it.name == preferredName }
                } else null

                val defaultId = mediaResult.mediaSources?.firstOrNull()?.id
                if (autoPick?.id != null && autoPick.id != defaultId) {
                    selectedMediaSourceId = autoPick.id
                    playbackTrigger++
                    return@LaunchedEffect
                }
            }

            // 优先使用用户选择的媒体源（多版本切换），否则取服务器返回的第一个
            val source = mediaResult.mediaSources.firstOrNull { it.id == selectedMediaSourceId }
                ?: mediaResult.mediaSources.firstOrNull()
            currentMediaSourceId = source?.id
            // 切换片源后重新匹配会话信息
            session = null
            hasReportedPlaying = false
            val streams = source?.mediaStreams ?: emptyList()
            // 检测片头信息
            val introRange = IntroSkipHelper.detectIntroRange(source?.chapters)
            if (introRange != null) {
                introStartMs = introRange.first
                introEndMs = introRange.second
                hasAutoSkipped = false // 重置自动跳过标志
            } else {
                introStartMs = null
                introEndMs = null
                showSkipIntroButton = false
                hasAutoSkipped = false
            }

            subtitleTracks = streams.filter { s ->
                s.type == "Subtitle"
            }

            // 挂载已下载的客户端在线字幕（保存在应用私有目录，重启播放后仍在）
            val cachedSubs = withContext(Dispatchers.IO) {
                onlineSubtitleRepository.listCachedSubtitles(mediaId)
            }
            if (cachedSubs.isNotEmpty()) {
                subtitleTracks = subtitleTracks + cachedSubs.map { cached ->
                    MediaStreamDto(
                        codec = cached.format,
                        displayTitle = cached.fileName.substringBeforeLast('.'),
                        type = "Subtitle",
                        index = cached.index,
                        isExternal = true,
                        supportsExternalStream = true,
                        isTextSubtitleStream = true,
                        localSubtitlePath = cached.file.absolutePath
                    )
                }
            }

            audioTracks = streams.filter { s ->
                s.type == "Audio"
            }

            if (selectedAudioIndex == -1) {
                selectedAudioIndex = source?.defaultAudioStreamIndex ?: -1
            }
            if (selectedSubtitleIndex == -99) {
                // 优先从本地记忆恢复上次字幕选择（含客户端下载字幕），无记忆按「默认字幕语言」设置选轨，最后用服务器默认
                selectedSubtitleIndex = restoreSubtitleIndex(source?.defaultSubtitleStreamIndex ?: -1)
            }

            // 构建 URL (参考 Flutter 逻辑)
            var path = source?.directStreamUrl

            // 如果强制转码(correction=1) 或者 没有直链(path=null)，则尝试使用转码链接
            if (playbackCorrection == 1 || path == null) {
                val transcodeUrl = source?.transcodingUrl
                if (transcodeUrl != null) {
                    path = transcodeUrl
                }
            }


            videoUrl = if (path != null) "${serverUrl}/emby$path" else null
            // DSH-FIX: PlaybackInfo 未返回 directStreamUrl/transcodingUrl 时，按 RainPlayer 的实测格式
            // 拼接裸路径 /Videos/{id}/stream?Static=true&MediaSourceId=..&DeviceId=..&api_key=..
            // （卖家反代只给 /emby 前缀放 API，媒体流必须在根路径，否则 404）
            if (videoUrl == null) {
                val fallbackId = mediaId.ifBlank { source?.itemId.orEmpty() }
                if (fallbackId.isNotBlank()) {
                    val msId = source?.id.orEmpty()
                    videoUrl = "${serverUrl}/Videos/$fallbackId/stream?Static=true" +
                        "&MediaSourceId=$msId&DeviceId=${repository.deviceId}&api_key=$apiKey"
                }
            }
            // 只记录路径，避免 api_key 进入日志
            Log.i("DSH_URL", "videoUrl=${videoUrl?.substringBefore('?')}")
            hasReportedPlaying = false
        } catch (e: Throwable) {
            Log.e("PlayerScreen", "加载播放信息失败", e)
        }
    }

    // 设置 MediaItem 和 字幕
    // subtitleConfigVersion 变化时重建 MediaItem，用于应用在线下载的字幕
    LaunchedEffect(videoUrl, subtitleConfigVersion) {
        if (videoUrl != null) {
            // 在线字幕应用触发的 MediaItem 重建：跳过外部播放器和压缩字幕检测等首次初始化逻辑
            val isSubtitleRebuild = pendingSubtitleApplyPosition != null

            // 外部播放器偏好：1=总是 2=仅杜比视界，命中时不启动内置播放器，直接交给外部播放器
            val externalMode = preferencesManager.externalPlayerMode
            if (!isSubtitleRebuild && (externalMode == 1 || externalMode == 2)) {
                val videoStream = ExternalPlayerHelper.getMediaSource(media, currentMediaSourceId)
                    ?.mediaStreams?.firstOrNull { it.type == "Video" }
                val dvHit = if (externalMode == 2) ExternalPlayerHelper.dolbyVisionHit(videoStream) else null
                if (externalMode == 1 || dvHit != null) {
                    val launched = launchExternalPlayer(null)
                    if (launched) {
                        showAutoExternalToast(externalMode, videoStream, dvHit)
                        player.stop()
                        isBuffering = false
                        return@LaunchedEffect
                    }
                    // 拉起失败则回落到内置播放器继续播
                }
            }

            val source = media.mediaSources?.firstOrNull()
            val mediaSourceId = source?.id ?: ""

            // 检测 MKV 内嵌字幕轨是否被 zlib 压缩（media3 的 MatroskaExtractor 不支持
            // MKV 内容压缩，压缩轨会整轨零字幕）。命中的轨改由 Emby 服务器提取 SRT 外挂。
            var routedIndices = configRoutedSubtitleIndices
            val playbackUrl: String = videoUrl ?: return@LaunchedEffect
            val isMkv = playbackUrl.contains(".mkv", ignoreCase = true)
            val hasEmbeddedTextSubs = subtitleTracks.any { it.isExternal != true }
            if (!isSubtitleRebuild && isMkv && hasEmbeddedTextSubs) {
                val compressedOrdinals = MkvCompressedSubtitleDetector.detect(playbackUrl, okHttpClient)
                if (compressedOrdinals.isNotEmpty()) {
                    val embeddedSubs = subtitleTracks.filter { it.isExternal != true }
                    routedIndices = compressedOrdinals
                        .mapNotNull { o -> embeddedSubs.getOrNull(o)?.index }
                        .toSet()
                    configRoutedSubtitleIndices = routedIndices
                    Log.w("PlayerScreen", "compressed subtitle tracks routed to server srt: $routedIndices")
                }
            }

            // 使用 SubtitleConfigBuilder 构建字幕配置
            val subtitleConfigs = SubtitleConfigBuilder.buildSubtitleConfigs(
                subtitleTracks = subtitleTracks,
                serverUrl = serverUrl,
                mediaId = mediaId,
                mediaSourceId = mediaSourceId,
                apiKey = apiKey,
                selectedSubtitleIndex = selectedSubtitleIndex,
                serverDeliveredIndices = routedIndices
            )

            val mediaItemBuilder = MediaItem.Builder()
                .setUri(videoUrl)
                .setSubtitleConfigurations(subtitleConfigs)

           // 计算起始位置：在线字幕重建时优先使用当前播放位置，
           // 否则优先级为播放进度 > 参数传入位置 > 0
            val pendingPosition = pendingSubtitleApplyPosition
            pendingSubtitleApplyPosition = null
            val startPositionMs = if (pendingPosition != null) {
                pendingPosition
            } else if (position > 0) {
                position
            } else if (playbackPositionTicks > 0) {
                playbackPositionTicks / 10000
            } else {
                0L
            }

            val mediaItem = mediaItemBuilder.build()

            // 在线字幕重建时保留原来的播放/暂停状态
            val resumePlayWhenReady = player.playWhenReady

            // 直接在setMediaItem中设置跳转位置（Media3 API支持）
            player.setMediaItem(mediaItem, startPositionMs)

            if (startPositionMs > 0) {
                Log.d("Player", "Setting initial position via setMediaItem: $startPositionMs ms")
            }

            player.prepare()
            player.playWhenReady = if (isSubtitleRebuild) resumePlayWhenReady else true
        }
    }

    // 更新选中字幕 - 使用 PlayerTrackManager
    LaunchedEffect(selectedSubtitleIndex, subtitleTracks, currentTracks, configRoutedSubtitleIndices) {
        PlayerTrackManager.selectSubtitle(
            player,
            subtitleTracks,
            selectedSubtitleIndex,
            currentTracks,
            configRoutedSubtitleIndices
        )
    }

    // 更新选中音频 - 使用 PlayerTrackManager
    LaunchedEffect(selectedAudioIndex, audioTracks, currentTracks) {
        PlayerTrackManager.selectAudio(player, audioTracks, selectedAudioIndex, currentTracks)
    }


    // Handle Ended Logic for List Loop
    LaunchedEffect(endedHandled) {
        if (endedHandled && playMode == 0) {
            val seriesId = mediaInfo.seriesId
            if (seriesId != null) {
                try {
                    val list = repository.getSeriesList(seriesId)

                    @Suppress("UNCHECKED_CAST")
                    val episodes = list

                    val currentId = mediaId
                    val currentIndex = episodes.indexOfFirst { it.id == currentId }

                    if (currentIndex >= 0 && currentIndex < episodes.size - 1) {
                        val nextEpisode = episodes[currentIndex + 1]
                        onNavigateToPlayer(nextEpisode)
                    } else {

                    }
                } catch (e: Exception) {
                    ErrorHandler.logError("PlayerScreen", "操作失败", e)

                }
            } else {

            }
        }
    }

    // Session Reporting & Updates - 使用 playerViewModel 定期报告进度
    LaunchedEffect(isPlaying) {
        if (isPlaying) {
            var tickCount = 0
            while (isActive) {
                try {
                    // 每 9 秒报告一次进度
                    if (tickCount % 9 == 0) {
                        playerViewModel.reportProgress(
                            mediaId = mediaId,
                            media = media,
                            position = position,
                            selectedSubtitleIndex = selectedSubtitleIndex,
                            selectedAudioIndex = selectedAudioIndex
                        )
                    }
                    tickCount++
                } catch (e: Exception) {
                    ErrorHandler.logError("PlayerScreen", "报告进度失败", e)
                }
                delay(1000)
            }
        }
    }

    // Initial Playing Report - 使用 playerViewModel 报告播放开始
    LaunchedEffect(isPlaying, videoUrl) {
        if (isPlaying && videoUrl != null && !hasReportedPlaying) {
            try {
                playerViewModel.reportPlaying(
                    mediaId = mediaId,
                    media = media,
                    position = position,
                    selectedSubtitleIndex = selectedSubtitleIndex,
                    selectedAudioIndex = selectedAudioIndex,
                    playbackRate = playbackSpeed
                )
                hasReportedPlaying = true
            } catch (e: Exception) {
                ErrorHandler.logError("PlayerScreen", "报告播放开始失败", e)
            }
        }
    }

    // 自动隐藏继续播放按钮（3秒后）
    LaunchedEffect(showResumeButtons) {
        if (showResumeButtons && !resumeButtonsShownOnce) {
            resumeButtonsShownOnce = true
            delay(3000)
            showResumeButtons = false
        }
    }

    // Load session once after reporting playing
    // Load session once after reporting playing (with retry)
    LaunchedEffect(hasReportedPlaying, media.playSessionId) {
        if (!hasReportedPlaying) return@LaunchedEffect

        val currentId = media.playSessionId ?: return@LaunchedEffect
        val retries = 4

        repeat(retries) { attempt ->
            try {
                // Delay waiting for server to process playing report (500ms initial + retry interval)
                delay(1200)

                val sessions = repository.getPlayingSessions()
                val source =
                    media.mediaSources?.firstOrNull()
                val mediaSourceId = source?.id

                val found = sessions
                    .find { s ->
                        // Match by NowPlayingItem.Id
                        val nowPlayingId = s.nowPlayingItem?.id
                        if (nowPlayingId == mediaId || (mediaSourceId != null && nowPlayingId == mediaSourceId)) {
                            return@find true
                        }
                        false
                    }

                if (found != null) {
                    // 检查是否需要继续等待转码信息
                    val playMethod = found.playState?.playMethod
                    val transcodingInfo = found.transcodingInfo

                    if (playMethod == "Transcode" && transcodingInfo == null) {
                        android.util.Log.d(
                            "PlayerSession",
                            "Found session but transcodingInfo is null for Transcode mode, retrying..."
                        )
                        session = null  // 清空，继续重试
                    } else {

                        session = found
                        android.util.Log.d(
                            "PlayerSession",
                            "Matched session on attempt ${5 - retries}, playMethod=$playMethod"
                        )

                        return@LaunchedEffect
                    }
                }


            } catch (e: Exception) {
                ErrorHandler.logError("PlayerScreen", "操作失败", e)

            }
            // 如果运行到这里，说明本次没找到，repeat 会继续下一次
            if (attempt == retries - 1) {
                Log.w("Session", "达到最大重试次数，未能找到 Session: $currentId")
            }
        }
    }


    // 使用 LaunchedEffect 监听 player 实例
    // 当 player 变化或 Composable 销毁时，这个协程会自动重启或取消
    LaunchedEffect(player) {
        while (true) {
            if (player.isPlaying || player.playbackState == Player.STATE_BUFFERING) {
                // 1. 更新当前播放位置
                val rawPosition = player.currentPosition
                position = if (rawPosition > 0) rawPosition else 0L

                // 2. 更新缓存进度
                buffered = player.bufferedPosition.coerceAtLeast(0L)

            }

            // 每 800 毫秒更新一次进度
            delay(800)
        }
    }

    // 缓冲卡死看门狗：长时间缓冲且缓冲进度零增长时，若当前播放器存在音频输出错误则触发自动恢复；
    // 同时把停滞的网速显示归零，避免一直显示冻结的加载速度
    LaunchedEffect(player) {
        var lastBufferedPosition = -1L
        var lastChangeTime = System.currentTimeMillis()
        while (isActive) {
            delay(1000)
            val p = player
            val currentBuffered = p.bufferedPosition
            if (currentBuffered != lastBufferedPosition) {
                lastBufferedPosition = currentBuffered
                lastChangeTime = System.currentTimeMillis()
            } else {
                downloadSpeed = 0
                if (p.playbackState == Player.STATE_BUFFERING && !p.isPlaying &&
                    currentBuffered > 0 &&
                    System.currentTimeMillis() - lastChangeTime >= 15_000 &&
                    currentPlayerAudioError && audioRecoveryStage < 2
                ) {
                    Log.w(AUDIO_RECOVERY_TAG, "检测到音频故障导致的缓冲卡死，触发自动恢复")
                    handleAudioSinkFailure()
                    lastChangeTime = System.currentTimeMillis()
                }
            }
        }
    }

    // 片头检测和自动跳过逻辑
    LaunchedEffect(isPlaying, position, introStartMs, introEndMs, autoSkipIntro, hasAutoSkipped) {
        if (introStartMs != null && introEndMs != null && isPlaying) {
            // 检查是否在片头范围内
            val inIntroRange = position >= introStartMs!! && position < introEndMs!!

            if (inIntroRange) {
                // 如果启用了自动跳过且还未跳过，则自动跳过
                if (autoSkipIntro && !hasAutoSkipped) {
                    player.seekTo(introEndMs!!)
                    hasAutoSkipped = true
                    showSkipIntroButton = false
                } else if (!autoSkipIntro) {
                    // 如果未启用自动跳过，显示跳过按钮
                    showSkipIntroButton = true
                }
            } else {
                // 不在片头范围内，隐藏跳过按钮
                if (position >= introEndMs!!) {
                    showSkipIntroButton = false
                }
            }
        } else {
            showSkipIntroButton = false
        }
    }

    // 播放器监听
    DisposableEffect(player) {
        val p = player
        currentPlayerAudioError = false
        p.addAnalyticsListener(object : AnalyticsListener {

            override fun onVideoDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedMs: Long,
                initializationDurationMs: Long,
            ) {
                currentVideoDecoderName = decoderName
            }

            override fun onAudioDecoderInitialized(
                eventTime: AnalyticsListener.EventTime,
                decoderName: String,
                initializedMs: Long,
                initializationDurationMs: Long,
            ) {
                Log.i("DecoderInfo", "音频解码器已初始化: $decoderName")
            }

            override fun onAudioSinkError(
                eventTime: AnalyticsListener.EventTime,
                audioSinkException: Exception,
            ) {
                Log.e(
                    AUDIO_RECOVERY_TAG,
                    "音频输出错误(stage=$audioRecoveryStage): ${audioSinkException.message}"
                )
                currentPlayerAudioError = true
                handleAudioSinkFailure()
            }
        })

        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
                onPlaybackStateChanged(playing)
            }

            override fun onTracksChanged(tracks: Tracks) {
                currentTracks = tracks
            }

            override fun onTimelineChanged(timeline: Timeline, reason: Int) {
                if (reason == Player.TIMELINE_CHANGE_REASON_SOURCE_UPDATE) {
                    val durationMs = p.duration // 此时时长已可用
                    if (durationMs != C.TIME_UNSET) {
                        // 执行逻辑
                        duration = durationMs
                    }
                }
            }

            override fun onPlaybackStateChanged(state: Int) {
                if (state == Player.STATE_BUFFERING) {
                    isBuffering = true
                } else if (state == Player.STATE_READY) {
                    isBuffering = false
                    // 在STATE_READY时获取准确时长
                    val rawDuration = p.duration
                    if (rawDuration > 0) {
                        duration = rawDuration
                        Log.d("Player", "Duration updated from READY state: $duration ms")
                    }
                } else if (state == Player.STATE_IDLE) {
                    // 出错/停止后的空闲态：清掉缓冲指示，避免永远转圈
                    isBuffering = false
                }


                if (state == Player.STATE_ENDED) {
                    isBuffering = false
                    onPlaybackStateChanged(false)
                    // Handle loop logic
                    if (playMode == 1) { // Single Loop
                        p.seekTo(0)
                        p.play()
                    } else if (playMode == 0) { // List Loop

                        val seriesId = mediaInfo.seriesId

                        if (seriesId != null) {
                            // Trigger next episode logic
                            // ...
                            if (!endedHandled) {
                                endedHandled = true
                                // Trigger logic handled in LaunchedEffect
                            }
                        } else {
                            // 播放结束，发送停止报告
                            playerViewModel.reportStopped(
                                mediaId = mediaId,
                                media = media,
                                position = position,
                                selectedSubtitleIndex = selectedSubtitleIndex,
                                selectedAudioIndex = selectedAudioIndex,
                                playbackRate = playbackSpeed
                            )

                        }
                    } else {
                        // 播放结束，发送停止报告
                        playerViewModel.reportStopped(
                            mediaId = mediaId,
                            media = media,
                            position = position,
                            selectedSubtitleIndex = selectedSubtitleIndex,
                            selectedAudioIndex = selectedAudioIndex,
                            playbackRate = playbackSpeed
                        )

                    }
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                Log.e("PlayerScreen", "播放器错误: ${error.message}", error)
                val causeMsg = error.cause?.message ?: ""
                if (causeMsg.contains("SOCKS", ignoreCase = true) ||
                    causeMsg.contains("Proxy", ignoreCase = true) ||
                    causeMsg.contains("Connection refused", ignoreCase = true) ||
                    causeMsg.contains("Malformed reply", ignoreCase = true)
                ) {
                    scope.launch {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.error_proxy_connection),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    return
                }
                // 服务器限流（429）：明确提示并停止自动重试，避免重试风暴加剧限流
                val httpStatusCode = generateSequence<Throwable>(error.cause) { it.cause }
                    .filterIsInstance<androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException>()
                    .firstOrNull()?.responseCode
                if (httpStatusCode == 429) {
                    Log.w("PlayerScreen", "服务器限流(429)，停止自动重试")
                    scope.launch {
                        android.widget.Toast.makeText(
                            context,
                            context.getString(R.string.error_rate_limited),
                            android.widget.Toast.LENGTH_LONG
                        ).show()
                    }
                    return
                }
                // 媒体流被上游按 UA 拒绝（403）→ 换备用 UA 重建播放器重试。
                // 典型场景：中转服务端把本 App 的 User-Agent 列入黑名单，
                // 第一跳 /emby/videos/... 正常 302，第二跳的签名直链直接 403。
                // 404 不重试：多半是资源确实不存在，换 UA 也没有意义。
                if (httpStatusCode == 403 &&
                    streamUaRetryCount < STREAM_USER_AGENTS.size - 1
                ) {
                    streamUaRetryCount++
                    Log.w(
                        "PlayerScreen",
                        "媒体流返回 $httpStatusCode，切换备用 User-Agent " +
                            "-> ${STREAM_USER_AGENTS[streamUaRetryCount]} 后重试"
                    )
                    playbackTrigger++
                    return
                }
                // 音频输出类错误 → 交给音频自动恢复（安全模式重建/无声降级），不消耗一次性的转码回退
                val isAudioTrackError =
                    error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_INIT_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_WRITE_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_INIT_FAILED ||
                        error.errorCode == PlaybackException.ERROR_CODE_AUDIO_TRACK_OFFLOAD_WRITE_FAILED ||
                        generateSequence<Throwable>(error.cause) { it.cause }.any {
                            it is AudioSink.InitializationException ||
                                it is AudioSink.ConfigurationException ||
                                it is AudioSink.WriteException
                        }
                if (isAudioTrackError) {
                    Log.w(
                        AUDIO_RECOVERY_TAG,
                        "播放错误为音频输出类(code=${error.errorCode})，触发音频自动恢复"
                    )
                    handleAudioSinkFailure()
                    return
                }
                fallbackToServerTranscode()
            }
        }

        val bandwidthListener = object : BandwidthMeter.EventListener {
            override fun onBandwidthSample(
                elapsedMs: Int,
                bytesTransferred: Long,
                bitrateEstimate: Long,
            ) {
                val currentTime = System.currentTimeMillis()
                if (currentTime - lastSpeedUpdate >= 1000) {
                    downloadSpeed = bitrateEstimate
                    lastSpeedUpdate = currentTime
                }
            }
        }

        bandwidthMeter.addEventListener(
            Handler(Looper.getMainLooper()),
            bandwidthListener
        )
        p.addListener(listener)

        onDispose {
            bandwidthMeter.removeEventListener(bandwidthListener)
            p.stop()
            p.removeListener(listener)
            p.setVideoSurface(null)
            p.release()
        }
    }

    // 退出播放页时上报停止（与播放器实例重建解耦，音频自动恢复重建时不会误报）
    DisposableEffect(Unit) {
        onDispose {
            playerViewModel.reportStopped(
                mediaId = mediaId,
                media = media,
                position = position,
                selectedSubtitleIndex = selectedSubtitleIndex,
                selectedAudioIndex = selectedAudioIndex,
                playbackRate = playbackSpeed
            )
        }
    }

    // 监听按键显示菜单
    val focusRequester = remember { FocusRequester() }

    // UI 结构 - 最外层纯黑背景
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
                .clickable(enabled = true, onClick = {
                    if (isPlaying) {
                        player.pause()
                        isShowInfo = true
                    } else {
                        player.play()
                        isShowInfo = false
                    }
                })
                .onKeyEvent { event ->
                    // 如果 Resume 按钮正在显示，让按钮处理焦点，不拦截按键
                    if (showResumeButtons && playbackPositionTicks > 0) {
                        return@onKeyEvent false
                    }

                    if (event.key == Key.DirectionLeft) {
                        if (event.type == KeyEventType.KeyDown) {
                            if (leftKeyDownTime == 0L) {
                                leftKeyDownTime = System.currentTimeMillis()
                                isShowInfo = true
                            }
                        } else if (event.type == KeyEventType.KeyUp) {
                            if (leftKeyDownTime > 0) {
                                if (System.currentTimeMillis() - leftKeyDownTime < 500) {
                                    player.seekBack()
                                }
                                leftKeyDownTime = 0L
                            }
                        }
                        return@onKeyEvent true
                    }
                    if (event.key == Key.DirectionRight) {
                        if (event.type == KeyEventType.KeyDown) {
                            if (rightKeyDownTime == 0L) {
                                rightKeyDownTime = System.currentTimeMillis()
                                isShowInfo = true
                            }
                        } else if (event.type == KeyEventType.KeyUp) {
                            if (rightKeyDownTime > 0) {
                                if (System.currentTimeMillis() - rightKeyDownTime < 500) {
                                    player.seekForward()
                                }
                                rightKeyDownTime = 0L
                            }
                        }
                        return@onKeyEvent true
                    }

                    if (event.type == KeyEventType.KeyDown) {
                        if (event.key == Key.DirectionDown || event.key == Key.Menu) {
                            showMenu = true
                            return@onKeyEvent true
                        }
                        if (event.key == Key.DirectionCenter || event.key == Key.Enter || event.key == Key.NumPadEnter) {
                            if (showMenu) return@onKeyEvent false
                            if (isPlaying) {
                                player.pause()
                                isShowInfo = true
                            } else {
                                player.play()
                                isShowInfo = false
                            }
                            return@onKeyEvent true
                        }
                        // Show info on any key
                        isShowInfo = true
                        // Hide info after delay?
                    }
                    false
                }
                .focusRequester(focusRequester)
                .focusable()
        ) {
            // 1. Video Layer
            AndroidView(
                factory = { ctx ->
                    PlayerView(ctx).apply {
                        this.player = player
                        useController = false // Use custom overlay
                        resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        // 内置字幕视图改为由下方 overlay SubtitleView 渲染（支持时间偏移）
                        subtitleView?.visibility = View.GONE
                    }
                },
                update = { view ->
                    view.player = player
                },
//                modifier = Modifier.fillMaxSize()
            )

            // 1.5 Subtitle Layer - 接管字幕渲染，支持时间偏移；HDR 时可整层压暗
            AndroidView(
                factory = { ctx ->
                    HdrDimmableSubtitleView(ctx).apply {
                        subtitleView.apply {
                            // 1. 允许应用字幕文件内置的样式（颜色、字体、定位等）
                            setApplyEmbeddedStyles(true)

                            // 2. 允许应用字幕文件内置的字体大小
                            setApplyEmbeddedFontSizes(true)

                            // 3. 关键：将渲染模式设为 BITMAP（位图模式）
                            // 只有在这种模式下，复杂的 ASS/SSA 特效和 PGS 图形字幕才能精准还原
                            // 默认的层次模式（VIEW_TYPE_TEXT）会丢失很多高级特效
                            // VIEW_TYPE_CANVAS = 2
                            setViewType(SubtitleView.VIEW_TYPE_CANVAS)

                            // 4. 强制设置透明背景，避免默认样式的黑色背景遮挡
                            val transparentStyle = CaptionStyleCompat(
                                android.graphics.Color.WHITE,
                                android.graphics.Color.TRANSPARENT,
                                android.graphics.Color.TRANSPARENT,
                                CaptionStyleCompat.EDGE_TYPE_NONE,
                                android.graphics.Color.WHITE,
                                null
                            )
                            setStyle(transparentStyle)
                        }

                        layoutParams = ViewGroup.LayoutParams(
                            ViewGroup.LayoutParams.MATCH_PARENT,
                            ViewGroup.LayoutParams.MATCH_PARENT
                        )
                        overlaySubtitleView.value = subtitleView
                    }
                },
                update = { view ->
                    view.subtitleView.setBottomPaddingFraction(
                        subtitleBottomPadding * (1f - SUBTITLE_TOP_RESERVED_FRACTION)
                    )
                    // HDR 片源时按用户设定压暗字幕层（电视在 HDR 模式下会把字幕整体提亮）
                    view.setSubtitleDim(
                        if (isHdrVideoTrackActive(currentTracks)) hdrSubtitleBrightness else 1f
                    )
                },
                modifier = Modifier.fillMaxSize()
            )


            // 2. Full Info Overlay Layer (only when isShowInfo)
            if (isShowInfo && !isPlaying) {
                PlayerOverlay(
                    // 显示实际生效的隧道状态（而非设备能力标志）：
                    // 倍速 != 1.0x 时会动态关闭隧道，统计面板需反映真实状态
                    isTunnelingSafe = (player.trackSelectionParameters as? DefaultTrackSelector.Parameters)
                        ?.tunnelingEnabled == true,
                    mediaInfo = mediaInfo,
                    // 按当前选中的片源显示（多版本切换后与实际播放一致），避免把第一个版本当成在播版本
                    mediaSource = displayMediaSource,
                    session = session,
                    videoStream = displayMediaSource?.mediaStreams?.firstOrNull { it.type == "Video" },
                    audioStream = getAudioTrack(displayMediaSource, selectedAudioIndex),
                    position = position,
                    duration = duration,
                    buffered = buffered,
                    isPlaying = isPlaying,
                    player = player,
                    isBuffering = isBuffering,
                    downloadSpeed = downloadSpeed,
                    supportedDvProfiles = supportedDvProfiles,
                    currentVideoDecoderName = currentVideoDecoderName,
                    playbackSpeed = playbackSpeed
                )

            }

            // 3. Simple Pause/Loading Overlay (no info)
            if ((!isPlaying || isBuffering) && !isShowInfo) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    if (isBuffering) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            CircularProgressIndicator(color = Color.White)
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = Utils.formatBandwidth(downloadSpeed),
                                color = Color.White,
                                fontSize = 14.sp
                            )
                        }
                    } else {
                        // Play Icon
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = "Paused",
                            modifier = Modifier.size(100.dp),
                            tint = Color.White
                        )
                    }
                }

                if (!isBuffering) {
                    // Menu Hint at bottom
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.BottomCenter
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                            modifier = Modifier.padding(bottom = 48.dp)
                        ) {


                            Spacer(modifier = Modifier.width(16.dp))
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = null,
                                tint = Color.LightGray,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = stringResource(R.string.press_menu_down_to_show_menu),
                                color = Color.LightGray,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
            }

            // 4. Resume Buttons (从头开始 / 继续播放)
            if (showResumeButtons && playbackPositionTicks > 0) {
                ResumePlaybackButtons(
                    countdownSeconds = 3,
                    onPlayFromStart = {
                        showResumeButtons = false
                        resumeButtonsShownOnce = true
                        player.seekTo(0)
                        player.play()
                    },
                    onContinue = {
                        showResumeButtons = false
                        resumeButtonsShownOnce = true
                    },
                    onTimeout = {
                        showResumeButtons = false
                        resumeButtonsShownOnce = true
                    }
                )
            }

            // 4.5. Skip Intro Button (跳过片头)
            if (showSkipIntroButton && introEndMs != null && !showResumeButtons) {
                SkipIntroButton(
                    introEndMs = introEndMs!!,
                    onSkip = {
                        showSkipIntroButton = false
                        player.seekTo(introEndMs!!)
                    },
                    onTimeout = {
                        showSkipIntroButton = false
                    },
                    countdownSeconds = 5
                )
            }

            // 5. Menu Dialog
            if (showMenu) {
                PlayerMenu(
                    onDismiss = { showMenu = false },
                    media = media,
                    mediaInfo = mediaInfo,
                    subtitleTracks = subtitleTracks,
                    selectedSubtitleIndex = selectedSubtitleIndex,
                    onSubtitleSelect = { index ->
                        changeTrack(selectedAudioIndex, index)
                    },
                    audioTracks = audioTracks,
                    selectedAudioIndex = selectedAudioIndex,
                    onAudioSelect = { index -> changeTrack(index, selectedSubtitleIndex) },
                    onSubtitleDownloaded = { index, info -> applyDownloadedSubtitle(index, info) },
                    streamUrl = videoUrl,
                    onLocalSubtitleDownloaded = { saved, displayName ->
                        applyLocalSubtitle(saved, displayName)
                    },
                    playbackCorrection = playbackCorrection,
                    onPlaybackCorrectionChange = {
                        // 只对当前播放视频生效，不持久化保存
                        playbackCorrection = it
                    },
                    playMode = playMode,
                    onPlayModeChange = {
                        playMode = it
                        val prefs =
                            context.getSharedPreferences("emby_tv_prefs", Context.MODE_PRIVATE)
                        // 剧集与电影的播放模式分开保存
                        val isSeriesContent =
                            mediaInfo.type == "Episode" || mediaInfo.seriesId != null
                        val key = if (isSeriesContent) "play_mode" else "play_mode_movie"
                        prefs.edit().putInt(key, it).apply()
                    },
                    autoSkipIntro = autoSkipIntro,
                    onAutoSkipIntroChange = {
                        autoSkipIntro = it
                        preferencesManager.autoSkipIntro = it
                    },
                    minBufferMs = minBufferMs,
                    onMinBufferMsChange = {
                        minBufferMs = it
                        if (it < rebufferMs) {
                            rebufferMs = it
                            preferencesManager.rebufferMs = it
                            if (it < playbackBufferMs) {
                                playbackBufferMs = it
                                preferencesManager.playbackBufferMs = it
                            }
                        }
                        preferencesManager.minBufferMs = it
                    },
                    maxBufferMs = maxBufferMs,
                    onMaxBufferMsChange = {
                        maxBufferMs = it
                        if (it < minBufferMs) {
                            minBufferMs = it
                            preferencesManager.minBufferMs = it
                        }
                        preferencesManager.maxBufferMs = it
                    },
                    playbackBufferMs = playbackBufferMs,
                    onPlaybackBufferMsChange = {
                        playbackBufferMs = it
                        if (it > rebufferMs) {
                            rebufferMs = it
                            preferencesManager.rebufferMs = it
                            if (it > minBufferMs) {
                                minBufferMs = it
                                preferencesManager.minBufferMs = it
                                if (it > maxBufferMs) {
                                    maxBufferMs = it
                                    preferencesManager.maxBufferMs = it
                                }
                            }
                        }
                        preferencesManager.playbackBufferMs = it
                    },
                    rebufferMs = rebufferMs,
                    onRebufferMsChange = {
                        rebufferMs = it
                        if (it < playbackBufferMs) {
                            playbackBufferMs = it
                            preferencesManager.playbackBufferMs = it
                        }
                        if (it > minBufferMs) {
                            minBufferMs = it
                            preferencesManager.minBufferMs = it
                            if (it > maxBufferMs) {
                                maxBufferMs = it
                                preferencesManager.maxBufferMs = it
                            }
                        }
                        preferencesManager.rebufferMs = it
                    },
                    bufferSizeBytes = bufferSizeBytes,
                    onBufferSizeBytesChange = {
                        bufferSizeBytes = it
                        preferencesManager.bufferSizeBytes = it
                    },
                    onResetBufferDefaults = {
                        val defaults = preferencesManager.getBufferDefaults()
                        minBufferMs = defaults.minBufferMs
                        maxBufferMs = defaults.maxBufferMs
                        playbackBufferMs = defaults.playbackBufferMs
                        rebufferMs = defaults.rebufferMs
                        bufferSizeBytes = defaults.bufferSizeBytes
                        preferencesManager.resetBufferDefaults()
                    },
                    playbackSpeed = playbackSpeed,
                    onPlaybackSpeedChange = {
                        playbackSpeed = it
                        preferencesManager.playbackSpeed = it
                    },
                    subtitleBottomPadding = subtitleBottomPadding,
                    onSubtitleBottomPaddingChange = {
                        subtitleBottomPadding = it
                        preferencesManager.subtitleBottomPadding = it
                    },
                    hdrSubtitleBrightness = hdrSubtitleBrightness,
                    onHdrSubtitleBrightnessChange = {
                        hdrSubtitleBrightness = it
                        preferencesManager.hdrSubtitleBrightness = it
                    },
                    subtitleTimeOffsetMs = subtitleTimeOffsetMs,
                    onSubtitleTimeOffsetChange = { subtitleTimeOffsetMs = it },
                    currentMediaSourceId = currentMediaSourceId,
                    allMediaSources = allMediaSources,
                    onSourceSelect = { source ->
                        if (source.id != null && source.id != currentMediaSourceId) {
                            selectedMediaSourceId = source.id
                            // 记住选择的片源名，下次播放同类多版本影片时自动匹配
                            source.name?.takeIf { it.isNotBlank() }?.let {
                                preferencesManager.preferredMediaSourceName = it
                            }
                            // 重置轨道选择，切换后使用新版本的默认音轨/字幕
                            selectedAudioIndex = -1
                            selectedSubtitleIndex = -99
                            hasTriedTranscodeFallback = false
                            playbackTrigger++
                        }
                    },
                    onLaunchExternalPlayer = { pkg ->
                        launchExternalPlayer(pkg)
                    },
                    isFavorite = isFavorite,
                    onToggleFavorite = {
                        isFavorite = !isFavorite
                        if (mediaInfo.id != null) {
                            scope.launch(Dispatchers.IO) {
                                try {
                                    if (isFavorite) {
                                        repository.addToFavorites(mediaInfo.id!!)
                                    } else {
                                        repository.removeFromFavorites(mediaInfo.id!!)
                                    }
                                } catch (e: Exception) {
                                    ErrorHandler.logError("PlayerScreen", "操作失败", e)
                                }
                            }
                        }
                    },
                    serverUrl = serverUrl,
                    repository = repository,
                    position = position,
                    onNavigateToPlayer = onNavigateToPlayer,
                    onRePlayer = onRePlayer
                )
            }

            LaunchedEffect(Unit) {
                focusRequester.requestFocus()
            }
        }
    } // 最外层纯黑背景 Box 闭合
}
