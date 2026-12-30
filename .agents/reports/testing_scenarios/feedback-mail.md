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
  - the `DUPE` allowance of `bd87f175` has no anonymous marker and shows only with a real token (recipe 6);
  - the interval answer is HTTP `429` with `send_mail_try_later` from `11ced5ac` and HTTP `200` with `Try in N seconds.` before it. It appears only after a send that reached the mail step, and from `773d62b7` also after a refused attempt, which makes it an anonymous marker: post the invalid token twice within 10 s.
- The frontend (bundles and i18n dictionaries) and the backend are deployed independently on staging. On the afternoon of 2026-12-11 the frontend carried `92aaddf2` with its new dictionary keys while the servlet still answered `412` in plain text.
- The feedback dialog is in a lazy chunk. To find it, download the `chunk-<hash>.js` files referenced from the main bundle and search them for `app-feedback-dialog`. The request body built by `AppService.feedback()` lives in another lazy chunk; search for `expectedAction`.
- [Client configuration](https://digiarchiv-test.aiscr.cz/api/config) is public and also read by the servlet: `reCaptchaScore` is the score threshold and `serverUrl` is the base of the record link in the message.
- `POST /api/user/login` with a JSON body `{user, pwd}` signs a session in. `GET /api/user/logout` invalidates the session. No reCAPTCHA state is kept in the session since `0242f835`.
- `/api/assets/i18n/<lang>.json` serves the UI dictionary. The servlet takes the locale from the first two characters of the last path segment.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.
- The maintainer holds staging test accounts per role. Refer to them by role only; never record their addresses or passwords.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission delivers one message to the configured AMČR inbox. The visitor's address is used for replies only. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- The outcomes the servlet anticipates are JSON objects: HTTP `200` `{"hasError": false}` for a send, HTTP `200` `{"hasError": true, "error": <code>}` for a refused assessment (`recaptcha_invalid`) or a mail failure (`send_mail_error`), and since `11ced5ac` HTTP `429` `{"hasError": true, "error": "send_mail_try_later", "sec": N}` for the interval. The dialog alerts `dialog.alert.feedback_failed`, then a full stop and a space, then the translation of `dialog.alert.<error>`. It displays the success message and closes on success. Exceptions end in Tomcat's `500` page. [Servlet](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L38) · [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L90)
- reCAPTCHA flow since `0242f835` and `bd87f175`: `index.html` loads Google's `enterprise.js?render=<siteKey>` on every page (`api.js` from `a4f0cfb2`); the badge has been hidden by global CSS since `a7b13aef`. The dialog no longer assesses on open. Each send obtains one token with `grecaptcha.enterprise.execute(siteKey, {action: 'myAction'})` and posts `{captcha: {event: {token, expectedAction, siteKey}}, name, mail, text, ident_cely}`. The servlet forwards `captcha` unchanged to the reCAPTCHA Enterprise assessments API and evaluates the answer before the mail step. [Assessment](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L80) · [Request body](../../../web/src/main/ng/src/app/app.service.ts#L509) · [Token](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L19)
- One assessment per message. A `sending` flag disables the button during a send. Since `11ced5ac` both the success and the error callback reset it. `dialog.alert.recaptchaTokenError` appears when obtaining the token throws or returns nothing, and since `773d62b7` the send then stops and the button is active again. `getToken()` polls for the script every 100 ms and gives up after 10 s. [Send](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L90) · [Token polling](../../../web/src/main/ng/src/app/shared/recaptcha.service.ts#L29)
- The send gate runs in this order:
  - **Interval.** A send from the same `getRemoteAddr()` within `feedbackInterval` (default 10000 ms since `11ced5ac`, 5000 ms before) answers `429` with `Retry-After`. The setting is server-side and does not appear in `/api/config`. The address is the visitor's own; visitors behind one VPN or network share it.
  - **Assessment.** `isValid()` requires `tokenProperties`. A token with `valid: false` is refused unless `invalidReason` is `DUPE` (since `bd87f175`). The score must then exceed `reCaptchaScore`, read with `optDouble` since `0242f835` (default `0`).
  - **Exceptions.** Any exception in the gate ends in `500` `Verification failed`: a body without `captcha`, a non-JSON answer from Google, or a missing score.
  - **Interval record.** Since `773d62b7` the address time is recorded after every request that `canSend()` handles, refused ones and `429` answers included (D11). A body that is not JSON fails earlier and records nothing.

  [Send gate](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L102) · [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L63) · [Interval](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/AppState.java#L20)
- The mail step reads `mail`, `name`, `text` and `ident_cely` with `getString` before sending. A missing field therefore ends in `500` `Feedback failed` without mail. That property makes the no-mail token probe of recipe 6 safe. The primary message goes to the AMČR inbox with the sender address as From and Reply-To. For a signed-in user, the account copy is attempted even when the primary send failed. The response reports the primary send only, and the interval is recorded either way. A mail failure returns `send_mail_error`, which the `cs` dictionary renders as `Nelze odeslat email`. [Mail step](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L44) · [sendMail](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L136)
- For a signed-in user the dialog pre-fills the name and email from the account. Since `f9316f78` both fields bind `disabled` to the signed-in state. The servlet takes the sender address from the account `email` and ignores the form address unless the account has no `email` key. [Pre-fill](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L56) · [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L6) · [Sender selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L46)
- Since `773d62b7` the send button needs a non-empty comment; spaces count as text. The servlet reads `text` with `getString` and does not refuse an empty value, so a direct request can still send an empty message. A request without `text` fails with `500` and no mail. [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L47)
- Since `11ced5ac` the send subscription handles HTTP errors. A `429` renders the translated code with the seconds. Since `773d62b7` any other status looks up `dialog.alert.error_<status>`, and only `error_500` exists. [Error handler](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L113) · [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L250)
- The message links to `serverUrl` + `id/` + `ident_cely` since `30a91d84`, so a staging message links to the staging record. [Message body](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L156)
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
9. To check how the dialog handles each answer without mail, drive it in an automated browser and intercept `/api/feedback`. Return the simulated JSON for each outcome. For a real HTTP error, let the request through with its body replaced by text that is not JSON, which the servlet rejects before Google, mail and the interval record. Preset the cookie consent (`consent` and `consentTime` in local storage), because its sheet covers the page. Stub `grecaptcha.enterprise`: in a headless browser the real `execute()` returned no token within 12 s.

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

## Current verification (2026-12-29, second pass, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-BDXGWLJB.js` embeds `v4.1.0-70-g773d62b7`. The backend is at `773d62b7` or later: a refused attempt now starts the interval.

Dialog checks ran in a headless browser with a stubbed token and simulated answers, except for one HTTP `500` from the real servlet. No check sent mail. Production was not compared: the behaviour under test is unreleased, and a POST to its servlet could send mail.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| Send with an empty comment | Button disabled until a comment is entered | Disabled for a comment never typed and for one typed and deleted. The maintainer confirmed it on staging. A comment of spaces only is still sent. |
| Invalid token | Rejected with a message | HTTP `200` `recaptcha_invalid`. The dialog alerts `Chyba při odeslání komentáře. reCaptcha není validní` and the button is active again. |
| Assessment requests bounded | Repeated refused attempts limited | A second attempt 6 s after a refused one returned `429`. Two simultaneous attempts were both assessed (**D02**). |
| Waiting the announced time | The next attempt is accepted | **D11.** An attempt after the announced 4 s was refused again, with a new wait of 5 s. |
| Interval per visitor | One visitor does not delay another | By source and the maintainer's check. The statistics read the same `getRemoteAddr()`, and the maintainer confirmed that they show real visitor addresses. A two-device trial ended in a wait, most probably because of a shared VPN address. |
| Malformed body | Rejected as a client error | **D02.** A non-JSON body returned `500`. |
| HTTP error during a send | Readable message; dialog usable | A real `500` renders `Chyba při odeslání komentáře. Chyba na straně serveru`. Other failures show a raw dictionary key (**D05**). The button is active again in every case. |
| reCAPTCHA script blocked | User told they cannot send | After 10 s the dialog shows `Chyba při získání tokenu od reCaptcha` and the button is active again. |
| Successful send | Confirmation shown, dialog closes | Confirmed with a simulated success, signed out and in a role B session. |
| Signed-in fields | Name and email visibly locked | Both fields are disabled in a role B session. |

### Known defects and dispositions

- **feedback-mail-D01 — Medium, fixed; not re-examined in this pass.** The maintainer confirmed delivery on staging earlier on 2026-12-29 and the recipient code is unchanged. [Recipient selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L45) · [Mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L152)
- **feedback-mail-D02 — Low (re-graded from Medium), still present (narrowed).**
  - **Fixed by `773d62b7`.** A refused attempt starts the interval, so a script can no longer send refused requests one after another.
  - **Parallel requests.** The interval is recorded only after Google answers. Two simultaneous requests both passed the interval check and were assessed.
  - **Validation.** A non-JSON body still ends in `500` instead of `400`, and the `captcha` object is still forwarded to Google unchanged.
  - **Remedy.** The remedy of D11 also closes the parallel case if the check and the record are one step.

  [Interval record](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L54) · [Body parse](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L41)
- **feedback-mail-D03 — Low, fixed by source review; not re-examined in this pass.** A real mail-transport failure has still not been exercised. [sendMail](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L159)
- **feedback-mail-D04 — Low, fixed.** After a simulated success the dialog shows the confirmation and closes.
- **feedback-mail-D05 — Low, still present (narrowed).**
  - **Fixed by `773d62b7`.** The doubled full stop is gone, a `500` has a translated message, and a blocked reCAPTCHA script ends in a message after 10 s.
  - **Remainder.** The dialog builds the key from the HTTP status and only `error_500` exists. A `503` shows `dialog.alert.error_503` and a lost connection shows `dialog.alert.error_0`.
  - **Remedy.** Use one general translated message for every status without its own key.

  [Error handler](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L113)
- **feedback-mail-D06 — Low, fixed; not re-examined in this pass.** The code is unchanged. [isValid](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L77)
- **feedback-mail-D07 — Low, still present, accepted; not re-examined in this pass.** The maintainer accepted the `DUPE` allowance on 2026-12-29 after the [developer's explanation](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-8180671612). [DUPE allowance](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L70)
- **feedback-mail-D08 — Low, fixed; not re-examined in this pass.** No assessment is stored in the session.
- **feedback-mail-D09 — Low, still present, accepted; not re-examined in this pass.** The maintainer accepted loading the script on every page on 2026-12-29 after the [developer's explanation](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-8180671612). [Script tag](../../../web/src/main/ng/src/index.html#L15)
- **feedback-mail-D10 — Low, fixed.** Both fields are disabled in a role B session. [Fields](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L6)
- **feedback-mail-D11 — Medium, new, introduced by `773d62b7`.**
  - **Mechanism.** The interval is recorded after every request that `canSend()` handles, including one refused because of the interval. Each early attempt therefore starts a new 10 s wait, while the message announces only the rest of the old one.
  - **Effect.** A user who waits exactly the announced time is refused every time. Only a pause of more than 10 s gets through. In-session an attempt 6 s after the first announced 4 s; the attempt after that wait was refused with 5 s.
  - **Remedy.** Record the interval just before the call to Google, not after the `429` answer.

  [Interval record](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L54) · [Interval check](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L106)

### Pre-existing observations

- The `500` page for a malformed body is Tomcat's default error page and names the container version. This is container configuration outside this repository and predates [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). It carries no verdict.
- **Empty comment, fixed by `773d62b7`.** The button stays disabled without a comment. A comment of spaces only still passes, and the server does not refuse an empty `text` from a direct request. This remainder carries no verdict. [Send button](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.html#L32) · [Text read](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L47)

### Corrections made during this run

- The remedy suggested for D02 in the first pass of the day was to record the interval before the call to Google. The change records it after every handled request instead, which closed the sequential case and introduced D11.

### Maintainer-assisted and unverified

- A real mail-transport failure was not induced (D03).
- The organization-scoping items of the same issue are recorded in [Permission model](permissions.md).

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-04 | Staging frontend `v4.1.0-33-g43c66d45-dirty` | The maintainer observed signed-out delivery only to the form address. Both GET routes returned `405`. Test AMČR downtime blocked the signed-in case. |
| 2026-12-08 | Staging frontend `v4.1.0-41-gc2c637fd-dirty` | The maintainer confirmed AMČR delivery, Reply-To and the signed-in dialog flow, moving D01 to changed. The signed-out confirmation failed and D04 was opened. |
| 2026-12-11 | Staging frontend `v4.1.0-49-g6728254a`, backend at `6728254a` | The maintainer closed D01 and D04 as fixed. D02 was still present and D03 not examined. D05 to D10 were opened from probes, source and maintainer checks. |
| 2026-12-11 (second pass) | Staging frontend `v4.1.0-53-g92aaddf2-dirty`, backend before `4a171df0` | The maintainer demonstrated D07 by replaying a sent request. D06 was re-graded to Low. D02, D05, D08 and D10 were confirmed still present, and the empty-comment observation was recorded. |
| 2026-12-16 | Staging frontend `v4.1.0-60-g53491619-dirty` carrying `bd87f175`, backend at `53491619` or later | After the move to reCAPTCHA Enterprise, D01, D03 (by source review), D04, D06, D08 and D10 were fixed. D02, D05 and D09 were still present. D07 was demonstrated as token reuse within the token lifetime and re-graded to Low. |
| 2026-12-29 | Staging frontend `v4.1.0-61-gbd87f175-dirty` carrying `11ced5ac` | The interval message and the handling of HTTP errors were fixed. The maintainer accepted D07 and D09 and confirmed delivery. D02, the rest of D05 and the empty comment were still present. |
