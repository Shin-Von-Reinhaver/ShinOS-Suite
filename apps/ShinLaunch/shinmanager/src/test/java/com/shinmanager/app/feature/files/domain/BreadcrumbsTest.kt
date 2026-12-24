package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BreadcrumbsTest {
    private val root = "/storage/emulated/0"

    @Test
    fun rootOnly() {
        val crumbs = Breadcrumbs.of(root, root)
        assertEquals(listOf(root), crumbs.map { it.path })
        assertTrue(crumbs.single().isRoot)
    }

    @Test
    fun nestedInsideRoot() {
        val crumbs = Breadcrumbs.of("$root/Download/a b", root)
        assertEquals(listOf(root, "$root/Download", "$root/Download/a b"), crumbs.map { it.path })
        assertEquals("a b", crumbs.last().label)
    }

    @Test
    fun siblingWithSamePrefixIsOutsideRoot() {
        val crumbs = Breadcrumbs.of("/storage/emulated/01", root)
        assertEquals(listOf("/", "/storage", "/storage/emulated", "/storage/emulated/01"), crumbs.map { it.path })
    }
}
