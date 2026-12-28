package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ApkSetInspectorTest {
    @get:Rule
    val tmp = TemporaryFolder()

    private val baseManifest = javaClass.getResourceAsStream("/shinmanager-manifest.bin")!!.readBytes()

    private fun manifest(
        packageName: String = "com.shinmanager.app",
        splitName: String? = null,
        versionCode: Int? = null,
        featureSplit: Boolean = false,
        configForSplit: String? = null,
    ): ByteArray {
        val doc = AxmlDocument.parse(baseManifest)
        val root = doc.nodes.filterIsInstance<AxmlNode.Start>()
            .first { doc.elementName(it.element) == "manifest" }.element
        val packageAttr = doc.findAttribute(root, "package", android = false)!!
        doc.setString(packageAttr, packageName)
        if (splitName != null) {
            root.attributes += AxmlAttribute(
                namespace = -1,
                name = doc.addString("split"),
                rawValue = doc.addString(splitName),
                dataType = AxmlDocument.TYPE_STRING,
                data = doc.addString(splitName),
            )
        }
        fun addAndroidString(name: String, value: String) {
            val index = doc.addString(value)
            root.attributes += AxmlAttribute(
                namespace = doc.addString(AxmlDocument.ANDROID_NS),
                name = doc.addString(name),
                rawValue = index,
                dataType = AxmlDocument.TYPE_STRING,
                data = index,
            )
        }
        if (versionCode != null) {
            root.attributes += AxmlAttribute(
                namespace = doc.addString(AxmlDocument.ANDROID_NS),
                name = doc.addString("versionCode"),
                rawValue = -1,
                dataType = 0x10,
                data = versionCode,
            )
        }
        if (featureSplit) {
            root.attributes += AxmlAttribute(
                namespace = doc.addString(AxmlDocument.ANDROID_NS),
                name = doc.addString("isFeatureSplit"),
                rawValue = -1,
                dataType = 0x12,
                data = -1,
            )
        }
        if (configForSplit != null) addAndroidString("configForSplit", configForSplit)
        return doc.toBytes()
    }

    private fun apk(name: String, manifest: ByteArray): File =
        File(tmp.newFolder(), name).also { file ->
            ZipOutputStream(FileOutputStream(file)).use { zip ->
                zip.putNextEntry(ZipEntry("AndroidManifest.xml"))
                zip.write(manifest)
                zip.closeEntry()
            }
        }

    @Test
    fun acceptsOneBaseAndItsUniqueSplitsInAnyInputOrder() {
        val config = apk("config.apk", manifest(splitName = "config.arm64_v8a"))
        val feature = apk("feature.apk", manifest(splitName = "feature_camera"))
        val base = apk("base.apk", manifest())

        val result = ApkSetInspector.inspect(listOf(config, feature, base))

        assertTrue(result is ApkSetInspection.Valid)
        result as ApkSetInspection.Valid
        assertEquals("com.shinmanager.app", result.apkSet.packageName)
        assertEquals(base, result.apkSet.base.file)
        assertEquals(listOf("config.arm64_v8a", "feature_camera"), result.apkSet.splits.map { it.splitName })
    }

    @Test
    fun rejectsSplitSetWithoutBaseApk() {
        val split = apk("split.apk", manifest(splitName = "config.x86"))

        assertEquals(
            ApkSetProblem.MISSING_BASE,
            (ApkSetInspector.inspect(listOf(split)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun rejectsMultipleBaseApks() {
        val first = apk("base-one.apk", manifest())
        val second = apk("base-two.apk", manifest())

        assertEquals(
            ApkSetProblem.MULTIPLE_BASES,
            (ApkSetInspector.inspect(listOf(first, second)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun rejectsDuplicateSplitNames() {
        val base = apk("base.apk", manifest())
        val first = apk("split-one.apk", manifest(splitName = "config.arm64"))
        val second = apk("split-two.apk", manifest(splitName = "config.arm64"))

        assertEquals(
            ApkSetProblem.DUPLICATE_SPLIT,
            (ApkSetInspector.inspect(listOf(base, first, second)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun rejectsPackageMismatchAcrossSet() {
        val base = apk("base.apk", manifest())
        val split = apk("split.apk", manifest(packageName = "com.other.app", splitName = "config.x86"))

        assertEquals(
            ApkSetProblem.PACKAGE_MISMATCH,
            (ApkSetInspector.inspect(listOf(base, split)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun rejectsSplitNamesThatCannotBeSafelyUsedAsOutputFileNames() {
        val base = apk("base.apk", manifest())
        val unsafe = apk("unsafe.apk", manifest(splitName = "../outside"))

        assertEquals(
            ApkSetProblem.MALFORMED_MANIFEST,
            (ApkSetInspector.inspect(listOf(base, unsafe)) as ApkSetInspection.Invalid).problem,
        )
    }


    @Test
    fun rejectsVersionCodeMismatchAcrossBaseAndSplits() {
        val base = apk("base.apk", manifest(versionCode = 10))
        val split = apk("feature.apk", manifest(splitName = "feature_camera", versionCode = 11, featureSplit = true))

        assertEquals(
            ApkSetProblem.VERSION_MISMATCH,
            (ApkSetInspector.inspect(listOf(base, split)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun rejectsConfigurationSplitWithMissingFeatureDependency() {
        val base = apk("base.apk", manifest())
        val config = apk(
            "config.apk",
            manifest(splitName = "config.camera", configForSplit = "feature_camera"),
        )

        assertEquals(
            ApkSetProblem.MISSING_SPLIT_DEPENDENCY,
            (ApkSetInspector.inspect(listOf(base, config)) as ApkSetInspection.Invalid).problem,
        )
    }

    @Test
    fun acceptsConfigurationSplitBoundToPresentFeatureSplit() {
        val base = apk("base.apk", manifest(versionCode = 7))
        val feature = apk(
            "feature.apk",
            manifest(splitName = "feature_camera", versionCode = 7, featureSplit = true),
        )
        val config = apk(
            "config.apk",
            manifest(splitName = "config.camera", versionCode = 7, configForSplit = "feature_camera"),
        )

        assertTrue(ApkSetInspector.inspect(listOf(config, base, feature)) is ApkSetInspection.Valid)
    }

    @Test
    fun rejectsEmptyInputAndUnreadableApk() {
        assertEquals(
            ApkSetProblem.EMPTY_SET,
            (ApkSetInspector.inspect(emptyList()) as ApkSetInspection.Invalid).problem,
        )
        val broken = File(tmp.newFolder(), "broken.apk").apply { writeText("not a zip") }
        assertEquals(
            ApkSetProblem.INVALID_APK,
            (ApkSetInspector.inspect(listOf(broken)) as ApkSetInspection.Invalid).problem,
        )
    }
}
