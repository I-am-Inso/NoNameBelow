package com.nonamebelow.bot.platform

/** Pure presentation policy for the MediaProjection foreground notification. */
data class BotNotificationPresentation(
    val statusText: String,
    val showPauseAction: Boolean,
    val showResumeAction: Boolean,
)

object BotNotificationPolicy {
    fun derive(
        state: BotRunState,
        captureActive: Boolean,
        accessibilityEnabled: Boolean,
        targetForeground: Boolean,
    ): BotNotificationPresentation {
        val canResume = captureActive &&
            state == BotRunState.PAUSED &&
            accessibilityEnabled &&
            targetForeground
        val status = when {
            !captureActive -> "Захват экрана не активен"
            state == BotRunState.RUNNING -> "Бот работает · экран захватывается"
            state == BotRunState.PAUSED && canResume -> "Бот на паузе · можно продолжить"
            state == BotRunState.PAUSED && !targetForeground -> "Пауза · вернись в игру для продолжения"
            state == BotRunState.PAUSED && !accessibilityEnabled -> "Пауза · включи службу Accessibility"
            state == BotRunState.PAUSED -> "Бот на паузе"
            else -> "Захват экрана активен · бот не запущен"
        }
        return BotNotificationPresentation(
            statusText = status,
            showPauseAction = captureActive && state == BotRunState.RUNNING,
            showResumeAction = canResume,
        )
    }
}
