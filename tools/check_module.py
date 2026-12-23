# SPDX-License-Identifier: AGPL-3.0-only
# Adapted from RedefineNCM_NPatch contributors' module checks; see THIRD_PARTY_NOTICES.md.
"""Check the packaged RedefineBili module APK, not only the source tree."""

import hashlib
import os
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.redstar.redefinebili"
ENTRY = PACKAGE + ".BiliModule"
METADATA = {"META-INF/xposed/" + name for name in ("java_init.list", "module.prop", "scope.list")}
SCOPES = ["tv.danmaku.bili", PACKAGE + ".bili"]


def require(condition, reason):
    if not condition:
        raise SystemExit(reason)


def tool(name):
    candidates = []
    executable = name + (".exe" if os.name == "nt" else "")
    local = ROOT / ".local/sdk"
    if local.is_dir():
        candidates.append(local / "build-tools/37.0.0" / executable)
    for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT"):
        if os.environ.get(key):
            candidates.append(Path(os.environ[key]) / "build-tools/37.0.0" / executable)
    candidates.append(shutil.which(name))
    for candidate in candidates:
        if candidate and Path(candidate).is_file():
            return str(candidate)
    raise SystemExit(f"Missing Android build tool {name}")


def check_metadata(archive):
    entries = [name for name in archive.namelist() if name.startswith("META-INF/xposed/")]
    require(sorted(entries) == sorted(METADATA), f"Unexpected Xposed metadata: {sorted(entries)}")
    entry = archive.read("META-INF/xposed/java_init.list").decode("utf-8").strip()
    require(entry == ENTRY, "Unexpected module entry")
    props = dict(line.split("=", 1) for line in
                 archive.read("META-INF/xposed/module.prop").decode("utf-8").splitlines())
    require(props == {"minApiVersion": "102", "targetApiVersion": "102", "staticScope": "false"},
            "Unexpected Xposed metadata")
    require(archive.read("META-INF/xposed/scope.list").decode("utf-8").splitlines() == SCOPES,
            "Unexpected module scopes")


def verify(apk, dexdump):
    with ZipFile(apk) as archive, tempfile.TemporaryDirectory() as tmp:
        check_metadata(archive)
        require(not any(name.startswith(("assets/npatch/", "assets/xposed_init"))
                        for name in archive.namelist()),
                "An embedded host or a legacy module entry is not allowed")
        found = set()
        for name in archive.namelist():
            if not re.fullmatch(r"classes\d*\.dex", name):
                continue
            dex = Path(tmp) / name
            dex.write_bytes(archive.read(name))
            dump = subprocess.check_output([dexdump, str(dex)]).decode("utf-8", errors="replace")
            for block in re.split(r"(?m)^Class #\d+\s+-", dump):
                match = re.search(r"Class descriptor\s+: 'L([^;]+);'", block)
                if not match:
                    continue
                cls = match[1]
                require(not cls.startswith(("io/github/libxposed/", "com/redstar/redefinebili/demo/",
                                            "androidx/test/", "org/robolectric/", "tv/danmaku/",
                                            "com/bilibili/", "kntr/")),
                        f"Unexpected host, test or framework implementation class: {cls}")
                if cls == ENTRY.replace(".", "/"):
                    found.add(cls)
                    require("'Lio/github/libxposed/api/XposedModule;'" in block,
                            "Wrong BiliModule superclass")
                    methods = set(re.findall(r"name\s+: '([^']+)'", block))
                    require({"<init>", "onModuleLoaded", "onPackageReady"} <= methods,
                            "Missing API 102 module callbacks")
        require(ENTRY.replace(".", "/") in found, "Missing production module entry class")

    badging = subprocess.check_output([tool("aapt2"), "dump", "badging", str(apk)]).decode(
        "utf-8", errors="replace")
    require(f"package: name='{PACKAGE}'" in badging, "Unexpected module application ID")
    require("application-debuggable" not in badging,
            "The module for integration must be a non-debuggable release build")
    require("uses-permission" not in badging, "The module must not declare Android permissions")
    require("launchable-activity" not in badging, "No standalone activity may ship in the module")
    tree = subprocess.check_output(
        [tool("aapt2"), "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"])
    require(not re.search(rb"\bE: (?:activity(?:-alias)?|receiver|provider|service|permission)\s", tree),
            "The module must not publish Android components or custom permissions")
    print(hashlib.sha256(apk.read_bytes()).hexdigest(), apk)


def main():
    require(len(sys.argv) > 1, "Usage: python tools/check_module.py module-release.apk")
    dexdump = tool("dexdump")
    for argument in sys.argv[1:]:
        apk = Path(argument)
        require(apk.is_file(), f"Missing module APK: {apk}")
        verify(apk, dexdump)


if __name__ == "__main__":
    main()
