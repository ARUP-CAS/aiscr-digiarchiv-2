# Usage log — 2026-12-11 — feedback-mail live regression pass (#1169)

- **When:** 2026-12-11
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-5
- **What:** `/aiscr-review-live` regression pass on the `feedback-mail` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) after fixes `c998c259` and `29f9249b`, against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-53-g92aaddf2-dirty`; backend not redeployed). Read-only staging probes plus maintainer browser checks. D01 and D04 remain fixed. D07 was demonstrated on staging. D06 was re-graded to Low. D02, D05, D08, D09 and D10 are still present, and D03 was not examined. The missing comment validation is recorded as a pre-existing observation.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md` and this entry. The index row and the generated view are unchanged. The issue comment was posted through the write engine under approved digest `ec162cbe…9868b0695`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7630730386). The hand-off was cleaned up.
- **Close-out:** `testing_scenario_corpus.py check` passes. `validate` still reports only the pre-existing CRLF working-tree line endings in ten untouched scenario files.
