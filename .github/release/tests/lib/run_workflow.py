"""Runs the steps of .github/workflows/release.yml on this computer, in their order and with their
conditions. The shell steps are the real ones. Only the actions of GitHub are replaced, and so is the
step that installs Maven.

    run_workflow.py start FOLDER --tag TAG --target TARGET [OPTION...]
    run_workflow.py repeat FOLDER failed|all [--run NUMBER] [OPTION...]

FOLDER belongs to one case. `repeat` repeats the newest run of the case or that with the number, as "Re-run failed jobs" and
"Re-run all jobs" do. Each run has the folder FOLDER/runs/NUMBER with the output of each step, the
summary of each job, and `jobs`, which contains the results.

The jobs `build` and `verify` take long and give the same files for the same commit. Their results
are therefore shared between the cases, unless --fresh is there.
"""

import argparse
import glob
import hashlib
import json
import os
import re
import shutil
import subprocess
import sys

HERE = os.path.dirname(os.path.abspath(__file__))


def read_yaml(path):
    try:
        import yaml
    except ImportError:  # the runner of GitHub has the program yq
        result = subprocess.run(["yq", "-o=json", ".", path], capture_output=True, check=True)
        return json.loads(result.stdout)
    with open(path, encoding="utf-8") as file:
        return yaml.safe_load(file)


def read_json(path, default=None):
    if default is not None and not os.path.exists(path):
        return default
    with open(path, encoding="utf-8") as file:
        return json.load(file)


def write_json(path, content):
    with open(path + ".new", "w", encoding="utf-8") as file:
        json.dump(content, file, indent=1)
    os.replace(path + ".new", path)


def text(value):
    if value is None:
        return ""
    return str(value).lower() if isinstance(value, bool) else str(value)


# ---- Expressions ---------------------------------------------------------------------------------


class Expression:
    """The part of GitHub's language for expressions that the workflow uses."""

    TOKEN = re.compile(r"\s*('(?:[^']|'')*'|&&|\|\||==|!=|!|[(),]|[A-Za-z_][\w-]*(?:\.[\w-]+)*)")

    def __init__(self, source, context, functions):
        self.context, self.functions = context, functions
        self.tokens, position = [], 0
        source = source.strip()
        while position < len(source):
            found = self.TOKEN.match(source, position)
            if not found:
                sys.exit(f"The tests cannot read the expression {source}")
            self.tokens.append(found.group(1))
            position = found.end()

    def value(self):
        result = self.either()
        if self.tokens:
            sys.exit(f"The tests cannot read the expression at {self.tokens}")
        return result

    def take(self, *wanted):
        return self.tokens.pop(0) if self.tokens and self.tokens[0] in wanted else None

    def either(self):
        left = self.both()
        while self.take("||"):
            right = self.both()
            left = left or right
        return left

    def both(self):
        left = self.comparison()
        while self.take("&&"):
            right = self.comparison()
            left = left and right
        return left

    def comparison(self):
        left = self.single()
        while operator := self.take("==", "!="):
            same = text(left).lower() == text(self.single()).lower()
            left = same if operator == "==" else not same
        return left

    def single(self):
        if self.take("!"):
            return not self.single()
        if self.take("("):
            result = self.either()
            self.take(")")
            return result
        token = self.tokens.pop(0)
        if token.startswith("'"):
            return token[1:-1].replace("''", "'")
        if self.take("("):
            arguments = []
            while not self.take(")"):
                arguments.append(self.either())
                self.take(",")
            return self.functions[token](*arguments)
        value = self.context
        for name in token.split("."):
            value = value.get(name) if isinstance(value, dict) else None
        return value


def functions(successful):
    return {
        "success": lambda: successful,
        "failure": lambda: not successful,
        "always": lambda: True,
        "cancelled": lambda: False,
        "endsWith": lambda whole, end: text(whole).lower().endswith(text(end).lower()),
    }


def fill(value, context, successful=True):
    return re.sub(
        r"\$\{\{(.*?)\}\}",
        lambda found: text(Expression(found.group(1), context, functions(successful)).value()),
        text(value),
    )


