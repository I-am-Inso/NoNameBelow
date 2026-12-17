# Compact floating bot controls

Date: 2026-12-15
Status: Implemented in code; CI PASS; awaiting physical-device verification

## Intent

Reduce the always-visible overlay so it no longer hides a substantial part of the game screen, while keeping the four essential actions available and preserving safe game-input pass-through.

## Goals

- Default to a compact 48×48 dp floating launcher.
- Expanded controls fit in a compact panel approximately 112 dp wide and 92 dp high before optional details.
- Keep one compact square Start/Pause toggle and one compact square Stop action. The visible button body is approximately 26×26 dp with a 12–13 dp vector glyph; each clickable view retains a 48×48 dp touch target.
- The toggle shows ▶ while stopped/paused and Ⅱ while running; tapping starts/resumes or pauses.
- Show the currently recognized game screen instead of the bot name; unknown states display «Неизвестный экран».
- Stop automatically saves a timestamped JSONL snapshot to persistent app-private storage and opens Android's share chooser. Filename: NoNameBelow_yyyy-MM-dd_HH-mm-ss.jsonl.
- Show one-line screen/run status by default; detailed diagnostics are opt-in.
- Keep the panel draggable. Collapse/expand changes presentation only and must not change bot, capture, or engine state.
- Preserve the current guarded input path that temporarily makes the overlay transparent and not touchable before game input.
- Draw control glyphs with Android Canvas vector paths rather than font-dependent Unicode characters, so OEM font fallback cannot replace them with empty squares.

## Non-goals

- No changes to game recognition, navigation target selection, or capture. Movement-input behavior is specified separately in the hybrid exploration design.
- No new permissions, dependencies, cloud services, Figma runtime, or analytics.
- No automatic hiding or relocation based on guessed game UI regions.
- No changes to notification controls or log-export semantics.

## Approaches

1. Shrink the current always-expanded panel: least code, but status text and controls still permanently obscure the game.
2. Two-state compact launcher + expanded action panel: selected. The collapsed launcher occupies 48×48 dp; the expanded panel keeps a narrow screen-status header and a separate row with the two primary actions. Detailed diagnostics are hidden until explicitly requested.
3. Split controls into multiple independent floating windows: rejected because it increases touch/pass-through complexity and can create overlapping application-overlay opacity issues.

## Layout and interaction

- Collapsed state: one 48×48 dp draggable launcher; tapping it expands the panel.
- Expanded state: approximately 112×92 dp before optional details; the screen-status label is 68 dp wide, the collapse target is 40×40 dp, and the Start/Pause and Stop controls retain 48×48 dp touch targets. Visible action-button bodies remain 26×26 dp.
- Details are hidden initially. Tapping the status/details row reveals the existing diagnostic text; dragging the same row moves the panel.
- A collapse control returns to the 48×48 dp launcher.
- Dragging either the launcher or the expanded panel's header moves the same WindowManager window. The overlay remains a single window.
- Collapsing/expanding never calls BotControlRuntime, changes capture state, or starts/stops the engine.
- Preserve start/resume prerequisites, focus guard and emergency Stop. Remove manual Log action; Stop itself saves and shares the timestamped JSONL export.
- Keep the existing FLAG_NOT_TOUCHABLE + alpha-zero handoff in withTapAccess; do not weaken Android 12+ overlay touch protections.

## Constraints

- Kotlin / Android, minSdk 26, no new runtime dependency.
- Use dp-based dimensions and wrap-content height; do not hard-code physical display resolution or device model.
- Preserve all existing labels/accessibility descriptions and use touch targets no smaller than 48 dp.
- The visible control glyphs must be drawn independently of device font coverage.
- Keep the screen-status label narrow and ellipsized rather than allowing it to dictate the expanded panel width.
- Only one TYPE_APPLICATION_OVERLAY window is created.
- No claim of in-game validation until exercised on a physical phone.

## Acceptance criteria

- Initial presentation is the 48×48 dp launcher, not the large diagnostics panel.
- Expanded presentation contains exactly two square controls: Start/Pause and Stop.
- Detailed diagnostics are hidden by default and toggle independently.
- Collapse/expand does not change run state, capture state, or engine lifecycle.
- Dragging works in both states.
- Start/Pause toggle, Stop, automatic timestamped log export and input pass-through behave correctly.
- The two controls render recognizable vector play/pause/stop glyphs on OEM Android fonts.
- Unit tests cover the presentation-state transitions; Android unit suite and debug APK build pass.
- Physical-device check confirms the overlay no longer blocks the game and all controls remain usable.

## Revision — 2026-12-17: permanently compact controls

The previous collapsed/expanded presentation is superseded by the user's approved single-row layout.

- Keep the panel visible at all times; remove the launcher, collapse button, screen/state text, and all status words.
- Always show exactly two actions: Start/Pause and Stop.
- Each control view is 32×32 dp (48 dp ÷ 1.5); the visible button body is 17×17 dp (26 dp ÷ 1.5).
- Keep the upload indicator as an 8×8 dp circle only: red until the current run upload is confirmed, green afterwards. Do not render «отправлен» / «не отправлен» labels.
- Add a narrow 10 dp drag handle at the right edge.
- Target panel geometry: 94×36 dp including 2 dp padding on all sides. All measurements are dp and wrap-content; no device resolution assumptions.
- The panel remains one TYPE_APPLICATION_OVERLAY window. Existing start/pause/stop behavior, upload-status isolation by run ID, and guarded transparent/non-touchable input handoff remain unchanged.
- The 32 dp clickable controls are a deliberate user-requested reduction from the prior 48 dp targets; usability and accidental-touch behavior must be checked on the physical phone.

Acceptance: one horizontal panel, two 32 dp controls, one 8 dp status dot, a drag handle, no text or collapse/expand behavior; test the layout dimensions and preserve bot lifecycle/upload behavior.
