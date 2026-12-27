package btm.m.auraplayer.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrafficMeterTest {
    @After fun tearDown() {
        TrafficMeter.reset()
    }

    @Test fun recordsRxTxPerCategoryAndFormatsReadableLines() {
        TrafficMeter.reset()
        TrafficMeter.recordRx(TrafficMeter.CATEGORY_MEDIA, 2 * 1024 * 1024L)
        TrafficMeter.recordTx(TrafficMeter.CATEGORY_MEDIA, 1024L)
        TrafficMeter.recordRx(TrafficMeter.CATEGORY_API, 4096L)
        TrafficMeter.recordTx(TrafficMeter.CATEGORY_API, 0L)

        assertEquals(2 * 1024 * 1024L, TrafficMeter.rx(TrafficMeter.CATEGORY_MEDIA))
        assertEquals(1024L, TrafficMeter.tx(TrafficMeter.CATEGORY_MEDIA))
        assertEquals(4096L, TrafficMeter.rx(TrafficMeter.CATEGORY_API))

        val lines = TrafficMeter.formatLines()
        assertEquals(3, lines.size)
        assertTrue(lines[0].contains("合计"))
        assertTrue(lines[0].contains("2.00 MB"))
        assertTrue(lines.any { it.contains("接口 JSON") && it.contains("4.0 KB") })
    }

    @Test fun ignoresNonPositiveAndCanReset() {
        TrafficMeter.reset()
        TrafficMeter.recordRx(TrafficMeter.CATEGORY_MEDIA, 0L)
        TrafficMeter.recordTx(TrafficMeter.CATEGORY_MEDIA, -5L)
        assertTrue(TrafficMeter.snapshot().isEmpty())
        TrafficMeter.recordRx(TrafficMeter.CATEGORY_MEDIA, 10L)
        TrafficMeter.reset()
        assertTrue(TrafficMeter.snapshot().isEmpty())
    }
}
