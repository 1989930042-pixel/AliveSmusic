package btm.m.auraplayer

import android.content.pm.ActivityInfo
import android.os.Bundle
import android.content.Intent
import android.view.KeyEvent
import android.view.WindowManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import btm.m.auraplayer.ui.AuraRoot
import btm.m.auraplayer.ui.player.PlayerRefreshRateController

class MainActivity : ComponentActivity() {
    companion object {
        const val ACTION_MEDIA_PLAYER = "btm.m.auraplayer.OPEN_PLAYER"
        const val ACTION_FLOATING_LYRICS_SETTINGS = "btm.m.auraplayer.OPEN_FLOATING_LYRICS_SETTINGS"
    }
    var mediaPlayerRequest by mutableIntStateOf(0); private set
    var floatingLyricsSettingsRequest by mutableIntStateOf(0); private set
    /** B 站 16:9 封面全屏状态：保持当前方向（不再强制横屏重排），仅隐藏系统栏，由播放页内联共享元素层旋转放大。 */
    var videoFullscreenActive by mutableStateOf(false); private set
    private var savedPlayerOrientation: Int = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
    /** 首页卡片等入口请求展开全屏播放器。 */
    fun requestOpenPlayer() { mediaPlayerRequest++ }
    private val model by viewModels<AuraViewModel>()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
        window.attributes = window.attributes.apply {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
        mediaPlayerRequest = savedInstanceState?.getInt("mediaPlayerRequest", 0) ?: 0
        floatingLyricsSettingsRequest = savedInstanceState?.getInt("floatingLyricsSettingsRequest", 0) ?: 0
        if (savedInstanceState == null) acceptMediaIntent(intent)
        val restoreVideoFullscreen = savedInstanceState?.getBoolean("videoFullscreenActive", false) == true
        PlayerRefreshRateController.reapply(this)
        setContent { AuraRoot(model) }
        if (restoreVideoFullscreen) window.decorView.post { setVideoFullscreen(true) }
    }

    fun setVideoFullscreen(enabled: Boolean) {
        if (enabled == videoFullscreenActive) return
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (enabled) {
            // 不切 requestedOrientation：强制横屏会触发整页重排/黑屏等待并打断共享元素转场。
            videoFullscreenActive = true
            window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            videoFullscreenActive = false
            window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        acceptMediaIntent(intent)
    }
    override fun onResume() {
        super.onResume()
        // 回前台时重新应用当前场景的刷新率偏好，避免被 ROM 降回 60Hz 后未恢复。
        PlayerRefreshRateController.reapply(this)
        // 回前台时校验登录态：Cookie 过期后能主动提示，而不是等接口 401 才显示空列表。
        model.validateSessions()
    }
    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        if (hasFocus) PlayerRefreshRateController.reapply(this)
    }
    override fun onSaveInstanceState(outState: Bundle) {
        outState.putInt("mediaPlayerRequest", mediaPlayerRequest)
        outState.putInt("floatingLyricsSettingsRequest", floatingLyricsSettingsRequest)
        outState.putBoolean("videoFullscreenActive", videoFullscreenActive)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroy() {
        if (videoFullscreenActive) {
            requestedOrientation = savedPlayerOrientation
            videoFullscreenActive = false
        }
        super.onDestroy()
    }
    override fun onKeyDown(keyCode: Int, event: KeyEvent?): Boolean {
        val effects = (application as? AuraApplication)?.effects
        if (effects != null && effects.isUsbExclusiveActive) {
            when (keyCode) {
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    effects.stepUsbVolume(increase = true, showHud = true)
                    return true
                }
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    effects.stepUsbVolume(increase = false, showHud = true)
                    return true
                }
            }
        }
        return super.onKeyDown(keyCode, event)
    }
    override fun onKeyUp(keyCode: Int, event: KeyEvent?): Boolean {
        val effects = (application as? AuraApplication)?.effects
        if (effects != null && effects.isUsbExclusiveActive &&
            (keyCode == KeyEvent.KEYCODE_VOLUME_UP || keyCode == KeyEvent.KEYCODE_VOLUME_DOWN)
        ) {
            return true
        }
        return super.onKeyUp(keyCode, event)
    }
    private fun acceptMediaIntent(intent: Intent?) {
        when (intent?.action) {
            ACTION_MEDIA_PLAYER -> mediaPlayerRequest++
            ACTION_FLOATING_LYRICS_SETTINGS -> floatingLyricsSettingsRequest++
        }
    }
}
