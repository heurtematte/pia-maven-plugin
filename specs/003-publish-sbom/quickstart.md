# Quickstart: Validate the Plugin

**Plan**: [plan.md](plan.md) | **Goal**: [contracts/maven-goal.md](contracts/maven-goal.md) |
**Messages**: [contracts/messages.md](contracts/messages.md)

This guide shows that the plugin works from end to end. It is written for contributors and
reviewers. The commands work as soon as the parts that they name have been implemented. Nothing here
needs a real PIA, a CI platform or a secret, except the last two sections.

## Prerequisites

| Tool | Needed for |
| --- | --- |
| JDK 17, 21 or 25 | Everything. All three for section 2 |
| Maven, from 3.9.0 on | Everything. The three versions of section 2 for all pairs |
| Access to Maven Central or to a mirror of it | The first build |
| `curl`, and a simple shell such as dash or the one of BusyBox | Every `mvn verify`, because it also runs the commands of the documented jobs. Section 5 |
| `bash`, `curl`, `gh`, `git`, `gpg`, `jq`, `unzip`, and `python3` with PyYAML or the program `yq` | Only section 5 |

All commands start in the folder of the repository.

## 1. All checks

```sh
mvn verify
```

Expected:

- `BUILD SUCCESS`, with 0 failed unit tests and 0 failed sample builds.
- `target/` contains the plugin JAR, the sources JAR and the Javadoc JAR.
- The reports of the unit tests are in `target/surefire-reports/`, those of the sample builds in
  `target/invoker-reports/`. The complete log of each sample is `target/it/<sample>/build.log`.

Behind a mirror or a proxy, add `-Dinvoker.mergeUserSettings=true`, so that the sample builds use
your own Maven settings.

This one command covers Stories 1 to 7 of 003, the stories of 001, and the checks of 002 that a
computer at home can make.

## 2. Every supported version

```sh
JAVA_HOME=/path/to/jdk-17 /path/to/apache-maven-3.9.0/bin/mvn clean verify
JAVA_HOME=/path/to/jdk-21 /path/to/apache-maven-3.9.16/bin/mvn clean verify
JAVA_HOME=/path/to/jdk-25 /path/to/apache-maven-3.10.3/bin/mvn clean verify
```

Expected: the result of section 1, three times. The checks of a pull request use the same three
pairs.

## 3. One sample build

```sh
mvn verify -DskipTests -Dinvoker.test='s5-14-*'
```

Expected: only the samples of Story 5, scenario 14, run. The names of the folders in `src/it/` begin
with the story and the scenario, with the number of a failure case, or with `edge`. Those of 001
begin with `001`.

Two folders prepare files for other samples: `setup-parent` the parent POMs, and
`setup-repositories` the repositories for the commands of the documented jobs. A sample that needs
these files runs in the same call, and Maven runs the two folders first. A second call would not
find the mock servers, because each call gives them new ports:

```sh
mvn verify -DskipTests -Dinvoker.test='setup-*,s7-*'
```

## 4. By hand, against the mock PIA

### Preparation

Install the plugin in the local repository, and start the mock in a second terminal:

```sh
mvn install -DskipTests -Dinvoker.skip=true
mvn dependency:build-classpath -Dmdep.outputFile=target/test-classpath.txt
java -cp "target/test-classes:$(cat target/test-classpath.txt)" \
  org.eclipse.csi.pia.mock.MockPia 8080
```

The mock listens only on `127.0.0.1`. It prints a throwaway token and then one line for each token
request and each upload, with the product, the version and the SHA-256 of the SBOM. The first part
of the address chooses its answer:

| Address | Answer |
| --- | --- |
| `http://127.0.0.1:8080/accept` | That of PIA, see [contracts/pia-sbom-upload.md](contracts/pia-sbom-upload.md) |
| `http://127.0.0.1:8080/refuse` | Always 401 |
| `http://127.0.0.1:8080/fail` | Always 502 |
| `http://127.0.0.1:8080/cut` | It reads the request and closes the connection without an answer |
| `http://127.0.0.1:8080/token` | That of a token service |

Create a small project in a new folder, with this `pom.xml`. Replace `VERSION` with the version of
the plugin:

```xml
<project xmlns="http://maven.apache.org/POM/4.0.0">
  <modelVersion>4.0.0</modelVersion>
  <groupId>org.example</groupId>
  <artifactId>my-product</artifactId>
  <version>1.1.0</version>
  <packaging>pom</packaging>
  <build>
    <plugins>
      <plugin>
        <groupId>org.eclipse.csi</groupId>
        <artifactId>pia-maven-plugin</artifactId>
        <version>VERSION</version>
      </plugin>
    </plugins>
  </build>
</project>
```

