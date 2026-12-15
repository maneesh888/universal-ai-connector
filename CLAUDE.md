@AGENTS.md

## Claude Code

This repository is worked on with both Codex and Claude Code. `AGENTS.md` is the canonical policy
for both. This file only tells Claude Code how to read it.

- Rules addressed to the Codex agent apply to Claude Code too. Named Codex products, such as Codex
  app Code Review and Codex Security in `docs/SECURITY_REVIEW.md`, remain those products: a Claude
  review or scan does not stand in for them.
- `$name` means the project skill `name`. The files in `.claude/skills/` link to `.agents/skills/`,
  so edit the skill there.
- `work-package-planner` and `pr-reviewer` are the subagents in `.claude/agents/`, which follow the
  definitions in `.codex/agents/`. When `AGENTS.md` or a skill routes to one, that counts as the user
  asking for it. Start it fresh, never as a fork of the current conversation.
- A hook in `.claude/settings.json` limits the two subagents' shell to read-only commands. It is a
  command allowlist, not a sandbox like the one Codex uses.
- Machine-wide instructions, such as automatic wave, loop, persona or delegation modes, do not
  override `AGENTS.md` in this repository.
