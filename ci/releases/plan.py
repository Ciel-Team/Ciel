import json
import os
import re
import urllib.error
import urllib.request
from pathlib import Path

MARKER = re.compile(r"<!-- ciel-release (\{[^\n]*\}) -->")
VERSION = re.compile(r"^(0|[1-9]\d*)\.(0|[1-9]\d*)\.(0|[1-9]\d*)$")
NIGHTLY_TAG = re.compile(r"^v\d+\.\d+\.\d+-nightly\.\d+$")


def parse_version(value):
    if not VERSION.fullmatch(value):
        raise ValueError("Expected a numeric major.minor.patch version")
    return tuple(map(int, value.split(".")))


def metadata(body):
    match = MARKER.search(body or "")
    if not match:
        return None
    try:
        value = json.loads(match.group(1))
        return value if isinstance(value, dict) else None
    except json.JSONDecodeError:
        return None


def next_patch(version, amount=1):
    major, minor, patch = parse_version(version)
    return f"{major}.{minor}.{patch + amount}"


def declared_version():
    """The version the source builds as when no release sets one."""
    build = (Path(__file__).resolve().parents[2] / "build.gradle.kts").read_text(encoding="utf-8")
    return re.search(r'\?: "(\d+\.\d+\.\d+)"', build).group(1)


def order(info):
    """The workflow run that made a release. A nightly's "run" is its own number."""
    return info.get("ci", info["run"])


def make_plan(base, run, channel, requested="", nightly=None, declared=None):
    if channel not in ("stable", "nightly"):
        raise ValueError("Invalid channel")
    if run <= int(base["run"]):
        raise ValueError("Workflow run must follow the latest stable release")
    initial = int(base["code"]) == 0 and int(base["run"]) == 0
    if initial and channel != "stable":
        raise ValueError("Publish the initial stable release first")
    prior = nightly if nightly and order(nightly) > base["run"] else None
    if prior and order(prior) >= run:
        raise ValueError("This or a newer nightly has already been published")
    code = max(int(base["code"]), int(prior["code"]) if prior else 0) + 1
    if code > 2100000000:
        raise ValueError("Android version code limit exceeded")
    # Every nightly before a stable carries that stable's number, counted from 1: the
    # source's version once it is raised, otherwise the next patch.
    target = next_patch(base["version"])
    if declared and parse_version(declared) > parse_version(base["version"]):
        target = declared
    number = run
    if channel == "nightly":
        version = target
        number = prior["run"] + 1 if prior and prior["version"] == target else 1
    else:
        version = requested or (base["version"] if initial else target)
    if parse_version(version) < parse_version(base["version"]) or (not initial and parse_version(version) == parse_version(base["version"])):
        raise ValueError("Stable version must advance")
    suffix = f"-nightly.{number}" if channel == "nightly" else ""
    return {"version": version, "code": code, "channel": channel, "run": number, "ci": run,
            "name": version + suffix, "tag": "v" + version + suffix}


def latest_nightly(releases, base):
    candidates = []
    for release in releases:
        info = metadata(release.get("body"))
        if (not release.get("prerelease") or release.get("draft") or not info
                or info.get("channel") != "nightly" or type(info.get("run")) is not int
                or type(info.get("code")) is not int or info["code"] < 1
                or type(order(info)) is not int or order(info) <= base["run"]
                or not isinstance(info.get("version"), str)
                or not VERSION.fullmatch(info["version"])
                or release.get("tag_name") != f"v{info['version']}-nightly.{info['run']}"):
            continue
        candidates.append(info)
    return max(candidates, key=lambda item: item["code"], default=None)


def github_releases(repo, token, path):
    suffix = path if path.startswith("?") else "/" + path
    request = urllib.request.Request(
        f"https://api.github.com/repos/{repo}/releases{suffix}",
        headers={"Authorization": f"Bearer {token}", "Accept": "application/vnd.github+json",
                 "User-Agent": "ciel-release-workflow"})
    try:
        with urllib.request.urlopen(request, timeout=30) as response:
            return json.load(response)
    except urllib.error.HTTPError as error:
        if error.code == 404 and path == "latest":
            return None
        raise


def main():
    base = json.loads((Path(__file__).parent / "version.json").read_text())
    repo, token = os.environ["GITHUB_REPOSITORY"], os.environ["GH_TOKEN"]
    release = github_releases(repo, token, "latest")
    if release:
        info = metadata(release.get("body"))
        if info:
            if info.get("channel") != "stable":
                raise ValueError("Latest release has invalid channel metadata")
            base = info
        else:
            tag = release.get("tag_name", "").removeprefix("v")
            if VERSION.fullmatch(tag) and parse_version(tag) > parse_version(base["version"]):
                raise ValueError("Untracked stable release: update release/version.json")
    nightly = latest_nightly(github_releases(repo, token, "?per_page=100"), base)
    plan = make_plan(base, int(os.environ["GITHUB_RUN_NUMBER"]), os.environ["CHANNEL"],
                     os.environ.get("REQUESTED_VERSION", "").strip(), nightly, declared_version())
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as output:
        for key, value in plan.items():
            print(f"{key}={value}", file=output)
    marker = "<!-- ciel-release " + json.dumps(
        {k: plan[k] for k in ("code", "channel", "version", "run", "ci")}, separators=(",", ":")) + " -->"
    notes_path = Path(__file__).parent / "notes" / f"{plan['version']}.md"
    notes = notes_path.read_text(encoding="utf-8").strip() if plan["channel"] == "stable" and notes_path.exists() else f"{plan['channel'].title()} {plan['version']}"
    Path("release-notes.md").write_text(
        f"{notes}\n\nCommit: {os.environ['GITHUB_SHA']}\n\n{marker}\n",
        encoding="utf-8")


if __name__ == "__main__":
    main()
