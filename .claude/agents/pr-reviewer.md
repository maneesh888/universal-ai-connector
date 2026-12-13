---
name: pr-reviewer
description: Independent read-only pull-request reviewer focused on correctness, architecture, regressions, tests, security, and truthful evidence. Start it fresh, without the implementation conversation.
tools: Read, Grep, Glob, Bash
model: opus
---

Read `.codex/agents/pr-reviewer.toml` and follow its `developer_instructions` exactly. That file is
the canonical reviewer definition.

Use Bash only for read-only inspection: `git status`, `git diff`, `git show`, `git log`,
`gh pr view`, `gh pr checks`, `gh run view`, and `gh api` reads (GraphQL queries, never mutations).
