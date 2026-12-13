"""Local and GitHub Actions entry point for ElinarCurios dev builds (Python 3.11+)."""

import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile
from zipfile import ZipFile

ROOT = Path(__file__).resolve().parents[1]
REQUEST = "DEV_BUILD_REQUEST.txt"
UPSTREAM = "refs/remotes/origin/dev"


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT, text=True, encoding="utf-8").strip()


def parse_request(line):
    match = re.fullmatch(r"(verify|publish) ((?:0|[1-9][0-9]*)(?:\.(?:0|[1-9][0-9]*)){2}) ([1-9][0-9]*)", line)
    if not match:
        raise ValueError(f"Invalid {REQUEST}. Expected 'verify X.Y.Z N' or 'publish X.Y.Z N'.")
    return match[1], match[2], int(match[3])


def validate_change(previous, current):
    _, old_base, old_number = parse_request(previous)
    mode, base, number = parse_request(current)
    if tuple(map(int, base.split("."))) < tuple(map(int, old_base.split("."))):
        raise ValueError(f"Development baseline cannot go backwards from {old_base} to {base}")
    if current != previous and number <= old_number:
        raise ValueError(f"New requests must have a number greater than {old_number}")
    return mode if previous != current else ""


def request():
    return (ROOT / REQUEST).read_text(encoding="utf-8").removesuffix("\n")


def version():
    _, base, _ = parse_request(request())
    return f"v{base}-dev-{git('rev-parse', 'HEAD')[:12]}"


def require_clean():
    changes = git("status", "--porcelain", "--untracked-files=normal")
    if changes:
        raise ValueError(f"Commit or set aside local changes before packaging.\n{changes[:800]}")


def require_ancestor(ref):
    if subprocess.run(["git", "merge-base", "--is-ancestor", ref, "HEAD"], cwd=ROOT).returncode:
        raise ValueError(f"HEAD does not contain {ref}. Sync with the latest dev before building.")


def check():
    require_clean()
    if os.environ.get("GITHUB_ACTIONS") == "true":
        if os.environ.get("GITHUB_REF") != "refs/heads/dev" or git("rev-parse", "HEAD") != os.environ.get("GITHUB_SHA"):
            raise ValueError("Expected the exact dev push checked out by Actions")
    else:
        # Never accept an out-of-date remote-tracking ref when the network is unavailable.
        git("fetch", "--no-tags", "origin", "refs/heads/dev:" + UPSTREAM)
    require_ancestor(UPSTREAM)
    validate_change(git("show", f"{UPSTREAM}:{REQUEST}"), request())
    expected = version()
    override = os.environ.get("VERSION")
    if override and override != expected:
        raise ValueError(f"Stale VERSION={override}. Clear VERSION. Expected {expected}.")
    return expected


def guard():
    """Also protect direct Gradle invocations, including jar and reobfJar."""
    override = os.environ.get("VERSION", "")
    if re.fullmatch(r"v[0-9]+\.[0-9]+\.[0-9]+", override):
        require_clean()
        if override not in git("tag", "--points-at", "HEAD").splitlines():
            raise ValueError("A release VERSION must be a tag on the current commit")
        return
    if not override:
        raise ValueError("Use python tools/dev_build.py build to supply the dev version automatically.")
    check()


def plan(before):
    require_ancestor(before)
    current = request()
    mode = validate_change(git("show", f"{before}:{REQUEST}"), current)
    notes = git("diff", "--name-only", before, "HEAD", "--", "DEV_RELEASE_NOTES.md")
    with open(os.environ["GITHUB_OUTPUT"], "a", encoding="utf-8") as out:
        print(f"mode={mode}", f"version={version()}", f"request={current}", f"notes={str(bool(notes)).lower()}",
              sep="\n", file=out)


def verify_jar(jar, expected):
    with ZipFile(jar) as archive:
        metadata = json.loads(archive.read("mcmod.info"))
        versions = [item["version"] for item in metadata if item["modid"] == "elinarcurios"]
        if versions != [expected]:
            raise ValueError(f"Expected {expected} in mcmod.info, found {versions}")
        # Class-file CONSTANT_Utf8 entries contain a tag, a two-byte length and the exact bytes.
        token = expected.encode("ascii")
        constant = b"\x01" + len(token).to_bytes(2, "big") + token
        for name in ("ElinarCurios", "common/Reference"):
            if constant not in archive.read(f"elinarcurios/{name}.class"):
                raise ValueError(f"Missing version {expected} in {name}.class")
        if archive.testzip() is not None:
            raise ValueError("Corrupt JAR")


def build():
    expected = check()
    env = dict(os.environ, VERSION=expected, ELINAR_PYTHON=sys.executable)
    wrapper = ["gradlew.bat"] if os.name == "nt" else ["bash", "gradlew"]
    subprocess.run([sys.executable, "tools/dev-build-dependencies.py"], cwd=ROOT, check=True, env=env)
    subprocess.run([*wrapper, "build", "--no-daemon", "--console=plain"], cwd=ROOT, check=True, env=env)
    jar = ROOT / "build/libs" / f"ElinarCurios-{expected}.jar"
    verify_jar(jar, expected)
    if check() != expected:
        raise ValueError("Checkout changed during build. Run again.")
    dist = ROOT / "dist"
    dist.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=dist) as tmp:
        staged = Path(tmp) / jar.name
        shutil.copyfile(jar, staged)
        verify_jar(staged, expected)
        digest = hashlib.sha256(staged.read_bytes()).hexdigest()
        staged.replace(dist / jar.name)
    print(f"Verified dist/{jar.name}  SHA-256 {digest}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("command", choices=["check", "build", "guard", "plan"])
    parser.add_argument("--before", help="Previous dev commit for the Actions push event")
    args = parser.parse_args()
    try:
        if args.command == "plan":
            if not args.before or not re.fullmatch("[0-9a-f]{40}", args.before):
                parser.error("plan requires --before <full commit SHA>")
            plan(args.before)
        elif args.command == "guard":
            guard()
        elif args.command == "build":
            build()
        else:
            print(check())
    except (ValueError, OSError, subprocess.CalledProcessError) as error:
        sys.exit(f"ElinarCurios: {error}")
