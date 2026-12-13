package com.xxxx.emby_tv.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.tv.material3.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.heightIn
import com.xxxx.emby_tv.data.model.BaseItemDto
import com.xxxx.emby_tv.data.model.PersonInfo
import androidx.compose.ui.res.stringResource
import com.xxxx.emby_tv.R
import androidx.compose.ui.layout.ContentScale
import coil3.compose.AsyncImage
import com.xxxx.emby_tv.ui.components.BuildItem
import com.xxxx.emby_tv.Utils
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import coil3.compose.SubcomposeAsyncImage
import com.xxxx.emby_tv.data.repository.EmbyRepository
import com.xxxx.emby_tv.ui.viewmodel.DetailViewModel
import com.xxxx.emby_tv.util.ErrorHandler
import kotlinx.coroutines.delay

@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
fun MediaDetailScreen(
    seriesId: String,
    detailViewModel: DetailViewModel,
    onNavigateToSeries: (String) -> Unit,
    onNavigateToPlayer: (BaseItemDto) -> Unit,
) {
    val context = LocalContext.current
    val repository = remember { EmbyRepository.getInstance(context) }
    val serverUrl = repository.serverUrl ?: ""
    
    val mediaInfo = detailViewModel.mediaInfo
    val playButtonFocusRequester = remember { FocusRequester() }
    // DSH-FIX: 选集区间 tag 点击后需要滚动网格，用组合作用域启动协程
    val coroutineScope = rememberCoroutineScope()

    // Series Data State
    var seasons by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var episodes by remember { mutableStateOf<List<BaseItemDto>?>(null) }
    var resume by remember { mutableStateOf<BaseItemDto?>(null) }
    var isLoadingSeriesData by remember { mutableStateOf(false) }

    LaunchedEffect(seriesId) {
        detailViewModel.loadMediaInfo(seriesId)
    }

    LaunchedEffect(mediaInfo) {
        seasons = null
        episodes = null
        resume = null
        if (mediaInfo != null && mediaInfo.isSeries&&!isLoadingSeriesData) {
            isLoadingSeriesData = true
            try {
                val seasonsList = detailViewModel.getSeasonList(seriesId)
                val episodesList = detailViewModel.getSeriesList(seriesId)
                val x = detailViewModel.getResumeItem(seriesId)

                seasons = seasonsList
                episodes = episodesList
                resume = x
            } catch (e: Exception) {
                ErrorHandler.logError("MediaDetailScreen", "加载数据失败", e)
            } finally {
                isLoadingSeriesData = false
            }
        }
    }

    // Default focus logic
    LaunchedEffect(mediaInfo, isLoadingSeriesData) {
        if (mediaInfo != null && !isLoadingSeriesData) {
            delay(200)
            try {
                playButtonFocusRequester.requestFocus()
            } catch (e: Exception) {
                // Ignore if not attached
            }
        }
    }

    if (mediaInfo == null) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Color.White)
        }
    } else {
        // Construct Backdrop URL
        val backdropTags = mediaInfo.backdropImageTags
        val parentBackdropTags = mediaInfo.parentBackdropImageTags
        val parentBackdropItemId = mediaInfo.parentBackdropItemId

        var finalBackdropUrl = ""
        if (!backdropTags.isNullOrEmpty()) {
            finalBackdropUrl =
                "$serverUrl/emby/Items/${mediaInfo.id}/Images/Backdrop?maxWidth=1920&tag=${backdropTags[0]}&quality=80"
        } else if (!parentBackdropTags.isNullOrEmpty() && parentBackdropItemId != null) {
            finalBackdropUrl =
                "$serverUrl/emby/Items/$parentBackdropItemId/Images/Backdrop?maxWidth=1920&tag=${parentBackdropTags[0]}&quality=80"
        }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black)
        ) {
            // 1. Backdrop Layer
            if (finalBackdropUrl.isNotEmpty()) {
                SubcomposeAsyncImage(
                    model = finalBackdropUrl,
                    contentDescription = null,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                    alpha = 0.6f
                )
            }

            // 2. Gradient Overlay (Scrim)
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                Color.Transparent,
                                Color.Black.copy(alpha = 0.6f),
                                Color.Black.copy(alpha = 0.9f),
                                Color.Black
                            )
                        )
                    )
            )

            // 3. Main Scrollable Content
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 24.dp)
            ) {
                // Header Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(32.dp)
                ) {
                    // Poster
                    Box(
                        modifier = Modifier
                            .width(180.dp)
                            .aspectRatio(
                                mediaInfo.primaryImageAspectRatio?.toFloat()
                                    ?: 0.67f
                            )
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        val imageUrl = Utils.getImageUrl(serverUrl, mediaInfo, false)
                        if (imageUrl.isNotEmpty()) {
                            AsyncImage(
                                model = imageUrl,
                                contentDescription = mediaInfo.name,
                                modifier = Modifier.fillMaxSize(),
                                contentScale = ContentScale.Crop
                            )
                        }
                    }

                    // Info Column
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        Text(
                            text = mediaInfo.name ?: "",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )

                        // Meta Pills Row
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val year = mediaInfo.productionYear?.toString()
                            if (!year.isNullOrEmpty()) MetaPill(year)

                            val runtimeTicks = mediaInfo.runTimeTicks
                            if (runtimeTicks != null) {
                                val runtime = Utils.formatRuntimeFromTicks(runtimeTicks)
                                if (runtime.isNotEmpty()) MetaPill(runtime)
                            }

                            val officialRating = mediaInfo.officialRating
                            if (!officialRating.isNullOrEmpty()) MetaPill(officialRating)

                            val communityRating = mediaInfo.communityRating?.toString()
                            if (!communityRating.isNullOrEmpty()) MetaPill("★ $communityRating")

                            val type = mediaInfo.type
                            if (!type.isNullOrEmpty()) MetaPill(type)
                        }

                        // Play Button
                        Button(
                            onClick = {
                                if (mediaInfo.isSeries) {
                                    val currentResume = resume
                                    if (currentResume != null) {
                                        onNavigateToPlayer(currentResume)
                                    } else if (!seasons.isNullOrEmpty() && !episodes.isNullOrEmpty()) {
                                        onNavigateToPlayer(episodes!!.first())
                                    }
                                } else {
                                    onNavigateToPlayer(mediaInfo)
                                }
                            },
                            modifier = Modifier
                                .focusRequester(playButtonFocusRequester)
                                .padding(top = 8.dp),
                            colors = ButtonDefaults.colors(
                                focusedContainerColor = MaterialTheme.colorScheme.secondary,
                                focusedContentColor = MaterialTheme.colorScheme.onSecondary
                            )
                        ) {
                            val isResume =
                                resume != null || ((mediaInfo.userData?.playbackPositionTicks
                                    ?: 0L) > 0)

                            Text(
                                text = if (isResume) stringResource(R.string.resume) else stringResource(
                                    R.string.play
                                ),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold
                                )
                            )
                        }
                        if (resume != null) Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(3.dp)
                                .background(Color.Gray.copy(alpha = 0.3f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = resume?.playbackProgress ?: 0f)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                        }
                        if (((mediaInfo.userData?.playbackPositionTicks
                                ?: 0L) > 0)
                        ) Box(
                            modifier = Modifier
                                .width(150.dp)
                                .height(3.dp)
                                .background(Color.Gray.copy(alpha = 0.3f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxHeight()
                                    .fillMaxWidth(fraction = mediaInfo.playbackProgress)
                                    .background(MaterialTheme.colorScheme.secondary)
                            )
                        }
                        if (resume != null) Text(
                            text = "S${resume?.parentIndexNumber}:E${resume?.indexNumber} ${resume?.name}",
                            color = MaterialTheme.colorScheme.onSecondary
                        )

                        // Overview
                        mediaInfo.overview?.let { overview ->
                            Text(
                                text = overview,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    color = Color.White.copy(alpha = 0.9f),
                                    lineHeight = TextUnit(
                                        1.5f,
                                        TextUnitType.Em
                                    )
                                ),
                                maxLines = 6,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(32.dp))

                // Seasons & Episodes Section
                if (mediaInfo.isSeries && !seasons.isNullOrEmpty()) {
                    val noEpisodesText = stringResource(R.string.no_episodes_found)
                    Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                        seasons?.forEach { season ->
                            val seasonName = season.name ?: ""
                            val seasonEpisodes = episodes?.filter { it.seasonName == seasonName } ?: emptyList()

                            // Season 标题 (普通 Text)
                            Text(
                                text = seasonName,
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White
                                )
                            )

                            // 该季的剧集 LazyRow
                            if (seasonEpisodes.isNotEmpty()) {
                                val maxLength = 220.dp
                                val aspectRatios =
                                    seasonEpisodes.mapNotNull { it.primaryImageAspectRatio?.toFloat() }
                                val maxAspectRatio = aspectRatios.maxOrNull() ?: 1.77f

                                val imgWidth = if (maxAspectRatio >= 1f) {
                                    maxLength
                                } else {
                                    (maxLength.value * maxAspectRatio).dp
                                }

                                // DSH-FIX: 集数很多（如 200 集）时横向 LazyRow 要一集集翻，
                                // 改为自适应列数的纵向网格，一屏能看十几集，翻页少得多。
                                // 再叠加一排分段 tag（≤100 集按 20 集一段，更长的按 40/50 集一段），
                                // 点 tag 直接滚到对应区间开头，200 集的话点一下就到位。
                                val chunkSize = remember(seasonEpisodes.size) {
                                    episodeChunkSize(seasonEpisodes.size)
                                }
                                val gridState = rememberLazyGridState()

                                // 诊断：确认分区 tag 到底有没有被算出来（排查"看不到 tag"用）
                                LaunchedEffect(seasonName, seasonEpisodes.size) {
                                    android.util.Log.i(
                                        "DSH_CHUNK",
                                        "季节=$seasonName 集数=${seasonEpisodes.size} " +
                                            "分段=$chunkSize 段数=" +
                                            ((seasonEpisodes.size + chunkSize - 1) / chunkSize)
                                    )
                                }

                                if (seasonEpisodes.size > chunkSize) {
                                    val chunkCount =
                                        (seasonEpisodes.size + chunkSize - 1) / chunkSize
                                    LazyRow(
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                        contentPadding = PaddingValues(horizontal = 32.dp)
                                    ) {
                                        items(chunkCount) { c ->
                                            val from = c * chunkSize + 1
                                            val to = minOf(seasonEpisodes.size, (c + 1) * chunkSize)
                                            EpisodeRangeChip(
                                                label = "$from-$to",
                                                onClick = {
                                                    coroutineScope.launch {
                                                        gridState.scrollToItem(from - 1)
                                                    }
                                                }
                                            )
                                        }
                                    }
                                }

                                LazyVerticalGrid(
                                    columns = GridCells.Adaptive(minSize = 260.dp),
                                    state = gridState,
                                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(16.dp),
                                    contentPadding = PaddingValues(horizontal = 32.dp, vertical = 8.dp),
                                    // 放在外层 verticalScroll 里时高度不受限，必须给固定高度并可内部滚动
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(max = 620.dp)
                                ) {
                                    items(seasonEpisodes.size, key = { idx ->
                                        seasonEpisodes[idx].id ?: seasonEpisodes[idx].hashCode()
                                    }) { idx ->
                                        val episode = seasonEpisodes[idx]
                                        BuildItem(
                                            item = episode,
                                            imgWidth = imgWidth,
                                            aspectRatio = maxAspectRatio,
                                            modifier = Modifier,
                                            isMyLibrary = false,
                                            isShowOverview = true,
                                            serverUrl = serverUrl,
                                            onItemClick = { onNavigateToPlayer(episode) }
                                        )
                                    }
                                }
                            } else {
                                Text(text = noEpisodesText, color = Color.Gray)
                            }
                        }
                    }
                    Spacer(modifier = Modifier.height(32.dp))
                }

                // People List (Below Episodes)
                mediaInfo.people?.takeIf { it.isNotEmpty() }?.let { people ->
                    if (people.isNotEmpty()) {
                        Text(
                            text = stringResource(R.string.cast),
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold
                            ),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(bottom = 16.dp)
                        )

                        val castMaxLength = 160.dp
                        val maxAspectRatio = 0.66f

                        val castImgWidth = if (maxAspectRatio >= 1f) {
                            castMaxLength
                        } else {
                            (castMaxLength.value * maxAspectRatio).dp
                        }

                        LazyRow(
                            contentPadding = PaddingValues(24.dp),
                            horizontalArrangement = Arrangement.spacedBy(22.dp),
                        ) {
                            items(people, key = { it.id ?: it.hashCode() }) { person ->
                                PersonCard(
                                    person = person,
                                    imgWidth = castImgWidth,
                                    aspectRatio = maxAspectRatio,
                                    serverUrl = serverUrl
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(32.dp))
                    }
                }

                // Details Box (Bottom)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color.Black.copy(alpha = 0.5f), RoundedCornerShape(12.dp))
                        .border(1.dp, Color.White.copy(alpha = 0.15f), RoundedCornerShape(12.dp))
                        .padding(20.dp)
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = stringResource(R.string.details),
                            style = MaterialTheme.typography.titleMedium.copy(
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        )

                        // Meta Rows
                        MetaRow(
                            stringResource(R.string.genres),
                            mediaInfo.genres?.joinToString(", ") ?: ""
                        )

                        val studios =
                            mediaInfo.studios?.mapNotNull { it.name }?.joinToString(", ")
                        MetaRow(stringResource(R.string.studios), studios ?: "")

                        MetaRow(
                            stringResource(R.string.premiere),
                            Utils.formatDate(mediaInfo.premiereDate)
                        )
                        MetaRow(
                            stringResource(R.string.end),
                            Utils.formatDate(mediaInfo.dateCreated)
                        )
                        MetaRow(
                            stringResource(R.string.status),
                            mediaInfo.status ?: ""
                        )
                        MetaRow(
                            stringResource(R.string.tagline),
                            mediaInfo.taglines?.joinToString(", ") ?: ""
                        )

                        val providerIds = mediaInfo.providerIds
                        val providersStr =
                            providerIds?.entries?.joinToString(" · ") { "${it.key}: ${it.value}" }
                        MetaRow(stringResource(R.string.provider_ids), providersStr ?: "")

                        MetaRow(stringResource(R.string.path), mediaInfo.path ?: "")

                        if (mediaInfo.isSeries) {
                            val seasonCount = seasons?.size ?: 0
                            val episodeCount = episodes?.size ?: 0
                            MetaRow(
                                stringResource(R.string.counts),
                                "$seasonCount ${stringResource(R.string.seasons)} · $episodeCount ${
                                    stringResource(R.string.episodes)
                                }"
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(48.dp))
            }
        }
    }
}

