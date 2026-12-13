package com.supernova.launcher.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SafeBitmapDecodeTest {

    @Test
    fun rejectsEmptyAndOversizedByteBudgets() {
        assertFalse(SafeBitmapDecode.isWithinByteBudget(0))
        assertFalse(SafeBitmapDecode.isWithinByteBudget(-1))
        assertTrue(SafeBitmapDecode.isWithinByteBudget(1))
        assertTrue(SafeBitmapDecode.isWithinByteBudget(SafeBitmapDecode.MAX_RAW_BYTES))
        assertFalse(SafeBitmapDecode.isWithinByteBudget(SafeBitmapDecode.MAX_RAW_BYTES + 1))
    }

    @Test
    fun rejectsInvalidAndHugeDimensions() {
        assertFalse(SafeBitmapDecode.isWithinDimensions(0, 100))
        assertFalse(SafeBitmapDecode.isWithinDimensions(100, -1))
        assertTrue(SafeBitmapDecode.isWithinDimensions(192, 192))
        assertTrue(SafeBitmapDecode.isWithinDimensions(SafeBitmapDecode.MAX_DIMENSION, SafeBitmapDecode.MAX_DIMENSION))
        assertFalse(SafeBitmapDecode.isWithinDimensions(SafeBitmapDecode.MAX_DIMENSION + 1, 100))
    }

    @Test
    fun computesPowerOfTwoSampleSize() {
        assertEquals(1, SafeBitmapDecode.computeSampleSize(192, 192, 192))
        assertEquals(2, SafeBitmapDecode.computeSampleSize(384, 384, 192))
        assertEquals(4, SafeBitmapDecode.computeSampleSize(1024, 512, 192))
        assertEquals(1, SafeBitmapDecode.computeSampleSize(0, 0, 192))
    }

    @Test
    fun boundsOversizedIntrinsicDrawableDimensionsPreservingAspectRatio() {
        assertEquals(192 to 192, SafeBitmapDecode.boundedDrawableSize(-1, -1, 192, 192))
        assertEquals(128 to 64, SafeBitmapDecode.boundedDrawableSize(128, 64, 192, 192))
        assertEquals(192 to 96, SafeBitmapDecode.boundedDrawableSize(4000, 2000, 192, 192))
        assertEquals(1 to 192, SafeBitmapDecode.boundedDrawableSize(1, 50000, 192, 192))
    }
}
