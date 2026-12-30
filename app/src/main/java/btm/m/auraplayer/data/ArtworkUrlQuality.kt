// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.data

/**
 * 听歌报告/统计/海报导出专用：把各音源已经被压成缩略图的封面地址提升到高清尺寸。
 * 只改 URL 中的尺寸参数，不改变图片内容和音源域名；非 http(s) 地址（本地封面、content://）原样返回。
 */
internal fun highResArtworkUrl(raw: String, targetPx: Int = 1024): String {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return trimmed
    val lower = trimmed.lowercase()
    if (!lower.startsWith("https://") && !lower.startsWith("http://")) return trimmed
    val dim = targetPx.coerceIn(512, 2048)
    val host = artworkUrlHost(trimmed)
    var url = trimmed

    // 网易云封面：picUrl 常自带 ?param=300y300，会覆盖拦截器的 800px 档位，需原地替换尺寸参数。
    if (host == "music.126.net" || host.endsWith(".music.126.net")) {
        url = if (Regex("([?&])param=[^&#]*").containsMatchIn(url)) {
            url.replace(Regex("([?&])param=[^&#]*"), "$1param=${dim}y${dim}")
        } else {
            url + (if (url.contains('?')) "&" else "?") + "param=${dim}y${dim}"
        }
        return url
    }

    // QQ 音乐：T002R500x500M000 / T002R300x300M000 统一提升到较大档位。
    if (host == "y.qq.com" || host == "y.gtimg.cn" || host.endsWith(".qq.com") || host.endsWith(".gtimg.cn")) {
        val replaced = url.replace(Regex("T002R\\d+x\\d+M000"), "T002R${dim}x${dim}M000")
        if (replaced != url) return replaced
    }

    // 酷我：封面路径 /star/albumcover/500/ 与歌手图 query 中的 size/pictype 参数。
    if (host.contains("kuwo.cn")) {
        url = url.replace(Regex("(/star/albumcover/)\\d+(/)"), "$1${dim}$2")
        url = url.replace(Regex("([?&](?:size|pictype)=)\\d+"), "$1$dim")
        return url
    }

    // 汽水/抖音图片：~c5_375x375.jpg 这类尾缀。
    if (host.contains("douyinpic.com") || host.contains("byteimg.com") || host.contains("ibytedtos.com")) {
        url = url.replace(
            Regex("~c5_\\d+x\\d+(\\.(?:jpg|jpeg|png|webp))", RegexOption.IGNORE_CASE),
            "~c5_${dim}x${dim}$1",
        )
        return url
    }

    // B 站封面：@960w_540h_1c.webp 这类处理参数，按 16:9 提升宽度。
    if (host.contains("hdslb.com") && url.contains("@")) {
        val base = url.substringBefore("@")
        val height = (dim * 9 / 16).coerceAtLeast(1)
        return "$base@${dim}w_${height}h_1c.webp"
    }

    // 通用对象存储图片处理：x-oss-process=image/resize,w_...,h_...
    url = url.replace(
        Regex("([?&]x-oss-process=image/resize,)[^&#]+"),
        "$1w_${dim},h_${dim},limit_1",
    )
    return url
}

private fun artworkUrlHost(url: String): String {
    val scheme = url.indexOf("://")
    if (scheme < 0) return ""
    val start = scheme + 3
    val end = url.indexOf('/', start).let { if (it < 0) url.length else it }
    return url.substring(start, end).substringBefore(':').lowercase()
}
