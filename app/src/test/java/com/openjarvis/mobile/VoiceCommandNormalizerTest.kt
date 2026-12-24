package com.openjarvis.mobile

import org.junit.Assert.assertEquals
import org.junit.Test

class VoiceCommandNormalizerTest {
    @Test
    fun goodbyePhraseIsRecognizedOnlyAsAStandalonePhrase() {
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Пока, Джарвис!"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("До свидания, Джарвис"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Джарвис, отдохни"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Отдохни, Джарвис"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Отдохни"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Привет, Джарвис, отдохни"))
        assertEquals(true, VoiceCommandNormalizer.isGoodbye("Сау бол, Джарвис"))
        assertEquals(false, VoiceCommandNormalizer.isGoodbye("Пока не выключай музыку"))
        assertEquals(false, VoiceCommandNormalizer.isGoodbye("Пока"))
        assertEquals(false, VoiceCommandNormalizer.isGoodbye("Джарвис, отдохни музыку"))
    }

    @Test
    fun tvAndMovieNaturalPhrasesResolveToTheirApps() {
        listOf("Включи ТВ", "Включи канал", "Включи каналы", "Открой OTTPlayer").forEach {
            assertEquals(VoiceCommandAction.TV_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
        listOf("Включи кино", "Включи фильм", "Включи фильмы", "Открой Zona", "Запусти Lift").forEach {
            assertEquals("Movie phrase failed: $it -> ${VoiceCommandNormalizer.normalize(it)}", VoiceCommandAction.MOVIES_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(it)))
        }
    }

    @Test
    fun allApprovedCommandsAreRecognized() {
        val commands = listOf(
            "Включить радио", "Включить ТВ", "Включить кино", "Включить Bluetooth музыку", "Включить телефон",
            "Включить навигатор", "Выключить радио", "Выключить Bluetooth музыку",
            "Выключить телефон", "Выключить навигатор", "Включить YouTube",
            "Выключить YouTube", "Главный экран", "Разделение экрана",
            "Предыдущая песня", "Следующая песня", "Следующий канал", "Предыдущий канал", "Увеличить громкость",
            "Уменьшить громкость", "Воспроизвести", "Остановить воспроизведение",
            "Выключить экран", "Включить экран", "Включить камеру",
            "Выключить камеру", "Принять", "Отменить", "Включить звук",
            "Выключить звук", "Увеличить яркость", "Уменьшить яркость",
            "Максимальная яркость", "Минимальная яркость", "Давление в шинах",
            "Включить музыку", "Выключить музыку"
        )
        assertEquals(37, commands.size)
        commands.forEach { command ->
            assertEquals(command.lowercase().replace('ё', 'е'), VoiceCommandNormalizer.normalize(command))
        }
    }

    @Test
    fun normalizesCommonRussianSpeechVariants() {
        assertEquals("включить bluetooth музыку", VoiceCommandNormalizer.normalize("  ВКЛЮЧИТЬ   блютуз музыку!!! "))
        assertEquals("включить youtube", VoiceCommandNormalizer.normalize("Открой ютуб"))
        assertEquals("главный экран", VoiceCommandNormalizer.normalize("ДОМОЙ"))
        assertEquals("уменьшить громкость", VoiceCommandNormalizer.normalize("Тише"))
        assertEquals("отменить", VoiceCommandNormalizer.normalize("ОТМЕНА"))
    }

    @Test
    fun naturalNavigationPhrasesResolveToNavigatorAction() {
        listOf(
            "Включить навигацию",
            "Включи навигацию",
            "Открой навигацию",
            "Запусти навигацию",
            "Навигаторды қос",
            "Навигацияны қос"
        ).forEach { phrase ->
            assertEquals(
                "Navigation phrase failed: $phrase",
                VoiceCommandAction.NAVIGATOR_ON,
                VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(phrase))
            )
        }
    }

