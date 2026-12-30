// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.lyrics

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import btm.m.auraplayer.AuraApplication
import btm.m.auraplayer.ui.player.PLAYER_FRAME_60_FPS
import btm.m.auraplayer.ui.player.PlayerFrameEffect
import btm.m.auraplayer.ui.player.rememberPlayerReducedMotion
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.tanh
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Integrates gyroscope angular velocities into bounded [-1f, 1f] spatial parallax coordinates
 * with soft auto-recentering, evoking iOS Spatial Scenes depth response around any holding pose.
 */
internal class SpatialGyroFilter(
    private val sensitivity: Float = 2.65f,
    private val recenterRatePerSec: Float = 1.15f,
    private val smoothRatePerSec: Float = 15f,
) {
    private var targetX = 0f
    private var targetY = 0f
    var x: Float = 0f
        private set
    var y: Float = 0f
        private set

    @Synchronized
    fun ingestAngularVelocity(
        wxRadPerSec: Float,
        wyRadPerSec: Float,
        dtSec: Float,
        displayRotation: Int = Surface.ROTATION_0,
    ) {
        val dt = dtSec.coerceIn(0f, 0.08f)
        if (dt <= 0f) return
        val (yawRate, pitchRate) = remapAxes(wxRadPerSec, wyRadPerSec, displayRotation)
        targetX = (targetX + yawRate * dt * sensitivity).coerceIn(-1.45f, 1.45f)
        targetY = (targetY + pitchRate * dt * sensitivity).coerceIn(-1.45f, 1.45f)
    }

    @Synchronized
    fun step(dtSec: Float): Pair<Float, Float> {
        val dt = dtSec.coerceIn(0f, 0.05f)
        if (dt <= 0f) return x to y
        val decay = exp(-dt * recenterRatePerSec)
        targetX *= decay
        targetY *= decay
        val desiredX = tanh(targetX)
        val desiredY = tanh(targetY)
        val blend = 1f - exp(-dt * smoothRatePerSec)
        x += (desiredX - x) * blend
        y += (desiredY - y) * blend
        if (abs(x) < 0.0005f && abs(targetX) < 0.0005f) x = 0f
        if (abs(y) < 0.0005f && abs(targetY) < 0.0005f) y = 0f
        return x to y
    }

    @Synchronized
    fun reset() {
        targetX = 0f
        targetY = 0f
        x = 0f
        y = 0f
    }

    /**
     * 从当前输出值平滑续接，避免切出歌词页再切回封面时从 0 突然起跳。
     * 内部目标态与输出态之间是 tanh 映射，这里用反函数把目标态对齐到当前输出。
     */
    @Synchronized
    fun resumeFrom(current: Offset) {
        x = current.x.coerceIn(-.98f, .98f)
        y = current.y.coerceIn(-.98f, .98f)
        targetX = inverseTanh(x)
        targetY = inverseTanh(y)
    }

    private fun inverseTanh(v: Float): Float =
        (0.5f * kotlin.math.ln((1f + v) / (1f - v))).coerceIn(-3f, 3f)

    companion object {
        internal fun remapAxes(
            wx: Float,
            wy: Float,
            displayRotation: Int,
        ): Pair<Float, Float> = when (displayRotation) {
            Surface.ROTATION_90 -> -wx to wy
            Surface.ROTATION_180 -> -wy to -wx
            Surface.ROTATION_270 -> wx to -wy
            else -> wy to wx
        }
    }
}

/**
 * Observes device gyroscope motion while [enabled] is true and produces smooth 60fps
 * (120fps when the global frame-rate unlock is enabled) normalized spatial tilt in [-1f, 1f],
 * gracefully settling back to center when disabled.
 */
