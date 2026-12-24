package com.shinmanager.app.feature.files.domain

/** Satu segmen bilah lokasi. [isRoot] menandai akar penyimpanan, yang diberi nama oleh UI. */
data class Crumb(val label: String, val path: String, val isRoot: Boolean = false)

object Breadcrumbs {
    /** Segmen dari [rootPath] sampai [path]. Path di luar akar ditampilkan lengkap dari "/". */
    fun of(path: String, rootPath: String): List<Crumb> {
        val root = rootPath.trimEnd('/')
        val target = path.trimEnd('/')
        val inRoot = root.isNotEmpty() && (target == root || target.startsWith("$root/"))
        var current = if (inRoot) root else ""
        val first = if (inRoot) Crumb(root.substringAfterLast('/'), root, isRoot = true) else Crumb("/", "/")
        val rest = target.removePrefix(current).split('/').filter { it.isNotEmpty() }.map { name ->
            current = "$current/$name"
            Crumb(name, current)
        }
        return listOf(first) + rest
    }
}
