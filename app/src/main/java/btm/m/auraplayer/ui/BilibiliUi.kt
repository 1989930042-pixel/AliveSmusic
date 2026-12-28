package btm.m.auraplayer.ui

import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import btm.m.auraplayer.AuraViewModel
import btm.m.auraplayer.data.CloudPlaylist
import btm.m.auraplayer.data.Song
import btm.m.auraplayer.data.bilibiliBvid
import btm.m.auraplayer.data.homeBannerTargetFor
import btm.m.auraplayer.data.isBilibili
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.symbol.ChevronForward
import top.yukonga.miuix.kmp.icon.symbol.ContactsCircle
import top.yukonga.miuix.kmp.symbol.toImageVector
import top.yukonga.miuix.kmp.theme.MiuixTheme

private fun formatBilibiliDuration(ms: Long): String {
    if (ms <= 0L) return ""
    val total = ms / 1000L
    val h = total / 3600L
    val m = (total % 3600L) / 60L
    val s = total % 60L
    return if (h > 0L) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s)
}

@Composable
private fun BilibiliAccountCard(
    model: AuraViewModel,
    onLogin: () -> Unit,
) {
    val account = model.bilibiliAccount
    val loggedIn = model.bilibiliLoggedIn
    val seamless = rememberSeamlessCardSource(
        cornerRadius = 22.5.dp,
        containerColor = MiuixTheme.colorScheme.surfaceContainer,
    )
    Box(Modifier.fillMaxWidth().then(seamless?.modifier ?: Modifier)) {
    SeamlessCard(
        Modifier.fillMaxWidth(),
        cornerRadius = 22.5.dp,
        insideMargin = PaddingValues(0.dp),
        onClick = { seamless.runClick { onLogin() } },
    ) {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                Modifier.size(54.dp).clip(CircleShape)
                    .background(MiuixTheme.colorScheme.surfaceContainerHigh),
                contentAlignment = Alignment.Center,
            ) {
                val avatar = account?.avatar.orEmpty()
                if (avatar.isNotBlank()) {
                    Artwork(avatar, Modifier.fillMaxSize(), circular = true)
                } else {
                    Image(
                        MiuixIcons.Symbol.ContactsCircle.toImageVector(),
                        contentDescription = null,
                        modifier = Modifier.size(28.dp),
                        colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
                    )
                }
            }
            Column(Modifier.padding(start = 14.dp).weight(1f)) {
                Text(
                    account?.nickname?.takeIf { it.isNotBlank() }
                        ?: tr("bilibili_login", "登录哔哩哔哩"),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    if (loggedIn) {
                        buildString {
                            append(tr("bilibili_logged_in", "已登录 · 收藏夹与原带字幕可用"))
                            account?.userId?.takeIf { it > 0L }?.let { append(" · $it") }
                        }
                    } else {
                        tr("bilibili_guest_hint", "未登录 · 热门与搜索可播，登录解锁收藏夹和字幕")
                    },
                    fontSize = 12.sp,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Image(
                MiuixIcons.Symbol.ChevronForward.toImageVector(),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                colorFilter = ColorFilter.tint(MiuixTheme.colorScheme.onSurfaceVariantSummary),
            )
        }
    }
    }
}