@Composable
internal fun rememberSpatialGyroTilt(
    enabled: Boolean,
    keepSensorRegistered: Boolean = enabled,
): State<Offset> {
    val context = LocalContext.current
    val app = context.applicationContext as? AuraApplication
    // 开启「解除所有帧率限制」后允许视差跟随全局升到 120Hz；正常状态仍固定 60Hz。
    val unlockAllFrameRateLimits = app?.settings?.value?.unlockAllFrameRateLimits == true
    val view = LocalView.current
    val configuration = LocalConfiguration.current
    // 只在配置/旋转时读取一次并作为 DisposableEffect key，传感器回调内不再访问 display。
    val displayRotation = remember(configuration) { view.display?.rotation ?: Surface.ROTATION_0 }
    val filter = remember { SpatialGyroFilter() }
    val tiltState = remember { mutableStateOf(Offset.Zero) }
    val reducedMotion = rememberPlayerReducedMotion()
    val active = enabled && !reducedMotion
    // 歌词页覆盖舞台时只暂停帧驱动，不反复注销/重注册陀螺仪：部分机型快速重注册会丢回调，
    // 返回封面后表现为视差锁死或只剩零星空更新。
    val sensorWanted = (active || keepSensorRegistered) && !reducedMotion
    var settling by remember { mutableStateOf(false) }
    // 传感器回调工作在独立 HandlerThread，用普通原子标记传递活跃态，避免跨线程读 Compose 状态。
    val activeFlag = remember { AtomicBoolean(false) }
    LaunchedEffect(active) {
        activeFlag.set(active)
        if (active) {
            // 从当前倾角续接：已经沉降到一半时切回封面不会突然归零再重新累积。
            filter.resumeFrom(tiltState.value)
            settling = false
        } else {
            filter.reset()
            if (tiltState.value != Offset.Zero) settling = true
        }
    }

    DisposableEffect(sensorWanted, context, displayRotation, unlockAllFrameRateLimits) {
        if (!sensorWanted) {
            onDispose {}
        } else {
            val sensorManager = context.getSystemService(SensorManager::class.java)
            val gyro = sensorManager?.getDefaultSensor(Sensor.TYPE_GYROSCOPE)
            val fallbackRot = if (gyro == null) {
                sensorManager?.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)
                    ?: sensorManager?.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            } else {
                null
            }
            activeFlag.set(active)
            var lastEventNs = 0L
            var hasPrevAngles = false
            val rotMatrix = FloatArray(9)
            val angles = FloatArray(3)
            var prevPitch = 0f
            var prevRoll = 0f
            val listener = object : SensorEventListener {
                override fun onSensorChanged(event: SensorEvent) {
                    // 歌词页等舞台隐藏期间暂停向滤波器喂入数据，但保持传感器注册，返回时可立即恢复。
                    // 同时清掉上一段时间戳/角度基线，避免返回后的第一帧用超大 dt 积分出跳变。
                    if (!activeFlag.get()) {
                        lastEventNs = 0L
                        hasPrevAngles = false
                        return
                    }
                    // 旋转值来自 Compose Configuration，旋转时通过 DisposableEffect key 重新注册，回调内不再访问 display。
                    val rotation = displayRotation
                    val dtSec = if (lastEventNs == 0L) 0.016f else ((event.timestamp - lastEventNs) / 1e9f).coerceIn(0.001f, 0.08f)
                    lastEventNs = event.timestamp
                    when (event.sensor.type) {
                        Sensor.TYPE_GYROSCOPE -> {
                            filter.ingestAngularVelocity(
                                wxRadPerSec = event.values[0],
                                wyRadPerSec = event.values[1],
                                dtSec = dtSec,
                                displayRotation = rotation,
                            )
                        }
                        Sensor.TYPE_GAME_ROTATION_VECTOR,
                        Sensor.TYPE_ROTATION_VECTOR -> {
                            SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
                            SensorManager.getOrientation(rotMatrix, angles)
                            val pitch = angles[1]
                            val roll = angles[2]
                            if (hasPrevAngles) {
                                val wx = (pitch - prevPitch) / dtSec
                                val wy = (roll - prevRoll) / dtSec
                                filter.ingestAngularVelocity(
                                    wxRadPerSec = wx,
                                    wyRadPerSec = wy,
                                    dtSec = dtSec,
                                    displayRotation = rotation,
                                )
                            }
                            prevPitch = pitch
                            prevRoll = roll
                            hasPrevAngles = true
                        }
                    }
                }

                override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
            }

            val registeredSensor = gyro ?: fallbackRot
            var gyroThread: HandlerThread? = null
            var registered = false
            if (registeredSensor != null) {
                // 传感器回调放到独立线程，持续大幅晃动时不再和主线程 UI/绘制抢时间片。
                val thread = HandlerThread("AuraSpatialGyro").apply { start() }
                gyroThread = thread
                val handler = Handler(thread.looper)
                // 不用 FASTEST（部分机型会飙到数百甚至上千 Hz 淹没回调线程）：
                // 正常约 60Hz，解锁全帧率后约 120Hz，既跟得上视差帧率又控制功耗。
                val periodUs = if (unlockAllFrameRateLimits) 8_000 else 16_666
                registered = sensorManager?.registerListener(listener, registeredSensor, periodUs, handler) == true ||
                    sensorManager?.registerListener(listener, registeredSensor, SensorManager.SENSOR_DELAY_GAME, handler) == true ||
                    sensorManager?.registerListener(listener, registeredSensor, SensorManager.SENSOR_DELAY_UI, handler) == true
                if (!registered) thread.quitSafely()
            }
            onDispose {
                if (registeredSensor != null) {
                    sensorManager?.unregisterListener(listener)
                }
                gyroThread?.quitSafely()
            }
        }
    }

    val lastFrameAt = remember { longArrayOf(0L) }
    val driverEnabled = active || settling
    if (!driverEnabled) lastFrameAt[0] = 0L
    // 正常状态固定 60Hz；开启全局「解除所有帧率限制」后通过 honorUnlockAllFrameRateLimits 升到 120Hz
    //（仍受屏幕刷新率上限封顶）。写入阈值保持 0.00025（约 0.006dp），60Hz/120Hz 下都不会出现台阶感；
    // 静止时由滤波器归零逻辑自动停更，不会持续唤醒舞台。
    PlayerFrameEffect(
        enabled = driverEnabled,
        fps = PLAYER_FRAME_60_FPS,
        honorUnlockAllFrameRateLimits = true,
    ) { nowMs ->
        val last = lastFrameAt[0]
        lastFrameAt[0] = nowMs
        val dtSec = if (last != 0L && nowMs > last) ((nowMs - last) / 1000f).coerceIn(0f, 0.05f) else 0f
        if (active) {
            if (dtSec <= 0f) return@PlayerFrameEffect
            val (sx, sy) = filter.step(dtSec)
            val current = tiltState.value
            if (abs(sx - current.x) > 0.00025f || abs(sy - current.y) > 0.00025f) {
                tiltState.value = Offset(sx, sy)
            }
        } else {
            val current = tiltState.value
            val decay = if (dtSec > 0.001f) exp(-dtSec * 6f).toFloat() else 0.82f
            val next = Offset(current.x * decay, current.y * decay)
            if (abs(next.x) <= 0.002f && abs(next.y) <= 0.002f) {
                tiltState.value = Offset.Zero
                settling = false
            } else {
                tiltState.value = next
            }
        }
    }

    return tiltState
}

/**
 * Scales normalized [-1f, 1f] gyroscope tilt by user sensitivity so subtle tilts feel
 * livelier at higher settings while peak deflection remains smoothly bounded.
 */
internal fun scaleSpatialParallaxTilt(tilt: Offset, sensitivity: Float): Offset {
    if (tilt == Offset.Zero) return Offset.Zero
    val gain = sensitivity.takeIf { it.isFinite() }?.coerceIn(0.2f, 2.5f) ?: 1.0f
    if (gain == 1.0f) return tilt
    val maxReach = (0.72f + 0.34f * gain).coerceIn(0.2f, 1.55f)
    return Offset(
        x = tanh((tilt.x * gain / maxReach).toDouble()).toFloat() * maxReach,
        y = tanh((tilt.y * gain / maxReach).toDouble()).toFloat() * maxReach,
    )
}
