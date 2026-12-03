package com.openjarvis.mobile

/**
 * Deterministic dispatch table for the user's fixed command set.
 * No LLM, network connection, or free-form parser is involved in these actions.
 */
enum class VoiceCommandAction {
    RADIO_ON, BLUETOOTH_MUSIC_ON, PHONE_ON, NAVIGATOR_ON,
    RADIO_OFF, BLUETOOTH_MUSIC_OFF, PHONE_OFF, NAVIGATOR_OFF,
    YOUTUBE_ON, YOUTUBE_OFF, HOME, SPLIT_SCREEN,
    PREVIOUS_TRACK, NEXT_TRACK, VOLUME_UP, VOLUME_DOWN,
    PLAY, STOP, SCREEN_OFF, SCREEN_ON, CAMERA_ON, CAMERA_OFF,
    ACCEPT, CANCEL, SOUND_ON, SOUND_OFF, BRIGHTNESS_UP,
    BRIGHTNESS_DOWN, BRIGHTNESS_MAX, BRIGHTNESS_MIN, TIRE_PRESSURE,
    TV_OPEN, TV_CLOSE, MOVIES_OPEN, MOVIES_CLOSE
}

object VoiceCommandRouter {
    private val actions = mapOf(
        "включить радио" to VoiceCommandAction.RADIO_ON,
        "включить bluetooth музыку" to VoiceCommandAction.BLUETOOTH_MUSIC_ON,
        "включить телефон" to VoiceCommandAction.PHONE_ON,
        "включить навигатор" to VoiceCommandAction.NAVIGATOR_ON,
        "выключить радио" to VoiceCommandAction.RADIO_OFF,
        "выключить bluetooth музыку" to VoiceCommandAction.BLUETOOTH_MUSIC_OFF,
        "выключить телефон" to VoiceCommandAction.PHONE_OFF,
        "выключить навигатор" to VoiceCommandAction.NAVIGATOR_OFF,
        "включить youtube" to VoiceCommandAction.YOUTUBE_ON,
        "выключить youtube" to VoiceCommandAction.YOUTUBE_OFF,
        "главный экран" to VoiceCommandAction.HOME,
        "разделение экрана" to VoiceCommandAction.SPLIT_SCREEN,
        "предыдущая песня" to VoiceCommandAction.PREVIOUS_TRACK,
        "следующая песня" to VoiceCommandAction.NEXT_TRACK,
        "увеличить громкость" to VoiceCommandAction.VOLUME_UP,
        "уменьшить громкость" to VoiceCommandAction.VOLUME_DOWN,
        "воспроизвести" to VoiceCommandAction.PLAY,
        "остановить воспроизведение" to VoiceCommandAction.STOP,
        "выключить экран" to VoiceCommandAction.SCREEN_OFF,
        "включить экран" to VoiceCommandAction.SCREEN_ON,
        "включить камеру" to VoiceCommandAction.CAMERA_ON,
        "выключить камеру" to VoiceCommandAction.CAMERA_OFF,
        "принять" to VoiceCommandAction.ACCEPT,
        "отменить" to VoiceCommandAction.CANCEL,
        "включить звук" to VoiceCommandAction.SOUND_ON,
        "выключить звук" to VoiceCommandAction.SOUND_OFF,
        "увеличить яркость" to VoiceCommandAction.BRIGHTNESS_UP,
        "уменьшить яркость" to VoiceCommandAction.BRIGHTNESS_DOWN,
        "максимальная яркость" to VoiceCommandAction.BRIGHTNESS_MAX,
        "минимальная яркость" to VoiceCommandAction.BRIGHTNESS_MIN,
        "давление в шинах" to VoiceCommandAction.TIRE_PRESSURE,
        "открыть телевизор" to VoiceCommandAction.TV_OPEN,
        "закрыть телевизор" to VoiceCommandAction.TV_CLOSE,
        "открыть фильмы" to VoiceCommandAction.MOVIES_OPEN,
        "закрыть фильмы" to VoiceCommandAction.MOVIES_CLOSE
    )

    fun resolve(normalizedCommand: String): VoiceCommandAction? = actions[normalizedCommand]

    fun supportedCommands(): Set<String> = actions.keys
}
