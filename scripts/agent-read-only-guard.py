#!/usr/bin/env python3
"""Claude Code PreToolUse guard for the read-only project agents, wired in .claude/settings.json.

Their tool lists already exclude Edit and Write. This limits what their shell can run. It is a
command allowlist, not an operating-system sandbox.
"""

import json
import re
import sys

# Programs each read-only agent may run.
AGENT_PROGRAMS = {
    "pr-reviewer": ("git", "gh"),
    "work-package-planner": ("git",),
}

GIT_SUBCOMMANDS = {
    "blame", "cat-file", "diff", "grep", "hash-object", "log", "ls-files", "ls-tree", "merge-base",
    "rev-list", "rev-parse", "show", "status",
}
GH_SUBCOMMANDS = {
    ("pr", "checks"), ("pr", "diff"), ("pr", "list"), ("pr", "view"), ("run", "list"),
    ("run", "view"),
}
# gh options that start a browser or never return.
WAITING_GH_OPTION = re.compile(r"--(?:web|watch)(?:=|$)|-[^-]*w")
# Git options that write a file or start another program. Git accepts abbreviated long options.
UNSAFE_GIT_OPTIONS = (
    "--exec", "--ext-diff", "--filters", "--open-files-in-pager", "--output", "--textconv",
    "--upload-pack",
)


def words(command):
    """Split one plain command into words. Anything a shell could expand or chain returns None."""
    if not isinstance(command, str) or any(char in command for char in "\0\r\n"):
        return None
    found, word, quote = [], None, ""
    for char in command:
        if quote:
            if char == quote:
                quote = ""
            elif quote == '"' and char in "$`\\!":
                return None
            else:
                word += char
        elif char in " \t":
            if word is not None:
                found.append(word)
            word = None
        elif char in ";&|<>(){}$`\\!#*?[]" or (word is None and char in "~="):
            return None
        else:
            word = word or ""
            if char in "\"'":
                quote = char
            else:
                word += char
    if quote:
        return None
    if word is not None:
        found.append(word)
    return found


def allowed(agent, command):
    argv = words(command)
    if not argv or argv[0] not in AGENT_PROGRAMS.get(agent, ()):
        return False
    if argv[0] == "gh":
        return tuple(argv[1:3]) in GH_SUBCOMMANDS and not any(
            WAITING_GH_OPTION.match(arg) for arg in argv[3:]
        )
    rest = argv[2:] if argv[1:2] == ["--no-pager"] else argv[1:]
    if not rest or rest[0] not in GIT_SUBCOMMANDS:
        return False
    subcommand, args = rest[0], rest[1:]
    if subcommand == "hash-object" and any(
        arg.startswith("-") and not arg.startswith("--") and "w" in arg for arg in args
    ):
        return False
    if subcommand == "grep" and any(
        arg.startswith("-") and not arg.startswith("--") and "O" in arg for arg in args
    ):
        return False
    for arg in args:
        name = arg.split("=", 1)[0]
        if len(name) > 2 and name.startswith("--"):
            if any(option.startswith(name) for option in UNSAFE_GIT_OPTIONS):
                return False
    return True


def decide(call):
    """Return the reason to block, or None to leave the call to the normal permission rules."""
    agent = call.get("agent_type")
    if agent not in AGENT_PROGRAMS or call.get("tool_name") != "Bash":
        return None
    if allowed(agent, (call.get("tool_input") or {}).get("command")):
        return None
    programs = " or ".join(AGENT_PROGRAMS[agent])
    return f"{agent} is read-only. Allowed: one plain read-only {programs} command per call."


def main():
    try:
        reason = decide(json.load(sys.stdin))
    except Exception:  # Fail closed: an unreadable call is blocked.
        reason = "The read-only agent guard could not read the tool call."
    if reason:
        print(reason, file=sys.stderr)
        return 2
    return 0


if __name__ == "__main__":
    sys.exit(main())
