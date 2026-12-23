package com.xxxx.emby_tv.data.local

import android.content.Context
import android.content.SharedPreferences

/**
 * SharedPreferences 封装
 * 管理应用的本地偏好设置
 */
class PreferencesManager(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("emby_tv", Context.MODE_PRIVATE)

    // === 主题设置 ===

    var themeId: String
        get() = prefs.getString(KEY_THEME_ID, DEFAULT_THEME_ID) ?: DEFAULT_THEME_ID
        set(value) = prefs.edit().putString(KEY_THEME_ID, value).apply()

    // === 播放器设置 ===

    var preferDirectPlay: Boolean
        get() = prefs.getBoolean(KEY_PREFER_DIRECT_PLAY, true)
        set(value) = prefs.edit().putBoolean(KEY_PREFER_DIRECT_PLAY, value).apply()

    var disableHevc: Boolean
        get() = prefs.getBoolean(KEY_DISABLE_HEVC, false)
        set(value) = prefs.edit().putBoolean(KEY_DISABLE_HEVC, value).apply()

    // === 片源偏好（多版本影片记住上次选择的片源名，如 "4K HDR"/"1080p"）===

    var preferredMediaSourceName: String
        get() = prefs.getString(KEY_PREFERRED_SOURCE_NAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PREFERRED_SOURCE_NAME, value).apply()

    // === 外部播放器偏好 ===
    // 0: 从不（始终用内置播放器）1: 总是 2: 仅杜比视界
    var externalPlayerMode: Int
        get() = prefs.getInt(KEY_EXTERNAL_PLAYER_MODE, 0)
        set(value) = prefs.edit().putInt(KEY_EXTERNAL_PLAYER_MODE, value).apply()

    // 指定外部播放器包名，空串表示系统选择器
    var preferredExternalPlayerPackage: String
        get() = prefs.getString(KEY_PREFERRED_EXTERNAL_PLAYER_PKG, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PREFERRED_EXTERNAL_PLAYER_PKG, value).apply()

    // === 多片源版本优先策略 ===
    // 0: 杜比视界优先（默认）1: HDR优先 2: 流畅优先（低码率）3: 默认排序 4: 清晰度优先（高分辨率/码率）
    var sourcePreference: Int
        get() = prefs.getInt(KEY_SOURCE_PREFERENCE, 0)
        set(value) = prefs.edit().putInt(KEY_SOURCE_PREFERENCE, value).apply()

    // === 视频尺寸对齐（解码兼容） ===
    // 交付解码器的宽高向上对齐后再 configure，修复小米 MTK 电视播放 3840x1636 等非 16 对齐片源失败。
    // VIDEO_ALIGN_AUTO：按解码器自己声明的对齐（默认）/ VIDEO_ALIGN_FORCE_16：固定 16 / VIDEO_ALIGN_OFF：关闭
    var videoAlignment: Int
        get() = prefs.getInt(KEY_VIDEO_ALIGNMENT, VIDEO_ALIGN_AUTO)
        set(value) = prefs.edit().putInt(KEY_VIDEO_ALIGNMENT, value).apply()

    // === 排序设置 ===

    var librarySortBy: String
        get() = prefs.getString(KEY_LIBRARY_SORT_BY, "SortName") ?: "SortName"
        set(value) = prefs.edit().putString(KEY_LIBRARY_SORT_BY, value).apply()

    var librarySortOrder: String
        get() = prefs.getString(KEY_LIBRARY_SORT_ORDER, "Ascending") ?: "Ascending"
        set(value) = prefs.edit().putString(KEY_LIBRARY_SORT_ORDER, value).apply()

    // === 代理设置 ===

    var proxyEnabled: Boolean
        get() = prefs.getBoolean(KEY_PROXY_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_PROXY_ENABLED, value).apply()

    var proxyType: String
        get() = prefs.getString(KEY_PROXY_TYPE, DEFAULT_PROXY_TYPE) ?: DEFAULT_PROXY_TYPE
        set(value) = prefs.edit().putString(KEY_PROXY_TYPE, value).apply()

    var proxyHost: String
        get() = prefs.getString(KEY_PROXY_HOST, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PROXY_HOST, value).apply()

    var proxyPort: Int
        get() = prefs.getInt(KEY_PROXY_PORT, DEFAULT_PROXY_PORT)
        set(value) = prefs.edit().putInt(KEY_PROXY_PORT, value).apply()

    var proxyUsername: String
        get() = prefs.getString(KEY_PROXY_USERNAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PROXY_USERNAME, value).apply()

    var proxyPassword: String
        get() = prefs.getString(KEY_PROXY_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_PROXY_PASSWORD, value).apply()

    // === 安全设置 ===
    // true = 信任所有 SSL 证书（跳过证书链与域名校验），默认关闭
    var trustAllCertificates: Boolean
        get() = prefs.getBoolean(KEY_TRUST_ALL_CERTIFICATES, false)
        set(value) = prefs.edit().putBoolean(KEY_TRUST_ALL_CERTIFICATES, value).apply()

    // === 按键设置 ===
    // true = 登录页/首页需在 2 秒内按两次返回键才退出 APP
    var doubleBackToExit: Boolean
        get() = prefs.getBoolean(KEY_DOUBLE_BACK_TO_EXIT, false)
        set(value) = prefs.edit().putBoolean(KEY_DOUBLE_BACK_TO_EXIT, value).apply()

    // === 片头跳过设置 ===

    var autoSkipIntro: Boolean
        get() = prefs.getBoolean(KEY_AUTO_SKIP_INTRO, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_SKIP_INTRO, value).apply()

    // === 倍速设置 ===

    var playbackSpeed: Float
        get() = prefs.getFloat(KEY_PLAYBACK_SPEED, DEFAULT_PLAYBACK_SPEED)
        set(value) = prefs.edit().putFloat(KEY_PLAYBACK_SPEED, value).apply()

    // === 字幕设置 ===

    var subtitleBottomPadding: Float
        get() = prefs.getFloat(KEY_SUBTITLE_BOTTOM_PADDING, DEFAULT_SUBTITLE_BOTTOM_PADDING)
        set(value) = prefs.edit().putFloat(KEY_SUBTITLE_BOTTOM_PADDING, value).apply()

    // HDR 片源播放时的字幕亮度（0.4~1.0）：电视在 HDR 模式下会把 SDR 的字幕图层整体提亮，
    // 纯白字幕会刺眼，按此比例压暗字幕层；1.0 表示不压暗
    var hdrSubtitleBrightness: Float
        get() = prefs.getFloat(KEY_HDR_SUBTITLE_BRIGHTNESS, DEFAULT_HDR_SUBTITLE_BRIGHTNESS)
        set(value) = prefs.edit().putFloat(KEY_HDR_SUBTITLE_BRIGHTNESS, value).apply()

    // === 在线字幕（客户端直连字幕站，不走 Emby 服务器） ===

    // 迅雷字幕源：无需 Key，默认启用
    var thunderSubtitleEnabled: Boolean
        get() = prefs.getBoolean(KEY_THUNDER_SUBTITLE_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_THUNDER_SUBTITLE_ENABLED, value).apply()

    // OpenSubtitles：需配置 API Key 后才有意义，默认关闭
    var openSubtitlesEnabled: Boolean
        get() = prefs.getBoolean(KEY_OPENSUBTITLES_ENABLED, false)
        set(value) = prefs.edit().putBoolean(KEY_OPENSUBTITLES_ENABLED, value).apply()

    var openSubtitlesApiKey: String
        get() = prefs.getString(KEY_OPENSUBTITLES_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_OPENSUBTITLES_API_KEY, value).apply()

    // OpenSubtitles 账号（可选）：配合 API Key 登录换 token，走账号自己的下载配额。
    // 只保存在本机 SharedPreferences，不提交到任何服务器。
    var openSubtitlesUsername: String
        get() = prefs.getString(KEY_OPENSUBTITLES_USERNAME, "") ?: ""
        set(value) = prefs.edit().putString(KEY_OPENSUBTITLES_USERNAME, value).apply()

    var openSubtitlesPassword: String
        get() = prefs.getString(KEY_OPENSUBTITLES_PASSWORD, "") ?: ""
        set(value) = prefs.edit().putString(KEY_OPENSUBTITLES_PASSWORD, value).apply()

    // 字幕搜索语言：记住用户上次选择，空串表示未选过（首次进入自动解析默认语言）
    var subtitleSearchLanguage: String
        get() = prefs.getString(KEY_SUBTITLE_SEARCH_LANGUAGE, "") ?: ""
        set(value) = prefs.edit().putString(KEY_SUBTITLE_SEARCH_LANGUAGE, value).apply()

    // 默认字幕语言：播放时无本地记忆则优先选该语言的字幕轨，默认跟随系统语言
    // ""：跟随服务器默认 / "system"：跟随系统语言 / "off"：不启用 / 其他：SubtitleLanguageResolver 归一化后的语言码
    var defaultSubtitleLanguage: String
        get() = prefs.getString(KEY_DEFAULT_SUBTITLE_LANGUAGE, "system") ?: "system"
        set(value) = prefs.edit().putString(KEY_DEFAULT_SUBTITLE_LANGUAGE, value).apply()

    /**
     * 按视频记住上次选择的字幕（本地持久化，不依赖上报给 Emby 的轨道 index）。
     * 值编码：
     *   ""                  未选过（按「默认字幕语言」设置选轨，无匹配用服务器默认）
     *   "off"               用户主动关闭字幕
     *   "server:<index>"    Emby 服务器字幕轨（index 稳定）
     *   "local:<fileName>"  客户端下载的字幕（文件名稳定，9000+ 运行时 index 不稳定）
     */
    fun getSubtitleSelection(mediaId: String): String =
        prefs.getString(KEY_SUBTITLE_SELECTION_PREFIX + mediaId, "") ?: ""

    fun setSubtitleSelection(mediaId: String, selection: String) {
        prefs.edit().putString(KEY_SUBTITLE_SELECTION_PREFIX + mediaId, selection).apply()
    }

    // === 缓冲设置 ===

    var minBufferMs: Int
        get() = prefs.getInt(KEY_MIN_BUFFER_MS, DEFAULT_MIN_BUFFER_MS)
        set(value) = prefs.edit().putInt(KEY_MIN_BUFFER_MS, value).apply()
    var maxBufferMs: Int
        get() = prefs.getInt(KEY_MAX_BUFFER_MS, DEFAULT_MAX_BUFFER_MS)
        set(value) = prefs.edit().putInt(KEY_MAX_BUFFER_MS, value).apply()

    var playbackBufferMs: Int
        get() = prefs.getInt(KEY_PLAYBACK_BUFFER_MS, DEFAULT_PLAYBACK_BUFFER_MS)
        set(value) = prefs.edit().putInt(KEY_PLAYBACK_BUFFER_MS, value).apply()

    var rebufferMs: Int
        get() = prefs.getInt(KEY_REBUFFER_MS, DEFAULT_REBUFFER_MS)
        set(value) = prefs.edit().putInt(KEY_REBUFFER_MS, value).apply()

    var bufferSizeBytes: Int
        get() = prefs.getInt(KEY_BUFFER_SIZE_BYTES, DEFAULT_BUFFER_SIZE_BYTES)
        set(value) = prefs.edit().putInt(KEY_BUFFER_SIZE_BYTES, value).apply()

    /**
     * 获取缓冲设置默认值
     */
    fun getBufferDefaults(): BufferDefaults {
        return BufferDefaults(
            minBufferMs = DEFAULT_MIN_BUFFER_MS,
            maxBufferMs = DEFAULT_MAX_BUFFER_MS,
            playbackBufferMs = DEFAULT_PLAYBACK_BUFFER_MS,
            rebufferMs = DEFAULT_REBUFFER_MS,
            bufferSizeBytes = DEFAULT_BUFFER_SIZE_BYTES
        )
    }

    /**
     * 重置所有缓冲设置为默认值
     */
    fun resetBufferDefaults() {
        minBufferMs = DEFAULT_MIN_BUFFER_MS
        maxBufferMs = DEFAULT_MAX_BUFFER_MS
        playbackBufferMs = DEFAULT_PLAYBACK_BUFFER_MS
        rebufferMs = DEFAULT_REBUFFER_MS
        bufferSizeBytes = DEFAULT_BUFFER_SIZE_BYTES
    }

    data class BufferDefaults(
        val minBufferMs: Int,
        val maxBufferMs: Int,
        val playbackBufferMs: Int,
        val rebufferMs: Int,
        val bufferSizeBytes: Int
    )

    // === 通用方法 ===

    fun getString(key: String, defaultValue: String? = null): String? {
        return prefs.getString(key, defaultValue)
    }

    fun putString(key: String, value: String?) {
        prefs.edit().putString(key, value).apply()
    }

    fun getInt(key: String, defaultValue: Int = 0): Int {
        return prefs.getInt(key, defaultValue)
    }

    fun putInt(key: String, value: Int) {
        prefs.edit().putInt(key, value).apply()
    }

    fun getLong(key: String, defaultValue: Long = 0L): Long {
        return prefs.getLong(key, defaultValue)
    }

    fun putLong(key: String, value: Long) {
        prefs.edit().putLong(key, value).apply()
    }

    fun getBoolean(key: String, defaultValue: Boolean = false): Boolean {
        return prefs.getBoolean(key, defaultValue)
    }

    fun putBoolean(key: String, value: Boolean) {
        prefs.edit().putBoolean(key, value).apply()
    }

    fun remove(key: String) {
        prefs.edit().remove(key).apply()
    }

    fun clear() {
        prefs.edit().clear().apply()
    }

    companion object {
        private const val KEY_LIBRARY_SORT_BY = "library_sort_by"
        private const val KEY_LIBRARY_SORT_ORDER = "library_sort_order"

        private const val KEY_THEME_ID = "selected_theme_id"
        private const val KEY_PREFER_DIRECT_PLAY = "prefer_direct_play"
        private const val KEY_DISABLE_HEVC = "disable_hevc"
        private const val KEY_PREFERRED_SOURCE_NAME = "preferred_media_source_name"
        private const val KEY_EXTERNAL_PLAYER_MODE = "external_player_mode"
        private const val KEY_PREFERRED_EXTERNAL_PLAYER_PKG = "preferred_external_player_pkg"
        private const val KEY_SOURCE_PREFERENCE = "source_preference"
        const val VIDEO_ALIGN_AUTO = 0
        const val VIDEO_ALIGN_FORCE_16 = 1
        const val VIDEO_ALIGN_OFF = 2
        private const val KEY_VIDEO_ALIGNMENT = "video_alignment"
        private const val KEY_AUTO_SKIP_INTRO = "auto_skip_intro"
        private const val KEY_DOUBLE_BACK_TO_EXIT = "double_back_to_exit"
        private const val KEY_PLAYBACK_SPEED = "playback_speed"
        private const val KEY_SUBTITLE_BOTTOM_PADDING = "subtitle_bottom_padding"
        private const val KEY_HDR_SUBTITLE_BRIGHTNESS = "hdr_subtitle_brightness"

        private const val KEY_THUNDER_SUBTITLE_ENABLED = "thunder_subtitle_enabled"
        private const val KEY_OPENSUBTITLES_ENABLED = "opensubtitles_enabled"
        private const val KEY_OPENSUBTITLES_API_KEY = "opensubtitles_api_key"
        private const val KEY_OPENSUBTITLES_USERNAME = "opensubtitles_username"
        private const val KEY_OPENSUBTITLES_PASSWORD = "opensubtitles_password"

        private const val KEY_SUBTITLE_SEARCH_LANGUAGE = "subtitle_search_language"
        private const val KEY_DEFAULT_SUBTITLE_LANGUAGE = "default_subtitle_language"

        private const val KEY_SUBTITLE_SELECTION_PREFIX = "subtitle_selection_"

        private const val KEY_PROXY_ENABLED = "proxy_enabled"
        private const val KEY_PROXY_TYPE = "proxy_type"
        private const val KEY_PROXY_HOST = "proxy_host"
        private const val KEY_PROXY_PORT = "proxy_port"
        private const val KEY_PROXY_USERNAME = "proxy_username"
        private const val KEY_PROXY_PASSWORD = "proxy_password"

        private const val KEY_TRUST_ALL_CERTIFICATES = "trust_all_certificates"

        private const val DEFAULT_THEME_ID = "purple"
        const val DEFAULT_PROXY_TYPE = "http"
        const val DEFAULT_PROXY_PORT = 1080

        private const val KEY_MIN_BUFFER_MS = "min_buffer_ms"
        private const val KEY_MAX_BUFFER_MS = "max_buffer_ms"
        private const val KEY_PLAYBACK_BUFFER_MS = "playback_buffer_ms"
        private const val KEY_REBUFFER_MS = "rebuffer_ms"
        private const val KEY_BUFFER_SIZE_BYTES = "buffer_size_bytes"

        // 缓冲设置默认值
        const val DEFAULT_PLAYBACK_SPEED = 1.0f
        const val DEFAULT_SUBTITLE_BOTTOM_PADDING = 0.08f
        const val DEFAULT_HDR_SUBTITLE_BRIGHTNESS = 0.7f
        const val DEFAULT_MIN_BUFFER_MS = 45_000
        const val DEFAULT_MAX_BUFFER_MS = 120_000
        const val DEFAULT_PLAYBACK_BUFFER_MS = 3_000
        const val DEFAULT_REBUFFER_MS = 5_000
        const val DEFAULT_BUFFER_SIZE_BYTES = 134_217_728 // 128MB
    }
}
