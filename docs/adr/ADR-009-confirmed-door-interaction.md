# ADR-009: Confirmed door interaction with a visual postcondition

- **Date:** 2026-12-16
- **Status:** Accepted for implementation; device/game verification pending
- **Scope:** Door interaction on `FLOOR_MAP`; does not define chest, reward, combat or full-floor completion behavior.

## Context

The door and passage detectors could produce semantic evidence, but the actionable target point was discarded before the automation policy. The policy therefore continued frontier movement even when a closed door had been recognized. The semantic graph also had no reliable screen-space player-to-door mapping, and the reference set contains no paired before/after images of the same door.

## Decision

1. `SemanticCandidateObservation` and `SemanticNode` retain a normalized object center. The interaction command uses the point from the **current frame**, not a stale graph coordinate.
2. Only a confirmed ordinary `CLOSED_DOOR` detection receives an ordinary tap point. A key-locked door does not.
3. A door is actionable only after two independent source frames have confirmed the same semantic graph node.
4. A graph-confirmed door target takes priority over frontier movement. The policy accepts the detector's confirmed threshold (`0.81`) rather than applying the higher generic UI-target threshold.
5. The engine dispatches at most one tap for the confirmed door/nearby screen region per floor. Small screen-space shifts do not create an immediate duplicate interaction.
6. Success is not inferred from the tap itself. The engine requires a new nearby `PASSAGE` node, with at least two independent evidence frames and **all** evidence timestamps strictly later than the tap. Passage nodes already present before dispatch cannot satisfy this postcondition.
7. On visual postcondition confirmation, the graph records `DOOR --LEADS_TO--> PASSAGE`. If evidence is absent by the postcondition timeout, the engine pauses and does not blindly repeat the tap. Combat interruption cancels the pending action and permits a later retry.
8. The interaction is floor-local and resets only when a new floor/session is positively initialized.

## Consequences

- A door can now become a real policy target instead of remaining a passive detection.
- The engine has a bounded action lifecycle and a traceable visual postcondition.
- The tap is currently sent to the detected door center. **No calculated approach path is implemented**, because a trustworthy screen-space player position and player-to-door projection are not available. The game may or may not path the character toward a distant tapped door; this must be tested on the phone.
- The open-arch reference is a candidate passage example, not a paired opened-door example. A two-frame same-region passage observation after the tap is stronger than a single-frame guess, but it is not real-device proof that the tap caused the door to open.
- Chest observations now carry target geometry, but chest interaction remains disabled until reward-modal recognition and its postcondition are implemented.
- CI PASS and APK publication prove build/test status only. They do not prove that the feature works in the game.

## Verification

- Policy test: confirmed door takes priority over frontier movement.
- Analyzer tests: current-frame door point is preserved; key-locked door has no ordinary tap point.
- Engine tests: two-frame authorization; one tap; same-region postcondition; pre-tap passage evidence rejected; shifted duplicate suppressed; timeout pauses without retry.
- CI push run #929 and PR run #930 passed for commit `dcd9108d15be86ac2e1da8c0823fdd33d3fd0882`.
- APK `ci-build-929-1` was built and published. No installation or real-game verification has been reported yet.


## Addendum — 2026-12-17: live-presence-gated retry

The previous retry rule counted historical graph evidence. That was insufficient: a door could be visible on two post-tap scans, disappear on a later scan, and still qualify for retry because the graph retained its old evidence.

The engine now distinguishes a semantic scan that actually ran from a frame skipped by the recognizer's 400 ms throttle:

1. GameObservation.semanticAnalysisPerformed is true only when DungeonScreenRecognizer ran door/chest analysis on that exact captured frame. A throttled or out-of-order frame reports false; an empty result from a completed scan reports true.
2. While a door interaction is pending, only distinct, strictly post-tap FLOOR_MAP scans update presence state.
3. A matching confirmed ordinary door increments the consecutive closed-door scan count. A completed scan without that door resets the count. A skipped scan neither increments nor resets it.
4. A retry is permitted only after two consecutive fresh scans positively show the same door still closed. Historical SemanticNode.evidence alone can no longer authorize a retry.
5. If the door is absent, ambiguous, or otherwise not positively confirmed at the postcondition deadline, the engine pauses. It never reuses the graph's old target point.
6. The existing three-attempt ceiling, current-frame tap coordinate, floor-local attempt history, combat cancellation, and passage-based success postcondition remain in force.

New event: DOOR_PRESENCE_SCAN records the exact scanned frame, presence result, consecutive positive count, and missing count. This is intended to make the decision auditable from logs.

### Verification status

- Added/updated engine regression coverage for a door that is present on two post-tap scans and then disappears before the retry deadline. It must not be tapped again.
- CI PR run #1015 for commit 1a5cd3eed75c39b146b64ce72f840c0cfc56aa4a was queued at the time of this addendum; final PASS/FAIL is pending.
- No APK is being prepared or published in this development phase.
- No phone or in-game verification has been performed for this change.

## Addendum — 2026-12-17: uneven illumination and reduced-resolution detector correction

The detector regression CI run on commit `5d62f3d` exposed two false negatives: an ordinary door under a localized warm spotlight and the east side door in a 691×1536 scaled capture. The correction keeps the existing CPU-only template detector and preserves the action confidence thresholds.

1. `scanTemplate` now derives independent X/Y strides from the scaled template dimensions (12 divisions, minimum 2 px) so narrow features receive enough alignment samples without forcing the same stride on both axes.
2. Local illumination correlation uses a 2×3 grid of larger patches instead of 3×3 small patches. This retains more slat/edge structure after downscaling and discounts smooth local luminance gradients.
3. The illumination fallback requires all six patches, with global/local-mean/minimum-patch floors of 0.60/0.82/0.62. Ordinary candidate/confirmed thresholds remain 0.78/0.81. The detector does not use brightness or yellow color as a door signal.
4. Candidate peak retention is increased from four to eight per template to preserve spatially separate objects. Locked-door priority and tap-point rules are unchanged.
5. Regression coverage includes both side doors under warm spotlights at 691×1536, plus existing illuminated-wall, key-lock, open-arch and bright-door fixtures.

Implementation: `1ef53b413a81a4644155e941bfac7c9c6b8b253b`; combined regression test: `3a05a575beed0a5f830e6cb442539f8c9431fb58`. CI #1023 was running when this addendum was written; verify the latest HEAD CI before treating the correction as validated. No APK or device/game verification is included.