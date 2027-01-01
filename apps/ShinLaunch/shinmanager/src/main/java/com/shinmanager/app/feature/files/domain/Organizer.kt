package com.shinmanager.app.feature.files.domain

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.LinkOption

/** Satu kelompok rencana: file yang akan dipindahkan ke subfolder kategori. */
data class OrganizeGroup(val category: FileCategory, val files: List<File>)

data class OrganizeMove(val from: File, val to: File)

data class OrganizeResult(val moves: List<OrganizeMove>, val failed: Int, val createdDirs: List<File>)

/**
 * Merapikan file langsung di satu folder (tidak rekursif) ke subfolder per jenis.
 * File tersembunyi, symlink, folder, dan jenis "lainnya" tidak disentuh. Tidak pernah menimpa.
 */
object Organizer {
    fun plan(dir: File): List<OrganizeGroup> =
        dir.listFiles().orEmpty()
            .filter { !it.name.startsWith(".") && Files.isRegularFile(it.toPath(), LinkOption.NOFOLLOW_LINKS) }
            .groupBy { FileCategory.of(it.name) }
            .filterKeys { it != FileCategory.OTHER }
            .map { (category, files) -> OrganizeGroup(category, files.sortedBy { it.name.lowercase() }) }
            .sortedBy { it.category.ordinal }

    fun apply(dir: File, groups: List<OrganizeGroup>, folderName: (FileCategory) -> String): OrganizeResult {
        val moves = mutableListOf<OrganizeMove>()
        val created = mutableListOf<File>()
        var failed = 0
        for (group in groups) {
            val target = File(dir, folderName(group.category))
            if (!target.exists() && target.mkdir()) created += target
            if (!Files.isDirectory(target.toPath(), LinkOption.NOFOLLOW_LINKS)) {
                failed += group.files.size
                continue
            }
            for (file in group.files) {
                val dest = FileOperations.uniqueTarget(target, file.name, false)
                if (dest != null && moveNoReplace(file, dest)) moves += OrganizeMove(file, dest) else failed++
            }
        }
        return OrganizeResult(moves, failed, created)
    }

    /** Mengembalikan jumlah file yang tidak bisa dikembalikan (mis. nama asal sudah dipakai lagi). */
    fun undo(result: OrganizeResult): Int {
        val failed = result.moves.asReversed().count { !moveNoReplace(it.to, it.from) }
        // delete() pada folder hanya berhasil bila kosong.
        result.createdDirs.forEach { it.delete() }
        return failed
    }

    private fun moveNoReplace(from: File, to: File): Boolean = try {
        Files.move(from.toPath(), to.toPath())
        true
    } catch (e: IOException) {
        false
    }
}
