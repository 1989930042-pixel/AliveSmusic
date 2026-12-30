package btm.m.auraplayer.data

import androidx.compose.runtime.*
import kotlinx.coroutines.Job

data class CloudPage<T>(val items: List<T>, val nextOffset: Int, val hasMore: Boolean, val total: Int? = null)

internal const val NETEASE_CLOUD_DRIVE_SOURCE = "netease_cloud_drive"

/** 云歌单分页方向与页大小：默认倒序时从歌单末尾按页向前取，再按展示顺序追加到末尾。 */
internal object CloudPlaylistPaging {
    fun pageSize(provider: String): Int = when (provider) {
        PROVIDER_KUGOU -> 50
        PROVIDER_BILIBILI -> 40
        PROVIDER_SODA -> 200
        PROVIDER_BODIAN -> 30
        PROVIDER_KUWO -> 30
        else -> 100
    }

    /** 倒序分页首屏起点取最后一个整页边界；QQ 自定义单页接口固定从 0 取整表。 */
    fun initialOffset(total: Int, provider: String, reversed: Boolean, singlePage: Boolean = false): Int {
        if (!reversed || singlePage || total <= 0) return 0
        val size = pageSize(provider)
        return ((total - 1) / size) * size
    }

    fun nextReverseOffset(currentOffset: Int, provider: String): Int =
        if (currentOffset <= 0) 0 else (currentOffset - pageSize(provider)).coerceAtLeast(0)

    /**
     * 倒序分页是否还有更早的页：只要本页起始 offset 仍大于 0，即使下一页 offset 是 0，
     * 也还必须再取一次 offset=0 的首屏页。不能用 nextOffset > 0 判断，否则 101~200 首歌单会漏掉前 100 首。
     */
    fun reverseHasMore(fetchedOffset: Int): Boolean = fetchedOffset > 0

    /** 收藏/取消收藏会改变服务端所有后续条目的下标，剩余分页 offset 需同步平移。 */
    fun shiftedOffset(offset: Int, hasMore: Boolean, delta: Int): Int =
        if (!hasMore) offset else (offset + delta).coerceAtLeast(0)

    fun <T> pageItemsForDisplay(items: List<T>, reversedPaging: Boolean): List<T> =
        if (reversedPaging) items.asReversed() else items

    /**
     * 把新页按展示顺序追加到已有列表末尾：单趟去重、单次分配合并表，避免每页多次构建 HashSet/中间 List
     * 以及 Main 线程整表拷贝。返回 (本页新增项, 合并后的列表)。
     */
    fun <T> appendPage(
        existing: List<T>,
        incoming: List<T>,
        keyOf: (T) -> String,
    ): Pair<List<T>, List<T>> {
        val seen = HashSet<String>(existing.size + incoming.size)
        for (item in existing) seen.add(keyOf(item))
        val added = ArrayList<T>(incoming.size)
        for (item in incoming) {
            if (seen.add(keyOf(item))) added.add(item)
        }
        if (added.isEmpty()) return emptyList<T>() to existing
        val merged = ArrayList<T>(existing.size + added.size)
        merged.addAll(existing)
        merged.addAll(added)
        return added to merged
    }
}

/** Shared by the visible collection and its playback queue, including after the page is closed. */
class CloudPlaylistContent(playlist: CloudPlaylist, val source: String = "playlist", val remoteId: String = "") {
    /** 歌单元信息；收藏/取消收藏后同步 count，避免再进页面时因计数不一致被当成过期缓存扔掉。 */
    var playlist: CloudPlaylist = playlist
        internal set
    var songs by mutableStateOf<List<Song>>(emptyList()); internal set
    var loading by mutableStateOf(false); internal set
    var failed by mutableStateOf(false); internal set
    var hasMore by mutableStateOf(true); internal set
    var total by mutableIntStateOf(playlist.count); internal set
    var catalog by mutableStateOf<CatalogInfo?>(null); internal set
    var albums by mutableStateOf<List<CatalogAlbum>>(emptyList()); internal set
    var albumsLoading by mutableStateOf(false); internal set
    var albumsFailed by mutableStateOf(false); internal set
    var albumsHasMore by mutableStateOf(true); internal set
    internal var albumsOffset = 0
    internal var albumsJob: Job? = null
    internal var albumTracksJob: Job? = null
    internal var offset = 0
    /** 首屏分页方向是否已经按当前歌单排序设置初始化。 */
    internal var pagingPrepared = false
    /** true 时 songs 按「官方顺序倒序」存储，分页从歌单尾部往前取页并继续追加到列表末尾。 */
    var reversedPaging by mutableStateOf(false); internal set
    /** 歌单元数据没有给出总数时，先探测总数再决定尾部起点，避免首屏锁成正序后逐页 prepend。 */
    internal var awaitingReverseProbe = false
    /** 打开时排序设置希望使用默认倒序；探测到总数后据此初始化分页方向。 */
    internal var reversePagingWanted = false
    /** 接口无法获知总数时的兜底：正序分页并关闭展示层反转，保证只追加、不重排。 */
    var forwardPagingFallback by mutableStateOf(false); internal set
    internal var loadedAt = 0L
    internal var job: Job? = null
    /** 转场期间预取的首屏页与预取任务；不参与 Compose 状态，落地后由首屏加载直接消费。 */
    internal var prefetchJob: Job? = null
    internal var prefetchedPage: CloudPage<Song>? = null
}

/** 供封面解析使用的歌曲快照；[reversedPaging] 标明 songs 是否已按倒序分页方向存储。 */
data class PlaylistCoverTracks(
    val songs: List<Song>,
    val reversedPaging: Boolean = false,
    val forwardOnly: Boolean = false,
)

/** 歌单分页方向计划：所有音源共用同一套默认倒序尾部起点规则。 */
internal data class CloudPagingPlan(
    val reversedPaging: Boolean,
    val offset: Int,
)

internal fun playlistPagingPlan(
    wantReverse: Boolean,
    provider: String,
    total: Int,
    singlePage: Boolean = false,
): CloudPagingPlan {
    val reversed = wantReverse && (singlePage || total > 0)
    return CloudPagingPlan(
        reversedPaging = reversed,
        offset = if (reversed) {
            CloudPlaylistPaging.initialOffset(total, provider, reversed = true, singlePage = singlePage)
        } else 0,
    )
}

data class CatalogAlbum(
    val id: Long,
    val title: String,
    val artwork: String,
    val artistId: Long,
    val artist: String,
    val published: Long = 0,
    val count: Int = 0,
    val type: String = "",
    val subType: String = "",
    val tracks: List<Song> = emptyList(),
    val provider: String = "",
    val remoteId: String = "",
)
data class CatalogInfo(val artistId: Long = 0, val artist: String = "", val published: Long = 0,
                       val company: String = "", val description: String = "", val albums: List<CatalogAlbum> = emptyList(),
                       val artistAliases: List<String> = emptyList(), val artistIdentity: String = "",
                       val artistSongCount: Int = 0, val artistAlbumCount: Int = 0)
data class CloudCatalogPage(val title: String, val artwork: String, val page: CloudPage<Song>, val info: CatalogInfo? = null)

/** Each detail route retains its own content and scroll composition while another route covers it. */
class CollectionDestination(val id: Long, initial: MusicCollection, initialCloud: CloudPlaylistContent?) {
    var collection by mutableStateOf(initial); internal set
    var cloud by mutableStateOf(initialCloud); internal set
}
