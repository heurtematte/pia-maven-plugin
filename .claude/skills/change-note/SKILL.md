---
name: change-note
description: Describe a change of an existing behavior of this plugin on one page before the code, and update the specification in the same pull request. Use when a default, an option, a message, a rule or the result of a publication changes. Not for bug fixes that restore the specified behavior, and not for new features, which begin with speckit-specify.
---

# Write a change note

The note replaces neither the specification nor the constitution. It describes only what changes, so
that a person can decide in a few minutes.

## 1. Check that it fits

| Case | Way |
| --- | --- |
| The code does not do what the specification says | Bug fix: a failing test and the correction. No note |
| An existing requirement changes, or gets one more case | This skill |
| A new goal, a new service of PIA, a new SBOM format or a new user story | `/speckit-specify`. The constitution demands the complete flow for a feature |
| A principle of the constitution would have to change | Stop and ask the user |

If it is not clear whether a change is a feature, ask the user.

## 2. Write the note

At most one page. Find the requirements with `grep -n` in `specs/*/spec.md`, and read only these
parts.

```markdown
## Change note: TITLE

**Reason**: who needs it, and what goes wrong today

**Requirements**
- Changed: FR-000, from "..." to "..."
- Added: FR-000, "..."
- Removed: FR-000, with the reason

**What users notice**: options, defaults, messages, and whether existing builds behave differently

**Failure cases**
| When | Must | Test |
| --- | --- | --- |

**Not part of it**: what stays as it is

**Questions**: each with a recommendation
```

- A requirement is one testable sentence with MUST.
- A new requirement gets the next free number of its specification. Never use a number again, also
  not that of a removed one.
- Cover these cases if something is sent: done twice, half finished, and no answer.
- If the change touches the token, the connection, the release or a documented CI job, also use the
  skill `sensitive-change`.

**Show the note to the user, and wait for the decision before changing any file.** Ask all questions
at once.

## 3. Carry it out, in one pull request

1. Change the requirement in `specs/*/spec.md`, and the scenario or the success criterion that
   depends on it. Add the decision with its date under "Clarifications", a section that 003 has.
2. Search the number and the changed words in `specs/003-publish-sbom/`, `docs/` and `src/`. Correct
   only what has become wrong. If this needs changes in more than three documents besides the
   specification, tell the user.
3. Write the tests of the failure cases. Each one names its requirement, as the other tests do. See
   them fail.
4. Change the code, the pages in `docs/` and, if users notice it, `CHANGELOG.md`. A changed option,
   default or environment variable also changes `src/test/resources/public-api.txt`.
5. Use the skill `verify-change`.

Do not write a new plan or task list, and leave the finished tasks in `tasks.md` as they are. The
note becomes the text of the pull request. It needs no file of its own.
