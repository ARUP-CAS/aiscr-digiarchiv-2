# Usage log — 2026-12-29 — feedback-mail and permissions live regression, second pass (#1169)

- **When:** 2026-12-29
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` regression pass for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) after commit `773d62b7`, against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-70-g773d62b7`).
  - **Probes:** no-mail feedback probes with an invalid token and counts-only search queries, anonymous and with the operator-provided B, C and D accounts. The feedback dialog was driven in a headless browser in the session scratchpad with simulated servlet answers.
  - **Fixed:** `permissions-D23`, the empty comment, and most of `feedback-mail-D05` and `feedback-mail-D02`.
  - **New:** `feedback-mail-D11`, introduced by `773d62b7`. `permissions-D24` is present again and moved to [ARUP-CAS/aiscr-digiarchiv-2#244](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/244).
  - **Production:** not probed.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md`, `.agents/reports/testing_scenarios/permissions.md` and this entry. The index rows already carried the date. The issue comment was posted through the write engine under approved digest `6c3e5e93…0e53df`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-8197429678). The posted body matches the approved file. The hand-off was cleaned up.
- **Corrections:** The maintainer questioned the classification of `permissions-D24` as a regression. The released source supported them, and the item moved to [ARUP-CAS/aiscr-digiarchiv-2#244](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/244). They also confirmed that the statistics show real addresses, which settled the per-visitor interval.
- **Close-out:** `testing_scenario_corpus.py check` passes. `validate` reports only the pre-existing CRLF working-tree line endings in untouched scenario files. The temporary credentials file was deleted.
