package id.shinlaunch.ui

import java.io.File
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsWebOcrAssetContractTest {
    @Test
    fun photoAndPdfToolsUseSharedNativeOcrWithoutTesseractOrCdn() {
        val image = File("src/main/assets/toolsweb/tools/image-tools.html").readText()
        val pdf = File("src/main/assets/toolsweb/tools/pdf-tools.html").readText()

        listOf(image, pdf).forEach { page ->
            assertTrue(page.contains("../vendor/shin-ocr.js"))
            assertTrue(page.contains("ShinOcr.recognize"))
            assertFalse(page.contains("Tesseract.recognize"))
            assertFalse(page.contains("tesseract.js"))
            assertFalse(page.contains("needs internet once") || page.contains("perlu internet sekali"))
            assertFalse(page.contains("Mesin OCR diunduh sekali") || page.contains("Needs internet the first time"))
            assertFalse(page.contains("Mesin OCR belum termuat"))
            assertFalse(page.contains("Pilih bahasa, lalu ketuk Baca teks."))
            assertFalse(page.contains("Centang halaman yang dibaca.','Pilih bahasa."))
        }
    }

    @Test
    fun bundledToolPagesDoNotRequestRemoteGoogleFonts() {
        val root = File("src/main/assets/toolsweb")
        val pages = listOf(
            File(root, "index.html"),
            File(root, "tools/image-tools.html"),
            File(root, "tools/pdf-tools.html"),
            File(root, "tools/video-tools.html"),
        )

        pages.forEach { page ->
            val html = page.readText()
            assertFalse(html.contains("fonts.googleapis.com"))
            assertFalse(html.contains("fonts.gstatic.com"))
        }
    }

    @Test
    fun sharedOcrClientRequiresNativeBridgeAndNeverFallsBackToNetwork() {
        val helper = File("src/main/assets/toolsweb/vendor/shin-ocr.js").readText()

        assertTrue(helper.contains("ShinOcrBridge"))
        assertTrue(helper.contains("__shinOcrToken"))
        assertTrue(helper.contains("data:image/jpeg;base64"))
        assertFalse(helper.contains("fetch("))
        assertFalse(helper.contains("XMLHttpRequest"))
        assertFalse(helper.contains("tesseract"))
    }
    @Test
    fun serviceWorkerOnlyDeletesItsOwnVersionedCaches() {
        val worker = File("src/main/assets/toolsweb/sw.js").readText()

        assertTrue(worker.contains("x.startsWith('shin-tools-')"))
        assertFalse(worker.contains("k.filter(x=>x!==VERSION).map(x=>caches.delete(x))"))
    }

    @Test
    fun nativeOcrTokenIsInjectedOnlyIntoBundledToolPages() {
        val screen = File("src/main/java/id/shinlaunch/ui/ToolsWebScreen.kt").readText()

        assertTrue(screen.contains("settings.blockNetworkLoads = true"))
        assertTrue(screen.contains("frameUrl.pathname.startsWith('/assets/toolsweb/tools/')"))
        assertTrue(screen.contains("if (trustedTool) targetWindow.__shinOcrToken = ocrToken"))
    }

}
