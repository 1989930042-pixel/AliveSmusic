// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.playback

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import androidx.media3.exoplayer.ExoPlayer

/**
 * 应用内媒体输出设备路由（Media3 1.9 的 [ExoPlayer.setPreferredAudioDevice] 真正做切换）。
 *
 * - 用户手选的输出设备持久化在 SharedPreferences（id + type + 名称）：蓝牙/有线重连后 id 可能变化，
 *   按 type + 名称再匹配一次；找不到时本次先跟随系统默认，等设备重新接入后再次匹配。
 * - 所有 ExoPlayer（主播放器、原地重建、混音交接 helper）都在 [createExoPlayer] 末尾调用 [applyTo]，
 *   所以切设备不影响播放连续性，换源/重建后也不会丢选择。
 * - 没有手选（preferredDeviceId == null）时不调用，完全交给系统路由（插耳机/连蓝牙自动切）。
 */
internal object AudioOutputRouting {
    private const val PREFS = "aura.playback.audio_output"
    private const val KEY_ID = "preferredDeviceId"
    private const val KEY_TYPE = "preferredDeviceType"
    private const val KEY_NAME = "preferredDeviceName"

    @Volatile
    internal var preferredDeviceId: Int? = null
        private set

    @Volatile
    internal var preferredDeviceType: Int = -1
        private set

    @Volatile
    internal var preferredDeviceName: String? = null
        private set

    /** 进程启动后恢复上次手选的设备；没存过就是跟随系统。 */
    fun restore(context: Context) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val id = prefs.getInt(KEY_ID, -1)
        preferredDeviceId = if (id >= 0) id else null
        preferredDeviceType = prefs.getInt(KEY_TYPE, -1)
        preferredDeviceName = prefs.getString(KEY_NAME, null)
    }

    /** 在系统当前可用输出里找到手选设备（先按 id，再按 type + 名称兜底）；没有手选或设备不在线时返回 null。 */
    fun resolvePreferred(context: Context): AudioDeviceInfo? {
        val id = preferredDeviceId ?: return null
        val audio = context.getSystemService(AudioManager::class.java) ?: return null
        val outputs = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
        outputs.firstOrNull { it.id == id }?.let { return it }
        val name = preferredDeviceName?.takeIf { it.isNotBlank() && !it.equals("unknown", ignoreCase = true) } ?: return null
        val type = preferredDeviceType
        val matched = outputs.firstOrNull { dev ->
            dev.type == type && runCatching { dev.productName?.toString()?.trim() }.getOrNull().equals(name, ignoreCase = true)
        } ?: return null
        // 重连后 id 变了：把新 id 记下来，下次直接命中。
        preferredDeviceId = matched.id
        return matched
    }

    /**
     * 用户手选输出设备；[device] 为 null 表示恢复「跟随系统」。
     * 立即作用于正在播放的 ExoPlayer，并持久化给后续新建/重建的播放器。
     */
    fun select(context: Context, device: AudioDeviceInfo?) {
        val app = context.applicationContext
        val prefs = app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        if (device == null) {
            preferredDeviceId = null
            preferredDeviceType = -1
            preferredDeviceName = null
            prefs.edit().clear().apply()
        } else {
            val rawName = runCatching { device.productName?.toString()?.trim().orEmpty() }.getOrDefault("")
            val cleanName = rawName.takeIf { it.isNotEmpty() && !it.equals("unknown", ignoreCase = true) }.orEmpty()
            preferredDeviceId = device.id
            preferredDeviceType = device.type
            preferredDeviceName = cleanName
            prefs.edit()
                .putInt(KEY_ID, device.id)
                .putInt(KEY_TYPE, device.type)
                .putString(KEY_NAME, cleanName)
                .apply()
        }
        val service = PlaybackService.activeInstance
        if (service != null) {
            service.applyPreferredAudioOutput(device)
        } else {
            // 播放服务还没起来：只记偏好，首个 ExoPlayer 创建时会带上。
            PlaybackDiag.log("AUDIO", "preferredAudioDevice stored (service idle) id=${device?.id ?: -1}")
        }
    }

    /** 新建 ExoPlayer 时把已保存的手选设备带上去，保证重建/交接后路由不丢。 */
    fun applyTo(player: ExoPlayer, context: Context) {
        val device = resolvePreferred(context) ?: return
        runCatching { player.setPreferredAudioDevice(device) }
            .onFailure { PlaybackDiag.log("AUDIO", "preferredAudioDevice apply failed: ${it.message}") }
        PlaybackDiag.log("AUDIO", "preferredAudioDevice applied type=${device.type} id=${device.id}")
    }
}