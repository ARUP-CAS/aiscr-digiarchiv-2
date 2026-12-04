# Feedback mail delivery — testing scenario

**Key:** feedback-mail (feature)

**Scope:** Record feedback, recipient and reply address, reCAPTCHA, and errors in [ARUP-CAS/aiscr-digiarchiv-2#1169](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169). Organization search and file access are covered in [Permission model](permissions.md).

## Durable knowledge

### Environments and endpoints

- [Digiarchiv staging](https://digiarchiv-test.aiscr.cz/) serves the record page and feedback dialog. Angular calls `/api/feedback`, which reaches `FeedbackServlet`. The direct servlet route `/feedback` is also available on staging.
- The Angular bundle embeds a frontend revision. Confirm the servlet revision from the deployed backend artifact or release manifest when the two can be built separately.
- Staging can deliver to real addresses. Use confirmed SMTP capture or test inboxes controlled by the maintainer for delivery checks. Retain recipient roles and outcomes without addresses, message bodies, or headers that expose personal data.

### Architecture and expected behaviour

- A signed-out visitor can enter a name, email and message. A successful submission should deliver one message to the configured AMČR inbox, with the supplied address used only for replies. A signed-in user can additionally receive a copy at the email in their AMČR account. [Issue agreement](https://github.com/ARUP-CAS/aiscr-digiarchiv-2/issues/1169#issuecomment-7383123666)
- The Angular dialog obtains a reCAPTCHA assessment. The servlet should require a successful assessment before mail delivery and return a generic failure when mail cannot be sent. Assessment requests should be validated and bounded on the server. [Feedback dialog](../../../web/src/main/ng/src/app/components/feedback-dialog/feedback-dialog.component.ts) · [Servlet](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java)
- `43c66d45` adds the session assessment check, an interval between sends and generic errors from the mail helper. `9bacc67e` restricts the servlet to POST. `7e0f9981` attempts the signed-in copy rule and obtains the recipient address from the user session when present.

### Discovery recipes

1. Find any public `dokument` on staging with ordinary search and open its feedback action. Confirm that the backend build under test includes the intended changes before checking acceptance.
2. With SMTP capture or controlled test inboxes, use the normal dialog once signed out and once with a disposable signed-in account. Complete the CAPTCHA through the dialog. For each submission, record whether the AMČR inbox and the account inbox received it and whether the reply address matches the issue agreement.
3. Use a test mail transport or deployment logs to confirm generic user-facing failure and zero delivery when the CAPTCHA or transport fails. Compare the user-visible result to the captured outcome.

### Verification commands

```powershell
curl.exe -s -o NUL -w '%{http_code}\n' https://digiarchiv-test.aiscr.cz/api/feedback
```

Expect `405` with GET. This control performs no submission. Allow at least one second between read-only staging requests. Mail and assessment checks use the normal dialog and require a controlled transport.

## Current verification (2026-12-04, `digiarchiv-test.aiscr.cz`)

The frontend bundle `main-HXZEFTAG.js` embeds `v4.1.0-33-g43c66d45-dirty`. GET behaviour matches the later `9bacc67e` change. The precise deployed servlet revision, including whether it carries `7e0f9981`, was not established.

### Verified behaviour matrix

| Capability | Expected | Result |
| --- | --- | --- |
| GET on the feedback servlet | Return `405` | Verified in-session on both `/api/feedback` and `/feedback`. |
| Signed-out delivery | One message to AMČR. The address on the form is reply information only. | **Failed.** The maintainer submitted the form signed out on staging and confirmed delivery to the address entered in the form only. The AMČR inbox received no message. |
| Signed-in delivery | AMČR receives feedback and the account email receives the copy | Not examined. The normal staging login returned a server-side error for all three supplied test accounts. The maintainer reported that test AMČR was down. |
| CAPTCHA and generic failure | Successful assessment required for delivery. Mail errors use a generic response. | Source reviewed. Delivery after CAPTCHA failure, assessment request validation, and mail-failure handling were not examined live. |

### Known defects

- **feedback-mail-D01 — Medium, still present on staging.** Signed-out feedback went to the submitted address and did not reach AMČR in the maintainer's check. In the reviewed `dev` source, the first send has the routing reversed and the send to AMČR sits inside the signed-in branch. The mail helper also lacks a `Reply-To` header. The signed-in copy still needs verification with a validated account email, including the case where the session has no email. [Routing and mail headers](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L54)
- **feedback-mail-D02 — Medium, not examined on staging.** The prior report raised unrestricted reCAPTCHA assessment requests. The reviewed servlet still forwards assessment data and returns the upstream response directly. Validation and effective deployment limits are unverified. [Assessment handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L68)
- **feedback-mail-D03 — Low, not examined on staging.** The prior report noted that mail failures exposed exception details. The reviewed helper now logs the exception and returns a generic error. The public response and visibility of the failed delivery still require a test in a controlled mail environment. [Mail error handling](../../../web/src/main/java/cz/inovatika/arup/digiarchiv/web4/FeedbackServlet.java#L126)

### Maintainer-assisted and unverified

- Recheck recipient routing with a controlled mail transport once staging serves the candidate backend. Use working test AMČR authentication for the signed-in case and confirm the AMČR inbox, account copy, and reply address separately.
- Confirm the assessment validation and mail error behaviour with a test transport or redacted server evidence. Production was not probed.

### Corrections made during this run

- The frontend revision initially suggested staging might precede `9bacc67e`. Both feedback GET routes returned `405`, matching the later servlet change. The frontend revision cannot date the mail routing. The maintainer's signed-out submission independently confirmed the recipient defect.
- The initial sign-in attempts used the direct servlet path. The Angular client's `/api/user/login` path returned the same server-side login error for all three accounts. The maintainer identified the test AMČR outage.

## Verification log

| Date | Instance / build verified | What changed |
| --- | --- | --- |
