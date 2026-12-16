# ADR-010: Native Android application as the only required runtime

- Date: 2026-12-16
- Status: Accepted
- Scope: Product runtime, screen capture, input dispatch and local recognition for No Name Below Bot.

## Context

The product requirement is a standalone Android application that runs on the phone. The user delegated technology choices and does not want a PC-side controller or framework-selection burden. The repository already contains a Kotlin Android app, MediaProjection capture, AccessibilityService input, local pixel/template analyzers, minimap navigation, a semantic floor graph and a bounded automation lifecycle.

MaaFramework is a capable recognition/automation framework, but the Android integration path considered here introduces MaaFwApp and Shizuku/root-style privileged control requirements. A Python + OpenCV + ADB bot typically relies on a host PC and would need additional packaging/controller work to become an autonomous Android app. Neither option removes the need to implement game-specific No Name Below recognition and navigation.

## Decision

1. Keep the existing native Android application in Kotlin, package `com.nonamebelow.bot`.
2. Use Android MediaProjection with user consent for screen capture and AccessibilityService for bounded input dispatch.
3. Keep all frame processing, OCR, recognition, navigation and decision-making on-device. No game-frame upload, paid cloud model, root, anti-cheat bypass, stealth automation or network-protocol manipulation.
4. Do not add MaaFramework, MaaFwApp, Shizuku, a Python runtime or an ADB host as required runtime dependencies.
5. Consider OpenCV only for a specific measured recognition gap; it is optional, not a platform rewrite.
6. Extend the existing recognizer, semantic graph, policy and single observe-decide-act engine. Do not create a parallel input loop or duplicate navigation stack.
7. Keep the product device-agnostic: use captured-frame dimensions, normalized geometry and detected viewport; Redmi Note 10 Pro is the first validation device, not a hard-coded product target.

## Alternatives considered

- **MaaFramework + MaaFwApp + Shizuku:** mature pipeline and recognition features, but adds another Android integration/control layer and privileged setup; still requires game-specific logic. Rejected as the product foundation.
- **Python + OpenCV + ADB:** useful for desktop experiments, but the usual runtime depends on a PC/ADB host. Packaging a local Python agent and Android controller adds complexity. Rejected as the product runtime.
- **Existing Kotlin Android app + local CV:** reuses the current capture/input lifecycle and game-specific analyzers, minimizes migration risk and directly satisfies the standalone Android requirement. Selected.

## Consequences

- Existing Kotlin code and PR history remain the source of truth; no parallel repository or full rewrite.
- New dependencies require a concrete performance/accuracy benefit and license review.
- Every interaction remains bounded and requires a fresh visual postcondition. Unknown/low-confidence states pause safely.
- CI and APK builds do not prove in-game behavior; physical-device verification remains mandatory.
