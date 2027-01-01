package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageConvertTest {
    @Test
    fun namesAndInputs() {
        assertTrue(ImageConvert.isInput("Foto.JPG"))
        assertFalse(ImageConvert.isInput("a.pdf"))
        assertEquals("a.b.png", ImageConvert.outputName("a.b.jpg", "png"))
    }

    @Test
    fun largeImagesAreDownsampled() {
        assertEquals(1, ImageConvert.sampleSize(4096, 3000))
        assertEquals(2, ImageConvert.sampleSize(8000, 6000))
        assertEquals(4, ImageConvert.sampleSize(3000, 9000))
        assertEquals(2, ImageConvert.sampleSize(4096, 3000, ImageConvert.MAX_PDF_SIDE))
    }
}
