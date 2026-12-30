// SPDX-License-Identifier: AGPL-3.0-or-later
package btm.m.auraplayer.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop

/**
 * 所有主题（Material / Hyper / OneUI）下的小弹层 / 下拉菜单统一使用同一套白色半透明毛玻璃，
 * 不再因主题切换走 hyperGlassSurface / softGlassSurface / 纯色等不同分支；
 * 高光、模糊、白底不透明度、阴影全部共享 [sharedAliveGlass] 的 Alive 自定义参数。
 */
@Composable
internal fun Modifier.glassMenuSurface(backdrop: Backdrop?, shape: Shape): Modifier {
    return sharedAliveGlass(backdrop, shape, shadowRadius = 12.dp)
}
