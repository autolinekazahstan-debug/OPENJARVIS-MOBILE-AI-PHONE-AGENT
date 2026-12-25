package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NavigationAppCatalogTest {
    @Test
    fun exposesAllFiveRequestedNavigationChoices() {
        assertEquals(
            listOf("google_maps", "yandex_navigator", "2gis", "navitel", "maps_me"),
            NavigationAppCatalog.options.map { it.id }
        )
        assertEquals(
            listOf("Google Карты", "Яндекс Навигатор", "2ГИС", "Navitel", "MAPS.ME"),
            NavigationAppCatalog.options.map { it.label }
        )
    }

    @Test
    fun mapsKnownAppsToTheirAndroidPackages() {
        assertTrue(NavigationAppCatalog.get("google_maps").packageNames.contains("com.google.android.apps.maps"))
        assertTrue(NavigationAppCatalog.get("yandex_navigator").packageNames.contains("ru.yandex.yandexnavi"))
        assertTrue(NavigationAppCatalog.get("2gis").packageNames.contains("ru.dublgis.dgismobile"))
        assertTrue(NavigationAppCatalog.get("navitel").packageNames.contains("com.navitel"))
        assertEquals("com.mapswithme.maps.pro", NavigationAppCatalog.get("maps_me").packageNames.single())
    }

    @Test
    fun unknownPreferenceFallsBackToGoogleMaps() {
        assertEquals("google_maps", NavigationAppCatalog.get("not-a-navigation-app").id)
    }
}
