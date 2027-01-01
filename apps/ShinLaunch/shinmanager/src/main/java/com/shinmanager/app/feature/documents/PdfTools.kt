package com.shinmanager.app.feature.documents

import com.shinmanager.app.feature.files.domain.FileOperations
import com.shinmanager.app.feature.files.domain.PageRange
import com.tom_roush.pdfbox.io.MemoryUsageSetting
import com.tom_roush.pdfbox.multipdf.PDFMergerUtility
import com.tom_roush.pdfbox.pdmodel.PDDocument
import java.io.File
import java.io.IOException
import java.nio.file.Files

enum class PdfOutcome { OK, BAD_PAGES, FAILED }

/**
 * Operasi PDF lokal. Sumber tidak diubah; hasil ditulis ke file sementara lalu diberi nama tanpa menimpa.
 * PDF berpassword tidak didukung (gagal dibuka).
 */
object PdfTools {
    fun merge(sources: List<File>): PdfOutcome {
        val first = sources.firstOrNull() ?: return PdfOutcome.FAILED
        return write(first, "gabungan") { target ->
            val merger = PDFMergerUtility()
            sources.forEach { merger.addSource(it) }
            merger.destinationFileName = target.path
            merger.mergeDocuments(MemoryUsageSetting.setupTempFileOnly().setTempDir(target.parentFile))
            PdfOutcome.OK
        }
    }

    /** Halaman terpilih menjadi PDF baru. */
    fun extract(source: File, range: String): PdfOutcome = write(source, "halaman") { target ->
        PDDocument.load(source).use { input ->
            val pages = PageRange.parse(range, input.numberOfPages) ?: return@use PdfOutcome.BAD_PAGES
            PDDocument().use { output ->
                pages.forEach { output.importPage(input.getPage(it - 1)) }
                output.save(target)
            }
            PdfOutcome.OK
        }
    }

    /** Semua halaman diputar 90 derajat searah jarum jam. */
    fun rotate(source: File): PdfOutcome = write(source, "putar") { target ->
        PDDocument.load(source).use { document ->
            document.pages.forEach { it.rotation = (it.rotation + 90) % 360 }
            document.save(target)
        }
        PdfOutcome.OK
    }

    private fun write(source: File, suffix: String, body: (File) -> PdfOutcome): PdfOutcome {
        val dir = source.parentFile ?: return PdfOutcome.FAILED
        var tmp: File? = null
        return try {
            val part = File.createTempFile(".pdf-", ".part", dir).also { tmp = it }
            val outcome = body(part)
            if (outcome != PdfOutcome.OK) return outcome
            val name = source.nameWithoutExtension + "-" + suffix + ".pdf"
            val target = FileOperations.uniqueTarget(dir, name, false) ?: return PdfOutcome.FAILED
            Files.move(part.toPath(), target.toPath())
            PdfOutcome.OK
        } catch (e: IOException) {
            PdfOutcome.FAILED
        } catch (e: RuntimeException) {
            // PDFBox melempar RuntimeException untuk sebagian file rusak.
            PdfOutcome.FAILED
        } catch (e: OutOfMemoryError) {
            PdfOutcome.FAILED
        } finally {
            tmp?.delete()
        }
    }
}
