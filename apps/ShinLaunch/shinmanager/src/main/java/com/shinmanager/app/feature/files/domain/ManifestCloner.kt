package com.shinmanager.app.feature.files.domain

import java.util.IdentityHashMap

object PackageNames {
    private val pattern = Regex("^[A-Za-z][A-Za-z0-9_]*(\\.[A-Za-z][A-Za-z0-9_]*)+$")

    fun isValid(name: String): Boolean = name.length <= 255 && pattern.matches(name)
}

/**
 * Mengubah AndroidManifest.xml biner agar salinan APK bisa dipasang berdampingan dengan aslinya:
 * - package diganti; nama komponen relatif/pendek dijadikan nama lengkap dengan package LAMA
 *   (kelas aplikasi tetap di package lama);
 * - authorities provider dibuat unik; permission buatan aplikasi sendiri diganti namanya
 *   (permission kembar membuat pemasangan gagal);
 * - sharedUserId dihapus (akan bentrok dengan aplikasi asli);
 * - label (opsional) diganti pada aplikasi dan aktivitas peluncur.
 * Batasan yang melekat pada pendekatan ini: aplikasi yang memeriksa nama paket/tanda tangannya sendiri,
 * memakai authority/ID yang ditulis permanen di kode, atau terikat layanan seperti login Google/Firebase
 * per-paket, bisa tidak berfungsi sebagai klon.
 */
object ManifestCloner {

    data class Result(val oldPackage: String, val changedAttributes: Int)

    fun readPackage(doc: AxmlDocument): String? {
        val manifest = manifestElement(doc) ?: return null
        return doc.findAttribute(manifest, "package", android = false)?.let { doc.stringValue(it) }
    }

    fun hasSplitAttribute(doc: AxmlDocument): Boolean {
        val manifest = manifestElement(doc) ?: return false
        return doc.findAttribute(manifest, "split", android = false) != null
    }

    fun transform(doc: AxmlDocument, newPackage: String, newLabel: String?): Result {
        val manifest = manifestElement(doc) ?: throw AxmlException("elemen manifest tidak ditemukan")
        val packageAttr = doc.findAttribute(manifest, "package", android = false)
            ?: throw AxmlException("atribut package tidak ditemukan")
        val old = doc.stringValue(packageAttr) ?: throw AxmlException("package bukan string literal")
        var changes = 0

        fun set(attr: AxmlAttribute, value: String) {
            if (doc.stringValue(attr) != value) {
                doc.setString(attr, value)
                changes++
            }
        }

        val launchers = launcherComponents(doc)
        for (node in doc.nodes) {
            if (node !is AxmlNode.Start) continue
            val e = node.element
            val name = doc.elementName(e) ?: continue
            when (name) {
                "manifest" -> {
                    set(packageAttr, newPackage)
                    val before = e.attributes.size
                    e.attributes.removeAll { doc.isAndroid(it) && doc.attrName(it) in setOf("sharedUserId", "sharedUserLabel") }
                    changes += before - e.attributes.size
                }
                "application" -> {
                    for (attr in listOf("name", "backupAgent", "manageSpaceActivity", "appComponentFactory")) {
                        expandClass(doc, e, attr, old)?.let { changes++ }
                    }
                    if (newLabel != null) doc.findAttribute(e, "label")?.let { set(it, newLabel) }
                }
                "activity", "activity-alias", "service", "receiver", "provider" -> {
                    expandClass(doc, e, "name", old)?.let { changes++ }
                    if (name == "activity-alias") expandClass(doc, e, "targetActivity", old)?.let { changes++ }
                    if (name == "activity") expandClass(doc, e, "parentActivityName", old)?.let { changes++ }
                    if (name == "provider") {
                        doc.findAttribute(e, "authorities")?.let { attr ->
                            doc.stringValue(attr)?.let { set(attr, rewriteAuthorities(it, old, newPackage)) }
                        }
                    }
                    if (newLabel != null && e in launchers) doc.findAttribute(e, "label")?.let { set(it, newLabel) }
                }
                "instrumentation" -> {
                    expandClass(doc, e, "name", old)?.let { changes++ }
                    doc.findAttribute(e, "targetPackage")?.let { attr ->
                        if (doc.stringValue(attr) == old) set(attr, newPackage)
                    }
                }
                "permission", "permission-group", "permission-tree", "uses-permission", "uses-permission-sdk-23" -> {
                    doc.findAttribute(e, "name")?.let { attr ->
                        doc.stringValue(attr)?.let { set(attr, renamePrefix(it, old, newPackage)) }
                    }
                }
            }
            // Atribut yang merujuk permission/proses/afinitas milik paket lama (semua elemen).
            for (attrName in RENAMEABLE) {
                doc.findAttribute(e, attrName)?.let { attr ->
                    doc.stringValue(attr)?.let { set(attr, renamePrefix(it, old, newPackage)) }
                }
            }
        }
        return Result(old, changes)
    }

