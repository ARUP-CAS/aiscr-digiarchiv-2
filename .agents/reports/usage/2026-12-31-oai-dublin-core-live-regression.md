# Usage log — 2026-12-31 — oai-dublin-core live regression pass (#1174)

- **When:** 2026-12-31
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` regression pass on the `oai-dublin-core` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) after commit `2ed0f58b`.
  - **Probes:** read-only OAI-PMH requests on `api-test.aiscr.cz`, anonymous and with the operator-provided B, C and D accounts, including a bounded concurrency check.
  - **Result:** D02, D04 and D05 fixed, D01 and D03 hold; no defect is open on test.
  - **Production:** not probed.
- **Impacted:** `.agents/reports/testing_scenarios/oai-dublin-core.md`, the `oai-dublin-core` row of `.agents/reports/testing_scenarios/index.toml`, the regenerated `.agents/reports/testing_scenarios/INDEX.md`, and this entry. The issue comment was posted through the write engine under approved digest `577938c5…6f6d032b`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174#issuecomment-8252036761). The posted body matches the approved file. The hand-off was cleaned up.
- **Close-out:** `testing_scenario_corpus.py check` passes. Deployment to production and the production log check remain with the maintainers.
