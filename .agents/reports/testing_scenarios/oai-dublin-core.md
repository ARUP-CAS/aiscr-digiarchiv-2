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

- Error responses tell the later builds apart: an invalid date (`from=abc`) returns HTTP 500 only at `a818360f`, and `GetRecord` with a foreign identifier returns `badArgument` with the text `invalid identifier` from `227450ce` until D04 is fixed.

### Architecture and implementation facts

- `OAIRequest.appendRecord` filters the stored XML by role, converts it to the endpoint's schema version, and for `oai_dc` runs `metadata_DC.xslt`. The stylesheet is compiled per `amcr` namespace, so each endpoint version has its own `Transformer`. [appendRecord](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L540) · [getDcTransformer](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L61)
- `OAIRequest` handles a failed transformation differently by place and build. Originally the exception was only logged and the unprocessed XML was sent with HTTP 200, so a client saw a valid response in the wrong format. The Dublin Core transformation ends the request with HTTP 500 from `a818360f`, the version and `forbidden` transformations from `6fa1269b`. The KAT masking still logs and continues (D02). [Dublin Core](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L596) · [Version](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L580)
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
6. **Invalid arguments.** Send an invalid date in `from` and `until`, a quotation mark in `identifier` (`GetRecord` and `ListMetadataFormats`), a colon in `resumptionToken`, a foreign identifier, and unknown sets, prefixes and tokens. Each must return HTTP 200 with an OAI-PMH error code, and no response may show an exception text.
7. **Role view.** OAI-PMH accepts Basic auth. Test accounts are provided by the operator per session and are never recorded here.
8. **KAT masking.** Sign in as B or C and page through `archeologicky_zaznam:akce` in `oai_amcr` for a record with a higher `pristupnost` and a `KAT` history entry. Such records are rare. Anonymous users do not see them, because the records are withheld whole.

### Verification commands

```bash
# metadata roots on one page: expect only oai_dc:dc
curl -s "https://api-test.aiscr.cz/2.2/oai?verb=ListRecords&metadataPrefix=oai_dc&set=heslo" | grep -o -E '<(oai_dc:dc|amcr:amcr) ' | sort | uniq -c
# one record (repeat for 2.0 and 2.1)
curl -s "https://api-test.aiscr.cz/2.2/oai?verb=GetRecord&metadataPrefix=oai_dc&identifier=https%3A%2F%2Fapi-test.aiscr.cz%2Fid%2F<IDENT>"
# role view (operator-provided credentials; never record the password)
curl -s -u "<EMAIL>:<PASSWORD>" "https://api-test.aiscr.cz/2.2/oai?verb=GetRecord&metadataPrefix=oai_dc&identifier=https%3A%2F%2Fapi-test.aiscr.cz%2Fid%2F<IDENT>"
```

## Current verification (2026-12-30, test `api-test.aiscr.cz`, backend at `227450ce` or later)

**Expected behaviour.** Every `oai_dc` response is Dublin Core in every set and version, also under concurrent load (D01). A failed transformation ends the whole request with HTTP 500 instead of sending unprocessed data (D02). Invalid arguments return their OAI-PMH error codes, and no response shows an exception text (D03).

### Verified behaviour matrix

| Capability | Result |
| --- | --- |
| `ListRecords`, 18 sets and no set, 2.0/2.1/2.2, both prefixes (114 requests, up to 8 workers) | 10,686 records, all in the requested format and namespace ✓ |
| `resumptionToken` harvest in `oai_dc`, 10 to 12 pages in each of 6 sets | 6,400 records, all Dublin Core, no duplicates ✓ |
| Concurrent mix of roles, versions and prefixes (10 workers, 35 s, 35 requests/s) | 1,211 responses: 999 `GetRecord` equal to their baseline, 212 `ListRecords` all Dublin Core, no errors ✓ |
| Roles anonymous, B, C, D on 44 records | all in the requested format; `oai_dc` and `oai_amcr` withhold the same whole records for each role ✓ |
| Invalid date in `from` or `until`, quotation mark or backslash in the `GetRecord` identifier | `badArgument` ✓ |
| HTTP 500 page | generic text, no exception or Solr address ✓ |
| `GetRecord` without `identifier` or `metadataPrefix` | `badArgument` with the reason, and the correct `request` URL ✓ |
| `GetRecord` with an identifier outside this repository | ✗ D04 |
| Quotation mark, colon or parenthesis in `resumptionToken`, quotation mark in the `ListMetadataFormats` identifier | ✗ D05 |
| KAT masking in normal operation (`akce` with `pristupnost` D, roles B and C) | masked in `ListRecords` and in `GetRecord` on 2.0/2.1/2.2 ✓ |
| Failed Dublin Core, version or `forbidden` transformation | HTTP 500 by source review; not provoked on test |
| Failed KAT masking | ✗ D02, by source review |
| Production | - not examined; the latest release is still v4.1.1 |

