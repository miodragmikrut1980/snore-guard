# SnoreGuard 1.0.0 release gate

This is a release candidate, not a claim of validated overnight reliability.

## Automated gates
- Unit and Android emulator smoke tests pass for the same commit.
- Verify APK package, version code, signing certificate and SHA-256 identity.
- Backup recovery, bounded imports, WAV header/hash validation, timeline outcomes, alert response and personal AI tests pass.

## Physical-device gates (not completed in CI)
- Xiaomi 14 / current HyperOS and Huawei GT 2: test every step of the configured burst, with screen locked.
- Verify notification relay under intended DND/power settings. Android posting is not a watch receipt.
- Run three representative nights. Log battery start/end, charging, session duration, coverage, failures, number of posted notifications and actual observed watch response where possible.
- Review any unexpected microphone/AI gaps and incomplete observations. Do not infer medical outcomes.
- Export a full ZIP, verify files independently, test restore on a separate install/device before deleting anything.
- Verify same signing certificate before in-place upgrade. For first privately signed release, migrate only from a verified backup if signatures differ.
- Confirm private signing key configuration and retain secure backup offline.

## Known limitations
- No clinical validation; no apnea diagnosis or proof of treatment.
- Health Connect depends on Huawei source/sync and permissions.
- Detection cadence unchanged; battery savings unmeasured.
- ZIP is not encrypted; limited to 365 sessions and 40 clips. Full restore spans separate audio and statistics storage, so a storage failure can leave a partial import; repeat only after checking the current state.
- Stable release signing requires owner-managed secrets, never stored in source.
