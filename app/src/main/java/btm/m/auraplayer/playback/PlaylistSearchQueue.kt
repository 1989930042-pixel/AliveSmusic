package btm.m.auraplayer.playback

/** 歌单搜索点击结果时插入到当前曲目之后；空队列从 0 开始，保留现有队列其余曲目顺序。 */
internal fun playlistSearchInsertIndex(currentIndex: Int, itemCount: Int): Int =
    if (itemCount <= 0) 0 else (currentIndex + 1).coerceIn(0, itemCount)
