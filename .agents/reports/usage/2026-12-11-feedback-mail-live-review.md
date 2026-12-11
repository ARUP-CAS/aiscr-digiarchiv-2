# Usage log — 2026-12-11 — feedback-mail live acceptance (#1169)

- **When:** 2026-12-11
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-5
- **What:** `/aiscr-review-live` regression pass on the `feedback-mail` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169) against `digiarchiv-test.aiscr.cz` (frontend `v4.1.0-49-g6728254a`). Read-only staging probes plus maintainer browser checks; D01 and D04 fixed, D02 still present, D03 not examined, D05–D10 minted.
- **Impacted:** `.agents/reports/testing_scenarios/feedback-mail.md`, `.agents/reports/testing_scenarios/index.toml`, `.agents/reports/testing_scenarios/INDEX.md` (regenerated), this entry. Issue comment posted on #1169 through the write engine under approved digest `6a3ff63e…1fbde`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7619070477); hand-off cleaned up.
- **Close-out:** `testing_scenario_corpus.py check` green. `validate` reports only pre-existing CRLF working-tree line endings in ten untouched scenario files. Session note: the tool-call guard failed closed until the operator created `.venv`.
