// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

/** 粘贴文本 / 分享文案中的单曲检索条件。 */
data class PlaylistTrackQuery(val title: String, val artist: String) {
    val keyword: String get() = if (artist.isBlank()) title else "$title $artist"
}

/** 从分享文本里识别出的歌单外链。kind: netease / qq / kugou。 */
data class PlaylistShareLink(val kind: String, val ref: String)

object PlaylistTransfer {
    private val urlRegex = Regex("""https?://[^\s，。；;\"'<>）)】]+""")
    private val leadingIndex = Regex("""^\s*(?:\d{1,4}\s*[.、):：\-]|[（(]\d{1,4}[)）])\s*""")
    private val bulletPrefix = Regex("""^\s*[•·\-*]\s*""")
    private val qualitySuffix = Regex("""\s*[\[【(（]\s*(?:VIP|SQ|HQ|超清|无损|高清|杜比|臻品|试听|付费)[^\]】)）]*[\]】)）]\s*$""", RegexOption.IGNORE_CASE)
    private val boilerplate = listOf(
        "分享", "歌单", "点击链接", "复制链接", "打开", "来自", "创建的歌单", "收藏的歌单",
        "http://", "https://", "立即收听", "去听", "听听", "我的歌单", "歌单分享",
    )

    /** 把多行文本解析为待检索曲目，自动忽略空行、纯链接与分享文案套话。 */
    fun parseQueries(text: String): List<PlaylistTrackQuery> {
        val out = LinkedHashMap<String, PlaylistTrackQuery>()
        text.lineSequence().forEach { raw ->
            var line = raw.trim()
            if (line.isBlank() || line.startsWith("#")) return@forEach
            // 一行可能同时包含分享文案和链接：先去掉 URL。
            line = line.replace(urlRegex, " ").trim()
            if (line.isBlank()) return@forEach
            line = line.replace(leadingIndex, "")
            line = line.replace(bulletPrefix, "")
            line = line.replace(qualitySuffix, "")
            line = line.trim().trim('"', '“', '”', '\'', '「', '」', ' ')
            if (line.length < 2) return@forEach
            if (boilerplate.any { line.contains(it, ignoreCase = true) } &&
                !line.contains(" - ") && !line.contains(" -") && !line.contains("—") && !line.contains("–")
            ) return@forEach
            val query = parseLine(line) ?: return@forEach
            if (query.title.isBlank()) return@forEach
            out.putIfAbsent(query.keyword.lowercase(), query)
        }
        return out.values.toList()
    }

    private fun parseLine(line: String): PlaylistTrackQuery? {
        // 常见分享格式：歌名 - 歌手 / 歌手 - 歌名 无法区分时统一按「歌名 - 歌手」，并在检索时做双向匹配。
        val separators = listOf(" - ", " – ", " — ", "—", "–", "-")
        for (sep in separators) {
            val index = line.lastIndexOf(sep)
            if (index <= 0) continue
            val left = line.substring(0, index).trim().trim('《', '》', '【', '】')
            val right = line.substring(index + sep.length).trim().trim('《', '》', '【', '】')
            if (left.isBlank() || right.isBlank()) continue
            return PlaylistTrackQuery(left, right)
        }
        val bracket = Regex("""^《(.+?)》\s*(.*)$""").matchEntire(line)
        if (bracket != null) return PlaylistTrackQuery(bracket.groupValues[1].trim(), bracket.groupValues[2].trim())
        return PlaylistTrackQuery(line, "")
    }

    /** 识别网易云 / QQ / 酷狗歌单外链。无法准确解析的短链返回 null，由调用方提示使用文本导入。 */
    fun parsePlaylistLink(text: String): PlaylistShareLink? {
        val urls = urlRegex.findAll(text).map { it.value }.toList()
        urls.forEach { url ->
            when {
                url.contains("music.163.com") || url.contains("163cn.tv") || url.contains("y.music.163.com") -> {
                    val id = Regex("""[?&]id=(\d+)""").find(url)?.groupValues?.get(1)
                        ?: Regex("""/playlist/(\d+)""").find(url)?.groupValues?.get(1)
                    if (id != null) return PlaylistShareLink("netease", id)
                }
                url.contains("y.qq.com") || url.contains("i.y.qq.com") || url.contains("c6.y.qq.com") || url.contains("qq.com") && url.contains("playlist") -> {
                    val id = Regex("""/playlist/(\d+)""").find(url)?.groupValues?.get(1)
                        ?: Regex("""[?&](?:id|dissid)=(\d+)""").find(url)?.groupValues?.get(1)
                    if (id != null) return PlaylistShareLink("qq", id)
                }
                url.contains("kugou.com") -> {
                    val ref = Regex("""[?&]global_collection_id=([A-Za-z0-9_\-]+)""").find(url)?.groupValues?.get(1)
                        ?: Regex("""/playlist/([A-Za-z0-9_\-]+)""").find(url)?.groupValues?.get(1)
                    if (ref != null) return PlaylistShareLink("kugou", ref)
                }
            }
        }
        return null
    }

    fun exportText(title: String, songs: List<Song>): String = buildString {
        if (title.isNotBlank()) append("# ").append(title.trim()).append('\n')
        songs.forEachIndexed { index, song ->
            append(index + 1).append(". ").append(song.title.trim())
            if (song.artist.isNotBlank()) append(" - ").append(song.artist.trim())
            append('\n')
        }
    }

    /** 粗粒度匹配评分：标题命中最重要，歌手命中与包含关系加分，避免搜索首条结果完全跑偏。 */
    fun matchScore(query: PlaylistTrackQuery, song: Song): Int {
        val qTitle = normalize(query.title)
        val qArtist = normalize(query.artist)
        val sTitle = normalize(song.title)
        val sArtist = normalize(song.artist)
        if (qTitle.isBlank() || sTitle.isBlank()) return 0
        var score = 0
        if (qTitle == sTitle) score += 70
        else if (sTitle.contains(qTitle) || qTitle.contains(sTitle)) score += 45
        if (qArtist.isNotBlank()) {
            val artistParts = qArtist.split('/', '&', ',', '、', ' ').filter { it.length >= 2 }
            val allHit = artistParts.isNotEmpty() && artistParts.all { sArtist.contains(it) || sTitle.contains(it) }
            val anyHit = artistParts.any { sArtist.contains(it) || sTitle.contains(it) } || sArtist.contains(qArtist)
            if (allHit) score += 35 else if (anyHit) score += 22 else score -= 12
        }
        // 反过来兼容「歌手 - 歌名」写法：标题里包含歌手且歌手字段包含歌名时给保底分。
        if (score < 20 && qArtist.isNotBlank() && qTitle.contains(qArtist) && sArtist.contains(qTitle)) score = 48
        if (song.vip) score -= 2
        return score.coerceAtLeast(0)
    }

    private fun normalize(value: String): String = value.lowercase()
        .replace(Regex("""[\s\u3000·•.,，。'\"“”‘’!！?？()（）\[\]【】《》_\-—–/\\]+"""), "")
        .trim()
}
