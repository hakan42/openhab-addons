# SPEC: Conventions for self-built openHAB add-ons (DRAFT for the user's decision)

Status: draft, written 2026-12-23. Not final until the user has approved it.

## Scope and non-upstream rule

- This spec and its task file are the user's own working conventions for add-ons developed in the fork of the upstream add-ons repository.
- "Upstream" means the openHAB organization on GitHub: the two files must never be pushed there, never be part of a pull request branch, and never be copied into an add-on's README, code or commit messages.
- They must be pushed to the user's own GitHub fork, on the branch `fork-conventions`, so they are not lost; a commit that exists only locally is not finished.
- Upstream's own rules (`AGENTS.md`, `CONTRIBUTING.md`, review checklist) always win; this file only adds the user's habits on top.

## Branches

- One add-on, one line of work: `<name>-binding-stage-<n>` for a stage that is ready for review, `<name>-binding-stage-<n>-wip` while it is not.
- Stage n+1 is based on stage n; after any change to stage n, rebase the later stages with `git rebase --onto <stage n> <old tip of stage n> <stage n+1>`.
- Everything is rebased on the current upstream main head, never merged; branches are force-pushed with `--force-with-lease` to the fork only.
- "Update branch" means: push the add-on branches to the fork and also sync and push `fork-conventions`, so all sessions see the same conventions and task files.
- A pull request branch contains exactly one signed-off commit, `[<name>] Initial contribution` for a new add-on; later stages are separate PRs opened only after the previous one is accepted.
- While upstream is in release-candidate mode, nothing is submitted; the branch is prepared and kept rebased.
- The first PR never mentions later stages.

## Quality bar before a PR

- Follow the upstream add-on guide; run `mvn spotless:apply` and `mvn clean install` in the bundle on Java 21, markdown lint clean, i18n properties identical to the generator output.
- Unit tests are expected; test doubles (for example a fake server) stay inside the bundle's test sources.
- Only the default i18n file; no `_xx` files.
- Only `@author` of the real human name; no AI names, no secrets, no machine-specific values anywhere in tracked files.
- The PR text discloses AI assistance; the README does not.
- README documents deployment options generically (shared container network, same host without containers, VPN) and the supported and tested versions of the remote system.

## Working files

- Each add-on's own task and spec files (for example `tasks/TASK-<name>-binding.md`, `specs/SPEC-<name>-binding.md`) are covered by the same rules: never to the openHAB organization, always pushed to the user's fork so they are not lost.
- They live on the fork-only branch `fork-conventions` next to the convention files, one pair per add-on; the add-on branches never contain them.
- The fork is public, so these files may contain only what is fine to publish: decisions, design, status.
- Private information stays in the git-excluded `local/` directory of the clone and is never committed or pushed anywhere: host and container names, networks, phone numbers, account names, credentials and the location of secrets, and anything else that describes the user's installation. Where a task or spec file needs such a detail, it refers to `local/` instead.

- In a working clone the files sit in `tasks/` and `specs/`; they are committed only on `fork-conventions` and never on an add-on branch.
- Credentials and phone numbers are never written to any file in the clone; they stay in the secrets location named in the local `AGENTS.md`.

## Backup and restore

- Do not rely on a machine backup of a whole clone; most of it is upstream sources and build output.
- The safety net for tracked work is the fork: commit and push it. This includes the files an add-on changes outside its bundle directory (CODEOWNERS, the bom and bundles pom entries) and every branch; uncommitted edits outside the bundle directory are not backed up.
- The machine backup covers, per clone, exactly these directories: the add-on's bundle directory without `target/`, `local/`, `specs/` and `tasks/`. `local/` is never pushed, so the backup is its only copy.
- `.sdkmanrc` is not backed up; recreate it by hand. `tasks/` and `specs/` are still copied into `fork-conventions`, committed and pushed, as the shared copy.
- The worktree of `fork-conventions` is covered by the normal source backup; its history is on the fork.
- Every new add-on (a new add-on clone, or a new bundle directory in an existing clone) MUST be announced to whoever maintains the backup before its first real work, so the backup entries get added; do not assume any of it is backed up until then. Tell them the clone path, the bundle directory name, and whether it has `local/`, `specs/` and `tasks/` (contact details in the clone's `local/AGENTS.md`).
- Restore: clone the fork again (a partial clone, `--filter=blob:none`, is enough), add the `upstream` remote, unpack the backup over the clone. Then recreate by hand what is not backed up: `.sdkmanrc`, the pre-push hook, the `no_push` push URL of `upstream`, and the entries `/tasks/`, `/specs/`, `/local/` and `/.sdkmanrc` in `.git/info/exclude`.

## Live testing

- Never state which version the running instance has from memory or old notes: check the live container first (`docker ps` for the image tag, and the runtime's own version file) and say what was checked.
- Test against the user's own account only, low volume, read-only where possible; anything that sends or changes state on a live system needs the user's go-ahead for that test.
- Peer sessions that own the matching configuration are told when parameters, channels or actions change.

## Safeguard against going upstream (proposal)

1. Keep the two convention files only on the fork branch `fork-conventions`, which is based on nothing a PR is built from; add-on branches are created from the upstream main head, so they cannot contain the files.
2. In every clone: `git remote set-url --push upstream no_push`, so a push to upstream fails outright.
3. A `pre-push` hook (kept on `fork-conventions`, installed into `.git/hooks`) refuses a push to any remote other than the fork (the fork itself is allowed and expected), and refuses any pushed commit that touches `specs/SPEC-addon-conventions.md` or `tasks/TASK-addon-conventions.md` unless the pushed ref is `fork-conventions`.
4. Before opening a PR: `git diff --stat upstream/main...HEAD` must list only add-on files, CODEOWNERS, and the bom and bundles pom entries.
