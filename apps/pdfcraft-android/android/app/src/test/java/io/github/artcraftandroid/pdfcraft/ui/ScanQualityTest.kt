package io.github.artcraftandroid.pdfcraft.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScanQualityTest {
    @Test
    fun presetsAreOrderedFromMinimumToMaximum() {
        assertEquals(5, ScanQuality.entries.size)
        assertEquals(ScanQuality.Low, ScanQuality.entries.first())
        assertEquals(ScanQuality.Maximum, ScanQuality.entries.last())
        for (i in 0 until ScanQuality.entries.lastIndex) {
            val a = ScanQuality.entries[i]
            val b = ScanQuality.entries[i + 1]
            assertTrue("ppi should increase", a.ppi < b.ppi)
            assertTrue("abovePpi should increase", a.abovePpi < b.abovePpi)
            assertTrue("jpegQuality should increase", a.jpegQuality < b.jpegQuality)
            assertTrue("non-Maximum should optimize", a.optimize)
        }
        assertFalse(ScanQuality.Maximum.optimize)
    }

    @Test
    fun quadAreaComputesNormalisedShare() {
        assertEquals(1f, quadArea(ScanPage.WHOLE), 1e-5f)
        assertEquals(0.25f, quadArea(floatArrayOf(0.25f, 0.25f, 0.75f, 0.25f, 0.75f, 0.75f, 0.25f, 0.75f)), 1e-5f)
        assertEquals(0.5f, quadArea(floatArrayOf(0f, 0f, 0.5f, 0f, 0.5f, 1f, 0f, 1f)), 1e-5f)
        assertEquals(1f, quadArea(floatArrayOf(0f, 0f, 1f)), 1e-5f)
    }

    @Test
    fun parseJfifDpiHandlesUnitsAndInvalidHeaders() {
        fun jfif(units: Int, x: Int, y: Int): ByteArray = byteArrayOf(
            0xFF.toByte(), 0xD8.toByte(),
            0xFF.toByte(), 0xE0.toByte(), 0x00, 0x10,
            'J'.code.toByte(), 'F'.code.toByte(), 'I'.code.toByte(), 'F'.code.toByte(), 0x00,
            0x01, 0x02,
            units.toByte(),
            (x shr 8).toByte(), (x and 0xFF).toByte(),
            (y shr 8).toByte(), (y and 0xFF).toByte(),
            0x00, 0x00,
        )

        val dpi = parseJfifDpi(jfif(1, 300, 300))!!
        assertEquals(300.0, dpi.first, 1e-6)
        assertEquals(300.0, dpi.second, 1e-6)

        val dpcm = parseJfifDpi(jfif(2, 100, 100))!!
        assertEquals(254.0, dpcm.first, 1e-6)
        assertEquals(254.0, dpcm.second, 1e-6)

        assertNull(parseJfifDpi(jfif(0, 72, 72)))
        assertNull(parseJfifDpi(byteArrayOf(0x00, 0x01, 0x02)))
    }

    @Test
    fun effectiveTargetPixelsAppliesCropAndDpiDownsampling() {
        val noDpi = effectiveTargetPixels(2000, 1000, 1f, null, ScanQuality.Low)
        assertEquals(2_000_000L, noDpi)

        val cropped = effectiveTargetPixels(2000, 1000, 0.5f, null, ScanQuality.Low)
        assertEquals(1_000_000L, cropped)

        val belowThreshold = effectiveTargetPixels(2000, 1000, 1f, 96.0 to 96.0, ScanQuality.Low)
        assertEquals(2_000_000L, belowThreshold)

        val downsampled = effectiveTargetPixels(2000, 1000, 1f, 288.0 to 288.0, ScanQuality.Low)
        // scale = 72 / 288 = 0.25 => area scale = 0.0625 => 125_000
        assertEquals(125_000L, downsampled)

        val maximum = effectiveTargetPixels(2000, 1000, 1f, 600.0 to 600.0, ScanQuality.Maximum)
        assertEquals(2_000_000L, maximum)
    }

    @Test
    fun estimateJpegBytesScalesAndGuardsZero() {
        assertEquals(0L, estimateJpegBytes(0L, 100L, 100L))
        assertEquals(0L, estimateJpegBytes(100L, 0L, 100L))
        assertEquals(50L, estimateJpegBytes(100L, 200L, 100L))
        val upscaled = estimateJpegBytes(10_000L, 100_000L, 1_600_000L)
        assertTrue("upscaled should grow sublinearly (16x -> ~10.6x)", upscaled in 90_000L..120_000L)
    }

    @Test
    fun monotonicScanSizesNeverDecreases() {
        val raw = mapOf(
            ScanQuality.Low to 100_000L,
            ScanQuality.Medium to 90_000L,
            ScanQuality.Regular to 200_000L,
            ScanQuality.High to 180_000L,
            ScanQuality.Maximum to 550_000L,
        )
        val out = monotonicScanSizes(raw)
        assertEquals(100_000L, out[ScanQuality.Low])
        assertEquals(100_000L, out[ScanQuality.Medium])
        assertEquals(200_000L, out[ScanQuality.Regular])
        assertEquals(200_000L, out[ScanQuality.High])
        assertEquals(550_000L, out[ScanQuality.Maximum])
    }
}
