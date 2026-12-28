package com.xxxx.emby_tv.data.remote

import android.content.Context
import android.graphics.Point
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.net.Uri
import android.os.Build
import android.util.Log
import android.view.WindowManager
import com.google.gson.Gson
import com.google.gson.JsonArray
import com.google.gson.JsonObject
import com.google.gson.reflect.TypeToken
import com.google.gson.stream.JsonReader
import com.xxxx.emby_tv.BuildConfig
import com.xxxx.emby_tv.R
import com.xxxx.emby_tv.data.model.AuthenticationResultDto
import com.xxxx.emby_tv.data.model.BaseItemDto
import com.xxxx.emby_tv.data.model.EmbyResponseDto
import com.xxxx.emby_tv.data.model.MediaDto
import com.xxxx.emby_tv.data.model.PublicUserDto
import com.xxxx.emby_tv.data.model.RemoteSubtitleInfoDto
import com.xxxx.emby_tv.data.model.SessionDto
import com.xxxx.emby_tv.data.model.SubtitleDownloadResultDto
import com.xxxx.emby_tv.data.model.VirtualFolderInfoDto
import com.xxxx.emby_tv.util.ErrorHandler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit

/**
 * Emby API 接口定义
 * 无状态设计，所有参数显式传入
 */
object EmbyApi {
    private const val TAG = "EmbyApi"
    const val CLIENT = "shareven/openemby_tv"
    val CLIENT_VERSION: String = BuildConfig.VERSION_NAME
    val DEVICE_NAME: String = "${Build.MANUFACTURER} ${Build.MODEL}".trim()
    private val JSON_MEDIA_TYPE = "application/json; charset=utf-8".toMediaType()

    private val gson = Gson()

    // ==================== 认证相关 ====================

    /**
     * 用户认证
     */
    suspend fun authenticate(
        context: Context,
        serverUrl: String,
        deviceId: String,
        username: String,
        password: String
    ): AuthenticationResultDto = withContext(Dispatchers.IO) {
        val body = mapOf("Username" to username, "Pw" to password)
        val result = httpAsJsonObject(
            context = context,
            serverUrl = serverUrl,
            apiKey = "",
            deviceId = deviceId,
            url = "/Users/authenticatebyname",
            method = "POST",
            body = body
        )
        gson.fromJson(result, AuthenticationResultDto::class.java)
    }

    /**
     * 验证 API Key 有效性
     */
    suspend fun testKey(
        context: Context,
        serverUrl: String,
        userId: String,
        apiKey: String
    ): Boolean = withContext(Dispatchers.IO) {
        try {
            val url = "$serverUrl/Users/$userId?X-Emby-Token=$apiKey"
            val request = Request.Builder().url(url).get().build()
            HttpClient.getClient(context).newCall(request).execute().use { it.isSuccessful }
        } catch (e: Exception) {
            false
        }
    }

    // ==================== 媒体库相关 ====================

    /**
     * 获取视图列表
     */
    suspend fun getViews(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String
    ): List<BaseItemDto> {
        return httpAsBaseItemDtoList(
            context, serverUrl, apiKey, deviceId,
            "/Users/$userId/Views?X-Emby-Token=$apiKey"
        )
    }

    // ==================== 标记片头（服务端媒体库设置） ====================

    /**
     * 获取媒体库列表（含 LibraryOptions，用于读取/回写标记片头设置）。
     * VirtualFolders 是 Emby API 对"媒体库"的官方叫法，返回的就是
     * 网页后台「控制台 → 媒体库」里的那些真实库。需管理员权限。
     * 兼容两种响应：/Query 返回 QueryResult{Items:[...]} 包装对象，
     * 经典端点 /Library/VirtualFolders 返回裸数组
     */
    suspend fun getVirtualFolders(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String
    ): List<VirtualFolderInfoDto> = withContext(Dispatchers.IO) {
        suspend fun fetchList(path: String): List<VirtualFolderInfoDto> {
            return httpStream(context, serverUrl, apiKey, deviceId, path) { reader ->
                val element = com.google.gson.JsonParser.parseReader(reader)
                val array = when {
                    element.isJsonArray -> element.asJsonArray
                    element.isJsonObject -> element.asJsonObject.getAsJsonArray("Items")
                        ?: com.google.gson.JsonArray()
                    else -> com.google.gson.JsonArray()
                }
                array.mapNotNull { item ->
                    if (item.isJsonObject) {
                        gson.fromJson(item, VirtualFolderInfoDto::class.java)
                    } else null
                }
            }
        }
        try {
            fetchList("/Library/VirtualFolders/Query?X-Emby-Token=$apiKey")
        } catch (e: Exception) {
            // 端点不可用（404/405 等）时回退经典端点；认证类错误回退后同样会失败，不影响判断
            if (e.message?.contains("HTTP Error") == true) {
                fetchList("/Library/VirtualFolders?X-Emby-Token=$apiKey")
            } else {
                throw e
            }
        }
    }

    /**
     * 更新媒体库的标记片头设置（POST /Library/VirtualFolders/LibraryOptions）
     * libraryOptions 必须是先前查询到的完整对象，仅修改标记片头相关字段后回传，
     * 否则会清掉媒体库的其他配置。
     * [wrapInArray]：服务端 GET 返回的 LibraryOptions 是数组结构时需按数组回传
     * （实测 4.10 稳定版返回单对象，beta 文档标注为数组，两者都兼容）。需管理员权限
     */
    suspend fun updateLibraryMarkerDetection(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        itemId: String,
        libraryOptions: com.google.gson.JsonObject,
        wrapInArray: Boolean
    ) = withContext(Dispatchers.IO) {
        val optionsElement: com.google.gson.JsonElement = if (wrapInArray) {
            com.google.gson.JsonArray().apply { add(libraryOptions) }
        } else {
            libraryOptions
        }
        val body = com.google.gson.JsonObject().apply {
            addProperty("Id", itemId)
            add("LibraryOptions", optionsElement)
        }
        httpStream(
            context, serverUrl, apiKey, deviceId,
            "/Library/VirtualFolders/LibraryOptions?X-Emby-Token=$apiKey", "POST", body
        ) { reader -> reader }
    }

