# Red Team Findings: Documentation Website

**Session**: RT-004-documentation-site-2027-01-01
**Target**: `specs/004-documentation-site/spec.md`
**Date**: 2027-01-01
**Maintainer**: the owner of the repository
**Attacked by**: separate agents (three agents, which did not write the spec)
**Lenses**: Trust-Boundary Adversary, Immutability Adversary, Regulatory Adversary
**Selection method**: auto (matched trigger: `contracts`; added by judgement: `immutability_audit` and `regulatory_path`)
**Supporting context**: constitution 1.3.0; specifications 002 and 003; the workflows and release scripts; official documentation of GitHub and Zensical; handbook and trademark policy of the Eclipse Foundation
**Wall-clock**: 3 minutes

> The keyword `contracts` only appears in the path of a file. The two other triggers were added
> because the spec promises documents that do not change, and because rules for trademarks, licenses
> and privacy apply to the site.
>
> The constitution has no section with trigger criteria. The six default categories were used.

## 1. Session Summary

_Drafted by the agent that ran the session, for the maintainer to confirm or change._

Three lenses gave fifteen findings: one CRITICAL, nine HIGH and five MEDIUM. All of them hold. They
fall into three groups:

- **The documents of the latest release.** Nothing tells the site about a new release (F-001), a
  release can be forged or get lost (F-002, F-007), an old run can bring back an older state
  (F-006), and frozen documents can block every publication or hide a warning (F-008, F-009).
- **The publication.** The tool can change the jobs that readers copy (F-003), and the job that
  publishes can get a token that PIA accepts, although Story 3 promises the opposite (F-004).
- **The rules of the Eclipse Foundation.** The first address, the name, the footer, the licenses of
  others and the privacy of the readers (F-011 to F-015).

All findings are settled. Thirteen are fixed in the spec. For two, F-004 and F-011, the spec also
accepts what remains (AR-002, AR-003), and a part of F-003 is accepted too (AR-001). The owner
answered seven questions and confirmed the nine technical corrections as one list. For the release
of a new version (Q1), the owner chose another answer than the recommended one.

The corrections have a price: every change of the main branch now publishes the site, and each pull
request builds it in two versions.

## 2. Findings

Findings are cited below by their last three digits: F-001 stands for
`F-RT-004-documentation-site-2027-01-01-001`.

