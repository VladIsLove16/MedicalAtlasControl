package com.example.medicalatlascontrol.domain

import org.junit.Assert.*
import org.junit.Test

class ScenarioRulesTest {
    private val cardiac = demoScenarios.first { it.id == "cardiac" }
    private val orientation = demoScenarios.first { it.id == "orientation" }

    private fun allowed(state: RunState, event: ScenarioEvent, scenario: Scenario? = cardiac,
                        connected: Boolean = true) =
        ScenarioRules.allowed(state, scenario, connected, event)

    @Test fun endpointValid() = assertTrue(ScenarioRules.validEndpoint("192.168.1.10", "8080"))
    @Test fun endpointOctetBoundaries() = assertTrue(ScenarioRules.validEndpoint("0.255.0.255", "1"))
    @Test fun endpointPortMaximum() = assertTrue(ScenarioRules.validEndpoint("10.0.0.1", "65535"))
    @Test fun endpointPortZero() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", "0"))
    @Test fun endpointPortTooLarge() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", "65536"))
    @Test fun endpointPortOverflow() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", "99999999999"))
    @Test fun endpointPortBlank() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", ""))
    @Test fun endpointPortNotNumeric() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1", "8O80"))
    @Test fun endpointOctetTooLarge() = assertFalse(ScenarioRules.validEndpoint("10.0.0.256", "8080"))
    @Test fun endpointNegativeOctet() = assertFalse(ScenarioRules.validEndpoint("10.0.0.-1", "8080"))
    @Test fun endpointMissingOctet() = assertFalse(ScenarioRules.validEndpoint("10.0.1", "8080"))
    @Test fun endpointExtraOctet() = assertFalse(ScenarioRules.validEndpoint("10.0.0.1.2", "8080"))
    @Test fun endpointEmptyOctet() = assertFalse(ScenarioRules.validEndpoint("10..0.1", "8080"))
    @Test fun endpointHostnameNotSupported() = assertFalse(ScenarioRules.validEndpoint("localhost", "8080"))
    @Test fun endpointWhitespaceRejected() = assertFalse(ScenarioRules.validEndpoint(" 10.0.0.1", "8080"))

