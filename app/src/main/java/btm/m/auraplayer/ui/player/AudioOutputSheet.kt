// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import btm.m.auraplayer.playback.AudioOutputRouting
import btm.m.auraplayer.ui.performAuraConfirm
import btm.m.auraplayer.ui.tr
import com.kyant.backdrop.Backdrop
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.HorizontalDivider
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * 音频输出设备面板（参考 PEACE-MUSIC 的 AudioOutputSheet，并结合 Media3 1.9 做成真正可切换）。
 *
 *  - 列出系统当前可用的媒体输出（本机扬声器 / 有线 / 蓝牙 / USB），由 [AudioOutputRouting] 持久化手选结果；
 *  - 点击设备即通过 ExoPlayer.setPreferredAudioDevice 在本应用内切换（不重建播放器、不中断队列），
 *    首行「跟随系统」清除手选，恢复随耳机/蓝牙接入自动路由；
 *  - 未手选时按接入优先级推断当前输出并标注「当前」，手选后标注「已指定」；
 *  - 面板打开期间 1.2s 轮询刷新设备与系统媒体音量，兜底国产 ROM 上漏发的广播/回调；
 *  - 当前媒体音量仍是系统 STREAM_MUSIC，可直接用下方滑块调节。
 */
internal enum class AudioOutputKind(val label: String) {
    Phone("本机扬声器"),
    Wired("有线耳机"),
    Bluetooth("蓝牙音频"),
    Usb("USB 音频"),
}

internal data class AudioOutputDevice(
    val id: String,
    val name: String,
    val kind: AudioOutputKind,
    val isCurrent: Boolean,
    val isPinned: Boolean = false,
    val info: AudioDeviceInfo? = null,
)

private val BT_OUTPUT_TYPES = setOf(
    AudioDeviceInfo.TYPE_BLUETOOTH_A2DP,
    AudioDeviceInfo.TYPE_BLE_HEADSET,
    AudioDeviceInfo.TYPE_BLE_SPEAKER,
    AudioDeviceInfo.TYPE_HEARING_AID,
)
private val WIRED_OUTPUT_TYPES = setOf(
    AudioDeviceInfo.TYPE_WIRED_HEADSET,
    AudioDeviceInfo.TYPE_WIRED_HEADPHONES,
)
private val USB_OUTPUT_TYPES = setOf(
    AudioDeviceInfo.TYPE_USB_DEVICE,
    AudioDeviceInfo.TYPE_USB_HEADSET,
)

private class OutputEntry(
    val kind: AudioOutputKind,
    val name: String,
    val info: AudioDeviceInfo,
)

/** AudioDeviceInfo.type → 面板展示的输出类别；非媒体输出类型返回 null。 */
internal fun audioOutputKindOf(type: Int): AudioOutputKind? = when (type) {
    in USB_OUTPUT_TYPES -> AudioOutputKind.Usb
    in WIRED_OUTPUT_TYPES -> AudioOutputKind.Wired
    in BT_OUTPUT_TYPES -> AudioOutputKind.Bluetooth
    AudioDeviceInfo.TYPE_BUILTIN_SPEAKER -> AudioOutputKind.Phone
    else -> null
}

/** 未手选设备时按接入优先级推断系统默认媒体输出：USB > 有线 > 蓝牙 > 本机扬声器。 */
internal fun inferActiveAudioOutputKind(kinds: Collection<AudioOutputKind>): AudioOutputKind = when {
    kinds.any { it == AudioOutputKind.Usb } -> AudioOutputKind.Usb
    kinds.any { it == AudioOutputKind.Wired } -> AudioOutputKind.Wired
    kinds.any { it == AudioOutputKind.Bluetooth } -> AudioOutputKind.Bluetooth
    else -> AudioOutputKind.Phone
}

