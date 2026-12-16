package com.example.medicalatlascontrol

import com.example.medicalatlascontrol.domain.ScenarioEvent
import com.example.medicalatlascontrol.domain.demoScenarios
import org.junit.Assert.*
import org.junit.Test

class CatalogUpdateTest {
    private val first = demoScenarios.first()
    private val second = demoScenarios[1]
    private val state = ControlState(screen = Screen.Detail, catalog = listOf(first),
        selected = first, active = first, pending = ScenarioEvent.Stop, query = "test",
        note = "draft", onlyFavorites = true, favorites = setOf(first.id), cachedAt = 1L)

    @Test fun replacesDetailsAndActiveWithoutLosingLocalEdits() {
        val edited = first.copy(title = "Updated")
        val next = state.copy(busy = true).withCatalog(listOf(second, edited), 2L)
        assertEquals(state.copy(busy = true, selected = edited, active = edited, pending = null,
            catalog = listOf(edited, second), cachedAt = 2L), next)
    }

    @Test fun removedSelectionClosesDetailEvenForEmptyCatalog() {
        val next = state.withCatalog(emptyList(), 3L)
        assertEquals(Screen.Catalog, next.screen)
        assertNull(next.active)
        assertNull(next.selected)
        assertNull(next.pending)
        assertTrue(next.catalog.isEmpty())
    }

    @Test fun identicalRefreshPreservesConfirmationAndOrder() {
        val old = state.copy(catalog = listOf(first, second))
        assertEquals(old.copy(cachedAt = 4L), old.withCatalog(listOf(second, first), 4L))
    }

    @Test fun offlineRefreshNeverEnablesCommands() {
        val next = state.copy(offline = true, connected = false, screen = Screen.Catalog)
            .withCatalog(listOf(second), 2L)
        assertEquals(listOf(second), next.catalog)
        assertTrue(next.offline)
        assertFalse(next.connected)
    }
}
