# Feedback mail delivery - testing scenario

**Key:** feedback-mail (feature)

**Scope:** Record feedback, recipient and reply address, submission status, reCAPTCHA assessment, send interval, and errors in [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). The scenario also carries the locale-request hardening that shipped under the same issue and has no scenario of its own. Organization search and file access are covered in [Permission model](permissions.md).

**Principle:** concrete record ids are deliberately not embedded, because record states drift. Use the discovery recipes below to find fresh candidates.

## Durable knowledge

> Amend this half where a run found it incomplete or wrong; never re-derive it.

### Environments and endpoints

- [Digiarchiv staging](https://digiarchiv-test.aiscr.cz/) serves the record page and feedback dialog. Angular calls `/api/feedback` to send and `/api/feedback?verify=true` to assess a reCAPTCHA token. Both reach `FeedbackServlet`, which is also reachable on staging as `/feedback`. Only POST is processed; GET returns `405`.
- The Angular main bundle (`main-<hash>.js`) embeds a frontend revision `v4.1.0-<n>-g<sha>`. The backend is built separately, so establish its revision by behaviour: unknown locales return `{}` from `6728254a`, and the `412` rejection body is plain text before `4a171df0` and a JSON object from `4a171df0`.
- [Client configuration](https://digiarchiv-test.aiscr.cz/api/config) is public and also read by the servlet: `reCaptchaScore` is the score threshold and `serverUrl` is the base of the record link in the message.
- `POST /api/user/login` with a JSON body `{user, pwd}` signs a session in. `GET /api/user/logout` invalidates the session, which also discards any stored reCAPTCHA assessment.
- `/api/assets/i18n/<lang>.json` serves the UI dictionary. The servlet takes the locale from the first two characters of the last path segment.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.
- The maintainer holds staging test accounts per role. Refer to them by role only; never record their addresses or passwords.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission delivers one message to the configured AMČR inbox. The visitor's address is used for replies only. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- The submit response must be one JSON object. The Angular dialog displays the success message and closes after a successful result. A failed or rejected send should display a generic error. [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Feedback dialog](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L76)
- reCAPTCHA flow since `a4f0cfb2` and `cb6f83c2`: `index.html` loads Google's `api.js?render=<siteKey>` on every page; the badge has been hidden by global CSS since `a7b13aef`. When the dialog opens it obtains a token and posts `{event: {token, siteKey}}` to the assessment route. The send button stays disabled until the answer is `{"valid": true}`. The servlet forwards the request body unchanged to the reCAPTCHA Enterprise assessments API, stores the whole assessment in the session attribute `reCaptcha`, and answers `{valid}`. A repeated token is answered from the stored assessment, whose `event.token` the cached branch reads. [Assessment](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L66) · [Token request](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L60)
- The send gate answers `412` when the session holds no assessment, `401` when the stored assessment is invalid or its score is not above `reCaptchaScore`, and `429` with `Retry-After` when the same remote address sent within `feedbackInterval`. That server setting defaults to 5000 ms and is keyed on `getRemoteAddr()`. Only then is mail sent and the address time recorded. The stored assessment is not removed after a send, and the threshold is read with `optInt`. [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L103) · [Interval](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/AppState.java#L20)
- For a signed-in user the dialog pre-fills the name and email from the account, and both fields stay editable. The servlet takes the sender address from the account `email` and ignores the form address unless the account has no `email` key. [Pre-fill](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L53) · [Email field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L13) · [Sender selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L55)
- The `401` and `429` bodies are plain text under a JSON content type. The `412` body is JSON from `4a171df0`. The client `post()` has no error handler and the dialog subscribes to success only.
- The message links to `serverUrl` + `id/` + `ident_cely` since `30a91d84`, so a staging message links to the staging record. [Message body](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L166)
- `I18n.getLocale` returns `{}` for a language that the server setting `langs` does not list. That setting is `["cs", "en"]` since `6728254a`. [Locale check](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/I18n.java#L143)

### Discovery recipes

1. Find any public `dokument` on staging with ordinary search and open its feedback action. Record the frontend revision from the main bundle and establish the backend with the markers above.
2. With SMTP capture or controlled test inboxes, use the normal dialog once signed out and once with a role test account. Wait for the send button to enable. Record delivery to AMČR, whether an account copy was sent, Reply-To, From, and the host of the record link.
3. For each submission, record whether the success message appears and the dialog closes. Use the browser's Network panel to check that the submit response parses as a single JSON object. Retain the parse result without saving submitted data.
4. In the same browser session, open the dialog again and send after more than `feedbackInterval`, then send once more within it. Record whether the button enables and what the user sees on the rejected send. Repeat signed in, then sign out and send once more.
5. Exercise the rejection paths without mail with the verification commands below. Each assessment request consumes one reCAPTCHA Enterprise assessment, so keep them to a handful per run.
6. Use a controlled mail transport or redacted deployment logs to confirm generic user-facing failure and zero delivery when the CAPTCHA or primary mail transport fails.

### Verification commands

Windows PowerShell 5.1 strips quotes from native arguments and prefixes piped input with a byte-order mark. Pass JSON bodies to `curl.exe` from files. For a signed-in probe, use `Invoke-WebRequest` with one `WebRequestSession`.

~~~powershell
$u = 'https://digiarchiv-test.aiscr.cz'
curl.exe -s -o NUL -w '%{http_code}\n' "$u/api/feedback"
# empty.json holds {}
curl.exe -s -c jar.txt -b jar.txt -H 'Content-Type: application/json' --data-binary '@empty.json' -w '\n%{http_code}\n' "$u/api/feedback"
# bogus.json holds {"event":{"token":"<any invalid string>","siteKey":"<siteKey from index.html>"}}
curl.exe -s -c jar.txt -b jar.txt -H 'Content-Type: application/json' --data-binary '@bogus.json' "$u/api/feedback?verify=true"
curl.exe -s -c jar.txt -b jar.txt -H 'Content-Type: application/json' --data-binary '@empty.json' -w '\n%{http_code}\n' "$u/api/feedback"
curl.exe -s "$u/api/config"
curl.exe -s -o NUL -w '%{http_code} %{size_download}\n' "$u/api/assets/i18n/<lang>.json"
~~~

Expect `405` for GET. Without an assessment the send returns `412`. The invalid token returns `{"valid":false}` and the following send returns `401`. Read `reCaptchaScore` and `serverUrl` from the configuration. `cs` and `en` return full dictionaries and other languages return `{}`. Allow at least one second between staging requests. No command here sends mail, because each send is refused before the mail step. Mail and valid-assessment checks use the normal dialog and require a controlled transport.

## Current verification (2026-12-11, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-WT52FNTJ.js` embeds `v4.1.0-49-g6728254a`. The backend answers unknown locales with `{}` and the `412` rejection as plain text, which places it at `6728254a`. It carries every #1169 change except `4a171df0`, which only turns the `412` body into JSON. Production was not compared: the behaviour under test is not released there, and a POST to its older servlet could send mail.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| GET on the feedback servlet | Return `405` | Both `/api/feedback` and `/feedback` returned `405` in-session. |
| Send without assessment, signed out | Rejected without mail | `412` in-session. The body is plain text under a JSON content type. |
| Send without assessment, signed in | Rejected without mail | `412` in-session with the maintainer's role B test account. |
| Invalid assessment, then send | `{"valid":false}` and a rejected send | `{"valid":false}`, then `401` with `Unauthorized. Recaptcha invalid` in-session. |
| Assessment requests bounded and validated | Repeat and malformed requests limited and rejected cleanly | **D02.** A second assessment with a new token in the same session about one second later was processed. A non-JSON body returned a Tomcat `500` page. |
| Score threshold | Low-score tokens rejected | **D06.** Staging `reCaptchaScore` is `-1`, and the source truncates the threshold to an integer. |
| One assessment per send | A passed assessment cannot be replayed for more sends | **D07.** The source keeps the assessment for the whole session. Not demonstrated on staging. |
| Stored-assessment robustness | Later assessments in the session keep working | **D08.** After an assessment request with an empty `event`, two well-formed requests in the same session returned `500`. |
| Signed-out delivery and confirmation | AMČR receives the message, the form address is reply-only, and the dialog confirms and closes | The maintainer confirmed this on staging. |
| Repeat sends, signed in and after sign-out | Further sends after the interval succeed and the button does not stay disabled | The maintainer confirmed a second send after the interval while signed in and another after signing out. The account copy was confirmed in the previous run and not re-checked. |
| Record link in the message | Points to the source instance | The maintainer confirmed it on staging. The staging `serverUrl` is the staging host. |
| Rejected send within the interval | Generic error shown | **D05.** The maintainer reports that the dialog shows nothing and only withholds the confirmation. |
| Sender email for a signed-in user | Fixed to the account email, visibly | **D10.** The maintainer reports that the field can be rewritten but the change has no effect. |
| From header and account without email | Visitor address used for replies only; no copy to an unverified address | The maintainer checked the remaining D01 items. |
| Locale requests | `cs` and `en` served, other languages empty | `cs` returned 105,877 bytes and `en` 100,694 bytes. `xx` and `de` returned `{}`. |
| Primary mail failure | Generic error and zero delivery | Not examined (D03). |

### Known defects and dispositions

- **feedback-mail-D01 — Medium, fixed.** The maintainer again confirmed AMČR delivery and Reply-To on staging; the account copy was confirmed in the previous run. The maintainer also checked the remaining items: the From header of a signed-out message and the account-without-email case. In source, signed-out feedback carries the visitor's address as From and Reply-To. A signed-in session uses the account `email` and falls back to the form address only when the account has no `email` key. [Recipient selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L55) · [Mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L162)
- **feedback-mail-D02 — Medium, still present.** The assessment branch forwards the request body unchanged to the reCAPTCHA Enterprise API and applies no interval, so every request consumes an assessment. In-session, a second request with a new token in the same session about one second after the first was processed. A body that is not JSON fails at the parse step and returns a Tomcat `500` page rather than a client error. The response remains pared down to `valid`. [Assessment request](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L82) · [Body parse](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L41)
- **feedback-mail-D03 — Low, not examined.** The mail helper logs failures and returns `{"hasError": true, "error": "Error sending mail"}`, which the dialog shows as a generic failure alert. A primary mail failure and its user-visible result still need a controlled transport. [Mail error handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L146)
- **feedback-mail-D04 — Low, fixed.** Since `30a91d84` the servlet writes only the AMČR send result. The maintainer confirmed on the current staging build that a signed-out send shows the success message and closes the dialog. [Servlet response](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53)
- **feedback-mail-D05 — Low, open.** A rejected send gives the user no message. `post()` has no error handler and the dialog subscribes to success only, so `412`, `401` and `429` responses are dropped. The `401` and `429` bodies are plain text under a JSON content type, so an error handler must not parse them as JSON. A failed assessment leaves the send button disabled without explanation, and the pending label `Verifying...` is hard-coded English. The maintainer confirmed on staging that a send rejected by the interval shows nothing. [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Dialog callback](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L81) · [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L25) · [Rejection bodies](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L115)
- **feedback-mail-D06 — Medium, open.** The score threshold cannot reject low-scoring tokens. The servlet compares the Enterprise risk score, which ranges from 0.0 to 1.0, with `getClientConf().optInt("reCaptchaScore", 0)`. `optInt` truncates a fractional threshold such as `0.5` to `0`, so the only effective thresholds are any score (`-1`), above zero (`0`) and none (`1`). Staging returns `-1`, so every token Google marks valid passes regardless of score. reCAPTCHA v3 presents no challenge, so the score is its only bot signal. [Score comparison](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L113)
- **feedback-mail-D07 — Medium, open.** A passed assessment is reusable. The send gate checks the assessment stored in the session, the send path never removes it, and nothing bounds its age. After one valid assessment the same session can keep sending, limited only by the per-address interval, which at the 5-second default allows twelve messages a minute into the AMČR inbox. Established from source only; a replay needs a valid token and sends mail. [Send path](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53) · [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L109)
- **feedback-mail-D08 — Low, open.** A stored assessment that lacks `event.token` breaks every later assessment in the session. The cached branch reads `event.token` from the stored assessment and throws, so the servlet returns `500` with `Verification failed` and the dialog's send button stays disabled with no message until sign-out or session expiry. In-session, an assessment request with an empty `event` returned `{"valid":false}`, and the next two well-formed requests in that session returned `500`. In normal use the same state follows from any upstream answer without the echoed event, such as an API error. [Cached branch](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L68)
- **feedback-mail-D09 — Low, open.** `a4f0cfb2` loads Google's reCAPTCHA script from `index.html`, so every page view of the archive loads it and contacts Google, not only visitors who open the feedback dialog. Before that commit the script was loaded through the ng-recaptcha-2 service, which only the dialog injected. The staging root page serves the script tag. [Script tag](../../../web/src/main/ng/src/index.html#L15)
- **feedback-mail-D10 — Low, open.** A signed-in user can rewrite the pre-filled sender email, but the change has no effect: the servlet uses the account `email`. The field should be locked for signed-in users whose account has an email, so that it is obvious which address is used. The maintainer observed this on staging. [Email field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L13) · [Pre-fill](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L53) · [Sender selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L55)

### Pre-existing observations

- The `500` page for a malformed body is Tomcat's default error page and names the container version (Apache Tomcat 11.0.11). This is container configuration outside this repository and predates #1169. It carries no verdict.

### Corrections made during this run

- The durable half credited the reCAPTCHA gate to `43c66d45`, `9bacc67e` and `a44cd779`. The flow was reworked in `a4f0cfb2` and `cb6f83c2`, and the durable half now describes the current flow.
- The first signed-in probe reported a login error. PowerShell had prefixed the piped JSON body with a byte-order mark, which the login servlet rejected. The `412` from that attempt was an anonymous result and is not counted as signed-in evidence. The repeated probe through one web session signed in with role B and produced the signed-in `412` recorded above.
- The previous verification recorded the signed-out confirmation as failed under D04. The maintainer's test on the current build shows that it succeeds.
- Earlier in this run D01 was recorded as changed, with the From header and the account-without-email case not examined. The maintainer then checked both, and D01 is closed as fixed.

### Maintainer-assisted and unverified

- Use a controlled mail transport or redacted staging logs to confirm the user-visible error and zero delivery for a primary SMTP failure (D03).
- After a successful send, replay the send request from the browser's Network panel after the interval without a new assessment. A delivered message demonstrates D07 on staging; the replay sends a real message to the AMČR inbox.
- Whether `getRemoteAddr()` returns the client address behind the deployment's proxy is unverified. If a proxy terminates the connection, the interval applies to all visitors together.

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-04 | Staging frontend `v4.1.0-33-g43c66d45-dirty` | The maintainer observed signed-out delivery only to the form address. Both GET routes returned `405`. Test AMČR downtime blocked the signed-in case. |
| 2026-12-08 | Staging frontend `v4.1.0-41-gc2c637fd-dirty` | The maintainer confirmed AMČR delivery, Reply-To and the signed-in dialog flow, moving D01 to changed. The signed-out confirmation failed and D04 was opened. |
