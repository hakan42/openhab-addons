# TeslaFi binding for openHAB (upstream-style bundle)

Context: `specs/SPEC-teslafi-binding.md` (the one contract). Conf side and the
PoC poller live in `~/src/homeautomation/openhab-conf-teslafi` (branch
`teslafi`, session `openhab-conf-teslafi`; its `specs/SPEC-teslafi.md` and
`tasks/TASK-teslafi.md`). Split like the GoWA work: this session owns the
binding and its spec; the conf session writes the openHAB-side spec and sends
binding facts through `openhab-conf-main`'s relay as with gowa.

## Setup (done 2026-12-22)
- [x] Fork `hakan42/openhab-addons` cloned here (blobless), `upstream`
      remote added.
- [x] Branch `teslafi-binding` created from `upstream/main` (e262cc2),
      tracking `upstream/main`. The fork's `main` is behind upstream and was
      not touched; not pushed anywhere yet.
- [x] `/tasks/`, `/specs/`, `/local/`, `/.sdkmanrc` git-excluded; `.sdkmanrc`
      copied from the GoWA clone.
- [ ] Fast-forward the fork's `main` to upstream and push (as was done for
      gowa); decide when, with the user.
- [x] Branches like gowa (2026-12-22): `teslafi-binding-stage-1` (renamed from
      `teslafi-binding`, tracks `upstream/main`) and
      `teslafi-binding-stage-2-wip` (branched from stage 1, local only). Both
      still at `upstream/main`: no commits yet.

## Read first
- Upstream `AGENTS.md` per area before editing, Java 21,
  `create_openhab_binding_skeleton` for a new bundle, `CODEOWNERS` entry.
- GoWA clone's TASK file for the contribution findings (AI disclosure in the
  PR text, `@author` real name only, sign-off, review checklist):
  `~/src/homeautomation/openhab-addons-gowa/tasks/TASK-gowa-binding.md`.
- Template and data model: Teslascope binding
  (`bundles/org.openhab.binding.teslascope`, token-based third-party service
  for Tesla cars). Same thing structure, parameter names, channel ids, item
  types and units; additions and omissions are in the spec. Plivo/Twilio
  (account + `*ApiClient` on the shared Jetty client) for the HTTP part.

## Stages (user, 2026-12-22; see spec, "Staging")
- **Stage 1, read only:** branch `teslafi-binding-stage-1`, one squashed commit
  `[teslafi] Initial contribution`, no mention of stage 2 anywhere (README,
  comments, i18n, commit text: grep before the PR). Build, copy the jar into
  `addons/`, use it, open the upstream PR, then wait for acceptance.
- **Stage 2, active commands:** branch `teslafi-binding-stage-2-wip`, stage 1
  plus its own commits, rebased after any stage-1 change; no PR before stage 1
  is accepted; design and unit tests only while waiting, no live test against
  the car without the user's go-ahead. Notes in the spec, "Stage 2".
- Tell `openhab-conf-main` (relay to the conf session) when either stage
  becomes real, as with gowa, because the thing parameters are conf-side facts.

## Steps
- [x] Orient on the Teslascope binding (2026-12-22): bridge `account` +
      thing `vehicle`, flat kebab-case channel ids, advanced flags,
      `refreshInterval` parameter, discovery by the bridge. Decision (user,
      2026-12-22): the data model (channels) aligns with it; the mapping and
      the differences are in the spec, "Data model". Structure simplified the
      same day: TeslaFi allows one vehicle per account (one token per car), so
      one thing `vehicle` with the token as a parameter, no bridge, no
      discovery.
- [x] Read ha-teslafi (2026-12-22, `gh api repos/jhansche/ha-teslafi`): ideas are
      in the spec, "Ideas taken from ha-teslafi". Field names were checked
      against a recording: all present.
- [ ] Read the Teslascope sources for the parts to copy in style: handler
      factory, account handler (polling and status logic moves into the vehicle
      handler here; the discovery service is not needed),
      `TeslascopeWebTargets` (HTTP, error mapping), `thing-types.xml`
      (channel types, tags), i18n properties, README layout.
- [ ] Settle the channel list against a fresh answer (the conf session can
      supply a scrubbed field list: `tools/teslafi-fetch.py` prints names and
      types).
- [ ] Scrub script and fixtures from the private recordings (7 drives and a
      software install are in the conf clone's ignored `local/`; they hold
      positions, so only scrubbed copies may enter this repo).
- [x] Skeleton, client, handler with dynamic polling, tests (2026-12-22, not
      committed): bundle `bundles/org.openhab.binding.teslafi` from the
      skeleton script (CODEOWNERS, bom and bundles pom entries added, the
      pom of `bundles` restored to avoid the reformatting the archetype
      did), `TeslaFiApiClient` (lastGood, Bearer header), `TeslaFiChannelMapper`
      (53 channels, generated from one table, see below), `TeslaFiPollSchedule`,
      `TeslaFiNullFilter`, `TeslaFiHandler`; 36 unit tests, `mvn clean install`
      green with Java 21 (`JAVA_HOME` of sdkman's 21.0.6), jar
      `target/org.openhab.binding.teslafi-5.4.0-SNAPSHOT.jar`.
      Not done: handler/factory tests, itests/bndrun, scrubbed fixtures from
      recordings (tests use made-up answers), a live test.
      Known: `updateStatus(status, detail, description)` is deprecated since
      core 5.3.0 (marked for removal); find the replacement before the PR.
      Built against core 5.4.0-SNAPSHOT (upstream main moved on from 5.3.0);
      the jar's imports of core packages carry no version range and gson and
      jetty ranges equal those of the gowa jar that runs in production.
- [x] README written (fields used, polling, privacy of the location channel, the
      one-car limit, quota caveat).
- [ ] Local build against the openHAB version in production (the GoWA jar was
      built against a SNAPSHOT core while production ran a milestone: record
      the version pair in the conf spec).
- [ ] Hand-copy the jar into the instance's `addons/` dir (user does this);
      conf session then switches the Thing in `things/teslafi.things` from
      MQTT to the binding.
- [ ] Decide on the upstream PR (user).

## Notes from the conf session (2026-12-22)
- Open, needs the user's go-ahead: one read of the empty command
  (`feed.php?command=`) to see whether it differs from `lastGood` while the
  car sleeps; check the TeslaFi quota page before and after.
- Dynamic polling table and reasons: spec, "Polling".
- Open: quota question; whether `homelink_nearby` and `is_user_present` are
  worth channels for other users (they do not depend on driving, so they can
  show a wake-up before the car moves).

## Stage 2 steps (while stage 1 waits for acceptance)
- [ ] Read TeslaFi's API page (user, logged in) or ask the user for the list of
      commands and their parameters; record it in the spec, not in code.
- [ ] Decide channels vs actions, `commandsEnabled` / `wakeBeforeCommand`.
- [ ] Unit tests with canned command answers (permission error, asleep,
      success, result false with reason).
- [ ] Live test only with the user's go-ahead, one harmless command first.
