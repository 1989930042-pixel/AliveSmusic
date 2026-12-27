// SPDX-License-Identifier: GPL-3.0-or-later
// Home data ordering ported from Retro Music Repository, LastAddedRepository and TopPlayedRepository.
package btm.m.auraplayer.data

/** All section membership comes from the visible MediaStore library and actual playback history. */
data class HomeLibrary(
    val history: List<Song> = emptyList(),
    val added: List<Song> = emptyList(),
    val mostPlayed: List<Song> = emptyList(),
    val favorites: List<Song> = emptyList(),
    val suggestionPool: List<Song> = emptyList(),
    val topArtists: List<MusicCollection> = emptyList(),
    val topAlbums: List<MusicCollection> = emptyList(),
    val recentArtists: List<MusicCollection> = emptyList(),
    val recentAlbums: List<MusicCollection> = emptyList(),
) {
    companion object {
        fun from(songs: List<Song>, favorites: Set<String>, lastPlayed: Map<String, Long>,
                 counts: Map<String, Int>, addedCutoffSeconds: Long, playedCutoffMillis: Long): HomeLibrary {
            val recentRanked = ArrayList<Pair<Song, Long>>()
            val addedRanked = ArrayList<Pair<Song, Long>>()
            val mostRanked = ArrayList<Pair<Song, Int>>()
            val favoriteSongs = ArrayList<Song>()
            val pool = ArrayList<Song>()
            val allAlbums = LinkedHashMap<String, MutableList<Song>>()
            val allArtists = LinkedHashMap<String, MutableList<Song>>()
            // 一趟遍历完成五类分区与专辑/艺人归组，避免整库反复 filter/groupBy，也避免重复拼接 key。
            for (song in songs) {
                val key = song.key
                val playedAt = lastPlayed[key] ?: 0L
                if (playedAt > 0L) recentRanked += song to playedAt
                if (song.added > addedCutoffSeconds) addedRanked += song to song.added
                val playCount = counts[key] ?: 0
                if (playCount > 0) mostRanked += song to playCount
                if (key in favorites) favoriteSongs += song
                if (playedAt < playedCutoffMillis) pool += song
                val albumKey = "${song.volume}:${song.albumId}"
                allAlbums.getOrPut(albumKey) { ArrayList() }.add(song)
                val artistKey = "${song.volume}:${song.artistId}"
                allArtists.getOrPut(artistKey) { ArrayList() }.add(song)
            }
            val recent = recentRanked.sortedByDescending { it.second }.map { it.first }
            val added = addedRanked.sortedByDescending { it.second }.map { it.first }
            val most = mostRanked.sortedByDescending { it.second }.take(100).map { it.first }
            fun albums(rankedSongs: List<Song>): List<MusicCollection> {
                val grouped = LinkedHashMap<String, MutableList<Song>>()
                for (song in rankedSongs) grouped.getOrPut("${song.volume}:${song.albumId}") { ArrayList() }.add(song)
                return grouped.map { (key, tracks) ->
                    val fullAlbum = allAlbums.getValue(key)
                    MusicCollection("album:$key", tracks.first().album, tracks.first().artist,
                        fullAlbum.sortedBy { it.track }, tracks.first().artwork)
                }
            }
            fun artists(rankedSongs: List<Song>): List<MusicCollection> {
                val grouped = LinkedHashMap<String, MutableList<Song>>()
                for (song in rankedSongs) grouped.getOrPut("${song.volume}:${song.artistId}") { ArrayList() }.add(song)
                return grouped.map { (key, tracks) ->
                    MusicCollection("artist:$key", tracks.first().artist, "", allArtists.getValue(key), tracks.first().artwork)
                }
            }
            return HomeLibrary(recent, added, most, favoriteSongs, pool,
                artists(most), albums(most), artists(added), albums(added))
        }
    }
}


/** 合并听歌档案的最近播放与本地历史快照；两个存储按 song.key 去重，保留最新的 120 条。 */
internal fun mergeRecentSongs(
    profileRecent: List<Song>,
    localSongs: List<Song>,
    recentTimes: Map<String, Long>,
    limit: Int = 120,
): List<Song> {
    val localRecent = localSongs.mapNotNull { song ->
        val playedAt = recentTimes[song.key] ?: 0L
        if (playedAt > 0L) song to playedAt else null
    }.sortedByDescending { it.second }.map { it.first }
    return (profileRecent + localRecent).distinctBy { it.key }.take(limit)
}