    @Test fun disconnectedBlocksAllCommands() {
        for (state in RunState.entries)
            for (event in ScenarioEvent.entries)
                assertFalse(allowed(state, event, connected = false))
    }
    @Test fun noScenarioBlocksAllCommands() {
        for (state in RunState.entries)
            for (event in ScenarioEvent.entries)
                assertFalse(allowed(state, event, scenario = null))
    }
    @Test fun startFromReady() = assertTrue(allowed(RunState.Ready, ScenarioEvent.Start))
    @Test fun startFromFinished() = assertTrue(allowed(RunState.Finished, ScenarioEvent.Start))
    @Test fun duplicateStartBlocked() = assertFalse(allowed(RunState.Running, ScenarioEvent.Start))
    @Test fun startWhilePausedBlocked() = assertFalse(allowed(RunState.Paused, ScenarioEvent.Start))
    @Test fun pauseOnlyWhenRunning() {
        for (state in RunState.entries)
            assertEquals(state == RunState.Running, allowed(state, ScenarioEvent.Pause))
    }
    @Test fun resumeOnlyWhenPaused() {
        for (state in RunState.entries)
            assertEquals(state == RunState.Paused, allowed(state, ScenarioEvent.Resume))
    }
    @Test fun stopOnlyDuringSession() {
        for (state in RunState.entries)
            assertEquals(state in listOf(RunState.Running, RunState.Paused), allowed(state, ScenarioEvent.Stop))
    }
    @Test fun restartOnlyDuringSession() {
        for (state in RunState.entries)
            assertEquals(state in listOf(RunState.Running, RunState.Paused), allowed(state, ScenarioEvent.Restart))
    }
    @Test fun eventOnlyWhenRunning() {
        for (state in RunState.entries)
            assertEquals(state == RunState.Running, allowed(state, ScenarioEvent.VesselDamage))
    }
    @Test fun unsupportedEventBlocked() =
        assertFalse(allowed(RunState.Running, ScenarioEvent.BloodPressureIncrease, orientation))
    @Test fun supportedEventAllowed() =
        assertTrue(allowed(RunState.Running, ScenarioEvent.Arrhythmia, orientation))
    @Test fun startChangesState() = assertEquals(RunState.Running, ScenarioRules.next(RunState.Ready, ScenarioEvent.Start))
    @Test fun pauseChangesState() = assertEquals(RunState.Paused, ScenarioRules.next(RunState.Running, ScenarioEvent.Pause))
    @Test fun resumeChangesState() = assertEquals(RunState.Running, ScenarioRules.next(RunState.Paused, ScenarioEvent.Resume))
    @Test fun restartChangesState() = assertEquals(RunState.Running, ScenarioRules.next(RunState.Paused, ScenarioEvent.Restart))
    @Test fun stopChangesState() = assertEquals(RunState.Finished, ScenarioRules.next(RunState.Paused, ScenarioEvent.Stop))
    @Test fun complicationKeepsState() {
        for (event in cardiac.events)
            assertEquals(RunState.Running, ScenarioRules.next(RunState.Running, event))
    }
    @Test fun emptySearchReturnsAll() = assertEquals(demoScenarios, ScenarioRules.filter(demoScenarios, "", emptySet(), false))
    @Test fun searchIgnoresCaseAndOuterSpaces() =
        assertEquals(listOf(cardiac), ScenarioRules.filter(demoScenarios, "  КАРДИОХИРУРГИЧЕСКИЙ  ", emptySet(), false))
    @Test fun searchMatchesDescription() =
        assertEquals(listOf(orientation), ScenarioRules.filter(demoScenarios, "ключевых структур", emptySet(), false))
    @Test fun searchNoMatches() =
        assertTrue(ScenarioRules.filter(demoScenarios, "xyz", emptySet(), false).isEmpty())
    @Test fun favoritesOnly() =
        assertEquals(listOf(orientation), ScenarioRules.filter(demoScenarios, "", setOf(orientation.id), true))
    @Test fun favoritesAndQueryCombined() =
        assertTrue(ScenarioRules.filter(demoScenarios, "Кардиохирургический", setOf(orientation.id), true).isEmpty())
    @Test fun favoritesEmpty() =
        assertTrue(ScenarioRules.filter(demoScenarios, "", emptySet(), true).isEmpty())
    @Test fun criticalEventsRequireConfirmation() {
        for (event in cardiac.events + listOf(ScenarioEvent.Stop, ScenarioEvent.Restart))
            assertTrue(event.requiresConfirmation)
    }
    @Test fun routineCommandsDoNotRequireConfirmation() {
        for (event in listOf(ScenarioEvent.Start, ScenarioEvent.Pause, ScenarioEvent.Resume))
            assertFalse(event.requiresConfirmation)
    }
    @Test fun russianYoMatchesYe() =
        assertTrue(ScenarioRules.filter(demoScenarios, "легочный ствол", emptySet(), false)
            .any { it.id == "demo_pulmonary" })
    @Test fun russianUppercaseYoMatches() =
        assertTrue(ScenarioRules.filter(demoScenarios, "ЛЁГОЧНЫЙ", emptySet(), false)
            .any { it.id == "demo_pulmonary" })
    @Test fun russianWordsInAnyOrder() =
        assertTrue(ScenarioRules.filter(demoScenarios, "ствол   легочный", emptySet(), false)
            .any { it.id == "demo_pulmonary" })
    @Test fun russianMissingWordDoesNotMatch() =
        assertTrue(ScenarioRules.filter(demoScenarios, "аорта невозможныйзапрос", emptySet(), false).isEmpty())
    @Test fun demoCatalogHasScrollableSize() = assertEquals(18, demoScenarios.size)
    @Test fun scenarioIdsUnique() =
        assertEquals(demoScenarios.size, demoScenarios.map { it.id }.distinct().size)
}
