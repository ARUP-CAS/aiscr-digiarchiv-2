# Usage log — 2026-12-16 — feedback-mail live regression pass (#1169)

- **When:** 2026-12-16
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-5
- **What:** `/aiscr-review-live` regression pass on the `feedback-mail` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) after commits `0242f835` to `bd87f175` (reCAPTCHA Enterprise, inline assessment), against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-60-g53491619-dirty` carrying `bd87f175`; backend at `53491619` or later).
  - **Probes:** read-only and no-mail staging probes, anonymous and in one role B session. Three no-mail probes used a real token that the maintainer supplied. The maintainer also ran browser checks.
  - **Fixed:** D01, D03 (by source review at the maintainer's direction), D04, D06, D08 and D10.
  - **Still present:** D02, D05, D07 and D09. D07 was demonstrated in-session as token reuse within the token lifetime and re-graded to Low.
  - **Production:** not compared.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md`, the `feedback-mail` row of `.agents/reports/testing_scenarios/index.toml`, the regenerated `.agents/reports/testing_scenarios/INDEX.md`, and this entry. The issue comment was posted through the write engine under approved digest `cd343ae6…0a97bf4`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7779947282). The posted body matches the approved file. The hand-off was cleaned up.
- **Corrections:** The maintainer could not copy the token command from the question dialog, so it was given again in the normal reply.
- **Close-out:** `testing_scenario_corpus.py check` passes. `validate` reports only the pre-existing CRLF working-tree line endings in twelve untouched scenario files.
