# Feedback mail delivery - testing scenario

**Key:** feedback-mail (feature)

**Scope:** Record feedback, recipient and reply address, submission status, reCAPTCHA assessment, send interval, and errors in [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). The scenario also carries the locale-request hardening that shipped under the same issue and has no scenario of its own. Organization search and file access are covered in [Permission model](permissions.md).

**Principle:** concrete record ids are deliberately not embedded, because record states drift. Use the discovery recipes below to find fresh candidates.

## Durable knowledge

> Amend this half where a run found it incomplete or wrong; never re-derive it.

### Environments and endpoints

- [Digiarchiv staging](https://digiarchiv-test.aiscr.cz/) serves the record page and feedback dialog. Since `0242f835` and `9cc23718` Angular makes a single POST to `/api/feedback` that carries the reCAPTCHA token together with the message. The separate assessment route `/api/feedback?verify=true` is gone: the parameter is ignored and the request is handled as a send. `FeedbackServlet` is also reachable on staging as `/feedback`. Only POST is processed; GET returns `405`.
- The Angular main bundle (`main-<hash>.js`) embeds a frontend revision `v4.1.0-<n>-g<sha>`. A `-dirty` build can carry later uncommitted changes: on 2026-12-16 `v4.1.0-60-g53491619-dirty` already served the `bd87f175` changes (`enterprise.js` in `index.html`, Enterprise calls in the dialog). The backend is built separately, so establish its revision by behaviour:
  - unknown locales return `{}` from `6728254a`;
  - a send without an assessment returns `412` in plain text before `4a171df0` and a JSON `412` from `4a171df0` until `29f9249b`;
  - from `0242f835` a body without a `captcha` object returns `500` `Verification failed`;
  - an invalid token returns `412` with `{"hasError":true,"error":"recaptcha_invalid"}` at `f9316f78` and the same object with HTTP `200` from `53491619`;
  - the `DUPE` allowance of `bd87f175` has no anonymous marker and shows only with a real token (recipe 6).
- The frontend (bundles and i18n dictionaries) and the backend are deployed independently on staging. On the afternoon of 2026-12-11 the frontend carried `92aaddf2` with its new dictionary keys while the servlet still answered `412` in plain text.
- The feedback dialog is in a lazy chunk. To find it, download the `chunk-<hash>.js` files referenced from the main bundle and search them for `app-feedback-dialog`. The request body built by `AppService.feedback()` lives in another lazy chunk; search for `expectedAction`.
- [Client configuration](https://digiarchiv-test.aiscr.cz/api/config) is public and also read by the servlet: `reCaptchaScore` is the score threshold and `serverUrl` is the base of the record link in the message.
- `POST /api/user/login` with a JSON body `{user, pwd}` signs a session in. `GET /api/user/logout` invalidates the session. No reCAPTCHA state is kept in the session since `0242f835`.
- `/api/assets/i18n/<lang>.json` serves the UI dictionary. The servlet takes the locale from the first two characters of the last path segment.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.
- The maintainer holds staging test accounts per role. Refer to them by role only; never record their addresses or passwords.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission delivers one message to the configured AMČR inbox. The visitor's address is used for replies only. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- Since `f9316f78` and `53491619` the outcomes the servlet anticipates are HTTP `200` JSON objects: `{"hasError": false}` for a send, and `{"hasError": true, "error": <code>}` for the interval (`Try in N seconds.`), a refused assessment (`recaptcha_invalid`) or a mail failure (`send_mail_error`). The dialog alerts `dialog.alert.feedback_failed`, then a full stop and a space, then the translation of `dialog.alert.<error>`. It displays the success message and closes on success. Exceptions end in Tomcat's `500` page. [Servlet](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L38) · [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L91)
- reCAPTCHA flow since `0242f835` and `bd87f175`: `index.html` loads Google's `enterprise.js?render=<siteKey>` on every page (`api.js` from `a4f0cfb2`); the badge has been hidden by global CSS since `a7b13aef`. The dialog no longer assesses on open. Each send obtains one token with `grecaptcha.enterprise.execute(siteKey, {action: 'myAction'})` and posts `{captcha: {event: {token, expectedAction, siteKey}}, name, mail, text, ident_cely}`. The servlet forwards `captcha` unchanged to the reCAPTCHA Enterprise assessments API and evaluates the answer before the mail step. [Assessment](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L79) · [Request body](../../../web/src/main/ng/src/app/app.service.ts#L505) · [Token](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L19)
- One assessment per message. A `sending` flag disables the button during a send and is reset only in the success callback. `dialog.alert.recaptchaTokenError` appears when obtaining the token throws or returns nothing, but the send still goes out and is refused as `recaptcha_invalid`. `getToken()` polls for the script every 100 ms without a timeout. Because the token is fetched only on Send, a blocked script leaves the button enabled until the first click and then disabled for good, with no message. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L91) · [Token polling](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L29)
- The send gate runs in this order:
  - **Interval.** A send from the same `getRemoteAddr()` within `feedbackInterval` (default 5000 ms) answers `Try in N seconds.` with `Retry-After`.
  - **Assessment.** `isValid()` requires `tokenProperties`. A token with `valid: false` is refused unless `invalidReason` is `DUPE` (since `bd87f175`). The score must then exceed `reCaptchaScore`, read with `optDouble` since `0242f835` (default `0`).
  - **Exceptions.** Any exception in the gate ends in `500` `Verification failed`: a body without `captcha`, a non-JSON answer from Google, or a missing score.
  - **Interval record.** The address time is recorded only after a request reaches the mail step, so refused attempts are not limited.

  [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L101) · [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L62) · [Interval](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/AppState.java#L20)
- The mail step reads `mail`, `name`, `text` and `ident_cely` with `getString` before sending. A missing field therefore ends in `500` `Feedback failed` without mail. That property makes the no-mail token probe of recipe 6 safe. The primary message goes to the AMČR inbox with the sender address as From and Reply-To. For a signed-in user, the account copy is attempted even when the primary send failed. The response reports the primary send only, and the interval is recorded either way. A mail failure returns `send_mail_error`, which the `cs` dictionary renders as `Nelze odeslat email`. [Mail step](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L44) · [sendMail](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L135)
- For a signed-in user the dialog pre-fills the name and email from the account. Since `f9316f78` both fields bind `disabled` to the signed-in state. The servlet takes the sender address from the account `email` and ignores the form address unless the account has no `email` key. [Pre-fill](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L56) · [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L6) · [Sender selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L46)
- The comment field has no `required` and the send button ignores it. The servlet reads `text` with `getString`, so a comment never typed is missing from the request and the send fails with `500`. A comment typed and then cleared is sent as an empty message. This predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). [Comment field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L22) · [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L47)
- The client `post()` has no error handler and the send subscription has a success callback only. After any HTTP error the `sending` flag stays set and the button stays disabled for the rest of the dialog. [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246)
- The message links to `serverUrl` + `id/` + `ident_cely` since `30a91d84`, so a staging message links to the staging record. [Message body](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L155)
- `I18n.getLocale` returns `{}` for a language that the server setting `langs` does not list. That setting is `["cs", "en"]` since `6728254a`. [Locale check](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/I18n.java#L143)

### Discovery recipes

1. Find any public `dokument` on staging with ordinary search and open its feedback action. Record the frontend revision from the main bundle and the reCAPTCHA script in `index.html`, and establish the backend with the markers above.
2. With SMTP capture or controlled test inboxes, use the normal dialog once signed out and once with a role test account. Record delivery to AMČR, whether an account copy was sent, Reply-To, From, the host of the record link, and whether the signed-in name and email look locked.
3. For each submission, record whether the success message appears and the dialog closes. Use the browser's Network panel to check that the submit response parses as a single JSON object. Retain the parse result without saving submitted data.
4. In the same browser session, send, then reopen the dialog and send again within `feedbackInterval`. Record the alert text and whether the button enables again. Also open the dialog, wait more than two minutes and send.
5. To check the token-failure path, filter the Network panel for `recaptcha`, right-click the `enterprise.js` request, choose **Block request domain**, reload, fill the form and click Send. Record the message and button state, then unblock.
6. To check whether a token is accepted more than once without sending mail, the maintainer runs `copy(await grecaptcha.enterprise.execute('<siteKey from index.html>', {action: 'myAction'}))` in the DevTools console on any staging page and hands over the token at once. Post a body carrying only the `captcha` object (`real.json` below) right away, again after more than `feedbackInterval`, and again more than two minutes after the token was issued. `500` `Feedback failed` means the gate accepted the token and the request then stopped at the missing `mail` field, before the mail step. `recaptcha_invalid` means the token was refused, and `500` `Verification failed` means the gate threw. Each post consumes one assessment and none sends mail.
7. Exercise the rejection paths without mail with the verification commands below. Each request that carries a `captcha` object consumes one reCAPTCHA Enterprise assessment, so keep them to a handful per run.
8. Use a controlled mail transport or redacted deployment logs to confirm generic user-facing failure and zero delivery when the primary mail transport fails.

### Verification commands

Windows PowerShell 5.1 strips quotes from native arguments and prefixes piped input with a byte-order mark. Pass JSON bodies to `curl.exe` from files. For a signed-in probe, use `Invoke-WebRequest` with one `WebRequestSession`. The same commands work from Git Bash with `curl` and `/dev/null`.

~~~powershell
$u = 'https://digiarchiv-test.aiscr.cz'
curl.exe -s -o NUL -w '%{http_code}\n' "$u/api/feedback"
# empty.json holds {}
curl.exe -s -c jar.txt -b jar.txt -H 'Content-Type: application/json' --data-binary '@empty.json' -w '\n%{http_code}\n' "$u/api/feedback"
# bogus.json holds {"captcha":{"event":{"token":"<any invalid string>","expectedAction":"myAction","siteKey":"<siteKey from index.html>"}}}
curl.exe -s -c jar.txt -b jar.txt -H 'Content-Type: application/json' --data-binary '@bogus.json' -w '\n%{http_code}\n' "$u/api/feedback"
# real.json has the same shape with a fresh token from recipe 6, and nothing else in the body
curl.exe -s -H 'Content-Type: application/json' --data-binary '@real.json' -w '\n%{http_code}\n' "$u/api/feedback"
curl.exe -s "$u/api/config"
curl.exe -s -o NUL -w '%{http_code} %{size_download}\n' "$u/api/assets/i18n/<lang>.json"
~~~

Expect `405` for GET. A body without `captcha` returns `500` `Verification failed` without contacting Google. The invalid token returns HTTP `200` `{"hasError":true,"error":"recaptcha_invalid"}`. Read `real.json` results as described in recipe 6. Read `reCaptchaScore` and `serverUrl` from the configuration. `cs` and `en` return full dictionaries and other languages return `{}`. Allow at least one second between staging requests, except where a recipe measures a shorter gap. No command here sends mail: none of the bodies carries `mail`, `name` or `text`. Mail checks use the normal dialog and require a controlled transport.

## Current verification (2026-12-16, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-BU4CBS6D.js` embeds `v4.1.0-60-g53491619-dirty`. `index.html` loads `enterprise.js`, and the deployed dialog and request-body chunks match the source at `bd87f175`, so the dirty build carries that commit's frontend. The `cs` dictionary serves the new `recaptcha_invalid` and `send_mail_error` keys.

The backend answers a body without `captcha` with `500` `Verification failed` and an invalid token with HTTP `200` `recaptcha_invalid`, so it is at `53491619` or later. A reused real token was accepted, which is consistent with the `DUPE` allowance of `bd87f175`, though the run cannot see Google's verdict.

Production was not compared: the behaviour under test is unreleased (`v4.1.0-60`), and a POST to its servlet could send mail.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| GET on the feedback servlet | Return `405` | `405` in-session. |
| Send without a `captcha` object | Rejected without mail | `500` `Verification failed` (Tomcat page), anonymous and in a role B session. |
| Former assessment route | No separate assessment | `?verify=true` with the old body returned `500` `Verification failed`; the route no longer assesses. |
| Invalid token | Rejected with a message | HTTP `200` `{"hasError":true,"error":"recaptcha_invalid"}`, anonymous and in a role B session. |
| Malformed body | Rejected as a client error | **D02.** A non-JSON body returned Tomcat's `500` page; a body without `captcha` returned `500`. |
| Assessment requests bounded | Repeated refused attempts limited | **D02.** Two refused requests 0.56 s apart in one session were both assessed. |
| Real token | Accepted | A fresh token supplied by the maintainer passed the gate in a no-mail probe (`500` `Feedback failed` at the missing `mail` field). |
| One token per message | A used token is refused | **D07.** The same token was accepted again 6 s later and refused about 2.5 minutes later. |
| Robustness after a bad assessment | Later requests unaffected | An empty `event` followed by an invalid token in one session returned `recaptcha_invalid` twice (D08 fixed). |
| Score threshold configurable | A fractional threshold takes effect | Read with `optDouble` (D06 fixed); staging `reCaptchaScore` is `-1`. A fractional value was not exercised. |
| Signed-out send | Confirmation shown, dialog closes, AMČR delivery with Reply-To | The maintainer confirmed it after the Enterprise switch. |
| Signed-in send | Fields visibly locked; confirmation; account copy | The maintainer confirmed it after the Enterprise switch. |
| Rejected send within the interval | Readable message; dialog usable | **D05.** The alert read `Chyba při odeslání komentáře.. dialog.alert.Try in 1 seconds.` (maintainer screenshot). |
| reCAPTCHA script blocked | User told they cannot send | **D05.** Send is enabled; after a click the button stays disabled with no message (maintainer). |
| Send with an empty comment | Button disabled until a comment is entered | Pre-existing; see the observations below (maintainer). |
| Primary mail failure | Generic error and zero AMČR delivery | Source review at the maintainer's direction (D03). Not exercised. |
| Locale requests | `cs` and `en` full; others `{}` | `cs` 106 030 B, `en` 100 826 B, `xx` 2 B. |
| reCAPTCHA script scope | Loaded only where needed | **D09.** `enterprise.js` is in `index.html` on every page. |

### Known defects and dispositions

- **feedback-mail-D01 — Medium, fixed.** The maintainer confirmed signed-out and signed-in sends with the expected delivery again after the Enterprise switch. Recipient and header code is unchanged. [Recipient selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L45) · [Mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L151)
- **feedback-mail-D02 — Medium, still present (changed).**
  - **What changed.** The separate assessment route is gone, and a message now costs one assessment instead of two.
  - **Rate.** Requests that reach Google are still unlimited, because the interval is recorded only after a request reaches the mail step. Two refused requests 0.56 s apart in one session were both assessed in-session. Each refused request also logs the full assessment at `WARNING` two or three times.
  - **Validation.** The `captcha` object is forwarded to Google unchanged, so the client still controls the whole `event`, including `siteKey` and `expectedAction`. A non-JSON body returned Tomcat's `500` page, and a body without `captcha` returned `500`.
  - **Remedies.** Record the interval for every request that reaches Google, or rate-limit `/api/feedback` in Tomcat or the proxy. Build the Google request on the server from the token alone, and reject a malformed body with `400`.

  [Assessment request](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L86) · [Gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L118) · [Body parse](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L41)
- **feedback-mail-D03 — Low, fixed by source review.** The maintainer directed that it be settled from code, because no controlled transport is available. A failed send returns HTTP `200` `{"hasError":true,"error":"send_mail_error"}`. The dialog shows it as `Chyba při odeslání komentáře.. Nelze odeslat email` and re-enables the button, and no mail goes to AMČR. For a signed-in user the account copy is still attempted (see the mail-step note above). Not exercised on staging. [sendMail](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L158)
- **feedback-mail-D04 — Low, fixed.** The maintainer confirmed again after the Enterprise switch that a send shows the success message and closes the dialog. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L101)
- **feedback-mail-D05 — Low, still present (changed).**
  - **Fixed.** Interval and reCAPTCHA rejections now reach the user as an alert, and the button re-enables afterwards.
  - **Interval message.** It renders a raw dictionary key with a doubled full stop. No `dialog.alert.Try in N seconds.` key exists, so ngx-translate returns the key itself. The maintainer's screenshot shows `Chyba při odeslání komentáře.. dialog.alert.Try in 1 seconds.`.
  - **HTTP errors.** These are still silent and leave the button disabled for the rest of the dialog, because `post()` has no error handler and the subscription has no error callback. The maintainer saw this after an empty-comment send.
  - **Blocked script.** A blocked reCAPTCHA script now ends the same way after the click (maintainer).

  Mapping the interval to a translated code, adding an error callback that resets `sending`, and adding a timeout to `getToken()` would close the remainder. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L99) · [Interval answer](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L112) · [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Token polling](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L29)
