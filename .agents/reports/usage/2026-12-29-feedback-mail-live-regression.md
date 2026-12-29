# Usage log — 2026-12-29 — feedback-mail and permissions live regression pass (#1169)

- **When:** 2026-12-29
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` regression pass for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) after commit `11ced5ac`, against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-61-gbd87f175-dirty` carrying `11ced5ac`).
  - **Probes:** no-mail feedback probes, counts-only search queries and HEAD requests for two files, anonymous and with the operator-provided B, C and D accounts. The feedback dialog was driven in a headless browser installed in the session scratchpad, with simulated servlet answers.
  - **Fixed:** the interval message and the handling of HTTP errors, both parts of `feedback-mail-D05`.
  - **Still present:** `feedback-mail-D02`, the rest of `feedback-mail-D05`, the empty-comment observation, and `permissions-D23`, demonstrated for the first time.
  - **Accepted by the maintainer:** `feedback-mail-D07` and `feedback-mail-D09`.
  - **Production:** not probed.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md`, `.agents/reports/testing_scenarios/permissions.md`, their rows in `.agents/reports/testing_scenarios/index.toml`, the regenerated `.agents/reports/testing_scenarios/INDEX.md`, and this entry. The issue comment was posted through the write engine under approved digest `063d2cbc…c9b7eb`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-8185433857). The posted body matches the approved file. The hand-off was cleaned up.
- **Corrections:** The maintainer first directed that the technique behind `permissions-D23` stay out of the public comment and report, then decided to publish it because it is of low sensitivity and hard to use.
- **Close-out:** `testing_scenario_corpus.py check` passes. `validate` reports only the pre-existing CRLF working-tree line endings in ten untouched scenario files. The temporary credentials file was deleted.