    @Test
    fun homeScreenAndDesktopPhrasesResolveToHomeAction() {
        listOf(
            "Главный экран",
            "Домой",
            "На главный рабочий стол",
            "Рабочий стол",
            "Верни на рабочий стол",
            "Басты экран",
            "Жұмыс үстеліне"
        ).forEach { phrase ->
            assertEquals(
                "Home phrase failed: $phrase",
                VoiceCommandAction.HOME,
                VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(phrase))
            )
        }
    }

    @Test
    fun naturalMusicAndYoutubePhrasesResolveToApprovedActions() {
        assertEquals(VoiceCommandAction.MUSIC_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, включи музыку")))
        assertEquals(VoiceCommandAction.YOUTUBE_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включи ютуб")))
    }

    @Test
    fun stripsWakeWordBeforeResolvingNaturalCommand() {
        assertEquals("включить музыку", VoiceCommandNormalizer.normalize("Джарвис, включи музыку"))
        assertEquals(VoiceCommandAction.MUSIC_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, включи музыку")))
    }

    @Test
    fun preservesUnknownCommandTextWithoutInventingAnAction() {
        val normalized = VoiceCommandNormalizer.normalize(" Открой   калькулятор! ")
        assertEquals("открой калькулятор", normalized)
        assertEquals(null, VoiceCommandRouter.resolve(normalized))
    }

    @Test
    fun everyApprovedCommandHasExactlyOneAction() {
        val commands = listOf(
            "Включить радио", "Включить ТВ", "Включить кино", "Включить Bluetooth музыку", "Включить телефон",
            "Включить навигатор", "Выключить радио", "Выключить Bluetooth музыку",
            "Выключить телефон", "Выключить навигатор", "Включить YouTube",
            "Выключить YouTube", "Главный экран", "Разделение экрана",
            "Предыдущая песня", "Следующая песня", "Следующий канал", "Предыдущий канал", "Увеличить громкость",
            "Уменьшить громкость", "Воспроизвести", "Остановить воспроизведение",
            "Выключить экран", "Включить экран", "Включить камеру",
            "Выключить камеру", "Принять", "Отменить", "Включить звук",
            "Выключить звук", "Увеличить яркость", "Уменьшить яркость",
            "Максимальная яркость", "Минимальная яркость", "Давление в шинах",
            "Включить музыку", "Выключить музыку"
        )
        val actions = commands.map { command ->
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(command))
        }
        assertEquals(commands.size, actions.count { it != null })
        assertEquals(37, actions.toSet().size)
    }

    @Test
    fun approvedCommandAliasesReachTheSameAction() {
        assertEquals(
            VoiceCommandRouter.resolve("включить bluetooth музыку"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включи музыку по блютуз"))
        )
        assertEquals(
            VoiceCommandRouter.resolve("включить youtube"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Открой ютуб"))
        )
        assertEquals(
            VoiceCommandRouter.resolve("выключить экран"),
            VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Погаси экран"))
        )
    }
}

class AddedMusicVoiceCommandsTest {
    @Test fun newMusicCommandsResolveToMediaActions() {
        assertEquals(VoiceCommandAction.MUSIC_ON, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Включить музыку")))
        assertEquals(VoiceCommandAction.MUSIC_OFF, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Выключить музыку")))
        assertEquals(VoiceCommandAction.NEXT_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Следующая песня")))
        assertEquals(VoiceCommandAction.PREVIOUS_TRACK, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Предыдущая песня")))
    }

    @Test fun naturalTrackPhrasesResolveToTheSameMediaActions() {
        listOf(
            "Джарвис, следующая песня",
            "Следующий трек",
            "Переключи песню вперёд",
            "Включи следующую песню"
        ).forEach { phrase ->
            assertEquals("Next-track phrase failed: $phrase", VoiceCommandAction.NEXT_TRACK,
                VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(phrase)))
        }
        listOf(
            "Джарвис, предыдущая песня",
            "Предыдущий трек",
            "Верни предыдущую песню",
            "Переключи песню назад"
        ).forEach { phrase ->
            assertEquals("Previous-track phrase failed: $phrase", VoiceCommandAction.PREVIOUS_TRACK,
                VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(phrase)))
        }
    }
}

class KazakhVoiceAliasesTest {
    @Test
    fun kazakhCommandPhrasesNormalizeToExistingRussianActionIds() {
        val pairs = mapOf(
            "теледидарды қос" to "включить тв",
            "арналарды қос" to "включить тв",
            "киноны қос" to "включить кино",
            "фильмдерді қос" to "включить кино",
            "радионы қос" to "включить радио",
            "bluetooth музыкасын қос" to "включить bluetooth музыку",
            "телефонды қос" to "включить телефон",
            "навигаторды қос" to "включить навигатор",
            "радионы өшір" to "выключить радио",
            "bluetooth музыкасын өшір" to "выключить bluetooth музыку",
            "телефонды өшір" to "выключить телефон",
            "навигаторды өшір" to "выключить навигатор",
            "ютубты қос" to "включить youtube",
            "ютубты өшір" to "выключить youtube",
            "басты экран" to "главный экран",
            "экранды бөл" to "разделение экрана",
            "алдыңғы ән" to "предыдущая песня",
            "келесі ән" to "следующая песня",
            "дыбысты көтер" to "увеличить громкость",
            "дыбысты азайт" to "уменьшить громкость",
            "ойнат" to "воспроизвести",
            "ойнатуды тоқтат" to "остановить воспроизведение",
            "экранды өшір" to "выключить экран",
            "экранды қос" to "включить экран",
            "камераны қос" to "включить камеру",
            "камераны өшір" to "выключить камеру",
            "қабылда" to "принять",
            "болдырма" to "отменить",
            "дыбысты қос" to "включить звук",
            "дыбысты өшір" to "выключить звук",
            "жарықтықты арттыр" to "увеличить яркость",
            "жарықтықты азайт" to "уменьшить яркость",
            "ең жоғары жарықтық" to "максимальная яркость",
            "ең төмен жарықтық" to "минимальная яркость",
            "шиналардағы қысым" to "давление в шинах"
        )
        assertEquals(35, pairs.size)
        pairs.forEach { (kazakh, russianCanonical) ->
            assertEquals(russianCanonical, VoiceCommandNormalizer.normalize(kazakh))
            assertEquals(
                VoiceCommandRouter.resolve(russianCanonical),
                VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize(kazakh))
            )
        }
    }
}

class OttPlayerChannelVoiceCommandsTest {
    @Test fun channelCommandsRouteToDedicatedActions() {
        assertEquals(VoiceCommandAction.NEXT_CHANNEL, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, следующий канал")))
        assertEquals(VoiceCommandAction.PREVIOUS_CHANNEL, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Джарвис, предыдущий канал")))
        assertEquals(VoiceCommandAction.NEXT_CHANNEL, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Переключи на следующий канал")))
        assertEquals(VoiceCommandAction.PREVIOUS_CHANNEL, VoiceCommandRouter.resolve(VoiceCommandNormalizer.normalize("Предыдущий телеканал")))
    }
}


class NavigationAppCatalogTest {
    @Test
    fun navigationOptionsContainTheFiveRequestedAppsIncludingMapsMe() {
        assertEquals(
            listOf("Google Карты", "Яндекс Навигатор", "2ГИС", "Navitel", "MAPS.ME"),
            NavigationAppCatalog.options.map { it.label }
        )
        assertEquals("com.mapswithme.maps.pro", NavigationAppCatalog.get("maps_me").packageNames.single())
    }
}
