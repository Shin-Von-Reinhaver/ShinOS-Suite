package id.shinlaunch.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsWebOcrBitmapPolicyTest {
    @Test
    fun acceptsPositiveDimensionsWithinSourcePixelAndEdgeLimits() {
        assertTrue(ToolsWebOcrBitmapPolicy.isAllowed(4000, 3000))
        assertTrue(ToolsWebOcrBitmapPolicy.isAllowed(16000, 1000))
    }

    @Test
    fun rejectsInvalidOrExcessiveDimensions() {
        assertFalse(ToolsWebOcrBitmapPolicy.isAllowed(0, 100))
        assertFalse(ToolsWebOcrBitmapPolicy.isAllowed(100, -1))
        assertFalse(ToolsWebOcrBitmapPolicy.isAllowed(16001, 1))
        assertFalse(ToolsWebOcrBitmapPolicy.isAllowed(8000, 7000))
    }

    @Test
    fun choosesSmallestPowerOfTwoSampleThatMeetsDecodedPixelLimit() {
        assertEquals(1, ToolsWebOcrBitmapPolicy.sampleSize(3000, 3000))
        assertEquals(2, ToolsWebOcrBitmapPolicy.sampleSize(4000, 4000))
        assertEquals(2, ToolsWebOcrBitmapPolicy.sampleSize(16000, 1000))
    }

    @Test
    fun accountsForRoundedUpDecodedDimensionsAtOddEdges() {
        // Integer division of sourcePixels / sample² is below 12 MP here,
        // but BitmapFactory's rounded-up 2x dimensions exceed the limit.
        assertEquals(4, ToolsWebOcrBitmapPolicy.sampleSize(3001, 15989))
    }

    @Test
    fun refusesToCalculateSampleForInvalidDimensions() {
        assertNull(ToolsWebOcrBitmapPolicy.sampleSize(0, 100))
        assertNull(ToolsWebOcrBitmapPolicy.sampleSize(16001, 1))
    }
}
