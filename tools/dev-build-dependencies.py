"""Fetch the exact dependency JARs used by the local Gradle build."""

import hashlib
import json
from pathlib import Path
import shutil
import sys
import tempfile
from urllib.error import HTTPError
from urllib.parse import quote
from urllib.request import Request, urlopen
from zipfile import ZipFile


def fetch(url):
    return urlopen(Request(url, headers={"User-Agent": "ElinarCurios-dev-build"}), timeout=90)


def release_asset(repo, tag, name):
    endpoint = f"https://api.github.com/repos/{repo}/releases"
    if tag:
        with fetch(f"{endpoint}/tags/{quote(tag, safe='')}") as response:
            releases = [json.load(response)]
    else:
        with fetch(f"{endpoint}?per_page=100") as response:
            releases = json.load(response)

    for release in releases:
        for asset in release["assets"]:
            if asset["name"].casefold() == name.casefold():
                return asset["browser_download_url"]
    raise ValueError(f"Could not find {name} in releases for {repo}")


def download(source, destination):
    if source.startswith("zip+"):
        with tempfile.TemporaryFile() as archive:
            with fetch(source[4:]) as response:
                shutil.copyfileobj(response, archive)
            with ZipFile(archive) as pack:
                entry = next(name for name in pack.namelist() if name.rsplit("/", 1)[-1] == destination.name)
                with pack.open(entry) as jar, destination.open("wb") as output:
                    shutil.copyfileobj(jar, output)
        return

    if source.startswith("https://"):
        with fetch(source) as response, destination.open("wb") as output:
            shutil.copyfileobj(response, output)
        return

    repo, tag = source.rsplit("@", 1)
    filename = destination.name
    if tag:
        try:
            download(f"https://github.com/{repo}/releases/download/{tag}/{quote(filename, safe='')}", destination)
            return
        except HTTPError as error:
            if error.code != 404:
                raise
    download(release_asset(repo, tag, filename), destination)


def main(root):
    manifest = Path(__file__).with_name("dev-build-dependencies.tsv")
    for line in manifest.read_text(encoding="utf-8").splitlines():
        relative_path, digest, source = line.split("\t")
        destination = root / relative_path
        destination.parent.mkdir(parents=True, exist_ok=True)
        print(f"Fetching {relative_path}", flush=True)
        download(source, destination)
        with destination.open("rb") as jar:
            actual = hashlib.file_digest(jar, "sha256").hexdigest()
        if actual != digest:
            raise ValueError(f"SHA-256 mismatch for {relative_path}: {actual}")


if __name__ == "__main__":
    main(Path(sys.argv[1]))
