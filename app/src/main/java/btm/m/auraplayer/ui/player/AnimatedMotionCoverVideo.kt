// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.graphics.Matrix
import android.net.Uri
import android.view.TextureView
import android.view.View
import androidx.annotation.OptIn
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import btm.m.auraplayer.data.CloudHttpClient
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.io.File
import kotlin.math.abs
import kotlin.math.max

private const val VISIBLE_PLAYBACK_ALPHA_THRESHOLD = 0.02f

/**
 * Renders a cached Apple Music motion cover video inside Compose with TextureView + CENTER_CROP
 * matrix scaling so parent rounded clipping, blur effects, and immersive feather masks apply.
 */
@OptIn(UnstableApi::class)
@Composable
internal fun AnimatedMotionCoverVideo(
    videoPath: String,
    playing: Boolean,
    visibleAlpha: Float = 1f,
    modifier: Modifier = Modifier,
    /** 非空时优先使用远程/普通 URI（如 Bilibili 视频流），忽略本地 videoPath。 */
    remoteUrl: String? = null,
    /** 提供音频当前进度（毫秒）时，让视频画面跟随播放/暂停/拖动同步。 */
    positionProvider: (() -> Long)? = null,
    /** 全屏播放时按完整画面 FIT_CENTER 显示；默认封面播放保持 CENTER_CROP 铺满。 */
    fitCenter: Boolean = false,
    /** 视频首帧已完全淡入可见时回调，全屏层据此撤掉底层静态封面，避免视频黑边露出封面。 */
    onFirstFrameRendered: (() -> Unit)? = null,
) {
    val context = LocalContext.current
    val videoIdentity = remoteUrl?.takeIf { it.isNotBlank() } ?: videoPath
    var firstFrameRendered by remember(videoIdentity) { mutableStateOf(false) }
    var videoWidth by remember { mutableIntStateOf(0) }
    var videoHeight by remember { mutableIntStateOf(0) }
    var textureViewRef by remember { mutableStateOf<TextureView?>(null) }

    val exoPlayer = remember(context) {
        val http = OkHttpDataSource.Factory(CloudHttpClient.media)
        val dataSourceFactory = DefaultDataSource.Factory(context.applicationContext, http)
        val mediaSourceFactory = DefaultMediaSourceFactory(dataSourceFactory)
        ExoPlayer.Builder(context.applicationContext, mediaSourceFactory).build().apply {
            repeatMode = Player.REPEAT_MODE_ONE
            volume = 0f
            trackSelectionParameters = trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(C.TRACK_TYPE_AUDIO, true)
                .build()
        }
    }

    fun updateCenterCropTransform(view: TextureView?, vw: Int, vh: Int) {
        if (view == null || vw <= 0 || vh <= 0 || view.width <= 0 || view.height <= 0) return
        val viewW = view.width.toFloat()
        val viewH = view.height.toFloat()
        val scaleX = viewW / vw.toFloat()
        val scaleY = viewH / vh.toFloat()
        val scale = if (fitCenter) kotlin.math.min(scaleX, scaleY) else max(scaleX, scaleY)
        val postScaleX = (vw * scale) / viewW
        val postScaleY = (vh * scale) / viewH
        val matrix = Matrix().apply {
            setScale(postScaleX, postScaleY, viewW * 0.5f, viewH * 0.5f)
        }
        view.setTransform(matrix)
    }

    DisposableEffect(exoPlayer) {
        val listener = object : Player.Listener {
            override fun onRenderedFirstFrame() {
                firstFrameRendered = true
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                videoWidth = videoSize.width
                videoHeight = videoSize.height
                updateCenterCropTransform(textureViewRef, videoSize.width, videoSize.height)
            }
        }
        exoPlayer.addListener(listener)
        onDispose {
            exoPlayer.removeListener(listener)
            exoPlayer.setVideoTextureView(null)
            exoPlayer.release()
        }
    }

    val videoAlpha by animateFloatAsState(
        targetValue = if (firstFrameRendered) 1f else 0f,
        animationSpec = tween(durationMillis = 260, easing = FastOutSlowInEasing),
        label = "motionCoverVideoAlpha",
    )
    val effectiveAlpha = (videoAlpha * visibleAlpha).coerceIn(0f, 1f)
    // 被歌词/队列等层完全遮住、转场透明或一镜动画进行中时停止解码推进；保留播放器实例和当前帧，避免恢复时重新缓冲。
    val seamlessBusy = btm.m.auraplayer.ui.LocalSeamlessAnimationActive.current.value
    // 首帧到来前 alpha 还是 0，此时只按外部可见度决定是否起播；否则会陷入
    // “不起播 → 没有首帧 → alpha 永远为 0”的死锁（全屏层会一直停在封面/黑屏）。
    val playbackActive = playing && !seamlessBusy && visibleAlpha > VISIBLE_PLAYBACK_ALPHA_THRESHOLD &&
        (effectiveAlpha > VISIBLE_PLAYBACK_ALPHA_THRESHOLD || !firstFrameRendered)

    LaunchedEffect(videoIdentity) {
        firstFrameRendered = false
        if (videoIdentity.isBlank()) return@LaunchedEffect
        val uri = if (videoIdentity.startsWith("http://", ignoreCase = true) ||
            videoIdentity.startsWith("https://", ignoreCase = true)
        ) {
            Uri.parse(videoIdentity)
        } else {
            Uri.fromFile(File(videoIdentity))
        }
        exoPlayer.setMediaItem(MediaItem.fromUri(uri))
        exoPlayer.prepare()
        exoPlayer.playWhenReady = playbackActive
    }

    val latestPlaybackActive by rememberUpdatedState(playbackActive)
    val latestPositionProvider by rememberUpdatedState(positionProvider)
    val latestOnFirstFrameRendered by rememberUpdatedState(onFirstFrameRendered)

    LaunchedEffect(videoIdentity, firstFrameRendered, videoAlpha) {
        if (videoIdentity.isNotBlank() && firstFrameRendered && videoAlpha >= .99f) {
            latestOnFirstFrameRendered?.invoke()
        }
    }

    LaunchedEffect(playbackActive, videoIdentity) {
        exoPlayer.playWhenReady = playbackActive
        val provider = positionProvider
        if (provider != null && videoIdentity.isNotBlank()) {
            val target = provider()
            if (target >= 0L && abs(exoPlayer.currentPosition - target) > 600L) {
                exoPlayer.seekTo(target)
            }
        }
    }

    // 跟随音频进度：播放中容忍 1.5s 偏差，暂停/拖动时收紧到 350ms，保证画面与声音对齐。
    LaunchedEffect(videoIdentity, positionProvider != null) {
        val provider = latestPositionProvider ?: return@LaunchedEffect
        while (isActive) {
            if (exoPlayer.playbackState != Player.STATE_IDLE) {
                val target = provider()
                if (target >= 0L) {
                    val tolerance = if (latestPlaybackActive) 1500L else 350L
                    if (abs(exoPlayer.currentPosition - target) > tolerance) {
                        exoPlayer.seekTo(target)
                    }
                }
            }
            delay(if (latestPlaybackActive) 450L else 220L)
        }
    }

    Box(modifier.graphicsLayer { alpha = effectiveAlpha }) {
        AndroidView(
            modifier = Modifier.fillMaxSize(),
            factory = { ctx ->
                TextureView(ctx).apply {
                    isOpaque = false
                    alpha = effectiveAlpha
                    addOnLayoutChangeListener { v, _, _, _, _, _, _, _, _ ->
                        updateCenterCropTransform(v as TextureView, videoWidth, videoHeight)
                    }
                    textureViewRef = this
                    exoPlayer.setVideoTextureView(this)
                }
            },
            update = { view ->
                textureViewRef = view
                view.alpha = effectiveAlpha
                updateCenterCropTransform(view, videoWidth, videoHeight)
            },
        )
    }
}
