#!/usr/bin/env python3
"""Export the side-by-side test source profile without modifying the checkout.

Run from a clean Git checkout of 0.49.18-b32-preview. Only tracked source files are copied.
Generated weights, signing secrets and installed application data are not part
of the source distribution.
"""
import argparse
from pathlib import Path
import re
import subprocess
import zipfile

BASE = "ru.atlas.one"
TEST = BASE + ".b32"
PREFIX = "Atlas-One-04918-B32-test/"
MAIN = "app/src/main/"
ROOT = Path(__file__).resolve().parents[1]


def main():
    cli = argparse.ArgumentParser(description=__doc__)
    cli.add_argument("archive", type=Path, help="New .zip file")
    args = cli.parse_args()
    names = subprocess.check_output(["git", "ls-files", "-z"], cwd=ROOT).decode().split("\0")
    manifest = MAIN + "AndroidManifest.xml"
    xml = (ROOT / manifest).read_text(encoding="utf-8")
    providers = set(re.findall(r'android:authorities="(ru\.atlas\.one\.[^"]+)"', xml))
    aliases = {name: TEST + name[len(BASE):] for name in providers}
    permission = BASE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    aliases[permission] = TEST + permission[len(BASE):]
    gradle = (ROOT / "app/build.gradle").read_text(encoding="utf-8")
    if (len(providers) != 7 or xml.count(permission) != 2 or TEST in xml or
            "applicationId 'ru.atlas.one'" not in gradle or
            'versionName "0.49.18-b32-preview"' not in gradle):
        cli.error("Expected the main 0.49.18-b32-preview project")
    with zipfile.ZipFile(args.archive, "x", compression=zipfile.ZIP_DEFLATED, compresslevel=2) as archive:
        for name in filter(None, names):
            file = ROOT / name
            dest = PREFIX + name
            if name == manifest or (name.startswith(MAIN + "java/") and name.endswith(".java")):
                value = file.read_text(encoding="utf-8")
                for old, new in aliases.items():
                    value = value.replace(old, new)
                if name == manifest:
                    value = value.replace('android:label="Атлас One"', 'android:label="Атлас One · B32"')
                else:
                    value = value.replace('.setClassName("ru.atlas.one",', '.setClassName("' + TEST + '",')
                archive.writestr(dest, value)
            elif name == "app/build.gradle":
                archive.writestr(dest, gradle.replace("applicationId '" + BASE + "'", "applicationId '" + TEST + "'"))
            elif name == "tests/verify_apk.py":
                checks = file.read_text(encoding="utf-8")
                checks = checks.replace("package: name='ru.atlas.one'", "package: name='" + TEST + "'")
                checks = checks.replace('assert "ru.atlas.one."+suffix in manifest',
                                        'assert "' + TEST + '."+suffix in manifest')
                archive.writestr(dest, checks)
            else:
                archive.write(file, dest)


if __name__ == "__main__":
    main()
