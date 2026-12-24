package com.shinmanager.app.feature.files.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class TabSetTest {

    @Test
    fun navigateChangesOnlyTheActiveTab() {
        val tabs = TabSet(listOf("/a", "/b"), active = 1).navigate("/c")
        assertEquals(listOf("/a", "/c"), tabs.paths)
        assertEquals("/c", tabs.current)
    }

    @Test
    fun openNewDuplicatesCurrentAndActivatesIt() {
        val tabs = TabSet(listOf("/a")).openNew()
        assertEquals(listOf("/a", "/a"), tabs.paths)
        assertEquals(1, tabs.active)
        assertEquals(listOf("/a", "/a", "/x"), tabs.openNew("/x").paths)
    }

    @Test
    fun lastTabCannotBeClosed() {
        val tabs = TabSet(listOf("/a"))
        assertEquals(tabs, tabs.close())
    }

    @Test
    fun closingKeepsActiveIndexValid() {
        val three = TabSet(listOf("/a", "/b", "/c"), active = 1)
        assertEquals(0, three.close(0).active) // tab di kiri yang aktif ditutup: indeks bergeser
        assertEquals("/b", three.close(0).current)
        assertEquals("/c", three.close(1).current) // menutup yang aktif: pindah ke kanan
        assertEquals("/b", three.close(2).current) // menutup di kanan: aktif tetap

        val last = TabSet(listOf("/a", "/b"), active = 1).close(1)
        assertEquals("/a", last.current) // aktif paling kanan ditutup: pindah ke kiri
    }

    @Test
    fun reopenRestoresMostRecentlyClosedFirst() {
        val tabs = TabSet(listOf("/a", "/b", "/c")).close(2).close(1)
        assertEquals(listOf("/c", "/b"), tabs.closed)
        val reopened = tabs.reopenClosed()
        assertEquals(listOf("/a", "/b"), reopened.paths)
        assertEquals("/b", reopened.current)
        assertEquals(listOf("/c"), reopened.closed)
    }

    @Test
    fun reopenWithNothingClosedIsNoOp() {
        val tabs = TabSet(listOf("/a"))
        assertEquals(tabs, tabs.reopenClosed())
    }

    @Test
    fun closedHistoryIsCapped() {
        var tabs = TabSet((1..20).map { "/$it" })
        repeat(15) { tabs = tabs.close(0) }
        assertEquals(TabSet.MAX_CLOSED, tabs.closed.size)
    }

    @Test
    fun invalidConstructionIsRejected() {
        assertThrows(IllegalArgumentException::class.java) { TabSet(emptyList()) }
        assertThrows(IllegalArgumentException::class.java) { TabSet(listOf("/a"), active = 3) }
    }

    @Test
    fun selectIgnoresOutOfRange() {
        val tabs = TabSet(listOf("/a", "/b"))
        assertEquals(tabs, tabs.select(5))
        assertEquals(1, tabs.select(1).active)
    }
}
