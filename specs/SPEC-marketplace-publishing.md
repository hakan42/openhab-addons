# SPEC: Publishing a stage 1 binding on the community marketplace (DRAFT for the user's decision)

Shared procedure for the self-built bindings; per-binding values go in each
binding's task file. First used for the GoWA binding on 2026-12-23.

Nothing is released, published or posted without the user's approval. The user
posts and edits the forum text; sessions draft it in `local/`.

## Release

- GitHub pre-release on the fork, tag `<binding>-<major.minor.patch>-beta.<N>`
  on the commit the jar was built from.
- One asset: `org.openhab.binding.<binding>-<version>.jar`. openHAB derives the
  add-on id from this file name.
- A fix gets a new release. A published asset is never replaced.
- Release notes: what it does, tested openHAB and device or service versions.

## Forum thread

One thread per binding, in the marketplace's Bundles category. Questions and
feedback are replies in it.

- Title: `<Name> Binding [5.3.0.0;6.0.0.0)`, with the range of openHAB versions
  the jar works on, after a space. Write both ends in full, as in the example.
- Tags: `binding` (type), `beta` (maturity), `published` (listed in openHAB).
- First post: what it does, requirements, warnings, setup, README link,
  changelog, the download link ending in `.jar`, and a note on AI assistance.
  openHAB reads the download link from the first post only, so the post holds
  exactly one link ending in `.jar` or `.kar`: of several, the last one wins.
- Second post: list of releases. Further posts: examples.
- Icon: the first image in the first post. Use a logo only with its owner's
  permission, and credit it.

## Forum rules

From <https://community.openhab.org/t/123408>: source available under an OSI
license (link it at the release tag), no telemetry, no competition with an
official add-on.

## Check after publishing

- The topic's JSON (`/t/<id>.json`) shows the tags and `image_url`.
- On a throwaway openHAB: the add-on page `marketplace:<topic id>` shows Install,
  the installed bundle is active and its jar matches the release asset.
- openHAB reads the whole category from the forum, which can answer HTTP 429;
  marketplace entries are then missing from the list. Wait, do not retry in a
  loop.

## New versions

New release, then change the download link and changelog in the first post and
the list in the second. Users uninstall and install again.

## Per binding

Name, version, tag, openHAB range, requirements, thread URL, logo source and
permission.

## Open

- Before publishing a jar whose bundle name matches an add-on in the openHAB
  distribution, check how the two behave when both are offered (not tried).
