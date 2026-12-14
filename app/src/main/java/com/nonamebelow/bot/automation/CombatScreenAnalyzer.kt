package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

/**
 * Structural, on-device recognition of the entry menu, loading, and combat screens visible in
 * the supplied gameplay capture. It uses only normalized regions of the current frame.
 *
 * A positive state requires multiple independent visual anchors. A partial or ambiguous
 * match returns NONE so the caller can keep the bot in its fail-safe UNKNOWN state.
 */
enum class CombatVisualState {
    NONE,
    DUNGEON_ENTRY_MENU,
    DUNGEON_ENTRY_MENU_CLOSED,
    DUNGEON_ENTRY,
    COMBAT,
    COMBAT_RESULT,
}

class CombatScreenAnalyzer(
    private val sampleStep: Int = DEFAULT_SAMPLE_STEP,
    private val dungeonEntryTemplateMatcher: DungeonEntryTemplateMatcher = DungeonEntryTemplateMatcher(),
) {
    init {
        require(sampleStep >= 1)
    }

    fun classify(frame: ScreenFrame): CombatVisualState {
        dungeonEntryMenuState(frame)?.let { return it }
        if (isCombatResult(frame)) return CombatVisualState.COMBAT_RESULT
        if (isActiveCombat(frame)) return CombatVisualState.COMBAT
        if (isDungeonEntry(frame)) return CombatVisualState.DUNGEON_ENTRY
        return CombatVisualState.NONE
    }

    private fun isActiveCombat(frame: ScreenFrame): Boolean {
        val redHealth = ratio(frame, ENEMY_HEALTH_ROI, ::isRedHealthPixel)
        val greenHealth = ratio(frame, ENEMY_HEALTH_ROI, ::isGreenHealthPixel)
        val battlePanel = ratio(frame, BATTLE_LOG_ROI, ::isDarkPanelPixel)
        val leftControl = ratio(frame, BATTLE_LEFT_CONTROL_ROI, ::isWarmGoldPixel)
        val rightControl = ratio(frame, BATTLE_RIGHT_CONTROL_ROI, ::isWarmGoldPixel)
        val floorBadge = ratio(frame, FLOOR_BADGE_ROI, ::isLightNeutralPixel)

        val battleLayoutConfirmed = battlePanel >= MIN_BATTLE_PANEL_DARK_RATIO &&
            leftControl >= MIN_BATTLE_CONTROL_GOLD_RATIO &&
            rightControl >= MIN_BATTLE_CONTROL_GOLD_RATIO &&
            floorBadge >= MIN_FLOOR_BADGE_TEXT_RATIO
        val enemyHealthBarsVisible = redHealth >= MIN_ENEMY_RED_RATIO &&
            greenHealth >= MIN_ENEMY_GREEN_RATIO

        return battleLayoutConfirmed &&
            (enemyHealthBarsVisible || battlePanel >= STRONG_BATTLE_PANEL_DARK_RATIO)
    }

    private fun isCombatResult(frame: ScreenFrame): Boolean {
        val resultBanner = ratio(frame, RESULT_BANNER_ROI, ::isLightNeutralPixel)
        val battlePanelDark = ratio(frame, BATTLE_LOG_ROI, ::isDarkPanelPixel)
        val leftControl = ratio(frame, BATTLE_LEFT_CONTROL_ROI, ::isWarmGoldPixel)
        val rightControl = ratio(frame, BATTLE_RIGHT_CONTROL_ROI, ::isWarmGoldPixel)
        val floorBadge = ratio(frame, FLOOR_BADGE_ROI, ::isLightNeutralPixel)

        return resultBanner >= MIN_RESULT_BANNER_RATIO &&
            battlePanelDark <= MAX_RESULT_PANEL_DARK_RATIO &&
            leftControl >= MIN_BATTLE_CONTROL_GOLD_RATIO &&
            rightControl >= MIN_BATTLE_CONTROL_GOLD_RATIO &&
            floorBadge >= MIN_FLOOR_BADGE_TEXT_RATIO
    }

    private fun dungeonEntryMenuState(frame: ScreenFrame): CombatVisualState? {
        val title = ratio(frame, ENTRY_MENU_TITLE_ROI, ::isLightNeutralPixel)
        val minimap = ratio(frame, ENTRY_MENU_MINIMAP_ROI, ::isWarmGoldPixel)
        if (title < MIN_ENTRY_MENU_TITLE_RATIO || minimap >= MAX_ENTRY_MENU_MINIMAP_GOLD_RATIO) return null
        val match = dungeonEntryTemplateMatcher.scores(frame)
        if (match.backButton < MIN_ENTRY_BACK_TEMPLATE_SCORE) return null
        return when {
            match.openPanel >= MIN_ENTRY_PANEL_OPEN_TEMPLATE_SCORE &&
                match.openDescend >= MIN_ENTRY_BUTTON_TEMPLATE_SCORE -> CombatVisualState.DUNGEON_ENTRY_MENU
            match.lockedPanel >= MIN_ENTRY_PANEL_LOCKED_TEMPLATE_SCORE &&
                match.lockedDescend >= MIN_ENTRY_BUTTON_TEMPLATE_SCORE -> CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED
            else -> null
        }
    }

    private fun isDungeonEntry(frame: ScreenFrame): Boolean {
        val title = ratio(frame, ENTRY_TRANSITION_TITLE_ROI, ::isLightNeutralPixel)
        val layerLabel = ratio(frame, ENTRY_TRANSITION_LAYER_ROI, ::isLightNeutralPixel)
        val minimap = ratio(frame, ENTRY_MENU_MINIMAP_ROI, ::isWarmGoldPixel)
        return title >= MIN_ENTRY_TRANSITION_TITLE_RATIO &&
            layerLabel >= MIN_ENTRY_TRANSITION_LAYER_RATIO &&
            minimap < MAX_ENTRY_MENU_MINIMAP_GOLD_RATIO
    }

    private fun ratio(
        frame: ScreenFrame,
        roi: Roi,
        predicate: (red: Int, green: Int, blue: Int) -> Boolean,
    ): Float {
        val left = (frame.width * roi.left).toInt().coerceIn(0, frame.width - 1)
        val top = (frame.height * roi.top).toInt().coerceIn(0, frame.height - 1)
        val right = (frame.width * roi.right).toInt().coerceIn(left + 1, frame.width)
        val bottom = (frame.height * roi.bottom).toInt().coerceIn(top + 1, frame.height)
        var matches = 0
        var samples = 0
        var y = top
        while (y < bottom) {
            var x = left
            while (x < right) {
                val offset = (y * frame.width + x) * ScreenFrame.BYTES_PER_PIXEL
                val red = frame.pixels[offset].toInt() and 0xFF
                val green = frame.pixels[offset + 1].toInt() and 0xFF
                val blue = frame.pixels[offset + 2].toInt() and 0xFF
                if (predicate(red, green, blue)) matches++
                samples++
                x += sampleStep
            }
            y += sampleStep
        }
        return if (samples == 0) 0f else matches.toFloat() / samples
    }

    private fun isRedHealthPixel(red: Int, green: Int, blue: Int): Boolean =
        red >= 110 && red > green * 1.35f && red > blue * 1.20f

    private fun isGreenHealthPixel(red: Int, green: Int, blue: Int): Boolean =
        green >= 90 && green > red * 1.25f && green > blue * 1.15f

    private fun isDarkPanelPixel(red: Int, green: Int, blue: Int): Boolean =
        maxOf(red, green, blue) <= DARK_PANEL_MAX_CHANNEL

    private fun isLightNeutralPixel(red: Int, green: Int, blue: Int): Boolean {
        val maximum = maxOf(red, green, blue)
        val minimum = minOf(red, green, blue)
        return maximum >= LIGHT_NEUTRAL_MIN_CHANNEL &&
            maximum - minimum <= LIGHT_NEUTRAL_MAX_SPREAD
    }

    private fun isWarmGoldPixel(red: Int, green: Int, blue: Int): Boolean =
        red >= 105 && green >= 65 && blue <= 105 &&
            red > green * 1.10f && green > blue * 1.12f

    private data class Roi(
        val left: Float,
        val top: Float,
        val right: Float,
        val bottom: Float,
    )

    private companion object {
        const val DEFAULT_SAMPLE_STEP = 4
        const val DARK_PANEL_MAX_CHANNEL = 70
        const val LIGHT_NEUTRAL_MIN_CHANNEL = 135
        const val LIGHT_NEUTRAL_MAX_SPREAD = 105

        // These regions are normalized to the captured frame, not a phone model or density.
        val ENEMY_HEALTH_ROI = Roi(0.55f, 0.455f, 0.89f, 0.555f)
        val BATTLE_LOG_ROI = Roi(0.02f, 0.82f, 0.98f, 0.995f)
        val BATTLE_LEFT_CONTROL_ROI = Roi(0.70f, 0.08f, 0.85f, 0.21f)
        val BATTLE_RIGHT_CONTROL_ROI = Roi(0.85f, 0.08f, 0.99f, 0.21f)
        val FLOOR_BADGE_ROI = Roi(0.015f, 0.015f, 0.19f, 0.13f)
        val RESULT_BANNER_ROI = Roi(0.30f, 0.20f, 0.70f, 0.30f)
        val ENTRY_MENU_TITLE_ROI = Roi(0.15f, 0.05f, 0.85f, 0.13f)
        val ENTRY_MENU_MINIMAP_ROI = Roi(0.049f, 0.734f, 0.246f, 0.830f)
        val ENTRY_TRANSITION_TITLE_ROI = Roi(0.30f, 0.05f, 0.70f, 0.13f)
        val ENTRY_TRANSITION_LAYER_ROI = Roi(0.30f, 0.10f, 0.70f, 0.18f)

        const val MIN_ENEMY_RED_RATIO = 0.035f
        const val MIN_ENEMY_GREEN_RATIO = 0.025f
        const val MIN_BATTLE_PANEL_DARK_RATIO = 0.78f
        const val STRONG_BATTLE_PANEL_DARK_RATIO = 0.90f
        const val MIN_BATTLE_CONTROL_GOLD_RATIO = 0.020f
        const val MIN_FLOOR_BADGE_TEXT_RATIO = 0.004f
        const val MIN_RESULT_BANNER_RATIO = 0.045f
        const val MAX_RESULT_PANEL_DARK_RATIO = 0.08f
        const val MIN_ENTRY_MENU_TITLE_RATIO = 0.060f
        // Normalized-correlation similarity scores; these are not probability estimates.
        const val MIN_ENTRY_PANEL_OPEN_TEMPLATE_SCORE = 0.82f
        const val MIN_ENTRY_PANEL_LOCKED_TEMPLATE_SCORE = 0.90f
        const val MIN_ENTRY_BUTTON_TEMPLATE_SCORE = 0.90f
        const val MIN_ENTRY_BACK_TEMPLATE_SCORE = 0.90f
        const val MAX_ENTRY_MENU_MINIMAP_GOLD_RATIO = 0.020f
        const val MIN_ENTRY_TRANSITION_TITLE_RATIO = 0.10f
        const val MIN_ENTRY_TRANSITION_LAYER_RATIO = 0.10f
    }
}
