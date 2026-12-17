# Local run-log export — implementation plan

- [x] Inspect the existing RunEventLogger storage path and rotation behavior.
- [x] Add a small exporter that combines previous then active JSONL files.
- [x] Add unit tests for chronological order and empty logs.
- [x] Add a main-screen action using ActivityResultContracts.CreateDocument.
- [x] Keep the destination user-selected and avoid storage permissions.
- [ ] Run full Android unit tests and debug APK build on the final commit.
- [ ] Verify document-picker export on a physical device.
- [ ] Record final commit, CI, APK and limitations in the roadmap.

CI success does not prove the Android document picker works on the target device; that check remains separate.
