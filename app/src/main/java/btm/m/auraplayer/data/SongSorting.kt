package btm.m.auraplayer.data

import java.text.Collator

enum class SongSort(val key: String) {
    DEFAULT("default"), TITLE_ASC("title_asc"), TITLE_DESC("title_desc"), ARTIST("artist"), ALBUM("album"),
    YEAR("year"), DATE_ADDED("date_added"), DATE_MODIFIED("date_modified"), COMPOSER("composer"), ALBUM_ARTIST("album_artist"), DURATION("duration");

    fun apply(songs: List<Song>): List<Song> {
        val collator = Collator.getInstance()
        val titles = Comparator<Song> { a, b -> collator.compare(a.title, b.title) }
        val order = when (this) {
            DEFAULT, TITLE_ASC -> titles
            TITLE_DESC -> titles.reversed()
            ARTIST -> Comparator { a, b -> collator.compare(a.artist, b.artist) }
            ALBUM -> Comparator { a, b -> collator.compare(a.album, b.album) }
            COMPOSER -> Comparator { a, b -> collator.compare(a.composer, b.composer) }
            ALBUM_ARTIST -> Comparator { a, b -> collator.compare(a.albumArtist, b.albumArtist) }
            YEAR -> compareByDescending { it.year }
            DATE_ADDED -> compareByDescending { it.added }
            DATE_MODIFIED -> compareByDescending { it.modified }
            DURATION -> compareByDescending { it.duration }
        }
        return songs.sortedWith(order.then(titles).thenBy { it.key })
    }
    fun applyToPlaylist(songs: List<Song>): List<Song> = if (this == DEFAULT) songs else apply(songs)

    companion object { fun fromKey(key: String) = entries.firstOrNull { it.key == key } ?: DEFAULT }
}
/** 歌单详情最终展示顺序：倒序分页存储的歌曲先还原为官方正序，再排序并应用正/倒序开关。 */
fun playlistDisplayTracks(
    raw: List<Song>,
    sort: SongSort,
    reversed: Boolean,
    reversedPaging: Boolean,
): List<Song> {
    // 默认排序就是原顺序的正/反序，直接用零拷贝视图，避免每次分页追加都对整张歌单做全表反转复制。
    if (sort == SongSort.DEFAULT) {
        return when {
            reversedPaging && reversed -> raw
            reversedPaging && !reversed -> raw.asReversed()
            !reversedPaging && reversed -> raw.asReversed()
            else -> raw
        }
    }
    val base = if (reversedPaging) raw.asReversed() else raw
    val sorted = sort.applyToPlaylist(base)
    return if (reversed) sorted.asReversed() else sorted
}
