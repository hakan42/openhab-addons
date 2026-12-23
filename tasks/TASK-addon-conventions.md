# TASK: Set up the add-on conventions (DRAFT)

Related spec: `specs/SPEC-addon-conventions.md`.

- [ ] User decides the final content of the spec (open: branch naming, one commit per PR, safeguard variant).
- [ ] Create the fork branch `fork-conventions` containing only the spec, this task file and the hook script.
- [ ] Install `no_push` for the upstream remote and the pre-push hook in each clone used for add-ons.
- [ ] Point each add-on's own task and spec files at this spec instead of repeating the rules.
- [ ] Test the safeguard once: try to push a commit touching a convention file to a non-convention ref and to upstream; both must fail.
- [x] Installation-specific details of the gowa task file moved to `local/gowa-installation-notes.md` (2026-12-23); the other gowa files still need a final check before any push.
- [x] 2026-12-23: branch `fork-conventions` (orphan, worktree `~/src/homeautomation/openhab-addons-conventions`) created and pushed to the fork; `no_push` on the upstream remote and the pre-push hook installed in the gowa clone; hook tested (upstream refused, add-on branch to fork ok, convention files on other refs refused).
- [ ] Keep the worktree copy and the working copies in `tasks/`, `specs/` in sync (copy, commit, push on `fork-conventions`).
- [ ] Other clones (teslafi worktree) install the hook and `no_push` too.
- [ ] Nothing further is pushed until the user approves the content of the convention files and of each add-on's own files.
