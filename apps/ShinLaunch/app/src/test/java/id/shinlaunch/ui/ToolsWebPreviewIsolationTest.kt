package id.shinlaunch.ui

import java.io.File
import org.junit.Assert.assertTrue
import org.junit.Test

class ToolsWebPreviewIsolationTest {
    @Test
    fun userSelectedHtmlPreviewIsSandboxedAndLosesDeviceCapabilities() {
        val source = File("src/main/assets/toolsweb/index.html").readText()
        val start = source.indexOf("async function startApp")
        val navigation = source.indexOf("navFrame(r.local?", start)
        assertTrue("ToolsWeb startApp function was not found", start >= 0)
        assertTrue("ToolsWeb frame navigation was not found", navigation > start)

        val setup = source.substring(start, navigation)
        assertTrue(
            "User-selected HTML must run in an opaque sandbox",
            setup.contains("frame.setAttribute('sandbox','allow-scripts')"),
        )
        assertTrue(
            "User-selected HTML must not inherit camera/microphone or clipboard permissions",
            setup.contains("frame.removeAttribute('allow')"),
        )
        assertTrue(
            "Bundled trusted tools must restore their normal sandbox and feature policy",
            setup.contains("frame.removeAttribute('sandbox')") &&
                setup.contains("frame.setAttribute('allow','camera; microphone; clipboard-read; clipboard-write; fullscreen')"),
        )
    }
}
