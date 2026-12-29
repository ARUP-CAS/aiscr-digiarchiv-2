# OAI-PMH Dublin Core output - testing scenario

**Key:** oai-dublin-core (feature)

**Scope:** the metadata format that OAI-PMH returns for `metadataPrefix=oai_dc`, in every set and on the 2.0, 2.1 and 2.2 endpoints, including its behaviour under concurrent requests. The driving issue is [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174); [ARUP-CAS/aiscr-digiarchiv-2#1143](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1143) reported the same symptom earlier and was closed after a Tomcat restart. Record and element permissions on OAI-PMH are covered in [Permission model](permissions.md), and the KAT history masking in [History location-data protection](history-location-protection.md).

**Principle:** concrete record ids are deliberately not embedded, because record states drift. Use the discovery recipes below to find fresh candidates.

## Durable knowledge

> Amend this half where a run found it incomplete or wrong; never re-derive it.

### Environments and endpoints

| Environment | OAI-PMH | Notes |
| --- | --- | --- |
| Test | `https://api-test.aiscr.cz/{2.0,2.1,2.2}/oai` | Reachable through the VPN only; without it requests time out. |
| Production | `https://api.aiscr.cz/{2.0,2.1,2.2}/oai` | Probe only with the operator's explicit approval, and **one request at a time** while the build predates `541cd44d`: two parallel `oai_dc` requests can put the endpoint into the faulty state (see *Failure mechanism*). |

- `/oai` redirects to `/2.2/oai`. `ListRecords` pages carry 100 records and a `resumptionToken`, which stores the metadata prefix.
- `ruian_kraj` and `ruian_okres` carry full geometries: one `ListRecords` response is about 9 MB and 19 MB in `oai_dc`, and about twice that in `oai_amcr`. Keep them out of timing and concurrency checks.
- The frontend bundle does not identify the backend. Establish the backend from the `oai_dc` layout, which depends on the Saxon version:

| Marker in the `oai_dc:dc` element | Saxon 8.7 (before `12cee8fd`) | Saxon-HE 13.1 (from `12cee8fd`) |
| --- | --- | --- |
| Order of namespace declarations | `xsi`, `dc`, `oai_dc`, `gml` | `dc`, `gml`, `oai_dc`, `xsi` |
| Indent of the first child element | 2 spaces (the following ones 3) | 3 spaces |

### Architecture and implementation facts

- `OAIRequest.appendRecord` filters the stored XML by role, converts it to the endpoint's schema version, and for `oai_dc` runs `metadata_DC.xslt`. The stylesheet is compiled per `amcr` namespace, so each endpoint version has its own `Transformer`. [appendRecord](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L537) · [getDcTransformer](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L61)
- When the Dublin Core transformation throws, the exception is logged and the untransformed `amcr:amcr` XML is sent with HTTP 200. A client sees a valid response in the wrong format. [Fallback](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L595)
- Until `541cd44d` the `Transformer` objects were `static` and shared by all requests. JAXP `Transformer` objects must not be used by several threads at once. From `541cd44d` `OAIServlet` creates a new `OAIRequest` for each request, and the transformers are its instance fields. [Servlet](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIServlet.java#L149)
- The `dcTransformers.clear()` calls from `888ceb3a` did not make the shared objects safe on their own; the per-request instance does.
- The 2.0 schema has no `doi` for `dokument` and `ext_zdroj` (`amcr_2.1_2.0.xslt` removes it), so `oai_dc` on 2.0 has no `doi:` identifier for them. This is by design.

### Failure mechanism

With Saxon 8.7, two threads that use one `Transformer` at the same time can leave its global variable `base_url_id` permanently marked as being evaluated. Every later evaluation then throws `Circular definition of variable base_url_id`, even from a single thread, until the object is discarded by a Tomcat restart. This explains each part of the reports:

- **Only some sets.** Only records that use the variable fail. A fully restricted record becomes a bare `HTTP/1.1 403 Forbidden` in `oai_dc` without it, so it still transforms. `heslo`, `let`, `organizace`, `osoba` and `ruian_katastr` fail completely, mixed sets fail for their readable records, and anonymous `uzivatel` appears healthy.
- **Only one version.** Each endpoint version has its own `Transformer`, so 2.2 can fail while 2.0 and 2.1 work.
- **Restart helps.** The broken object lives in a static field.

Saxon-HE 13.1 does not get stuck, but a shared `Transformer` still throws exceptions and also returns wrong output. The library upgrade alone is therefore not a fix, and the transformers must never return to `static` fields.

### Discovery recipes

1. **Format matrix.** Request `ListRecords` for every top-level set, on each version and with each prefix. Every non-deleted record's `metadata` child must be `oai_dc:dc` for `oai_dc` and `amcr:amcr` in the endpoint's namespace for `oai_amcr`. `heslo` and `let` are the most sensitive sets, because none of their records is restricted.
2. **Paging.** Follow `resumptionToken` for about ten pages in several sets and check the format on every page.
3. **Concurrency (test only).** Take a few restricted and a few readable records from each set in recipe 1. Save a `GetRecord` baseline for each role, version and prefix, then repeat the same requests in random order from about ten workers, mixed with `ListRecords`. Each response must equal its baseline apart from `responseDate`.
4. **Backend revision.** Compare the first `oai_dc` record with the marker table above. For certainty, run `metadata_DC.xslt` locally with both Saxon versions on the served `oai_amcr` records, apply the post-processing of `transformToDC`, and compare the bytes with the served `oai_dc`.
5. **Local reproduction.** Let two threads share one Saxon 8.7 `Transformer` built from `metadata_DC.xslt` for a few seconds, then use it from one thread. The failure persists and shows the per-set pattern above.
6. **Role view.** OAI-PMH accepts Basic auth. Test accounts are provided by the operator per session and are never recorded here.

### Verification commands

```bash
# metadata roots on one page: expect only oai_dc:dc
curl -s "https://api-test.aiscr.cz/2.2/oai?verb=ListRecords&metadataPrefix=oai_dc&set=heslo" | grep -o -E '<(oai_dc:dc|amcr:amcr) ' | sort | uniq -c
# one record (repeat for 2.0 and 2.1)
curl -s "https://api-test.aiscr.cz/2.2/oai?verb=GetRecord&metadataPrefix=oai_dc&identifier=https%3A%2F%2Fapi-test.aiscr.cz%2Fid%2F<IDENT>"
# role view (operator-provided credentials; never record the password)
curl -s -u "<EMAIL>:<PASSWORD>" "https://api-test.aiscr.cz/2.2/oai?verb=GetRecord&metadataPrefix=oai_dc&identifier=https%3A%2F%2Fapi-test.aiscr.cz%2Fid%2F<IDENT>"
```

## Current verification (2026-12-29, test `api-test.aiscr.cz`, backend at `12cee8fd` or later)

**Expected behaviour.** The issue asks for the cause of the occasional `oai_dc` to `oai_amcr` swap to be found and fixed. The implementation claims to compile the stylesheet for each request and updates Saxon. Every `oai_dc` response must therefore be Dublin Core in every set and version, also under concurrent load, and the new Saxon must not change the content.

**Backend revision.** Replaying the transformation locally on 1,781 served records gave byte-identical output with Saxon-HE 13.1 for all of them, and for none with Saxon 8.7. The frontend bundle still reads `v4.1.0-61-gbd87f175-dirty`.

### Verified behaviour matrix

| Capability | Result |
| --- | --- |
| `ListRecords`, 18 sets and no set, 2.0/2.1/2.2, both prefixes (114 requests, 6 workers) | 10,686 records, all in the requested format and namespace ✓ |
| `resumptionToken` harvest in `oai_dc`, 10 to 12 pages in each of 6 sets | 6,400 records, all Dublin Core, no duplicates ✓ |
| Concurrent mix of roles, versions and prefixes (10 workers, 35 s, 38 requests/s) | 1,331 responses: 1,102 `GetRecord` equal to their baseline, 229 `ListRecords` all Dublin Core, no errors ✓ |
| Roles anonymous, B, C, D on 44 records | all in the requested format; `oai_dc` and `oai_amcr` withhold the same whole records for each role ✓ |
| Dublin Core content, Saxon 8.7 against 13.1 (1,781 records) | same elements and values; only the layout differs ✓ |
| Version, `forbidden` and KAT stylesheets, Saxon 8.7 against 13.1 (10,140 local transformations) | canonically equal ✓ |
| OAI-PMH errors: missing and unknown verb, prefix, set, token and identifier, empty result | expected error codes ✓ |
| Response time on test | median 185 ms and 95th percentile 761 ms in the concurrent mix; not compared with the old build |
| Production, 2.2 | ✗ D01, still the old build |
| Production, 2.0 and 2.1 (7 requests) | Dublin Core ✓ |

Local reproduction with four threads for 10 s, on 280 records from seven sets:

| Saxon | `Transformer` | During concurrent use | Afterwards, one thread |
| --- | --- | --- | --- |
| 8.7 | shared (old code) | 1,210,938 exceptions | 244 of 280 records still fail |
| 8.7 | per call | no failure | - |
| 13.1 | shared | 1,854 exceptions and 1,754 wrong outputs | all succeed |
| 13.1 | per call (stricter than the new code, which has one per request) | no failure | - |

### Known defects

- **oai-dublin-core-D01 - High. Fixed on test, present on production.** `oai_dc` returns `amcr:amcr` for records that need the `base_url_id` variable, after concurrent requests have broken the shared Saxon 8.7 `Transformer`.
  - **Production evidence (2026-12-29).** Production has the Saxon 8.7 layout. In the first two `oai_dc` responses on 2.2, requested in parallel at 11:48:11 UTC, the leading records were Dublin Core and the later ones `amcr`. Every later response had `amcr` for all readable records.
  - **Trigger.** The fault most probably started with this run's own two parallel requests. Another client's request at the same moment cannot be excluded.
  - **Not a data fault.** The failing `heslo`, `let` and `adb` records transform correctly with a fresh 8.7 `Transformer` and match production's own 2.0 output.
  - **Remedy.** A Tomcat restart clears the state until the next collision. Deploying `541cd44d` or later removes the cause.

### Corrections made during this run

- The first reading of the production result was that production had already been faulty before the run. The order of records inside the first two responses, and a repeated `projekt` page with 51 instead of 31 `amcr` records, showed that the change happened during the probe.
- An early layout check labelled production as Saxon 13.x. Comparison with real 8.7 output showed that both versions align the declarations. The marker table above lists what really differs.

### Maintainer-assisted and unverified

- **Production log (maintainer-assisted).** Requires access to the Tomcat log. `Circular definition of variable base_url_id` is expected there at the times of the incidents, including 2026-12-29 from 11:48:11 UTC.
- **Production after deployment (maintainer-assisted).** Requires the release and the operator's approval. Confirm the Saxon 13.1 layout first, then run recipes 1 and 2.

### Pre-existing observations

These predate the changes for [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) and carry no severity.

- **oai-dublin-core-D02 - open.** When a transformation throws, `OAIRequest` only logs the exception and sends the untransformed data with HTTP 200. The maintainer asked for it to be fixed together with D01, so the issue comment lists it. Established from the source; no transformation failure was found on test. It affects three places:
  - the Dublin Core transformation sends `amcr` instead of `oai_dc`; [source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L595)
  - the schema version transformation sends another version than the one requested; [source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L577)
  - the KAT history masking from [ARUP-CAS/aiscr-digiarchiv-2#1163](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1163) sends the protected location unmasked, which is the most serious case. [source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L629)

  The `forbidden` transformation is safe, because its fallback is a fixed 403 message. Letting the exception through is not enough: `listRecords` and `getRecord` catch it and answer `badArgument`.
- `GetRecord` without `identifier` or `metadataPrefix` returns the correct `badArgument`, but the explanatory text ends up in the `request` URL in place of the version (`…/identifier is missing/oai`). [getRecord](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L485)

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-29 | Test `api-test.aiscr.cz`, backend at `12cee8fd` or later; production `api.aiscr.cz`, build with Saxon 8.7 | First verification. Cause established and reproduced; D01 fixed on test and present on production. |
