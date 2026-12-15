package com.nonamebelow.bot.platform

/** Presentation-only state; changing it never changes bot lifecycle. */
internal data class OverlayPanelState(
    val isCollapsed: Boolean = true,
    val areDetailsExpanded: Boolean = false,
) {
    fun toggleCollapsed(): OverlayPanelState = copy(isCollapsed = !isCollapsed)
    fun toggleDetails(): OverlayPanelState = copy(areDetailsExpanded = !areDetailsExpanded)
}

/** Screen names are sourced from GameObservation.state; unknown values stay explicit. */
internal object OverlayScreenLabel {
    fun fromStateName(stateName: String?): String = when (stateName) {
        "HOME" -> "Главное меню"
        "DUNGEON_ENTRY_MENU", "DUNGEON_ENTRY" -> "Вход в подземелье"
        "DUNGEON_ENTRY_LOCKED" -> "Вход закрыт"
        "FLOOR_MAP" -> "Этаж подземелья"
        "COMBAT" -> "Бой"
        "COMBAT_RESULT" -> "Результат боя"
        else -> "Неизвестный экран"
    }
}
