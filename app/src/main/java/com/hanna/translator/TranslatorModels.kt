package com.hanna.translator

enum class TranslationDirection(
    val backendKey: String,
    val sourceCode: String,
    val targetCode: String,
    val title: String,
    val subtitle: String
) {
    Auto(
        backendKey = "auto",
        sourceCode = "auto",
        targetCode = "auto",
        title = "Auto",
        subtitle = "Определяем русский или китайский автоматически"
    ),
    RussianToChinese(
        backendKey = "ru-to-zh",
        sourceCode = "ru",
        targetCode = "zh-CN",
        title = "Русский -> 中文",
        subtitle = "Говорим по-русски, отвечаем на китайском"
    ),
    ChineseToRussian(
        backendKey = "zh-to-ru",
        sourceCode = "zh-CN",
        targetCode = "ru",
        title = "中文 -> Русский",
        subtitle = "Говорим по-китайски, отвечаем на русском"
    );

    fun opposite(): TranslationDirection {
        return when (this) {
            Auto -> Auto
            RussianToChinese -> ChineseToRussian
            ChineseToRussian -> RussianToChinese
        }
    }
}

enum class SessionStatus(val label: String) {
    Idle("Остановлено"),
    Listening("Слушаю"),
    Translating("Перевожу"),
    Speaking("Озвучиваю"),
    Error("Ошибка")
}

data class TranslationHistoryItem(
    val source: String,
    val translation: String,
    val direction: TranslationDirection
)

data class TranslatorUiState(
    val direction: TranslationDirection = TranslationDirection.RussianToChinese,
    val status: SessionStatus = SessionStatus.Idle,
    val sourceText: String = "Нажмите Start, чтобы начать перевод",
    val translatedText: String = "Здесь будет текст перевода",
    val isSpeechEnabled: Boolean = true,
    val history: List<TranslationHistoryItem> = listOf(
        TranslationHistoryItem(
            source = "Пример: где находится вход?",
            translation = "示例：入口在哪里？",
            direction = TranslationDirection.RussianToChinese
        )
    )
)