/** 读取当前可用的输出设备（不需要运行时权限）；手选设备在线时优先标为当前，否则按接入优先级推断。 */
internal fun readAudioOutputDevices(context: Context): List<AudioOutputDevice> {
    val audio = context.getSystemService(AudioManager::class.java) ?: return emptyList()
    val outputs = runCatching { audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList() }.getOrDefault(emptyList())
    val candidates = outputs.mapNotNull { dev ->
        val kind = audioOutputKindOf(dev.type) ?: return@mapNotNull null
        val rawName = runCatching { dev.productName?.toString()?.trim().orEmpty() }.getOrDefault("")
        val name = when {
            rawName.isNotEmpty() && !rawName.equals("unknown", ignoreCase = true) -> rawName
            kind == AudioOutputKind.Phone -> "本机扬声器"
            else -> kind.label
        }
        OutputEntry(kind, name, dev)
    }.distinctBy { "${it.kind}|${it.name}" }
    if (candidates.isEmpty()) return listOf(AudioOutputDevice("phone", "本机扬声器", AudioOutputKind.Phone, true))
    // 用户手选（且当前在线）优先；否则按系统默认路由的接入优先级 USB > 有线 > 蓝牙 > 扬声器 推断当前输出。
    val pinnedInfo = AudioOutputRouting.resolvePreferred(context)
    val pinnedEntry = pinnedInfo?.let { info -> candidates.firstOrNull { it.info.id == info.id } }
    val activeEntry = pinnedEntry ?: run {
        val activeKind = inferActiveAudioOutputKind(candidates.map { it.kind })
        candidates.firstOrNull { it.kind == activeKind } ?: candidates.first()
    }
    val ordered = candidates.sortedBy { if (it === activeEntry) 0 else 1 }
    return ordered.map { e ->
        AudioOutputDevice(
            id = e.info.id.toString(),
            name = e.name,
            kind = e.kind,
            isCurrent = e === activeEntry,
            isPinned = e === pinnedEntry,
            info = e.info,
        )
    }
}

@Composable
private fun rememberAudioOutputDevices(active: Boolean, refreshKey: Int): List<AudioOutputDevice> {
    val context = LocalContext.current
    var devices by remember { mutableStateOf(readAudioOutputDevices(context)) }
    DisposableEffect(context) {
        val appCtx = context.applicationContext
        val audio = appCtx.getSystemService(AudioManager::class.java)
        val callback = object : AudioDeviceCallback() {
            override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) {
                devices = readAudioOutputDevices(appCtx)
            }

            override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) {
                devices = readAudioOutputDevices(appCtx)
            }
        }
        runCatching { audio?.registerAudioDeviceCallback(callback, Handler(Looper.getMainLooper())) }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(c: Context?, intent: Intent?) {
                devices = readAudioOutputDevices(appCtx)
            }
        }
        val filter = IntentFilter().apply {
            addAction(AudioManager.ACTION_HEADSET_PLUG)
            addAction(AudioManager.ACTION_AUDIO_BECOMING_NOISY)
            addAction("android.bluetooth.a2dp.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.headset.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.le_audio.profile.action.CONNECTION_STATE_CHANGED")
            addAction("android.bluetooth.device.action.ACL_CONNECTED")
            addAction("android.bluetooth.device.action.ACL_DISCONNECTED")
        }
        val registered = runCatching {
            ContextCompat.registerReceiver(appCtx, receiver, filter, ContextCompat.RECEIVER_EXPORTED)
        }.isSuccess
        devices = readAudioOutputDevices(appCtx)
        onDispose {
            runCatching { audio?.unregisterAudioDeviceCallback(callback) }
            if (registered) runCatching { appCtx.unregisterReceiver(receiver) }
        }
    }
    LaunchedEffect(active, refreshKey) {
        if (!active) return@LaunchedEffect
        while (true) {
            devices = readAudioOutputDevices(context)
            delay(1_200)
        }
    }
    return devices
}

/** 给「更多」菜单显示当前输出设备名；只在菜单每次打开时刷新一次，不常驻监听。 */
@Composable
internal fun rememberActiveAudioOutputName(refreshKey: Any?): String {
    val context = LocalContext.current
    var name by remember { mutableStateOf("本机扬声器") }
    LaunchedEffect(refreshKey) {
        if (refreshKey == true || refreshKey == null) {
            name = readAudioOutputDevices(context).firstOrNull { it.isCurrent }?.name ?: "本机扬声器"
        }
    }
    return name
}

