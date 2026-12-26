# TeslaFi binding for openHAB (upstream-style bundle)

Context: `specs/SPEC-teslafi-binding.md`. Rules for branches, commits, working
files and live testing: `specs/SPEC-addon-conventions.md`. Installation details:
`local/`.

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
- Template and data model: Teslascope binding
  (`bundles/org.openhab.binding.teslascope`, token-based third-party service
  for Tesla cars). Same thing structure, parameter names, channel ids, item
  types and units; additions and omissions are in the spec. Plivo/Twilio
  (account + `*ApiClient` on the shared Jetty client) for the HTTP part.

## Stages (user, 2026-12-22; see spec, "Staging")
- **Stage 1, read only:** branch `teslafi-binding-stage-1`, one squashed commit
  `[teslafi] Initial contribution`, no mention of stage 2 anywhere (README,
  comments, i18n, commit text: grep before the PR). Build, use it, open the upstream PR, then wait for acceptance.
- **Stage 2, active commands:** branch `teslafi-binding-stage-2-wip`, stage 1
  plus its own commits, rebased after any stage-1 change; no PR before stage 1
  is accepted; design and unit tests only while waiting, no live test against
  the car without the user's go-ahead. Notes in the spec, "Stage 2".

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
- [ ] Settle the channel list against a fresh answer (a scrubbed field
      list of names and types is enough).
- [ ] Scrub script and fixtures from the private recordings (they hold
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
      Built against core 5.4.0-SNAPSHOT.
- [x] README written (fields used, polling, privacy of the location channel, the
      one-car limit, quota caveat).
- [ ] Live test (see `local/`).
- [ ] Decide on the upstream PR (user).

## Open questions (2026-12-22)
- Open, needs the user's go-ahead: one read of the empty command
  (`feed.php?command=`) to see whether it differs from `lastGood` while the
  car sleeps; check the TeslaFi quota page before and after.
- Dynamic polling table and reasons: spec, "Polling".
- Open: quota question; whether `homelink_nearby` and `is_user_present` are
  worth channels for other users (they do not depend on driving, so they can
  show a wake-up before the car moves).

## Done 2026-12-23
- [x] Stage 1 committed as `[teslafi] Initial contribution` (build and tests
      green on Java 21) and pushed to the fork; stage 2 branch moved onto it.

## Fixes from the first live tests (done)
- [x] `sentry-mode` and `valet-mode` are ON for every value but 0 (TeslaFi
      sends 3 for sentry mode).
- [x] Odometer, ranges and speed are miles whatever `measure` says.
- [x] `last-update`, `data-age` and `data-stale` show old data (no thing
      status: a sleeping car holds old data too).
- [x] `estimated-battery-range` dropped: TeslaFi's value does not move.
- [x] No live camera field in the answer.

## Open from the live tests
- [ ] **Startup race.** With a jar that is new at startup, the things file was
      once read before the channel types were registered: the thing stayed
      ONLINE without channels until another restart. Hypothesis: the bundle
      is installed and resolved late. One start from a cleared cache
      (2026-12-25) did not show it.

## Stage 2 steps (while stage 1 waits for acceptance)
- [ ] Read TeslaFi's API page (user, logged in) or ask the user for the list of
      commands and their parameters; record it in the spec, not in code.
- [ ] Decide channels vs actions, `commandsEnabled` / `wakeBeforeCommand`.
- [ ] Unit tests with canned command answers (permission error, asleep,
      success, result false with reason).
- [ ] Live test only with the user's go-ahead, one harmless command first.

## Marketplace publishing (procedure: `specs/SPEC-marketplace-publishing.md`)
Nothing is released or posted without the user's approval.
- Name `TeslaFi`, version `1.0.0-beta.1`, tag `teslafi-1.0.0-beta.1`.
- Asset `org.openhab.binding.teslafi-1.0.0-beta.1.jar`, built from the tagged
  commit.
- Title `TeslaFi Binding [5.3.0.0;6.0.0.0)`; tags `binding`, `beta`, `published`.
- Requirements: a TeslaFi account and its API token.
- No add-on of this name in the openHAB distribution (upstream main has
  `tesla`, `teslapowerwall`, `teslascope`; checked 2026-12-24).
- Thread URL: see below. Logo: `https://teslafi.com/images/LogoNew.png`;
  permission granted by TeslaFi on 2026-12-26.
- [x] Logo and credit in the first post; the topic reports it as its image
  (checked 2026-12-26).
- `1.0.0-beta.1` released 2026-12-26 from 7a8d782133; the released jar was
  installed and checked, with the startup race listed as a known issue.
- [x] Forum thread (posted by the user):
      <https://community.openhab.org/t/teslafi-binding-5-3-0-0-6-0-0-0/171507>
      (title, tags, category and the single jar link checked).
- [x] Marketplace install on a throwaway openHAB 5.3.0 (2026-12-26, removed
      afterwards): listed as compatible, installed, bundle active, jar matches
      the release asset. With a dummy token, a UI-style and a `.things` Thing
      had all 56 channels after three restarts and three starts from a cleared
      cache. A Thing created over REST before the install stayed without
      channels until recreated.
      Install over REST needs `?serviceId=marketplace`.

## Drive check (done)
- [x] Units match the dashboard.
- [x] Destination, minutes to arrival, gear and speed appear about a minute
      after the data turns fresh and are `UNDEF` within two polls of parking.
- [x] A newly offered software version shows in `software-update-available`
      and `software-update-version`.

## Findings from the charge stop 2026-12-24 (reported by the configuration side)
Done 2026-12-24 (7a8d782133, deployed by Jenkins build 4): time-to-full-charge
as Number:Time, charge-rate channel, README notes. Open: the two unmapped
battery channels.
- [x] `time-to-full-charge`: hours, can stay frozen during a charge, empty after
      unplugging. Proposal: `Number:Time` plus README note.
- [x] `charge_rate` is miles per hour and not mapped (the spec lists a
      `charge-rate` channel): add it, or mention it in the README unit note.
- [x] README: `charger_power` is kW; `charger-voltage` and `charge-amps` are
      meaningless on a fast charge.
- [x] README notes: `charging_state` and gear `P` change one sample before
      `carState`; `speed` keeps its value in the `P` sample; `Sleeping` flickers
      at wake-up; a car-side reboot freezes `Date` for about 2 minutes.
- [x] `charge-energy-added` keeps its value after a charge (reset at the next
      one not checked).
- [ ] Possible channels, not mapped: `lifetime_energy_charged_kwh`,
      `nominal_full_pack_energy_kwh`.

## Beta gate (user, 2026-12-24)
- [x] Drives of 2026-12-25 without anomalies, a software update included;
      `1.0.0-beta.1` released.
