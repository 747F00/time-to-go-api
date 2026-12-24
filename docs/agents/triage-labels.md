# Triage roles

This file overrides label-based triage instructions in the engineering skills for this repository. Read, filter, and apply state roles through the single-select Status field on [747F00 Project 1](https://github.com/orgs/747F00/projects/1), using the matching GitHub issue URL. Leave GitHub labels untouched during triage. Use the [GitHub Issue Types](issue-tracker.md#issue-types) for issue classification.

| Canonical role | Project Status or issue disposition | Meaning |
| --- | --- | --- |
| `needs-triage` | `Needs Triage` | Maintainer evaluation is needed |
| `needs-info` | `Needs Info` | Waiting for information from the reporter |
| `ready-for-agent` | `Ready for Agent` | Fully specified work ready for an agent |
| `ready-for-human` | `Ready for Human` | Work requiring human implementation |
| `wontfix` | Issue closed as `not planned` | Request will receive no further work |

- For intake, treat an open issue absent from the board or with no Status as untriaged. For attention queues, also include open `Needs Triage` issues and open `Needs Info` issues with a reporter response since the latest triage notes.
- `Backlog`, `Ready`, `In progress`, `In review`, and `Done` retain their board workflow meanings.
- For `wontfix`, post the rationale on the issue, then use `gh issue close <number> --reason "not planned"`. Leave Project Status untouched and exclude closed issues from active triage queues. If the request already exists in the code, point to the implementation in the closure explanation.