@Composable
internal fun AudioOutputSheet(show: Boolean, backdrop: Backdrop?, dismiss: () -> Unit) {
    val context = LocalContext.current
    val foreground = sheetForeground()
    val haptics = LocalHapticFeedback.current
    var refreshTick by remember { mutableIntStateOf(0) }
    val devices = rememberAudioOutputDevices(active = show, refreshKey = refreshTick)
    val pinnedActive = devices.any { it.isPinned }
    val audio = remember(context) { context.getSystemService(AudioManager::class.java) }
    val maxVolume = remember(audio) { ((audio?.getStreamMaxVolume(AudioManager.STREAM_MUSIC) ?: 15)).coerceAtLeast(1) }
    var volume by remember { mutableFloatStateOf(0f) }
    var draggingVolume by remember { mutableStateOf(false) }
    LaunchedEffect(show) {
        if (show) {
            volume = ((audio?.getStreamVolume(AudioManager.STREAM_MUSIC) ?: 0).toFloat() / maxVolume).coerceIn(0f, 1f)
        }
    }
    // 面板打开时把音量键/耳机线控引起的系统音量变化同步回滑块。
    LaunchedEffect(show) {
        if (!show || audio == null) return@LaunchedEffect
        while (true) {
            delay(900)
            if (!draggingVolume) {
                val current = (audio.getStreamVolume(AudioManager.STREAM_MUSIC).toFloat() / maxVolume).coerceIn(0f, 1f)
                if (abs(current - volume) > 0.01f) volume = current
            }
        }
    }
    val choose: (AudioOutputDevice?) -> Unit = { device ->
        haptics.performAuraConfirm()
        AudioOutputRouting.select(context, device?.info)
        refreshTick++
        val label = device?.name ?: tr("audio_output_follow_system", "跟随系统")
        Toast.makeText(
            context,
            tr("audio_output_switched", "已切换到「%s」").format(label),
            Toast.LENGTH_SHORT,
        ).show()
    }
    OverlayBottomSheet(
        show = show,
        title = tr("audio_output", "音频输出"),
        onDismissRequest = dismiss,
        modifier = Modifier.neutralSheetMaterial(backdrop),
        backgroundColor = Color.Transparent,
        insideMargin = DpSize(0.dp, 0.dp),
        dragHandleColor = foreground.copy(alpha = .45f),
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(bottom = 16.dp),
        ) {
            // 首行：跟随系统默认路由（清除手选）。
            Row(
                Modifier
                    .fillMaxWidth()
                    .clickable(enabled = pinnedActive) { choose(null) }
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        tr("audio_output_follow_system", "跟随系统"),
                        color = foreground,
                        fontWeight = if (!pinnedActive) FontWeight.Bold else FontWeight.Normal,
                    )
                    Text(
                        tr("audio_output_follow_system_desc", "耳机 / 蓝牙接入时自动切换输出"),
                        color = foreground.copy(alpha = .65f),
                        fontSize = 12.sp,
                    )
                }
                if (!pinnedActive) {
                    Text(
                        tr("audio_output_current_badge", "当前"),
                        color = foreground.copy(alpha = .8f),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = foreground.copy(alpha = .12f))
            devices.forEach { device ->
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable {
                            if (!device.isCurrent) choose(device)
                        }
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            device.name,
                            color = foreground,
                            fontWeight = if (device.isCurrent) FontWeight.Bold else FontWeight.Normal,
                        )
                        Text(
                            if (device.isCurrent) tr("audio_output_current_kind", "%s · 当前输出").format(device.kind.label)
                            else device.kind.label,
                            color = foreground.copy(alpha = .65f),
                            fontSize = 12.sp,
                        )
                    }
                    if (device.isCurrent) {
                        Text(
                            if (device.isPinned) tr("audio_output_pinned_badge", "已指定")
                            else tr("audio_output_current_badge", "当前"),
                            color = foreground.copy(alpha = .8f),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                HorizontalDivider(Modifier.padding(horizontal = 20.dp), color = foreground.copy(alpha = .12f))
            }
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(tr("media_volume", "媒体音量"), color = foreground, modifier = Modifier.width(76.dp))
                PillSlider(
                    value = volume,
                    label = tr("media_volume", "媒体音量"),
                    modifier = Modifier.weight(1f).height(44.dp),
                    onChange = { next ->
                        draggingVolume = true
                        volume = next.coerceIn(0f, 1f)
                        runCatching {
                            audio?.setStreamVolume(AudioManager.STREAM_MUSIC, (volume * maxVolume).roundToInt(), 0)
                        }
                    },
                    onFinished = { draggingVolume = false },
                    onCancelled = { draggingVolume = false },
                    enabled = audio != null && audio.isVolumeFixed.not(),
                    inkColor = foreground,
                    staticOnly = true,
                )
            }
            Text(
                tr(
                    "audio_output_switch_note",
                    "点击设备即可在本应用内切换媒体输出，不影响播放进度；未手选时跟随系统默认。下方滑块调节系统媒体音量。",
                ),
                color = foreground.copy(alpha = .55f),
                fontSize = 12.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp),
            )
        }
    }
}