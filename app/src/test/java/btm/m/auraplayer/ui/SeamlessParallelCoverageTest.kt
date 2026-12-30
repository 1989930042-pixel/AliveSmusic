package btm.m.auraplayer.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SeamlessParallelCoverageTest {
    @Test
    fun twoEntryTakeoverMatchesCoverageProduct() {
        assertEquals(0.76f, seamlessParallelCoverage(listOf(0.6f, 0.4f)), 1e-5f)
    }

    @Test
    fun threeEntryParallelCoverageStaysContinuous() {
        assertEquals(0.875f, seamlessParallelCoverage(listOf(0.5f, 0.5f, 0.5f)), 1e-5f)
        assertEquals(0f, seamlessParallelCoverage(emptyList()), 1e-6f)
        assertEquals(1f, seamlessParallelCoverage(listOf(0.2f, 0.4f, 0.8f, 1f)), 1e-6f)
    }

    @Test
    fun progressIsClampedAndMonotonic() {
        val samples = listOf(0.1f, 0.25f, 0.5f, 0.75f, 0.9f)
        var last = -1f
        for (p in samples) {
            val coverage = seamlessParallelCoverage(listOf(p, p, p))
            assertTrue(coverage >= last)
            assertTrue(coverage in 0f..1f)
            last = coverage
        }
        assertEquals(1f, seamlessParallelCoverage(listOf(2f, -1f)), 1e-6f)
    }

    @Test
    fun removedClosingPageNeverFallsBackToStaleClosingEntry() {
        // f174 回归：pages 已从 [设置(10), 本地(20)] 移除本地页变成 [设置(10)] 的同一帧，
        // 旧实现会拿组合期捕获的本地 closing entry(progress≈0) 当 topEntry，导致底部 chrome 瞬移回首页；
        // 现在只按当前 pageIds 查找 entry，拿到的是设置页已落地 entry(progress=1)。
        val progress = mapOf(10L to 1f, 20L to 0f)
        val settled = mapOf(10L to true, 20L to false)
        val ids = listOf(10L)
        val value = seamlessDockProgress(
            pageCount = 1,
            pageIdAt = { index -> ids.getOrNull(index) },
            progressAt = { id -> progress[id] ?: Float.NaN },
            settledAt = { id -> settled[id] == true },
            fallback = 1f,
        )
        assertEquals(1f, value, 1e-6f)
    }

    @Test
    fun singleNonSeamlessPageUsesFallbackOnly() {
        assertEquals(
            1f,
            seamlessDockProgress(
                pageCount = 1,
                pageIdAt = { 10L },
                progressAt = { Float.NaN },
                settledAt = { false },
                fallback = 1f,
            ),
            1e-6f,
        )
        assertEquals(
            0f,
            seamlessDockProgress(
                pageCount = 0,
                pageIdAt = { null },
                progressAt = { Float.NaN },
                settledAt = { false },
                fallback = 0f,
            ),
            1e-6f,
        )
    }

    @Test
    fun parallelStackStillMatchesCoverageWhenNoSettledUnderPage() {
        val progress = mapOf(1L to 0.5f, 2L to 0.5f)
        val settled = mapOf(1L to false, 2L to false)
        val ids = listOf(1L, 2L)
        val value = seamlessDockProgress(
            pageCount = 2,
            pageIdAt = { index -> ids.getOrNull(index) },
            progressAt = { id -> progress[id] ?: Float.NaN },
            settledAt = { id -> settled[id] == true },
            fallback = 0f,
        )
        assertEquals(0.75f, value, 1e-5f)
    }

    @Test
    fun parallelStackWithSettledUnderPageStaysDocked() {
        val progress = mapOf(1L to 1f, 2L to 0.2f)
        val settled = mapOf(1L to true, 2L to false)
        val ids = listOf(1L, 2L)
        val value = seamlessDockProgress(
            pageCount = 2,
            pageIdAt = { index -> ids.getOrNull(index) },
            progressAt = { id -> progress[id] ?: Float.NaN },
            settledAt = { id -> settled[id] == true },
            fallback = 0f,
        )
        assertEquals(1f, value, 1e-6f)
    }

    @Test
    fun parallelClosingUnderPageStillUsesCoverage() {
        // 下层页面正在关闭（entry 仍存在但未落地）时不能把 dock 直接拉到 1，
        // 而应与上层展开进度合成，保持底栏/迷你播放器连续收缩。
        val progress = mapOf(1L to 0.4f, 2L to 0.5f)
        val settled = mapOf(1L to false, 2L to false)
        val ids = listOf(1L, 2L)
        val value = seamlessDockProgress(
            pageCount = 2,
            pageIdAt = { index -> ids.getOrNull(index) },
            progressAt = { id -> progress[id] ?: Float.NaN },
            settledAt = { id -> settled[id] == true },
            fallback = 0f,
        )
        assertEquals(0.7f, value, 1e-5f)
    }

    @Test
    fun rapidTopSwitchKeepsBackdropCoverageContinuous() {
        // A 收起中 (0.4) + B 刚被接管 (0.3) 时，B 原来是栈顶、压暗已按两层覆盖率饱和；
        // 新点 C 的瞬间 B 仍在原进度反向收起，C 从 0 开始，覆盖率不能瞬间掉回 0。
        val before = seamlessBackdropCoverage(
            count = 2,
            progressAt = { index -> listOf(0.4f, 0.3f)[index] },
            activeAt = { true },
            fallback = 0f,
        )
        val after = seamlessBackdropCoverage(
            count = 3,
            progressAt = { index -> listOf(0.4f, 0.3f, 0f)[index] },
            activeAt = { true },
            fallback = 0f,
        )
        assertEquals(0.58f, before, 1e-5f)
        assertEquals(before, after, 1e-5f)
        assertEquals(seamlessBackdropDimAlpha(before, 0.4f), seamlessBackdropDimAlpha(after, 0.4f), 1e-6f)
    }

    @Test
    fun settledUnderPagesAreExcludedFromBackdropCoverage() {
        // 下层已落地父页面不参与，否则顶层收起时覆盖率会被钉死在 1，背景无法渐亮。
        val openingOverSettledParent = seamlessBackdropCoverage(
            count = 2,
            progressAt = { index -> listOf(1f, 0.09f)[index] },
            activeAt = { index -> listOf(false, true)[index] },
            fallback = 1f,
        )
        assertEquals(0.09f, openingOverSettledParent, 1e-5f)
        assertEquals(0.2f, seamlessBackdropDimAlpha(openingOverSettledParent, 0.4f), 1e-5f)

        val closingBackToSettledParent = seamlessBackdropCoverage(
            count = 2,
            progressAt = { index -> listOf(1f, 0.05f)[index] },
            activeAt = { index -> listOf(false, true)[index] },
            fallback = 1f,
        )
        assertEquals(0.05f, closingBackToSettledParent, 1e-5f)
    }

    @Test
    fun noActiveBackdropFallsBackToTopProgress() {
        val settled = seamlessBackdropCoverage(
            count = 2,
            progressAt = { index -> listOf(1f, 1f)[index] },
            activeAt = { false },
            fallback = 1f,
        )
        assertEquals(1f, settled, 1e-6f)
        assertEquals(0f, seamlessBackdropCoverage(0, { null }, { false }, 0f), 1e-6f)
    }

    @Test
    fun lastClickRetractsEveryUnsettledEntryEvenInLongChains() {
        // 展开中、手势跟随中的条目都要被后续点击反向收回；已落地父页面保持原位；
        // 已经在收起中的旧页不重复 close，但会计入活动压暗覆盖率。
        assertTrue(seamlessEntryShouldRetract(settled = false, closing = false, gesturing = false))
        assertTrue(seamlessEntryShouldRetract(settled = true, closing = false, gesturing = true))
        assertTrue(!seamlessEntryShouldRetract(settled = true, closing = false, gesturing = false))
        assertTrue(!seamlessEntryShouldRetract(settled = false, closing = true, gesturing = false))

        assertTrue(seamlessEntryActiveForBackdrop(settled = false, closing = false, gesturing = false))
        assertTrue(seamlessEntryActiveForBackdrop(settled = true, closing = true, gesturing = false))
        assertTrue(seamlessEntryActiveForBackdrop(settled = true, closing = false, gesturing = true))
        assertTrue(!seamlessEntryActiveForBackdrop(settled = true, closing = false, gesturing = false))

        // 连续点击 4 次：前 3 个（含已收起的）都处于活动并行状态，只有最后一个在展开。
        val chain = listOf(
            Triple(false, true, false),  // 第 1 个已发起反向收起
            Triple(false, true, false),  // 第 2 个已发起反向收起
            Triple(false, true, false),  // 第 3 个刚被第 4 次点击接管，开始反向收起
            Triple(false, false, false), // 最新的第 4 个从 0 展开
        )
        val progress = listOf(0.2f, 0.35f, 0.5f, 0f)
        val coverage = seamlessBackdropCoverage(
            count = chain.size,
            progressAt = { progress[it] },
            activeAt = { index -> chain[index].let { (s, c, g) -> seamlessEntryActiveForBackdrop(s, c, g) } },
            fallback = 0f,
        )
        assertEquals(1f - (0.8f * 0.65f * 0.5f), coverage, 1e-5f)
        assertTrue(coverage >= progress[2])
    }

    @Test
    fun settledLowerPageFreezesOnlyWhenCoveredAndIdle() {
        assertTrue(seamlessSettledPageFreezeable(covered = true, settled = true, closing = false, gesturing = false))
        assertTrue(!seamlessSettledPageFreezeable(covered = false, settled = true, closing = false, gesturing = false))
        assertTrue(!seamlessSettledPageFreezeable(covered = true, settled = false, closing = false, gesturing = false))
        assertTrue(!seamlessSettledPageFreezeable(covered = true, settled = true, closing = true, gesturing = false))
        assertTrue(!seamlessSettledPageFreezeable(covered = true, settled = true, closing = false, gesturing = true))
    }
}
