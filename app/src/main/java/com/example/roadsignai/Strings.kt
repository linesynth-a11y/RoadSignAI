package com.example.roadsignai

data class AppStrings(
    val appName: String,
    val btnStart: String,
    val btnUploadPhoto: String,
    val btnPhoto: String,
    val btnHistory: String,
    val btnSettings: String,
    val btnBack: String,
    val titleCamera: String,
    val titleHistory: String,
    val titleSettings: String,
    val titlePhoto: String,
    val btnStop: String,
    val btnTestVoice: String,
    val voiceLabel: String,
    val thresholdLabel: String,
    val languageLabel: String,
    val emptyHistory: String,
    val confidence: String,
    val time: String
)

val StringsRu = AppStrings(
    appName = "RoadSign AI",
    btnStart = "Начать распознавание",
    btnUploadPhoto = "Загрузить фото",
    btnPhoto = "Чат-бот",
    btnHistory = "История",
    btnSettings = "Настройки",
    btnBack = "← Назад",
    titleCamera = "Камера",
    titleHistory = "История",
    titleSettings = "Настройки",
    titlePhoto = "Распознавание фото",
    btnStop = "Стоп",
    btnTestVoice = "Тест голоса",
    voiceLabel = "Голос",
    thresholdLabel = "Порог уверенности:",
    languageLabel = "Язык:",
    emptyHistory = "Пока нет распознанных знаков",
    confidence = "Уверенность:",
    time = "Время:"
)

val StringsEn = AppStrings(
    appName = "RoadSign AI",
    btnStart = "Start Recognition",
    btnUploadPhoto = "Upload Photo",
    btnPhoto = "Chat-bot",
    btnHistory = "History",
    btnSettings = "Settings",
    btnBack = "← Back",
    titleCamera = "Camera",
    titleHistory = "History",
    titleSettings = "Settings",
    titlePhoto = "Photo Recognition",
    btnStop = "Stop",
    btnTestVoice = "Test Voice",
    voiceLabel = "Voice",
    thresholdLabel = "Confidence Threshold:",
    languageLabel = "Language:",
    emptyHistory = "No recognized signs yet",
    confidence = "Confidence:",
    time = "Time:"
)