# Feedback mail delivery - testing scenario

**Key:** feedback-mail (feature)

**Scope:** Record feedback, recipient and reply address, submission status, reCAPTCHA, and errors in [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). Organization search and file access are covered in [Permission model](permissions.md).

## Durable knowledge

### Environments and endpoints

- [Digiarchiv staging](https://digiarchiv-test.aiscr.cz/) serves the record page and feedback dialog. Angular calls `/api/feedback`, which reaches `FeedbackServlet`. The servlet is also available on staging as `/feedback`.
- The Angular bundle embeds a frontend revision. Confirm the servlet revision from the deployed backend artifact or release manifest when the two can be built separately.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission delivers one message to the configured AMČR inbox. The visitor's address is used for replies only. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- The submit response must be one JSON object. The Angular dialog displays the success message and closes after a successful result. A failed send should display a generic error. [HTTP client](../../../web/src/main/ng/src/app/app.service.ts#L246) · [Feedback dialog](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L111)
- A successful reCAPTCHA assessment must precede mail delivery. Assessment requests should be validated and bounded on the server. `43c66d45` adds the session assessment check, an interval between sends and generic errors from the mail helper. `9bacc67e` rejects GET. `a44cd779` changes the recipient order, adds `Reply-To`, and returns a validity flag to the dialog for an assessment. [Servlet](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java)

### Discovery recipes

1. Find any public `dokument` on staging with ordinary search and open its feedback action. Record the deployed frontend revision and confirm the intended backend changes when a deployment record is available.
2. With SMTP capture or controlled test inboxes, use the normal dialog once signed out and once with a disposable signed-in account. Complete the CAPTCHA through the dialog. Record delivery to AMČR, whether an account copy was sent, and whether Reply-To matches the issue agreement.
3. For each submission, record whether the success message appears and the dialog closes. Use the browser's Network panel to check that the submit response parses as a single JSON object. Retain the parse result without saving submitted data.
4. Use a controlled mail transport or redacted deployment logs to confirm generic user-facing failure and zero delivery when the CAPTCHA or primary mail transport fails.

### Verification commands

~~~powershell
curl.exe -s -o NUL -w '%{http_code}\n' https://digiarchiv-test.aiscr.cz/api/feedback
~~~

Expect `405` with GET. This control performs no submission. Allow at least one second between read-only staging requests. Mail and assessment checks use the normal dialog and require a controlled transport.

## Current verification (2026-12-08, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-QOV6LPA6.js` embeds `v4.1.0-41-gc2c637fd-dirty`. Its Git base includes the December 7 recipient-routing change. The deployed backend revision remains unverified.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| GET on the feedback servlet | Return `405` | Both `/api/feedback` and `/feedback` returned `405` in-session. |
| Signed-out delivery | One message to AMČR. The address on the form is reply information only. | The maintainer confirmed the expected inbox outcome and Reply-To in a normal staging submission. |
| Signed-in delivery and confirmation | AMČR receives feedback, the account email receives the copy, and the dialog confirms success and closes | The maintainer confirmed normal delivery, Reply-To and the successful dialog flow on staging. |
| Signed-out confirmation | The dialog confirms a successful send and closes | **Failed in the maintainer's staging test.** The dialog remained open without a success message. The checked-in servlet emits two JSON objects for a signed-out request. A local parser check using the response shapes from the source rejected the signed-out body and accepted the signed-in body. |
| CAPTCHA and mail failure | Require a valid assessment and report a primary mail failure generically | Source reviewed. Effective assessment limits, rejection of invalid assessments and a controlled primary delivery failure were not examined on staging. |

### Known defects and dispositions

- **feedback-mail-D01 — Medium, changed.** The maintainer reports that normal delivery and Reply-To now match the agreement. The source sends to AMČR first and places the account copy in the signed-in branch. A signed-in session with no email can still fall back to the form address for the copy. The mail helper sets both From and Reply-To from the visitor address for signed-out feedback. The fallback and strict header rule were not independently checked on staging. [Recipient selection](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53) · [Mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L127)
- **feedback-mail-D02 — Medium, not examined on staging.** The assessment response in source is pared down to `valid`. The servlet still forwards assessment data from the request before the send-specific interval applies. Input validation and effective stage limits remain unverified. [Assessment handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L67)
- **feedback-mail-D03 — Low, not examined on staging.** The send helper logs failures and returns a generic error in source. A primary mail failure and its user-visible result still need a controlled test. [Mail error handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L133)
- **feedback-mail-D04 — Low, open.** The servlet writes the AMČR send result and then appends another JSON object for anonymous users. Angular cannot parse that body and the success callback containing the confirmation and close action never runs. The local parser check also rejected the two-object body when the first object represented a mail failure. The maintainer observed the missing success message and open dialog after successful delivery on staging. [Servlet response](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L53) · [Dialog callback](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts#L116)

### Maintainer-assisted and unverified

- Use controlled inboxes or SMTP capture to test a signed-in account without an email address, confirm no copy is sent, and inspect From and Reply-To for a signed-out message.
- Confirm the deployed assessment validation and limits and the user-visible error for a primary SMTP failure using a controlled transport or redacted staging logs.

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
| 2026-12-04 | Staging frontend `v4.1.0-33-g43c66d45-dirty` | The maintainer observed signed-out delivery only to the form address. Both GET routes returned `405`. Test AMČR downtime blocked the signed-in case. |
