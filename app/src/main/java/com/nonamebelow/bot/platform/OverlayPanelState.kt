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
        "DUNGEON_ENTRY_MENU" -> "Меню входа"
        "DUNGEON_ENTRY_LOCKED" -> "Вход закрыт"
        "DUNGEON_ENTRY" -> "Загрузка подземелья"
        "FLOOR_MAP" -> "Этаж подземелья"
        "MINIMAP_CLOSED" -> "Карта закрыта"
        "MOVING" -> "Перемещение"
        "COMBAT" -> "Бой"
        "COMBAT_RESULT" -> "Результат боя"
        "CHEST_APPROACH" -> "Подход к сундуку"
        "CHEST_REWARD" -> "Награда сундука"
        "FLOOR_EXIT" -> "Выход с этажа"
        "ROUTE_SELECTION" -> "Выбор маршрута"
        "RETREAT_CONFIRMATION" -> "Подтверждение отхода"
        "RUN_RESULT" -> "Результат забега"
        "ERROR_RECOVERY" -> "Восстановление"
        else -> "Неизвестный экран"
    }
}