    // ---- internal ----

    private val RENAMEABLE = listOf("permission", "readPermission", "writePermission", "permissionGroup", "process", "taskAffinity")

    private fun manifestElement(doc: AxmlDocument): AxmlElement? =
        doc.nodes.firstNotNullOfOrNull { n ->
            (n as? AxmlNode.Start)?.element?.takeIf { doc.elementName(it) == "manifest" }
        }

    /** Nama kelas relatif (".X" atau "X") menjadi lengkap dengan package lama. Mengembalikan non-null bila berubah. */
    private fun expandClass(doc: AxmlDocument, e: AxmlElement, attrName: String, old: String): Unit? {
        val attr = doc.findAttribute(e, attrName) ?: return null
        val value = doc.stringValue(attr) ?: return null
        val expanded = when {
            value.startsWith(".") -> old + value
            !value.contains('.') && value.isNotEmpty() -> "$old.$value"
            else -> value
        }
        if (expanded == value) return null
        doc.setString(attr, expanded)
        return Unit
    }

    /** "old" atau "old.xxx" menjadi "new" atau "new.xxx"; nilai lain tidak disentuh. */
    fun renamePrefix(value: String, old: String, new: String): String = when {
        value == old -> new
        value.startsWith("$old.") || value.startsWith("$old:") -> new + value.substring(old.length)
        else -> value
    }

    fun rewriteAuthorities(value: String, old: String, new: String): String =
        value.split(';').joinToString(";") { authority ->
            when {
                authority.isEmpty() -> authority
                // Placeholder ini disubstitusi Android dengan applicationId hasil build/install.
                ('$' + "{applicationId}") in authority -> authority
                authority == old || authority.startsWith("$old.") -> renamePrefix(authority, old, new)
                else -> "$new.$authority"
            }
        }

    /** Elemen activity/activity-alias yang punya intent-filter dengan kategori LAUNCHER. */
    private fun launcherComponents(doc: AxmlDocument): Set<AxmlElement> {
        val result = java.util.Collections.newSetFromMap(IdentityHashMap<AxmlElement, Boolean>())
        val stack = ArrayList<AxmlElement>()
        for (node in doc.nodes) {
            when (node) {
                is AxmlNode.Start -> {
                    stack += node.element
                    if (doc.elementName(node.element) == "category") {
                        val value = doc.findAttribute(node.element, "name")?.let { doc.stringValue(it) }
                        if (value == "android.intent.category.LAUNCHER") {
                            stack.lastOrNull { doc.elementName(it) == "activity" || doc.elementName(it) == "activity-alias" }
                                ?.let { result += it }
                        }
                    }
                }
                is AxmlNode.End -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                is AxmlNode.Raw -> Unit
            }
        }
        return result
    }
}
}{applicationId}" in authority -> authority
                authority == old || authority.startsWith("$old.") -> renamePrefix(authority, old, new)
                else -> "$new.$authority"
            }
        }

    /** Elemen activity/activity-alias yang punya intent-filter dengan kategori LAUNCHER. */
    private fun launcherComponents(doc: AxmlDocument): Set<AxmlElement> {
        val result = java.util.Collections.newSetFromMap(IdentityHashMap<AxmlElement, Boolean>())
        val stack = ArrayList<AxmlElement>()
        for (node in doc.nodes) {
            when (node) {
                is AxmlNode.Start -> {
                    stack += node.element
                    if (doc.elementName(node.element) == "category") {
                        val value = doc.findAttribute(node.element, "name")?.let { doc.stringValue(it) }
                        if (value == "android.intent.category.LAUNCHER") {
                            stack.lastOrNull { doc.elementName(it) == "activity" || doc.elementName(it) == "activity-alias" }
                                ?.let { result += it }
                        }
                    }
                }
                is AxmlNode.End -> if (stack.isNotEmpty()) stack.removeAt(stack.size - 1)
                is AxmlNode.Raw -> Unit
            }
        }
        return result
    }
}