def holds(condition, context, successful):
    if condition is None:
        return successful
    source = re.sub(r"^\$\{\{(.*)\}\}$", r"\1", text(condition).strip())
    result = bool(Expression(source, context, functions(successful)).value())
    # Without one of these functions, GitHub adds `success()`.
    return result and (successful or bool(re.search(r"\b(always|cancelled|failure|success)\(", source)))


# ---- One run -------------------------------------------------------------------------------------


class Run:
    def __init__(self, options):
        self.options = options
        self.folder = os.path.abspath(options.folder)
        self.origin = os.path.join(self.folder, "origin")
        self.state_file = os.path.join(self.folder, "state.json")
        self.before = [hook.split("=", 1) for hook in options.before]
        runs = os.path.join(self.folder, "runs")
        numbers = [int(name) for name in os.listdir(runs)] if os.path.isdir(runs) else []
        if options.command == "start":
            self.number = max(numbers, default=1000) + 1
            os.makedirs(os.path.join(runs, str(self.number)))
            self.path = os.path.join(runs, str(self.number))
            commit = subprocess.run(
                ["git", "-C", self.origin, "rev-parse", "main"], capture_output=True, check=True, text=True
            ).stdout.strip()
            self.memory = {
                "commit": commit, "actor": options.by, "ref": options.ref, "attempt": 0, "jobs": {},
                "inputs": {"tag": options.tag, "target": options.target},
            }
        else:
            self.number = options.run or max(numbers)
            self.path = os.path.join(runs, str(self.number))
            self.memory = read_json(os.path.join(self.path, "run.json"))
        with open(os.path.join(self.folder, "last-number"), "w", encoding="utf-8") as file:
            file.write(str(self.number))
        self.memory["attempt"] += 1
        self.attempt = self.memory["attempt"]
        # GitHub takes the workflow and the scripts from the commit with which the run has started.
        self.workflow_file = os.path.join(self.path, "release.yml")
        with open(self.workflow_file, "wb") as file:
            subprocess.run(
                ["git", "-C", self.origin, "show", f"{self.memory['commit']}:.github/workflows/release.yml"],
                stdout=file, check=True,
            )
        self.workflow = read_yaml(self.workflow_file)
        # This setting names a commit of the real repository, which the repository of a case does not have.
        self.workflow["env"]["HISTORY_BEGINS"] = ""
        self.workflow["env"].update(pair.split("=", 1) for pair in options.env)
        self.steps_of_jobs = []

    def github(self, job=None):
        return {
            "repository": self.state()["repository"],
            "server_url": "https://github.com",
            "actor": self.memory["actor"],
            "triggering_actor": self.options.by,
            "ref": self.memory["ref"],
            "run_id": str(self.number),
            "run_attempt": str(self.attempt),
            "token": self.token(job) if job else "",
        }

    def state(self):
        return read_json(self.state_file)

    def token(self, job):
        name = f"{self.folder} {self.number} {self.attempt} {job}"
        return "ghs_" + hashlib.sha256(name.encode()).hexdigest()[:36]

    def register(self, name, job):
        """Tells the server about the token of the job, its rights, and the person who authorized it."""
        state = self.state()
        state["tokens"][self.token(name)] = job.get("permissions") or {}
        run = next((run for run in state["runs"] if run["id"] == self.number), None)
        if run is None:
            title = fill(self.workflow["run-name"], {"inputs": self.memory["inputs"]})
            run = {"id": self.number, "title": title, "attempts": [], "approvals": []}
            state["runs"].insert(0, run)
        if len(run["attempts"]) < self.attempt:
            run["attempts"].append([])
        run["attempts"][self.attempt - 1] = self.steps_of_jobs
        if "environment" in job:
            run["approvals"].append({
                "state": "approved",
                "user": {"login": self.options.authorized_by},
                "environments": [{"name": job["environment"]}],
            })
        write_json(self.state_file, state)
        with open(os.path.join(self.folder, "secrets"), "a", encoding="utf-8") as secrets:
            secrets.write(self.token(name) + "\n")

    def hook(self, place):
        for name, command in self.before:
            if name == place:
                subprocess.run(
                    ["bash", "-c", f'source "{HERE}/case.sh"; {command}'],
                    env={**os.environ, "ARTIFACTS": os.path.join(self.folder, "artifacts")}, check=True,
                )

    def start(self):
        jobs, done, again = self.workflow["jobs"], {}, set()
        everything = self.options.command == "start" or self.options.what == "all"
        old = {} if everything else self.memory["jobs"]
        for name, job in jobs.items():
            needs = job.get("needs") or []
            needs = [needs] if isinstance(needs, str) else needs
            if name in old and old[name]["result"] != "failure" and not again.intersection(needs):
                done[name] = old[name]
                continue
            again.add(name)
            context = {
                "github": self.github(name),
                "inputs": self.memory["inputs"],
                "needs": {need: done[need] for need in needs},
            }
            wanted = not self.options.only or name in self.options.only.split(",")
            successful = all(done[need]["result"] == "success" for need in needs)
            if wanted and holds(job.get("if"), context, successful):
                self.hook(name)
                self.steps = []
                self.steps_of_jobs.append({"name": job["name"], "steps": self.steps})
                self.register(name, job)
                done[name] = self.shared(name, context) or Job(self, name, job, context).start()
                self.register_steps()
            else:
                done[name] = {"result": "skipped", "outputs": {}}
            print(f"{name}: {done[name]['result']}", flush=True)
        self.memory["jobs"] = done
        write_json(os.path.join(self.path, "run.json"), self.memory)
        with open(os.path.join(self.path, "jobs"), "w", encoding="utf-8") as file:
            file.writelines(f"{name} {result['result']}\n" for name, result in done.items())

    def register_steps(self):
        state = self.state()
        run = next(run for run in state["runs"] if run["id"] == self.number)
        run["attempts"][self.attempt - 1] = self.steps_of_jobs
        write_json(self.state_file, state)

    # ---- Artifacts and shared results ------------------------------------------------------------

    def new_artifact(self):
        folder = os.path.join(self.folder, "artifacts")
        os.makedirs(folder, exist_ok=True)
        number = str(max([9000, *map(int, os.listdir(folder))]) + 1)
        os.mkdir(os.path.join(folder, number))
        return number, os.path.join(folder, number)

    def shared_folder(self, name, context):
        if self.options.fresh or name not in ("build", "verify"):
            return None
        return os.path.join(os.environ["TEST_SHARED"], f"{context['needs']['check']['outputs']['commit']}-{name}")

    def shared(self, name, context):
        folder = self.shared_folder(name, context)
        if not folder or not os.path.isdir(folder):
            return None
        result = read_json(os.path.join(folder, "result.json"))
        if os.path.isdir(os.path.join(folder, "files")):
            number, target = self.new_artifact()
            shutil.copytree(os.path.join(folder, "files"), target, dirs_exist_ok=True)
            result["outputs"]["files"] = number
        for summary in glob.glob(os.path.join(folder, "*.summary")):
            shutil.copy(summary, os.path.join(self.path, f"{self.attempt}-{name}.summary"))
        return result

    def share(self, name, context, result):
        folder = self.shared_folder(name, context)
        if not folder or result["result"] != "success" or os.path.isdir(folder):
            return
        new = f"{folder}.{os.getpid()}"
        os.makedirs(new)
        write_json(os.path.join(new, "result.json"), result)
        if number := result["outputs"].get("files"):
            shutil.copytree(os.path.join(self.folder, "artifacts", number), os.path.join(new, "files"))
        for summary in glob.glob(os.path.join(self.path, f"{self.attempt}-{name}.summary")):
            shutil.copy(summary, os.path.join(new, "job.summary"))
        try:
            os.rename(new, folder)
        except OSError:  # another case was faster
            shutil.rmtree(new)