The SBOM is the file `target/bom.json` in the same folder:

```json
{
  "bomFormat": "CycloneDX",
  "specVersion": "1.6",
  "metadata": {
    "component": { "type": "application", "name": "my-product", "version": "1.1.0" }
  }
}
```

In this folder:

```sh
export PIA_ENDPOINT=http://127.0.0.1:8080/accept
export PIA_AUDIENCE=pia.example.org
goal='org.eclipse.csi:pia-maven-plugin:VERSION:publish-sbom -Dpia.allowHttpOnLoopback=true'
```

Every overview warns that the audience names another host than the address (001, FR-003). In this
test, the warning is correct.

### Scenarios

| No. | Do this | Expected | Shows |
| --- | --- | --- | --- |
| 4.1 | `mvn $goal -Dpia.dryRun=true` | Success. The overview shows the address, the audience, the file with its checksum, the product and the version, each with its origin. The mock prints nothing | Story 6, scenario 1 |
| 4.2 | The same without `-Dpia.allowHttpOnLoopback=true` | Failure: the address has to use HTTPS. The mock prints nothing | 001, Story 2, scenario 3 |
| 4.3 | Change the version in the POM to `1.2.0`, then `mvn $goal` | Failure before a token is obtained. The message shows `1.1.0` and `1.2.0`. The mock prints nothing | Story 1, scenario 7 |
| 4.4 | Restore the version, then `mvn $goal` without a token | Failure. The message says that the job may not request a token and that `PIA_ID_TOKEN` is missing | Story 2, scenario 5 |
| 4.5 | `export PIA_ID_TOKEN='...'` with the token of the mock, then `mvn $goal` | Success: "Accepted", never "processed". The mock prints one upload. Its SHA-256 is that of `sha256sum target/bom.json` | Story 1, scenario 1 |
| 4.6 | `export ACTIONS_ID_TOKEN_REQUEST_URL=http://127.0.0.1:8080/token ACTIONS_ID_TOKEN_REQUEST_TOKEN=throwaway`, then `mvn $goal` | Success. The mock prints one token request and one upload. The log says that `PIA_ID_TOKEN` is not used | Story 2, scenario 1 |
| 4.7 | `PIA_ENDPOINT=http://127.0.0.1:8080/refuse mvn $goal` | Failure: not published. The message lists every possible cause of a 401. The mock prints one upload | Story 2, scenario 4 |
| 4.8 | `PIA_ENDPOINT=http://127.0.0.1:8080/fail mvn $goal` | Failure: unknown. The message warns that the SBOM may have been stored. The mock prints one upload, not two | Story 4, scenario 2 |
| 4.9 | `PIA_ENDPOINT=http://127.0.0.1:8080/cut mvn $goal` | The same as 4.8 | Story 4, scenario 1 |
| 4.10 | `unset ACTIONS_ID_TOKEN_REQUEST_URL ACTIONS_ID_TOKEN_REQUEST_TOKEN`, then repeat 4.5 and 4.8 with `-X`, and write the output to a file | `grep -cF "$PIA_ID_TOKEN" <file>` prints `0` | Story 2, scenario 6 |
| 4.11 | Stop the mock, then `mvn $goal` | Failure after about 13 seconds and 3 attempts: not published, and no server has received the token | Story 4, scenario 3 |

In `zsh`, write `${=goal}` instead of `$goal`.

## 5. The release workflow

Without publishing and without a credential:

```sh
bash .github/release/tests/run.sh
```

Expected: every case passes. The tests use a throwaway key, a local server in place of Maven
Central, another one in place of GitHub Packages, and prepared answers of GitHub. They cover the
release cases that [contracts/ci-and-release.md](contracts/ci-and-release.md#tests) marks as
automatic.

On GitHub, once the settings of the contract have been made and the project has access to the
namespace: start the workflow `Release` on `main` with the tag of a version and the target
`rehearsal`.

Expected: another maintainer has to authorize the run. Maven Central validates the upload, the
workflow removes it, and nothing is published. Without access to the namespace, the run stops before
the upload and names what is missing.

The checks that only GitHub can show are in the table of the same contract.

## 6. Against a test PIA

This test is optional and separately authorized (FR-032). `docs/examples/end-to-end.yml` contains
the workflow. It needs a test installation with an audience of its own, and a registered project and
product.

Expected: PIA accepts the SBOM. The address for following the processing, opened with the account of
the service behind PIA, shows the product and the version.