@Composable
fun MetaPill(text: String) {
    Box(
        modifier = Modifier
            .background(Color.White.copy(alpha = 0.15f), RoundedCornerShape(50))
            .border(1.dp, Color.White.copy(alpha = 0.1f), RoundedCornerShape(50))
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium.copy(color = Color.White),
        )
    }
}

@Composable
fun MetaRow(label: String, value: String) {
    if (value.isNotEmpty()) {
        Surface(
            onClick = {},
            enabled = true,
            shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(8.dp)),
            colors = ClickableSurfaceDefaults.colors(
                focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.3f),
                containerColor = Color.Transparent,
                contentColor = Color.White
            ),
            scale = ClickableSurfaceDefaults.scale(
                focusedScale = 1.02f
            ),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                Text(
                    text = label,
                    modifier = Modifier.width(140.dp),
                    style = MaterialTheme.typography.bodyMedium.copy(
                        color = Color.White.copy(alpha = 0.7f)
                    )
                )
                Text(
                    text = value,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodyMedium.copy(color = Color.White)
                )
            }
        }
    }
}

@Composable
fun PersonCard(
    person: PersonInfo,
    imgWidth: Dp,
    aspectRatio: Float,
    serverUrl: String,
) {

    Surface(
        onClick = {},
        shape = ClickableSurfaceDefaults.shape(shape = RoundedCornerShape(12.dp)),
        border = ClickableSurfaceDefaults.border(
            focusedBorder = Border(
                BorderStroke(
                    2.dp,
                    MaterialTheme.colorScheme.onSurface
                )
            )
        ),
        scale = ClickableSurfaceDefaults
            .scale(focusedScale = 1.1f),
        colors = ClickableSurfaceDefaults.colors(
            containerColor = Color.Black.copy(alpha = 0.2f),
            focusedContainerColor = MaterialTheme.colorScheme.primary,
            contentColor = MaterialTheme.colorScheme.onSurface,
            pressedContentColor = MaterialTheme.colorScheme.surface,
            focusedContentColor = MaterialTheme.colorScheme.onPrimary
        ),
        modifier = Modifier.width(imgWidth)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(aspectRatio)
                    .background(
                        Color(0xFF2D2D2D),
                        RoundedCornerShape(topStart = 12.dp, topEnd = 12.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                val imageUrl = if (person.primaryImageTag != null) {
                    "$serverUrl/emby/Items/${person.id}/Images/Primary?maxWidth=300&tag=${person.primaryImageTag}&quality=80"
                } else null

                if (imageUrl != null) {
                    AsyncImage(
                        model = imageUrl,
                        contentDescription = person.name,
                        modifier = Modifier.fillMaxSize(),
                        contentScale = ContentScale.Crop
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.Person,
                        contentDescription = null,
                        tint = Color.Gray.copy(alpha = 0.5f),
                        modifier = Modifier.size(40.dp)
                    )
                }
            }

            Text(
                text = person.name ?: "",
                style = MaterialTheme.typography.bodySmall.copy(
                    fontWeight = FontWeight.Bold
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp, start = 4.dp, end = 4.dp)
            )

            Text(
                text = person.role ?: "",
                style = MaterialTheme.typography.bodySmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 4.dp, end = 4.dp, bottom = 8.dp)
            )
        }
    }
}

/** 选集分段大小：100 集以内每 20 集一段，更长时按 40/50 集递进，避免 tag 太多 */
fun episodeChunkSize(total: Int): Int = when {
    total <= 100 -> 20
    total <= 300 -> 40
    total <= 600 -> 50
    else -> 100
}

/** 选集区间跳转 tag */
@OptIn(ExperimentalTvMaterial3Api::class)
@Composable
private fun EpisodeRangeChip(label: String, onClick: () -> Unit) {
    // 用最朴素的 Box + clickable，避免 TV Surface 在部分主题下高度被压成 0 导致"看不见"
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(Color.White.copy(alpha = 0.12f))
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = Color.White
        )
    }
}