### Known defects

- **oai-dublin-core-D01 - High. Fixed on test, not examined on production.** `oai_dc` returns `amcr:amcr` after concurrent requests have broken the shared Saxon 8.7 `Transformer`. On 2026-12-29 production still ran the old build, and no newer release exists.
- **oai-dublin-core-D02 - partly fixed, open.** Predates [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) and therefore carries no severity. The version transformation is fixed. When the KAT history masking fails, `filter` still logs the exception and sends the protected location unmasked with HTTP 200. [Source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L630)
- **oai-dublin-core-D03 - Medium. Fixed.** Invalid dates and identifiers in `ListRecords`, `ListIdentifiers` and `GetRecord` return `badArgument`, and the error page is generic.
- **oai-dublin-core-D04 - Low. New, introduced by `227450ce`.** `GetRecord` answers `badArgument` for every identifier without this repository's prefix. OAI-PMH defines `idDoesNotExist` for an identifier that is unknown or illegal in the repository. `GetRecord` returned that before (by source), and `ListMetadataFormats` still does. [Source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L492)
- **oai-dublin-core-D05 - open.** Predates [ARUP-CAS/aiscr-digiarchiv-2#1174](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1174) and therefore carries no severity. Client values go into the Solr query without escaping. A special character in `resumptionToken` or a quotation mark in the `ListMetadataFormats` identifier returns HTTP 500 instead of `badResumptionToken` or `idDoesNotExist`. [Token](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L220) · [Formats](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L174)

### Corrections made during this run

- Role C withheld 5 whole records, against 6 on 2026-12-29. This is a different random sample and not a permission change: on the earlier sample role C still withholds 6.

### Maintainer-assisted and unverified

- **Production after deployment (maintainer-assisted).** Requires the release and the operator's approval. Confirm the Saxon 13.1 layout first, then run recipes 1 and 2.
- **Production log (maintainer-assisted).** Requires access to the Tomcat log. `Circular definition of variable base_url_id` is expected there at the times of the incidents, including 2026-12-29 from 11:48:11 UTC.
- **Transformation failures (unverified).** No record on test makes a transformation fail, so these results rest on the source.

### Pre-existing observations

- `listRecords` and `getRecord` answer `badArgument` with HTTP 200 also when Solr is unavailable, because they treat every Solr exception as invalid input. A harvester would then give up instead of retrying. This is the behaviour from before `a818360f`, established from the source. It carries no severity. [Source](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/oai/OAIRequest.java#L456)

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-29 (midday) | Test `api-test.aiscr.cz`, backend at `12cee8fd`; production `api.aiscr.cz`, build with Saxon 8.7 | First verification. Cause established and reproduced; D01 fixed on test and present on production, where this run's two parallel requests most probably triggered it; Saxon 13.1 confirmed to keep the content of 8.7; D02 recorded. |
| 2026-12-29 (evening) | Test `api-test.aiscr.cz`, backend at `a818360f` or later; production restarted, same old build | Regression pass. D01 holds on test, production works after the restart; D02 partly fixed; D03 found. |
| 2026-12-30 | Test `api-test.aiscr.cz`, backend at `227450ce` or later | Regression pass. D01 holds, D03 fixed; D02 remains only for the KAT masking; D04 and D05 recorded. |
