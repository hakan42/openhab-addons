# SPEC: TeslaFi binding

Status: draft of 2026-12-22 (user's decision: build a binding, run it the way
the GoWA binding is run). The contract of the binding (thing, parameters,
channels, polling, status meanings, limits) is the `README.md` of its bundle
(decided 2026-12-23, user): the public documentation is built from it, and
this specification does not repeat it. This file holds the design: the
mapping from TeslaFi fields to channels, observed behaviour, staging, failure
behaviour, tests and risks. The conf side (`openhab-conf-teslafi`,
`specs/SPEC-teslafi.md`) states only its own choices and the installation.
Keeping them in step: when the README changes a parameter, channel, status
or limit, this session messages the conf session, naming the commit. Everything
here is generic: no VIN, no place names, no positions (the recordings contain
them and stay private).

## Purpose
Make a car that TeslaFi monitors usable in openHAB: state, battery and
charging, doors/windows, software update, and, above all, presence and
travel direction (is the car driving, where to, when does it arrive, did it
just wake up). Read only in stage 1: the binding sends no command to the car, in
particular never `wake_up` (commands: "Staging").

Why TeslaFi and not the Tesla binding: the Tesla binding speaks the Owner API
(client id `ownerapi`) and has failure reports (community threads 169490 and
170202); a Fleet API route needs a developer app, a public key and billing.
TeslaFi already holds the user's Tesla login and offers a token-based read
API, so the binding needs only that token. Audience: anybody with a TeslaFi
account; it must work without knowledge of the author's installation.

## TeslaFi API (as far as known)
Read from third-party code and checked against a real account from
2026-11-21 on (conf spec, "The TeslaFi API", "Verification status").
TeslaFi's own description is behind its login; the API is not documented
publicly, so a field rename can break the binding (see "Risks").
- `GET https://www.teslafi.com/feed.php?command=lastGood`, token as
  `Authorization: Bearer` header, never in the URL (a URL can be logged).
  Answer: one flat JSON object, 189 fields seen, values mostly strings.
- `lastGood` returns the last good state, so a sleeping car still has
  values. Reading it does not wake the car. The binding sends no other
  command.
- A sleeping car, or TeslaFi in some states, can answer with plain text
  instead of JSON; this is a normal answer ("Sleeping"), not an error.
- Rate limit in the answer (`rate_limit`: limit, remaining, reset; seen as
  15 per 60 s). `tesla_request_counter.data_source` is `live` or `cache`;
  `cache` says nothing about how old the data is, and the car-side `Date`
  field is the car's local time without a zone (compare only with care).