- **feedback-mail-D06 — Low, fixed.** `reCaptchaScore` is read with `optDouble` since `0242f835`, so a fractional threshold now takes effect. The deployed backend is past that commit by the markers above. Staging still serves `-1`, the team's agreed setting, and a fractional value was not exercised. [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L76)
- **feedback-mail-D07 — Low (re-graded from Medium), still present (changed), demonstrated in-session.**
  - **What changed.** The session-stored assessment is gone.
  - **Current mechanism.** `isValid()` now explicitly accepts a token Google reports as `DUPE`. In a no-mail probe, a real token was accepted, then accepted again 6 s later, then refused about 2.5 minutes later.
  - **Consequence.** One token admits a message every `feedbackInterval` per address for the token's two-minute lifetime, from any client that holds it.
  - **Why it is unnecessary.** The dialog fetches a fresh token for every send, so the allowance serves no normal flow.
  - **Grade.** It drops to Low because reuse is now bounded by the token lifetime instead of the session.
  - **Remedy.** Removing the `DUPE` exception would tie one token to one message.

  [DUPE allowance](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L69) · [Token per send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L97)
- **feedback-mail-D08 — Low, fixed.** No assessment is stored in the session any more. In-session, an assessment with an empty `event` followed by an invalid token in the same session returned `recaptcha_invalid` both times instead of `500`. [Gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L101)
- **feedback-mail-D09 — Low, still present.** `index.html` loads Google's reCAPTCHA Enterprise script on every page, and staging serves the script tag. Before `a4f0cfb2` the script was loaded through the ng-recaptcha-2 service, which only the dialog injected. [Script tag](../../../web/src/main/ng/src/index.html#L15)
- **feedback-mail-D10 — Low, fixed.** Since `f9316f78` the name and email fields bind `disabled` to the signed-in state, and the deployed dialog chunk carries that binding. The maintainer's confirmation of the signed-in send covered the locked appearance. [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L6)