    /**
     * 获取媒体项的祖先列表（含所属媒体库文件夹），普通用户权限即可
     */
    suspend fun getItemAncestors(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        itemId: String
    ): List<BaseItemDto> {
        return httpAsBaseItemDtoListDirect(
            context, serverUrl, apiKey, deviceId,
            "/Items/$itemId/Ancestors?UserId=$userId&X-Emby-Token=$apiKey"
        )
    }

    /**
     * 获取目标服务器的公开用户列表（GET /Users/Public，无需认证）。
     * 用于发现服务器后：仅有一个用户时预填用户名
     */
    suspend fun getPublicUsers(
        context: Context,
        serverUrl: String,
        deviceId: String
    ): List<PublicUserDto> = withContext(Dispatchers.IO) {
        httpStream(context, serverUrl, "", deviceId, "/Users/Public") { reader ->
            val element = com.google.gson.JsonParser.parseReader(reader)
            val array = when {
                element.isJsonArray -> element.asJsonArray
                element.isJsonObject -> element.asJsonObject.getAsJsonArray("Items")
                    ?: com.google.gson.JsonArray()
                else -> com.google.gson.JsonArray()
            }
            array.mapNotNull { item ->
                if (item.isJsonObject) gson.fromJson(item, PublicUserDto::class.java) else null
            }
        }
    }

    /**
     * 获取媒体库列表（支持分页）
     *
     * @param startIndex 起始索引
     * @param limit 每页数量
     * @return Pair<List<BaseItemDto>, Int> 数据列表和总数
     */
    suspend fun getLibraryList(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        parentId: String,
        type: String,
        startIndex: Int = 0,
        limit: Int = 20,
        sortBy: String = "SortName",
        sortOrder: String = "Ascending",
        filters: String? = null
    ): Pair<List<BaseItemDto>, Int> {
        // DSH-FIX: 卖家服务端在"无 IncludeItemTypes + Filters"时会扫全库（实测 7s）
        // 并错误返回 0 条。这里补上 UserData 字段用于客户端兜底，
        // 同时保证 IncludeItemTypes 一定非空（调用方已保证，此处再兜一层）。
        val safeType = type.ifBlank { "Movie,Series,Episode,Video,BoxSet" }
        val url = "/Users/$userId/Items?IncludeItemTypes=$safeType" +
                // MediaSources 用于列表卡片判断是否 4K
                "&Fields=BasicSyncInfo,PrimaryImageAspectRatio,ProductionYear,Status,EndDate,UserData,MediaSources" +
                "&StartIndex=$startIndex&SortBy=$sortBy&SortOrder=$sortOrder&ParentId=$parentId" +
                (filters?.let { "&Filters=$it" } ?: "") +
                "&EnableImageTypes=Primary,Backdrop,Thumb&ImageTypeLimit=1&Recursive=true&Limit=$limit" +
                "&X-Emby-Token=$apiKey"
        val (items, total) = httpAsBaseItemDtoListWithTotal(context, serverUrl, apiKey, deviceId, url)
        // 兜底：服务端筛选偶发失效（返回条数与总数不符）时，本地再按收藏条件收敛一次
        if (filters?.contains("IsFavorite") == true && items.isNotEmpty()) {
            val favs = items.filter { it.userData?.isFavorite == true }
            if (favs.size in 1 until items.size) return Pair(favs, favs.size)
        }
        return Pair(items, total)
    }
    
    /**
     * HTTP 请求并解析为 BaseItemDto 列表（带总数）
     */
    private suspend fun httpAsBaseItemDtoListWithTotal(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String
    ): Pair<List<BaseItemDto>, Int> {
        return httpStream(context, serverUrl, apiKey, deviceId, url) { reader ->
            val type = object : com.google.gson.reflect.TypeToken<EmbyResponseDto<BaseItemDto>>() {}.type
            val response: EmbyResponseDto<BaseItemDto>? = gson.fromJson(reader, type)
            val items = response?.items ?: emptyList()
            val totalCount = response?.totalRecordCount?.takeIf { it > 0 } ?: items.size
            Pair(items, totalCount)
        } ?: Pair(emptyList(), 0)
    }

    /**
     * 搜索媒体项
     * 
     * @param query 搜索关键词
     * @param startIndex 起始索引
     * @param limit 每页数量
     * @return Pair<List<BaseItemDto>, Int> 数据列表和总数
     */
    suspend fun searchItems(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        query: String,
        startIndex: Int = 0,
        limit: Int = 20
    ): Pair<List<BaseItemDto>, Int> {
        val encodedQuery = java.net.URLEncoder.encode(query, "UTF-8")
        val url = "/Users/$userId/Items?SearchTerm=$encodedQuery" +
                "&IncludeItemTypes=Movie,Series,BoxSet,MusicAlbum,Audio,Video" +
                "&Fields=BasicSyncInfo,PrimaryImageAspectRatio,ProductionYear,Status,EndDate" +
                "&StartIndex=$startIndex&SortBy=SortName&SortOrder=Ascending" +
                "&EnableImageTypes=Primary,Backdrop,Thumb&ImageTypeLimit=1&Recursive=true&Limit=$limit" +
                "&X-Emby-Token=$apiKey"
        return httpAsBaseItemDtoListWithTotal(context, serverUrl, apiKey, deviceId, url)
    }

    /**
     * 获取继续观看列表
     */
    suspend fun getResumeItems(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        seriesId: String = ""
    ): List<BaseItemDto> {
        val limit = if (seriesId.isEmpty()) 15 else 1
        val url = "/Users/$userId/Items/Resume?Limit=$limit&MediaTypes=Video&ParentId=$seriesId" +
                "&Fields=PrimaryImageAspectRatio,ProductionYear&X-Emby-Token=$apiKey"
        return httpAsBaseItemDtoList(context, serverUrl, apiKey, deviceId, url)
    }

    /**
     * 获取视图下的最新项目
     */
    suspend fun getLatestItemsByViews(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        parentId: String
    ): List<BaseItemDto> {
        val url = "/Users/$userId/Items/Latest?Limit=20&ParentId=$parentId" +
                "&Fields=PrimaryImageAspectRatio,ProductionYear&X-Emby-Token=$apiKey"
        return httpAsBaseItemDtoListDirect(context, serverUrl, apiKey, deviceId, url)
    }

