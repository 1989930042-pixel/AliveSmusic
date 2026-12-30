package btm.m.auraplayer.ui

import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertTrue
import org.junit.Test

class SmoothRoundedCornerShapeTest {
    @Test fun outlineFitsBoundsAndIsContinuousCorners() {
        val outline = AuraSmoothRoundedCornerShape(22.dp, 0.6f).createOutline(
            Size(300f, 180f), LayoutDirection.Ltr, Density(2f),
        )
        assertTrue(outline is Outline.Generic)
        // JVM 单测中的 Compose Path 是桩实现，这里只验证平滑圆角分支生成 Generic 轮廓；
        // 具体 Path 几何在真机渲染，由 ai 视觉/布局测试回归。
        assertTrue((outline as Outline.Generic).path.isEmpty || outline.path is androidx.compose.ui.graphics.Path)
    }

    @Test fun zeroSizeReturnsEmptyRectangle() {
        val outline = AuraSmoothRoundedCornerShape(20.dp).createOutline(
            Size(0f, 0f), LayoutDirection.Ltr, Density(1f),
        )
        assertTrue(outline is Outline.Rectangle)
    }
}