### Pre-existing observations

- The `500` page for a malformed body is Tomcat's default error page and names the container version (Apache Tomcat 11.0.11), as again on 2026-12-16. This is container configuration outside this repository and predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). It carries no verdict.
- The send button enables with an empty comment. The comment field has no `required`, the button condition ignores it, and the servlet's `getString("text")` throws when the comment was never typed, which ends in `500`. On 2026-12-16 the maintainer confirmed both effects on staging:
  - such a send leaves the button grey until the dialog is reopened (the silence and the stuck button come from D05);
  - a comment typed and then deleted was sent as an empty message.

  All of this predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169): the template and the servlet read are the same before `43c66d45`. This observation carries no verdict. [Comment field](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L22) · [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L47)

### Corrections made during this run

- No conclusion moved within this run. Several durable statements were rewritten because the code changed, not because they were wrong when recorded: the assessment route, the session-stored assessment, two assessments per message, `optInt`, and the `401`, `412` and `429` statuses.

### Maintainer-assisted and unverified

- Whether `getRemoteAddr()` returns the client address behind the deployment's proxy is unverified. If a proxy terminates the connection, the interval applies to all visitors together.
- D03 was settled from source at the maintainer's direction; a real mail-transport failure was not induced.
- The `permissions-D23` to `permissions-D25` items of the same issue were not re-tested. The organization-scoping code is unchanged since their 2026-12-08 verification; see [Permission model](permissions.md).

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-04 | Staging frontend `v4.1.0-33-g43c66d45-dirty` | The maintainer observed signed-out delivery only to the form address. Both GET routes returned `405`. Test AMČR downtime blocked the signed-in case. |
| 2026-12-08 | Staging frontend `v4.1.0-41-gc2c637fd-dirty` | The maintainer confirmed AMČR delivery, Reply-To and the signed-in dialog flow, moving D01 to changed. The signed-out confirmation failed and D04 was opened. |
| 2026-12-11 | Staging frontend `v4.1.0-49-g6728254a`, backend at `6728254a` | The maintainer closed D01 and D04 as fixed. D02 was still present and D03 not examined. D05 to D10 were opened from probes, source and maintainer checks. |
| 2026-12-11 (second pass) | Staging frontend `v4.1.0-53-g92aaddf2-dirty`, backend before `4a171df0` | The maintainer demonstrated D07 by replaying a sent request. D06 was re-graded to Low. D02, D05, D08 and D10 were confirmed still present, and the empty-comment observation was recorded. |