    /**
     * 获取所有视图的最新项目
     */
    suspend fun getLatestItems(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String
    ): List<BaseItemDto> {
        val views = getViews(context, serverUrl, apiKey, deviceId, userId)
        return views.map { view ->
            val id = view.id ?: ""
            if (id.isNotEmpty()) {
                val items = getLatestItemsByViews(context, serverUrl, apiKey, deviceId, userId, id)
                view.copy(latestItems = items)
            } else {
                view
            }
        }
    }

    // ==================== 详情与剧集 ====================

    /**
     * 获取媒体详情
     */
    suspend fun getMediaInfo(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        mediaId: String
    ): BaseItemDto {
        return httpAsBaseItemDto(
            context, serverUrl, apiKey, deviceId,
            // 详情页需要 MediaSources 显示视频 displayTitle
            "/Users/$userId/Items/$mediaId?Fields=ShareLevel,MediaSources&ExcludeFields=VideoChapters&X-Emby-Token=$apiKey"
        )
    }

    /**
     * 获取剧集列表
     */
    suspend fun getSeriesList(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        parentId: String
    ): List<BaseItemDto> {
        // 必须显式指定 SortBy：不带时服务端没有 ORDER BY，按入库顺序（数据库行序）返回，
        // 部分服务端/存储的目录遍历不是字母序，会导致选集顺序错乱（因人而异）
        val url = "/Users/$userId/Items?UserId=$userId" +
                "&Fields=BasicSyncInfo%2CCanDelete%2CPrimaryImageAspectRatio%2COverview%2CPremiereDate%2CProductionYear%2CRunTimeTicks%2CSpecialEpisodeNumbers" +
                "&Recursive=true&IsFolder=false&ParentId=$parentId" +
                "&SortBy=ParentIndexNumber,IndexNumber&SortOrder=Ascending" +
                "&Limit=1000&X-Emby-Token=$apiKey"
        val items = httpAsBaseItemDtoList(context, serverUrl, apiKey, deviceId, url)
        // 兜底：服务端忽略 SortBy 时，本地再按 季号→集号 稳定排序一次（无编号的排最后）
        return items.sortedWith(
            compareBy<BaseItemDto> { it.parentIndexNumber ?: Int.MAX_VALUE }
                .thenBy { it.indexNumber ?: Int.MAX_VALUE }
        )
    }

    /**
     * 获取下一集
     */
    suspend fun getShowsNextUp(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        seriesId: String
    ): List<BaseItemDto> {
        val url = "/Shows/NextUp?SeriesId=$seriesId&UserId=$userId" +
                "&EnableTotalRecordCount=false&ExcludeLocationTypes=Virtual" +
                "&Fields=ProductionYear,PremiereDate,Container,PrimaryImageAspectRatio&X-Emby-Token=$apiKey"
        return httpAsBaseItemDtoList(context, serverUrl, apiKey, deviceId, url)
    }

    /**
     * 获取季列表
     */
    suspend fun getSeasonList(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        seriesId: String
    ): List<BaseItemDto> {
        val url = "/Shows/$seriesId/Seasons?UserId=$userId" +
                "&Fields=PrimaryImageAspectRatio&SortBy=SortName&SortOrder=Ascending&Limit=100&X-Emby-Token=$apiKey"
        return httpAsBaseItemDtoList(context, serverUrl, apiKey, deviceId, url)
    }

    // ==================== 播放相关 ====================

    /**
     * 获取播放信息
     */
    suspend fun getPlaybackInfo(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        mediaId: String,
        startTimeTicks: Long,
        selectedAudioIndex: Int? = null,
        selectedSubtitleIndex: Int? = null,
        disableHevc: Boolean = false,
        mediaSourceId: String? = null
    ): MediaDto = withContext(Dispatchers.IO) {
        try {
            val body = buildPlaybackInfoBody(context, disableHevc)

            val url = "/Items/$mediaId/PlaybackInfo?UserId=$userId" +
                    "&StartTimeTicks=$startTimeTicks" +
                    "&IsPlayback=true" +
                    "&AutoOpenLiveStream=true" +
                    "&MaxStreamingBitrate=200000000" +
                    "&X-Emby-Token=$apiKey" +
                    "&X-Emby-Language=zh-cn" +
                    "&reqformat=json" +
                    (selectedAudioIndex?.let { "&AudioStreamIndex=$it" } ?: "") +
                    (selectedSubtitleIndex?.let { "&SubtitleStreamIndex=$it" } ?: "") +
                    (mediaSourceId?.let { "&MediaSourceId=$it" } ?: "")

            val result = httpAsJsonObject(context, serverUrl, apiKey, deviceId, url, "POST", body)
            gson.fromJson(result, MediaDto::class.java)
        } catch (e: Exception) {
            Log.e(TAG, "Failed to get playback info: ${e.message}")
            MediaDto()
        }
    }

    /**
     * 搜索在线字幕
     *
     * 对应 GET /Items/{Id}/RemoteSearch/Subtitles/{Language}
     * 需要用户具备字幕下载/管理权限；部分服务器版本还会校验 Emby Premiere。
     */
    suspend fun searchRemoteSubtitles(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        itemId: String,
        language: String,
        mediaSourceId: String? = null
    ): List<RemoteSubtitleInfoDto> {
        val sourceParam = mediaSourceId
            ?.takeIf { it.isNotBlank() }
            ?.let { "&MediaSourceId=${Uri.encode(it)}" }
            ?: ""
        val url = "/Items/${Uri.encode(itemId)}/RemoteSearch/Subtitles/${Uri.encode(language)}" +
                "?IsPerfectMatch=false&IsForced=false$sourceParam" +
                "&X-Emby-Token=$apiKey"
        return httpStream(context, serverUrl, apiKey, deviceId, url, readTimeoutMs = 30_000) { reader ->
            val type = object : TypeToken<List<RemoteSubtitleInfoDto>>() {}.type
            gson.fromJson<List<RemoteSubtitleInfoDto>>(reader, type) ?: emptyList()
        }
    }

