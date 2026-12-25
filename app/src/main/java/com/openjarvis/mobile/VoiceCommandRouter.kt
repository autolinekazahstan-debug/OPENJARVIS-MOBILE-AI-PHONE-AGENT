package com.openjarvis.mobile

/**
 * Deterministic dispatch table for the user's approved Russian voice commands.
 * No LLM, network connection, or free-form parser is involved in these actions.
 */
enum class VoiceCommandAction {
    RADIO_ON, BLUETOOTH_MUSIC_ON, PHONE_ON, NAVIGATOR_ON,
    RADIO_OFF, BLUETOOTH_MUSIC_OFF, PHONE_OFF, NAVIGATOR_OFF,
    YOUTUBE_ON, YOUTUBE_OFF, TV_ON, MOVIES_ON, HOME, SPLIT_SCREEN,
    MUSIC_ON, MUSIC_OFF, PREVIOUS_TRACK, NEXT_TRACK, NEXT_CHANNEL, PREVIOUS_CHANNEL,
    VOLUME_UP, VOLUME_DOWN, PLAY, STOP, SCREEN_OFF, SCREEN_ON,
    CAMERA_ON, CAMERA_OFF, ACCEPT, CANCEL, SOUND_ON, SOUND_OFF,
    BRIGHTNESS_UP, BRIGHTNESS_DOWN, BRIGHTNESS_MAX, BRIGHTNESS_MIN, TIRE_PRESSURE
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
        "включить тв" to VoiceCommandAction.TV_ON,
        "включить телевидение" to VoiceCommandAction.TV_ON,
        "открыть ottplayer" to VoiceCommandAction.TV_ON,
        "открыть телевизор" to VoiceCommandAction.TV_ON,
        "включить каналы" to VoiceCommandAction.TV_ON,
        "включить кино" to VoiceCommandAction.MOVIES_ON,
        "открыть кино" to VoiceCommandAction.MOVIES_ON,
        "запустить кино" to VoiceCommandAction.MOVIES_ON,
        "выключить youtube" to VoiceCommandAction.YOUTUBE_OFF,
        "главный экран" to VoiceCommandAction.HOME,
        "разделение экрана" to VoiceCommandAction.SPLIT_SCREEN,
        "включить музыку" to VoiceCommandAction.MUSIC_ON,
        "включи музыку" to VoiceCommandAction.MUSIC_ON,
        "открой музыку" to VoiceCommandAction.MUSIC_ON,
        "включить музыкальный плеер" to VoiceCommandAction.MUSIC_ON,
        "включи музыкальный плеер" to VoiceCommandAction.MUSIC_ON,
        "открой музыкальный плеер" to VoiceCommandAction.MUSIC_ON,
        "запусти музыкальный плеер" to VoiceCommandAction.MUSIC_ON,
        "музыкальный плеер" to VoiceCommandAction.MUSIC_ON,
        "выключить музыку" to VoiceCommandAction.MUSIC_OFF,
        "выключи музыку" to VoiceCommandAction.MUSIC_OFF,
        "предыдущая песня" to VoiceCommandAction.PREVIOUS_TRACK,
        "следующая песня" to VoiceCommandAction.NEXT_TRACK,
        "следующий канал" to VoiceCommandAction.NEXT_CHANNEL,
        "предыдущий канал" to VoiceCommandAction.PREVIOUS_CHANNEL,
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
        "давление в шинах" to VoiceCommandAction.TIRE_PRESSURE
    )

    fun resolve(normalizedCommand: String): VoiceCommandAction? = actions[normalizedCommand]
    fun supportedCommands(): Set<String> = actions.keys
}
