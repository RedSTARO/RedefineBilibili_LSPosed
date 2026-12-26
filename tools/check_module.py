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
import xml.etree.ElementTree as ET
from pathlib import Path
from zipfile import ZipFile


ROOT = Path(__file__).resolve().parents[1]
PACKAGE = "com.redstar.redefinebili"
ENTRY = PACKAGE + ".BiliModule"
METADATA = {"META-INF/xposed/" + name for name in ("java_init.list", "module.prop", "scope.list")}
SCOPES = ["tv.danmaku.bili", PACKAGE + ".bili"]
ACTIVITY = "com.redstar.settings.ModuleActivity"
ALIAS = PACKAGE + ".RedStarLauncher"
LOCAL_PERMISSION = PACKAGE + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"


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


def manifest_tree(dump):
    """Recover the element nesting and typed values from Build Tools 37 aapt2 xmltree."""
    root = ET.Element("root")
    stack = [(-1, root)]
    for line in dump.splitlines():
        element = re.match(r"^(\s*)E: ([\w-]+)\s", line)
        if element:
            indent = len(element[1])
            while stack[-1][0] >= indent:
                stack.pop()
            stack.append((indent, ET.SubElement(stack[-1][1], element[2])))
        attr = re.match(r'^\s*A: (?:\S+:)?(\w+)(?:\(0x[0-9a-f]+\))?=("[^"]*"|\S+)', line)
        if attr:
            stack[-1][1].set(attr[1], attr[2].strip('"'))
    require(len(root) == 1 and root[0].tag == "manifest", "Missing Android manifest")
    return root[0]


def check_components(manifest):
    for node in manifest:
        if node.tag.startswith("uses-permission") or node.tag == "permission":
            require(node.get("name") == LOCAL_PERMISSION and (node.tag == "uses-permission" or
                    node.get("protectionLevel") in {"2", "0x00000002", "signature"}),
                    "Unexpected permission in module APK")
    app = manifest.find("application")
    require(app is not None and app.get("allowBackup") == "false", "Unexpected backup policy")
    expected = {
        ("activity", ACTIVITY): ("true", None),
        ("activity-alias", ALIAS): ("true", None),
        ("provider", PACKAGE + ".SettingsProvider"): ("true", PACKAGE + ".redstar.settings"),
        ("provider", PACKAGE + ".HostProvider"): ("false", PACKAGE + ".host"),
    }
    android_x = {
        ("provider", "androidx.startup.InitializationProvider"): ("false", PACKAGE + ".androidx-startup"),
        ("receiver", "androidx.profileinstaller.ProfileInstallReceiver"): ("true", None),
    }
    components = {}
    for node in app:
        if node.tag not in {"activity", "activity-alias", "provider", "receiver", "service"}:
            continue
        key = (node.tag, node.get("name"))
        require(key not in components and (expected | android_x).get(key) ==
                (node.get("exported"), node.get("authorities")), f"Unexpected component: {key}")
        if node.tag == "receiver":
            require(node.get("permission") == "android.permission.DUMP", "Unprotected profile receiver")
        if node.tag == "provider":
            grants = [g.attrib for g in node.findall("grant-uri-permission")]
            require(node.get("grantUriPermissions") != "true" and grants ==
                    ([{"path": "/snapshot"}] if key[1] == PACKAGE + ".HostProvider" else []),
                    "Unexpected URI grant")
        components[key] = node
    require(expected.keys() <= components.keys(), "Missing module settings component")
    alias = components["activity-alias", ALIAS]
    require(alias.get("targetActivity") == ACTIVITY and alias.get("enabled") == "true", "Invalid launcher alias")
    activity = components["activity", ACTIVITY]

    def filters(node):
        pairs = []
        for block in node.findall("intent-filter"):
            require(len(block) == 2 and block.find("action") is not None and block.find("category") is not None,
                    "Unexpected activity intent filter")
            pairs.append((block.find("action").get("name"), block.find("category").get("name")))
        require(len(pairs) == len(set(pairs)), "Duplicate activity intent filter")
        return set(pairs)

    # aapt2 badging omits activity-alias launchers. Check the actual compiled intent filters.
    require(filters(alias) == {("android.intent.action.MAIN", "android.intent.category.LAUNCHER")},
            "Invalid launcher alias filter")
    require(filters(activity) == {("android.intent.action.MAIN", "de.robv.android.xposed.category.MODULE_SETTINGS"),
                        ("com.redstar.lsposed.action.MODULE_SETTINGS", "android.intent.category.DEFAULT")} and
            any(m.get("name") == "com.redstar.lsposed.API" and m.get("value") == "1"
                for m in activity.findall("meta-data")), "Missing module settings protocol")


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
    tree = subprocess.check_output(
        [tool("aapt2"), "dump", "xmltree", str(apk), "--file", "AndroidManifest.xml"])
    check_components(manifest_tree(tree.decode("utf-8")))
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
