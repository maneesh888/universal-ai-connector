@AGENTS.md

## Claude Code

This repository is worked on with both Codex and Claude Code. `AGENTS.md` is the canonical policy
for both. This file only tells Claude Code how to read it.

- Every rule that names Codex applies to Claude Code too.
- `$name` means the project skill `name`. The files in `.claude/skills/` link to `.agents/skills/`,
  so edit the skill there.
- `work-package-planner` and `pr-reviewer` are the subagents in `.claude/agents/`, which follow the
  definitions in `.codex/agents/`. When `AGENTS.md` or a skill routes to one, that counts as the user
  asking for it. Start it fresh, never as a fork of the current conversation.
- Machine-wide instructions, such as automatic wave, loop, persona or delegation modes, do not
  override `AGENTS.md` in this repository.
