package com.example.roadsignai

data class AppStrings(
    val appName: String,
    val btnStart: String,
    val btnHistory: String,
    val btnSettings: String,
    val btnBack: String,
    val titleCamera: String,
    val titleHistory: String,
    val titleSettings: String,
    val btnStop: String,
    val btnTestVoice: String,
    val voiceLabel: String,
    val thresholdLabel: String,
    val languageLabel: String,
    val photoVoiceLabel: String,
    val emptyHistory: String,
    val confidence: String,
    val time: String,
    val countryLabel: String
)

val StringsRu = AppStrings(
    appName = "RoadSign AI",
    btnStart = "Начать распознавание",
    btnHistory = "История",
    btnSettings = "Настройки",
    btnBack = "← Назад",
    titleCamera = "Камера",
    titleHistory = "История",
    titleSettings = "Настройки",
    btnStop = "Стоп",
    btnTestVoice = "Тест голоса",
    voiceLabel = "Голос",
    thresholdLabel = "Порог уверенности:",
    languageLabel = "Язык:",
    photoVoiceLabel = "Озвучивать результаты фото",
    emptyHistory = "Пока нет распознанных знаков",
    confidence = "Уверенность:",
    time = "Время:",
    countryLabel = "Страна знаков:"
)

val StringsEn = AppStrings(
    appName = "RoadSign AI",
    btnStart = "Start Recognition",
    btnHistory = "History",
    btnSettings = "Settings",
    btnBack = "← Back",
    titleCamera = "Camera",
    titleHistory = "History",
    titleSettings = "Settings",
    btnStop = "Stop",
    btnTestVoice = "Test Voice",
    voiceLabel = "Voice",
    thresholdLabel = "Confidence Threshold:",
    languageLabel = "Language:",
    photoVoiceLabel = "Speak photo results",
    emptyHistory = "No recognized signs yet",
    confidence = "Confidence:",
    time = "Time:",
    countryLabel = "Signs Country:"
)