package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAppCatalogTest {
    @Test
    fun exposesAllRequestedNavigationChoices() {
        assertEquals(
            listOf("google_maps", "yandex_navigator", "2gis", "navitel", "maxi"),
            NavigationAppCatalog.options.map { it.id }
        )
    }

    @Test
    fun mapsKnownAppsToTheirAndroidPackages() {
        assertTrue(NavigationAppCatalog.get("google_maps").packageNames.contains("com.google.android.apps.maps"))
        assertTrue(NavigationAppCatalog.get("yandex_navigator").packageNames.contains("ru.yandex.yandexnavi"))
        assertTrue(NavigationAppCatalog.get("2gis").packageNames.contains("ru.dublgis.dgismobile"))
        assertTrue(NavigationAppCatalog.get("navitel").packageNames.contains("com.navitel"))
    }

    @Test
    fun maxiCanBeFoundByItsLauncherLabel() {
        val maxi = NavigationAppCatalog.get("maxi")
        assertTrue(maxi.packageNames.isEmpty())
        assertTrue(maxi.launcherLabels.any { it.equals("Maxi", ignoreCase = true) })
    }

    @Test
    fun unknownPreferenceFallsBackToGoogleMaps() {
        assertEquals("google_maps", NavigationAppCatalog.get("not-a-navigation-app").id)
    }
}
