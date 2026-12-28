package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class FileHashCalculatorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    @Test
    fun calculatesStandardHashesForKnownContent() {
        val file = tmp.newFile("abc.txt").apply { writeText("abc") }

        val result = FileHashCalculator.calculate(file)

        assertTrue(result is FileHashResult.Ok)
        result as FileHashResult.Ok
        assertEquals("900150983cd24fb0d6963f7d28e17f72", result.hashes.md5)
        assertEquals("a9993e364706816aba3e25717850c26c9cd0d89d", result.hashes.sha1)
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", result.hashes.sha256)
    }
    @Test
    fun reportsCancellationWhenCallerStopsTheCalculation() {
        val file = tmp.newFile("large.bin").apply { writeBytes(ByteArray(1024) { 7 }) }

        val result = FileHashCalculator.calculate(file) { false }

        assertEquals(FileHashResult.Failed(FileHashProblem.CANCELLED), result)
    }

}
