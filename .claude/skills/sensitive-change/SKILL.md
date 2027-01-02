---
name: sensitive-change
description: Steps for a change that touches the identity token, the connection to PIA, text from outside, the release, the publication of the website or a documented CI job of this repository. Use before changing the packages identity, transport, service, json or text, the classes EndOfBuild, MavenProxy, Publication or PublicationFailure, docs/examples, release.yml, dependency-graph.yml, .github/release, KEYS, website.yml, website/ or its entries in dependabot.yml, or the runtime dependency and the release plugins in pom.xml.
---

# Make a sensitive change

The section "Security review of a change" in `docs/maintaining.md` has the complete list of the
sensitive parts. If it differs from the description above, it wins. If no part of the list is
touched, this skill is not needed.

## 1. Write a threat note first

At most one page, for the text of the pull request. Show it to the user before changing code.

```markdown
## Threat note

- **Protected**: what must stay secret or unchanged
- **Attacker**: who, and what they already control, such as a POM, a build job, a proxy or an answer
- **Must never happen**: one line for each case
- **Protection**: what prevents each case, and the test that proves it
- **Left over**: what stays possible, and why that is acceptable
```

Read for it, and only as far as the change needs:

- Principle I of `.specify/memory/constitution.md`
- `.specify/extensions/security-review/docs/memory/lessons.md`, the headings first
- the contract in `specs/003-publish-sbom/contracts/` that belongs to the part, or for the website
  `specs/004-documentation-site/contracts/publication.md`
- the current code of PIA, if the change relies on its behavior

**Stop and ask the user** if the change moves a trust boundary: another address can receive the
token, another source can supply it, another job can reach it, or another person can release. Such a
change needs a new version of the specification and `/speckit-red-team-run` before any code. Also
ask before accepting a new risk.

## 2. Write a test that fails without the protection

Run it and see it fail for the expected reason. Use the mocks in
`src/test/java/org/eclipse/csi/pia/mock/` and invented tokens. Search every output for the secret:
the log, the messages of exceptions, the reports and the debug output of Maven (`-X`).

## 3. Make the smallest change

- One subject for each pull request. No cleaning up next to it.
- Refuse in case of doubt: a value that cannot be read stops the publication.
- Keep the borders of the packages. Only `transport` opens a connection. In `website/`, only
  `network.py` does.
- No redirect is followed. An upload is repeated only if there was no connection. A lost answer is
  reported as unknown.

## 4. Check and review

1. Use the skill `verify-change` for the complete check.
2. Read the complete difference against the threat note, line by line.
3. Recommend one security review in a fresh session: `/speckit-security-review-branch`. The session
   that wrote the code does not replace it. One reviewer and one round are enough. A second round
   only follows a finding that is at least medium.
4. Correct each confirmed finding with a test.

## 5. Hand over

Give the user the threat note, the result of the checks and the open points. State plainly that a
maintainer who has not written the change still has to approve it. Never write that a review or an
approval took place if it did not.

If you find a weakness that already exists on `main`, stop. Tell only the user. Put it into no
issue, pull request or commit message. `SECURITY.md` has the way to report it.
