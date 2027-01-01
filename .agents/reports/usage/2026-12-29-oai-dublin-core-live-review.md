# Usage log — 2026-12-29 — oai-dublin-core live acceptance (#1174)

- **When:** 2026-12-29
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** `/aiscr-review-live` first verification of [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) after commits `888ceb3a`, `541cd44d` and `12cee8fd`, against `api-test.aiscr.cz` (backend at `12cee8fd` or later).
  - **Probes:** read-only OAI-PMH requests on test, anonymous and with the operator-provided B, C and D accounts, including a bounded concurrency check. Local transformations with Saxon 8.7 and Saxon-HE 13.1 in the session scratchpad.
  - **Result:** cause established and reproduced; `oai-dublin-core-D01` fixed on test and present on production.
  - **Production:** 22 anonymous read-only requests, at most two at a time. The maintainer approved about 20. The first two parallel requests most probably triggered the fault on the 2.2 endpoint, which needs a Tomcat restart. Production probing stopped once this was recognised.
- **Impacted:** `.agents/reports/testing_scenarios/oai-dublin-core.md` (new), the `oai-dublin-core` row of `.agents/reports/testing_scenarios/index.toml`, the regenerated `.agents/reports/testing_scenarios/INDEX.md`, and this entry. The issue comment was posted through the write engine under approved digest `57e98944…9b25ae1`: [comment](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174#issuecomment-8184676186). The posted body matches the approved file. The hand-off was cleaned up.
- **Corrections:** The maintainer asked for the pre-existing transformation fallback to be added to the comment so that it is fixed at the same time. It is recorded as `oai-dublin-core-D02`, extended to the three affected places.
- **Close-out:** `testing_scenario_corpus.py check` passes. The production restart and the production log check remain with the maintainers.
