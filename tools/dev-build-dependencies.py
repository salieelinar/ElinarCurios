"""Install the exact GTNH runtime JARs for one dev-build target (Python 3.11+)."""

import argparse
from contextlib import ExitStack
import hashlib
import os
from pathlib import Path
import shutil
import tempfile
from urllib.request import Request, urlopen
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
MANIFEST = ROOT / "tools" / "dev-build-dependencies.tsv"
SERVER_PACK = "https://downloads.gtnewhorizons.com/ServerPacks/GT_New_Horizons_{}_Server_Java_17-26.zip"
MIXIN_AP = "https://repo.spongepowered.org/repository/maven-public/org/spongepowered/mixin/0.8.7/mixin-0.8.7-processor.jar"


def fetch(url):
    return urlopen(Request(url, headers={"User-Agent": "ElinarCurios-dev-build"}), timeout=180)


def digest(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()


def install(stream, destination, expected):
    # A failed transfer must never overwrite a previously installed JAR.
    with tempfile.TemporaryDirectory(dir=destination.parent) as directory:
        candidate = Path(directory) / destination.name
        with candidate.open("wb") as out:
            shutil.copyfileobj(stream, out)
        if digest(candidate) != expected:
            raise ValueError(f"SHA-256 mismatch for {destination.name}")
        candidate.replace(destination)


def main(root, version, local_pack):
    with ExitStack() as stack:
        pack = None
        for line in MANIFEST.read_text(encoding="utf-8").splitlines():
            key, relative, expected = line.split("\t")
            if key != "mixin-ap" and not relative.startswith(version + "/"):
                continue
            dest = root / relative
            if dest.is_file() and digest(dest) == expected:
                continue
            dest.parent.mkdir(parents=True, exist_ok=True)
            print(f"Installing {relative}", flush=True)
            if key == "mixin-ap":
                with fetch(MIXIN_AP) as stream:
                    install(stream, dest, expected)
                continue

            # One official archive also covers mods with no public GitHub release.
            if pack is None:
                archive = local_pack
                if archive is None:
                    archive = stack.enter_context(tempfile.TemporaryFile())
                    with fetch(SERVER_PACK.format(version)) as response:
                        shutil.copyfileobj(response, archive, length=1024 * 1024)
                pack = stack.enter_context(ZipFile(archive))
            with pack.open("mods/" + dest.name) as stream:
                install(stream, dest, expected)
    print(f"Verified GTNH {version} dependencies in {root}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    default_root = os.environ.get("GTNH_BUILD_LIBS") or ROOT / ".gradle/gtnh-build-libs"
    parser.add_argument("root", type=Path, nargs="?", default=default_root)
    parser.add_argument("--gtnh", choices=["2.9.2", "2.9.0"], default="2.9.2")
    parser.add_argument("--pack", type=Path, help="Existing GTNH server pack ZIP for the selected version")
    args = parser.parse_args()
    main(args.root, args.gtnh, args.pack)