- One car per TeslaFi account (TeslaFi's "Multiple Vehicles" article: a separate account, hence a separate token, for each vehicle).
- Whether a plain read counts against TeslaFi's monthly figures is open
  (conf task, "Quota").

## Data model: aligned with the Teslascope binding
Decided 2026-12-22 (user): the thing structure, parameter names, channel ids,
item types, units and advanced flags follow the Teslascope binding
(`bundles/org.openhab.binding.teslascope`, README and `thing-types.xml`), so
that users moving between the two keep their items and rules. Where TeslaFi
offers something Teslascope has no channel for (windows, navigation, polling
diagnostics) the new channels use the same naming style: lower-case, hyphen
separated, flat (no channel groups), a `Number:<Dimension>` type whenever the
value has a unit. Differences are listed, not hidden.

### Things
TeslaFi allows one vehicle per account ([Multiple Vehicles](https://support.teslafi.com/knowledge-bases/2/articles/10258-multiple-vehicles):
each car needs its own TeslaFi account, so its own API token; "Fleet Account"
only links the accounts in TeslaFi's own UI). Decided 2026-12-22 (user): keep
the architecture simple, so there is **no bridge and no discovery**: one thing
type, one token per thing. A second car is a second thing with the second
account's token.
- Thing `vehicle` (label "Vehicle", equipment tag `Vehicle`), no bridge.
  Parameters:

  | Parameter | Type | Default | Advanced | Meaning |
  |---|---|---|---|---|
  | `personalAccessToken` | text, required | n/a | no | the TeslaFi API token (the name Teslascope's `account` bridge uses; TeslaFi calls it the API token) |
  | `refreshInterval` | integer, s, min 60 | 60 | yes | poll interval while the car is active (driving, charging, route set) |
  | `idleRefreshInterval` | integer, s, min 60 | 120 | yes | awake and parked |
  | `sleepRefreshInterval` | integer, s, min 60 | 600 | yes | car sleeping |
  | `cooldown` | integer, min | 15 | yes | minutes without change before the interval slows down |

  Teslascope's `refreshInterval` has min 1; here the minimum is 60 s,
  because TeslaFi's rate limit (15 per minute, per account) makes anything
  faster pointless.
- Differences from Teslascope's structure, by design: no `account` bridge
  (nothing to share between cars), no discovery service, no `publicID`; the
  channels, ids, types and units are unchanged. Moving to a bridge later
  would break existing things, so the one reason to revisit is TeslaFi
  allowing several cars per token, which it does not.
- Properties: VIN, car name, model, installed software, read from the first
  answer.
- Status: `UNKNOWN` until the first answer, then `ONLINE`;
  `OFFLINE`/`COMMUNICATION_ERROR` on network/HTTP errors and unreadable
  answers; `OFFLINE`/`CONFIGURATION_ERROR` on 401/403. A sleeping car is
  `ONLINE` (the service answers). Status detail never contains the token.
- No command channels in stage 1. Teslascope has writable channels (`charge`,
  `door-lock`, `honk-horn`, `flash-lights`, `sentry-mode`, `valet-mode`,
  climate and seat heaters); here every channel is read-only, the ones that
  exist as state keep the Teslascope id and are marked read-only, the ones
  that exist only as a command (`charge`, `honk-horn`, `flash-lights`) are
  left out. Reason: the binding sends no command, never `wake_up` (see
  Purpose).

## Polling (dynamic)
Requirement of the user: little load on the host running openHAB, so the
interval follows the car's state, taken from the last answer. Parameters as in "Things".

| `carState` / condition | next poll after |
|---|---|
| Driving, Charging, or a navigation target set | `refreshInterval` |
| Idling, Unknown (awake, parked) | `idleRefreshInterval` |
| Sleeping | `sleepRefreshInterval` |
| answer failed or unreadable | back off 2, 4, 8 min, cap 10 min |

- Any change of `carState`, `shift_state`, `is_user_present` or the target
  returns to `refreshInterval`; the slow rate resumes after `cooldown` minutes
  without a change (no flapping).
- A wake-up from Sleeping is noticed within `sleepRefreshInterval`. TeslaFi
  pauses its own polling while the car sleeps, so a faster poll would not see
  it earlier; this is documented in the README.
- An interval never goes below 60 s. A poll never overlaps the previous one;
  the first poll runs at initialise, not after a full interval.
- States seen in recordings: Sleeping, Idling, Driving, Charging, Unknown;
  `Unknown` can appear while driving, so it does not slow the poll down
  until `cooldown` has passed.

## Channels
Same ids, labels and item types as Teslascope. "Std" channels are the
non-advanced ones in the Teslascope README, "adv" the advanced ones. The TeslaFi
field is the key in the `lastGood` answer. Checked 2026-12-22: every field
name in the tables below is present in a recorded answer of 2026-12-05 and
is used by ha-teslafi; what is not checked is the meaning and range of each
value (for example `is_climate_on` was `2` on an idling car, `locked` `0`),
so every channel needs a recorded value and a test before it is implemented.
The answer's `tesla_request_counter` held only `data_source` and
`rate_limit.reset_in_seconds` in the December recordings (`limit` and
`remaining` were there on 2026-11-21), so there is no remaining-requests
channel. All values arrive as strings and are
converted; a field that is absent leaves the channel as it is, a field that is
empty or null sets `UNDEF` (navigation: see below).

### Channels that exist in Teslascope
| Channel id | Item type | Std/adv | TeslaFi field |
|---|---|---|---|
| `vin` | String | std | `vin` (seen) |
| `vehicle-name` | String | std | `display_name` |
| `vehicle-state` | String | std | `carState` (seen) |
| `battery-level` | Number:Dimensionless | std | `battery_level` (seen) |
| `usable-battery-level` | Number | adv | `usable_battery_level` (seen) |
| `charging-state` | String | std | `charging_state` (seen) |
| `charger-power` | Number:Power | adv | `charger_power` (seen) |
| `charge-energy-added` | Number:Energy | adv | `charge_energy_added` (seen) |
| `charge-limit-soc` | Number:Dimensionless | adv | `charge_limit_soc` (seen) |
| `charge-amps`, `charger-voltage`, `charge-rate`, `time-to-full-charge`, `battery-range`, `estimated-battery-range` | as Teslascope | adv | `charger_actual_current`, `charger_voltage`, `charge_rate`, `time_to_full_charge`, `battery_range`, `est_battery_range` |
| `odometer` | Number:Length | std | `odometer` (seen) |
| `speed` | Number:Speed | std | `speed` |
| `shift-state` | String | adv | `shift_state` (seen) |
| `heading` | Number:Angle | adv | `heading` |
| `location` | Location | std, **off by default** | `latitude`, `longitude` (seen) |
| `homelink` | Switch | adv | `homelink_nearby` (seen) |
| `door-lock` | Switch | std | `locked` (read-only) |
| `driver-front-door`, `driver-rear-door`, `passenger-front-door`, `passenger-rear-door` | Contact | adv | `df`, `dr`, `pf`, `pr` |
| `front-trunk`, `rear-trunk` | Switch (read-only) | adv | `ft`, `rt` |
| `inside-temp`, `outside-temp` | Number:Temperature | std | `inside_temp`, `outside_temp` |
| `driver-temp`, `passenger-temp` | Number:Temperature | adv | `driver_temp_setting`, `passenger_temp_setting` |
| `climate`, `auto-conditioning`, `preconditioning` | Switch | std/adv | `is_climate_on`, `is_auto_conditioning_on`, `is_preconditioning` |
| `sentry-mode`, `valet-mode` | Switch (read-only) | adv | `sentry_mode`, `valet_mode` |
| `tpms-pressure-fl/fr/rl/rr` | Number:Pressure | adv | `tpms_front_left`, `tpms_front_right`, `tpms_rear_left`, `tpms_rear_right`; unit in `pressure`, empty seen, then psi (as ha-teslafi) |
| `car-version` | String | adv | `car_version` (seen) |
| `software-update-available` | Switch | adv | derived, see below |
| `software-update-status` | String | adv | `newVersionStatus` (seen) |
| `software-update-version` | String | adv | first word of `newVersion` (seen) |

Teslascope channels with no TeslaFi field known yet (seat heaters, sunroof,
scheduled charging, `located-at-*`, `self-driving-*`, `power`, ...) are left
out of stage 1 and added only when the answer has them. `located-at-home` and
friends are Teslascope features computed from its own address book; TeslaFi
has no equivalent, so they are not offered (a rule can compare `location` with
a home point).

### Channels new in this binding (no Teslascope counterpart)
| Channel id | Item type | Std/adv | TeslaFi field |
|---|---|---|---|
| `front-driver-window`, `front-passenger-window`, `rear-driver-window`, `rear-passenger-window` | Contact | adv | `fd_window`, `fp_window`, `rd_window`, `rp_window` (names seen; values to check). Enables "window left open" rules. |
| `destination` | String | std | `destination_name` (seen) |
| `minutes-to-arrival` | Number:Time | std | `minutes_to_arrival` (seen; unit minutes) |
| `user-present` | Switch | adv | `is_user_present` (seen) |
| `last-success` | DateTime | adv | time of the last good answer, set by the binding |
| `data-source` | String | adv | `tesla_request_counter.data_source` (`live`/`cache`) |

### Software update behaviour (seen)
- Fields: `car_version`, `newVersion` (blank or a single space when none),
  `newVersionStatus`.
- Status values seen, in order: empty, `available` (download finished, ready
  to install in the car), `installing`, empty. Values for failed, waiting or
  scheduled installs are unknown, so the channel passes through any string.
- `software-update-available` is ON when the first word of `newVersion` is not empty
  and differs from the first word of `car_version` (the field may carry a
  suffix after a space). The status plays no part in that decision.
- At the end of an install `car_version` changes about a minute before the
  status clears; no special handling, but a test fixture covers it.

### Navigation behaviour (seen on 7 recorded drives)
Requirements that follow from the recordings; each is a test.
- `destination_name` can be a saved favorite (user-chosen label), a
  Supercharger name, a street address, or a point-of-interest name; it can
  change from a place label to a street address once the car moves. The
  channel is a plain String; the binding never interprets names.
- A single null name or null minutes between two good samples is usually a
  one-sample gap, but a null name can also precede a real target change.
  Decision to confirm: the channels keep the previous value for one poll
  after a single null, then go `UNDEF`.
- At a charging stop the target switches to the Supercharger name while
  driving and back to the final target on arrival; charging starts 1-2
  polls after parking. A 9 minute stop without charging keeps the stored
  route.
- Arrival looks like minutes 0 or null with a null name. State, gear and
  speed lag each other (P with speed non-zero, R at speed 28 were seen), so no
  rule may rely on one of them alone.
- A route stored with a small remaining time may stay in the answer for hours
  on an idling car (seen once; the cause is unresolved). The binding reports
  what TeslaFi reports; deciding "arrived" is a rule's job, not the
  binding's.
- A target set while the car is idle or asleep appears 1-3 polls late.

## Ideas taken from ha-teslafi
Home Assistant integration for TeslaFi (MIT, `jhansche/ha-teslafi`, last
change 2025-11). Read 2026-12-22 for ideas, not copied. What it teaches:
- **Two feeds.** It polls the empty command (`feed.php?command=`, "current
  data") and fetches `lastGood` once when the car is seen going to sleep,
  because "current will have numerous empty fields when car is sleeping".
  It merges every answer into one vehicle record, taking only non-empty
  values (`update_non_empty`), so a sparse answer never blanks a channel.
  Ours: use `lastGood` only (it already carries last known values; no
  merge needed) and never blank a channel on a sparse answer. Open: does the
  empty command return fresher data or the car's `Sleeping` state earlier
  than `lastGood`? Not tried: it is a read, but whether TeslaFi counts it
  or wakes the car is not known, and needs the user's go-ahead.
- **Dynamic polling is a TODO there.** Defaults 3 min, 1 min while driving,
  10 min while sleeping, applied through a one-shot override of the next
  refresh; its code carries "implement custom Debouncer ... no more than 2x per
  min" and "adjust polling interval temporarily based on state". Our table
  (above) is the finished version, with the cooldown they lack.
- **Plain-text answers** to map: "Vehicle is asleep or unavailable" (a
  not-ready condition, not an error, for commands), "This command is not
  enabled" (a permission problem), JSON with `error`/`error_description`, and
  `response.result == "unauthorized"` or `result` false with `reason` or
  `string`. Their client also treats HTTP >= 400 as a failure and uses a 5 s
  timeout. All become cases in "Failure behaviour".
- **Derived values worth channels or tests:** plugged in = charging state in
  {charging, complete, nopower, starting, stopped} (disconnected otherwise);
  charge session number `chargeNumber` (a new number or a new plug-in means
  a new session; useful to reset a "charged this time" counter);
  `fast_charger_present` and a charger level (L1 below 200 V, L2 above, L3 when
  a fast charger is present; amps derived from power/voltage on a fast
  charger where `charger_actual_current` is 0); `car_type` and model year
  from the VIN when `car_type` is missing; the vehicle name falls back to
  "<year> <model> <last four of VIN>" when `display_name` is empty;
  `in_service` (a service-mode flag).
- **Car states** they document: sleeping, idling, sentry, charging, driving
  (`sentry` is new to this spec: the polling table treats it like Idling).
  Shift state is read only while driving and is `P` otherwise (consistent with
  our recordings where gear and state lag each other).
- **Software update:** latest version is the stripped `newVersion`, else the
  installed one; "in progress" is status `installing` or `downloading`;
  status values they list, none seen by us beyond `available`/`installing`:
  `downloading_wifi_wait`, `downloading`, `available`, `scheduled`, `installing`,
  `waiting`. Release notes URL by version is a nice README pointer.
- **Date** (`Date`) is `YYYY-MM-DD HH:MM:SS` in the car's local time with no
  zone; they parse it naively. We treat it as unreliable for ordering and use
  our own receive time for `last-success`.
- **Entity model they chose** (for comparison, not to copy): sensors, binary
  sensors, lock, cover, climate, switches, a device tracker, an update entity
  and a buttons/commands layer. Commands are out of our scope.
- **Setup:** README tells the user to enable the commands on TeslaFi's
  "Commands" tab, and that one account monitors one car. For us: the README
  says commands are not used, and that one vehicle per token is a TeslaFi limit.

## Staging
Decided 2026-12-22 (user), as with the GoWA binding: two stages, so that
the part that is certain gets reviewed upstream while the rest is thought
through.
- **Stage 1: read only.** Everything in this specification except
  "Stage 2". It is the upstream contribution: one squashed commit
  `[teslafi] Initial contribution` on branch `teslafi-binding-stage-1`
  (based on `upstream/main`). Stage 1 must stand alone and be useful. Its
  README, code comments, i18n files and commit messages never mention stage 2,
  commands or "future" work (grep them before opening the PR). It is built,
  hand-copied into the user's `addons/` directory and used while the PR waits
  for acceptance.
- **Stage 2: active commands.** Branch `teslafi-binding-stage-2-wip`, stage 1
  plus its own commits; rebased onto stage 1 after any change there. No PR
  until stage 1 is accepted; no live test against the car without the user's
  explicit go-ahead in that session (a command acts on a real car).
  Thinking, design and unit tests only while stage 1 waits.

## Stage 2: commands (design notes, not for stage 1)
All of this is unverified third-party knowledge (ha-teslafi, TeslaFi support
pages) and must be checked before any code is written.
- **Transport.** Same endpoint, `feed.php?command=<name>` plus parameters, same
  Bearer token. TeslaFi lets the user enable each command separately on its
  "Commands" tab; a disabled one answers "This command is not enabled" (a
  permission problem to report, not a retry). Answers carry
  `response.result` and `reason`/`string`. ha-teslafi adds a `wake` parameter
  (30 s) when the car sleeps so TeslaFi wakes it first.
- **Cost.** TeslaFi's figures, third party: 500 commands and 50 wakes a month.
  A wake is the costly one. So: commands off by default (parameter
  `commandsEnabled`, default false), waking only through a second explicit
  parameter (`wakeBeforeCommand`, default false), a command on a sleeping car
  without it fails with a clear status instead of waking.
- **Channels** become writable under their Teslascope ids where Teslascope
  has them: `door-lock`, `auto-conditioning`, `sentry-mode`, `valet-mode`,
  `charge` (start/stop), `charge-limit-soc`, `charge-port`, `front-trunk`,
  `rear-trunk`, `flash-lights`, `honk-horn`. Which of them TeslaFi has a
  command for is to be read from its API page (`teslafi.com/api.php`, behind the
  login).
- **State after a command.** The answer to a command is not the new state;
  refresh once after about 30 s (ha-teslafi uses 15 s for locks and 30 s for
  climate) and keep the command's channel at its commanded value until then.
- **Safety.** Locks, trunks and charging act on a real car: rate-limit
  commands per channel, never repeat on failure, log every command at INFO
  without the token. The conf side decides which rules may send what.
- **Open.** Actions (`@RuleAction`) instead of or besides writable channels;
  whether a command should speed the poll up for a while (probably yes, via the
  same cooldown); whether stage 2 needs a bridge after all (no: still one
  token per car).

## Failure behaviour (each a unit test with a canned answer)
HTTP 401/403 (bad token), JSON `error` or `response.result` unauthorized,
"Vehicle is asleep or unavailable" (not an error), 429 (honour the reset time, back off), 5xx, timeout,
connection refused, empty body, plain-text answer, JSON that is not an object,
object without `car_version`, a field of the wrong type. A failed poll
changes only the thing status and `last-success` stays as it was ("not heard"
is not "up to date"); channel values are never cleared by a failed poll.

## Implementation
- Bundle `org.openhab.binding.teslafi`, hand-written client on openHAB's
  shared Jetty `HttpClient` from `HttpClientFactory`, Gson, small DTO set (or
  a `JsonObject` map with typed accessors, because the answer is flat and the
  field set is large and unstable). No generated client.
- Scheduler: one `scheduler.schedule` per poll, the next delay computed after
  each answer (not `scheduleWithFixedDelay`), cancelled in `dispose()`.
- Follow upstream `AGENTS.md`, the binding skeleton script, the review
  checklist, i18n only in the base `.properties`, `CODEOWNERS` entry.
- Author tag: the user's real name only; AI use disclosed in the PR text.

## Tests
- Unit: state mapping, software-update-available rule, interval selection and
  cooldown, back-off, every failure case above, unit conversion.
- Fixtures: answers recorded from real drives, with all position and place
  data scrubbed (a scrub script is part of the work; recordings are private
  and stay out of the repository). Fixtures cover a drive with a charging
  stop, arrival, a one-sample null gap, and a full software install
  sequence.
- No test calls TeslaFi.

## Risks
- Undocumented API: a field rename breaks channels. Mitigation: every channel
  tolerates a missing field, README names the fields, one test per channel.
- TeslaFi policy changes (quota, token handling). Open questions below.

## Open
- Does a plain `lastGood` read count against TeslaFi's monthly quota?
- Which of the Teslascope channels have a TeslaFi field at all: check against a fresh answer before stage 1 (the field names not marked 'seen' in "Channels" are unverified).
- Presence/arrival trigger channels (`departed`, `arrived`) in the binding or
  left to rules? Leaning to rules, because the recordings show several
  ambiguous cases.
- Upstream PR: when, and as one stage or two.
