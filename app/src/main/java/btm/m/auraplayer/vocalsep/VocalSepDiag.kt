package btm.m.auraplayer.vocalsep

/**
 * 人声分离诊断桥接：移植自 PEACE-MUSIC 的实现，日志统一写入 AliveSmusic 的 [PlaybackDiag]。
 * 只在开关/配置/首个有效块等低频事件调用，不进入逐样本推理热路径。
 */
internal object VocalSepDiag {
    fun log(tag: String, vararg pairs: Pair<String, Any?>) {
        val msg = pairs.joinToString(" ") { (k, v) -> "$k=$v" }
        runCatching { btm.m.auraplayer.playback.PlaybackDiag.log("VSEP:$tag", msg) }
    }
}
