package com.nonamebelow.bot.automation

import com.nonamebelow.bot.platform.ScreenFrame

/**
 * Produces a read-only diagnostic snapshot for one captured dungeon frame.
 *
 * This deliberately does not infer minimap cell colors until a calibrated
 * MinimapColorProfile is supplied from real game pixels. A candidate player
 * is reported as a candidate only; it is never promoted to a confirmed cell.
 */
data class DungeonFrameDiagnostic(
    val capturedAtMillis: Long,
    val frameWidth: Int,
    val frameHeight: Int,
    val gameState: GameState,
    val gameStateConfidence: Float,
    val playerCandidate: PlayerCandidate?,
    val minimapAnalysis: MinimapFrameAnalysis?,
    val playerConfirmed: Boolean,
    val minimapCalibrationRequired: Boolean,
    val movementAllowed: Boolean,
    val messages: List<String>,
)

class DungeonFrameDiagnosticAnalyzer(
    private val screenRecognizer: GameScreenRecognizer = DungeonScreenRecognizer(),
    private val playerLocator: PlayerLocator = PlayerLocator(),
    private val minimapAnalyzer: MinimapFrameAnalyzer = MinimapFrameAnalyzer(),
    private val minimumPlayerConfidence: Float = 0.70f,
) {
    init {
        require(minimumPlayerConfidence.isFinite() && minimumPlayerConfidence in 0f..1f)
    }

    suspend fun analyze(frame: ScreenFrame): DungeonFrameDiagnostic {
        val observation = screenRecognizer.recognize(frame)
        val isDungeon = observation.state == GameState.FLOOR_MAP
        val candidate = if (isDungeon) playerLocator.locate(frame) else null
        val minimap = if (isDungeon) minimapAnalyzer.analyze(frame) else null
        val candidateAccepted = candidate != null &&
            candidate.confidence >= minimumPlayerConfidence

        val messages = buildList {
            if (!isDungeon) add("Экран подземелья не подтверждён")
            if (isDungeon && candidate == null) add("Персонаж не найден")
            if (candidate != null && !candidateAccepted) {
                add("Найден цветовой кандидат, но уверенность ниже порога")
            }
            if (candidateAccepted) {
                add("Найден кандидат персонажа; требуется подтверждение на следующих кадрах")
            }
            if (minimap?.playerCell != null) {
                add("Мини-карта: игрок в ячейке ${minimap.playerCell}, уверенность ${minimap.playerConfidence}")
            } else if (isDungeon) {
                add("Мини-карта: маркер игрока не подтверждён")
            }
            if (minimap?.routeProposal != null) {
                add("Маршрут: следующий шаг ${minimap.routeProposal.nextStep}, цель ${minimap.routeProposal.goal}")
            }
            add("Движение отключено до проверки одного шага в реальной игре")
        }

        return DungeonFrameDiagnostic(
            capturedAtMillis = frame.capturedAtMillis,
            frameWidth = frame.width,
            frameHeight = frame.height,
            gameState = observation.state,
            gameStateConfidence = observation.stateConfidence,
            playerCandidate = candidate,
            minimapAnalysis = minimap,
            // A single frame can never confirm identity or stable position.
            playerConfirmed = false,
            minimapCalibrationRequired = true,
            movementAllowed = false,
            messages = messages,
        )
    }
}
