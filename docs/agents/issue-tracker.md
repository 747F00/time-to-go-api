# Issue tracker

GitHub Issues in the owning repository is the source of truth for issue content, comments, and closure. [747F00 Project 1](https://github.com/orgs/747F00/projects/1) is the shared board for planning and triage Status.

| Component | Issue repository |
| --- | --- |
| API | [747F00/time-to-go-api](https://github.com/747F00/time-to-go-api) |
| Web | [747F00/time-to-go-web](https://github.com/747F00/time-to-go-web) |
| iOS | [747F00/time-to-go-ios](https://github.com/747F00/time-to-go-ios) |
| Android | [747F00/time-to-go-android](https://github.com/747F00/time-to-go-android) |

File a Feature or Bug in the repository that owns the capability or problem. For work spanning components, keep the shared requirements on that parent and file each implementation Task in the repository where its PR will land. Link each child to the parent and use full issue URLs in cross-repository references. Add the parent and its Tasks to Project 1 to track each item's Status independently.

Before creating an issue, confirm the target with `gh repo view --json nameWithOwner`. Run issue commands in the owning checkout or pass `--repo 747F00/<repository>` where a command accepts a repository option. The CLI examples below use issue numbers within the current repository. For a cross-repository child, pass the full parent issue URL to `--parent`.

## Conventions

### Issue types

| Type | Use |
| --- | --- |
| Feature | A new capability and its requirements. Use as a parent for implementation Tasks. |
| Bug | An observed problem and the expected behavior. Include reproduction steps when available. Use as a parent for implementation Tasks. |
| Task | Work that fits in one PR. Link it as a sub-issue of the Feature or Bug it implements, or create it standalone. |

Task subtypes describe the implementation: `feat`, `fix`, `refactor`, `docs`, `test`, `ci`, `build`, `chore`, and `style`. Use `fix` for a corrective implementation Task and Bug for the problem report. Choose the subtype in the Task form or record it in the issue body when creating a Task through the CLI.

### CLI operations

- Create an issue with `gh issue create --type "<Feature|Bug|Task>" --title "<title>" --body-file <file>`. Add `--parent <number>` when creating a child Task.
- Read an issue with `gh issue view <number> --json number,title,body,state,stateReason,issueType,parent,subIssues,labels,comments,url`.
- List issues with `gh issue list --state open --json number,title,body,issueType,labels,comments,url`. Use Project Status for triage filters.
- Link sub-issues with `gh issue edit <parent> --add-sub-issue <child>`. If sub-issues are unavailable, put a `Part of` link with the full parent issue URL at the top of the child issue.
- Record blocking with `gh issue edit <child> --add-blocked-by <blocker>`. If dependencies are unavailable, put `Blocked by: #<number>` at the top of the child issue. A ticket is unblocked when all blockers are closed.
- Comment with `gh issue comment <number> --body-file <file>`. Post closure explanations before closing.
- Publish to the issue tracker by creating a GitHub issue. Fetch a ticket by reading its issue body and comments.

## Project Status

Use the [747F00 project board](https://github.com/orgs/747F00/projects/1) to read and change triage Status. Apply the role mapping in [triage-labels.md](triage-labels.md).

- List board items with `gh project item-list 1 --owner 747F00 --format json`. Increase `--limit` beyond the default of 30 as needed to cover all relevant items and match issues by their full URL because the organization board can contain issues from multiple repositories.
- Add an issue missing from the board with `gh project item-add 1 --owner 747F00 --url "<issue-url>"` when applying a mapped Status.
- Get the project ID from `gh project view 1 --owner 747F00 --format json`. Use the project item ID from the matching issue URL in the item list. Get the Status field ID and the selected option ID from `gh project field-list 1 --owner 747F00 --format json`.
- Set Status with `gh project item-edit --id "<item-id>" --project-id "<project-id>" --field-id "<status-field-id>" --single-select-option-id "<option-id>"`.
- If project access is unavailable, report the blocker before attempting a triage transition.

## Pull requests as a triage surface

**PRs as a request surface: no.**
