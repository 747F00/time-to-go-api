## Agent skills

### Issue tracker

API, Web, iOS, and Android share GitHub Project 1 and track issues in their own repositories. Read `docs/agents/issue-tracker.md` when filing, linking, or coordinating issues across repositories.

### Branches and commits

Install the versioned hook in each clone with `git config --local core.hooksPath .githooks`.
Create the issue before branching. Use `<type>/<issue-number>/<kebab-case-title>`, for example `fix/21/handle-calculation-failure`. Use a positive issue number and a lowercase ASCII title with hyphens between words.

Use the Task subtypes from the issue tracker guide for branch prefixes and commit subjects. `feature/` is also accepted as a branch prefix for `feat`, consistent with existing API branch usage. Commit subjects follow `type(scope): subject`, with an optional scope and optional breaking-change marker (`!`) before the colon.

The hook checks destination branch names and newly introduced non-merge commit subjects. It skips direct updates to `main` and `develop`, tags, and deletions. It excludes commits reachable from the destination's previous tip or the named remote's local tracking refs. Fetch first to refresh those refs. The hook checks syntax locally. Link the actual issue when opening the PR.

### Triage workflow

Use the shared GitHub Project 1 Status for triage. Read `docs/agents/triage-labels.md` when filtering the queue or moving an issue.

### Domain docs

Read `docs/agents/domain.md` before exploring the API domain. It describes the single-context layout and where to find glossary terms and decisions when available.
