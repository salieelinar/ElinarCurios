"""Update the existing dev-build pre-release and verify its active download."""

import hashlib
import json
import os
from pathlib import Path
import re
import shutil
import subprocess
import sys
import tempfile


REPOSITORY = os.environ.get("GITHUB_REPOSITORY", "salieelinar/ElinarCurios")
TAG = "dev-build"
ASSET_NAME = "ElinarCurios-dev-build.jar"
RELEASE_API = f"repos/{REPOSITORY}/releases"


def gh(*arguments):
    return subprocess.run(["gh", *arguments], check=True, text=True, encoding="utf-8", stdout=subprocess.PIPE).stdout


def release():
    data = json.loads(gh("api", f"{RELEASE_API}/tags/{TAG}"))
    if data["draft"] or not data["prerelease"]:
        raise ValueError(f"{TAG} must be a published pre-release")
    return data


def find_asset(data, name):
    return next((asset for asset in data["assets"] if asset["name"] == name), None)


def rename_asset(asset, name, label):
    gh("api", "--method", "PATCH", f"{RELEASE_API}/assets/{asset['id']}", "-f", f"name={name}", "-f", f"label={label or ''}")


def update_notes(body):
    if release()["body"].rstrip() != body.rstrip():
        with tempfile.TemporaryDirectory() as directory:
            notes = Path(directory) / "notes.md"
            notes.write_text(body, encoding="utf-8")
            gh("release", "edit", TAG, "--repo", REPOSITORY, "--notes-file", str(notes))
    if release()["body"].rstrip() != body.rstrip():
        raise RuntimeError("The published release notes did not match the request")


def notes_only(data, summary):
    preamble = data["body"].replace("\r\n", "\n").split("\n\n", 2)[:2]
    download = re.fullmatch(r"\[下载本版 JAR\]\((https://[^)]+)\)", preamble[-1])
    if len(preamble) != 2 or not preamble[0].startswith("## v") or not download:
        raise ValueError("Could not identify the published build version and download link")
    if not any(asset["browser_download_url"] == download[1] for asset in data["assets"]):
        raise ValueError("The current release notes link does not point to an attached JAR")
    update_notes("\n\n".join([*preamble, summary]) + "\n")


def publish(data, summary, version, jar):
    label = f"ElinarCurios-{version}.jar"
    with jar.open("rb") as file:
        checksum = hashlib.file_digest(file, "sha256").hexdigest()
    digest = f"sha256:{checksum}"
    backup = None
    current = find_asset(data, ASSET_NAME)
    if not current or current["digest"] != digest:
        staging_name = f"ElinarCurios-{version}-{checksum[:12]}-staged.jar"
        staged = find_asset(data, staging_name)
        if not staged:
            with tempfile.TemporaryDirectory() as directory:
                staged_path = Path(directory) / staging_name
                shutil.copyfile(jar, staged_path)
                gh("release", "upload", TAG, "--repo", REPOSITORY, str(staged_path))
            staged = find_asset(release(), staging_name)
        if not staged or staged["state"] != "uploaded" or staged["digest"] != digest:
            raise RuntimeError("GitHub did not return the expected SHA-256 for the staged JAR")
        if current:
            backup = f"ElinarCurios-dev-build-backup-{current['id']}.jar"
            rename_asset(current, backup, current["label"])
        try:
            rename_asset(staged, ASSET_NAME, label)
        except subprocess.CalledProcessError:
            if backup and not find_asset(release(), ASSET_NAME):
                rename_asset(current, ASSET_NAME, current["label"])
            raise

    elif current["label"] != label:
        rename_asset(current, ASSET_NAME, label)

    active = find_asset(release(), ASSET_NAME)
    if not active or active["state"] != "uploaded" or active["digest"] != digest or active["label"] != label:
        raise RuntimeError("The stable download does not match the built JAR")
    url = active["browser_download_url"]
    update_notes(f"## {version}\n\n[下载本版 JAR]({url})\n\n{summary}\n")
    if backup:
        gh("api", "--method", "DELETE", f"{RELEASE_API}/assets/{current['id']}")


if __name__ == "__main__":
    notes = Path("DEV_RELEASE_NOTES.md").read_text(encoding="utf-8").strip()
    if not notes:
        raise ValueError("DEV_RELEASE_NOTES.md is empty")
    if len(sys.argv) == 1:
        notes_only(release(), notes)
    else:
        publish(release(), notes, sys.argv[1], Path(sys.argv[2]))
