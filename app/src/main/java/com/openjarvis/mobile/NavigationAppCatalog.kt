package com.openjarvis.mobile

/** Stable IDs and package/launcher-label fallbacks for the user's preferred navigation app. */
internal object NavigationAppCatalog {
    data class Option(
        val id: String,
        val label: String,
        val packageNames: List<String>,
        val launcherLabels: List<String>
    )

    val options = listOf(
        Option("google_maps", "Google Карты", listOf("com.google.android.apps.maps"), listOf("Google Maps", "Google Карты", "Карты")),
        Option("yandex_navigator", "Яндекс Навигатор", listOf("ru.yandex.yandexnavi"), listOf("Яндекс Навигатор", "Yandex Navigator")),
        Option("2gis", "2ГИС", listOf("ru.dublgis.dgismobile"), listOf("2ГИС", "2GIS")),
        Option("navitel", "Navitel", listOf("com.navitel", "com.navitel.navigator", "com.navitel.navigation"), listOf("Navitel", "Navitel Navigator", "Навител", "Навител Навигатор")),
        Option("maps_me", "MAPS.ME", listOf("com.mapswithme.maps.pro"), listOf("MAPS.ME", "Maps.me", "MapsWithMe"))
    )

    fun get(id: String): Option = options.firstOrNull { it.id == id } ?: options.first()
}
