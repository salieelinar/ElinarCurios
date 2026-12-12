"""Verify the shipped hatch overrides both versions of GT's particle filter callback."""

import os
from pathlib import Path
import re
import subprocess
import sys


def callbacks(jar, name):
    output = subprocess.check_output(
        ["javap", "-J-Duser.language=en", "-public", "-s", "-classpath", str(jar), name],
        text=True,
    )
    return set(re.findall(r"public void setInitialParticleList\([^\n]*\);\s+descriptor:\s+(\S+)", output))


def verify(artifact):
    root = Path(__file__).resolve().parents[1]
    libs = Path(os.environ.get("GTNH_BUILD_LIBS") or root / ".gradle/gtnh-build-libs")
    manifest = (root / "tools/dev-build-dependencies.tsv").read_text(encoding="utf-8").splitlines()
    actual = callbacks(artifact, "elinarcurios.machine.MTEHatchBeamVoidInput")
    targets = set()
    for line in manifest:
        key, relative, _ = line.split("\t")
        if key != "gregtech":
            continue
        required = callbacks(
            libs / relative,
            "gregtech.common.tileentities.machines.multi.beamcrafting.MTEHatchAdvancedOutputBeamline",
        )
        if not required or not required.issubset(actual):
            raise ValueError(f"{relative}: expected {required}, found {actual}")
        targets.add(relative.split("/")[0])
        print(f"Verified {relative} beam callback")
    if targets != {"2.9.0", "2.9.2"}:
        raise ValueError(f"Expected both GTNH releases, got {targets}")


if __name__ == "__main__":
    verify(Path(sys.argv[1]))
