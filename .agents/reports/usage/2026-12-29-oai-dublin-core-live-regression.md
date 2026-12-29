# Usage log — 2026-12-29 — oai-dublin-core live regression pass (#1174)

- **When:** 2026-12-29 (evening)
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` regression pass on the `oai-dublin-core` scenario for [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) after commit `a818360f` and the production restart.
  - **Probes:** read-only OAI-PMH requests on `api-test.aiscr.cz`, anonymous and with the operator-provided B, C and D accounts, including a bounded concurrency check.
  - **Result:** D01 holds on test; D02 partly fixed; D03 (Medium) found, introduced by `a818360f`.
  - **Production:** five anonymous `GetRecord` requests, sent one after another so that they could not trigger D01. Dublin Core is served again; the build is unchanged.
- **Impacted:** `.agents/reports/testing_scenarios/oai-dublin-core.md` and this entry. The index row is unchanged, because the date and coverage are the same. The issue comment was posted through the write engine under approved digest `09bbf826…ce2ecbb`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174#issuecomment-8196886908). The posted body matches the approved file. The hand-off was cleaned up.
- **Close-out:** `testing_scenario_corpus.py check` passes. Deployment to production and the production log check remain with the maintainers.
