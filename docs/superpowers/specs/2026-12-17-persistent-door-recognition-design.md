# Door recognition and persistent interaction lifecycle

- Date: 2026-12-17
- Status: Approved for implementation
- Scope: local FLOOR_MAP door/passage recognition and bounded door-interaction lifecycle.

## Problem

The current template matcher misses an ordinary door under localized warm illumination. The current engine also treats a tap as a permanent attempt: after one tap, the door is excluded from future actionable targets; after 15 seconds without a newly confirmed passage, the engine halts and explicitly forbids retry. This can strand exploration when an input is dropped, the character is not in range, or the game does not react.

## Product contract

The bot must continuously observe the current screen and maintain unresolved door work until the door is positively resolved. A dispatched tap is an attempt, not completion.

1. Recognize ordinary closed doors across observed orientations/positions and uneven lighting, while distinguishing key-locked doors, open passages and non-door scenery.
2. Only a two-frame confirmed ordinary closed door can become actionable. Locked, open, ambiguous, stale or low-confidence observations never receive a tap point.
3. Every tap uses the latest frame's normalized target point.
4. After a tap, keep observing fresh FLOOR_MAP frames. Success requires a newly observed nearby passage with at least two independent frames, all strictly newer than the tap.
5. If the same ordinary closed door remains visible on at least two independent fresh frames after the tap and no passage is confirmed by the postcondition deadline, allow a bounded retry using the newest target point. Never reuse a stale point.
6. Limit total attempts per door to three. Apply a cooldown between attempts. If the door disappears without a passage, changes to locked/ambiguous, or cannot be re-confirmed, pause safely with a diagnostic event instead of guessing.
7. A confirmed open passage resolves the pending door and prevents duplicate interaction for that region. A new floor resets floor-local door work.
8. Combat cancels the pending gesture without treating combat as evidence that the door opened. Resume only after returning to a positively recognized FLOOR_MAP and re-confirming the door.
9. Each engine cycle continues to recognize the whole current frame. A pending door has priority over unrelated frontier movement; the engine must not forget it merely because a previous tap was dispatched.
10. Pause and emergency Stop remain authoritative. All processing stays local; no new cloud model, root, anti-cheat bypass or network-protocol manipulation.

## Recognition approach

Keep the existing CPU-only Kotlin detector and compact template bank; do not add a neural runtime or an unmeasured dependency. Correct the failing illumination regression from root-cause evidence, then extend the matcher only where tests demonstrate a need. The detector must evaluate spatial structure under local luminance/chroma changes, not treat "yellow" or "bright" pixels as a door. Preserve the key-lock classifier as a higher-priority exclusion. Full-screen fixtures and hard negatives remain outside APK assets.

## Acceptance matrix

| Case | Expected result |
|---|---|
| Ordinary door in normal light | Detected and confirmed after two independent frames |
| Ordinary door under localized warm spotlight | Same door remains detectable in its annotated region |
| Bright side door from door-reference-7 | Remains an ordinary closed door with current-frame target |
| Two side doors | Two independent nodes and sequential interactions |
| Key-lock symbol, including strong warm light | Locked classification; no ordinary tap |
| Open archway | Passage, never closed-door tap |
| Warm wall/torch/crate/minimap/reward UI | No actionable door |
| One frame only / stale frame / ambiguous result | No tap |
| Tap followed by confirmed new passage | Resolve door, record DOOR --LEADS_TO--> PASSAGE |
| Tap followed by two fresh closed-door frames | Retry with current-frame point, at most three total attempts |
| No postcondition and no fresh closed-door confirmation | Safe pause; do not guess |
| Combat during pending interaction | Cancel pending action; re-observe after combat |
| New floor | Clear door retry state |

## Verification boundary

Unit tests and CI establish code behavior only. A real phone/game test must still confirm that the game accepts the tap, opens the door, and permits traversal. Do not claim full dungeon completion from detector tests or CI.
