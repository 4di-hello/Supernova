package com.supernova.launcher.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PictureBoundsTest {

    @Test
    fun anIconSizedPictureIsDecodedWhole() {
        assertEquals(1, OutsidePictures.sampleSize(192, 192))
        assertEquals(1, OutsidePictures.sampleSize(48, 48))
        assertEquals(1, OutsidePictures.sampleSize(300, 300))
    }

    @Test
    fun aBigPictureIsSampledDownButStaysAtIconSize() {
        assertEquals(2, OutsidePictures.sampleSize(400, 400))
        val sample = OutsidePictures.sampleSize(4000, 3000)!!
        assertTrue(3000 / sample >= GalleryIconCodec.ICON_SIZE)
        assertTrue((4000L / sample) * (3000 / sample) <= 1024L * 1024L)
    }

    @Test
    fun aLongThinPictureStaysWithinTheDecodeBudget() {
        // Its short side alone would keep it whole: 8192 x 200 at 4 bytes.
        val sample = OutsidePictures.sampleSize(8192, 200)!!
        assertTrue((8192L / sample) * (200 / sample) <= 1024L * 1024L)
    }

    @Test
    fun aHeaderClaimingAGiantPictureIsRefused() {
        // A few kilobytes of PNG can say 16384 x 16384: a gigabyte decoded.
        assertNull(OutsidePictures.sampleSize(16384, 16384))
        assertNull(OutsidePictures.sampleSize(Int.MAX_VALUE, 2))
    }

    @Test
    fun whatIsNoPictureIsRefused() {
        // BitmapFactory leaves -1 where the header couldn't be read.
        assertNull(OutsidePictures.sampleSize(-1, -1))
        assertNull(OutsidePictures.sampleSize(0, 100))
    }

    @Test
    fun aHugeDrawableIsDrawnSmall() {
        assertEquals(192 to 192, OutsidePictures.drawnSize(-1, -1))
        assertEquals(108 to 108, OutsidePictures.drawnSize(108, 108))
        assertEquals(768 to 384, OutsidePictures.drawnSize(20000, 10000))
        assertEquals(1 to 768, OutsidePictures.drawnSize(1, 100000))
    }
}
