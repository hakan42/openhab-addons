# SPEC: GoWA binding

Status: draft, decisions of 2026-12-20 (agreed with the devops-gowa session
and the user).

## Purpose
Send text and button prompts through a GoWA WhatsApp gateway and turn a tap
into an openHAB event. Not a chatbot. Must work with any GoWA, so it uses
only GoWA's official API, never an installation-specific adapter.

## Client
- Hand-written, small DTOs, Gson, openHAB's shared Jetty HttpClient via
  `HttpClientFactory`. No generated client.
- Operations: `POST /send/message`, `POST /send/interactive` (experimental
  upstream, Android-tested), device status (`GET /devices`), webhook receiver.
- Auth: Basic Auth pair plus `X-Device-Id` header.
- Target GoWA release pinned in the docs (prod v10.7.0, latest v10.8.0);
  contract test of the used operations against that release's
  `docs/openapi.yaml`.

## Inbound (tap)
- Event `message`; relevant fields `interactive_reply.id`,
  `selection.selected_id`, `replied_to_id`, `from`. `message.ack` is a
  separate event and is ignored.
- Verify `X-Hub-Signature-256` (HMAC SHA256 over the raw body, constant-time
  compare); reject unsigned.
- Accept only if sender equals the configured recipient and `replied_to_id`
  matches a pending, unexpired prompt (the `message_id` returned by the
  send). Dedupe on message id (delivery assumed at-least-once).
- Host the endpoint on openHAB's own HTTP infrastructure (OSGi HTTP
  Whiteboard servlet), no embedded server.

## Safety
- Rate-limit sends; honour HTTP 429 `Retry-After`.
- Credentials via openHAB config/credentials handling, never items or git.
- Documentation includes a "Securing the connection" section (network
  reachability, host firewall, per-client credential, signature check, ban
  risk, `GET /devices` smoke test) in generic terms, no homelab values.

## Phasing
Phase 1 outbound only (send text, send prompt, device status as bridge
status). Phase 2 inbound (webhook, decision trigger). Phase 2 is split off
so it cannot block the first PR.

## Configuration owners
When the README changes, the owners of the matching configuration are told (conventions, "Live testing").

## Open
- Thing model: phase 1 uses a single Thing `gateway` (no Bridge). Revisit
  (Bridge + Thing per recipient) only if phase 2 channels need it.
- Binding id and bundle name (`org.openhab.binding.gowa` proposed).
