# Releasing the plugin

This page is for the maintainers. It says how to release a version, what to do if a run stops, and
which settings, keys and accounts a release needs. Any maintainer can release with it.

A release runs on GitHub Actions, in the workflow [release.yml](../.github/workflows/release.yml).
Nobody can release from a computer of their own, because only the workflow has the signing key. One
maintainer starts it, and another one authorizes it.

## Before a release

- [ ] Compare the [contract baseline](../.specify/memory/constitution.md) with the current PIA, as
  in [maintaining.md](maintaining.md#follow-pia). The person who authorizes the release asks for
  this.
- [ ] Look at the [accepted risks](maintaining.md#accepted-risks), as with every pull request.
- [ ] Take the newest version of each supported line of Maven into
      [ci.yml](../.github/workflows/ci.yml), and the Maven of Java 21 into
      [release.yml](../.github/workflows/release.yml) too, see
      [maintaining.md](maintaining.md#take-over-a-new-version-of-a-supported-line-of-maven).
- [ ] In [examples/](examples/), raise the container image, the versions of the Maven plugins and
  the version of this plugin. The page [create-sbom.md](create-sbom.md) names the version of the
  CycloneDX Maven plugin too.
- [ ] Choose the number, see below.
- [ ] Give the entries under "Not released yet" in [CHANGELOG.md](../CHANGELOG.md) this number. For
  a new major version, write there what a project has to change.

### Choose the number

The project follows [Semantic Versioning](https://semver.org/). A new major version is needed if a
project that uses the plugin has to change something, for example after

- the removal or the new name of a goal, an option or an environment variable,
- another default value or another default phase,
- a higher oldest version of Java or Maven.

Everything else that is new needs a new minor version, and a correction a new patch version. A test
version has an ending, such as `1.1.0-beta.1`.

Nobody can use a number again, also after a release that has failed after a part of it was stored.

## Release a version

1. Open a pull request that sets the version in [pom.xml](../pom.xml), without `-SNAPSHOT`, and the
   date in `project.build.outputTimestamp`. If the version has no ending, the pages and the examples
   have to name it too. The checks say where they do not.
2. Let another maintainer approve it, and merge it. After the approval, nobody pushes to this pull
   request again, because the workflow asks for an approval of its last commit.
3. Wait until the checks of this merge have passed on the main branch.
4. Put the tag on the merge commit and push it, for example:

   ```sh
   git fetch origin
   git tag v1.0.0 origin/main
   git push origin v1.0.0
   ```

   If somebody has merged another pull request since, name the merge commit in place of
   `origin/main`. Nobody can change or delete this tag later.
5. Start the workflow "Release" on the branch `main`, with this tag and one of the targets:

   | Target | What the run does |
   | --- | --- |
   | `maven-central` | Publishes the version on Maven Central |
   | `maven-central-and-github-packages` | The same, and then stores the same files on GitHub Packages |
   | `github-packages` | Stores a test version on GitHub Packages only |
   | `rehearsal` | Uploads the version to Maven Central, waits for the validation, removes it, and publishes nothing |

6. Another maintainer reads the summary of the run and authorizes it, see below.
7. After the release, open a pull request that sets the next version in [pom.xml](../pom.xml), with
   the ending `-SNAPSHOT`.

Only one release runs at a time. The next one waits, also while the first one waits for its
authorization.

### Authorize a run

Whoever has started or repeated a run cannot authorize it. Read the summary of the run first:

- **What this run does**: whether it publishes a version on Maven Central for ever, stores a test
  version, only completes a version, or publishes nothing.
- **The commits that no maintainer has approved** since the last release. Nobody can remove them
  from the main branch any more. Look at each one, and refuse the run if you do not know why it is
  there. The scripts that run next to the signing key also come from the main branch.
- **The versions that no GitHub Release records.** This workflow has not completed them. If no
  maintainer has released such a version, [the token was stolen](#a-stolen-token).
- **The second build**: whether it gave the same files. If not, find out why before you go on.
- **The question about the contract baseline**, see [above](#before-a-release).

GitHub asks for the authorization of the environment `release`. The approval is only for this run.

### The first release

The summary lists every commit of the main branch that no maintainer has approved. For the first
release, the list would begin with the first commit of the project. So set `HISTORY_BEGINS` in
[release.yml](../.github/workflows/release.yml) to the last commit before the
[rules for the main branch](maintaining.md#rule-for-the-main-branch) were active. After a
[move](#move-the-repository) that is no transfer by GitHub, it is the last commit from the old
repository, because the new one does not know the old pull requests.

From the second release on, the list begins after the last one, and nobody needs this setting.

Nobody had to approve the files of `main` at this commit. Another maintainer therefore reads all of
them before the code that handles the token comes to `main`, and adds the date and a name here:

| Last commit before the rules | Read by another maintainer, date and name |
| --- | --- |
| `c30dd35de7d54b4b78abb1e23391bc0b84eac7de` | |

### The website after a release

The website shows the new version by itself, as soon as the release workflow has ended with a
success. A rehearsal and a test version do not change it. If the run of the website stops because
Maven Central does not show version and number yet, see
[maintaining.md](maintaining.md#if-a-publication-fails).

## If a run stops

Each step ends in one of three ways:

| Result | What it means | What to do |
| --- | --- | --- |
| Done | Maven Central has published the version, or GitHub Packages has all files | Nothing |
| "Release stopped" | The message names the reason, and says whether anything was sent | Correct the reason. Then choose "Re-run failed jobs", or start a new run if the message says so. If the reason lies in the tagged commit, take a new number, because nobody can move the tag |
| "Result unknown" | Nobody knows whether the version is published | **Take no new number.** For Maven Central, start the workflow again later with the same tag. It finds out first. For GitHub Packages, choose "Re-run failed jobs" |

Maven Central and GitHub Packages have separate jobs. If only the second one fails, the version is
published on Maven Central.

A run removes what it has uploaded to Maven Central but not published. If it could not, the message
names the upload. It stands on the page
[Deployments](https://central.sonatype.com/publishing/deployments).

| Message | What to do |
| --- | --- |
| "is not a maintainer of this repository" | Only a person with a role in `MAINTAINER_ROLES` of [release.yml](../.github/workflows/release.yml) can start a release or authorize one |
| "The rules for the branch", "The environment", "No active rule protects the tags" | A setting is missing. Compare all of them with [the settings](#settings-for-releases) |
| "A secret of the release is visible outside of the environment" | Remove it from the secrets of the repository or of the organization. Until then, every workflow could read it |
| "has not been merged into" | The tag is not on a commit of the main branch. Take a new number, and put its tag on the merge commit |
| "is not the result of a pull request into" | The tag is on the wrong commit, or the pull request went into another branch. Take a new number |
| "No maintainer other than the author has approved the last commit" | Somebody has pushed after the approval, or no maintainer has approved. Take a new number |
| "The checks of" | The checks on the main branch are still running or have failed. If they still run, wait and start a new run |
| "has started or repeated this run and cannot authorize it" | Start a new run, and let somebody else authorize it |
| "Somebody has moved" | See [A tag that somebody has moved](#a-tag-that-somebody-has-moved) |
| "is already published on Maven Central" | Nothing. To add it to GitHub Packages, start a run with the target `maven-central-and-github-packages` |
| "is already published on GitHub Packages" | Nothing. The version is complete |
| "but does not show it yet" | Start the run again later |
| "The number" | Another run has used this number. If the message names a run, only "Re-run failed jobs" of this run can complete the version. Otherwise take a new number |
| "has begun to upload" | The run cannot see what became of this upload. The environment needs a token with access to the namespace, see [below](#the-account-at-maven-central). Without one, take a new number |
| "Maven Central refuses the credentials" | The token has expired or was revoked. Enter a [new one](#the-account-at-maven-central) |
| "The account has no access to the namespace" | See [the account](#the-account-at-maven-central) |
| "Maven Central has not validated the upload" | The message contains the reasons. Nothing was published. If the reason lies in the POM, take a new number |
| "is revoked" | Nobody can complete this version. Release a new one with the new key |
| "has expired" | [Extend the key](#extend-the-key). Then start a new run |
| "can still be changed" | Turn on "Enable release immutability", delete this GitHub Release, and start a new run |
| "on GitHub Packages is another file" | Another run has used the number. Take a new one. Look at who has stored the file |

### Complete a version

If a version is on Maven Central, but its GitHub Release or its files on GitHub Packages are
missing, start the workflow again with the same tag. It takes the finished files from Maven Central,
and neither builds nor signs. For the files on GitHub Packages, choose the target
`maven-central-and-github-packages`.

Without a GitHub Release, this is possible for about 90 days. After that, Maven Central no longer
says from which commit the version was published.

Nobody deletes the immutable GitHub Release of a version. Without it, the workflow does not know
that the number is used, and cannot complete the version any more.

### A tag that somebody has moved

The message names the released commit and the one to which the tag points now. An administrator
switches the rule against changes of tags off, lets the tag point to the released commit, and
switches the rule on again. Then find out who has moved the tag, and how. The version needs no new
number.

The website also stops if the tag of the version that it shows has moved. When the tag is back,
choose "Re-run all jobs" in its last run.

### A version that no maintainer has released

If Maven Central shows a version that no maintainer has released, treat the token as
[stolen](#a-stolen-token). Nobody can remove the version. Tell the users which one it is, and that
its signature does not come from this project, if this is true. Publish an advisory, as in
[maintaining.md](maintaining.md#answer-a-report-of-a-weakness).

## The signing key

The key has two parts. The main key stays offline, with one person. It only confirms the second
part, the subkey, which signs the releases and is a secret of the environment `release`. If the
subkey is stolen, the main key can revoke it alone.

Who keeps the main key: *not decided yet*.

### Create the key

Do this on a computer that you trust. `$offline` is a folder on a medium that you keep offline, such
as an encrypted USB stick. Use a long passphrase from a password manager. Replace the name and the
address.

1. Create both parts. The second command prints the fingerprint:

   ```sh
   mkdir -m 700 "$offline/gnupg"
   gpg --homedir "$offline/gnupg" --quick-generate-key \
     'Releases of my-product <releases@example.org>' rsa4096 cert 2y
   gpg --homedir "$offline/gnupg" --list-keys --with-subkey-fingerprint
   gpg --homedir "$offline/gnupg" --quick-add-key FINGERPRINT rsa4096 sign 2y
   ```

2. GnuPG has also written a revocation certificate into `$offline/gnupg/openpgp-revocs.d/`. Print it
   or copy it to a second medium that you keep in another place. With it, you can revoke the key
   even if the main key is lost.
3. Write the public key into the file `KEYS` in the root of this repository, and its fingerprint
   into [security.md](security.md#the-signature-of-the-plugin). Both come in one pull request, which
   needs a [security review](maintaining.md#security-review-of-a-change):

   ```sh
   gpg --homedir "$offline/gnupg" --armor --export FINGERPRINT >> KEYS
   ```

4. Maven Central looks for the public key on one of the [key servers that it
   names](https://central.sonatype.org/publish/requirements/gpg/). Send it there:

   ```sh
   gpg --homedir "$offline/gnupg" --keyserver keyserver.ubuntu.com --send-keys FINGERPRINT
   ```

5. Export only the subkey, and enter the content of this file as `GPG_PRIVATE_KEY` and the
   passphrase as `GPG_PASSPHRASE` in the environment `release`:

   ```sh
   gpg --homedir "$offline/gnupg" --armor \
     --export-secret-subkeys FINGERPRINT > "$offline/subkey.asc"
   ```

6. **Delete the exported copy at once**, and write the date and your name into the table [Who has
   what](#who-has-what). A signature proves that a version comes from the workflow only if no other
   copy of the subkey exists outside of the offline medium.

   ```sh
   shred --remove "$offline/subkey.asc"
   ```

**Not tried yet:** the guide of Maven Central says that it can only check a signature of the main
key, not of a subkey. A `rehearsal` shows this before anything is published. If Maven Central
refuses the signature, create a key whose main key signs (`sign,cert` in place of `cert`, without
step `--quick-add-key`), and export it with `--export-secret-keys`. If this key is stolen, the
complete key has to be revoked.

### Extend the key

Do this at least a month before the key expires. The date stands in [Who has what](#who-has-what).

1. Extend both parts:

   ```sh
   gpg --homedir "$offline/gnupg" --quick-set-expire FINGERPRINT 2y
   gpg --homedir "$offline/gnupg" --quick-set-expire FINGERPRINT 2y '*'
   ```

2. Renew `KEYS` in a pull request, send the key to the key server again, and export the subkey again
   for `GPG_PRIVATE_KEY`, as in the steps 3 to 6 above.

If you replace the key by another one instead, the old one stays in `KEYS`, because users and the
workflow still need it for older versions. A key that is only replaced is not revoked.

### A stolen or lost key

If somebody can have a copy of the subkey or of the main key:

1. An administrator removes `GPG_PRIVATE_KEY` and `GPG_PASSPHRASE` from the environment `release`.
2. The keeper revokes the subkey with the main key, or the complete key with the revocation
   certificate if the main key was stolen or lost:

   ```sh
   # Only the subkey: choose it with "key 1", then "revkey" and "save"
   gpg --homedir "$offline/gnupg" --edit-key FINGERPRINT
   # The complete key: remove the colon at the beginning of the first line of the certificate before
   gpg --homedir "$offline/gnupg" --import "$offline/gnupg/openpgp-revocs.d/FINGERPRINT.rev"
   ```

3. **Put the revoked key into `KEYS` on the main branch at once**, in place of its older form, and
   send it to the key server. The workflow and the users see the revocation only there.
4. Create a new subkey or a new key as [above](#create-the-key), and enter the new secrets.
5. Tell the users in an advisory which versions this key has signed, and since when others can have
   had it.

A version that was signed with this key can no longer be completed on GitHub Packages.

If only the offline medium is lost, and nobody else can have it, the subkey still signs until it
expires. Nobody can extend it then. Create a new key in time, and revoke the old one with the
certificate from the second medium.

## The account at Maven Central

The namespace is `org.eclipse.csi`. The maintainers ask the Eclipse Foundation, which owns it, for
access. In the [Central Portal](https://central.sonatype.com/), a person who has access can invite
the account of the project under "View Namespaces" and "View Users".

- The account has a second factor.
- It has access only to the namespace of the plugin, if this is possible.
- Its token has an end date. Create it on the page
  [User Tokens](https://central.sonatype.com/usertoken), and enter its two parts as
  `CENTRAL_SONATYPE_TOKEN_USERNAME` and `CENTRAL_SONATYPE_TOKEN_PASSWORD` in the environment
  `release`. The page shows them only once.
- Renew the token before it expires, and revoke the old one on the same page.

Without this access, everything up to the signature works, and nothing is sent to Maven Central.

### A stolen token

1. Revoke the token on the page [User Tokens](https://central.sonatype.com/usertoken).
2. Look at [Deployments](https://central.sonatype.com/publishing/deployments), and drop every upload
   that no run of the workflow has made.
3. Compare the versions on Maven Central with the GitHub Releases. For each one that no maintainer
   has released, see [above](#a-version-that-no-maintainer-has-released).
4. Find out how the token was stolen. Then enter a new one.

## Who has what

| What | Who | Until when | Date and name |
| --- | --- | --- | --- |
| The main key and the revocation certificate | *not decided yet* | | |
| The exported copy of the subkey was deleted | | | |
| Sign in to the account at Maven Central | *not decided yet* | | |
| The namespaces in which this account can publish | | | |
| The token of Maven Central | | | |

## Settings for releases

An administrator makes these settings, together with those in
[maintaining.md](maintaining.md#settings-of-the-repository). The workflow checks most of them in
each run, and stops if one is missing.

**The environment `release`** (Settings, Environments):

- "Required reviewers": the maintainers, at least two people;
- "Prevent self-review": on. "Allow administrators to bypass configured protection rules": off;
- "Deployment branches and tags": "Selected branches and tags" with one rule, the branch `main`. Do
  not use "Protected branches only", because it accepts every branch if no branch has a protection
  rule;
- the secrets `GPG_PRIVATE_KEY`, `GPG_PASSPHRASE`, `CENTRAL_SONATYPE_TOKEN_USERNAME` and
  `CENTRAL_SONATYPE_TOKEN_PASSWORD`. No secret of the repository or of an organization has one of
  these names. They come last, after the [checks](#checks-by-hand) that need none.

**Tags `v*`** (Settings, Rules, Rulesets). These are two rules, because an exception always counts
for a whole rule:

- no change and no deletion, with an empty bypass list;
- creation only by maintainers.

**Releases** (Settings, General): "Enable release immutability" is on.

## Build a release again

Everybody can build the files of a release again and compare them. Use the Java and the Maven of the
release, `Java 21, Maven 3.9.16`, or those that [release.yml](../.github/workflows/release.yml)
names for this tag:

```sh
git clone --branch v1.0.0 https://github.com/heurtematte/pia-maven-plugin again
cd again
umask 022
mvn verify
sha256sum target/pia-maven-plugin-1.0.0.jar
```

Compare the checksum with the one in the file that is attached to the GitHub Release. The three JARs
are identical, with these exceptions:

- another main version of Java gives other files;
- everybody has to be able to read the new files (`umask 002` or `022`);
- the signatures always differ, because they contain the time.

## Move the repository

1. Push all tags to the new repository, and never use an old number again.
2. Make all settings again: those of [maintaining.md](maintaining.md#settings-of-the-repository),
   also for the website, and those [above](#settings-for-releases), still without the secrets.
3. Open a pull request that

   - enters the new address wherever the old one stands, above all in [pom.xml](../pom.xml) and in
     [examples/github-packages/](examples/github-packages/),
   - takes the role `write` out of `MAINTAINER_ROLES` in
     [release.yml](../.github/workflows/release.yml), if somebody has added it,
   - sets `HISTORY_BEGINS`, see [The first release](#the-first-release).
4. Make the [checks](#checks-by-hand) that need no secret. Enter the secrets only when all of them
   have the expected result.
5. Look at the new site. The organization gives it the address
   https://csi.eclipse.dev/pia-maven-plugin. Turn GitHub Pages off in the old repository.
6. Before the first release from the new repository, **delete the environment `release` of the old
   repository**, which also deletes its secrets. Then archive the old one.
7. In a new window, open the old address of the site. The move is finished only when a maintainer
   has seen that the site is gone, and has written this into the table.

| Old address of the site | Seen that it is gone, date and name |
| --- | --- |
| | |

If GitHub itself transfers the repository, there is no old one. The last sentence of step 5 and
step 6 are then not needed.

## Checks by hand

Some things only a real platform can show. A maintainer checks them after the first setup, after a
move of the repository and after a change of the settings, and writes the result with the date and a
name into this table.

No check sends the SBOM of a sample project to a PIA in production. The sample keeps the invented
address of the examples. The expected result is then "not published": the job has obtained a token,
and no server answers at this address. With the test installation of
[end-to-end-test.md](end-to-end-test.md), the expected result is "accepted".

### Before the first secret is entered

These checks show whether a foreign run can reach the secrets.

| Check | Expected | Case | Result, date and name |
| --- | --- | --- | --- |
| Start a changed `release.yml` on a branch | It cannot reach the environment, and nobody can authorize it | FC-06 | |
| Start it on a tag that is no version, and again after a refusal | The same | FC-27 | |
| Look at the bypass lists of the rule for `main` and of the rule against a change or a deletion of tags, also of rules that an organization sets | They are empty. The rule for the creation of tags exempts only maintainers | SEC-008 | |
| After a move: look at the environments of the old repository | It has no environment `release` any more | SEC-013a | |

### The checks of pull requests and updates

| Check | Expected | Case | Result, date and name |
| --- | --- | --- | --- |
| Open a pull request from a fork | It reads no secret, gets no identity token and changes nothing. A file that it leaves in a cache does not reach the next build of `main` | 002, Story 2, SC-004 | |
| Open a pull request with a failed check, and one without an approval | Nobody can merge them. For each kind of defect, the log of the failed check names the test or the rule | 002, Story 1, SC-001, SC-005 | |
| Wait for the pull requests of Dependabot | They come as [maintaining.md](maintaining.md#updates) describes | 002, Story 3, scenarios 5 and 6 | |
| Use an old version of a library with a known weakness, in a repository that exists only for this trial and has the same `dependabot.yml` and settings | Its pull request comes without waiting for the weekly update | 002, Story 3, scenario 4 | |

### The release

| Check | Expected | Case | Result, date and name |
| --- | --- | --- | --- |
| Authorize a release that you have started yourself | It is refused | FR-034 | |
| Start a release for a tag that does not exist | `check` fails, every later job is skipped, and nobody is asked for an authorization | FR-035 | |
| Create a GitHub Release for a tag that is no version, delete it, and try to use the tag again | GitHub refuses it | FC-49 | |
| Start `release.yml` on a tag after a publication whose result never came back | It cannot reach the environment | FC-27 | |
| Publish a test version on GitHub Packages only, and use it in a sample project with the [files for GitHub Packages](security.md#a-version-of-the-plugin-from-github-packages) | The job works. With one wrong digit in the list of checksums, it stops | Story 8, SEC-007 | |
| Start a `rehearsal` | Maven Central validates the version, also its signature by a subkey. Nothing is published, and the upload is gone | Story 8, SC-010 | |
| After this run, upload the same version without a signature on the web page of Maven Central, and remove it | Maven Central refuses it | Story 8, SC-010 | |

### The website

The first six checks follow the first publication. The attacks need a fork with a site of its own.

| Check | Expected | Case | Result, date and name |
| --- | --- | --- | --- |
| Merge a change of one sentence | It is on the site at most 10 minutes later | 004, SC-004 | |
| Merge two changes shortly after each other | The site shows the second one | 004, FC-16 | |
| Repeat the first of these runs completely, and then only its last job | Nothing is published, and the run says why | 004, FC-15, FC-17 | |
| Start a changed `website.yml` from another branch | The environment refuses it | 004, FR-040 | |
| Let the environment accept a second branch, and start a normal run | The run fails before the build. Remove the second branch again | 004, FC-38 | |
| In a fork, run a workflow with the name "Release" on a branch `main`, through a pull request | No publication starts | 004, FC-39 | |
| In the fork, let a changed tool ask for an identity token, a secret, a change of the repository, the network and the memory of the runner | Each attempt fails | 004, SC-007, FC-32 | |
| Start a `rehearsal` of a release | The website starts a run and shows the same release as before | 004, FC-04 | |
| Publish the first version | The site shows it first, without a further step | 004, FC-01 | |
| After a move, open the old address | The site is gone. Write it into the [table of the move](#move-the-repository) | 004, FC-27 | |

### The examples

| Check | Expected | Case | Result, date and name |
| --- | --- | --- | --- |
| Run each example on its CI platform, for a branch and for a tag | It publishes from both, and nothing from another branch. On GitHub Actions, the protected environment refuses other branches too | 003, FR-033 | |
| On Jenkins, open the page "System Information" of the agent of the publication stage | It shows the option against links in a stash with the value `false` | FC-25 | |
| On a private GitLab project without a paid plan, run the example | It finds and downloads the files of the build job | FC-25 | |
| There, let the build job upload a report of the type `dotenv` that it does not declare | The publication job does not get its variables. Without `artifacts: false`, it gets them | SEC-004a | |
| Before version 1.0.0, let a person who does not know the plugin follow the page of one platform | This person publishes the SBOM of a project that is registered in PIA, in under 30 minutes and without a script, a password or an API key | SC-006 | |
