package com.shinmanager.app.feature.files.domain

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class AppManagerLogicTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private fun app(
        label: String,
        pkg: String = "com.contoh.$label".lowercase(),
        system: Boolean = false,
        size: Long = 1,
        installed: Long = 0,
        updated: Long = 0,
    ) = AppEntry(pkg, label, "1.0", 1, system, installed, updated, size, true)

    private val apps = listOf(
        app("Zebra", size = 300, installed = 10, updated = 50),
        app("alfa", size = 100, installed = 30, updated = 20),
        app("Beta", size = 200, installed = 20, updated = 40),
        app("Sistem", system = true, size = 999),
    )

    private fun labels(list: List<AppEntry>) = list.map { it.label }

    @Test
    fun filterByKind() {
        assertEquals(listOf("alfa", "Beta", "Zebra"), labels(AppList.apply(apps, "", AppFilter.USER, AppSort.NAME, true)))
        assertEquals(listOf("Sistem"), labels(AppList.apply(apps, "", AppFilter.SYSTEM, AppSort.NAME, true)))
        assertEquals(4, AppList.apply(apps, "", AppFilter.ALL, AppSort.NAME, true).size)
    }

    @Test
    fun queryMatchesLabelOrPackageIgnoringCase() {
        assertEquals(listOf("Beta"), labels(AppList.apply(apps, "BET", AppFilter.ALL, AppSort.NAME, true)))
        assertEquals(listOf("Zebra"), labels(AppList.apply(apps, "contoh.zebra", AppFilter.ALL, AppSort.NAME, true)))
        assertTrue(AppList.apply(apps, "tidak ada", AppFilter.ALL, AppSort.NAME, true).isEmpty())
    }

    @Test
    fun sortingByEachFieldBothDirections() {
        fun sorted(sort: AppSort, asc: Boolean) = labels(AppList.apply(apps, "", AppFilter.USER, sort, asc))
        assertEquals(listOf("alfa", "Beta", "Zebra"), sorted(AppSort.SIZE, true))
        assertEquals(listOf("Zebra", "Beta", "alfa"), sorted(AppSort.SIZE, false))
        assertEquals(listOf("Zebra", "Beta", "alfa"), sorted(AppSort.INSTALLED, true))
        assertEquals(listOf("alfa", "Beta", "Zebra"), sorted(AppSort.UPDATED, true))
    }

    @Test
    fun apkNamesAreSafeAndUniquePerSplit() {
        val base = File("/data/app/x/base.apk")
        val s1 = File("/data/app/x/split_config.arm64_v8a.apk")
        val s2 = File("/data/app/x/split_config.arm64_v8a.apk")

        val names = ApkNaming.targetNames("com.contoh.app", "1.2/beta 3", 7, listOf(base, s1, s2))

        assertEquals("com.contoh.app-1.2_beta_3.apk", names[0])
        assertEquals("com.contoh.app-1.2_beta_3-split_config.arm64_v8a.apk", names[1])
        assertEquals("com.contoh.app-1.2_beta_3-split_config.arm64_v8a-2.apk", names[2])
        assertEquals(3, names.toSet().size)
    }

    @Test
    fun apkNameFallsBackToVersionCodeAndSanitizesBlank() {
        assertEquals(listOf("p-42.apk"), ApkNaming.targetNames("p", null, 42, listOf(File("base.apk"))))
        assertEquals("app", ApkNaming.sanitize(""))
        assertEquals("a_b_c", ApkNaming.sanitize("a/b\\c"))
    }

    @Test
    fun exportCopiesWithNewNamesAndNeverOverwrites() {
        val src = tmp.newFolder()
        val base = File(src, "base.apk").also { it.writeText("APK-BASE") }
        val split = File(src, "split.apk").also { it.writeText("APK-SPLIT") }
        val dest = tmp.newFolder()
        File(dest, "p-1.apk").writeText("sudah ada")
        val names = ApkNaming.targetNames("p", "1", 1, listOf(base, split))

        val report = ApkExport.export(listOf(base, split), dest, names)

        assertEquals(2, report.succeeded)
        assertEquals("sudah ada", File(dest, "p-1.apk").readText())
        assertEquals("APK-BASE", File(dest, "p-1 (1).apk").readText())
        assertEquals("APK-SPLIT", File(dest, "p-1-split.apk").readText())
        assertEquals("APK-BASE", base.readText())
    }

    @Test
    fun copyAsRejectsBadInput() {
        val src = tmp.newFile("a.txt")
        val dest = tmp.newFolder()
        assertEquals(OpResult.Failed(FailureReason.INVALID_NAME), FileOperations.copyAs(src, dest, "a/b"))
        assertEquals(OpResult.Failed(FailureReason.NOT_FOUND), FileOperations.copyAs(File(dest, "gaib"), dest, "x"))
        assertEquals(OpResult.Failed(FailureReason.NOT_FOUND), FileOperations.copyAs(src, File(dest, "tidak-ada"), "x"))
    }

    @Test
    fun fingerprintMatchesKnownSha256OfAbc() {
        assertEquals(
            "BA:78:16:BF:8F:01:CF:EA:41:41:40:DE:5D:AE:22:23:B0:03:61:A3:96:17:7A:9C:B4:10:FF:61:F2:00:15:AD",
            Fingerprint.sha256("abc".toByteArray()),
        )
    }
}