    /**
     * 下载在线字幕
     *
     * 对应 POST /Items/{Id}/RemoteSearch/Subtitles/{SubtitleId}
     * 返回新增字幕的媒体流索引（NewIndex）；服务端返回空 body 时返回 null。
     */
    suspend fun downloadRemoteSubtitle(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        itemId: String,
        subtitleId: String,
        mediaSourceId: String? = null
    ): Int? {
        val sourceParam = mediaSourceId
            ?.takeIf { it.isNotBlank() }
            ?.let { "&MediaSourceId=${Uri.encode(it)}" }
            ?: ""
        val url = "/Items/${Uri.encode(itemId)}/RemoteSearch/Subtitles/${Uri.encode(subtitleId)}" +
                "?X-Emby-Token=$apiKey$sourceParam"
        val result = httpStream<SubtitleDownloadResultDto?>(
            context, serverUrl, apiKey, deviceId, url, "POST", null, readTimeoutMs = 120_000
        ) { reader ->
            gson.fromJson(reader, SubtitleDownloadResultDto::class.java)
        }
        return result?.newIndex?.takeIf { it >= 0 }
    }

    /**
     * 获取条目详情（含 MediaSources/MediaStreams）。
     *
     * 用于在线字幕下载后：部分 Emby 版本下载接口返回空 body（无 NewIndex），
     * 需要重新拉取媒体流列表并对比出新增的外挂字幕索引。
     */
    suspend fun getItemWithMediaSources(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        itemId: String
    ): BaseItemDto {
        return httpAsBaseItemDto(
            context, serverUrl, apiKey, deviceId,
            "/Users/$userId/Items/$itemId?Fields=MediaSources&X-Emby-Token=$apiKey"
        )
    }

