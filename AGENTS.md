# Ixdar agent instructions

Read CLAUDE.md in this checkout for the coding conventions, generated CLI
reference and verification requirements. Use the sibling ai-workspace
AGENTS.md for ticket operations. Start ticket sessions in ai-workspace so
the workspace hooks are available. Opening Ixdar alone does not load them.

Use ixd wt status before work. Edit only the linked ticket checkout reported
by ixd, whether under .claude/worktrees or .ixd/worktrees. Never assume that
a snapshot ran. Preserve uncommitted changes and verify recoverability before
any replacement. Use read-only Git and ixd wt. Landing and archiving belong
to the user. Save progress with ixd wt handoff before switching clients.

Read .claude/skills/dsl-modelling/SKILL.md for DSL changes. For a test audit
read .claude/skills/test-review/SKILL.md and its criteria.md. For Javadoc
trimming read .claude/commands/trim-javadoc.md. Use the current client's
tools and delegation rules. Keep generated references in sync with the CLI.
