package com.shinmanager.app.feature.files

import org.junit.Assert.assertEquals
import org.junit.Test

class SafMetadataFormatterTest {
    @Test fun formatsBytesAndBinaryUnits() {
        assertEquals("0 B", SafMetadataFormatter.formatSize(0))
        assertEquals("512 B", SafMetadataFormatter.formatSize(512))
        assertEquals("1.0 KiB", SafMetadataFormatter.formatSize(1024))
        assertEquals("1.0 MiB", SafMetadataFormatter.formatSize(1024L * 1024L))
    }
    @Test fun handlesUnknownSize() {
        assertEquals("Tidak diketahui", SafMetadataFormatter.formatSize(-1))
    }
}
