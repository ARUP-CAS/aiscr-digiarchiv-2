# Usage log — 2026-12-30 — feedback-mail live regression pass (#1169)

- **When:** 2026-12-30
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` regression pass on the `feedback-mail` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) after commit `13e93594`, against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-78-g227450ce`).
  - **Probes:** anonymous no-mail feedback probes with an invalid token, two counts-only search queries, and the feedback dialog in a headless browser with simulated servlet answers. No account was used.
  - **Fixed:** `feedback-mail-D02`, `feedback-mail-D05` and `feedback-mail-D11`. No finding remains open.
  - **Production:** not probed.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md`, its row in `.agents/reports/testing_scenarios/index.toml`, the regenerated `.agents/reports/testing_scenarios/INDEX.md`, and this entry. The issue comment was posted through the write engine under approved digest `655bad7b…5f40d1`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-8227255424). The posted body matches the approved file. The hand-off was cleaned up.
- **Corrections:** None.
- **Close-out:** `testing_scenario_corpus.py check` passes. `validate` reports only the pre-existing CRLF working-tree line endings in untouched scenario files.