### Trust-Boundary Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-004-documentation-site-2027-01-01-001 | CRITICAL | FR-020, SC-004, Story 3 scenario 6 | **Nothing tells the site that a version was released.** The release workflow creates the GitHub Release with the token of its run, and GitHub starts no workflow for an event that this token causes. The project forbids `workflow_run`, and FR-020 forbids more rights for `release.yml`. The site therefore keeps the old release as its default until somebody changes the main branch. The tempting repair is a long-lived personal token. Sources: `release.yml`, job `record`; [GITHUB_TOKEN](https://docs.github.com/en/actions/concepts/security/github_token) | Name the allowed trigger in the spec, and forbid a personal token and new rights in `release.yml` | resolved |
| F-RT-004-documentation-site-2027-01-01-002 | HIGH | FR-031, FR-007, FR-020 | **A forged GitHub Release becomes the default.** Everyone with write access can create one without the approval that `release.yml` demands, for a tag whose release was refused or for a tag such as `99.0.0`, which the rule for `v*` does not cover. The highest number wins, so no real release replaces it. Sources: `contracts/ci-and-release.md` of 003, "The list of dependencies"; `.github/release/check-source.sh` | Count only versions that Maven Central has, with a tag `v*` on the main branch | resolved |
| F-RT-004-documentation-site-2027-01-01-003 | HIGH | FR-023, FR-004, SC-003 | **The tool cannot reach a token of this project, but it can change what readers copy.** A compromised dependency can put another action or another address into an example, or add a script to every page. The readers then run it next to their own identity token. A comparison in the same job as the tool proves nothing. Source: `docs/security.md` | Compare the finished pages in a job without the tool, allow only known scripts, and hand over exactly the checked files | resolved |
| F-RT-004-documentation-site-2027-01-01-004 | HIGH | Story 3, FR-023, SC-007 | **The publishing job can get a token that PIA accepts.** The official action for GitHub Pages needs `id-token: write`, and PIA checks neither the branch nor the workflow. Story 3 promises "no way to publish an SBOM", and its test only tries the build, so it passes. Later updates of these actions need no security review. Source: [deploy-pages](https://github.com/actions/deploy-pages) | Correct the promise, name the risk, fix the steps of this job with a test, and add it to the list for security reviews | resolved |
| F-RT-004-documentation-site-2027-01-01-005 | MEDIUM | FR-020, FR-028 | **"Nothing else can change the site" depends on a setting that the spec does not name.** A workflow on another branch can ask for the same rights. Only the rule of the environment `github-pages` stops it. GitHub sets it by default, but somebody can widen it | Name the setting, check it by hand, and try it with a changed workflow on another branch | resolved |

### Immutability Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-004-documentation-site-2027-01-01-006 | HIGH | FR-020, FR-021, FR-022 | **An old run brings back the previous release, and a change can get lost.** "Older" is not defined, but the site has two parts: the commit of the main branch and the latest release. The guard that the project already uses compares only the commit. A run that steps back because of a newer commit publishes nothing, and if that commit does not affect the site, no other run does. Both runs are green. Source: [re-run](https://docs.github.com/en/actions/how-tos/manage-workflow-runs/re-run-workflows-and-jobs) | Define the state as the pair of both, compare it directly before the publication, and make sure that another run follows | resolved |
| F-RT-004-documentation-site-2027-01-01-007 | HIGH | FR-031, FR-007, edge case "The repository moves" | **After the move, the site says that no version is released.** `docs/release.md` moves the tags but not the GitHub Releases. They can also be deleted. The site then goes back to an older release or to none, without an error | Count what Maven Central has. Fail if the result is lower than the release on the site, or if the answer is incomplete | resolved |
| F-RT-004-documentation-site-2027-01-01-008 | HIGH | FR-007, FR-026, FR-025 | **A frozen document blocks every publication.** The text comes from the tag, but the tool and the checks change. If an update rejects a page of the tag, nobody can correct it, and no change of the main branch is published until the next release. FR-026 does not say that a pull request builds both versions. A release that is older than the site has no page "Get started" | Build both versions in every pull request. Say what is frozen and what comes from the main branch. Allow visible exceptions for frozen pages | resolved |
| F-RT-004-documentation-site-2027-01-01-009 | HIGH | FR-005, FR-007, edge case "The documents of the latest release contain a mistake" | **A revoked key still looks good.** `docs/security.md` sends readers to the newest `KEYS` on the main branch, because only this file shows a revoked key. FR-005 would turn this link into one to the tag. After a theft, the default pages also show the old fingerprint until a release with a new key, which takes longest exactly then | Leave absolute links as they are. Allow a warning from the main branch above the frozen pages | resolved |
| F-RT-004-documentation-site-2027-01-01-010 | MEDIUM | FR-020 to FR-022, SC-004 | **Nobody can see what the site shows.** No page names its commit, and a publication that never started leaves no trace | Publish the commit, the release and the run, and compare them regularly with the current state | resolved |

### Regulatory Adversary

| ID | Severity | Location | Finding | Suggested resolution | Status |
| --- | --- | --- | --- | --- | --- |
| F-RT-004-documentation-site-2027-01-01-011 | HIGH | FR-016, FR-028, Assumptions | **The first address breaks a rule of the Foundation that the spec does not mention.** Its projects must host their content on a domain that the Foundation provides. The spec publishes from a personal account, calls the site a website of the Foundation and allows no notice. It names neither the rule nor an agreement nor an end. Source: [handbook](https://www.eclipse.org/projects/handbook/#trademarks-website). Not verified: whether the Foundation has agreed | Record the deviation with its rule and its end, and settle the final domain with the Foundation | resolved |
| F-RT-004-documentation-site-2027-01-01-012 | HIGH | FR-016, FR-008, FR-026 | **Built as written, every page breaks the rules for names and footers.** The handbook demands the formal name with ™ at the first reference, an approved logo, a copyright notice and five links. The trademark policy also demands a sentence about the trademarks. FR-016 names none of them, and no check covers the footer. Sources: handbook, "Name References" and "Footers"; [trademark policy](https://www.eclipse.org/legal/logo-guidelines/) | List the elements in FR-016, settle the formal name, and check the footer of every page | resolved |
| F-RT-004-documentation-site-2027-01-01-013 | MEDIUM | FR-015, FR-019, FR-025 | **The site distributes the work of others without their licenses.** It hosts fonts, scripts and icons itself. The license of Montserrat demands that each copy carries it. FR-015 covers only logos and fonts, and only in the repository. Source: [OFL](https://raw.githubusercontent.com/google/fonts/main/ofl/montserrat/OFL.txt) | The site itself lists each component with its version, copyright and license, and a check finds missing entries | resolved |
| F-RT-004-documentation-site-2027-01-01-014 | MEDIUM | FR-014, FR-017, FR-018, FR-030 | **The brand colors cannot meet level AA in the dark theme.** `#00588F` has a contrast of 2.8 on black, and 4.5 is needed. In addition, an automatic check cannot decide all criteria of this level, and the spec names no manual part | Allow lighter tones in the dark theme, and say that AA comes first. Add a short manual list with a recorded result | resolved |
| F-RT-004-documentation-site-2027-01-01-015 | MEDIUM | FR-019, FR-016, SC-005 | **The promise about privacy is incomplete.** GitHub stores the IP address of each visitor, and the spec does not say so. The tool keeps the chosen theme in the local storage of the browser. Source: [GitHub Pages](https://docs.github.com/en/pages/getting-started-with-github-pages/what-is-github-pages) | Limit the promise to the site itself, and add a short note about GitHub as the host | resolved |

**Severity scale.** CRITICAL: built as written, the purpose is defeated in the normal setup. HIGH:
the same after a plausible mistake or in a plausible situation. MEDIUM: a protection is weaker than
it looks, or a rule cannot be tested. LOW: minor.

### Verification

The agent that ran the session checked the evidence in the repository and in the official sources.
Two findings were narrowed:

- F-005: GitHub sets the rule for the environment by default, and only maintainers can create tags
  `v*`. The setting can still be changed without anybody noticing.
- F-009: the link to `KEYS` is already absolute and leads to the main branch. The risk comes only
  from the way in which FR-005 can be read.

The suggestion for F-002 and F-007 was simplified: Maven Central alone decides, without the GitHub
Release. Nobody can delete a version there, only the release workflow can publish one, and it stays
the same when the repository moves.

## 3. Resolutions Log

### Technical findings

Each of them is a spec-fix in `spec.md`. The owner confirmed the whole list on 2027-01-01, and all
were applied after that.

| No. | Findings | Proposed edit |
| --- | --- | --- |
| T1 | F-002, F-007 | FR-031: the latest release is the highest version without a pre-release part that Maven Central has and whose tag `v<version>` is on the main branch. A GitHub Release does not count. If an answer is missing or incomplete, or the result is lower than the release on the site, the run MUST fail and the site MUST stay as it is |
| T2 | F-006 | FR-022: the state of the site is the pair of the commit of the main branch and the latest release. Publications run one at a time. Directly before each one, both parts MUST be current. Otherwise nothing is published, and another run MUST follow without a manual step |
| T3 | F-008 | FR-007 and FR-026: only the text of the documents comes from the tag. The tool, the theme, the footer and the notices come from the main branch. Every pull request builds both versions. An exception for a frozen page stands visibly in the repository. If the tag of a release does not contain what the site needs, the main branch stays the default, and the site leads to the documents of this release in the repository |
| T4 | F-009 | FR-005: only relative links are changed. An absolute link stays as it is written |
| T5 | F-004 | Story 3, FR-023 and SC-007: say what the publishing job can do. A test fixes its steps, actions and rights. The site workflow, its actions and the tool join the list of changes that need a security review |
| T6 | F-005 | FR-028: only the main branch can publish to the environment of the site. The checks by hand include an attempt from another branch |
| T7 | F-010 | New requirement: the site names the commit, the release and the run that it comes from. A difference from the current state MUST become visible |
| T8 | F-014 | FR-014 and FR-030: lighter tones of the brand colors are allowed in the dark theme, and level AA comes first. The check of FR-030 also has a short manual part with a recorded result: keyboard, focus, screen reader, 360 pixels, text for each diagram |
| T9 | F-011 | FR-028: the move is finished only when a maintainer has seen that the old site is gone. It is turned off before the old repository is archived |

### Owner decisions

| No. | Findings | Question | Options | Recommended | Answer |
| --- | --- | --- | --- | --- | --- |
| Q1 | F-001, F-006, F-010 | How does the site learn of a new release? | A: it looks by itself every hour, usually visible within 3 hours. B: an exception to the rule against `workflow_run`, visible within minutes. C: a maintainer starts the publication after each release | A | "B" |
| Q2 | F-009 | May a warning stand above the documents of the latest release without a new release? | A: yes, only for security, through a reviewed pull request; the text itself stays as it is. B: no, as decided before; the risk is accepted | A | "1", confirmed as A |
| Q3 | F-003 | How far is the tool for the site trusted? | A: a second job without the tool compares the examples and scripts before the publication; the rest of the risk is accepted. B: fixed versions, checksums and 7 days of waiting are enough; the risk is accepted | A | "A" |
| Q4 | F-004 | May the publishing job have a right to an identity token that PIA would accept? | A: yes, only in a job with fixed steps and the official actions; the risk is accepted. B: no, the site is published through a branch instead, with a right to write to the repository | A | "A" |
| Q5 | F-011 | What does the project record about the hosting rule of the Foundation? | A: a known deviation that ends with the move; the owner asks the Foundation about the final domain before the move. B: the Foundation has agreed; the owner says who and when. C: wait with the publication until it has agreed | A | "the final domain will be https://csi.eclipse.dev/pia-maven-plugin" (translated), read as A with the domain settled |
| Q6 | F-012 | Which formal name stands in the title and the banner? | A: "Eclipse PIA Maven Plugin™". B: "Eclipse CSI PIA Maven Plugin™". C: another name | A | "A" |
| Q7 | F-012, F-013, F-015 | Does the site get all legal elements? | A: yes: the copyright notice, the five links and the trademark sentence in the footer, a page with the licenses of others, a short note about privacy, and a check of them. B: only the footer | A | "A" |

### Resolution stubs

| Finding | Group | Category | downstream_ref |
| --- | --- | --- | --- |
| F-001 | owner decision (Q1) | spec-fix | spec-fix: FR-033, FR-020 |
| F-002 | technical (T1) | spec-fix | spec-fix: FR-031 |
| F-003 | owner decision (Q3) | spec-fix | spec-fix: FR-035; accepted-risk: AR-001 |
| F-004 | owner decision (Q4), technical (T5) | accepted-risk | accepted-risk: AR-002; spec-fix: FR-036, Story 3, SC-007 |
| F-005 | technical (T6) | spec-fix | spec-fix: FR-040 |
| F-006 | technical (T2), depends on Q1 | spec-fix | spec-fix: FR-022, FR-020 |
| F-007 | technical (T1) | spec-fix | spec-fix: FR-031 |
| F-008 | technical (T3) | spec-fix | spec-fix: FR-007, FR-026 |
| F-009 | owner decision (Q2), technical (T4) | spec-fix | spec-fix: FR-034, FR-005 |
| F-010 | technical (T7), depends on Q1 | spec-fix | spec-fix: FR-042 |
| F-011 | owner decision (Q5), technical (T9) | accepted-risk | accepted-risk: AR-003; spec-fix: FR-041 |
| F-012 | owner decision (Q6, Q7) | spec-fix | spec-fix: FR-016, FR-026, FR-039 |
| F-013 | owner decision (Q7) | spec-fix | spec-fix: FR-037, FR-026 |
| F-014 | technical (T8) | spec-fix | spec-fix: FR-014, FR-030 |
| F-015 | owner decision (Q7) | spec-fix | spec-fix: FR-038, FR-016 |

## 5. Session Metadata

```yaml
report_format: 2
session_id: RT-004-documentation-site-2027-01-01
target: specs/004-documentation-site/spec.md
date: 2027-01-01
matched_triggers: [contracts]
added_triggers: [immutability_audit, regulatory_path]
doubtful_triggers: [contracts]  # only in the path of a file
lenses: [Trust-Boundary Adversary, Immutability Adversary, Regulatory Adversary]
selection_method: auto
bootstrap_mode: true
lens_failures: []
dropped_findings: 0
counts_by_severity: {CRITICAL: 1, HIGH: 9, MEDIUM: 5, LOW: 0}
owner_decisions: 7  # answered on 2027-01-01
technical: 9  # T1 to T9, confirmed as one list on 2027-01-01
resolutions: {spec-fix: 13, accepted-risk: 2, new-OQ: 0, out-of-scope: 0}  # by main category
unresolved: 0
```

## 6. Failure Cases

| Case | Finding | When | Must | Test |
| --- | --- | --- | --- | --- |
| FC-01 | F-001 | The first version is released, and nobody merges anything afterwards | The site shows its documents by default without a manual step. No long-lived token exists for this | |
| FC-02 | F-001, F-006 | The run after a release fails | It is marked as failed. Repeating it, or the next change of the main branch, publishes the release, because each run finds the latest release by itself | |
| FC-03 | F-001 | The job that records a release is repeated | The site ends in the same state | |
| FC-04 | F-001 | The release workflow ends as a rehearsal, as a failure or for a test version | The default does not change | |
| FC-05 | F-002, F-007 | Somebody creates a GitHub Release by hand for a tag whose release was refused or still waits, or deletes one | The default does not change | |
| FC-06 | F-002 | A tag `99.0.0` or `v99.0.0` exists on a commit that is not on the main branch | It is neither built nor shown | |
| FC-07 | F-002, F-007 | The question for the releases gets an error, a limit or only a part of the answer | The run fails, and the previous site stays. It never counts as "no release" | |
| FC-08 | F-002 | The tag exists, but Maven Central does not show the version yet | The run waits for a limited time. After that it fails visibly, and the previous default stays | |
| FC-09 | F-003 | A dependency of the tool changes an address or an action in an example | The run fails before the publication and names the page | |
| FC-10 | F-003 | A dependency of the tool adds a script to the pages | A check that runs no code of the tool refuses it, and nothing is published | |
| FC-11 | F-003 | The files are replaced after the check has passed | The publishing job notices it and publishes nothing | |
| FC-12 | F-004 | Dependabot proposes a new version of an action in the publishing job | The documented rules demand a security review before the merge | |
| FC-13 | F-004 | A pull request adds a step, a checkout, an action or a right to the publishing job | The check `Workflow files` fails and names the job | |
| FC-14 | F-004 | The right to an identity token is given to the whole workflow or to the job that builds the site | The check `Workflow files` fails | |
| FC-15 | F-006, F-001 | A publication fails, a newer release is published, and the first job is repeated | The repeated job publishes nothing and says why | |
| FC-16 | F-006 | A document changes, and one minute later a change of Java code only is merged | The change of the document reaches the site without a further step | |
| FC-17 | F-006 | GitHub Pages gives no answer, a newer state is published, and the first job is repeated | The newer state stays | |
| FC-18 | F-006 | A release and a merge start two runs at the same time | After both, the site shows the new commit and the new release | |
| FC-19 | F-007 | The latest release that is found is lower than the one on the site | The run fails and names both versions. The site stays as it is | |
| FC-20 | F-007 | The repository has moved with all tags but without GitHub Releases, and 1.0.0 is on Maven Central | The site shows the documents of 1.0.0 | |
| FC-21 | F-008 | A new version of the tool rejects a page of the latest release | The check of this pull request fails and names the page and the version | |
| FC-22 | F-008 | A stricter check rejects a page of the latest release | A change of the main branch can still be published, and the exception stands visibly in the repository | |
| FC-23 | F-008 | The tag of the latest release is older than the site and has no page "Get started" | The site still opens with the banner and "Get started", and each page names its version | |
| FC-24 | F-009 | The reader follows the link to `KEYS` in the documents of the latest release | They see the file on the main branch | |
| FC-25 | F-009 | The signing key is stolen and revoked, and no new version can be released yet | A merged pull request puts a warning above the default pages. The text below it stays unchanged | |
| FC-26 | F-011 | The owner turns on GitHub Pages, and no agreement of the Foundation is on record | The documentation lists the deviation with its rule. No text claims an agreement | |
| FC-27 | F-011 | The new site is online, but the old one is not turned off, or its repository was archived first | The move counts as unfinished until a maintainer has seen that the old site is gone | |
| FC-28 | F-011 | The repository moves to the organization of the project | The site works at https://csi.eclipse.dev/pia-maven-plugin without a change of its content | |
| FC-29 | F-012 | A change of the theme or the tool drops the footer on some pages, such as the one for an unknown address | The check of the pull request fails and names the page and the missing element | |
| FC-30 | F-012 | The home page opens | The title and the banner show the formal name with its symbol, and the footer has every element of FR-016 | |
| FC-31 | F-012 | The Foundation changes a link, and the default shows the documents of an older tag | The footer of these pages changes with the next publication, without a new release | |