    /**
     * 上报播放进度
     */
    suspend fun reportPlaybackProgress(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        body: Any
    ) {
        try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Sessions/Playing/Progress?X-Emby-Token=$apiKey", "POST", body
            )
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
        }
    }

    /**
     * 上报开始播放
     */
    suspend fun playing(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        body: Any
    ) {
        try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Sessions/Playing?reqformat=json&X-Emby-Token=$apiKey", "POST", body
            )
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
        }
    }

    /**
     * 上报停止播放
     */
    suspend fun stopped(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        body: Any
    ) {
        try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Sessions/Playing/Stopped?reqformat=json&X-Emby-Token=$apiKey", "POST", body
            )
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
        }
    }

    /**
     * 停止活动编码
     */
    suspend fun stopActiveEncodings(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        playSessionId: String?
    ) = withContext(Dispatchers.IO) {
        try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Videos/ActiveEncodings/Delete?PlaySessionId=$playSessionId&X-Emby-Token=$apiKey",
                "POST", null
            )
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
        }
    }

    /**
     * 获取播放会话列表
     */
    suspend fun getPlayingSessions(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String
    ): List<SessionDto> {
        return httpAsSessionDtoList(
            context, serverUrl, apiKey, deviceId,
            "/Sessions?X-Emby-Token=$apiKey"
        )
    }

    // ==================== 收藏相关 ====================

    /**
     * 添加收藏
     */
    suspend fun addToFavorites(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        itemId: String
    ): Boolean {
        return try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Users/$userId/FavoriteItems/$itemId?X-Emby-Token=$apiKey", "POST", null
            )
            true
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
            false
        }
    }

    /**
     * 取消收藏
     */
    suspend fun removeFromFavorites(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        itemId: String
    ): Boolean {
        return try {
            httpAsJsonObject(
                context, serverUrl, apiKey, deviceId,
                "/Users/$userId/FavoriteItems/$itemId/Delete?X-Emby-Token=$apiKey", "POST", null
            )
            true
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
            false
        }
    }

    /**
     * 获取收藏列表
     */
    suspend fun getFavoriteItems(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        userId: String,
        maxPages: Int = 5
    ): List<BaseItemDto> {
        // DSH-FIX: 原实现未限定 IncludeItemTypes，卖家服务端在这种"全类型 + Filters"
        // 查询下会扫描全部条目（实测 7s）并错误地返回 0 条。
        // 限定 Movie,Series,Episode 后服务端筛选恢复正常（实测 <2s 返回全部收藏）。
        val result = mutableListOf<BaseItemDto>()
        val pageSize = 100
        var startIndex = 0
        var pages = 0
        while (pages < maxPages) {
            pages++
            val url = "/Users/$userId/Items?Recursive=true" +
                    "&IncludeItemTypes=Movie,Series,Episode,Video,BoxSet" +
                    "&Filters=IsFavorite" +
                    "&Fields=BasicSyncInfo,CanDelete,CanDownload,PrimaryImageAspectRatio,ProductionYear,UserData" +
                    "&ImageTypeLimit=1&EnableImageTypes=Primary,Backdrop,Thumb" +
                    "&SortBy=DateCreated,SortName&SortOrder=Descending" +
                    "&Limit=$pageSize&StartIndex=$startIndex" +
                    "&X-Emby-Token=$apiKey"
            val page = httpAsBaseItemDtoList(context, serverUrl, apiKey, deviceId, url)
            result.addAll(page)
            if (page.size < pageSize) break
            startIndex += pageSize
        }
        return result
    }

    // ==================== 版本更新 ====================

    /**
     * 获取最新版本信息
     */
    suspend fun getNewVersion(context: Context): JsonObject = withContext(Dispatchers.IO) {
        val url = "https://api.github.com/repos/shareven/openemby_tv/releases/latest"
        val request = Request.Builder()
            .url(url)
            .addHeader("Accept", "application/json")
            .get()
            .build()

        try {
            HttpClient.getClient(context).newCall(request).execute().use { response ->
                if (!response.isSuccessful) return@withContext JsonObject()
                val body = response.body ?: return@withContext JsonObject()
                val reader = JsonReader(body.charStream())
                gson.fromJson<JsonObject>(reader, JsonObject::class.java) ?: JsonObject()
            }
        } catch (e: Exception) {
            when {
                e is ConnectException || e.cause is ConnectException ||
                e is UnknownHostException || e.cause is UnknownHostException -> {
                    val prefs = com.xxxx.emby_tv.data.local.PreferencesManager(context)
                    if (prefs.proxyEnabled) {
                        Log.e(TAG, "检查更新失败（代理连接失败，请检查代理设置）: ${e.message}")
                    } else {
                        Log.e(TAG, "检查更新失败: ${e.message}")
                    }
                }
                else -> Log.e(TAG, "检查更新失败: ${e.message}")
            }
            JsonObject()
        }
    }

    // ==================== HTTP 辅助方法 ====================

    private fun proxyHintException(context: Context, e: Exception): Exception {
        val prefs = com.xxxx.emby_tv.data.local.PreferencesManager(context)
        return if (prefs.proxyEnabled) {
            Exception(context.getString(R.string.error_proxy_connection), e)
        } else {
            Exception(context.getString(R.string.error_server_unreachable), e)
        }
    }

    private fun isConnectionError(e: Throwable): Boolean {
        return e is ConnectException || e is UnknownHostException ||
                e is java.net.SocketException ||
                e.message?.let { msg ->
                    msg.contains("SOCKS", ignoreCase = true) ||
                    msg.contains("Connection refused", ignoreCase = true) ||
                    msg.contains("Connection reset", ignoreCase = true) ||
                    msg.contains("Malformed reply", ignoreCase = true) ||
                    msg.contains("Proxy", ignoreCase = true) ||
                    msg.contains("proxy", ignoreCase = true) ||
                    msg.contains("failed to connect", ignoreCase = true)
                } == true
    }

    private suspend fun <T> httpStream(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String,
        method: String = "GET",
        body: Any? = null,
        readTimeoutMs: Long? = null,
        parser: (JsonReader) -> T
    ): T = withContext(Dispatchers.IO) {
        val startTime = System.currentTimeMillis()

        // 在线字幕搜索/下载由服务端转发到字幕插件，耗时明显长于普通接口，需要独立超时
        val callClient = if (readTimeoutMs != null) {
            HttpClient.getClient(context).newBuilder()
                .readTimeout(readTimeoutMs, TimeUnit.MILLISECONDS)
                .build()
        } else {
            HttpClient.getClient(context)
        }

        val connector = if (url.contains("?")) "&" else "?"
        val params = "${connector}deviceId=$deviceId&X-Emby-Client=$CLIENT" +
                "&X-Emby-Client-Version=$CLIENT_VERSION&X-Emby-Device-Name=$DEVICE_NAME" +
                "&X-Emby-Device-Id=$deviceId"
        val fullUrl = "$serverUrl/emby$url$params"

        val requestBuilder = Request.Builder()
            .url(fullUrl)
            .addHeader("Accept", "application/json")

        if (method == "POST") {
            val jsonBody = if (body != null) gson.toJson(body) else "{}"
            requestBuilder.post(jsonBody.toRequestBody(JSON_MEDIA_TYPE))
        } else {
            requestBuilder.get()
        }

        try {
            callClient.newCall(requestBuilder.build()).execute().use { response ->
                val responseTime = System.currentTimeMillis()
                val networkDuration = responseTime - startTime

                if (!response.isSuccessful) {
                    if (response.code == 407) {
                        throw Exception(context.getString(R.string.error_proxy_connection))
                    }
                    throw Exception("HTTP Error: ${response.code}")
                }

                val bodySource = response.body ?: throw Exception("Empty response body")
                
                try {
                    val result = parser(JsonReader(bodySource.charStream()))

                    val endTime = System.currentTimeMillis()
                    Log.i(TAG, """
                        🏁 请求完成: $url
                        ├─ 网络协议: ${response.protocol}
                        ├─ RTT: ${networkDuration}ms
                        ├─ JSON解析: ${endTime - responseTime}ms
                        └─ 总耗时: ${endTime - startTime}ms
                    """.trimIndent())

                    result
                } catch (e: Exception) {
                    Log.e(TAG, "JSON 解析失败: $url", e)
                    throw Exception(context.getString(R.string.error_network_error), e)
                }
            }
        } catch (e: Throwable) {
            Log.e(TAG, "网络请求失败: $url", e)
            val prefs = com.xxxx.emby_tv.data.local.PreferencesManager(context)
            val proxyOn = prefs.proxyEnabled && prefs.proxyHost.isNotEmpty()
            when {
                e.message?.contains(context.getString(R.string.error_proxy_connection)) == true -> {
                    throw e as Exception
                }
                isConnectionError(e) || isConnectionError(e.cause ?: Exception()) -> {
                    throw proxyHintException(context, e as Exception)
                }
                proxyOn && (e is SocketTimeoutException || e.cause is SocketTimeoutException ||
                    e.message?.contains("timeout", ignoreCase = true) == true) -> {
                    throw proxyHintException(context, e as Exception)
                }
                e is SocketTimeoutException || e.cause is SocketTimeoutException ||
                e.message?.contains("timeout", ignoreCase = true) == true -> {
                    throw Exception(context.getString(R.string.error_connection_timeout), e)
                }
                e.message?.contains("HTTP Error") == true -> {
                    throw e as Exception
                }
                proxyOn -> {
                    throw proxyHintException(context, e as Exception)
                }
                else -> {
                    throw Exception(context.getString(R.string.error_network_error), e)
                }
            }
        }
    }

    private suspend fun httpAsJsonObject(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String,
        method: String = "GET",
        body: Any? = null
    ): JsonObject {
        return httpStream(context, serverUrl, apiKey, deviceId, url, method, body) { reader ->
            gson.fromJson(reader, JsonObject::class.java) ?: JsonObject()
        }
    }

    private suspend fun httpAsBaseItemDto(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String,
        method: String = "GET",
        body: Any? = null
    ): BaseItemDto {
        return httpStream(context, serverUrl, apiKey, deviceId, url, method, body) { reader ->
            gson.fromJson(reader, BaseItemDto::class.java) ?: BaseItemDto()
        }
    }

    private suspend fun httpAsBaseItemDtoList(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String
    ): List<BaseItemDto> {
        return httpStream(context, serverUrl, apiKey, deviceId, url) { reader ->
            val type = object : TypeToken<EmbyResponseDto<BaseItemDto>>() {}.type
            val response = gson.fromJson<EmbyResponseDto<BaseItemDto>>(reader, type)
            response?.items ?: emptyList()
        }
    }

    private suspend fun httpAsBaseItemDtoListDirect(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String
    ): List<BaseItemDto> {
        return httpStream(context, serverUrl, apiKey, deviceId, url) { reader ->
            val type = object : TypeToken<List<BaseItemDto>>() {}.type
            gson.fromJson<List<BaseItemDto>>(reader, type) ?: emptyList()
        }
    }

    private suspend fun httpAsSessionDtoList(
        context: Context,
        serverUrl: String,
        apiKey: String,
        deviceId: String,
        url: String
    ): List<SessionDto> {
        return httpStream(context, serverUrl, apiKey, deviceId, url) { reader ->
            val type = object : TypeToken<List<SessionDto>>() {}.type
            gson.fromJson<List<SessionDto>>(reader, type) ?: emptyList()
        }
    }

    // ==================== 设备能力探测 ====================

    /**
     * 构建播放信息请求体
     */
    private fun buildPlaybackInfoBody(
        context: Context,
        disableHevc: Boolean = false,
        maxStreamingBitrate: Int = 200_000_000
    ): JsonObject {
        try {
            val capabilities = getDeviceCapabilities(context)

            val videoCodecs = capabilities.videoCodecs.toMutableList()
            val audioCodecs = capabilities.audioCodecs.toMutableList()
            val videoProfiles = capabilities.videoProfiles
            val hardwareSupportsHevc = videoCodecs.any { codec ->
                listOf("hevc", "h265", "hevc10").any { it.equals(codec, ignoreCase = true) }
            }
            // ErrorHandler.logError("audioCodecs",audioCodecs.joinToString(","))
            var actualDisableHevc = disableHevc
            if (!hardwareSupportsHevc) {
                actualDisableHevc = true
            }

            val rawLevel = findMaxLevel(videoProfiles, "h264", 51)
            val finalLevel = if (actualDisableHevc) 51 else if (rawLevel > 62) 62 else rawLevel

            val supportedVideo = videoCodecs.joinToString(",")
            val supportedAudio = audioCodecs.joinToString(",")

            val deviceProfile = JsonObject().apply {
                addProperty("MaxStaticBitrate", maxStreamingBitrate)
                addProperty("MaxStreamingBitrate", maxStreamingBitrate)
                addProperty("MusicStreamingTranscodingBitrate", 192000)
                addProperty("MaxCanvasWidth", capabilities.maxCanvasWidth)
                addProperty("MaxCanvasHeight", capabilities.maxCanvasHeight)

                add("DirectPlayProfiles", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("Type", "Video")
                        // addProperty("VideoCodec", null as String?)
                        // addProperty("Container", null as String?)
                        // addProperty("AudioCodec", supportedAudio)
                       addProperty("VideoCodec", if (actualDisableHevc) "h264" else supportedVideo)
                       addProperty("Container", "mp4,m4v,mkv,mov")
                    //    addProperty("AudioCodec", null as String?)
                      addProperty("AudioCodec", supportedAudio)
                    })
                    add(JsonObject().apply {
                        addProperty("Type", "Audio")
                       addProperty("Container", null as String?)
                       addProperty("AudioCodec", null as String?)
                    })
                })

                add("TranscodingProfiles", JsonArray().apply {
                    add(createTranscodingProfile("aac", "Audio", "aac", "hls", "8"))
                    add(createTranscodingProfile("aac", "Audio", "aac", "http", "8"))
                    add(createTranscodingProfile("mp3", "Audio", "mp3", "http", "8"))
                    add(createTranscodingProfile("opus", "Audio", "opus", "http", "8"))
                    add(createTranscodingProfile("wav", "Audio", "wav", "http", "8"))
                    add(createTranscodingProfile("opus", "Audio", "opus", "http", "8", "Static"))
                    add(createTranscodingProfile("mp3", "Audio", "mp3", "http", "8", "Static"))
                    add(createTranscodingProfile("aac", "Audio", "aac", "http", "8", "Static"))
                    add(createTranscodingProfile("wav", "Audio", "wav", "http", "8", "Static"))

                    add(JsonObject().apply {
                        addProperty("Container", "mkv")
                        addProperty("Type", "Video")
                        addProperty("AudioCodec", supportedAudio)
                        addProperty("VideoCodec", if (actualDisableHevc) "h264" else supportedVideo)
                        addProperty("Context", "Static")
                        addProperty("MaxAudioChannels", "8")
                        addProperty("CopyTimestamps", true)
                    })

                    add(JsonObject().apply {
                        addProperty("Container", "ts")
                        addProperty("Type", "Video")
                        addProperty("AudioCodec", "aac,ac3,eac3,mp3")
                        addProperty("VideoCodec", if (actualDisableHevc) "h264" else supportedVideo)
                        addProperty("Context", "Streaming")
                        addProperty("Protocol", "hls")
                        addProperty("MaxAudioChannels", "8")
                        addProperty("MinSegments", "1")
                        addProperty("BreakOnNonKeyFrames", false)
                        addProperty("ManifestSubtitles", "vtt")
                    })

                    add(JsonObject().apply {
                        addProperty("Container", "webm")
                        addProperty("Type", "Video")
                        addProperty("AudioCodec", "vorbis")
                        addProperty("VideoCodec", "vpx")
                        addProperty("Context", "Streaming")
                        addProperty("Protocol", "http")
                        addProperty("MaxAudioChannels", "8")
                    })

                    add(JsonObject().apply {
                        addProperty("Container", "mp4")
                        addProperty("Type", "Video")
                        addProperty("AudioCodec", supportedAudio)
                        addProperty("VideoCodec", "h264")
                        addProperty("Context", "Static")
                        addProperty("Protocol", "http")
                    })
                })

                add("ContainerProfiles", JsonArray())

                add("CodecProfiles", JsonArray().apply {
                    // 1. 声明高级音频支持，并解除声道限制（针对 7.1 声道原盘）
                    add(createCodecProfileAudio("truehd", maxChannels = 8))
                    add(createCodecProfileAudio("mlp", maxChannels = 8))
                    add(createCodecProfileAudio("dca", maxChannels = 8)) // DTS / DTS-HD / DTS:X
                    add(createCodecProfileAudio("dts", maxChannels = 8))
                    add(createCodecProfileAudio("ac3", maxChannels = 6))
                    add(createCodecProfileAudio("eac3", maxChannels = 8))

                    // 2. 基础音频支持
                    add(createCodecProfileAudio("aac"))
                    add(createCodecProfileAudio("flac"))
                    add(createCodecProfileAudio("vorbis"))
                    add(createCodecProfileAudio("mp3"))
                    add(createCodecProfileAudio("alac"))
                    add(createCodecProfileAudio("ape"))

                    add(JsonObject().apply {
                        addProperty("Type", "Video")
                        addProperty("Codec", "h264")
                        add("Conditions", JsonArray().apply {
                            add(JsonObject().apply {
                                addProperty("Condition", "EqualsAny")
                                addProperty("Property", "VideoProfile")
                                addProperty("Value", "high|main|baseline|constrained baseline|high 10")
                                addProperty("IsRequired", false)
                            })
                            add(JsonObject().apply {
                                addProperty("Condition", "LessThanEqual")
                                addProperty("Property", "VideoLevel")
                                addProperty("Value", finalLevel)
                                addProperty("IsRequired", false)
                            })
                        })
                    })

                    if (!actualDisableHevc && (videoCodecs.contains("hevc") || videoCodecs.contains("h265"))) {
                        // 设备具备杜比视界硬解时，允许 dvh1/dvhe 标签的 HEVC 直连，
                        // 否则服务器会对 DV 片源强制转码，电视无法点亮 DV 标
                        val hevcCodecTags = if (capabilities.supportsDolbyVision) {
                            "hvc1|hev1|hevc|hdmv|dvh1|dvhe"
                        } else {
                            "hvc1|hev1|hevc|hdmv"
                        }
                        add(JsonObject().apply {
                            addProperty("Type", "Video")
                            addProperty("Codec", "hevc")
                            add("Conditions", JsonArray().apply {
                                add(JsonObject().apply {
                                    addProperty("Condition", "EqualsAny")
                                    addProperty("Property", "VideoCodecTag")
                                    addProperty("Value", hevcCodecTags)
                                    addProperty("IsRequired", false)
                                })
                            })
                        })
                    }
                })

                add("SubtitleProfiles", JsonArray().apply {
                    add(createSubtitleProfile("vtt", "Hls"))
                    add(createSubtitleProfile("eia_608", "VideoSideData", "hls"))
                    add(createSubtitleProfile("eia_708", "VideoSideData", "hls"))
                    add(createSubtitleProfile("vtt", "External"))
                    add(createSubtitleProfile("ass", "External"))
                    add(createSubtitleProfile("ssa", "External"))
                    add(createSubtitleProfile("srt", "External"))
                    add(createSubtitleProfile("subrip", "Embed"))
                })

                add("ResponseProfiles", JsonArray().apply {
                    add(JsonObject().apply {
                        addProperty("Type", "Video")
                        addProperty("Container", "m4v")
                        addProperty("MimeType", "video/mp4")
                    })
                })
            }

            return JsonObject().apply {
                add("DeviceProfile", deviceProfile)
            }
        } catch (e: Exception) {
            ErrorHandler.logError("EmbyApi", "API请求失败", e)
            return JsonObject()
        }
    }

    private fun createTranscodingProfile(
        container: String,
        type: String,
        audioCodec: String,
        protocol: String,
        maxAudioChannels: String,
        context: String = "Streaming"
    ): JsonObject {
        return JsonObject().apply {
            addProperty("Container", container)
            addProperty("Type", type)
            addProperty("AudioCodec", audioCodec)
            addProperty("Context", context)
            addProperty("Protocol", protocol)
            addProperty("MaxAudioChannels", maxAudioChannels)
            if (context == "Streaming") {
                addProperty("MinSegments", "1")
                addProperty("BreakOnNonKeyFrames", false)
                if (protocol == "hls") {
                    addProperty("ManifestSubtitles", "vtt")
                }
            }
        }
    }

    private fun createCodecProfileAudio(codec: String?, maxChannels: Int = 8): JsonObject {
        return JsonObject().apply {
            // 1. 修改为 "Audio"，这是 Emby 处理音频能力的标准字段
            addProperty("Type", "Audio")

            if (codec != null) {
                addProperty("Codec", codec)
            }

            add("Conditions", JsonArray().apply {
                // 2. 核心：声明支持的最大声道数（解决原盘 7.1 降混问题）
                add(JsonObject().apply {
                    addProperty("Condition", "LessThanEqual")
                    addProperty("Property", "AudioChannels")
                    addProperty("Value", maxChannels.toString())
                    addProperty("IsRequired", "false")
                })

                // 3. 保留原有的非次要音频判断
                add(JsonObject().apply {
                    addProperty("Condition", "Equals")
                    addProperty("Property", "IsSecondaryAudio")
                    addProperty("Value", "false")
                    addProperty("IsRequired", "false")
                })
            })
        }
    }


    private fun createSubtitleProfile(
        format: String,
        method: String,
        protocol: String? = null
    ): JsonObject {
        return JsonObject().apply {
            addProperty("Format", format)
            addProperty("Method", method)
            if (protocol != null) {
                addProperty("Protocol", protocol)
            }
        }
    }

    private fun findMaxLevel(profiles: List<VideoProfile>, codec: String, defaultValue: Int): Int {
        return try {
            val profile = profiles.find { it.codec.equals(codec, ignoreCase = true) }
            profile?.maxLevel ?: defaultValue
        } catch (e: Exception) {
            defaultValue
        }
    }

    private fun getDeviceCapabilities(context: Context): DeviceCapabilities {
        val videoCodecs = mutableSetOf<String>()
        val audioCodecs = mutableSetOf<String>()
        val videoProfiles = mutableListOf<VideoProfile>()
        var supportsDolbyVision = false

        //添加ffmpeg支持的类型
        val codecList = MediaCodecList(MediaCodecList.REGULAR_CODECS)
        val codecListAll = MediaCodecList(MediaCodecList.ALL_CODECS)
        for (info in codecListAll.codecInfos) {
            if (info.isEncoder) continue
            
            for (type in info.supportedTypes) {
                try {
                    val caps = info.getCapabilitiesForType(type)

                    when {
                        type.equals("video/avc", ignoreCase = true) -> {
                            videoCodecs.add("h264")
                            val maxLevel = caps.profileLevels?.maxOfOrNull { mapAvcLevel(it.level) } ?: 41
                            videoProfiles.add(VideoProfile("h264", maxLevel))
                        }
                        type.equals("video/hevc", ignoreCase = true) -> {
                            videoCodecs.add("hevc")
                            videoCodecs.add("h265")
                        }
                        type.equals("video/dolby-vision", ignoreCase = true) -> {
                            // 检测到杜比视界硬解器：向服务器声明 DV 编码（dvh1/dvhe），
                            // 确保杜比视界片源直接串流不被服务器转码，
                            // 原始 DV 信号经硬解直通输出后，电视自行点亮 DV 标
                            videoCodecs.add("dvh1")
                            videoCodecs.add("dvhe")
                            videoCodecs.add("hevc")
                            videoCodecs.add("h265")
                            supportsDolbyVision = true
                        }
                        type.equals("video/av01", ignoreCase = true) -> videoCodecs.add("av1")
                        type.equals("video/x-vnd.on2.vp8", ignoreCase = true) -> videoCodecs.add("vp8")
                        type.equals("video/x-vnd.on2.vp9", ignoreCase = true) -> videoCodecs.add("vp9")
                        // type.equals("audio/mp4a-latm", ignoreCase = true) -> audioCodecs.add("aac")
//                        type.equals("audio/ac3", ignoreCase = true) -> audioCodecs.add("ac3")
//                        type.equals("audio/eac3", ignoreCase = true) -> audioCodecs.add("eac3")
                        // type.equals("audio/mpeg", ignoreCase = true) -> audioCodecs.add("mp3")
                        // type.equals("audio/flac", ignoreCase = true) -> audioCodecs.add("flac")
                        type.equals("audio/opus", ignoreCase = true) -> audioCodecs.add("opus")
                        type.equals("audio/vnd.dts", true) -> audioCodecs.add("dts")
                        type.equals("audio/vnd.dts.hd", true) -> {
                            audioCodecs.add("dts")
                            audioCodecs.add("dtshd")
                        }
//                        type.equals("audio/true-hd", true) -> audioCodecs.add("truehd")
                        // type.equals("audio/eac3-joc", true) -> audioCodecs.add("eac3")
                        type.equals("audio/ac4", true) -> audioCodecs.add("ac4")
                    }
                    audioCodecs.addAll(listOf("flac", "alac", "pcm_mulaw", "pcm_alaw", "mp3", "aac", "ac3", "eac3", "dca", "mlp", "truehd"))
                    // audioCodecs.addAll(listOf("truehd","mlp","dca","ac3","eac3","ape","alac"))

//                     audioCodecs.add("truehd")
                } catch (e: Exception) {
                    continue
                }
            }
        }

        val wm = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val (screenWidth, screenHeight) = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val metrics = wm.currentWindowMetrics
            val rect = metrics.bounds
            rect.width() to rect.height()
        } else {
            @Suppress("DEPRECATION")
            val display = wm.defaultDisplay
            val size = Point()
            @Suppress("DEPRECATION")
            display.getRealSize(size)
            size.x to size.y
        }

        val canHandle4K = videoCodecs.contains("hevc") || videoCodecs.contains("av1")
        val maxDecodeWidth = if (canHandle4K) maxOf(screenWidth, 3840) else screenWidth
        val maxDecodeHeight = if (canHandle4K) maxOf(screenHeight, 2160) else screenHeight

        return DeviceCapabilities(
            videoCodecs = videoCodecs.toList(),
            audioCodecs = audioCodecs.toList(),
            videoProfiles = videoProfiles,
            maxCanvasWidth = maxDecodeWidth,
            maxCanvasHeight = maxDecodeHeight,
            supportsDolbyVision = supportsDolbyVision
        )
    }

    private fun mapAvcLevel(androidLevel: Int): Int {
        return when (androidLevel) {
            MediaCodecInfo.CodecProfileLevel.AVCLevel1 -> 10
            MediaCodecInfo.CodecProfileLevel.AVCLevel11 -> 11
            MediaCodecInfo.CodecProfileLevel.AVCLevel12 -> 12
            MediaCodecInfo.CodecProfileLevel.AVCLevel13 -> 13
            MediaCodecInfo.CodecProfileLevel.AVCLevel2 -> 20
            MediaCodecInfo.CodecProfileLevel.AVCLevel21 -> 21
            MediaCodecInfo.CodecProfileLevel.AVCLevel22 -> 22
            MediaCodecInfo.CodecProfileLevel.AVCLevel3 -> 30
            MediaCodecInfo.CodecProfileLevel.AVCLevel31 -> 31
            MediaCodecInfo.CodecProfileLevel.AVCLevel32 -> 32
            MediaCodecInfo.CodecProfileLevel.AVCLevel4 -> 40
            MediaCodecInfo.CodecProfileLevel.AVCLevel41 -> 41
            MediaCodecInfo.CodecProfileLevel.AVCLevel42 -> 42
            MediaCodecInfo.CodecProfileLevel.AVCLevel5 -> 50
            MediaCodecInfo.CodecProfileLevel.AVCLevel51 -> 51
            MediaCodecInfo.CodecProfileLevel.AVCLevel52 -> 52
            MediaCodecInfo.CodecProfileLevel.AVCLevel6 -> 60
            MediaCodecInfo.CodecProfileLevel.AVCLevel61 -> 61
            MediaCodecInfo.CodecProfileLevel.AVCLevel62 -> 62
            else -> 41
        }
    }
}

// ==================== 数据类 ====================

data class VideoProfile(
    val codec: String,
    val maxLevel: Int,
    val profiles: List<String> = emptyList()
)

data class DeviceCapabilities(
    val videoCodecs: List<String>,
    val audioCodecs: List<String>,
    val videoProfiles: List<VideoProfile>,
    val maxCanvasWidth: Int = 3840,
    val maxCanvasHeight: Int = 2160,
    val supportsDolbyVision: Boolean = false
)
