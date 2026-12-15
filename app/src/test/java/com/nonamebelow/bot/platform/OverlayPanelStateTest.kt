package com.nonamebelow.bot.platform

import kotlin.test.Test
import kotlin.test.assertEquals

class OverlayPanelStateTest {
    @Test
    fun defaultsToCollapsedWithDetailsHidden() {
        assertEquals(OverlayPanelState(isCollapsed = true, areDetailsExpanded = false), OverlayPanelState())
    }

    @Test
    fun collapseToggleChangesOnlyCollapsedState() {
        val initial = OverlayPanelState(isCollapsed = true, areDetailsExpanded = true)
        assertEquals(
            OverlayPanelState(isCollapsed = false, areDetailsExpanded = true),
            initial.toggleCollapsed(),
        )
    }

    @Test
    fun screenLabelCoversEveryRecognizedGameState() {
        val expected = mapOf(
            "HOME" to "Главное меню",
            "DUNGEON_ENTRY_MENU" to "Меню входа",
            "DUNGEON_ENTRY_LOCKED" to "Вход закрыт",
            "DUNGEON_ENTRY" to "Загрузка подземелья",
            "FLOOR_MAP" to "Этаж подземелья",
            "MINIMAP_CLOSED" to "Карта закрыта",
            "MOVING" to "Перемещение",
            "COMBAT" to "Бой",
            "COMBAT_RESULT" to "Результат боя",
            "CHEST_APPROACH" to "Подход к сундуку",
            "CHEST_REWARD" to "Награда сундука",
            "FLOOR_EXIT" to "Выход с этажа",
            "ROUTE_SELECTION" to "Выбор маршрута",
            "RETREAT_CONFIRMATION" to "Подтверждение отхода",
            "RUN_RESULT" to "Результат забега",
            "ERROR_RECOVERY" to "Восстановление",
        )
        expected.forEach { (screen, label) -> assertEquals(label, OverlayScreenLabel.fromStateName(screen)) }
        assertEquals("Неизвестный экран", OverlayScreenLabel.fromStateName("UNKNOWN"))
        assertEquals("Неизвестный экран", OverlayScreenLabel.fromStateName(null))
    }

    @Test
    fun detailsToggleChangesOnlyDetailsVisibility() {
        val initial = OverlayPanelState(isCollapsed = false, areDetailsExpanded = false)
        assertEquals(
            OverlayPanelState(isCollapsed = false, areDetailsExpanded = true),
            initial.toggleDetails(),
        )
    }
}