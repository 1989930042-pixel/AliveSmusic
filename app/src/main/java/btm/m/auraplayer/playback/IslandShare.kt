// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.media3.common.MediaItem
import androidx.media3.session.CommandButton
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import btm.m.auraplayer.R
import com.google.common.collect.ImmutableList
import org.json.JSONObject

/**
 * 小米澎湃OS「超级岛」拖拽/点按分享接入（参考 Megurine IslandShare）。
 *
 * 系统岛 UI 读取媒体通知 extras 里的 `miui.focus.param.media`：
 * `{"param_v2":{"param_island":{"shareData":{"title","content","shareContent"}}}}`。
 * 带上 shareContent（歌曲分享链接）后，岛上的分享入口即可把当前歌曲拖拽/点按分享出去。
 * 本地歌曲没有公开分享链接，移除该 extra，岛回退为普通播放控制。
 */
internal object IslandShare {
    const val EXTRA_ISLAND_MEDIA = "miui.focus.param.media"

    fun attach(notification: Notification, item: MediaItem?) {
        val extras = notification.extras
        val link = item?.let { shareLink(it) }
        if (item == null || link == null) {
            extras.remove(EXTRA_ISLAND_MEDIA)
            return
        }
        val shareData = JSONObject()
            .put("title", item.mediaMetadata.title?.toString().orEmpty())
            .put("content", item.mediaMetadata.artist?.toString().orEmpty())
            .put("shareContent", link)
        val island = JSONObject()
            .put("param_v2", JSONObject().put("param_island", JSONObject().put("shareData", shareData)))
        extras.putString(EXTRA_ISLAND_MEDIA, island.toString())
    }

    /** 三音源各自的歌曲分享页；本地/未知 scheme 返回 null。 */
    fun shareLink(item: MediaItem): String? {
        val uri = item.localConfiguration?.uri ?: return null
        if (uri.scheme != "aura") return null
        val id = uri.lastPathSegment?.takeIf { it.isNotBlank() } ?: return null
        return when (uri.host) {
            "netease" -> "https://music.163.com/song?id=$id"
            "qqmusic" -> "https://y.qq.com/n/ryqq/songDetail/$id"
            "kugou" -> {
                val aid = uri.getQueryParameter("albumAudioId").orEmpty()
                if (aid.isNotBlank()) "https://www.kugou.com/song/#hash=$id&album_audio_id=$aid"
                else "https://www.kugou.com/song/#hash=$id"
            }
            else -> null
        }
    }
}

/**
 * 包装默认媒体通知 Provider：
 * 1. 通知生成后附加超级岛分享参数；
 * 2. 把通知小图标换成全透明占位，隐藏澎湃OS 媒体控件封面右下角的来源角标
 *    （Media3 默认的 media3_icon_circular_play 是黑色圆环 + 播放三角）。
 * 其余行为完全委托默认实现。
 */
internal class IslandShareMediaNotificationProvider(
    private val context: Context,
    private val currentItem: () -> MediaItem?,
) : MediaNotification.Provider {
    private val vivoBackgroundChannelId = "aliveisland_hidden_v1"

    private val delegate = DefaultMediaNotificationProvider(context).apply {
        // 角标是系统直接把小图标原样画在封面右下角，没有系统背景；
        // 换成全透明图标后角标整体不可见（状态栏也就不再显示该通知小图标）。
        setSmallIcon(R.drawable.ic_media_notification_transparent)
    }

    override fun createNotification(
        mediaSession: MediaSession,
        customLayout: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        // OriginOS 会把 Alive 的 Metadata/歌词/收藏能力通过 MediaSession 投影到原子岛。
        // 同时在通知栏再展示一份 media3 的 MediaStyle 卡片会形成双播放控件（锁屏也重复）。
        // 保留一个无媒体操作、锁屏隐藏的低优先级前台服务通知以满足 FGS 要求，不再发布第二张播放卡片。
        if (Build.MANUFACTURER.equals("vivo", ignoreCase = true) ||
            Build.BRAND.equals("vivo", ignoreCase = true)
        ) {
            return createVivoBackgroundNotification(mediaSession)
        }
        val created = delegate.createNotification(
            mediaSession,
            customLayout,
            actionFactory,
            onNotificationChangedCallback,
        )
        runCatching { IslandShare.attach(created.notification, currentItem()) }
        return created
    }

    override fun handleCustomCommand(
        mediaSession: MediaSession,
        action: String,
        extras: Bundle,
    ): Boolean = delegate.handleCustomCommand(mediaSession, action, extras)

    private fun createVivoBackgroundNotification(mediaSession: MediaSession): MediaNotification {
        ensureVivoBackgroundChannel()
        val notification = Notification.Builder(context, vivoBackgroundChannelId)
            .setSmallIcon(R.drawable.ic_media_notification_transparent)
            .setContentTitle("AliveSmusic 后台服务")
            .setContentText("正在通过原子岛提供播放控制")
            .setContentIntent(mediaSession.sessionActivity)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setVisibility(Notification.VISIBILITY_SECRET)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()
        return MediaNotification(DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification)
    }

    private fun ensureVivoBackgroundChannel() {
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        // OriginOS 会把 FGS 通道的 IMPORTANCE_NONE 自动提升为 LOW，应用侧无法只靠
        // 通道隐藏它；实测还需在系统设置中拒绝 AliveSmusic 的通知权限（前台服务仍运行）。
        // 此通道只保留一条无播放操作、锁屏隐藏的通用服务通知，避免出现第二张媒体卡片。
        val channel = NotificationChannel(
            vivoBackgroundChannelId,
            "AliveSmusic 后台服务",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "满足前台播放服务要求；原子岛由 vivo 音乐组件提供控制"
            lockscreenVisibility = Notification.VISIBILITY_SECRET
            setShowBadge(false)
            setSound(null, null)
            enableVibration(false)
        }
        manager.createNotificationChannel(channel)
    }
}