# ---- One job -------------------------------------------------------------------------------------


class Job:
    def __init__(self, run, name, job, context):
        self.run, self.name, self.job = run, name, job
        self.folder = os.path.join(run.folder, "job")
        shutil.rmtree(self.folder, ignore_errors=True)
        self.temp, self.workspace = os.path.join(self.folder, "temp"), os.path.join(self.folder, "workspace")
        os.makedirs(self.temp)
        os.makedirs(self.workspace)
        secrets = read_json(os.path.join(run.folder, "repository-secrets.json"), {})
        if "environment" in job:  # these win over the secrets of the repository
            secrets.update(read_json(os.path.join(run.folder, "environment-secrets.json")))
        self.context = {**context, "secrets": secrets, "runner": {"temp": self.temp}, "steps": {}}
        self.env = {}
        for level in (run.workflow.get("env"), job.get("env")):
            self.env.update({key: fill(value, self.context) for key, value in (level or {}).items()})
        self.successful = True

    def start(self):
        for number, step in enumerate(self.job["steps"]):
            title = step["name"]
            self.context["env"] = self.env
            if holds(step.get("if"), self.context, self.successful):
                self.run.hook(f"{self.name}/{title}")
                done, outputs = self.action(step) if "uses" in step else self.shell(number, step)
                conclusion = "success" if done else "failure"
            else:
                conclusion, outputs = "skipped", {}
            if "id" in step:
                self.context["steps"][step["id"]] = {"outcome": conclusion, "outputs": outputs}
            self.run.steps.append({"name": title, "status": "completed", "conclusion": conclusion})
            if conclusion == "failure":
                print(f"  {self.name}, {title}: failure", flush=True)
                self.successful = False
        outputs = {key: fill(value, self.context) for key, value in (self.job.get("outputs") or {}).items()}
        result = {"result": "success" if self.successful else "failure", "outputs": outputs}
        shutil.rmtree(self.folder)
        self.run.share(self.name, self.context, result)
        return result

    def action(self, step):
        options = {key: fill(value, self.context) for key, value in (step.get("with") or {}).items()}
        name = step["uses"].split("@")[0]
        if name == "actions/setup-java":
            return True, {}
        if name == "actions/checkout":
            return self.check_out(options)
        if name == "actions/upload-artifact":
            return self.keep(options)
        if name == "actions/download-artifact":
            source = os.path.join(self.run.folder, "artifacts", options["artifact-ids"] or "none")
            if os.path.isdir(source):
                shutil.copytree(source, options["path"], dirs_exist_ok=True)
            return os.path.isdir(source), {}
        sys.exit(f"The tests do not know the action {name}")

    def check_out(self, options):
        commit = self.run.memory["commit"]
        clone = ["git", "clone", "--quiet", "--no-checkout"]
        if options.get("fetch-depth") != "0":
            clone += ["--no-tags", "--single-branch", "--branch", "main"]
        for command in (
            [*clone, f"file://{self.run.origin}", self.workspace],
            ["git", "-C", self.workspace, "checkout", "--quiet", "-B", "main", commit],
        ):
            subprocess.run(command, check=True)
        return True, {}

    def keep(self, options):
        paths = [path.strip() for path in options["path"].splitlines() if path.strip()]
        found = [path for path in paths if os.path.exists(path)]
        if not found:
            return options.get("if-no-files-found") != "error", {}
        number, target = self.run.new_artifact()
        for path in found:
            if os.path.isdir(path):
                shutil.copytree(path, target, dirs_exist_ok=True)
            else:
                shutil.copy(path, target)
        return True, {"artifact-id": number}

    def shell(self, number, step):
        if step["name"] == "Install Maven":
            return True, {}
        run, files = self.run, {}
        for name in ("GITHUB_OUTPUT", "GITHUB_ENV", "GITHUB_PATH"):
            files[name] = os.path.join(self.folder, name)
            open(files[name], "w", encoding="utf-8").close()
        github = self.context["github"]
        env = {
            # What the program of the caller needs, and nothing else from the caller.
            **{name: os.environ[name] for name in os.environ if name.startswith("TEST_") or name == "JAVA_HOME"},
            "PATH": f"{HERE}/bin:{os.environ['PATH']}",
            "LANG": "C.UTF-8",
            "HOME": os.path.join(run.folder, "home"),
            "GNUPGHOME": os.path.join(run.folder, "gnupg"),
            "GH_CONFIG_DIR": os.path.join(run.folder, "gh"),
            "TMPDIR": self.temp,
            "GIT_CONFIG_GLOBAL": "/dev/null",
            "GIT_CONFIG_NOSYSTEM": "1",
            # `gh` talks to the server of the case. It refuses every connection to a real host.
            "GH_HOST": "github.localhost",
            # Newer versions of `gh` send data about their use to a real host.
            "GH_TELEMETRY": "false",
            "HTTP_PROXY": f"http://{os.environ['TEST_SERVER']}",
            "HTTPS_PROXY": f"http://{os.environ['TEST_SERVER']}",
            "MAVEN_OPTS": f"-Duser.home={run.folder}/home -XX:TieredStopAtLevel=1 -XX:+UseSerialGC",
            "TEST_JOB": self.name,
            "CI": "true",
            "GITHUB_ACTIONS": "true",
            "RUNNER_TEMP": self.temp,
            "GITHUB_WORKSPACE": self.workspace,
            "GITHUB_STEP_SUMMARY": os.path.join(run.path, f"{run.attempt}-{self.name}.summary"),
            "GITHUB_REPOSITORY": github["repository"],
            "GITHUB_SERVER_URL": github["server_url"],
            "GITHUB_ACTOR": github["actor"],
            "GITHUB_TRIGGERING_ACTOR": github["triggering_actor"],
            "GITHUB_REF": github["ref"],
            "GITHUB_RUN_ID": github["run_id"],
            "GITHUB_RUN_ATTEMPT": github["run_attempt"],
            **files,
            **self.env,
            **{key: fill(value, self.context) for key, value in (step.get("env") or {}).items()},
        }
        script = os.path.join(self.folder, "step.sh")
        with open(script, "w", encoding="utf-8") as file:
            file.write(fill(step["run"], self.context))
        output = os.path.join(run.path, f"{run.attempt}-{self.name}-{number:02}.log")
        with open(output, "w", encoding="utf-8") as log:
            result = subprocess.run(
                ["bash", "--noprofile", "--norc", "-eo", "pipefail", script],
                cwd=self.workspace, env=env, stdin=subprocess.DEVNULL, stdout=log, stderr=subprocess.STDOUT,
                check=False,
            )
        self.env.update(self.pairs(files["GITHUB_ENV"]))
        return result.returncode == 0, self.pairs(files["GITHUB_OUTPUT"])

    @staticmethod
    def pairs(path):
        with open(path, encoding="utf-8") as file:
            return dict(line.rstrip("\n").split("=", 1) for line in file)


def main():
    parser = argparse.ArgumentParser()
    commands = parser.add_subparsers(dest="command", required=True)
    start, repeat = commands.add_parser("start"), commands.add_parser("repeat")
    start.add_argument("folder")
    start.add_argument("--tag", required=True)
    start.add_argument("--target", required=True)
    start.add_argument("--ref", default="refs/heads/main")
    repeat.add_argument("folder")
    repeat.add_argument("what", choices=["failed", "all"])
    repeat.add_argument("--run", type=int)
    for command in (start, repeat):
        command.add_argument("--by", default="alice", help="who starts or repeats the run")
        command.add_argument("--authorized-by", default="bob")
        command.add_argument("--only", help="the jobs that run")
        command.add_argument("--fresh", action="store_true", help="build again")
        command.add_argument("--env", action="append", default=[], help="a setting of the workflow")
        command.add_argument("--before", action="append", default=[], help="JOB=COMMAND or JOB/STEP=COMMAND")
    Run(parser.parse_args()).start()


if __name__ == "__main__":
    main()
