# Fork-only notes for self-built openHAB add-ons

This branch exists only in the owner's fork of the openHAB add-ons repository.
It holds the owner's own conventions, the per-add-on task and spec files, and a pre-push hook.
It must never be pushed to the openHAB organization and must never be the base of a pull request.

Private details of an installation (hosts, accounts, numbers, secrets) do not belong here; they stay in the git-excluded `local/` directory of each clone.

- `specs/SPEC-addon-conventions.md`: the conventions, including the safeguard.
- `hooks/pre-push`: the hook that enforces the safeguard.
