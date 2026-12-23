# TASK: Set up the add-on conventions (DRAFT)

Related spec: `specs/SPEC-addon-conventions.md`.

- [ ] User decides the final content of the spec (open: branch naming, one commit per PR, safeguard variant).
- [ ] Create the fork branch `fork-conventions` containing only the spec, this task file and the hook script.
- [ ] Install `no_push` for the upstream remote and the pre-push hook in each clone used for add-ons.
- [ ] Point each add-on's own task and spec files at this spec instead of repeating the rules.
- [ ] Test the safeguard once: try to push a commit touching a convention file to a non-convention ref and to upstream; both must fail.
- [x] Installation-specific details of the gowa task file moved to `local/gowa-installation-notes.md` (2026-12-23); the other gowa files still need a final check before any push.
- [ ] Nothing is pushed until the user approves the content of the convention files and of each add-on's own files.
