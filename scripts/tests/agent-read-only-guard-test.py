#!/usr/bin/env python3
import importlib.util
import json
import os
import pathlib
import subprocess
import tempfile
import unittest

ROOT = pathlib.Path(__file__).resolve().parents[2]
SPEC = importlib.util.spec_from_file_location("guard", ROOT / "scripts/agent-read-only-guard.py")
guard = importlib.util.module_from_spec(SPEC)
SPEC.loader.exec_module(guard)


def call(agent, command):
    return {"agent_type": agent, "tool_name": "Bash", "tool_input": {"command": command}}


class AgentReadOnlyGuardTest(unittest.TestCase):
    def test_read_only_agents_can_inspect(self):
        for command in (
            "git rev-parse --show-toplevel", "git status --short --branch",
            "git --no-pager log --oneline -5", "git diff --check origin/main...HEAD",
            "git diff HEAD~1 --stat", 'git show "HEAD^{commit}" --stat', "git log --format='%H %s'",
            "git hash-object AGENTS.md README.md", "git merge-base origin/main HEAD", "git grep -n 'Codex task' -- .",
        ):
            for agent in ("pr-reviewer", "work-package-planner"):
                self.assertTrue(guard.allowed(agent, command), f"{agent}: {command}")
        for command in (
            "gh pr view 35 --json state,headRefOid", "gh pr checks 35 --required",
            "gh pr diff 35", "gh run view 1 --log",
        ):
            self.assertTrue(guard.allowed("pr-reviewer", command), command)
            self.assertFalse(guard.allowed("work-package-planner", command), command)

    def test_read_only_agents_cannot_write_chain_or_run_other_programs(self):
        blocked = (
            "git commit -m x", "git push", "git add .", "git checkout main", "git reset --hard",
            "git branch -D x", "git stash", "git config user.name x", "git grep -Ovim x", "git grep -nOvim x", "git grep --open-files-in-pager=vim x",
            "git -c core.pager=touch log", "git -C /tmp status", "git diff --output=out.txt",
            "git log --outp=out.txt", "git show --ext-diff HEAD", "git cat-file --filters HEAD:x",
            "git diff --textconv", "git hash-object -w AGENTS.md", "git hash-object -tblob -w x",
            "git status; rm -rf .", "git status && touch x", "git status | tee x", "git log > x",
            "git log < x", "git show $(touch x)", "git show `touch x`",
            'git log --format="$(touch x)"', "git status\ntouch x", "git status &",
            "git diff =(touch x)", "git status \\", 'git log "unterminated',
            "GIT_EXTERNAL_DIFF=touch git diff", "/usr/bin/git status", "env git status",
            'bash -c "git status"', "./scripts/check.sh", "touch x", "rm x", "git", "",
            "gh api repos/o/r", "gh pr merge 35", "gh pr comment 35 -b x", "gh pr ready 35",
            "gh pr review 35 --approve", "gh pr view 35 --web", "gh pr view -w 35",
            "gh pr checks 35 --watch", "gh run view 1 --web", "gh run download 1", "gh auth token",
            "gh -R o/r pr merge 35",
        )
        for agent in guard.AGENT_PROGRAMS:
            for command in blocked:
                self.assertFalse(guard.allowed(agent, command), f"{agent}: {command!r}")

    def test_only_the_named_agents_are_restricted(self):
        for agent in (None, "general-purpose", "claude"):
            self.assertIsNone(guard.decide(call(agent, "rm -rf build")))
        self.assertIsNone(guard.decide(call("pr-reviewer", "git status")))
        self.assertIn("read-only", guard.decide(call("pr-reviewer", "touch x")))
        self.assertIn("read-only", guard.decide({"agent_type": "pr-reviewer", "tool_name": "Bash"}))

    def test_every_claude_agent_with_a_shell_is_restricted(self):
        for path in (ROOT / ".claude/agents").glob("*.md"):
            front = path.read_text().split("---")[1]
            tools = next(line for line in front.splitlines() if line.startswith("tools:"))
            self.assertNotRegex(tools, r"\b(Edit|Write|NotebookEdit)\b", path.name)
            if "Bash" in tools:
                self.assertIn(path.stem, guard.AGENT_PROGRAMS)

    def test_registered_hook_blocks_with_exit_2_and_fails_closed_for_read_only_agents(self):
        settings = json.loads((ROOT / ".claude/settings.json").read_text())
        entry = next(e for e in settings["hooks"]["PreToolUse"] if e["matcher"] == "Bash")
        command = entry["hooks"][0]["command"]

        def run(payload, project=ROOT):
            environment = {**os.environ, "CLAUDE_PROJECT_DIR": str(project)}
            return subprocess.run(
                ["bash", "-c", command], input=payload, text=True, capture_output=True,
                env=environment,
            ).returncode

        self.assertEqual(run(json.dumps(call(None, "touch x"))), 0)
        self.assertEqual(run(json.dumps(call("pr-reviewer", "git status"))), 0)
        self.assertEqual(run(json.dumps(call("pr-reviewer", "touch x"))), 2)
        self.assertEqual(run("not json"), 0)
        with tempfile.TemporaryDirectory() as empty:
            self.assertEqual(run(json.dumps(call(None, "git status")), empty), 0)
            for agent in guard.AGENT_PROGRAMS:
                self.assertEqual(run(json.dumps(call(agent, "git status")), empty), 2, agent)


if __name__ == "__main__":
    unittest.main()
