package btm.m.auraplayer.playback

import android.os.Build

/**
 * Strings shared with vivo's MusicWidgetMix controller.
 *
 * Values came from the controller on PD2509 (vivo OS 16). They are deliberately kept in one
 * place because the typo in "meida" is part of vivo's public legacy protocol.
 */
internal object VivoIslandProtocol {
    const val VIVO_WIDGET_PACKAGE = "com.vivo.musicwidgetmix"

    /** 仅在 vivo 设备上启用原子岛协议适配，避免影响 ColorOS / HyperOS 等其他系统。 */
    fun isVivoDevice(): Boolean =
        "vivo".equals(Build.MANUFACTURER, ignoreCase = true) ||
            "vivo".equals(Build.BRAND, ignoreCase = true)

    const val SUPPORT_EVENT_KEY = "vivomusicmix.media.metadata.support_event"
    const val LOOP_MODE_KEY = "vivomusicmix.media.metadata.LOOP_MODE"

    // vivo only understands these three media-level loop modes.
    const val LOOP_LIST = 1
    const val LOOP_SINGLE = 2
    const val LOOP_RANDOM = 3

    const val LOOP_COMMAND_ACTION = "vivomusicmix.media.action.PLAY_MODE"

    const val PAGE_KEY = "vivomusicmix_key_media_page"
    const val HAS_MORE_KEY = "vivomusicmix_key_has_more"
    const val CURRENT_LIST_ID = "vivomusicmix_current_list"
    const val FAVORITE_LIST_ID = "vivomusicmix_favorite_list"
    const val LOCAL_LIST_ID = "vivomusicmix_local_list"
    const val CURRENT_ITEM_PREFIX = "$CURRENT_LIST_ID:"
    const val FAVORITE_ITEM_PREFIX = "$FAVORITE_LIST_ID:"
    const val LOCAL_ITEM_PREFIX = "$LOCAL_LIST_ID:"
    const val PAGE_SIZE = 50

    // 8 = LRC, 16 = position/seek, 64 = heart favorite, 128 = loop mode,
    // 256 = the current queue, 512 = favorites, 1024 = local library.
    const val SUPPORT_EVENT = 8L + 16L + 64L + 128L + 256L + 512L + 1024L

    fun vivoLoopMode(playbackMode: Int): Int = when (playbackMode) {
        2 -> LOOP_SINGLE
        1 -> LOOP_RANDOM
        else -> LOOP_LIST
    }

    fun playbackMode(vivoLoopMode: Int): Int = when (vivoLoopMode) {
        LOOP_SINGLE -> 2
        LOOP_RANDOM -> 1
        else -> 0
    }
}