@Composable
private fun BilibiliFolderGrid(
    folders: List<CloudPlaylist>,
    onClick: (CloudPlaylist) -> Unit,
) {
    val columns = if (LocalAuraLayout.current.tablet) 3 else 2
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        folders.chunked(columns).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                row.forEach { folder ->
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onClick(folder) },
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Artwork(
                            folder.artwork,
                            Modifier.fillMaxWidth().aspectRatio(1f),
                            cornerRadius = 16.dp,
                            requestSizePx = PlaylistCoverRequestPx,
                        )
                        Text(
                            folder.name,
                            fontSize = 12.5.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            tr("bilibili_folder_count", "%d 个视频").format(folder.count),
                            fontSize = 11.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

@Composable
private fun BilibiliCreateFolderDialog(
    model: AuraViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var title by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    WindowDialog(
        show = true,
        title = tr("bilibili_new_folder", "新建收藏夹"),
        summary = tr("bilibili_new_folder_summary", "将在当前登录的 B 站账号中创建，B 站 App 与这里会同步显示"),
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        AuraTextField(
            value = title,
            onValueChange = { if (it.length <= 40) title = it },
            label = tr("bilibili_folder_name", "收藏夹名称"),
            singleLine = true,
            enabled = !busy,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ if (!busy) onDismiss() }, Modifier.weight(1f)) {
                Text(tr("cancel", "取消"))
            }
            GlassDialogButton(
                onClick = {
                    if (busy) return@GlassDialogButton
                    busy = true
                    scope.launch {
                        val result = model.createBilibiliFavoriteFolder(title)
                        busy = false
                        result.onSuccess { folder ->
                            Toast.makeText(
                                context,
                                tr("bilibili_folder_created", "已新建收藏夹「%s」").format(folder.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDismiss()
                        }.onFailure { error ->
                            Toast.makeText(context, model.bilibiliActionError(error), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = title.isNotBlank() && !busy,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (busy) tr("saving", "保存中…") else tr("save", "保存"))
            }
        }
    }
}

@Composable
private fun BilibiliImportFolderDialog(
    model: AuraViewModel,
    onDismiss: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var input by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    WindowDialog(
        show = true,
        title = tr("bilibili_import_folder", "导入收藏夹"),
        summary = tr(
            "bilibili_import_folder_summary",
            "支持 B 站收藏夹分享链接、收藏夹 ID，或直接粘贴 BV 号（多个用空格/换行分隔）；会在你的 B 站账号中新建收藏夹并导入其中视频",
        ),
        onDismissRequest = { if (!busy) onDismiss() },
    ) {
        AuraTextField(
            value = input,
            onValueChange = { if (it.length <= 8000) input = it },
            label = tr("bilibili_import_input", "收藏夹链接 / ID / BV 号"),
            enabled = !busy,
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp),
        )
        Row(Modifier.fillMaxWidth().padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassDialogButton({ if (!busy) onDismiss() }, Modifier.weight(1f)) {
                Text(tr("cancel", "取消"))
            }
            GlassDialogButton(
                onClick = {
                    if (busy) return@GlassDialogButton
                    busy = true
                    scope.launch {
                        val result = model.importBilibiliFavoriteFolder(input)
                        busy = false
                        result.onSuccess { imported ->
                            Toast.makeText(
                                context,
                                tr("bilibili_folder_imported", "已导入 %d 个视频到「%s」")
                                    .format(imported.added, imported.folder.name),
                                Toast.LENGTH_SHORT,
                            ).show()
                            onDismiss()
                        }.onFailure { error ->
                            Toast.makeText(context, model.bilibiliActionError(error), Toast.LENGTH_SHORT).show()
                        }
                    }
                },
                modifier = Modifier.weight(1f),
                enabled = input.isNotBlank() && !busy,
                colors = ButtonDefaults.buttonColorsPrimary(),
            ) {
                Text(if (busy) tr("importing", "导入中…") else tr("import", "导入"))
            }
        }
    }
}

@Composable
private fun BilibiliVideoCard(
    song: Song,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier.clip(RoundedCornerShape(16.dp)).clickable(onClick = onClick),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(14.dp))) {
            Artwork(
                song.artwork,
                Modifier.fillMaxSize(),
                cornerRadius = 14.dp,
                adaptIrregular = false,
            )
            val duration = formatBilibiliDuration(song.duration)
            if (duration.isNotBlank()) {
                Text(
                    duration,
                    Modifier.align(Alignment.BottomEnd)
                        .padding(6.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(Color.Black.copy(alpha = 0.62f))
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    color = Color.White,
                    fontSize = 11.sp,
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        Text(
            song.title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            song.artist,
            fontSize = 12.sp,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BilibiliPagesDialog(
    pages: List<Song>,
    onDismiss: () -> Unit,
    onPick: (Int) -> Unit,
) {
    WindowDialog(true, title = tr("bilibili_select_part", "选择分P"), onDismissRequest = onDismiss) {
        WheelLazyColumn(Modifier.fillMaxWidth().heightIn(max = 420.dp)) {
            items(pages.size, key = { pages[it].key.ifBlank { it.toString() } }) { index ->
                val page = pages[index]
                Preference(
                    title = page.title,
                    summary = formatBilibiliDuration(page.duration).takeIf { it.isNotBlank() },
                ) { onPick(index) }
            }
        }
        GlassDialogButton(onDismiss, Modifier.fillMaxWidth().padding(top = 12.dp)) {
            Text(tr("cancel", "取消"))
        }
    }
}

@Composable
private fun BilibiliFilterChip(label: String, selected: Boolean, onClick: () -> Unit) {
    val scheme = MiuixTheme.colorScheme
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = Modifier
            .clip(shape)
            .background(
                if (selected) scheme.primaryContainer.copy(alpha = 0.78f)
                else scheme.surfaceContainer.copy(alpha = 0.68f),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = 12.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) scheme.onPrimaryContainer else scheme.onSurfaceVariantSummary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
internal fun BilibiliHomePage(
    model: AuraViewModel,
    padding: PaddingValues,
    login: () -> Unit,
    immersiveTopPadding: androidx.compose.ui.unit.Dp = 0.dp,
    onOverpull: (Float) -> Unit = {},
) {
    val pageMargin = LocalAuraLayout.current.pageMargin
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    var pagesDialog by remember { mutableStateOf<List<Song>?>(null) }
    val listState = rememberLazyListState()
    val tnames = model.bilibiliHomeTnames
    val filter = model.bilibiliHomeFilter
    val hideHomeUserCard = model.settings.value.hidesHomeUserCard(homeBannerTargetFor("bilibili"))
    val allSongs = model.bilibiliHomeSongs
    val categories = remember(allSongs, tnames) {
        val counts = LinkedHashMap<String, Int>()
        allSongs.forEach { song ->
            val tname = tnames[song.bilibiliBvid].orEmpty().trim()
            if (tname.isNotEmpty()) counts[tname] = (counts[tname] ?: 0) + 1
        }
        counts.entries.sortedByDescending { it.value }.map { it.key }.take(12)
    }
    val visibleSongs = remember(allSongs, tnames, filter) {
        if (filter.isBlank()) allSongs else allSongs.filter { tnames[it.bilibiliBvid] == filter }
    }
    LaunchedEffect(Unit) {
        if (model.bilibiliHomeSongs.isEmpty()) model.refreshBilibiliHome()
    }
    LaunchedEffect(categories, filter) {
        if (filter.isNotBlank() && filter !in categories) model.selectBilibiliHomeFilter("")
    }
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshBilibiliHome(force = true)
            snapshotFlow { model.bilibiliHomeLoading }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    AuraPullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = pullState,
        contentPadding = padding,
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        WheelLazyColumn(
            modifier = pageContentModifier(),
            state = listState,
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            if (!hideHomeUserCard) item("bilibili_hot_header") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("bilibili_hot", "B站热门推荐"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            tr("bilibili_hot_subtitle", "按分区筛选热门视频，沉浸式封面自动静音播放视频"),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Text(
                        tr("refresh", "刷新"),
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .clickable { model.refreshBilibiliHome(force = true) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            if (categories.isNotEmpty()) {
                item("bilibili_hot_filters") {
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        contentPadding = PaddingValues(horizontal = 2.dp),
                    ) {
                        item("bili_filter_all") {
                            BilibiliFilterChip(tr("all", "全部"), filter.isBlank()) {
                                model.selectBilibiliHomeFilter("")
                            }
                        }
                        items(categories, key = { "bili_filter_$it" }) { category ->
                            BilibiliFilterChip(category, filter == category) {
                                model.selectBilibiliHomeFilter(if (filter == category) "" else category)
                            }
                        }
                    }
                }
            }
            if (allSongs.isEmpty()) {
                item("bilibili_home_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 24.dp), contentAlignment = Alignment.Center) {
                        CloudPagingFooter(model.bilibiliHomeLoading, model.bilibiliHomeFailed) {
                            model.refreshBilibiliHome(force = true)
                        }
                    }
                }
            } else if (visibleSongs.isEmpty()) {
                item("bilibili_filter_empty") {
                    Box(Modifier.fillMaxWidth().padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
                        if (model.bilibiliHomeHasMore) {
                            CloudPagingFooter(model.bilibiliHomeLoadingMore, false) { model.loadMoreBilibiliHome() }
                        } else {
                            Text(
                                tr("bilibili_filter_empty", "当前分区暂无更多视频，可切换其他分区"),
                                fontSize = 13.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                    }
                }
            } else {
                val rows = (visibleSongs.size + 1) / 2
                items(rows, key = { "bilibili_row_$it" }, contentType = { "bilibili_home_row" }) { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (column in 0..1) {
                            val index = row * 2 + column
                            val song = visibleSongs.getOrNull(index)
                            if (song == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                BilibiliVideoCard(
                                    song = song,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            val pages = model.bilibiliPagesFor(song)
                                            if (pages.size > 1) {
                                                pagesDialog = pages
                                            } else {
                                                model.playFromListTap(visibleSongs, index)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (model.bilibiliHomeHasMore) {
                    item("bilibili_home_more") {
                        CloudPagingFooter(
                            model.bilibiliHomeLoadingMore,
                            model.bilibiliHomeFailed && visibleSongs.isEmpty(),
                        ) { model.loadMoreBilibiliHome() }
                    }
                }
            }
        }
    }

    pagesDialog?.let { pages ->
        BilibiliPagesDialog(
            pages = pages,
            onDismiss = { pagesDialog = null },
            onPick = { index ->
                pagesDialog = null
                model.play(pages, index)
            },
        )
    }
}

@Composable
internal fun BilibiliHubPage(
    model: AuraViewModel,
    padding: PaddingValues,
    openPage: (String) -> Unit,
) {
    val pageMargin = LocalAuraLayout.current.pageMargin
    val scope = rememberCoroutineScope()
    val pullState = rememberPullToRefreshState()
    var isRefreshing by remember { mutableStateOf(false) }
    var pagesDialog by remember { mutableStateOf<List<Song>?>(null) }
    val listState = rememberLazyListState()
    val tab = model.bilibiliDiscoverTab
    val precious = tab == "precious"
    val songs = if (precious) model.bilibiliPreciousSongs else model.bilibiliRankingSongs
    val loading = if (precious) model.bilibiliPreciousLoading else model.bilibiliRankingLoading
    val failed = if (precious) model.bilibiliPreciousFailed else model.bilibiliRankingFailed
    val errorText = if (precious) model.bilibiliPreciousError else model.bilibiliRankingError

    LaunchedEffect(Unit) { model.refreshBilibiliDiscover() }
    LaunchedEffect(tab) {
        if (listState.firstVisibleItemIndex > 0) listState.scrollToItem(0)
    }
    LaunchedEffect(isRefreshing) {
        if (!isRefreshing) return@LaunchedEffect
        val start = System.currentTimeMillis()
        try {
            model.refreshBilibiliDiscover(force = true)
            snapshotFlow { if (precious) model.bilibiliPreciousLoading else model.bilibiliRankingLoading }.first { !it }
            val elapsed = System.currentTimeMillis() - start
            if (elapsed < 350L) delay(350L - elapsed)
        } finally {
            isRefreshing = false
        }
    }

    AuraPullToRefresh(
        isRefreshing = isRefreshing,
        onRefresh = { isRefreshing = true },
        modifier = Modifier.fillMaxSize(),
        pullToRefreshState = pullState,
        contentPadding = padding,
        topAppBarScrollBehavior = LocalPageScroll.current,
        color = MiuixTheme.colorScheme.primary,
        refreshTexts = listOf(
            tr("pull_to_refresh", "下拉刷新"),
            tr("release_to_refresh", "松开刷新"),
            tr("refreshing", "正在刷新…"),
            tr("refresh_completed", "刷新完成"),
        ),
    ) {
        WheelLazyColumn(
            modifier = pageContentModifier(),
            state = listState,
            contentPadding = PaddingValues(
                start = pageMargin,
                end = pageMargin,
                top = padding.calculateTopPadding() + 8.dp,
                bottom = padding.calculateBottomPadding() + 24.dp,
            ),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item("bilibili_discover_header") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("bilibili_discover_title", "B 站榜单"),
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            tr("bilibili_discover_subtitle", "全站排行榜与入站必刷，无需登录即可播放"),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Text(
                        tr("refresh", "刷新"),
                        fontSize = 13.sp,
                        color = MiuixTheme.colorScheme.primary,
                        modifier = Modifier.clip(RoundedCornerShape(10.dp))
                            .clickable { model.refreshBilibiliDiscover(force = true) }
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }
            }
            item("bilibili_discover_tabs") {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BilibiliFilterChip(tr("bilibili_ranking_all", "全站排行榜"), !precious) {
                        model.selectBilibiliDiscoverTab("ranking")
                    }
                    BilibiliFilterChip(tr("bilibili_precious", "入站必刷"), precious) {
                        model.selectBilibiliDiscoverTab("precious")
                    }
                    if (songs.isNotEmpty()) {
                        Text(
                            tr("bilibili_discover_count", "共 %d 个视频").format(songs.size),
                            fontSize = 12.sp,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.weight(1f),
                            textAlign = androidx.compose.ui.text.style.TextAlign.End,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            if (songs.isEmpty()) {
                item("bilibili_discover_empty") {
                    Column(
                        Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        when {
                            loading -> AuraRefreshIndicator(label = tr("loading", "正在加载…"))
                            failed -> {
                                if (errorText.isNotBlank()) Text(
                                    errorText,
                                    fontSize = 12.5.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                GlassDialogButton({ model.refreshBilibiliDiscover(force = true) }) {
                                    Text(tr("cloud_load_retry", "加载失败，点击重试"))
                                }
                            }
                            else -> {
                                Text(
                                    tr("bilibili_discover_empty", "暂无榜单内容，点击刷新重试"),
                                    fontSize = 13.sp,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                                GlassDialogButton({ model.refreshBilibiliDiscover(force = true) }) {
                                    Text(tr("refresh", "刷新"))
                                }
                            }
                        }
                    }
                }
            } else {
                val rows = (songs.size + 1) / 2
                items(rows, key = { "bilibili_discover_row_$tab$it" }, contentType = { "bilibili_discover_row" }) { row ->
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        for (column in 0..1) {
                            val index = row * 2 + column
                            val song = songs.getOrNull(index)
                            if (song == null) {
                                Spacer(Modifier.weight(1f))
                            } else {
                                BilibiliVideoCard(
                                    song = song,
                                    modifier = Modifier.weight(1f),
                                    onClick = {
                                        scope.launch {
                                            val pages = model.bilibiliPagesFor(song)
                                            if (pages.size > 1) {
                                                pagesDialog = pages
                                            } else {
                                                model.playFromListTap(songs, index)
                                            }
                                        }
                                    },
                                )
                            }
                        }
                    }
                }
                if (failed && errorText.isNotBlank()) {
                    item("bilibili_discover_failed") {
                        Column(
                            Modifier.fillMaxWidth().padding(vertical = 8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                errorText,
                                fontSize = 12.5.sp,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                            GlassDialogButton({ model.refreshBilibiliDiscover(force = true) }) {
                                Text(tr("cloud_load_retry", "加载失败，点击重试"))
                            }
                        }
                    }
                }
            }
        }
    }

    pagesDialog?.let { pages ->
        BilibiliPagesDialog(
            pages = pages,
            onDismiss = { pagesDialog = null },
            onPick = { index ->
                pagesDialog = null
                model.play(pages, index)
            },
        )
    }
}

@Composable
internal fun BilibiliLoginPage(
    model: AuraViewModel,
    padding: PaddingValues,
    open: (String) -> Unit = {},
) {
    LaunchedEffect(Unit) {
        if (!model.bilibiliLoggedIn) model.startBilibiliLogin()
    }
    DisposableEffect(Unit) {
        onDispose { model.cancelBilibiliLogin() }
    }
    WheelLazyColumn(
        pageContentModifier(),
        contentPadding = padding,
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item("bilibili_login_entry") {
            BilibiliAccountCard(model) {}
        }
        item("bilibili_home_user_card_pref") {
            Group(tr("home_settings", "首页")) {
                HideHomeUserCardPreference(model, homeBannerTargetFor("bilibili"))
            }
        }
        if (model.bilibiliLoggedIn) {
            item("bilibili_login_account") {
                Group(tr("bilibili_account", "Bilibili 账号")) {
                    Preference(tr("bilibili_relogin", "重新扫码登录")) {
                        model.logoutBilibili()
                        model.startBilibiliLogin()
                    }
                    Preference(tr("logout", "退出登录")) { model.logoutBilibili() }
                }
            }
        } else {
            item("bilibili_login_panel") {
                SeamlessCard(Modifier.fillMaxWidth(), cornerRadius = 22.5.dp, insideMargin = PaddingValues(20.dp)) {
                    Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                        if (model.bilibiliQrUrl.isNotBlank()) {
                            LoginQrImage(base64 = "", url = model.bilibiliQrUrl)
                            Spacer(Modifier.height(12.dp))
                        } else {
                            AuraRefreshIndicator(
                                model.bilibiliLoginMessage.ifBlank { tr("bilibili_qr_loading", "正在获取二维码…") },
                                Modifier.padding(vertical = 28.dp),
                            )
                        }
                        if (model.bilibiliLoginMessage.isNotBlank()) {
                            Text(
                                model.bilibiliLoginMessage,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                fontSize = 13.sp,
                            )
                        }
                        if (model.bilibiliLoginMessage.contains(tr("bilibili_qr_expired", "二维码已过期")) ||
                            model.bilibiliLoginMessage.contains("失败")) {
                            GlassDialogButton(
                                { model.startBilibiliLogin() },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text(tr("retry", "重新获取")) }
                        } else if (model.bilibiliQrUrl.isNotBlank()) {
                            GlassDialogButton(
                                { model.startBilibiliLogin() },
                                Modifier.padding(top = 12.dp).fillMaxWidth(),
                            ) { Text(tr("refresh_qr", "刷新二维码")) }
                        }
                    }
                }
            }
            item("bilibili_login_tips") {
                Group(tr("bilibili_login_tips_title", "登录后可用")) {
                    Preference(
                        tr("bilibili_login_feature_fav", "收藏夹同步"),
                        tr("bilibili_login_feature_fav_summary", "在收藏页浏览你的 B 站收藏夹"),
                    ) { model.startBilibiliLogin() }
                    Preference(
                        tr("bilibili_login_feature_lyrics", "原带字幕 / AI 字幕"),
                        tr("bilibili_login_feature_lyrics_summary", "优先使用视频原带中文字幕，AI 字幕兜底；无字幕保持纯音乐播放"),
                    ) { model.startBilibiliLogin() }
                    Preference(
                        tr("bilibili_login_feature_cover", "沉浸式视频封面"),
                        tr("bilibili_login_feature_cover_summary", "沉浸式封面静音循环播放视频，并跟随播放/暂停/拖动同步"),
                    ) { model.startBilibiliLogin() }
                }
            }
        }
    }
}
