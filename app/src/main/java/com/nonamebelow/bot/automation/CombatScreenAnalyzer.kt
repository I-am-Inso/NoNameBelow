package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.NormalizedPoint
import com.nonamebelow.bot.platform.ScreenFrame

/**
 * Local multi-anchor recognition of dungeon-entry, loading and combat screens.
 * Text/color ratios are context signals; the menu decision requires independently matched
 * panel, action and back-button anchors with a consistent geometric transform.
 */
enum class CombatVisualState {
    NONE,
    DUNGEON_ENTRY_MENU,
    DUNGEON_ENTRY_MENU_CLOSED,
    DUNGEON_ENTRY_MENU_UNCERTAIN,
    DUNGEON_ENTRY,
    COMBAT,
    COMBAT_RESULT,
}

data class CombatScreenRecognition(
    val state: CombatVisualState,
    val descendTarget: NormalizedPoint? = null,
    val diagnostics: String? = null,
)

class CombatScreenAnalyzer(
    private val sampleStep: Int = DEFAULT_SAMPLE_STEP,
    private val dungeonEntryTemplateMatcher: DungeonEntryTemplateMatcher = DungeonEntryTemplateMatcher(),
) {
    init {
        require(sampleStep >= 1)
    }

    fun classify(frame: ScreenFrame): CombatVisualState = analyze(frame).state

    fun analyze(frame: ScreenFrame): CombatScreenRecognition = analyze(frame, null)

    fun analyze(
        frame: ScreenFrame,
        entryMenuOcrEvidence: DungeonEntryOcrEvidence?,
    ): CombatScreenRecognition {
        dungeonEntryMenuRecognition(frame, entryMenuOcrEvidence)?.let { return it }
        if (isCombatResult(frame)) return CombatScreenRecognition(CombatVisualState.COMBAT_RESULT)
        if (isActiveCombat(frame)) return CombatScreenRecognition(CombatVisualState.COMBAT)
        if (isDungeonEntry(frame)) return CombatScreenRecognition(CombatVisualState.DUNGEON_ENTRY)
        return CombatScreenRecognition(CombatVisualState.NONE)
    }

    private fun dungeonEntryMenuRecognition(
        frame: ScreenFrame,
        entryMenuOcrEvidence: DungeonEntryOcrEvidence?,
    ): CombatScreenRecognition? {
        val title = ratio(frame, ENTRY_MENU_TITLE_ROI, ::isLightNeutralPixel)
        val titleConfirmed = title >= MIN_ENTRY_MENU_TITLE_RATIO
        val minimap = ratio(frame, ENTRY_MENU_MINIMAP_ROI, ::isWarmGoldPixel)
        if (minimap >= MAX_ENTRY_MENU_MINIMAP_GOLD_RATIO) return null

        val match = dungeonEntryTemplateMatcher.scores(frame)
        val openTransformAgrees = dungeonEntryTemplateMatcher.transformsAgree(
            match.openPanel, match.openDescend, match.backButton,
        )
        val lockedTransformAgrees = dungeonEntryTemplateMatcher.transformsAgree(
            match.lockedPanel, match.lockedDescend, match.backButton,
        )
        val openAnchorsConfirmed = match.openPanel.score >= MIN_ENTRY_PANEL_OPEN_TEMPLATE_SCORE &&
            match.openDescend.score >= MIN_ENTRY_BUTTON_TEMPLATE_SCORE &&
            match.backButton.score >= MIN_ENTRY_BACK_TEMPLATE_SCORE &&
            openTransformAgrees
        val openStronglyConfirmed = minOf(
            match.openPanel.score, match.openDescend.score, match.backButton.score,
        ) >= MIN_ENTRY_STRONG_TEMPLATE_SCORE
        // A weak/variable title is not mandatory when all three independent menu anchors
        // match strongly under the same transform. Partial anchors still need title or OCR.
        val openConfirmed = openAnchorsConfirmed && (titleConfirmed || openStronglyConfirmed)
        if (openConfirmed) {
            return CombatScreenRecognition(
                state = CombatVisualState.DUNGEON_ENTRY_MENU,
                descendTarget = match.openDescendTarget(),
                diagnostics = entryDiagnostics(title, minimap, match, "open"),
            )
        }

        val lockedAnchorsConfirmed = match.lockedPanel.score >= MIN_ENTRY_PANEL_LOCKED_TEMPLATE_SCORE &&
            match.lockedDescend.score >= MIN_ENTRY_BUTTON_TEMPLATE_SCORE &&
            match.backButton.score >= MIN_ENTRY_BACK_TEMPLATE_SCORE &&
            lockedTransformAgrees
        val lockedStronglyConfirmed = minOf(
            match.lockedPanel.score, match.lockedDescend.score, match.backButton.score,
        ) >= MIN_ENTRY_STRONG_TEMPLATE_SCORE
        val lockedConfirmed = lockedAnchorsConfirmed && (titleConfirmed || lockedStronglyConfirmed)
        if (lockedConfirmed) {
            return CombatScreenRecognition(
                state = CombatVisualState.DUNGEON_ENTRY_MENU_CLOSED,
                diagnostics = entryDiagnostics(title, minimap, match, "locked"),
            )
        }

        // Live captures can lose correlation in part of the small descend-button ROI.
        // Recover only when the title, panel, Back control and partial action template all
        // agree on one transform, and the open templates beat their locked counterparts.
        // The locked-menu decision above remains authoritative and never exposes a target.
        val openDegradedAnchorsConfirmed = titleConfirmed &&
            match.openPanel.score >= MIN_ENTRY_PANEL_DEGRADED_TEMPLATE_SCORE &&
            match.openDescend.score >= MIN_ENTRY_DEGRADED_BUTTON_TEMPLATE_SCORE &&
            match.backButton.score >= MIN_ENTRY_BACK_TEMPLATE_SCORE &&
            match.openPanel.score - match.lockedPanel.score >= MIN_OPEN_PANEL_ADVANTAGE &&
            match.openDescend.score - match.lockedDescend.score >= MIN_OPEN_ACTION_ADVANTAGE &&
            openTransformAgrees
        if (openDegradedAnchorsConfirmed) {
            return CombatScreenRecognition(
                state = CombatVisualState.DUNGEON_ENTRY_MENU,
                descendTarget = match.openDescendTarget(),
                diagnostics = entryDiagnostics(title, minimap, match, "open-degraded"),
            )
        }

        // OCR can resolve an ambiguous menu, but only with independent geometric anchors.
        // A positively recognized locked menu is handled above and can never be upgraded.
        val openOcrConfirmed = entryMenuOcrEvidence?.confirmsOpenMenu == true &&
            match.openPanel.score >= PARTIAL_ANCHOR_SCORE &&
            match.openDescend.score >= PARTIAL_ANCHOR_SCORE &&
            match.backButton.score >= PARTIAL_ANCHOR_SCORE &&
            match.openPanel.score >= match.lockedPanel.score &&
            match.openDescend.score >= match.lockedDescend.score &&
            openTransformAgrees
        if (openOcrConfirmed) {
            return CombatScreenRecognition(
                state = CombatVisualState.DUNGEON_ENTRY_MENU,
                descendTarget = match.openDescendTarget(),
                diagnostics = entryDiagnostics(title, minimap, match, "open-ocr"),
            )
        }

        val structuralAnchors = listOf(
            maxOf(match.openPanel.score, match.lockedPanel.score) >= PARTIAL_ANCHOR_SCORE,
            maxOf(match.openDescend.score, match.lockedDescend.score) >= PARTIAL_ANCHOR_SCORE,
            match.backButton.score >= PARTIAL_ANCHOR_SCORE,
        ).count { it }
        val menuLike = (title >= PARTIAL_TITLE_RATIO && structuralAnchors >= 1) ||
            structuralAnchors >= 2
        if (!menuLike) return null

        return CombatScreenRecognition(
            state = CombatVisualState.DUNGEON_ENTRY_MENU_UNCERTAIN,
            diagnostics = entryDiagnostics(title, minimap, match, "ambiguous"),
        )
    }

    private fun entryDiagnostics(
        title: Float,
        minimap: Float,
        scores: DungeonEntryTemplateMatcher.Scores,
        result: String,
    ): String =
        "entry-menu=$result title=$title minimap=$minimap ${scores.diagnostic()}"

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
        const val MIN_ENTRY_STRONG_TEMPLATE_SCORE = 0.95f
        const val MIN_ENTRY_PANEL_OPEN_TEMPLATE_SCORE = 0.82f
        const val MIN_ENTRY_PANEL_DEGRADED_TEMPLATE_SCORE = 0.75f
        const val MIN_OPEN_PANEL_ADVANTAGE = 0.30f
        const val MIN_OPEN_ACTION_ADVANTAGE = 0.18f
        const val MIN_ENTRY_PANEL_LOCKED_TEMPLATE_SCORE = 0.90f
        const val MIN_ENTRY_BUTTON_TEMPLATE_SCORE = 0.90f
        const val MIN_ENTRY_DEGRADED_BUTTON_TEMPLATE_SCORE = 0.70f
        const val MIN_ENTRY_BACK_TEMPLATE_SCORE = 0.90f
        const val PARTIAL_ANCHOR_SCORE = 0.70f
        const val PARTIAL_TITLE_RATIO = 0.03f
        const val MAX_ENTRY_MENU_MINIMAP_GOLD_RATIO = 0.020f
        const val MIN_ENTRY_TRANSITION_TITLE_RATIO = 0.10f
        const val MIN_ENTRY_TRANSITION_LAYER_RATIO = 0.10f
    }
}
