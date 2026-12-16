package com.example.medicalatlascontrol.ui

import org.junit.Assert.*
import org.junit.Test

class AnatomyIllustrationTest {
    @Test fun heartScenariosHaveIllustration() {
        listOf("cardiac", "orientation", "variation", "demo_ventricles").forEach {
            assertEquals(AnatomyIllustration.HEART, illustrationForScenario(it))
        }
    }
    @Test fun coronaryHasOwnIllustration() {
        assertEquals(AnatomyIllustration.CORONARY, illustrationForScenario("demo_coronary"))
    }
    @Test fun aortaHasOwnIllustration() {
        assertEquals(AnatomyIllustration.AORTA, illustrationForScenario("demo_aorta"))
        assertEquals(AnatomyIllustration.AORTA, illustrationForScenario("demo_arch"))
    }
    @Test fun unknownScenarioDoesNotGetUnrelatedImage() {
        assertNull(illustrationForScenario("unrecognized"))
        assertNull(illustrationForScenario(""))
    }
}
