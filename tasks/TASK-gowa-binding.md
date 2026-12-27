# GoWA binding for openHAB (upstream-style bundle)

Context: `specs/SPEC-gowa-binding.md`. Gateway side and open items live in
the gateway's own repository (task file for the add-on, owned by the
devops-gowa session; path in `local/`).

## Setup (done 2026-12-20)
- [x] Fork `hakan42/openhab-addons` cloned here, `upstream` remote added,
      fork `main` fast-forwarded to upstream and pushed.
- [x] Branch `gowa-binding` created; task/spec/local files git-excluded.
- [x] Documentation repos: not needed. Add-on docs are the bundle `README.md`
      and the docs site fetches them; `openhab-docs`/`openhab-core` clones
      are optional (only for previewing the site or reading core sources).

## Findings (2026-12-20)

AI guidance in this project: no formal policy in the repo. Upstream
`AGENTS.md` (read it per area before editing; it is the agents' rulebook,
Java 21, `create_openhab_binding_skeleton` for new bindings, no edits to
locale `*_xx.properties`, `CODEOWNERS` sorted entry) and the PR template
(sign-off, README updated, static analysis). Community consensus (forum
threads "What to do with my AI-generated bindings?" and "AI generated bug
reports"): disclose AI use honestly in the PR/forum text, never in
`@author` tags (real human name only; AI-assisted reviews flag AI references
there), review the code yourself, check against the Review Checklist wiki
page and expect many maintainer rounds. No openHAB-wide policy exists yet.
So: commits signed off by the user, `@author Hakan Tandogan`, disclosure
sentence in the PR description, no tool attribution in commits.

Pushbullet (user's binding, `CODEOWNERS` lists @hakan42): healthy. No open
issues or PRs; last functional changes were other people's maintenance
(Jakarta/Jetty 12 migration #20800, thing-state consistency #21904,
2026-11). Nothing to do except noting the Jetty 12 migration tracking issue
#22443 (open, concerns all bindings).

Similar bindings studied:
- Plivo/Twilio (new, SMS + WhatsApp): Bridge `account` + Thing `phone`,
  `*ApiClient` on the shared Jetty `HttpClient` from `HttpClientFactory`,
  JSON bodies, `*SignatureValidator`, `*CallbackServlet` registered through
  `@HttpWhiteboardServletPattern` (jakarta servlet, async), trigger +
  state channels (`*-received`, `last-message-*`), `*Actions`. Closest
  template for the inbound path.
- Telegram: closest to the prompt flow. `sendTelegramQuery(message,
  replyId, buttons...)`, a `replyId` state channel, `callbackEvent` trigger
  channel, `sendTelegramAnswer(replyId, text)` to resolve the question.
- Pushover/Pushbullet: minimal send-only pattern (one Thing, actions only).

## Decisions

- Phase 1 (outbound only): Bridge `gateway` (URL, user, password, device id)
  plus actions `sendMessage(recipient, text)` and `sendPrompt(recipient,
  text, buttons...)` returning the message id, and device status as bridge
  status. Phase 2 (inbound): signed webhook servlet, prompt matching,
  `decision` trigger channel. Phase 1 must stand alone and be useful (send
  only) so the inbound complexity does not block a first PR.
- Thing model is deliberately small; revisit a Thing per recipient only if
  channels need it.

## Steps
- [x] Orient on similar bindings and AI/contribution guidance.
- [x] Read the add-on development guide, coding guidelines and the Review Checklist wiki (checklist items to re-verify before the PR: README sections, labels < 25 chars, semantic tags, i18n for status texts, dispose cleanup, REFRESH handling once channels exist).
- [x] Scaffold with `create_openhab_binding_skeleton` as
      `org.openhab.binding.gowa` (check the script's name collisions;
      binding id `gowa`); add to `bom/`, `CODEOWNERS`, `bundles/pom.xml`.
- [x] Phase 1 first cut (commit b69b5771aa on `gowa-binding`, pushed to the
      fork): single Thing `gateway` (not a Bridge: no child things yet),
      `GoWAApiClient` (send text, send quick-reply prompt, device status),
      handler polling the status, actions `sendMessage`/`sendPrompt`
      returning the message id, README, 9 client tests against a local HTTP
      server. Build clean with Java 21 (`mvn clean install`, spotless applied).
- [x] Handler tests added (22 tests total, stable over repeated runs). Unit tests are
      expected (CONTRIBUTING, AGENTS.md). Note: in the 5.3 status API
      `CONFIGURATION_PENDING` maps to ONLINE; use `AUTHORIZATION_PENDING`
      for an unpaired device.
- [x] Send rate limit (`minSendInterval`, default 3 s, serialised sends) and
      pause after HTTP 429 per `Retry-After`; 31 tests green.
- [ ] Phase 1 remaining: check i18n file against `mvn i18n:generate-default-translations`,
      optional `Idempotency-Key` header, self-signed HTTPS option?, real test
      against a gateway (needs devops-gowa: URL, credentials, test device).
- [ ] Phase 2: webhook servlet, signature check, prompt store with expiry
      and dedupe, trigger channel, tests, README "Securing the connection".
- [ ] Test on `openhab-dev` once the gateway side hands over URL,
      credentials and a test device (not yet arranged; ask devops-gowa).
- [ ] Upstream: issue/forum thread first (CONTRIBUTING asks to discuss new
      features), then PR `[gowa] Initial contribution` only with the
      user's go-ahead.

## Gateway status
Installation-specific details (hosts, accounts, deployment, webhook set-up) are in
`local/gowa-installation-notes.md`, which is never pushed. Generic facts only here:
- Tested with GoWA v10.8.0; the binding only uses `GET /devices/{id}/status`, `POST /send/message`.
- Webhook set-up for the optional answers mode is done per device on the gateway; the secret is chosen by the user and never recorded in files.

## Branches and staging (2026-12-20, user decision)
- Stage 1 = everything except receiving answers (send text, send prompt,
  status, rate limit). Branch `stage-1-wip` (same commit as `gowa-binding`,
  which is now obsolete and can be deleted). To be squashed into one commit
  `[gowa] Initial contribution` for the PR, opened only after the current
  openHAB release is cut (release-candidate phase now). The first PR must not
  mention stage 2: grep README, comments, i18n, commit messages before opening.
  The disclosure of AI assistance belongs into the PR text, not the README.
- Stage 2 = receiving answers (webhook servlet, signature check, prompt store,
  `decision` + `decisionMessageId` channels, `webhookSecret`, `promptTimeout`).
  Branch `stage-2`, based on `stage-1-wip`; rebase it after any stage-1 change.
  Implemented and tested (77 tests); not live-tested; PR only after stage 1 is
  accepted. Tell openhab-conf-main when stage 2 becomes real (new params).
- Stage 1 review items done: checklist walk-through, i18n generator output
  identical, spotless check clean, no static-analysis findings, markdown lint ok.
  `mvn javadoc:javadoc` fails in this environment on a BOM pom in its classpath
  (tooling), not checked.
- Open question for the user: `sendPrompt` is in stage 1 but is only useful
  with answers (stage 2). Keep it in stage 1 (outbound feature) or move it?

## State after squash (2026-12-20, user: "move sendPrompt to stage 2", "squash and force push")
- `stage-1-wip` = one commit `648d2c874a [gowa] Initial contribution` on top of
  upstream main `c4b5f93e5c` (rebase onto the then-current upstream main before
  the PR). Stage 1 contains: gateway Thing, status polling, rate limit,
  `sendMessage` action only. 33 tests, build/spotless/i18n/markdown clean.
  `sendPrompt` and everything about answers were moved out.
- `stage-2` = `stage-1-wip` + one commit `baf92bb30d` (sendPrompt, webhook
  servlet, signature check, prompt store, decision channels, README section);
  tree identical to the earlier tested 77-test state. Both branches were
  force-pushed (with lease) to the fork. `gowa-binding` is obsolete (old
  history), delete when convenient.
- Prod still runs the earlier jar (with sendPrompt, stage-1 style). No PR yet:
  wait for the release; PR text must disclose AI assistance and must not
  mention stage 2.
- The user asked to compact the context: only the user can run `/compact`.

## Branch names and rebase (2026-12-20)
- Renamed: `gowa-binding-stage-1` (one commit `[gowa] Initial contribution`,
  sendMessage only) and `gowa-binding-stage-2-wip` (stage 1 + one commit with
  sendPrompt, webhook, decision channels). Old `gowa-binding`, `stage-1-wip`,
  `stage-2` deleted locally and on the fork.
- Both rebased onto upstream/main `0b7d6df43f` and force-pushed (with lease).
  Not rebuilt after the rebase: run `mvn spotless:apply && mvn clean install`
  in the bundle before the PR. Rebase the stage-2 branch with
  `git rebase --onto gowa-binding-stage-1 <old stage-1 tip> gowa-binding-stage-2-wip`
  after any stage-1 change.
- PR only after the release is cut; disclose AI assistance in the PR text;
  never mention stage 2 in it.

## Release cut, rebase on 5.4 (2026-12-23)
- Upstream tagged 5.3.0 on 2026-12-22; main is now 5.4.0-SNAPSHOT. The PR can be
  prepared now (still only with the user's go-ahead).
- Bundle pom parent version corrected 5.3.0-SNAPSHOT -> 5.4.0-SNAPSHOT (the
  skeleton had taken the version of the main branch at that time). Both stage
  branches rebased on upstream main `e262cc245a` and force-pushed; stage 1: 34
  tests, stage 2: 78 tests, builds green.
- A jar built from main is 5.4.0-SNAPSHOT; the running prod instance is the 5.3.0
  release (container image tag `5.3.0-local`, checked 2026-12-23; the earlier
  note "5.3.0.M6" was stale). Whether a 5.4.0-SNAPSHOT jar loads there is
  untested; if not, build a test jar against the 5.3.x branch.

## Status text and beta release (2026-12-23)
- Softened `device-not-logged-in` text folded into the stage 1 commit
  (`3158abf2fd`), pushed; stage 2 rebased. Not built locally.
- Draft release `gowa-1.0.0-beta.1` on the fork: the user has Jenkins build the
  jar; then check the gateway, replace the jar in the draft, retarget it to the
  new commit and publish on the user's confirmation.
- Published 2026-12-23: release `gowa-1.0.0-beta.1` (pre-release) on the fork,
  Jenkins-built jar from `3158abf2fd`, running in prod. Forum post: the user
  posts it; its thread link goes into the PR text.
- Forum thread (posted by the user 2026-12-23):
  https://community.openhab.org/t/gowa-new-binding-to-send-whatsapp-messages-through-a-self-hosted-gowa-gateway/171444
  PR text drafted in `local/pr-draft.md`; not opened. Before opening: rebase on
  upstream main, build and test, check static analysis.
- DECISION (user, 2026-12-23): open the stage 1 pull request some time in
  January 2027, not before; collect forum feedback until then.
- Before the PR: replace the example number `491701234567` (a real mobile
  number shape) with `491231234567`, as the user did in the forum posts, in the
  README (and the tests, for consistency). The same in the stage 2 branch.
- Marketplace (2026-12-23): thread 171444 moved to Marketplace > Bundles and
  tagged `published`; install from MainUI, gateway ONLINE and a delivered test
  message verified on a throwaway openHAB 5.3.0 (container
  `openhab-gowa-test`, removed afterwards).
  New betas: change the jar link and changelog in
  the first post.
- Logo (2026-12-24): permission to use the GoWA logo as the marketplace icon
  asked in https://github.com/aldinokemal/go-whatsapp-web-multidevice/discussions/1098 ;
  permission granted by the GoWA owner the same day (`gallery/gowa.svg`; community
  marketplace, add-on store, openHAB documentation). Added 2026-12-24 to the first post of forum thread
  171444 with both credits; thank-you posted in the discussion.

## Stage 2 review (2026-12-24, user: "start thinking about stage two")

Checked `gowa-binding-stage-2-wip` (`714b02069f`) against GoWA v10.8.0 source.
Nothing changed on the branch.

- Holds: `X-Webhook-Signature-256` over `<timestamp>.<body>`, re-signed on every
  retry; `from` is the phone JID when the gateway can resolve the LID;
  signature header, `/send/interactive` and `interactive_reply` exist since
  v10.0.0; a device webhook takes several comma-separated URLs.
- Risk: buttons are experimental upstream and only verified on Android. A poll
  (`/send/poll`, vote delivered by webhook) is the possible alternative. Test
  rendering on the real phone before building further.
- Gaps: unresolved LID sender is dropped silently (also match `from_lid`, log
  at debug); prompts are lost on restart; `decisionMessageId` may not be
  updated yet when the trigger rule runs; `sendPrompt` varargs not tried from
  Python Scripting or the UI; no live test of the webhook.
- SPEC-gowa-binding.md is out of date (signature header, status endpoint,
  GoWA version); README names v10.7.0 for the signature header.

Live test (2026-12-24, sent directly through the gateway, Android phone): both
quick-reply buttons and a poll show and work. A tap greys out that button and
sends a visible reply quoting the prompt with the label as text; the other
button stays active (the prompt store accepts only the first answer). Second
test with another person's iPhone: the messages arrived and a quoted `Yes` came
back from the button prompt; the poll had no vote yet. Recommendation: stay with buttons, no poll support for now. What
the gateway delivers to a webhook for the tap is not yet verified.

Confirmed later that day by the iPhone owner: they tapped the `Yes` button
(no poll vote). README now says buttons are tested on Android and iPhone. Still
not covered on iPhone: the webhook delivery and the binding's handling of it.

## Stage 2 changes (2026-12-24, `291af81641`, amended and pushed)

- One way to receive answers (user agreed): buttons are written `id=Label`
  (plain label = id), the `decision` trigger reports the id.
  `decisionMessageId` removed.
- Rejected taps are logged (`INFO` for wrong sender, incl. unresolved LID, or
  unoffered button; `DEBUG` for no open prompt).
- Thing type update instruction adds `decision` to Things created by stage 1.
- 80 tests, build and static analysis clean; markdownlint not run (no Node).
- Documentation examples (user: keep them in mind): README has DSL examples,
  not yet run against a live openHAB. For publishing stage 2, also prepare a
  Python Scripting example for the forum, and test it first.
- Still open: live round trip with a webhook on a throwaway openHAB (also the
  DSL and Python varargs calls and the Thing update).

## Stage 2 live round trip (2026-12-24, `ac917d31a6`): passed

Throwaway openHAB 5.3.0, Android phone, device webhook set for the test and
removed afterwards (none before, no global webhook).

- Upgrading a stage 1 Thing added `decision` (version 0 to 1).
- Taps arrived on the first delivery attempt and triggered the button ids; a
  second tap on an answered question triggered nothing.
- DSL `sendPrompt` with `id=Label` varargs works. `receivedEvent` is a plain
  String there; the README example was fixed and then verified.
- Python Scripting (same day, second throwaway instance): `sendPrompt(None,
  text, "a=Yes", "b=No")` works; `input["event"].getEvent()` returns the button
  id as `str`. The receiving side was tested with a locally signed, simulated
  delivery. A forum example draft is in `local/`.
- Not tested: an iPhone round trip (the earlier iPhone test bypassed openHAB),
  an unresolved LID sender.

Group prompts (2026-12-24, `ac51e14ea8`): answers can never match (the sender
is a member, the recipient the group). README says one-to-one only, and the
binding logs a warning when receiving is on and a prompt goes to a `@g.us`
recipient. 80 tests, build and static analysis clean.

## PR preparation (2026-12-27)

Example number replaced with 491231234567; stage 1 rebased on upstream main
(the old base failed feature verification) and pushed as `2186ba57ba`; stage 2
rebased on it (`5dcf743eec`). Builds, tests (34 / 80) and static analysis clean.
PR text drafted in `local/`; the PR is not opened yet.

## Upstream pull request (opened 2026-12-27)

<https://github.com/openhab/openhab-addons/pull/23057>, "[gowa] Initial
contribution", from `gowa-binding-stage-1` (`2186ba57ba`, one signed-off
commit, 26 files) into `main`; opened on the user's go-ahead. DCO check passed.
The description does not mention stage 2.

- While it is under review: fix on `gowa-binding-stage-1`, rebase instead of
  merging. A push to that branch is also deployed to production.
- Stage 2 gets rebased after any stage 1 change; no stage 2 PR before stage 1
  is accepted.

## Handover (2026-12-27)

State:
- Stage 1: PR <https://github.com/openhab/openhab-addons/pull/23057> open,
  mergeable, no comments or reviews yet. Head `2186ba57ba` on
  `gowa-binding-stage-1`.
- Stage 2: `5dcf743eec` on `gowa-binding-stage-2-wip`, rebased on stage 1.
- Beta `gowa-1.0.0-beta.1` is in the marketplace; forum thread
  <https://community.openhab.org/t/171444> (6 posts, first post links the PR).
- Production still runs the jar built 2026-12-23. The next Jenkins build
  installs `2186ba57ba` (only example numbers differ) and restarts openHAB.

Open:
- Watch the PR for review comments and CI, and the forum thread for feedback.
  Fixes go to stage 1 (rebase, no merge), then rebase stage 2. Pushing needs
  `--force-with-lease`; every stage 1 push ends up in production.
- Stage 2 untested: a full round trip from an iPhone (webhook delivery into
  openHAB), an unresolved LID sender, the group warning seen live.
- Stage 2 PR only after stage 1 is accepted; its forum example draft is in
  `local/`.
- SPEC-gowa-binding.md is out of date (signature header, status endpoint,
  GoWA version).
- User decision pending: the DRAFT specs on `fork-conventions`
  (`SPEC-addon-conventions.md`, `SPEC-marketplace-publishing.md`).

Working rules: the user posts on the forum; ask before opening PRs and before
each live test message; nothing about stage 2 in the stage 1 PR; private data
only in `local/`.
