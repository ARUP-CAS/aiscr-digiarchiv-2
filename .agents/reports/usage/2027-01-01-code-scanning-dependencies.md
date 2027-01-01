# Usage log — 2027-01-01 — code scanning fixes and dependency updates (#1119)

- **When:** 2027-01-01
- **Agent / runtime:** Claude Code (VS Code extension)
- **Model / backend:** claude-opus-5-6
- **What:** Fixes for the open CodeQL alerts and library updates without a major migration, for [ARUP-CAS/aiscr-digiarchiv-2#1119](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1119), on branch `agents/claude/1119-code-scanning-dependencies`.
  - **Code:** OAI-PMH request element and version handling, session cookie issued only by Tomcat with `HttpOnly` and `Secure`, temporary file name in `ImageServlet`, content type in `FedoraServlet`, URL encoding in the file viewer.
  - **Libraries:** Angular 21.2.28, axios, express, echarts and other npm packages, five unused npm packages removed, solr-solrj 10.1.0, Jackson 2.23.0 and other Maven dependencies. Angular 22, TypeScript 7, ngx-translate 18, Apache POI 6 and Jasmine 7 were deferred.
  - **Solr:** `solr.xml` aligned with the production file, and the settings that Solr 10 rejects or ignores removed from all 15 cores, at the operator's request.
  - **GitHub:** the description of the issue was replaced with the text approved in the plan.
- **Impacted:** `web/src/main/java/**/web4/` (`oai/OAIServlet.java`, `oai/OAIRequest.java`, `LoginServlet.java`, `ImageServlet.java`, `fedora/FedoraServlet.java`), `server_config.json`, `web.xml`, `file-viewer.component.ts`, `app.config.ts`, `web/src/main/ng/package.json`, `package-lock.json`, `web/pom.xml`, `ThumbnailsGenerator/pom.xml`, `.github/dependabot.yml`, `solr/solr.xml`, `solr/*/conf/solrconfig.xml`, `solr/entities/conf/managed-schema`, and this entry.
- **Verification:** old and new builds were compared in a local setup (Apache with TLS, Tomcat 11, Solr 10.0.0, a stub of the AMČR authentication API).
  - 33 of 33 application checks passed, including 72 valid OAI-PMH requests with unchanged answers and the login flow used by the QGIS plugin.
  - The repository `solr/` folder starts on Solr 10.0.0 unmodified with 15 of 15 cores. Schemas reported by the Solr API are unchanged.
  - Both Maven modules and the Angular build pass. Angular tests: 5 of 6 fail, with the same causes as before the change.
  - `npm audit`: 75 findings before, 24 after; runtime packages 18 before, 0 after.
- **Corrections:** The operator moved the list of supported OAI versions from code to `server_config.json`, moved the HTTP to HTTPS redirect into the existing issue instead of a new one, and supplied the production `solr.xml`, which replaced the repository copy in the test setup.
- **Close-out:** CodeQL results are pending until the pull request exists. Not verified locally: login through the production Apache, file download from Fedora, indexing, XLSX export and thumbnail generation from real data.
