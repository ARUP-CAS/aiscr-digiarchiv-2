# Feedback mail delivery - testing scenario

**Key:** feedback-mail (feature)

**Scope:** Record feedback, recipient and reply address, submission status, reCAPTCHA assessment, send interval, and errors in [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). The scenario also carries the locale-request hardening that shipped under the same issue and has no scenario of its own. Organization search and file access are covered in [Permission model](permissions.md).

**Principle:** concrete record ids are deliberately not embedded, because record states drift. Use the discovery recipes below to find fresh candidates.

## Durable knowledge

> Amend this half where a run found it incomplete or wrong; never re-derive it.

### Environments and endpoints

- [Digiarchiv staging](https://digiarchiv-test.aiscr.cz/) serves the record page and feedback dialog. Angular calls `/api/feedback` to send and `/api/feedback?verify=true` to assess a reCAPTCHA token. Both reach `FeedbackServlet`, which is also reachable on staging as `/feedback`. Only POST is processed; GET returns `405`.
- The Angular main bundle (`main-<hash>.js`) embeds a frontend revision `v4.1.0-<n>-g<sha>`. The backend is built separately, so establish its revision by behaviour: unknown locales return `{}` from `6728254a`, and the `412` rejection body is plain text before `4a171df0` and a JSON object from `4a171df0`.
- The frontend (bundles and i18n dictionaries) and the backend are deployed independently on staging. On the afternoon of 2026-12-11 the frontend carried `92aaddf2` with its new dictionary keys while the servlet still answered `412` in plain text.
- The feedback dialog is in a lazy chunk. To find it, download the `chunk-<hash>.js` files referenced from the main bundle and search them for `app-feedback-dialog`.
- [Client configuration](https://digiarchiv-test.aiscr.cz/api/config) is public and also read by the servlet: `reCaptchaScore` is the score threshold and `serverUrl` is the base of the record link in the message.
- `POST /api/user/login` with a JSON body `{user, pwd}` signs a session in. `GET /api/user/logout` invalidates the session, which also discards any stored reCAPTCHA assessment.
- `/api/assets/i18n/<lang>.json` serves the UI dictionary. The servlet takes the locale from the first two characters of the last path segment.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.
- The maintainer holds staging test accounts per role. Refer to them by role only; never record their addresses or passwords.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission delivers one message to the configured AMČR inbox. The visitor's address is used for replies only. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- The submit response must be one JSON object. The Angular dialog displays the success message and closes after a successful result. A failed or rejected send should display a generic error. [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Feedback dialog](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L85)
- reCAPTCHA flow since `a4f0cfb2` and `cb6f83c2`: `index.html` loads Google's `api.js?render=<siteKey>` on every page; the badge has been hidden by global CSS since `a7b13aef`. The dialog obtains a token and posts `{event: {token, siteKey}}` to the assessment route. The servlet forwards the request body unchanged to the reCAPTCHA Enterprise assessments API, stores the whole assessment in the session attribute `reCaptcha`, and answers `{valid}`. A repeated token is answered from the stored assessment, whose `event.token` the cached branch reads. [Assessment](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L72) · [Token request](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L63)
- Since `c998c259` and `29f9249b` the dialog runs the assessment when it opens and again immediately before each send, so one message costs two assessments and a token older than two minutes no longer blocks a send. A `sending` flag disables the button during a send. The message `dialog.alert.recaptchaTokenError` appears when obtaining the token throws or returns nothing. `getToken()` polls for the script every 100 ms without a timeout, so a blocked script leaves the button disabled without a message. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L85) · [Token polling](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L15)
- The send gate answers `412` when the session holds no assessment, `401` when the stored assessment fails `isValid()`, and `429` with `Retry-After` when the same remote address sent within `feedbackInterval`. That server setting defaults to 5000 ms and is keyed on `getRemoteAddr()`. Only then is mail sent and the address time recorded. `isValid()` (since `c998c259`) requires a valid token and a score above `reCaptchaScore`, read with `optInt`. The stored assessment is not removed after a send and its age is not checked. [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L104) · [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L66) · [Interval](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/AppState.java#L20)
- For a signed-in user the dialog pre-fills the name and email from the account. Since `c998c259` both fields are `readonly`, which blocks typing but keeps the editable appearance and the cursor. The servlet takes the sender address from the account `email` and ignores the form address unless the account has no `email` key. [Pre-fill](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L56) · [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L7) · [Sender selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L55)
- The comment field has no `required` and the send button ignores it. The servlet reads `text` with `getString`, so a comment never typed is missing from the request and the send fails with `500`, while a comment typed and then cleared is sent as an empty message. This predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). [Comment field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L22) · [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L56)
- The `401` and `429` bodies are plain text under a JSON content type. The `412` body is JSON from `4a171df0`. The client `post()` has no error handler and the send subscription has a success callback only, so after an HTTP error the `sending` flag stays set and the button stays disabled for the rest of the dialog.
- The message links to `serverUrl` + `id/` + `ident_cely` since `30a91d84`, so a staging message links to the staging record. [Message body](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L161)
- `I18n.getLocale` returns `{}` for a language that the server setting `langs` does not list. That setting is `["cs", "en"]` since `6728254a`. [Locale check](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/I18n.java#L143)

### Discovery recipes

1. Find any public `dokument` on staging with ordinary search and open its feedback action. Record the frontend revision from the main bundle and establish the backend with the markers above.
2. With SMTP capture or controlled test inboxes, use the normal dialog once signed out and once with a role test account. Wait for the send button to enable. Record delivery to AMČR, whether an account copy was sent, Reply-To, From, and the host of the record link.
3. For each submission, record whether the success message appears and the dialog closes. Use the browser's Network panel to check that the submit response parses as a single JSON object. Retain the parse result without saving submitted data.
4. In the same browser session, open the dialog again and send after more than `feedbackInterval`, then reopen and send once more within it. Record whether the button enables and what the user sees on the rejected send. Repeat signed in, then sign out and send once more. Also open the dialog, wait more than two minutes and send.
5. To check the token-failure path, filter the Network panel for `recaptcha`, right-click the `api.js` request, choose **Block request domain**, reload and open the dialog. Record the message and button state, then unblock.
6. To check whether an assessment can be replayed, send once through the dialog, wait more than two minutes without reopening it, then right-click the POST `feedback` request, choose **Copy → Copy as fetch** and run it in the Console. A `200` means the stored assessment was reused. This sends a real message.
7. Exercise the rejection paths without mail with the verification commands below. Each assessment request consumes one reCAPTCHA Enterprise assessment, so keep them to a handful per run.
8. Use a controlled mail transport or redacted deployment logs to confirm generic user-facing failure and zero delivery when the primary mail transport fails.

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

## Current verification (2026-12-11 afternoon, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-CUVRE3VT.js` embeds `v4.1.0-53-g92aaddf2-dirty`. Its feedback dialog chunk matches the source at `29f9249b`, and the `cs` dictionary carries the new `recaptchaTokenError` key. The servlet still answers `412` in plain text, so the backend was not redeployed and predates `4a171df0`. The servlet change in `c998c259` only refactors `isValid()` and does not alter behaviour. Production was not compared: the behaviour under test is not released there, and a POST to its older servlet could send mail.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| GET on the feedback servlet | Return `405` | `405` in-session. |
| Send without assessment | Rejected without mail | `412` in-session; plain-text body. |
| Invalid assessment, then send | `{"valid":false}` and a rejected send | `{"valid":false}`, then `401` in-session. |
| Assessment requests bounded and validated | Repeat and malformed requests limited and rejected cleanly | **D02.** A second assessment with a new token in the same session 0.18 s after the first was processed. A non-JSON body returned a Tomcat `500` page. |
| Score threshold configurable | A fractional threshold takes effect when configured | **D06.** Read with `optInt`; staging `reCaptchaScore` is `-1`. The team's policy is no score filtering. |
| One assessment per send | A passed assessment cannot be replayed for more sends | **D07.** The maintainer replayed a sent request several times, minutes after the two-minute token lifetime, and each replay returned `200`. |
| Stored-assessment robustness | Later assessments in the session keep working | **D08.** After an assessment request with an empty `event`, a well-formed request in the same session returned `500`. |
| Signed-in send | Name and email locked visibly; confirmation shown and dialog closes | The send confirms and closes. **D10:** the fields block typing but look editable and accept the cursor. |
| Signed-out send | Confirmation shown and dialog closes | The maintainer confirmed it after the dialog change. |
| Send after more than two minutes | The send succeeds | The maintainer confirmed it. |
| Rejected send within the interval | Generic error shown and the dialog stays usable | **D05.** The maintainer confirmed that nothing is shown and the button stays disabled. |
| reCAPTCHA script blocked | User cannot send | The button stays disabled without a message. The maintainer accepts this. |
| Send with an empty comment | Button disabled until a comment is entered | The button enables with name and email alone, and the send fails silently (maintainer). Pre-existing; see the observations below. |
| Primary mail failure | Generic error and zero delivery | Not examined (D03). |

### Known defects and dispositions

- **feedback-mail-D01 — Medium, fixed.** The maintainer confirmed signed-in and signed-out sends again after the dialog change. Header and account-copy checks from the earlier run were not repeated; the server code is unchanged. [Recipient selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L55) · [Mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L157)
- **feedback-mail-D02 — Medium, still present.** The assessment branch forwards the request body unchanged to the reCAPTCHA Enterprise API and applies no interval, so every request consumes an assessment; the client now spends two per message. In-session, a second request with a new token in the same session 0.18 s after the first was processed, and a non-JSON body returned a Tomcat `500` page rather than a client error. A request limit in Tomcat or the proxy for `/api/feedback` would bound the rate. Building the Google request on the server from the token alone, and rejecting a malformed body with `400`, would close the validation gap. [Assessment request](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L85) · [Body parse](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L41)
- **feedback-mail-D03 — Low, not examined.** The mail helper logs failures and returns `{"hasError": true, "error": "Error sending mail"}`, which the dialog shows as a generic failure alert. A primary mail failure and its user-visible result still need a controlled transport. [Mail error handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L141)
- **feedback-mail-D04 — Low, fixed.** The maintainer confirmed after the dialog change that a signed-out send shows the success message and closes the dialog. [Servlet response](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53)
- **feedback-mail-D05 — Low, still present.** `c998c259` adds a message for a failed token fetch and removes the hard-coded `Verifying...` label. A rejected send still gives the user no message: `post()` has no error handler and the send subscription has a success callback only. After the rejection the `sending` flag stays set, so the button stays disabled for the rest of the dialog. The maintainer confirmed both on staging for a send within the interval. An assessment answered with `{"valid":false}` also returns without a message. A send with an empty comment ends the same way, through the pre-existing `500` recorded under the observations below. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L96) · [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Rejection bodies](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L114)
- **feedback-mail-D06 — Low, still present (re-graded from Medium).** The developer states that the team agreed not to filter by score and that a threshold can be added later through `reCaptchaScore`. The key already exists in the client configuration, and staging serves `-1`. A threshold cannot be added that way, because `optInt` truncates a fractional value: `0.5` becomes `0`, so the only effective settings are any score (`-1`), above zero (`0`) and none (`1`). Reading the value with `optDouble` would make the key work as described. The grade drops to Low because no filtering is intended today. [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L69)
- **feedback-mail-D07 — Medium, still present, demonstrated on staging.** A passed assessment is reusable for the whole session. The send gate checks the assessment stored in the session, the send path never removes it, and nothing checks its age. The developer states that it is valid only for the token lifetime of two minutes. The maintainer replayed a sent request from the browser several times, minutes later and without a new assessment, and each replay returned `200`. The client's fresh assessment before each send does not change this, because the send request can be issued directly. Removing the stored assessment after a send would tie one assessment to one message. [Send path](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53) · [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L104)
- **feedback-mail-D08 — Low, still present.** A stored assessment that lacks `event.token` breaks every later assessment in the session. The cached branch reads `event.token` from it and throws, so the servlet returns `500` with `Verification failed`. In-session, an assessment request with an empty `event` returned `{"valid":false}`, and the next well-formed request returned `500`. The dialog now shows the token-error message in that state, but the session stays unusable until sign-out or expiry. In normal use the same state follows from any upstream answer without the echoed event, such as an API error. [Cached branch](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L74)
- **feedback-mail-D09 — Low, still present.** `index.html` still loads Google's reCAPTCHA script on every page, and staging serves the script tag. Before `a4f0cfb2` the script was loaded through the ng-recaptcha-2 service, which only the dialog injected. [Script tag](../../../web/src/main/ng/src/index.html#L15)
- **feedback-mail-D10 — Low, still present.** Since `c998c259` the name and email fields are `readonly` for a signed-in user, so typing has no effect. They still look editable and accept the cursor, which the maintainer confirmed on staging, so the lock is not obvious. A visibly locked state, such as a disabled field or plain text, would meet the request. [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L7)

### Pre-existing observations

- The `500` page for a malformed body is Tomcat's default error page and names the container version (Apache Tomcat 11.0.11). This is container configuration outside this repository and predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). It carries no verdict.
- The send button enables once name and email are filled, with the comment empty. The maintainer observed on staging that such a send does not go through and shows nothing. The comment field has no `required`, the button condition ignores it, and the servlet's `getString("text")` throws when the comment was never typed, which ends in `500`. Per the source, a comment typed and then cleared is sent as an empty message. All three predate [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169): the template and the servlet read are the same before `43c66d45`. The silence and the stuck button come from D05. This observation carries no verdict. [Comment field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L22) · [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L56)

### Corrections made during this run

- No conclusion moved within this run. D07 changes from source-only to demonstrated by the maintainer's replay, and D06 is re-graded on the developer's statement of the agreed policy.

### Maintainer-assisted and unverified

- Use a controlled mail transport or redacted staging logs to confirm the user-visible error and zero delivery for a primary SMTP failure (D03).
- Whether `getRemoteAddr()` returns the client address behind the deployment's proxy is unverified. If a proxy terminates the connection, the interval applies to all visitors together.

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-04 | Staging frontend `v4.1.0-33-g43c66d45-dirty` | The maintainer observed signed-out delivery only to the form address. Both GET routes returned `405`. Test AMČR downtime blocked the signed-in case. |
| 2026-12-08 | Staging frontend `v4.1.0-41-gc2c637fd-dirty` | The maintainer confirmed AMČR delivery, Reply-To and the signed-in dialog flow, moving D01 to changed. The signed-out confirmation failed and D04 was opened. |
| 2026-12-11 | Staging frontend `v4.1.0-49-g6728254a`, backend at `6728254a` | The maintainer closed D01 and D04 as fixed. D02 was still present and D03 not examined. D05 to D10 were opened from probes, source and maintainer checks. |
