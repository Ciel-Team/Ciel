import json
import shutil
import sys
from pathlib import Path

PREFIXES = {"android": "Ciel", "tv": "CielTV"}


def package(root, name, modules=("android", "tv")):
    destination = root / "release-assets"
    destination.mkdir(exist_ok=True)
    for module in modules:
        prefix = PREFIXES[module]
        directory = root / "apps" / module / "build/outputs/apk/prod/release"
        metadata = json.loads((directory / "output-metadata.json").read_text())
        elements = metadata["elements"]
        if len(elements) != 4:
            raise ValueError(f"Expected universal and three ABI APKs for {module}")
        for element in elements:
            filters = element["filters"]
            abi = "_" + filters[0]["value"] if filters else ""
            source = directory / element["outputFile"]
            if not source.is_file():
                raise FileNotFoundError(source)
            shutil.copy2(source, destination / f"{prefix}-v{name}{abi}.apk")
        if len(list(destination.glob(f"{prefix}-v*.apk"))) != 4:
            raise ValueError(f"APK names were not unique for {module}")


if __name__ == "__main__":
    package(Path.cwd(), sys.argv[1], sys.argv[2:] or tuple(PREFIXES))
