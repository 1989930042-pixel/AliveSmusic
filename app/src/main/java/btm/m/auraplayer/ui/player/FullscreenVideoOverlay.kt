// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui.player

import android.graphics.drawable.ColorDrawable
import android.view.View
import android.view.ViewParent
import android.view.Window
import android.view.WindowManager
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import btm.m.auraplayer.AuraViewModel
import top.yukonga.miuix.kmp.basic.Text

/**
 * B 站视频的独立全屏播放层：
 * 只覆盖纯视频画面（黑底、FIT_CENTER 完整画面）与关闭按钮，不把播放器界面旋转/铺满横屏。
 * 由 16:9 封面上的放大按钮显式触发，返回键或右上角关闭退出。
 */
@Composable
internal fun FullscreenVideoOverlay(
    model: AuraViewModel,
    videoUrl: String?,
    loading: Boolean,
    onClose: () -> Unit,
) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false,
        ),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            fun applyFullscreenWindow() {
                val window = view.findDialogWindow() ?: return
                window.setBackgroundDrawable(ColorDrawable(android.graphics.Color.BLACK))
                window.addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN or WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                window.attributes = window.attributes.apply {
                    layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                }
                WindowCompat.setDecorFitsSystemWindows(window, false)
                val controller = WindowCompat.getInsetsController(window, window.decorView)
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            }
            applyFullscreenWindow()
            view.post { applyFullscreenWindow() }
            onDispose {}
        }
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            if (!videoUrl.isNullOrBlank()) {
                AnimatedMotionCoverVideo(
                    videoPath = "",
                    remoteUrl = videoUrl,
                    playing = model.playing,
                    visibleAlpha = 1f,
                    positionProvider = { model.position },
                    fitCenter = true,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Text(
                    if (loading) "正在加载视频…" else "视频加载失败",
                    color = Color.White.copy(alpha = .78f),
                    fontSize = 14.sp,
                    modifier = Modifier.align(Alignment.Center),
                )
            }
            val closeInteraction = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .align(Alignment.TopEnd)
                    .padding(18.dp)
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = .48f))
                    .border(0.8.dp, Color.White.copy(alpha = .26f), CircleShape)
                    .clickable(interactionSource = closeInteraction, indication = null, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(18.dp)) {
                    val stroke = size.minDimension * .105f
                    val a = size.minDimension * .22f
                    val b = size.minDimension * .78f
                    drawLine(Color.White, Offset(a, a), Offset(b, b), stroke, StrokeCap.Round)
                    drawLine(Color.White, Offset(b, a), Offset(a, b), stroke, StrokeCap.Round)
                }
            }
        }
    }
}

private fun View.findDialogWindow(): Window? {
    var parent: ViewParent? = this.parent
    while (parent != null) {
        if (parent is DialogWindowProvider) return parent.window
        parent = parent.parent
    }
    return null
}
