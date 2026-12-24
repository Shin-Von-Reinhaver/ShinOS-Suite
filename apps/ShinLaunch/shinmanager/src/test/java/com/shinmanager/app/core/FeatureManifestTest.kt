package com.shinmanager.app.core

import com.shinmanager.app.core.feature.FeatureManifest
import com.shinmanager.app.core.feature.FeatureStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FeatureManifestTest {

    @Test
    fun featureIdsAreUnique() {
        val ids = FeatureManifest.features.map { it.id }
        assertEquals(ids.size, ids.toSet().size)
    }

    @Test
    fun doneRequiresTestReference() {
        val violations = FeatureManifest.features
            .filter { it.status == FeatureStatus.DONE && it.testRef.isNullOrBlank() }
            .map { it.id }
        assertTrue("Fitur DONE tanpa testRef: $violations", violations.isEmpty())
    }

    @Test
    fun countsCoverEveryFeature() {
        val counts = FeatureManifest.countsByStatus()
        assertEquals(FeatureManifest.features.size, counts.values.sum())
    }

    @Test
    fun thirteenMainScreensAreListed() {
        val screens = FeatureManifest.features.count { it.id.startsWith("screen.") }
        assertEquals(13, screens)
    }
}
